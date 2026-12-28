package com.example

import com.example.ui.player.SleepTimer
import com.example.ui.player.TrackLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComfortTest {
    @Test
    fun langueDansLeNomDUnePiste() {
        fun found(name: String) = TrackLanguage.entries.filter { it.isIn(name) }
        assertEquals(listOf(TrackLanguage.ARABIC), found("Track 1 - [Arabic]"))
        assertEquals(listOf(TrackLanguage.FRENCH), found("Piste 2 - [Français]"))
        assertEquals(listOf(TrackLanguage.ENGLISH), found("AC3 5.1 - [eng]"))
        assertEquals(emptyList<TrackLanguage>(), found("Track 1"))
        assertEquals("« Afrikaans » ou « Friday » ne sont pas du français", emptyList<TrackLanguage>(), found("Afrikaans Friday"))
    }

    @Test
    fun minuterie() {
        SleepTimer.set(30, now = 0L)
        assertEquals(30, SleepTimer.minutes)
        runBlocking { SleepTimer.run(now = { 30 * 60_000L }) }
        assertEquals(true to false, SleepTimer.isDue to SleepTimer.isEnding)
        SleepTimer.set(null, now = 0L)
        runBlocking { SleepTimer.run(now = { 0L }) }
        assertNull(SleepTimer.minutes)
        assertEquals(false, SleepTimer.isDue)
    }
}
