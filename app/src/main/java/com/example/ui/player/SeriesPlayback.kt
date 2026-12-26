package com.example.ui.player

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class IntroMode(val label: String) { BUTTON("Proposer de passer"), AUTO("Passer automatiquement"), OFF("Ne pas passer") }

data class Intro(val startMs: Long, val endMs: Long)

/** Réglages de lecture des séries. L'intro est notée une fois par série et sert à tous ses épisodes. */
object SeriesPlayback {
    private var prefs: SharedPreferences? = null
    private val intros = mutableStateMapOf<Long, Intro>()

    var introMode by mutableStateOf(IntroMode.BUTTON)
        private set

    /** Enchaîne les épisodes sans rien demander. */
    var autoNext by mutableStateOf(true)
        private set

    fun load(context: Context) {
        val stored = context.getSharedPreferences("orient_series_playback", Context.MODE_PRIVATE)
        prefs = stored
        introMode = IntroMode.entries.find { it.name == stored.getString("intro_mode", null) } ?: IntroMode.BUTTON
        autoNext = stored.getBoolean("auto_next", true)
        intros.clear()
        stored.all.forEach { (key, value) ->
            val id = key.removePrefix(INTRO).takeIf { it != key }?.toLongOrNull() ?: return@forEach
            val (start, end) = (value as? String)?.split('-')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 } ?: return@forEach
            intros[id] = Intro(start, end)
        }
    }

    fun chooseIntroMode(mode: IntroMode) {
        introMode = mode
        prefs?.edit()?.putString("intro_mode", mode.name)?.apply()
    }

    fun chooseAutoNext(enabled: Boolean) {
        autoNext = enabled
        prefs?.edit()?.putBoolean("auto_next", enabled)?.apply()
    }

    fun introOf(seriesId: Long?): Intro? = seriesId?.let { intros[it] }

    /** Null efface l'intro de cette série. */
    fun setIntro(seriesId: Long, intro: Intro?) {
        if (intro == null) intros.remove(seriesId) else intros[seriesId] = intro
        prefs?.edit()?.apply { if (intro == null) remove("$INTRO$seriesId") else putString("$INTRO$seriesId", "${intro.startMs}-${intro.endMs}") }?.apply()
    }

    private const val INTRO = "intro_"
}
