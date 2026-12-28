package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class HttpDateTest {

    @Test
    fun parsesRfc1123Date() {
        val raw = "Sun, 27 Dec 2026 12:34:56 GMT"
        val expected = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        assertEquals(expected, parseHttpDateMillis(raw))
    }

    @Test
    fun rejectsBlankAndGarbage() {
        assertNull(parseHttpDateMillis(null))
        assertNull(parseHttpDateMillis(""))
        assertNull(parseHttpDateMillis("not a date"))
    }

    @Test
    fun concurrentParsesAgreeWithReference() {
        val raw = "Sun, 27 Dec 2026 12:34:56 GMT"
        val expected = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        val threads = 8
        val perThread = 5_000
        val pool = Executors.newFixedThreadPool(threads)
        val failures = AtomicInteger(0)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        repeat(threads) {
            pool.execute {
                try {
                    start.await()
                    repeat(perThread) {
                        if (parseHttpDateMillis(raw) != expected) failures.incrementAndGet()
                    }
                } catch (_: Throwable) {
                    failures.incrementAndGet()
                } finally {
                    done.countDown()
                }
            }
        }
        start.countDown()
        done.await(30, TimeUnit.SECONDS)
        pool.shutdownNow()
        assertEquals(0, failures.get())
    }
}
