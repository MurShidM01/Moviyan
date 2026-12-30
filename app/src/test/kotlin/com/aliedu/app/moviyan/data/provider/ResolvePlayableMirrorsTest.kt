package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.Probe
import com.aliedu.app.moviyan.data.model.Header
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.SourceMirror
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ResolvePlayableMirrorsTest {

    private fun release(vararg mirrors: SourceMirror) = Release(
        provider = ProviderKind.MOVIEBOX,
        filename = "film.mp4",
        mirrors = mirrors.toList(),
    )

    @Test
    fun skipsDeadAndHtmlMirrorsAndProbesWithMirrorHeaders() = runBlocking {
        val seen = mutableListOf<Pair<String, Map<String, String>>>()
        val source = resolvePlayableMirrors(
            release(
                SourceMirror("dead", "https://cdn.example.com/dead.mp4", listOf(Header("User-Agent", "A"))),
                SourceMirror("page", "https://cdn.example.com/page.mp4", listOf(Header("User-Agent", "B"))),
                SourceMirror("good", "https://cdn.example.com/good.mp4", listOf(Header("User-Agent", "C"))),
            ),
        ) { url, headers ->
            seen += url to headers
            when (url) {
                "https://cdn.example.com/dead.mp4" -> Probe(404, emptyMap())
                "https://cdn.example.com/page.mp4" -> Probe(200, mapOf("Content-Type" to "text/html; charset=utf-8"))
                else -> Probe(200, mapOf("Content-Type" to "video/mp4; charset=utf-8"))
            }
        }

        assertNotNull(source)
        assertEquals("https://cdn.example.com/good.mp4", source?.url)
        assertEquals("video/mp4", source?.mimeHint)
        assertEquals(3, seen.size)
        assertEquals("C", seen.last().second["User-Agent"])
    }

    @Test
    fun skipsInvalidMirrorUrlsAndKeepsFirstValidAsFallback() = runBlocking {
        val source = resolvePlayableMirrors(
            release(
                SourceMirror("bad", "javascript:alert(1)"),
                SourceMirror("first", "https://cdn.example.com/first.mp4"),
                SourceMirror("second", "https://cdn.example.com/second.mp4"),
            ),
        ) { _, _ -> Probe(503, emptyMap()) }

        assertNotNull(source)
        assertEquals("https://cdn.example.com/first.mp4", source?.url)
        assertEquals("first", source?.label)
    }

    @Test
    fun fallsBackWhenProberThrowsOrReturnsNull() = runBlocking {
        val source = resolvePlayableMirrors(
            release(SourceMirror("only", "https://cdn.example.com/only.mpd")),
        ) { _, _ -> error("network unavailable") }

        assertNotNull(source)
        assertEquals("https://cdn.example.com/only.mpd", source?.url)
        assertEquals("application/dash+xml", source?.mimeHint)
    }

    @Test
    fun explicitHtmlAndNotFoundMirrorsDoNotCountAsFallback() = runBlocking {
        val source = resolvePlayableMirrors(
            release(
                SourceMirror("gone", "https://cdn.example.com/gone.mp4"),
                SourceMirror("page", "https://cdn.example.com/page.mp4"),
            ),
        ) { url, _ ->
            when (url) {
                "https://cdn.example.com/gone.mp4" -> Probe(404, emptyMap())
                else -> Probe(200, mapOf("Content-Type" to "text/html; charset=utf-8"))
            }
        }
        assertNull(source)
    }

    @Test
    fun returnsNullWhenEveryMirrorIsMalformed() = runBlocking {
        val source = resolvePlayableMirrors(
            release(
                SourceMirror("relative", "/movie.mp4"),
                SourceMirror("empty", ""),
            ),
        ) { _, _ -> Probe(200, mapOf("Content-Type" to "video/mp4")) }
        assertNull(source)
    }
}
