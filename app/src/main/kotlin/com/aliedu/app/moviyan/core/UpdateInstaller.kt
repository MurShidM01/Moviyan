package com.aliedu.app.moviyan.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.aliedu.app.moviyan.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Fetches a release APK into the app cache and hands it to the system
 * installer. Everything stays inside the app — no browser, no external
 * download manager.
 */
object UpdateInstaller {

    sealed interface Progress {
        data class Percent(val fraction: Float, val received: Long, val total: Long) : Progress
        data class Done(val file: File) : Progress
    }

    fun download(context: Context, version: String, asset: Updates.Asset): Flow<Progress> = flow {
        val target = fileFor(context, version, asset.name)
        val complete = target.isFile && target.length() > 0 &&
            (asset.size <= 0 || target.length() == asset.size)
        if (complete) {
            try {
                verifyUpdateApk(context, target)
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
            emit(Progress.Done(target))
            return@flow
        }
        target.delete()

        var currentUrl = asset.url
        checkDownloadUrl(currentUrl)

        val partial = File(target.path + ".part")
        partial.delete()

        var received = 0L
        var total = asset.size
        // A release APK can take longer than the API client's call timeout, so
        // downloads get their own client with no whole-call deadline. Disable
        // automatic redirects so every hop is validated before we connect.
        val client = Net.client.newBuilder()
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        var response: okhttp3.Response? = null
        var hops = 0
        while (true) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "Moviyan/${BuildConfig.VERSION_NAME}")
                .build()
            val candidate = client.newCall(request).execute()
            if (candidate.code in 300..399) {
                val location = candidate.header("Location")
                candidate.close()
                if (location.isNullOrBlank()) error("Update redirect was empty")
                if (++hops > MAX_REDIRECTS) error("Too many update redirects")
                val nextUrl = currentUrl.toHttpUrlOrNull()?.resolve(location)?.toString()
                    ?: error("Update redirect is not valid")
                checkDownloadUrl(nextUrl)
                currentUrl = nextUrl
                continue
            }
            response = candidate
            break
        }
        response.use { resp ->
            checkDownloadUrl(resp.request.url.toString())
            if (!resp.isSuccessful) error("Download failed (${resp.code})")
            val body = resp.body ?: error("Empty download")
            if (body.contentLength() > 0) total = body.contentLength()
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        received += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 120) {
                            lastEmit = now
                            emit(
                                Progress.Percent(
                                    fraction = if (total > 0) (received.toFloat() / total) else 0f,
                                    received = received,
                                    total = total,
                                )
                            )
                        }
                    }
                }
            }
        }

        if (partial.length() <= 0) {
            partial.delete()
            error("Download was empty")
        }
        // A truncated APK installs as "app not installed" with no explanation,
        // so refuse it here where the message can still be useful.
        if (total > 0 && received != total) {
            partial.delete()
            error("Download was incomplete")
        }
        if (!partial.renameTo(target)) {
            partial.copyTo(target, overwrite = true)
            partial.delete()
        }
        try {
            verifyUpdateApk(context, target)
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
        emit(Progress.Done(target))
    }.flowOn(Dispatchers.IO)

    /**
     * The APK must come from GitHub over HTTPS, carry this package name, be
     * signed by the same certificate as the installed app and be newer than
     * the running build. Without this check a tampered download could replace
     * the app with anything the installer accepts.
     */
    private fun verifyUpdateApk(context: Context, file: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        @Suppress("DEPRECATION")
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: error("Update package could not be read")
        if (archive.packageName != context.packageName) error("Update package is not for this app")

        val current = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
        } catch (t: Throwable) {
            error("Update package could not be verified")
        }
        val archiveSigners = signerDigests(archive)
        val currentSigners = signerDigests(current)
        if (archiveSigners.isEmpty() || archiveSigners != currentSigners) {
            error("Update package is not signed by this app")
        }

        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        val currentCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            current.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            current.versionCode.toLong()
        }
        if (archiveCode <= currentCode) error("Update package is not newer")
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { signing ->
                signing.apkContentsSigners.takeIf { it.isNotEmpty() }
                    ?: signing.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { String.format(Locale.US, "%02x", it) }
        }.toSet()
    }

    private fun checkDownloadUrl(url: String) {
        val parsed = url.toHttpUrlOrNull() ?: error("Update link is not valid")
        if (!parsed.isHttps) error("Update link is not secure")
        val host = parsed.host.lowercase()
        if (ALLOWED_HOSTS.none { host == it || host.endsWith(".$it") }) {
            error("Update link is not from GitHub")
        }
    }

    /** True when Android will let this app launch a package installer. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun requestInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun install(context: Context, file: File) {
        try {
            verifyUpdateApk(context, file)
        } catch (t: Throwable) {
            file.delete()
            throw t
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updates",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun fileFor(context: Context, version: String, assetName: String): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safe = assetName.replace(Regex("[^A-Za-z0-9._-]"), "_").replace("..", "_").trimStart('.')
            .ifBlank { "update.apk" }
        val tag = version.replace(Regex("[^A-Za-z0-9._-]"), "_").replace("..", "_").trimStart('.')
            .ifBlank { "latest" }
        val file = File(dir, "$tag-$safe")
        val rootPrefix = dir.canonicalPath + File.separator
        if (!file.canonicalPath.startsWith(rootPrefix)) {
            error("Update path is not valid")
        }
        return file
    }

    private const val MAX_REDIRECTS = 5

    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
}
