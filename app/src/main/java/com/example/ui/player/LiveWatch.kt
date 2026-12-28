package com.example.ui.player

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.Player
import kotlinx.coroutines.delay

private const val TICK_MS = 500L

/** Une image figée plus longtemps que ça : on se reconnecte au lieu d'attendre la suite de l'ancien flux. */
private const val MAX_STALL_MS = 4_000L

/** Retard total accepté. Après une petite coupure, le serveur reprend où il s'était arrêté : les retards s'ajoutent. */
private const val MAX_DELAY_MS = 5_000L
private const val SHORTEST_STALL_MS = 1_000L

/** Temps laissé à une nouvelle connexion avant d'en essayer une autre. */
private const val RECONNECT_WAIT_MS = 12_000L

/** Mesure le retard d'une chaîne sur le direct : le temps pendant lequel son image est restée figée. */
internal class LiveDelay {
    private var lastMove = 0L
    private var lost = 0L
    private var hasMoved = false
    private var reconnecting = false

    /** [moving] : l'image avance ou est en pause volontaire. Renvoie vrai quand il faut se reconnecter au direct. */
    fun tick(now: Long, moving: Boolean): Boolean {
        if (moving) {
            // Le temps de la reconnexion n'est pas un retard : la nouvelle image est celle du direct.
            if (hasMoved && !reconnecting && now - lastMove >= SHORTEST_STALL_MS) lost += now - lastMove
            lastMove = now
            hasMoved = true
            reconnecting = false
            return false
        }
        if (!hasMoved) return false
        val stall = now - lastMove
        val tooLate = if (reconnecting) stall >= RECONNECT_WAIT_MS
        else stall >= MAX_STALL_MS || (stall >= SHORTEST_STALL_MS && lost + stall >= MAX_DELAY_MS)
        if (tooLate) reconnected(now)
        return tooLate
    }

    /** Une nouvelle connexion vient d'être demandée. */
    fun reconnected(now: Long) {
        lastMove = now
        lost = 0L
        reconnecting = true
    }
}

/** Surveille une chaîne en direct et la ramène au direct quand elle se fige ou prend du retard. */
@Composable
internal fun StayLive(player: Player, streamUrl: String, isLive: Boolean, onReconnect: () -> Unit) {
    val reconnect by rememberUpdatedState(onReconnect)
    LaunchedEffect(player, streamUrl, isLive) {
        if (!isLive) return@LaunchedEffect
        val late = LiveDelay()
        var lastPosition = -1L
        while (true) {
            delay(TICK_MS)
            val now = SystemClock.elapsedRealtime()
            val position = player.currentPosition
            // VLC ne signale pas toujours un flux figé : seule sa position s'arrête.
            val moving = player.isPlaying && (player !is VlcPlayer || position != lastPosition)
            lastPosition = position
            when {
                // Coupure déjà connue du lecteur : la reconnexion est en route.
                player.playbackState == Player.STATE_IDLE -> late.reconnected(now)
                late.tick(now, moving || !player.playWhenReady) -> reconnect()
            }
        }
    }
}
