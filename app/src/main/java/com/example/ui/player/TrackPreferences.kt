package com.example.ui.player

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView

/** Langue de son ou de sous-titres. [names] : façons de l'écrire dans le nom d'une piste. */
enum class TrackLanguage(val code: String, val label: String, private vararg val names: String) {
    ARABIC("ar", "العربية", "ar", "ara", "arabic", "arabe", "العربية", "عربي"),
    FRENCH("fr", "Français", "fr", "fra", "fre", "french", "français", "francais", "vf", "vff"),
    ENGLISH("en", "English", "en", "eng", "english", "anglais"),
    SPANISH("es", "Español", "es", "spa", "spanish", "espagnol", "español", "castellano"),
    ITALIAN("it", "Italiano", "it", "ita", "italian", "italien", "italiano"),
    GERMAN("de", "Deutsch", "de", "deu", "ger", "german", "allemand", "deutsch"),
    TURKISH("tr", "Türkçe", "tr", "tur", "turkish", "turc", "türkçe");

    /** VLC ne donne pas le code de la langue, seulement un nom comme « Track 1 - [Arabic] ». */
    fun isIn(trackName: String): Boolean = trackName.lowercase().split(separators).any { it in names }

    private companion object {
        val separators = Regex("[^\\p{L}]+")
    }
}

enum class SubtitleSize(val label: String, val scale: Float) { SMALL("Petite", 0.75f), NORMAL("Normale", 1f), LARGE("Grande", 1.4f), HUGE("Très grande", 1.8f) }

/** Choix valables pour toutes les vidéos ; le lecteur permet toujours d'en changer pour une seule. */
object TrackPreferences {
    private var prefs: SharedPreferences? = null

    /** Null : piste proposée par la vidéo. */
    var audio by mutableStateOf<TrackLanguage?>(null)
        private set

    /** Null : pas de sous-titres. */
    var subtitles by mutableStateOf<TrackLanguage?>(null)
        private set

    var subtitleSize by mutableStateOf(SubtitleSize.NORMAL)
        private set

    fun load(context: Context) {
        val stored = context.getSharedPreferences("orient_tracks", Context.MODE_PRIVATE)
        prefs = stored
        fun language(key: String) = TrackLanguage.entries.find { it.name == stored.getString(key, null) }
        audio = language("audio")
        subtitles = language("subtitles")
        subtitleSize = SubtitleSize.entries.find { it.name == stored.getString("subtitle_size", null) } ?: SubtitleSize.NORMAL
    }

    fun chooseAudio(language: TrackLanguage?) {
        audio = language
        prefs?.edit()?.putString("audio", language?.name)?.apply()
    }

    fun chooseSubtitles(language: TrackLanguage?) {
        subtitles = language
        prefs?.edit()?.putString("subtitles", language?.name)?.apply()
    }

    fun chooseSubtitleSize(size: SubtitleSize) {
        subtitleSize = size
        prefs?.edit()?.putString("subtitle_size", size.name)?.apply()
    }

    internal fun addTo(parameters: TrackSelectionParameters): TrackSelectionParameters =
        if (audio == null && subtitles == null) parameters
        else parameters.buildUpon().setPreferredAudioLanguage(audio?.code).setPreferredTextLanguage(subtitles?.code).build()

    internal fun applyTo(player: Player) {
        player.trackSelectionParameters = addTo(player.trackSelectionParameters)
    }

    @OptIn(UnstableApi::class)
    internal fun applyTo(view: SubtitleView?) {
        view?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleSize.scale)
    }
}
