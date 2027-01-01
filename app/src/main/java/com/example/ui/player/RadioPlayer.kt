package com.example.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

enum class RadioState { LOADING, PLAYING, ERROR }

/** Écoute [streamUrl] tant que l'écran est affiché ; null arrête la lecture. */
@Composable
fun rememberRadioState(streamUrl: String?): RadioState {
    val context = LocalContext.current
    var state by remember(streamUrl) { mutableStateOf(RadioState.LOADING) }
    var current by remember { mutableStateOf<Player?>(null) }
    DisposableEffect(streamUrl) {
        val player = streamUrl?.let { url ->
            iptvPlayerBuilder(context, isLive = false).build().apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) state = RadioState.PLAYING
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        state = RadioState.ERROR
                    }
                })
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
        }
        current = player
        onDispose {
            current = null
            player?.release()
        }
    }
    PauseInBackground(current, isLive = true)
    return state
}
