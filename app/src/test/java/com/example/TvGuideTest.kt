package com.example

import com.example.data.local.EpgProgramEntity
import com.example.data.local.LiveChannelEntity
import com.example.ui.viewmodel.GuideCursor
import com.example.ui.viewmodel.GuideLoader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvGuideTest {
    private val hour = 3_600_000L
    private val start = 1_800_000_000_000L - 1_800_000_000_000L % GuideCursor.SLOT_MS
    private fun program(title: String, from: Double, to: Double) = EpgProgramEntity(0, 1, "k", title, "", start + (from * hour).toLong(), start + (to * hour).toLong())
    private fun names(cursor: GuideCursor, programs: List<EpgProgramEntity>) = cursor.cells(programs).map { it.program?.title ?: "-" }

    @Test
    fun lesCasesRemplissentLaGrille() {
        val cursor = GuideCursor(0, start, start)
        assertEquals(listOf("-"), names(cursor, emptyList()))
        // Trou, répétition et chevauchement.
        val programs = listOf(program("B", 1.0, 2.0), program("A", -1.0, 0.5), program("B", 1.0, 2.0), program("C", 1.75, 4.0))
        assertEquals(listOf("A", "-", "B", "C"), names(cursor, programs))
        val cells = cursor.cells(programs)
        cells.zipWithNext { a, b -> assertEquals(a.end, b.start) }
    }

    @Test
    fun lesFlechesSuiventLesProgrammes() {
        val programs = listOf(program("A", -0.5, 0.5), program("B", 0.5, 3.0), program("C", 3.0, 3.5), program("D", 3.5, 30.0))
        var cursor = GuideCursor(0, start + 60_000, start)
        val seen = mutableListOf(cursor.cell(programs).program?.title)
        while (true) {
            cursor = cursor.right(programs, start) ?: break
            seen += cursor.cell(programs).program?.title
            assertEquals("la case choisie est à l'écran", true, cursor.time in cursor.windowStart until cursor.windowStart + GuideCursor.WINDOW_MS)
        }
        assertEquals(listOf("A", "B", "C", "D"), seen)
        val back = mutableListOf<String?>()
        while (true) {
            cursor = cursor.left(programs, start) ?: break
            back += cursor.cell(programs).program?.title
            assertEquals(true, cursor.time in cursor.windowStart until cursor.windowStart + GuideCursor.WINDOW_MS)
        }
        assertEquals(listOf("C", "B", "A"), back.distinct())
        assertEquals(start, cursor.windowStart)
        // Sans programme, on avance quand même jusqu'au bout de la journée, puis on revient.
        var empty = GuideCursor(0, start, start)
        var steps = 0
        while (true) { empty = empty.right(emptyList(), start) ?: break; steps++ }
        assertEquals(true, steps in 5..30)
        while (true) { empty = empty.left(emptyList(), start) ?: break; steps++ }
        assertEquals(start, empty.windowStart)
        assertNull(empty.left(emptyList(), start))
        assertEquals("le temps passe", start + hour, GuideCursor(0, start, start).notBefore(start + hour).time)
    }

    @Test
    fun seulesLesLignesVisiblesSontDemandees() {
        fun channel(id: Long) = LiveChannelEntity(id = id, playlistId = 1, channelNumber = id.toInt(), name = "C$id", category = "", logoUrl = "", streamUrl = "")
        val asked = mutableListOf<Long>()
        val answers = HashMap<Long, CompletableDeferred<List<EpgProgramEntity>>>()
        var now = 0L
        val loader = GuideLoader(CoroutineScope(Dispatchers.Unconfined), { now }) { asked += it.id; answers.getOrPut(it.id) { CompletableDeferred() }.await() }
        loader.show((1L..8L).map(::channel))
        assertEquals("trois à la fois", listOf(1L, 2L, 3L), asked)
        loader.show((20L..21L).map(::channel))
        answers.getValue(1).complete(listOf(program("A", 0.0, 1.0)))
        assertEquals("les lignes quittées sont oubliées", listOf(1L, 2L, 3L, 20L), asked)
        answers.getValue(20).complete(emptyList())
        answers.getValue(21).complete(emptyList())
        assertEquals(setOf(1L, 20L, 21L), loader.programs.value.keys)
        asked.clear()
        now = 6 * 60_000L
        loader.show(listOf(channel(1), channel(20)))
        assertEquals("une réponse vide est redemandée plus tôt", listOf(20L), asked)
    }
}
