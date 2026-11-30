package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/**
 * Reads the newest GitHub release for the repository. Silent by design: no
 * network or a rate limit simply means "unknown", never an error dialog.
 */
object Updates {

    data class Release(
        val version: String,
        val url: String,
        val title: String?,
        val publishedAt: String?,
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
                                        ?: BuildConfig.GITHUB_RELEASES,
                                    title = json["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                                    publishedAt = json["published_at"]?.jsonPrimitive?.content,
                                )
                            )
                        }
                    }
                }
            }
        }.getOrElse { Check.Failed }
    }

    /** "v2026.11.30" → 20261130, so tags compare the same way as versionCode. */
    fun codeOf(version: String): Int =
        version.filter { it.isDigit() }.take(8).toIntOrNull() ?: 0
}
