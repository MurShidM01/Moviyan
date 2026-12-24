package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * Reads the newest GitHub release for the repository. Silent by design: no
 * network or a rate limit simply means "unknown", never an error dialog.
 */
object Updates {

    data class Asset(
        val name: String,
        val url: String,
        val size: Long,
    )

    data class Release(
        val version: String,
        val url: String,
        val title: String?,
        val publishedAt: String?,
        /** Release notes in Markdown, shown as the update changelog. */
        val body: String? = null,
        val assets: List<Asset> = emptyList(),
    )

    sealed interface Check {
        data class Found(val release: Release) : Check

        /** Repository is reachable but has no published release yet. */
        data object NoReleases : Check

        data object Failed : Check
    }

    suspend fun latest(): Check = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(BuildConfig.RELEASES_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Moviyan/${BuildConfig.VERSION_NAME}")
                .build()
            Net.client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> Check.NoReleases
                    !response.isSuccessful -> Check.Failed
                    else -> {
                        val body = response.body?.string().orEmpty()
                        val json = runCatching { Net.json.parseToJsonElement(body).jsonObject }.getOrNull()
                        val tag = json?.get("tag_name")?.jsonPrimitive?.content
                        if (tag.isNullOrBlank()) {
                            Check.Failed
                        } else {
                            Check.Found(
                                Release(
                                    version = tag,
                                    url = json["html_url"]?.jsonPrimitive?.content
                                        ?.let(::trustedReleaseUrl)
                                        ?: BuildConfig.GITHUB_RELEASES,
                                    title = json["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                                    publishedAt = json["published_at"]?.jsonPrimitive?.content,
                                    body = json["body"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                                    assets = parseAssets(json["assets"]),
                                )
                            )
                        }
                    }
                }
            }
        }.getOrElse { Check.Failed }
    }

    private fun trustedReleaseUrl(raw: String): String? {
        val parsed = raw.trim().toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        val host = parsed.host.lowercase()
        return if (host == "github.com" || host.endsWith(".github.com")) parsed.toString() else null
    }

    private val DATE_TAG = Regex("(\\d{4})\\D+(\\d{1,2})\\D+(\\d{1,2})")

    /**
     * "vYYYY.MM.DD" → YYYYMMDD, matching versionCode. Month and day are read
     * as numbers, otherwise an unpadded tag such as "v2026.12.4" would produce
     * a smaller code than the build it replaces.
     */
    fun codeOf(version: String): Int {
        val match = DATE_TAG.find(version)
        if (match != null) {
            val year = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val day = match.groupValues[3].toIntOrNull()
            if (year != null && month != null && day != null && month in 1..12 && day in 1..31) {
                return year * 10_000 + month * 100 + day
            }
        }
        val digits = version.filter { it.isDigit() }
        return if (digits.length == 8) digits.toIntOrNull() ?: 0 else 0
    }

    private fun parseAssets(element: JsonElement?): List<Asset> {
        val array = element as? JsonArray ?: return emptyList()
        return array.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val url = obj["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val size = obj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
            Asset(name, url, size)
        }
    }

    /**
     * Picks the APK that matches this phone, falling back to the universal
     * build and finally to any APK the release happens to carry.
     */
    fun apkFor(release: Release, abis: List<String>): Asset? {
        val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        val preferred = abis.mapNotNull { abi ->
            when {
                abi.startsWith("arm64") -> "arm64-v8a"
                abi.startsWith("armeabi") -> "armeabi-v7a"
                abi.startsWith("x86_64") -> "x86_64"
                abi.startsWith("x86") -> "x86"
                else -> null
            }
        }
        preferred.forEach { abi ->
            apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }?.let { return it }
        }
        return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.firstOrNull()
    }
}
