package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.Probe
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.SourceMirror
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FourKHdHubProviderSecurityTest {

    private val provider = FourKHdHubProvider()

    @Test
    fun rejectsPrivateLoopbackAndArchiveCandidates() {
        val rejected = listOf(
            "http://localhost/file.mp4",
            "http://127.0.0.1/file.mp4",
            "https://10.0.0.2/file.mp4",
            "https://172.16.5.4/file.mp4",
            "https://192.168.0.8/file.mp4",
            "https://169.254.169.254/latest/meta-data",
            "http://[::1]/file.mp4",
            "https://printer.local/file.mp4",
            "https://example.com/movie.zip",
            "https://example.com/movie.rar",
            "https://example.com/login.php",
            "https://hubcloud.example.com/abc",
            "ftp://example.com/file.mp4",
            "javascript:alert(1)",
        )
        rejected.forEach { assertNull("Expected rejected: $it", provider.validateUrl(it)) }
    }

    @Test
    fun acceptsPlayableDirectAndResolverDownloads() {
        assertEquals(
            "https://cdn.example.com/movie.mp4",
            provider.validateUrl("https://cdn.example.com/movie.mp4"),
        )
        assertEquals(
            "https://hubcloud.example.com/download/abc",
            provider.validateUrl("https://hubcloud.example.com/download/abc"),
        )
        // Resolver pages are followed during resolve(), never played directly.
        assertNull(provider.validateUrl("https://gamerxyt.com/hubcloud.php?host=hubcloud&id=x&token=y"))
        assertNull(provider.validateUrl("https://hubcloud.mov/drive/zd/Cog_token"))
    }

    @Test
    fun acceptsMediaPrefixedZipButStillRejectsOrdinaryZip() {
        val url = "https://ddl2.example.workers.dev/123/token::sig/Avatar (2009) [Hindi].mkv.zip"
        val normalized = provider.validateUrl(url)
        assertNotNull(normalized)
        assertTrue(normalized!!.endsWith(".mkv.zip"))
        assertTestReject("https://example.com/movie.zip")
        assertTestReject("https://example.com/Season 1.zip")
    }

    private fun assertTestReject(url: String) {
        assertNull("Expected rejected: $url", provider.validateUrl(url))
    }

    @Test
    fun resolveAcceptsTboxMediaZipOnlyWhenServerConfirmsVideo() = runBlocking {
        val url = "https://ddl2.example.workers.dev/123/token::sig/avatar.mkv.zip"
        val release = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Avatar 2160p HEVC.mkv",
            quality = "2160p",
            mirrors = listOf(SourceMirror("TBOX", url, direct = true)),
        )

        val htmlProvider = FourKHdHubProvider { _, _ ->
            Probe(200, mapOf("Content-Type" to "text/html; charset=utf-8"))
        }
        assertNull(htmlProvider.resolve(release))

        val forbidden = FourKHdHubProvider { _, _ ->
            Probe(403, mapOf("Content-Type" to "text/html"))
        }
        assertNull(forbidden.resolve(release))

        val zipBody = FourKHdHubProvider { _, _ ->
            Probe(206, mapOf("Content-Type" to "application/zip"))
        }
        assertNull(zipBody.resolve(release))

        val video = FourKHdHubProvider { _, _ ->
            Probe(206, mapOf("Content-Type" to "video/x-matroska"))
        }
        val source = video.resolve(release)
        assertNotNull(source)
        assertEquals(url, source?.url)
        assertEquals("video/x-matroska", source?.mimeHint)
        // Raw video is also fine for downloads; a real ZIP is only accepted by
        // the download resolver, where DownloadEngine unpacks the video entry.
        assertNotNull(video.resolveForDownload(release))

        val zipArchive = FourKHdHubProvider { _, _ ->
            Probe(206, mapOf("Content-Type" to "application/x-zip"))
        }
        assertNull(zipArchive.resolve(release))
        val download = zipArchive.resolveForDownload(release)
        assertNotNull(download)
        assertEquals(url, download?.url)
    }

    @Test
    fun resolvesPixeldrainVideoMatroskaAsCanonicalMime() = runBlocking {
        val url = "https://pixeldrain.com/api/file/X7MNbbb2?download"
        val release = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "The.Trust.2026.1080p.H.264.mkv",
            quality = "1080p",
            mirrors = listOf(SourceMirror("PixelDrain", url, direct = true)),
        )
        val provider = FourKHdHubProvider { _, _ ->
            Probe(206, mapOf("Content-Type" to "video/matroska"))
        }
        val source = provider.resolve(release)
        assertNotNull(source)
        assertEquals(url, source?.url)
        assertEquals("video/x-matroska", source?.mimeHint)
    }

    @Test
    fun resolveNeverProbesPrivateDirectMirrors() = runBlocking {
        val probed = mutableListOf<String>()
        val guarded = FourKHdHubProvider { url, _ ->
            probed += url
            Probe(200, mapOf("Content-Type" to "video/mp4"))
        }
        val release = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "film.mp4",
            mirrors = listOf(
                SourceMirror("metadata", "https://169.254.169.254/latest/meta-data", direct = true),
                SourceMirror("loopback", "http://127.0.0.1/private.mp4", direct = true),
                SourceMirror("archive", "https://cdn.example.com/film.zip", direct = true),
            ),
        )
        assertNull(guarded.resolve(release))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun resolveProbesValidatedPublicDirectMirror() = runBlocking {
        val probed = mutableListOf<String>()
        val guarded = FourKHdHubProvider { url, _ ->
            probed += url
            Probe(200, mapOf("Content-Type" to "video/mp4"))
        }
        val release = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "film.mp4",
            mirrors = listOf(
                SourceMirror("bad", "http://10.0.0.1/private.mp4", direct = true),
                SourceMirror("good", "https://cdn.example.com/film.mp4", direct = true),
            ),
        )
        val source = guarded.resolve(release)
        assertNotNull(source)
        assertEquals("https://cdn.example.com/film.mp4", source?.url)
        assertEquals(listOf("https://cdn.example.com/film.mp4"), probed)
    }
}
