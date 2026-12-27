package com.example

import com.example.ui.player.LiveDelay
import org.junit.Assert.assertEquals
import org.junit.Test

/** Quand une chaîne se coupe, elle doit revenir au direct sans garder de retard. */
class LiveDelayTest {
    private val delay = LiveDelay()
    private var now = 0L

    /** Moments, en secondes, où une reconnexion est demandée. */
    private fun jouer(seconds: Double, moving: Boolean): List<Double> {
        val reconnections = ArrayList<Double>()
        repeat((seconds * 2).toInt()) {
            now += 500
            if (delay.tick(now, moving)) reconnections += now / 1000.0
        }
        return reconnections
    }

    @Test
    fun uneImageFigeeRevientAuDirect() {
        assertEquals(emptyList<Double>(), jouer(10.0, moving = true))
        assertEquals("Après 4 s, puis toutes les 12 s", listOf(14.0, 26.0), jouer(20.0, moving = false))
        assertEquals("La reconnexion ne compte pas comme un retard", emptyList<Double>(), jouer(60.0, moving = true) + jouer(3.5, moving = false))
    }

    @Test
    fun lesPetitesCoupuresSAdditionnent() {
        jouer(10.0, moving = true)
        assertEquals(emptyList<Double>(), jouer(2.0, moving = false) + jouer(10.0, moving = true) + jouer(1.5, moving = false) + jouer(10.0, moving = true))
        assertEquals(1, jouer(3.0, moving = false).size)
    }

    @Test
    fun leDemarrageEtLaFluiditeNeDeclenchentRien() {
        assertEquals("Première connexion lente", emptyList<Double>(), jouer(30.0, moving = false))
        repeat(200) { assertEquals(emptyList<Double>(), jouer(5.0, moving = true) + jouer(0.5, moving = false)) }
    }
}
