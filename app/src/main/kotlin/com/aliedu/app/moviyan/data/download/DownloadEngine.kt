package com.aliedu.app.moviyan.data.download

import android.content.Context
import android.os.Environment
import com.aliedu.app.moviyan.core.ErrorText
import com.aliedu.app.moviyan.core.MediaUrls
import com.aliedu.app.moviyan.data.db.DbJson
import com.aliedu.app.moviyan.data.db.DownloadDao
import com.aliedu.app.moviyan.data.db.DownloadEntity
import com.aliedu.app.moviyan.data.db.DownloadStatus
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Subtitle
import com.aliedu.app.moviyan.core.CronetNet
import com.aliedu.app.moviyan.core.HttpStatusException
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.ZipInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

data class DownloadItem(
    val entity: DownloadEntity,
    val liveBytes: Long,
    val liveTotal: Long,
    val speed: Long,
) {
    val progress: Float
        get() = if (liveTotal > 0) (liveBytes.toFloat() / liveTotal).coerceIn(0f, 1f)
        else entity.progress

    val isActive: Boolean
        get() = entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.QUEUED

    val isPaused: Boolean get() = entity.status == DownloadStatus.PAUSED
    val isFailed: Boolean get() = entity.status == DownloadStatus.FAILED
    val isComplete: Boolean get() = entity.status == DownloadStatus.COMPLETED

    val etaSeconds: Long?
        get() = if (speed > 0 && liveTotal > liveBytes) (liveTotal - liveBytes) / speed else null
}

private data class Live(val bytes: Long, val total: Long, val speed: Long)

/**
 * OkHttp-backed downloader with HTTP range resume, live progress and a Room
 * record per file. Pausing keeps the partial file; resuming continues from the
 * exact byte instead of starting over.
 */
class DownloadEngine(
    private val context: Context,
    private val dao: DownloadDao,
    private val scope: CoroutineScope,
    /** Resolves a fresh signed URL when the stored one has expired. */
    private val refreshSource: suspend (DownloadEntity) -> PlaybackSource? = { null },
) {
    private val live = MutableStateFlow<Map<String, Live>>(emptyMap())
    private val jobs = ConcurrentHashMap<String, Job>()
    // Batch episode downloads should not saturate the Cronet download pool or
    // the disk: at most three files transfer at once, the rest stay QUEUED.
    private val activeDownloads = Semaphore(3)

    val items: StateFlow<List<DownloadItem>> =
        combine(dao.observe(), live) { rows, runtime ->
            rows.map { row ->
                val r = runtime[row.id]
                DownloadItem(
                    entity = row,
                    liveBytes = r?.bytes ?: row.downloadedBytes,
                    liveTotal = r?.total?.takeIf { it > 0 } ?: row.totalBytes,
                    speed = r?.speed ?: 0L,
                )
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val usedBytes: StateFlow<Long> =
        dao.observeUsedBytes().stateIn(scope, SharingStarted.Eagerly, 0L)

    init {
        scope.launch(Dispatchers.IO) { dao.markInterrupted() }
    }

    /** Folder the app owns: Android/data/<package>/files/Movies/Moviyan */
    fun storageDir(): File {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(root, "Moviyan").apply { mkdirs() }
    }

    fun isDirectFile(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return DIRECT_EXTENSIONS.any { path.endsWith(it) }
    }

    /**
     * A mirror can be downloaded when the URL names a video file, or when the
     * server says the body is one. Several 4KHDHub mirrors hide the file behind
     * an API path such as `/api/file/<id>`, so the extension alone says nothing.
     */
    suspend fun isDownloadable(url: String, headers: List<Header> = emptyList()): Boolean {
        if (isDirectFile(url)) return true
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (STREAM_EXTENSIONS.any { path.endsWith(it) }) return false
        val mediaZip = MEDIA_ZIP_EXTENSIONS.keys.any { path.endsWith(it) }

        val headerMap = headers.associate { it.name to it.value }
        // Signed CDN URLs reject a browser UA; only supply the neutral media UA
        // when the source did not already pick one for this host.
        val ua = if (headerMap.keys.any { it.equals("User-Agent", ignoreCase = true) }) null
        else Net.MEDIA_UA
        val probe = runCatchingCancellable { CronetNet.probeResponse(url, headerMap, ua) }
            .getOrNull() ?: return false
        if (probe.code !in 200..299) return false

        val type = probe.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (type.startsWith("video/") || type in OCTET_STREAMS) return true
        // Some TBOX links are real single-video ZIP archives. They are still
        // downloadable because finish() unpacks the video before saving it.
        if (mediaZip && type in ZIP_TYPES) return true

        val disposition = probe.header("Content-Disposition").orEmpty().lowercase()
        return disposition.contains("attachment") &&
            (DIRECT_EXTENSIONS.any { disposition.contains(it) } || mediaZip)
    }

    suspend fun enqueue(details: MediaDetails, release: Release, source: PlaybackSource): Boolean {
        val season = release.season ?: 0
        val episode = release.episode ?: 0
        val id = buildString {
            append(details.id.key)
            append(":s").append(season).append("e").append(episode)
            append(":").append(release.quality ?: "hd")
            // Filenames alone collide for distinct 4KHDHub files, and the old
            // filename hashCode() could collide too. Mirror identity plus the
            // full filename keeps two same-quality releases apart.
            append(":").append(release.resourceId ?: release.directUrl ?: release.filename)
            append(":").append(release.filename)
        }
        val existing = dao.get(id)
        when (existing?.status) {
            // Already queued, running or done: tapping download again must not
            // restart or duplicate it.
            DownloadStatus.COMPLETED,
            DownloadStatus.QUEUED,
            DownloadStatus.DOWNLOADING -> return true

            // Paused rows keep their partial file, so the right action is to
            // pick the transfer back up rather than overwrite the row.
            DownloadStatus.PAUSED -> {
                resume(id)
                return true
            }

            // FAILED or no row at all: queue it fresh below.
            else -> Unit
        }

        val ext = extensionOf(source)
        val name = relativePathFor(details, release, ext)
        val file = confinedFile(storageDir(), name)
        file.parentFile?.mkdirs()
        val now = System.currentTimeMillis()

        dao.upsert(
            DownloadEntity(
                id = id,
                mediaKey = details.id.key,
                releaseKey = release.key,
                detailsJson = DbJson.encodeToString(MediaDetails.serializer(), details),
                title = details.title,
                poster = details.poster,
                provider = details.id.provider.name,
                season = season,
                episode = episode,
                quality = release.quality,
                url = source.url,
                headersJson = DbJson.encodeToString(ListSerializer(Header.serializer()), source.headers),
                subtitlesJson = DbJson.encodeToString(ListSerializer(Subtitle.serializer()), source.subtitles),
                fileName = name,
                filePath = file.absolutePath,
                totalBytes = release.sizeBytes?.takeIf { it > 0 } ?: 0,
                downloadedBytes = 0,
                status = DownloadStatus.QUEUED,
                error = null,
                createdAt = now,
                updatedAt = now,
            )
        )
        start(id)
        return true
    }

    fun pause(id: String) {
        jobs.remove(id)?.cancel()
        scope.launch(Dispatchers.IO) {
            dao.pause(id)
            live.update { it - id }
        }
    }

    fun resume(id: String) {
        scope.launch(Dispatchers.IO) {
            if (jobs[id]?.isActive == true) return@launch
            val row = dao.get(id) ?: return@launch
            if (row.status == DownloadStatus.COMPLETED) return@launch
            // Mark it queued first, then start in the same coroutine: doing the
            // write and the start on separate jobs let QUEUED overwrite the
            // DOWNLOADING status the start had just written.
            dao.setStatus(id, DownloadStatus.QUEUED, null)
            start(id)
        }
    }

    fun retry(id: String) = resume(id)

    fun pauseAll() {
        // Cover rows that are active in memory but have not reached the UI
        // state flow yet, then mark any remaining in-flight rows paused in
        // the database so a service shutdown cannot leave them DOWNLOADING.
        val ids = (items.value.filter { it.isActive }.map { it.entity.id } + jobs.keys).distinct()
        ids.forEach(::pause)
        scope.launch(Dispatchers.IO) {
            runCatching { dao.markInterrupted() }
        }
    }

    fun resumeAll() {
        items.value.filter { it.isPaused || it.isFailed }.forEach { resume(it.entity.id) }
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        scope.launch(Dispatchers.IO) {
            val row = dao.get(id)
            val file = row?.let { resolveRowFile(it) }
            file?.let {
                it.delete()
                File("${it.path}.part").delete()
            }
            dao.delete(id)
            live.update { it - id }
        }
    }

    fun removeCompleted(id: String) = cancel(id)

    /**
     * Reconciles the database with the filesystem. A completed row is only
     * truthful while its file is still where we left it; if the viewer moved or
     * deleted it with a file manager, the row has to go with it.
     */
    suspend fun verifyFiles() = withContext(Dispatchers.IO) {
        dao.completed().forEach { row ->
            val file = resolveRowFile(row) ?: return@forEach
            if (!file.exists()) {
                File(file.absolutePath + ".part").delete()
                dao.delete(row.id)
                live.update { it - row.id }
            }
        }
    }

    private fun start(id: String) {
        if (jobs[id]?.isActive == true) return
        val job = scope.launch(Dispatchers.IO) {
            // Keep our own handle: a pause followed by a quick resume can put a
            // newer job in the map, and the old one must not evict it.
            val self = currentCoroutineContext()[Job]
            val row = dao.get(id) ?: return@launch
            if (row.status == DownloadStatus.COMPLETED) return@launch
            DownloadService.ensureRunning(context)
            try {
                activeDownloads.withPermit {
                    // Refetch while waiting in the queue: pause/cancel/complete
                    // could have changed the row before a slot opened.
                    val latest = dao.get(id) ?: return@withPermit
                    if (latest.status == DownloadStatus.COMPLETED) return@withPermit
                    dao.setStatus(id, DownloadStatus.DOWNLOADING, null)
                    runDownload(latest)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                dao.setStatus(id, DownloadStatus.FAILED, ErrorText.of(t))
                live.update { it - id }
            } finally {
                jobs.remove(id, self)
            }
        }
        jobs[id] = job
        job.invokeOnCompletion { cause ->
            if (cause != null && cause !is CancellationException) {
                scope.launch(Dispatchers.IO) {
                    dao.setStatus(id, DownloadStatus.FAILED, ErrorText.of(cause))
                    live.update { it - id }
                }
            }
        }
    }

    private suspend fun runDownload(row: DownloadEntity) = coroutineScope {
        val target = resolveRowFile(row) ?: throw IOException("Invalid download destination")
        target.parentFile?.mkdirs()
        val part = File(target.absolutePath + ".part")

        var existing = if (part.exists()) part.length() else 0L
        var headers = runCatching {
            DbJson.decodeFromString(ListSerializer(Header.serializer()), row.headersJson)
        }.getOrDefault(emptyList())
        var url = row.url
        var refreshed = false

        if (existing > 0 && row.totalBytes > 0 && existing >= row.totalBytes) {
            // The provider's sizeBytes is only a heuristic and can underreport.
            // Ask the mirror for the authoritative total before trusting a
            // partial file that already meets the stored estimate.
            val probeHeaders = buildMap {
                headers.forEach { h -> put(h.name, h.value) }
                put("Accept", "*/*")
            }
            val probe = runCatchingCancellable {
                CronetNet.probeResponse(
                    url = url,
                    headers = probeHeaders,
                    userAgent = Net.MEDIA_UA,
                    range = "bytes=$existing-",
                )
            }.getOrNull()
            val serverTotal = probe?.let {
                authoritativeServerTotal(
                    it.code,
                    it.header("Content-Range"),
                    it.header("Content-Length"),
                )
            }
            when (decidePartialCompletion(existing, serverTotal)) {
                PartialDecision.COMPLETE -> {
                    finish(row, part, target, existing)
                    return@coroutineScope
                }
                PartialDecision.RESTART -> {
                    part.delete()
                    existing = 0L
                }
                PartialDecision.RESUME -> Unit
            }
        }

        val written = AtomicLong(existing)
        val total = AtomicLong(row.totalBytes)

        val ticker = launch(Dispatchers.IO) {
            var sampleBytes = existing
            var sampleTime = System.currentTimeMillis()
            while (isActive) {
                delay(600)
                val now = System.currentTimeMillis()
                val current = written.get()
                val elapsed = max(1L, now - sampleTime)
                val speed = ((current - sampleBytes) * 1000 / elapsed).coerceAtLeast(0)
                sampleBytes = current
                sampleTime = now
                live.update { it + (row.id to Live(current, total.get(), speed)) }
                dao.setProgress(row.id, current)
            }
        }

        var attempt = 0
        try {
            while (true) {
                val headerMap = buildMap {
                    headers.forEach { h -> put(h.name, h.value) }
                    // No Referer/Origin and no browser UA: the signed media URLs
                    // reject both with 428/429.
                    if (keys.none { k -> k.equals("Accept", true) }) put("Accept", "*/*")
                    if (existing > 0) put("Range", "bytes=$existing-")
                }
                try {
                    val result = CronetNet.downloadTo(
                        url = url,
                        target = part,
                        startOffset = existing,
                        headers = headerMap,
                        userAgent = com.aliedu.app.moviyan.core.Net.MEDIA_UA,
                    ) { w, t ->
                        written.set(w)
                        if (t > 0) total.set(t)
                    }
                    val expected = total.get()
                    if (!isWrittenSizeComplete(result, expected)) {
                        throw IOException("Connection closed early ($result/$expected)")
                    }
                    if (total.get() > 0) dao.setTotal(row.id, total.get())
                    finish(row, part, target, result)
                    return@coroutineScope
                } catch (e: HttpStatusException) {
                    // 416 means our partial file is longer than the mirror's
                    // copy (the file was replaced between sessions), so the
                    // only way forward is to fetch it again from zero.
                    if (e.code == 416 && attempt < 2) {
                        attempt++
                        part.delete()
                        existing = 0L
                        written.set(0L)
                        total.set(0L)
                        continue
                    }
                    // The CDN throttles bursts; back off and try the same byte again.
                    if ((e.code == 429 || e.code == 503) && attempt < 4) {
                        attempt++
                        delay(1500L * attempt)
                        existing = if (part.exists()) part.length() else 0L
                        written.set(existing)
                        continue
                    }
                    // Signed CDN links expire; ask the provider for a fresh one
                    // once instead of failing a paused or long download.
                    if ((e.code == 401 || e.code == 403) && !refreshed) {
                        refreshed = true
                        val fresh = runCatchingCancellable { refreshSource(row) }.getOrNull()
                        if (fresh != null && fresh.url != url) {
                            url = fresh.url
                            headers = fresh.headers
                            dao.setSource(
                                row.id,
                                url,
                                DbJson.encodeToString(ListSerializer(Header.serializer()), headers),
                            )
                            existing = if (part.exists()) part.length() else 0L
                            written.set(existing)
                            continue
                        }
                    }
                    val reason = when (e.code) {
                        428 -> "This mirror needs a browser session — try another source"
                        429 -> "Server busy (429) — try again shortly"
                        403, 401 -> "This mirror refused the download"
                        404 -> "File no longer exists on this mirror"
                        else -> "HTTP ${e.code}"
                    }
                    throw IOException(reason, e)
                } catch (io: IOException) {
                    val reached = if (part.exists()) part.length() else existing
                    val expected = total.get()
                    if (attempt < 2 && expected > 0 && reached < expected) {
                        attempt++
                        existing = reached
                        written.set(reached)
                        delay(900L * attempt)
                        continue
                    }
                    throw io
                }
            }
            @Suppress("UNREACHABLE_CODE")
            return@coroutineScope
        } finally {
            ticker.cancel()
        }
    }

    private suspend fun finish(row: DownloadEntity, part: File, target: File, bytes: Long) {
        val finalBytes = unpackZipIfNeeded(row, part, target, bytes)
        if (part.exists()) {
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
        }
        dao.complete(row.id, target.absolutePath, finalBytes)
        live.update { it - row.id }
    }

    /**
     * TBOX's `.mkv.zip` links come in two flavours: some stream a raw
     * Matroska file, others serve a genuine ZIP with one video entry. Saving
     * the archive bytes under a `.mkv` name produced a file no player could
     * open, so detect the ZIP signature and unpack the video instead.
     */
    private suspend fun unpackZipIfNeeded(
        row: DownloadEntity,
        part: File,
        target: File,
        bytes: Long,
    ): Long {
        if (!isVideoFileName(target.name) || !looksLikeZip(part)) return bytes
        val temp = File(target.absolutePath + ".extract")
        temp.delete()
        var extracted: Long? = null
        try {
            ZipInputStream(BufferedInputStream(part.inputStream())).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && isVideoFileName(entry.name)) {
                        BufferedOutputStream(temp.outputStream()).use { output ->
                            val buffer = ByteArray(256 * 1024)
                            var count = 0L
                            var chunks = 0
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = zip.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                count += read
                                if (++chunks % 16 == 0) {
                                    live.update { it + (row.id to Live(count, row.totalBytes, 0)) }
                                    dao.setProgress(row.id, count)
                                }
                            }
                            extracted = count
                        }
                        break
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val result = extracted ?: throw IOException("The downloaded archive did not contain a video file")
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            part.delete()
            return result
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    private fun looksLikeZip(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val head = ByteArray(4)
            input.read(head) == 4 &&
                head[0] == 'P'.code.toByte() &&
                head[1] == 'K'.code.toByte() &&
                (head[2] == 3.toByte() || head[2] == 5.toByte() || head[2] == 7.toByte())
        }
    }.getOrDefault(false)

    private fun isVideoFileName(name: String): Boolean {
        val lower = name.lowercase()
        return VIDEO_EXTENSIONS.any { lower.endsWith(it) }
    }

    private fun extensionOf(source: PlaybackSource): String {
        val path = source.url.substringBefore('?').substringBefore('#').lowercase()
        MEDIA_ZIP_EXTENSIONS.entries.firstOrNull { path.endsWith(it.key) }?.let { return it.value }
        if (DIRECT_EXTENSIONS.any { path.endsWith(it) }) return path.substringAfterLast('.')
            .let { ".$it" }
        // Mirrors that hide the file behind an API path still tell us what it is
        // through Content-Type, so the saved file keeps a matching suffix.
        return when (MediaUrls.normalizeMimeType(source.mimeHint)) {
            "video/x-matroska" -> ".mkv"
            "video/webm" -> ".webm"
            "video/quicktime" -> ".mov"
            "video/x-msvideo" -> ".avi"
            "video/mp2t" -> ".ts"
            else -> ".mp4"
        }
    }

    /**
     * Media-library layout under Movies/Moviyan:
     *   Inception (2010)/Inception (2010) [1080p].mp4
     *   Game of Thrones (2011)/Season 01/Game of Thrones S01E02 [1080p].mp4
     */
    private fun relativePathFor(details: MediaDetails, release: Release, ext: String): String {
        val title = safeName(details.title)
        val year = details.year?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val quality = release.quality?.let { " [$it]" }.orEmpty()
        val season = release.season ?: 0
        val folder = "$title$year"
        return if (season > 0) {
            val s = season.toString().padStart(2, '0')
            val e = (release.episode ?: 0).toString().padStart(2, '0')
            "$folder/Season $s/$title S${s}E$e$quality$ext"
        } else {
            "$folder/$title$year$quality$ext"
        }
    }

    private fun confinedFile(root: File, relativePath: String): File {
        val candidate = File(root, relativePath)
        val rootPrefix = root.canonicalPath + File.separator
        if (!candidate.canonicalPath.startsWith(rootPrefix)) {
            throw IOException("Invalid download destination")
        }
        return candidate
    }

    private fun resolveRowFile(row: DownloadEntity): File? {
        val root = storageDir()
        val rootPrefix = root.canonicalPath + File.separator
        val candidate = row.filePath?.let(::File) ?: File(root, row.fileName)
        return candidate.takeIf {
            runCatching { it.canonicalPath.startsWith(rootPrefix) }.getOrDefault(false)
        }
    }

    private fun safeName(raw: String): String = raw
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace("..", "_")
        .replace(Regex("\\s+"), " ")
        .trim(' ', '.')
        .take(90)
        .ifBlank { "video" }

    companion object {
        private val VIDEO_EXTENSIONS = listOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".m4v", ".ts")
        private val DIRECT_EXTENSIONS = VIDEO_EXTENSIONS
        private val STREAM_EXTENSIONS = listOf(".m3u8", ".mpd")
        // TBOX hides a direct video behind a misleading `.mkv.zip` suffix.
        private val MEDIA_ZIP_EXTENSIONS = mapOf(
            ".mkv.zip" to ".mkv",
            ".mp4.zip" to ".mp4",
            ".webm.zip" to ".webm",
            ".avi.zip" to ".avi",
            ".mov.zip" to ".mov",
        )
        private val OCTET_STREAMS = setOf(
            "application/octet-stream",
            "binary/octet-stream",
            "application/x-matroska",
        )
        private val ZIP_TYPES = setOf(
            "application/zip",
            "application/x-zip",
            "application/x-zip-compressed",
            "multipart/x-zip",
        )
    }
}

/* --------------------------- playback helper --------------------------- */

fun DownloadEntity.toPlaybackSource(): PlaybackSource {
    val subs = runCatching {
        DbJson.decodeFromString(ListSerializer(Subtitle.serializer()), subtitlesJson)
    }.getOrDefault(emptyList())
    return PlaybackSource(
        url = "file://${filePath.orEmpty()}",
        headers = emptyList(),
        subtitles = subs,
        label = "Downloaded",
    )
}

fun DownloadEntity.toDetails(): MediaDetails =
    runCatching { DbJson.decodeFromString(MediaDetails.serializer(), detailsJson) }
        .getOrElse {
            MediaDetails(
                id = MediaId(
                    runCatching { ProviderKind.valueOf(provider) }.getOrDefault(ProviderKind.MOVIEBOX),
                    mediaKey.substringAfter(':', mediaKey),
                ),
                title = title,
                type = if (season > 0) MediaType.SERIES else MediaType.MOVIE,
                poster = poster,
            )
        }

fun DownloadEntity.toRelease(): Release = Release(
    provider = runCatching { ProviderKind.valueOf(provider) }.getOrDefault(ProviderKind.MOVIEBOX),
    filename = fileName,
    quality = quality,
    season = season.takeIf { it > 0 },
    episode = episode.takeIf { it > 0 },
    resourceId = id,
)
