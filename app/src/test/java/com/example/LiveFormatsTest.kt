package com.example

import com.example.ui.player.LiveFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveFormatsTest {
    @Test
    fun lesChainesXtreamSOuvrentEnFluxContinu() {
        assertEquals("http://a.tv:80/live/u/p/1.ts", LiveFormats.resolve("http://a.tv:80/live/u/p/1.m3u8"))
        for (url in listOf("http://a.tv/live/u/p/1.ts", "http://a.tv/chaine/index.m3u8", "http://a.tv/live/u/p/1.m3u8?token=2")) {
            assertEquals(url, LiveFormats.resolve(url))
        }
    }

    @Test
    fun unServeurSansFluxContinuEstLuEnHls() {
        fun url(id: Int) = "http://hls.tv/live/u/p/$id.m3u8"
        for (id in 1..2) {
            assertTrue(LiveFormats.fallBackToHls(url(id)))
            assertFalse(LiveFormats.fallBackToHls(url(id)))
            assertEquals(url(id), LiveFormats.resolve(url(id)))
            LiveFormats.started(url(id))
        }
        assertEquals(url(3), LiveFormats.resolve(url(3)))
    }

    @Test
    fun uneCoupureNeChangePasLeFormat() {
        LiveFormats.started("http://ts.tv/live/u/p/1.m3u8")
        assertFalse(LiveFormats.fallBackToHls("http://ts.tv/live/u/p/2.m3u8"))
    }
}
