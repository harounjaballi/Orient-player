package com.example.ui.viewmodel

import com.example.data.local.EpgProgramEntity
import com.example.data.local.LiveChannelEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Case de la grille. [program] vaut null quand le fournisseur ne dit rien pour ces heures. */
data class GuideCell(val start: Long, val end: Long, val program: EpgProgramEntity?)

/** Case choisie dans la grille : une ligne et une heure. La grille montre [WINDOW_MS] à partir de [windowStart]. */
data class GuideCursor(val row: Int, val time: Long, val windowStart: Long) {

    fun cells(programs: List<EpgProgramEntity>) = cellsBetween(programs, windowStart, windowStart + WINDOW_MS)

    fun cell(programs: List<EpgProgramEntity>): GuideCell = cells(programs).let { list -> list.find { time < it.end } ?: list.last() }

    /** Case suivante ; la grille avance quand il le faut. Null au bout du guide. */
    fun right(programs: List<EpgProgramEntity>, min: Long): GuideCursor? {
        val last = min + LENGTH_MS
        val next = cell(programs).end
        if (next >= last) return null
        var from = windowStart
        while (next >= from + WINDOW_MS - SLOT_MS / 2 && from < last - WINDOW_MS) from += STEP_MS
        return copy(time = next, windowStart = from.coerceAtMost(last - WINDOW_MS))
    }

    /** Null au début du guide : la sélection peut alors quitter la grille. */
    fun left(programs: List<EpgProgramEntity>, min: Long): GuideCursor? {
        val start = cell(programs).start
        if (start <= min) return if (windowStart > min) copy(time = min, windowStart = min) else null
        var from = windowStart
        while (start <= from) from -= STEP_MS
        val shown = copy(time = start - 1, windowStart = from.coerceAtLeast(min))
        return shown.copy(time = maxOf(shown.cell(programs).start, shown.windowStart))
    }

    /** Avance ou recule la grille, sans changer de ligne. */
    fun shifted(byMs: Long, min: Long): GuideCursor {
        val from = (windowStart + byMs).coerceIn(min, min + LENGTH_MS - WINDOW_MS)
        return copy(time = time.coerceIn(from, from + WINDOW_MS - 1), windowStart = from)
    }

    /** Le temps passe : une heure finie quitte la grille. */
    fun notBefore(min: Long): GuideCursor = if (windowStart >= min) this else copy(time = maxOf(time, min), windowStart = min)

    companion object {
        const val SLOT_MS = 30 * 60_000L
        const val STEP_MS = 2 * SLOT_MS
        const val WINDOW_MS = 5 * SLOT_MS
        const val LENGTH_MS = 24 * 3_600_000L

        /** Demi-heure en cours. */
        fun slotOf(time: Long): Long = time - time % SLOT_MS

        /** Cases qui remplissent exactement la durée demandée. Les programmes qui se chevauchent ou se répètent sont remis bout à bout. */
        internal fun cellsBetween(programs: List<EpgProgramEntity>, from: Long, to: Long): List<GuideCell> {
            val cells = ArrayList<GuideCell>()
            var filled = from
            for (program in programs.sortedBy { it.startMillis }) {
                if (program.endMillis <= filled || program.startMillis >= to || program.endMillis <= program.startMillis) continue
                if (program.startMillis > filled) cells += GuideCell(filled, program.startMillis, null)
                cells += GuideCell(if (cells.isEmpty()) program.startMillis else maxOf(program.startMillis, filled), program.endMillis, program)
                filled = program.endMillis
            }
            if (filled < to) cells += GuideCell(filled, to, null)
            return cells
        }
    }
}

/**
 * Programmes de la grille, demandés seulement pour les lignes visibles : le guide complet d'un fournisseur
 * pèse souvent des centaines de mégaoctets. À utiliser depuis le fil principal.
 */
class GuideLoader(private val scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis, private val load: suspend (LiveChannelEntity) -> List<EpgProgramEntity>) {
    private val _programs = MutableStateFlow<Map<Long, List<EpgProgramEntity>>>(emptyMap())
    /** Par chaîne. Une chaîne absente n'a pas encore de réponse. */
    val programs: StateFlow<Map<Long, List<EpgProgramEntity>>> = _programs.asStateFlow()

    private val loadedAt = HashMap<Long, Long>()
    private val inFlight = HashSet<Long>()
    private var wanted: List<LiveChannelEntity> = emptyList()
    private var workers = 0

    /** Remplace la demande précédente : les lignes déjà quittées ne sont pas chargées. */
    fun show(channels: List<LiveChannelEntity>) {
        wanted = channels
        while (workers < MAX_AT_ONCE && wanted.count(::isDue) > workers) {
            workers++
            scope.launch {
                try {
                    while (true) {
                        val channel = wanted.firstOrNull(::isDue) ?: break
                        inFlight += channel.id
                        val found = try { load(channel) } finally { inFlight -= channel.id }
                        if (loadedAt.size >= MAX_KEPT) {
                            loadedAt.clear()
                            _programs.value = emptyMap()
                        }
                        loadedAt[channel.id] = now()
                        _programs.value += channel.id to found
                    }
                } finally {
                    workers--
                }
            }
        }
    }

    private fun isDue(channel: LiveChannelEntity): Boolean {
        if (channel.id in inFlight) return false
        val age = now() - (loadedAt[channel.id] ?: return true)
        return age > if (_programs.value[channel.id].isNullOrEmpty()) EMPTY_AGE_MS else FULL_AGE_MS
    }

    private companion object {
        /** Peu de demandes à la fois : certains fournisseurs bloquent un appareil trop pressé. */
        const val MAX_AT_ONCE = 3
        const val MAX_KEPT = 1_500
        const val EMPTY_AGE_MS = 5 * 60_000L
        const val FULL_AGE_MS = 60 * 60_000L
    }
}
