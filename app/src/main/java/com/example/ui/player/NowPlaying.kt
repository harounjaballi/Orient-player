package com.example.ui.player

import androidx.media3.common.Player
import com.example.ui.viewmodel.ActivePlaybackItem

/** Lecture en plein écran, pour Orient Remote. À lire et commander depuis le fil principal. */
object NowPlaying {
    class Session(val player: Player, val item: ActivePlaybackItem, val onNextEpisode: () -> Unit)

    var session: Session? = null
        private set

    fun start(new: Session) {
        session = new
    }

    fun stop(old: Session) {
        if (session === old) session = null
    }
}
