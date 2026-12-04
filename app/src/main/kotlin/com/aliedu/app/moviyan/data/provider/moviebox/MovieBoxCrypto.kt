package com.aliedu.app.moviyan.data.provider.moviebox

import android.util.Base64
import com.aliedu.app.moviyan.core.Net
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * Port of the MovieBox request-signing scheme (x-tr-signature / x-client-token / x-client-build).
 */
object MovieBoxCrypto {
    private val SECRET = byteArrayOf(
        0xEF.toByte(), 0xA8.toByte(), 0x91.toByte(), 0x97.toByte(), 0x4E, 0xEC.toByte(), 0xD3.toByte(),
        0x14, 0x8D.toByte(), 0xF6.toByte(), 0x3A, 0xA6.toByte(), 0x11, 0x60, 0x2D, 0xEF.toByte(),
        0xD1.toByte(), 0x01, 0x25, 0x9B.toByte(), 0xA5.toByte(), 0x21, 0x02, 0x2C, 0x57, 0xAE.toByte(),
        0x05, 0x66, 0xBD.toByte(), 0x8E.toByte(),
    )

    private const val CERT_SHA256 = "03d4b741632d136bc23e2de4c6adcdb7712f1980b619c183221801730bbd0410"
    private const val SALT = "oneroom"
    private const val MAX_BODY = 102_400

    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes)
            .joinToString("") { String.format(Locale.US, "%02x", it) }

    fun md5Hex(text: String): String = md5Hex(text.toByteArray(Charsets.UTF_8))

    fun clientToken(ts: Long): String {
        val tsStr = ts.toString()
        return "$tsStr,${md5Hex(tsStr.reversed())}"
    }

    fun buildTag(ts: Long, randPart: Int): String {
        val stamp = buildString {
            append(ts / 1000)
            // Locale.US matters: some locales format %d with non-ASCII digits,
            // which would produce a signature the server cannot verify.
            append(String.format(Locale.US, "%03d", ts % 1000))
            append("000")
            append(randPart)
        }
        return "$stamp.${md5Hex(CERT_SHA256 + SALT + stamp)}"
    }

    fun buildTag(ts: Long): String = buildTag(ts, Random.nextInt(1000))

    private fun sortedQuery(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return ""
        if (parsed.querySize == 0) return ""
        return parsed.queryParameterNames.sorted().flatMap { name ->
            parsed.queryParameterValues(name).map { "$name=$it" }
        }.joinToString("&")
    }

    fun canonical(
        method: String,
        accept: String?,
        contentType: String?,
        url: String,
        body: String?,
        ts: Long,
    ): String {
        val parsed = url.toHttpUrlOrNull()
        val canonicalUrl = if (parsed != null) {
            val q = sortedQuery(url)
            if (q.isEmpty()) parsed.encodedPath else "${parsed.encodedPath}?$q"
        } else url

        var bodyHash = ""
        var bodyLength = ""
        if (body != null) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            bodyLength = bytes.size.toString()
            val truncated = if (bytes.size > MAX_BODY) bytes.copyOf(MAX_BODY) else bytes
            bodyHash = md5Hex(truncated)
        }

        return listOf(
            method.uppercase(),
            accept ?: "",
            contentType ?: "",
            bodyLength,
            ts.toString(),
            bodyHash,
            canonicalUrl,
        ).joinToString("\n")
    }

    fun signature(
        method: String,
        accept: String?,
        contentType: String?,
        url: String,
        body: String?,
        ts: Long,
    ): String {
        val canonical = canonical(method, accept, contentType, url, body, ts)
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(SECRET, "HmacMD5"))
        val digest = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
        return "$ts|2|${Base64.encodeToString(digest, Base64.NO_WRAP)}"
    }

    private val devices = listOf(
        Triple("23078RKD5C", "Redmi", "13"),
        Triple("2201117TY", "Redmi", "12"),
        Triple("22101316G", "Redmi", "13"),
        Triple("21121210G", "Redmi", "11"),
        Triple("M2012K11AG", "Xiaomi", "12"),
        Triple("M2007J20CG", "Redmi", "10"),
    )
    private val versions = listOf(50020117, 50020118, 50020119, 50020120, 50020121)
    private val timezones = listOf("Asia/Kolkata", "Asia/Shanghai", "Asia/Tokyo", "America/New_York", "Europe/London")

    fun randomHex(len: Int): String = buildString {
        repeat(len) { append("0123456789abcdef"[Random.nextInt(16)]) }
    }

    private fun uuid(): String =
        "${randomHex(8)}-${randomHex(4)}-${randomHex(4)}-${randomHex(4)}-${randomHex(12)}"

    data class Identity(val userAgent: String, val clientInfo: String, val ip: String)

    fun identity(): Identity {
        val (model, brand, android) = devices.random()
        val code = versions.random()
        val tz = timezones.random()
        val ua = "com.community.oneroom/$code (Linux; U; Android $android; en_US; $model; " +
            "Build/PQ3A.190605.03081104; Cronet/135.0.7012.3)"
        val info = """{"package_name":"com.community.oneroom","version_name":"4.0.01.0813.03","version_code":$code,"os":"android","os_version":"$android","install_ch":"ps","device_id":"${randomHex(32)}","install_store":"ps","gaid":"${uuid()}","brand":"$brand","model":"$model","system_language":"en","net":"NETWORK_WIFI","region":"US","timezone":"$tz","sp_code":"40401","X-Play-Mode":"2"}"""
        val prefixes = listOf("103.241", "49.36", "117.195", "106.198", "122.162", "157.32", "182.70")
        val ip = "${prefixes.random()}.${Random.nextInt(1, 254)}.${Random.nextInt(1, 254)}"
        return Identity(ua, info, ip)
    }

    fun headers(
        method: String,
        url: String,
        body: String?,
        authToken: String?,
        identity: Identity,
        ts: Long = System.currentTimeMillis(),
    ): Map<String, String> {
        val buildTag = buildTag(ts)
        val taggedInfo = identity.clientInfo.dropLast(1) + ",\"X-Client-Build\":\"$buildTag\"}"

        val headers = linkedMapOf(
            "User-Agent" to identity.userAgent,
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "Connection" to "keep-alive",
            "x-client-token" to clientToken(ts),
            "x-tr-signature" to signature(method, "application/json", "application/json", url, body, ts),
            "x-client-build" to buildTag,
            "x-client-info" to taggedInfo,
            "x-client-status" to "0",
            "x-forwarded-for" to identity.ip,
        )
        if (!authToken.isNullOrBlank()) headers["Authorization"] = "Bearer $authToken"
        return headers
    }
}
