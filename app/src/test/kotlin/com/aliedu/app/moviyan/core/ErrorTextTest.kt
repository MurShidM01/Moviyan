package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ErrorTextTest {

    @Test
    fun `dns failures read as offline`() {
        val error = java.net.UnknownHostException("api.github.com")
        assertEquals(ErrorText.OFFLINE, ErrorText.of(error))
        assertEquals(
            ErrorText.OFFLINE,
            ErrorText.of("Unable to resolve host \"api.github.com\": No address associated with hostname"),
        )
    }

    @Test
    fun `timeouts have their own sentence`() {
        assertEquals(ErrorText.TIMEOUT, ErrorText.of(java.net.SocketTimeoutException("Read timed out")))
    }

    @Test
    fun `http status never leaks into copy`() {
        val text = ErrorText.of("HTTP 503 Service Unavailable")
        assertEquals(ErrorText.BLOCKED, text)
        assertFalse(text.contains("503"))
    }

    @Test
    fun `unknown failures stay generic`() {
        assertEquals(ErrorText.GENERIC, ErrorText.of("something odd"))
        assertEquals(ErrorText.GENERIC, ErrorText.of(null as String?))
    }

    @Test
    fun `release tags compare like version codes`() {
        assertEquals(2026113000, Updates.codeOf("v2026.11.30"))
        assertEquals(2026120100, Updates.codeOf("2026.12.01"))
        assertEquals(0, Updates.codeOf("nightly"))
    }
}
