package com.aliedu.app.moviyan.data.download

/**
 * Pure helpers for verifying a download against the server's authoritative
 * length. Kept separate so resume/completion edge cases can be unit-tested
 * without Cronet or Android.
 */
internal enum class PartialDecision {
    /** The partial file matches the server length exactly. */
    COMPLETE,

    /** Keep the partial file and fetch the remaining bytes with a Range. */
    RESUME,

    /** The partial file is longer than the object; discard it and start over. */
    RESTART,
}

/** Parses the total length from a Content-Range like `bytes a-b/total` or the 416 form. */
internal fun parseContentRangeTotal(raw: String?): Long? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return null
    val slash = value.lastIndexOf('/')
    if (slash < 0 || slash == value.lastIndex) return null
    return value.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
}

/**
 * Extracts the full object length from a probe response. A 206 carries the
 * total in Content-Range; a server that ignored Range answers 200 with the
 * whole object's Content-Length. Content-Length on a 416 is the error body,
 * not the media length, so it is never trusted.
 */
internal fun authoritativeServerTotal(
    code: Int,
    contentRange: String?,
    contentLength: String?,
): Long? {
    parseContentRangeTotal(contentRange)?.let { return it }
    if (code == 200) return contentLength?.trim()?.toLongOrNull()?.takeIf { it > 0L }
    return null
}

internal fun decidePartialCompletion(existing: Long, serverTotal: Long?): PartialDecision = when {
    serverTotal == null || serverTotal <= 0L -> PartialDecision.RESUME
    existing == serverTotal -> PartialDecision.COMPLETE
    existing < serverTotal -> PartialDecision.RESUME
    else -> PartialDecision.RESTART
}

/**
 * A positive expected length must not exceed the bytes actually written. A
 * larger write can happen when the expected value was only an API estimate and
 * the server omitted a length header, so it is not treated as truncation.
 */
internal fun isWrittenSizeComplete(written: Long, expectedTotal: Long): Boolean =
    expectedTotal <= 0L || written >= expectedTotal
