package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatesTest {

    private fun release(vararg assets: Updates.Asset) = Updates.Release(
        version = "v2026.12.01",
        url = "https://example.test/release",
        title = null,
        publishedAt = null,
        assets = assets.toList(),
    )

    private val arm64 = Updates.Asset("app-arm64-v8a-release.apk", "https://example.test/arm64", 1)
    private val arm32 = Updates.Asset("app-armeabi-v7a-release.apk", "https://example.test/arm32", 1)
    private val x64 = Updates.Asset("app-x86_64-release.apk", "https://example.test/x64", 1)
    private val universal = Updates.Asset("app-universal-release.apk", "https://example.test/all", 1)

    @Test
    fun `picks the asset matching the device abi`() {
        val assets = release(arm32, arm64, x64, universal)
        assertEquals(arm64, Updates.apkFor(assets, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(arm32, Updates.apkFor(assets, listOf("armeabi-v7a", "armeabi")))
        assertEquals(x64, Updates.apkFor(assets, listOf("x86_64")))
    }

    @Test
    fun `falls back to the universal build`() {
        val assets = release(arm64, universal)
        assertEquals(universal, Updates.apkFor(assets, listOf("mips")))
    }

    @Test
    fun `returns null when the release has no apk`() {
        val assets = release(Updates.Asset("SHA256SUMS.txt", "https://example.test/sums", 1))
        assertNull(Updates.apkFor(assets, listOf("arm64-v8a")))
    }
}
