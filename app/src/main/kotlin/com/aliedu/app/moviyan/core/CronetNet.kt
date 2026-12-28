package com.aliedu.app.moviyan.core

import android.content.Context
import com.aliedu.app.moviyan.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.chromium.net.CronetEngine
import org.chromium.net.CronetException
import org.chromium.net.UrlRequest
import org.chromium.net.UrlResponseInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpResult(
    val code: Int,
    val body: String,
    val headers: Map<String, String>,
    /** URL after any redirects followed, useful for resolving relative links. */
    val finalUrl: String = "",
) {
    val isSuccessful: Boolean get() = code in 200..299
    fun bodyOrThrow(): String {
        if (!isSuccessful) error("HTTP $code")
        return body
    }
}

/**
 * Cronet is used for all provider traffic because the MovieBox edge rejects
 * non-Chromium TLS fingerprints with 404/407 responses.
 */
object CronetNet {
    private const val TAG = "MoviyanNet"

    private var engine: CronetEngine? = null
    // Keep API callbacks off the pool that performs download disk writes, so
    // a batch of downloads cannot starve home/search/details networking.
    private val apiExecutor = Executors.newFixedThreadPool(4)
    private val downloadExecutor = Executors.newFixedThreadPool(3)

    /** Shared executor for ExoPlayer's Cronet data source. */
    val playbackExecutor: java.util.concurrent.Executor = Executors.newCachedThreadPool()

    val cronetEngine: CronetEngine? get() = engine

    fun init(context: Context) {
        if (engine != null) return
        engine = runCatching {
            CronetEngine.Builder(context)
                .enableHttp2(true)
                .enableQuic(true)
                .enableBrotli(true)
                // Bounded HTTP disk cache for repeated catalog/details GETs;
                // responses with no-store or signing headers stay uncached.
                .setStoragePath(File(context.cacheDir, "cronet").apply { mkdirs() }.absolutePath)
                .enableHttpCache(CronetEngine.Builder.HTTP_CACHE_DISK, 20L * 1024 * 1024)
                .setUserAgent(Net.BROWSER_UA)
                .build()
        }.onFailure {
            if (BuildConfig.DEBUG) android.util.Log.e(TAG, "Cronet init failed: ${it.message}")
        }.getOrNull()
    }

    private const val MAX_FETCH_BYTES = 16 * 1024 * 1024
    private const val MAX_REDIRECTS = 10

    private fun isAllowedRedirect(url: String, redirectCount: Int): Boolean {
        if (redirectCount > MAX_REDIRECTS) return false
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.scheme == "https" || parsed.scheme == "http"
    }

    suspend fun fetch(
        url: String,
        method: String = "GET",
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        userAgent: String? = null,
        timeoutMs: Long = 30_000,
    ): HttpResult = withTimeout(timeoutMs) {
        val cronet = engine ?: error("Cronet not initialised")
        suspendCancellableCoroutine { cont ->
            val completed = AtomicBoolean(false)
            val output = ByteArrayOutputStream()
            var status = 0
            var finalUrl = url
            var responseHeaders: Map<String, String> = emptyMap()
            val buffer = ByteBuffer.allocateDirect(64 * 1024)

            val callback = object : UrlRequest.Callback() {
                private var redirects = 0

                override fun onRedirectReceived(
                    request: UrlRequest,
                    info: UrlResponseInfo,
                    newLocationUrl: String,
                ) {
                    if (isAllowedRedirect(newLocationUrl, ++redirects)) {
                        request.followRedirect()
                    } else {
                        if (completed.compareAndSet(false, true)) {
                            cont.resumeWithException(IOException("Blocked unsafe redirect"))
                        }
                        request.cancel()
                    }
                }

                override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
                    status = info.httpStatusCode
                    finalUrl = info.url
                    responseHeaders = info.allHeaders.entries.associate { (k, v) ->
                        k.lowercase() to v.joinToString(", ")
                    }
                    request.read(buffer)
                }

                override fun onReadCompleted(
                    request: UrlRequest,
                    info: UrlResponseInfo,
                    byteBuffer: ByteBuffer,
                ) {
                    byteBuffer.flip()
                    val remaining = byteBuffer.remaining()
                    if (output.size() + remaining > MAX_FETCH_BYTES) {
                        if (completed.compareAndSet(false, true)) {
                            cont.resumeWithException(IOException("Response exceeded size limit"))
                        }
                        request.cancel()
                        return
                    }
                    val chunk = ByteArray(remaining)
                    byteBuffer.get(chunk)
                    output.write(chunk)
                    byteBuffer.clear()
                    request.read(byteBuffer)
                }

                override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
                    if (completed.compareAndSet(false, true)) {
                        cont.resume(HttpResult(status, output.toString("UTF-8"), responseHeaders, finalUrl))
                    }
                }

                override fun onFailed(
                    request: UrlRequest,
                    info: UrlResponseInfo?,
                    error: CronetException,
                ) {
                    if (completed.compareAndSet(false, true)) {
                        cont.resumeWithException(error)
                    }
                }

                override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                    // Cancellation is handled by the coroutine.
                }
            }

            val builder = cronet.newUrlRequestBuilder(url, callback, apiExecutor)
                .setHttpMethod(method)

            val blocked = setOf("connection", "host", "content-length", "accept-encoding", "transfer-encoding")
            headers.forEach { (name, value) ->
                if (name.lowercase() !in blocked && value.isNotBlank()) {
                    runCatching { builder.addHeader(name, value) }
                }
            }
            // Providers already send a UA tuned for their CDN; a second
            // User-Agent header makes the request ambiguous.
            if (!userAgent.isNullOrBlank() && !headers.hasHeader("User-Agent")) {
                runCatching { builder.addHeader("User-Agent", userAgent) }
            }
            if (body != null) {
                builder.setUploadDataProvider(
                    org.chromium.net.UploadDataProviders.create(body.toByteArray()),
                    apiExecutor,
                )
            }

            val request = builder.build()
            cont.invokeOnCancellation { runCatching { request.cancel() } }
            request.start()
        }
    }

    /**
     * Checks a media URL without downloading it: sends a one-byte ranged GET and
     * cancels as soon as the headers arrive. Returns the HTTP status, or -1 when
     * the host is unreachable.
     */
    suspend fun probe(
        url: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String? = null,
        timeoutMs: Long = 12_000,
    ): Int = probeResponse(url, headers, userAgent, timeoutMs)?.code ?: -1

    /** Same probe, but keeps the response headers so callers can inspect them. */
    suspend fun probeResponse(
        url: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String? = null,
        timeoutMs: Long = 12_000,
        range: String? = "bytes=0-0",
    ): Probe? = withTimeoutOrNull(timeoutMs) {
        val cronet = engine ?: return@withTimeoutOrNull null
        suspendCancellableCoroutine { cont ->
            // Callbacks arrive on Cronet's thread while a timeout cancels the
            // request from another, so settling has to be atomic.
            val settled = AtomicBoolean(false)

            fun probeOf(info: UrlResponseInfo): Probe = Probe(
                code = info.httpStatusCode,
                headers = info.allHeaders.mapValues { it.value.firstOrNull().orEmpty() },
            )

            fun settle(probe: Probe) {
                if (settled.compareAndSet(false, true)) cont.resume(probe)
            }

            val callback = object : UrlRequest.Callback() {
                private var redirects = 0

                override fun onRedirectReceived(
                    request: UrlRequest,
                    info: UrlResponseInfo,
                    newLocationUrl: String,
                ) {
                    if (isAllowedRedirect(newLocationUrl, ++redirects)) {
                        request.followRedirect()
                    } else {
                        if (settled.compareAndSet(false, true)) {
                            cont.resumeWithException(IOException("Blocked unsafe redirect"))
                        }
                        request.cancel()
                    }
                }

                override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
                    settle(probeOf(info))
                    request.cancel()
                }

                override fun onReadCompleted(
                    request: UrlRequest,
                    info: UrlResponseInfo,
                    byteBuffer: ByteBuffer,
                ) {
                    // The request is cancelled before any body is consumed.
                }

                override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
                    settle(probeOf(info))
                }

                override fun onFailed(
                    request: UrlRequest,
                    info: UrlResponseInfo?,
                    error: CronetException,
                ) {
                    if (settled.compareAndSet(false, true)) cont.resumeWithException(error)
                }

                override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                    settle(Probe(-1, emptyMap()))
                }
            }

            val builder = cronet.newUrlRequestBuilder(url, callback, apiExecutor)
                .setHttpMethod("GET")
            val blocked = setOf("connection", "host", "content-length", "accept-encoding", "transfer-encoding")
            headers.forEach { (name, value) ->
                if (name.lowercase() !in blocked && value.isNotBlank()) {
                    runCatching { builder.addHeader(name, value) }
                }
            }
            if (!range.isNullOrBlank() && !headers.hasHeader("Range")) {
                runCatching { builder.addHeader("Range", range) }
            }
            if (!userAgent.isNullOrBlank() && !headers.hasHeader("User-Agent")) {
                runCatching { builder.addHeader("User-Agent", userAgent) }
            }

            val request = builder.build()
            cont.invokeOnCancellation { runCatching { request.cancel() } }
            request.start()
        }
    }

    /**
     * Streams [url] straight into [target], appending from [startOffset] so a
     * paused download continues at the exact byte. Runs on Cronet because the
     * media CDNs reject OkHttp's TLS fingerprint with 429/404.
     */
    suspend fun downloadTo(
        url: String,
        target: File,
        startOffset: Long,
        headers: Map<String, String> = emptyMap(),
        userAgent: String? = null,
        onProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
    ): Long = suspendCancellableCoroutine<Long> { cont ->
        val cronet = engine
        if (cronet == null) {
            cont.resumeWithException(IOException("Network engine not ready"))
            return@suspendCancellableCoroutine
        }

        val raf = RandomAccessFile(target, "rw")
        var written = startOffset
        var total = 0L
        val buffer = ByteBuffer.allocateDirect(160 * 1024)
        val done = AtomicBoolean(false)

        fun fail(error: Throwable) {
            if (done.compareAndSet(false, true)) {
                runCatching { raf.close() }
                cont.resumeWithException(error)
            }
        }

        fun succeed() {
            if (done.compareAndSet(false, true)) {
                runCatching { raf.close() }
                cont.resume(written)
            }
        }

        val callback = object : UrlRequest.Callback() {
            private var redirects = 0

            override fun onRedirectReceived(
                req: UrlRequest,
                info: UrlResponseInfo,
                newLocationUrl: String,
            ) {
                if (isAllowedRedirect(newLocationUrl, ++redirects)) {
                    req.followRedirect()
                } else {
                    fail(IOException("Blocked unsafe redirect"))
                    req.cancel()
                }
            }

            override fun onResponseStarted(req: UrlRequest, info: UrlResponseInfo) {
                val code = info.httpStatusCode
                if (code !in 200..299) {
                    // Settle before cancelling: cancel() fires onCanceled, which
                    // would otherwise win the race and leave the coroutine
                    // suspended with no result.
                    fail(HttpStatusException(code))
                    req.cancel()
                    return
                }
                total = when {
                    code == 206 -> headerOf(info, "content-range")
                        ?.substringAfter('/', "")
                        ?.trim()
                        ?.toLongOrNull() ?: 0L
                    else -> headerOf(info, "content-length")?.trim()?.toLongOrNull() ?: 0L
                }
                try {
                    if (code != 206 && startOffset > 0) {
                        // Server ignored our Range header, so the body starts at 0.
                        raf.setLength(0)
                        raf.seek(0)
                        written = 0
                    } else {
                        raf.seek(startOffset)
                    }
                } catch (t: Throwable) {
                    fail(t)
                    req.cancel()
                    return
                }
                onProgress(written, total)
                req.read(buffer)
            }

            override fun onReadCompleted(
                req: UrlRequest,
                info: UrlResponseInfo,
                byteBuffer: ByteBuffer,
            ) {
                byteBuffer.flip()
                try {
                    if (byteBuffer.hasRemaining()) {
                        val chunk = ByteArray(byteBuffer.remaining())
                        byteBuffer.get(chunk)
                        raf.write(chunk)
                        written += chunk.size
                    }
                    byteBuffer.clear()
                } catch (t: Throwable) {
                    fail(t)
                    req.cancel()
                    return
                }
                onProgress(written, total)
                req.read(byteBuffer)
            }

            override fun onSucceeded(req: UrlRequest, info: UrlResponseInfo) {
                if (total > 0 && written < total) {
                    fail(IOException("Connection closed early ($written/$total)"))
                } else {
                    succeed()
                }
            }

            override fun onFailed(req: UrlRequest, info: UrlResponseInfo?, error: CronetException) {
                fail(error)
            }

            override fun onCanceled(req: UrlRequest, info: UrlResponseInfo?) {
                // The coroutine is already cancelled, but the file handle still
                // has to be released.
                if (done.compareAndSet(false, true)) runCatching { raf.close() }
            }
        }

        val builder = cronet.newUrlRequestBuilder(url, callback, downloadExecutor)
            .setHttpMethod("GET")
        val blocked = setOf("connection", "host", "content-length", "accept-encoding", "transfer-encoding")
        headers.forEach { (name, value) ->
            if (name.lowercase() !in blocked && value.isNotBlank()) {
                runCatching { builder.addHeader(name, value) }
            }
        }
        // Only set a UA when asked: several media CDNs treat a browser UA as a
        // hotlink attempt and answer 428/429. A UA already supplied by the
        // source headers wins over the caller's default.
        if (!userAgent.isNullOrBlank() && !headers.hasHeader("User-Agent")) {
            runCatching { builder.addHeader("User-Agent", userAgent) }
        }

        val built = builder.build()
        cont.invokeOnCancellation { runCatching { built.cancel() } }
        // A request that never starts must still close the file handle; letting
        // start() throw out of the suspend block leaks the RandomAccessFile.
        runCatching { built.start() }.onFailure { fail(it) }
    }

    private fun headerOf(info: UrlResponseInfo, name: String): String? =
        info.allHeaders.entries.firstOrNull { it.key.equals(name, true) }?.value?.firstOrNull()
}

private fun Map<String, String>.hasHeader(name: String): Boolean =
    keys.any { it.equals(name, ignoreCase = true) }

/** Carries the HTTP status so callers can retry 429/503 instead of failing hard. */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** Status and headers from a header-only probe; keys are as the server sent them. */
data class Probe(val code: Int, val headers: Map<String, String>) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, true) }?.value
}
