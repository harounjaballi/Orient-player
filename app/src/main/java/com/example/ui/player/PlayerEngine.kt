package com.example.ui.player

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import org.videolan.libvlc.util.VLCVideoLayout

/** Lecteur choisi dans les réglages. */
enum class PlayerEngine(val label: String) { AUTO("Automatique"), EXOPLAYER("ExoPlayer"), VLC("VLC") }

object PlayerEngines {
    var choice by mutableStateOf(PlayerEngine.AUTO)

    /** Flux qu'ExoPlayer n'a pas su lire : la prochaine fois, VLC est utilisé tout de suite. */
    private val vlcStreams = HashSet<String>()

    fun startsWithVlc(streamUrl: String) =
        (choice == PlayerEngine.VLC || choice == PlayerEngine.AUTO && streamUrl in vlcStreams) && Vlc.isAvailable

    /** Vrai si la lecture doit passer à VLC. */
    fun switchToVlc(streamUrl: String): Boolean {
        if (choice != PlayerEngine.AUTO || !Vlc.isAvailable) return false
        vlcStreams += streamUrl
        return true
    }

    fun create(context: Context, vlc: Boolean, isLive: () -> Boolean): Player =
        if (vlc) VlcPlayer(context, isLive)
        else iptvPlayerBuilder(context, isLive()).setSeekBackIncrementMs(10_000L).setSeekForwardIncrementMs(10_000L).build().also {
            TrackPreferences.applyTo(it)
            if (isLive()) it.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() = OpeningTimes.imageShown()
            })
        }
}

/** Le flux contient un son ou une image que cet appareil ne sait pas décoder (AC3, DTS, MPEG-2…). */
internal fun Tracks.needsVlc(): Boolean =
    listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO).any { containsType(it) && !isTypeSupported(it, true) }

/** Format illisible, à distinguer d'une coupure du réseau. */
internal fun PlaybackException.needsVlc(): Boolean =
    errorCode in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED until PlaybackException.ERROR_CODE_DRM_UNSPECIFIED

/** Image du lecteur, ExoPlayer ou VLC. */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoSurface(player: Player, resizeMode: Int, keepScreenOn: Boolean, modifier: Modifier = Modifier) = key(player) {
    if (player is VlcPlayer) {
        AndroidView(
            factory = { context -> VLCVideoLayout(context).apply { ignoreRemote() }.also { player.attach(it) } },
            update = { view ->
                player.setResizeMode(resizeMode)
                view.keepScreenOn = keepScreenOn
            },
            modifier = modifier
        )
    } else {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    ignoreRemote()
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            update = { view ->
                view.player = player
                view.resizeMode = resizeMode
                TrackPreferences.applyTo(view.subtitleView)
                view.keepScreenOn = keepScreenOn
            },
            onRelease = { view -> view.player = null },
            modifier = modifier
        )
    }
}

/** L'image ne doit jamais prendre la sélection de la télécommande : les flèches s'y perdraient. */
private fun ViewGroup.ignoreRemote() {
    isFocusable = false
    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
}
