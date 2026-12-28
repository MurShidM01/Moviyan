package com.aliedu.app.moviyan.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPolicyTest {

    @Test
    fun parsesContentRangeTotals() {
        assertEquals(1_500L, parseContentRangeTotal("bytes 100-199/1500"))
        assertEquals(1_500L, parseContentRangeTotal("bytes */1500"))
        assertNull(parseContentRangeTotal("bytes */"))
        assertNull(parseContentRangeTotal("bytes 0-0/*"))
        assertNull(parseContentRangeTotal("garbage"))
    }

    @Test
    fun authoritativeTotalUsesRangeOrFullLength() {
        assertEquals(900L, authoritativeServerTotal(206, "bytes 100-199/900", "100"))
        assertEquals(900L, authoritativeServerTotal(200, null, "900"))
        // A 416 body's Content-Length is the error page, never the media size.
        assertEquals(900L, authoritativeServerTotal(416, "bytes */900", "42"))
        assertNull(authoritativeServerTotal(416, null, "42"))
    }

    @Test
    fun partialFileEqualUnderAndOverServerLength() {
        assertEquals(PartialDecision.COMPLETE, decidePartialCompletion(500, 500))
        assertEquals(PartialDecision.RESUME, decidePartialCompletion(500, 800))
        assertEquals(PartialDecision.RESTART, decidePartialCompletion(800, 500))
    }

    @Test
    fun unknownServerLengthNeverMarksComplete() {
        assertEquals(PartialDecision.RESUME, decidePartialCompletion(500, null))
        assertEquals(PartialDecision.RESUME, decidePartialCompletion(500, 0))
    }

    @Test
    fun writtenSizeCrossCheckCatchesTruncation() {
        assertFalse(isWrittenSizeComplete(99, 100))
        assertTrue(isWrittenSizeComplete(100, 100))
        assertTrue(isWrittenSizeComplete(101, 100))
        assertTrue(isWrittenSizeComplete(10, 0))
    }
}
