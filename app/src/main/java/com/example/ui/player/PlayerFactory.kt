package com.example.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/** Beaucoup de serveurs IPTV redirigent de http vers https (ou l'inverse), ce qu'ExoPlayer refuse par défaut. */
@OptIn(UnstableApi::class)
internal fun iptvPlayerBuilder(context: Context): ExoPlayer.Builder {
    val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
}

/** Coupe l'image et le son quand l'app passe en arrière-plan, puis reprend au retour (au direct pour une chaîne). */
@Composable
internal fun PauseInBackground(player: Player?, isLive: Boolean) {
    var resumeOnReturn by remember(player) { mutableStateOf(false) }
    // VLC perd son image en arrière-plan : on l'arrête, puis on rouvre la vidéo au même endroit.
    val vlc = player as? VlcPlayer
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        resumeOnReturn = player?.playWhenReady == true
        player?.pause()
        // Libère la connexion : beaucoup de fournisseurs n'en autorisent qu'une à la fois.
        if (isLive || vlc != null) player?.stop()
        vlc?.detach()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        vlc?.attach()
        if (resumeOnReturn && player != null) {
            resumeOnReturn = false
            player.play()
            if (isLive) player.reconnectToLive() else if (vlc != null) player.prepare()
        }
    }
}

/** Reprend une chaîne au direct : l'ancienne position peut ne plus exister sur le serveur. */
internal fun Player.reconnectToLive() {
    seekToDefaultPosition()
    prepare()
}
