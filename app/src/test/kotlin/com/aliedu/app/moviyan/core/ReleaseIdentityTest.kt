package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.SourceMirror
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReleaseIdentityTest {

    @Test
    fun `two MovieBox files sharing a title stay separate`() {
        // MovieBox answers Pathaan's 360p and 480p resources with the same
        // display title, so the filename alone used to collide.
        val small = Release(
            provider = ProviderKind.MOVIEBOX,
            filename = "Pathaan",
            quality = "360p",
            resourceId = "321290300",
            mirrors = listOf(SourceMirror("Direct", "https://cdn.example/360.mp4")),
        )
        val large = Release(
            provider = ProviderKind.MOVIEBOX,
            filename = "Pathaan",
            quality = "480p",
            resourceId = "1028393403",
            mirrors = listOf(SourceMirror("Direct", "https://cdn.example/480.mp4")),
        )

        assertNotEquals(small.key, large.key)
    }

    @Test
    fun `4khdhub mirrors sharing one host stay separate`() {
        // Every 4KHDHub download item points at greenmotors.club and differs
        // only in the ?id= query. Stripping the query used to make every
        // resolution collide, so tapping one selected all of them.
        val first = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Avatar (2009) 2160p HEVC.mkv",
            quality = "2160p",
            mirrors = listOf(SourceMirror("HubCloud", "https://greenmotors.club/?id=one")),
        )
        val second = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Avatar (2009) 1080p x264.mkv",
            quality = "1080p",
            mirrors = listOf(SourceMirror("HubCloud", "https://greenmotors.club/?id=two")),
        )

        assertNotEquals(first.key, second.key)
    }

    @Test
    fun `same quality distinct 4khdhub files stay separate`() {
        val first = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Film (2024) 1080p x264.mkv",
            quality = "1080p",
            mirrors = listOf(SourceMirror("HubCloud", "https://greenmotors.club/?id=same")),
        )
        val second = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Film (2024) 1080p HEVC 10bit.mkv",
            quality = "1080p",
            mirrors = listOf(SourceMirror("HubCloud", "https://greenmotors.club/?id=same")),
        )

        assertNotEquals(first.key, second.key)
    }

    @Test
    fun `same file from two providers is not merged`() {
        val moviebox = Release(
            provider = ProviderKind.MOVIEBOX,
            filename = "Inception",
            quality = "480p",
            mirrors = listOf(SourceMirror("Direct", "https://cdn.example/inception.mp4")),
        )
        val hub = Release(
            provider = ProviderKind.FOURKHDHUB,
            filename = "Inception",
            quality = "480p",
            mirrors = listOf(SourceMirror("Direct", "https://cdn.example/inception.mp4")),
        )

        assertNotEquals(moviebox.key, hub.key)
    }
}
