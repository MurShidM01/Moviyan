package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSelectionTest {

    private fun release(
        filename: String,
        quality: String,
        codec: String?,
        size: Long = 1_000L,
    ) = Release(
        provider = ProviderKind.FOURKHDHUB,
        filename = filename,
        quality = quality,
        codec = codec,
        sizeBytes = size,
    )

    @Test
    fun autoAvoids4kHevcWhenH264IsAvailable() {
        val releases = listOf(
            release("Film 2160p DV HDR HEVC.mkv", "2160p", "HEVC", 60_000_000_000L),
            release("Film 1080p x264.mkv", "1080p", "H.264", 4_000_000_000L),
        )
        val chosen = PlaybackSelection.choose(
            releases,
            "auto",
            setOf(PlaybackSelection.VIDEO_H264, PlaybackSelection.VIDEO_HEVC),
        )
        assertEquals("1080p", chosen?.quality)
        assertEquals("H.264", chosen?.codec)
    }

    @Test
    fun unsupportedHevcRankNeverBeatsCompatibleH264() {
        val releases = listOf(
            release("Film 2160p HEVC.mkv", "2160p", "HEVC"),
            release("Film 720p x264.mkv", "720p", "H.264"),
        )
        val chosen = PlaybackSelection.choose(
            releases,
            "auto",
            setOf(PlaybackSelection.VIDEO_H264),
        )
        assertEquals("720p", chosen?.quality)
    }

    @Test
    fun preferredQualityFallsBackWhenOnlyUnsupportedCodecExists() {
        val releases = listOf(
            release("Film 2160p HEVC.mkv", "2160p", "HEVC"),
            release("Film 1080p x264.mkv", "1080p", "H.264"),
        )
        val chosen = PlaybackSelection.choose(
            releases,
            "2160p",
            setOf(PlaybackSelection.VIDEO_H264),
        )
        assertEquals("1080p", chosen?.quality)
    }

    @Test
    fun preferredQualityIsHonouredWhenSupported() {
        val releases = listOf(
            release("Film 2160p HEVC.mkv", "2160p", "HEVC"),
            release("Film 1080p x264.mkv", "1080p", "H.264"),
        )
        val chosen = PlaybackSelection.choose(
            releases,
            "2160p",
            setOf(PlaybackSelection.VIDEO_H264, PlaybackSelection.VIDEO_HEVC),
        )
        assertEquals("2160p", chosen?.quality)
    }

    @Test
    fun previewPicksLightestCompatibleSource() {
        val releases = listOf(
            release("Film 1080p HEVC.mkv", "1080p", "HEVC"),
            release("Film 480p x264.mkv", "480p", "H.264"),
            release("Film 720p HEVC.mkv", "720p", "HEVC"),
        )
        val chosen = PlaybackSelection.chooseLightest(releases, setOf(PlaybackSelection.VIDEO_H264))
        assertEquals("480p", chosen?.quality)
    }

    @Test
    fun rankedKeepsPreferredCompatibleQualityFirstThenOtherFallbacks() {
        val releases = listOf(
            release("Film 2160p HEVC.mkv", "2160p", "HEVC"),
            release("Film 1080p x264.mkv", "1080p", "H.264"),
            release("Film 720p x264.mkv", "720p", "H.264"),
        )
        val ranked = PlaybackSelection.ranked(
            releases,
            "1080p",
            setOf(PlaybackSelection.VIDEO_H264, PlaybackSelection.VIDEO_HEVC),
        )
        assertEquals(
            listOf("1080p", "720p", "2160p"),
            ranked.map { it.quality },
        )
    }

    @Test
    fun codecParserRecognisesDottedCodecNames() {
        assertEquals("H.264", Text.codec("Movie 1080p H.264 AVC.mkv"))
        assertEquals("HEVC", Text.codec("Movie 2160p H.265 10bit.mkv"))
        assertEquals("AV1", Text.codec("Movie 1080p AV1.mkv"))
    }
}
