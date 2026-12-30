package com.aliedu.app.moviyan.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Shared URL and stream checks used by the source providers. Kept here so the
 * preview/placeholder rules that MovieBox and its mirrors share cannot drift
 * apart between providers.
 */
object MediaUrls {
    private val PLACEHOLDER_HASHES = listOf(
        "1c7de0bd3393702d9191801f15f88f8d",
        "9a0461bc39da389663bf3dbb17091d3f",
        "b164fbfb4347792950bdfbfb563d39d9",
    )

    private val HTTP_PREFIX = Regex("^https?://[^/?#\\s\\u0000-\\u001F]", RegexOption.IGNORE_CASE)

    /** Returns a normalized http(s) URL with a real host, or null. */
    fun validHttp(raw: String?): String? {
        val text = raw?.trim() ?: return null
        // OkHttp normalizes malformed authority slashes such as "https:///host/path"
        // into a valid-looking URL. Reject those before parsing.
        if (!HTTP_PREFIX.containsMatchIn(text)) return null
        val parsed = text.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.host.isBlank()) return null
        return parsed.toString()
    }

    /** Tiny notice/preview clips the catalogue inserts in place of real files. */
    fun isPlaceholder(url: String): Boolean {
        val lower = url.lowercase()
        if (PLACEHOLDER_HASHES.any { lower.contains(it) }) return true
        if (lower.contains("/notice.mp4")) return true
        if (lower.contains("macdn.aoneroom.com") && lower.contains("/other/")) return true
        return false
    }

    /**
     * A link that is likely to be a playable media/resource URL rather than an
     * HTML landing page. `https:///host/path` (empty host) and review pages
     * ending in `.html` are rejected.
     */
    fun directMedia(raw: String?): String? {
        val normalized = validHttp(raw) ?: return null
        if (isPlaceholder(normalized)) return null
        val url = normalized.toHttpUrlOrNull() ?: return null
        val path = url.encodedPath.lowercase()
        if (path.endsWith(".html") || path.endsWith(".htm") || path.contains(".html/")) return null
        if (path.endsWith(".php") || path.contains(".php/")) return null
        return normalized
    }

    /**
     * Stricter check for a URL that is only a fallback (`sourceUrl` in the
     * MovieBox detector list): external movie-review pages must not be treated
     * as video files just because they have no `.html` suffix.
     */
    fun looksLikeMediaFile(raw: String?): String? {
        val url = directMedia(raw) ?: return null
        val parsed = validHttp(url) ?: return null
        val path = parsed.toHttpUrlOrNull()?.encodedPath?.lowercase().orEmpty()
        val lower = parsed.lowercase()
        val mediaExt = listOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".m4v", ".m3u8", ".mpd", ".ts")
        return url.takeIf {
            mediaExt.any { ext -> path.endsWith(ext) } ||
                path.contains("/resource/") || path.contains("/dash/") ||
                path.contains("/hls/") || path.contains("/bt/") ||
                path.contains("/download/") || lower.contains("pixeldrain.") ||
                lower.contains("workers.dev/") || lower.contains("r2.dev/")
        }
    }

    fun isPreviewClip(url: String, durationSeconds: Long, runtimeSeconds: Long): Boolean {
        val path = url.substringBefore('?').lowercase()
        if (path.contains("/preview/")) return true
        if (isPlaceholder(url)) return true
        if (runtimeSeconds > 1800 && durationSeconds > 0 && durationSeconds < runtimeSeconds * 0.6) return true
        return false
    }

    /** Parses `8880`, `2h 28m`, `2h 28m 10s` or `148 min` into seconds. */
    fun runtimeSeconds(raw: String?): Long {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0
        // Providers send bare numeric durations as seconds.
        text.toLongOrNull()?.let { return if (it > 0) it else 0 }
        val hours = Regex("(\\d+(?:\\.\\d+)?)\\s*h", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val minutes = Regex("(\\d+(?:\\.\\d+)?)\\s*m(?:in)?", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val seconds = Regex("(\\d+(?:\\.\\d+)?)\\s*s(?:ec)?", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        return (hours * 3600 + minutes * 60 + seconds).toLong().coerceAtLeast(0)
    }

    /** True for headers that identify a playable media stream rather than an HTML page or archive. */
    fun looksPlayableContentType(contentType: String?): Boolean {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (type.isEmpty()) return true
        if (type.startsWith("video/")) return true
        if (type in setOf(
                "application/octet-stream",
                "binary/octet-stream",
                "application/x-matroska",
                "application/dash+xml",
                "application/vnd.apple.mpegurl",
                "application/x-mpegurl",
            )
        ) return true
        return false
    }

    fun mimeHint(url: String, contentType: String? = null): String? {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        when {
            path.endsWith(".mpd") -> return "application/dash+xml"
            path.endsWith(".m3u8") -> return "application/x-mpegURL"
        }
        val type = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return when {
            type.startsWith("video/") -> normalizeMimeType(type)
            type == "application/x-matroska" || type == "application/matroska" -> "video/x-matroska"
            else -> null
        }
    }

    /**
     * Media3 only recognises its canonical MIME constants. Several mirrors
     * (Pixeldrain, for example) answer with `video/matroska`, which is not a
     * Media3 constant, so passing it through as a MediaItem hint made an
     * otherwise valid MKV fail as an unsupported format. Normalise aliases to
     * the values Media3's extractors understand.
     */
    fun normalizeMimeType(raw: String?): String? {
        val type = raw?.substringBefore(';')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: return null
        return when (type) {
            "video/matroska", "video/x-mkv", "application/x-matroska", "application/matroska" ->
                "video/x-matroska"
            "application/x-mpegurl", "application/vnd.apple.mpegurl" -> "application/x-mpegURL"
            else -> type
        }
    }
}
