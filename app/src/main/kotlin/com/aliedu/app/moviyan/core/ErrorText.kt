package com.aliedu.app.moviyan.core

/**
 * Single place that turns an exception, an HTTP failure or a playback error code
 * into copy a person can read. Nothing technical ever reaches the screen: no
 * hostnames, no stack traces, no error codes.
 */
object ErrorText {

    const val OFFLINE = "You're offline. Check your connection and try again."
    const val TIMEOUT = "The server is taking too long to answer. Try again in a moment."
    const val BLOCKED = "This source isn't responding right now. Try another one."
    const val EMPTY = "Nothing came back from the providers. Pull down to refresh."
    const val GENERIC = "Something went wrong. Please try again."
    const val NO_SOURCES = "No working sources for this title yet."
    const val SOURCE_FAILED = "This source couldn't be opened. Try another mirror."
    const val PLAYBACK = "This stream stopped unexpectedly. Try another source."
    const val PLAYBACK_FORMAT = "This file isn't supported on this device. Try another source."

    private val offlineHints = listOf(
        "unable to resolve host",
        "unknownhost",
        "no address associated",
        "network is unreachable",
        "failed to connect",
        "connection refused",
        "econnrefused",
        "enotfound",
        "no internet",
        "offline",
    )

    private val timeoutHints = listOf(
        "timeout",
        "timed out",
        "time out",
        "deadline",
    )

    private val formatHints = listOf(
        "decoder",
        "decoding",
        "unsupported",
        "codec",
        "format",
    )

    /** Friendly copy for anything thrown while talking to a provider. */
    fun of(error: Throwable?): String = when (error) {
        // Types first: UnknownHostException often carries only a hostname as
        // its message, which the keyword scan below would miss.
        is java.net.UnknownHostException,
        is java.net.ConnectException,
        is java.net.NoRouteToHostException,
        is java.net.PortUnreachableException -> OFFLINE

        is java.net.SocketTimeoutException,
        is java.util.concurrent.TimeoutException -> TIMEOUT

        else -> of(error?.message)
    }

    /** Friendly copy for a raw message or an HTTP status string. */
    fun of(raw: String?): String {
        val text = raw?.lowercase().orEmpty()
        if (text.isBlank()) return GENERIC
        if (offlineHints.any { it in text }) return OFFLINE
        if (timeoutHints.any { it in text }) return TIMEOUT
        if (formatHints.any { it in text }) return PLAYBACK_FORMAT
        if (Regex("\\b(4\\d\\d|5\\d\\d)\\b").containsMatchIn(text)) return BLOCKED
        return GENERIC
    }

    /** One-line status for a provider that failed, used in source lists. */
    fun short(raw: String?): String {
        val text = raw?.lowercase().orEmpty()
        return when {
            offlineHints.any { it in text } -> "needs a connection"
            timeoutHints.any { it in text } -> "timed out"
            else -> "unavailable"
        }
    }
}
