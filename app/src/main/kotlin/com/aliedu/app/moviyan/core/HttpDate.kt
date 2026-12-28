package com.aliedu.app.moviyan.core

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Parses an HTTP `Date` header into epoch milliseconds.
 *
 * `SimpleDateFormat` is not thread-safe, so a fresh immutable-per-call instance
 * is used instead of a shared field. MovieBox responses arrive concurrently
 * and each one feeds its Date header into clock-skew correction, which made a
 * shared formatter corrupt timestamps and trigger 407 Signature invalid errors.
 */
fun parseHttpDateMillis(raw: String?): Long? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return null
    val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("GMT")
        isLenient = false
    }
    return runCatching { format.parse(value)?.time }.getOrNull()
}
