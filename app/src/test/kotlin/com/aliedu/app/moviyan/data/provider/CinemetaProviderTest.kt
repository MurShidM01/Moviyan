package com.aliedu.app.moviyan.data.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CinemetaProviderTest {

    private val provider = CinemetaProvider()

    @Test
    fun posterAndBackdropUseJpegOriginAtLargeSize() {
        assertEquals(
            "https://live.metahub.space/poster/large/tt0499549/img",
            provider.upgradePoster("https://images.metahub.space/poster/small/tt0499549/img"),
        )
        assertEquals(
            "https://live.metahub.space/background/large/tt0499549/img",
            provider.upgradeBackdrop("https://images.metahub.space/background/medium/tt0499549/img"),
        )
        assertEquals(
            "https://live.metahub.space/poster/large/tt0499549/img",
            provider.upgradePoster("http://images.metahub.space/poster/medium/tt0499549/img"),
        )
    }

    @Test
    fun unrelatedPosterUrlsAreKept() {
        assertEquals(
            "https://cdn.example.com/poster/small/foo.jpg",
            provider.upgradePoster("https://cdn.example.com/poster/small/foo.jpg"),
        )
        assertNull(provider.upgradePoster(null))
    }
}
