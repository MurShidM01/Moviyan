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
