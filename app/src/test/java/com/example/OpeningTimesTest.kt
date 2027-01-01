package com.example

import com.example.ui.player.DecoderReuse
import com.example.ui.player.OpeningTimes
import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpeningTimesTest {
    private fun open(at: Long, connection: Long, image: Long) {
        OpeningTimes.opening(at)
        OpeningTimes.answered(at + connection)
        OpeningTimes.answered(at + connection + 50) // les morceaux suivants ne comptent pas
        OpeningTimes.imageShown(at + connection + image)
    }

    @Test
    fun `les temps montrés sont ceux du milieu, sans les pannes`() {
        open(1_000, 300, 700)
        open(10_000, 400, 800)
        open(20_000, 9_000, 900)
        open(40_000, 100, 20_000)
        OpeningTimes.imageShown(70_000) // reconnexion : rien à mesurer
        val times = OpeningTimes.typical()!!
        assertEquals(400L, times.connectionMs)
        assertEquals(800L, times.imageMs)
    }

    @Test
    fun `une erreur du décodeur gardé donne droit à un seul essai`() {
        val decoding = PlaybackException("", null, PlaybackException.ERROR_CODE_DECODING_FAILED)
        DecoderReuse.opening(withSameDecoder = false)
        assertFalse(DecoderReuse.shouldRetry(decoding))
        DecoderReuse.opening(withSameDecoder = true)
        assertFalse(DecoderReuse.shouldRetry(PlaybackException("", null, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)))
        assertTrue(DecoderReuse.shouldRetry(decoding))
        assertFalse(DecoderReuse.shouldRetry(decoding))
    }
}
