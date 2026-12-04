package com.aliedu.app.moviyan.core

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object Net {
    /** Neutral player UA: media CDNs reject browser UAs with 428/429. */
    const val MEDIA_UA = "ExoPlayerLib/1.5.1"

    const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Mobile Safari/537.36"

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** OkHttp remains for image loading fallbacks and as a secondary stack. */
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    fun init(context: Context) {
        CronetNet.init(context)
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        ua: String = BROWSER_UA,
        timeoutMs: Long = 30_000,
    ): HttpResult = CronetNet.fetch(url, "GET", null, headers, ua, timeoutMs)

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        ua: String = BROWSER_UA,
        timeoutMs: Long = 30_000,
    ): String = get(url, headers, ua, timeoutMs).bodyOrThrow()

    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        ua: String = BROWSER_UA,
        timeoutMs: Long = 30_000,
    ): HttpResult = CronetNet.fetch(url, "POST", body, headers, ua, timeoutMs)
}

fun JsonElement.str(key: String): String? =
    (this as? JsonObject)?.get(key)?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
        ?.takeIf { it.isNotBlank() && it != "null" }

fun JsonElement.obj(key: String): JsonObject? =
    (this as? JsonObject)?.get(key)?.let { runCatching { it.jsonObject }.getOrNull() }

fun JsonElement.long(key: String): Long? =
    (this as? JsonObject)?.get(key)?.let { runCatching { it.jsonPrimitive.content.toLong() }.getOrNull() }

fun JsonElement.int(key: String): Int? = long(key)?.toInt()

fun JsonElement.bool(key: String): Boolean? =
    (this as? JsonObject)?.get(key)?.let { runCatching { it.jsonPrimitive.content.toBoolean() }.getOrNull() }

fun JsonElement.array(key: String): List<JsonElement> =
    (this as? JsonObject)?.get(key)?.let { runCatching { it as JsonArray }.getOrNull() }
        ?.toList() ?: emptyList()

fun JsonElement.double(key: String): Double? =
    (this as? JsonObject)?.get(key)?.let { runCatching { it.jsonPrimitive.content.toDouble() }.getOrNull() }
