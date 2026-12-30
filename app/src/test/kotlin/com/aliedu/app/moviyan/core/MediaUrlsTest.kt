package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUrlsTest {

    @Test
    fun validHttpOnlyAcceptsAbsoluteHttpUrlsWithHost() {
        assertNotNull(MediaUrls.validHttp("https://cdn.example.com/movie.mp4"))
        assertNotNull(MediaUrls.validHttp("http://cdn.example.com/movie.mp4"))
        assertNull(MediaUrls.validHttp(null))
        assertNull(MediaUrls.validHttp(""))
        assertNull(MediaUrls.validHttp("ftp://cdn.example.com/movie.mp4"))
        assertNull(MediaUrls.validHttp("javascript:alert(1)"))
        assertNull(MediaUrls.validHttp("/relative/movie.mp4"))
        assertNull(MediaUrls.validHttp("https:///mkvcinemas.cat/file"))
        assertNull(MediaUrls.validHttp("https://"))
    }

    @Test
    fun placeholderNoticeAndPreviewClipsAreRecognised() {
        assertTrue(MediaUrls.isPlaceholder("https://macdn.aoneroom.com/other/2026/10/10/clip.mp4"))
        assertTrue(MediaUrls.isPlaceholder("https://cdn.example.com/notice.mp4"))
        assertTrue(MediaUrls.isPlaceholder("https://cdn.example.com/9a0461bc39da389663bf3dbb17091d3f.mp4"))
        assertFalse(MediaUrls.isPlaceholder("https://bcdn.hakunaymatata.com/resource/h265/abc.mp4"))

        // Preview clips are tiny or live under /preview/.
        assertTrue(MediaUrls.isPreviewClip("https://cdn.example.com/preview/abc.mp4", 0, 0))
        assertTrue(MediaUrls.isPreviewClip("https://macdn.aoneroom.com/other/abc.mp4", 23, 8887))
        assertTrue(MediaUrls.isPreviewClip("https://cdn.example.com/movie.mp4", 23, 7200))
        assertFalse(MediaUrls.isPreviewClip("https://cdn.example.com/movie.mp4", 7100, 7200))
        assertFalse(MediaUrls.isPreviewClip("https://cdn.example.com/episode.mp4", 300, 600))
        assertFalse(MediaUrls.isPreviewClip("https://cdn.example.com/movie.mp4", 0, 7200))
    }

    @Test
    fun directMediaRejectsHtmlPhpAndPreviewPlaceholders() {
        assertNull(MediaUrls.directMedia("https://example.com/review.html"))
        assertNull(MediaUrls.directMedia("https://example.com/review.htm?x=1"))
        assertNull(MediaUrls.directMedia("https://example.com/download.php?id=1"))
        assertNull(MediaUrls.directMedia("https://macdn.aoneroom.com/other/2026/10/10/abc.mp4"))
        assertNull(MediaUrls.directMedia("https://example.com/notice.mp4"))
        assertNull(MediaUrls.directMedia("https:///mkvcinemas.cat/file"))

        assertEquals(
            "https://bcdn.hakunaymatata.com/resource/h265/abc.mp4?sign=x",
            MediaUrls.directMedia("https://bcdn.hakunaymatata.com/resource/h265/abc.mp4?sign=x"),
        )
        assertEquals(
            "https://cdn.example.com/stream/index.mpd",
            MediaUrls.directMedia("https://cdn.example.com/stream/index.mpd"),
        )
    }

    @Test
    fun looksLikeMediaFileRejectsReviewLandingPagesAndAcceptsResources() {
        // MovieBox's resourceDetectors sometimes point at review pages with
        // `https:///` or a `.html-...` slug. They must never reach ExoPlayer.
        assertNull(MediaUrls.looksLikeMediaFile("https://www.fzmovies.cms/tv-MobLand_1_1_1080P-.html-tran-audio-channel"))
        assertNull(MediaUrls.looksLikeMediaFile("https://example.com/movie-review"))
        assertNull(MediaUrls.looksLikeMediaFile("https:///mkvcinemas.cat/abc/Interstellar-480P-h265"))

        assertNotNull(MediaUrls.looksLikeMediaFile("https://cdn.example.com/film.mp4"))
        assertNotNull(MediaUrls.looksLikeMediaFile("https://cdn.example.com/master.m3u8"))
        assertNotNull(MediaUrls.looksLikeMediaFile("https://bcdn.hakunaymatata.com/resource/h265/abc"))
        assertNotNull(MediaUrls.looksLikeMediaFile("https://pixeldrain.com/api/file/abc?download"))
        assertNotNull(MediaUrls.looksLikeMediaFile("https://index.jiomedia.workers.dev/abc/file"))
    }

    @Test
    fun runtimeSecondsParsesProviderFormats() {
        assertEquals(8880L, MediaUrls.runtimeSeconds("8880"))
        assertEquals(8880L, MediaUrls.runtimeSeconds("2h 28m"))
        assertEquals(8890L, MediaUrls.runtimeSeconds("2h 28m 10s"))
        assertEquals(8880L, MediaUrls.runtimeSeconds("148 min"))
        assertEquals(148L, MediaUrls.runtimeSeconds("148"))
        assertEquals(0L, MediaUrls.runtimeSeconds("0"))
        assertEquals(0L, MediaUrls.runtimeSeconds(""))
        assertEquals(0L, MediaUrls.runtimeSeconds(null))
    }

    @Test
    fun mimeHintPrefersManifestExtensionThenContentType() {
        assertEquals("application/dash+xml", MediaUrls.mimeHint("https://cdn.example.com/index.mpd?sign=1"))
        assertEquals("application/x-mpegURL", MediaUrls.mimeHint("https://cdn.example.com/master.m3u8"))
        assertEquals("video/mp4", MediaUrls.mimeHint("https://cdn.example.com/file", "video/mp4; charset=utf-8"))
        assertNull(MediaUrls.mimeHint("https://cdn.example.com/file", "application/octet-stream"))
        assertNull(MediaUrls.mimeHint("https://cdn.example.com/file"))
        assertNull(MediaUrls.mimeHint("https://cdn.example.com/file", "text/html; charset=utf-8"))
        assertEquals("video/x-matroska", MediaUrls.mimeHint("https://cdn.example.com/a.mkv.zip", "video/x-matroska"))
        // Pixeldrain returns video/matroska; Media3 only knows the canonical
        // video/x-matroska constant and failed to detect the container.
        assertEquals("video/x-matroska", MediaUrls.mimeHint("https://pixeldrain.com/api/file/abc", "video/matroska"))
        assertEquals("video/x-matroska", MediaUrls.mimeHint("https://cdn.example.com/file", "application/x-matroska"))
        assertEquals("video/x-matroska", MediaUrls.normalizeMimeType("video/matroska"))
        assertEquals("video/x-matroska", MediaUrls.normalizeMimeType("video/x-matroska"))
        assertEquals("application/x-mpegURL", MediaUrls.normalizeMimeType("application/vnd.apple.mpegurl"))
        assertNull(MediaUrls.normalizeMimeType(" "))
    }

    @Test
    fun playableContentTypeRejectsHtmlAndImages() {
        assertFalse(MediaUrls.looksPlayableContentType("text/html; charset=utf-8"))
        assertFalse(MediaUrls.looksPlayableContentType("image/webp"))
        assertFalse(MediaUrls.looksPlayableContentType("application/zip"))
        assertTrue(MediaUrls.looksPlayableContentType("video/mp4"))
        assertTrue(MediaUrls.looksPlayableContentType("video/x-matroska"))
        assertTrue(MediaUrls.looksPlayableContentType("application/octet-stream"))
    }

    @Test
    fun validHttpNormalisesTboxUrlWithSpaces() {
        val url = MediaUrls.validHttp(
            "https://ddl2.example.workers.dev/123/Avatar (2009) [Hindi].mkv.zip",
        )
        assertNotNull(url)
        assertTrue(url!!.contains("Avatar%20(2009)"))
        assertTrue(url.endsWith(".mkv.zip"))
    }
}
