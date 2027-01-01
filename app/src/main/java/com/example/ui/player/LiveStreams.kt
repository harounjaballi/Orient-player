package com.example.ui.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import kotlinx.coroutines.delay

private const val ZAP_DELAY_MS = 350L
private const val FAST_ZAP_MS = 700L
private const val HANDOVER_MS = 400L

/**
 * Format des chaînes Xtream. Le flux continu (.ts) démarre plus vite que le HLS (.m3u8), qui attend plusieurs
 * morceaux de vidéo. Si un serveur ne donne pas le .ts, on revient au .m3u8.
 */
internal object LiveFormats {
    private val xtreamHls = Regex("^(https?://[^/]+)(?:/.*)?/live/[^/]+/[^/]+/[^/]+\\.m3u8$", RegexOption.IGNORE_CASE)
    private val hlsStreams = HashSet<String>()
    private val hlsServers = HashSet<String>()
    private val tsServers = HashSet<String>()

    private fun serverOf(streamUrl: String) = xtreamHls.find(streamUrl)?.groupValues?.get(1)

    /** Adresse à ouvrir pour la chaîne [streamUrl]. */
    fun resolve(streamUrl: String): String {
        val server = serverOf(streamUrl) ?: return streamUrl
        return if (server in hlsServers || streamUrl in hlsStreams) streamUrl else streamUrl.dropLast("m3u8".length) + "ts"
    }

    /** Vrai si la chaîne vient d'échouer en .ts et doit être rouverte en .m3u8. */
    fun fallBackToHls(streamUrl: String): Boolean {
        // Le .ts a déjà marché sur ce serveur : c'est une coupure, pas un format refusé.
        if (resolve(streamUrl) == streamUrl || serverOf(streamUrl) in tsServers) return false
        hlsStreams += streamUrl
        return true
    }

    /** Une chaîne a démarré. Deux chaînes qui ne marchent qu'en .m3u8 suffisent à connaître le serveur. */
    fun started(streamUrl: String) {
        val server = serverOf(streamUrl) ?: return
        if (resolve(streamUrl) != streamUrl) tsServers += server
        else if (hlsStreams.count { serverOf(it) == server } >= 2) hlsServers += server
    }
}

/** Zapping rapide : on ne se connecte qu'à la chaîne où l'on s'arrête. Un seul changement est immédiat. */
internal class ZapPace {
    private var lastChange = 0L

    /** Quitte la chaîne en cours dans [player], prêt pour la suivante. */
    suspend fun leaveChannel(player: Player) {
        val now = SystemClock.elapsedRealtime()
        val fast = now - lastChange < FAST_ZAP_MS
        lastChange = now
        // stop() éteint le décodeur. Sans lui, la chaîne suivante remplace l'ancienne, dont la connexion se ferme aussi.
        val keepsDecoder = !fast && player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE && DecoderReuse.isPossible(player)
        if (player.mediaItemCount > 0 && !keepsDecoder) player.stop()
        if (fast) delay(ZAP_DELAY_MS)
        DecoderReuse.opening(keepsDecoder)
        OpeningTimes.opening()
    }
}

/** Lecteur utilisé par un écran. [adopted] : il jouait déjà la chaîne demandée dans l'écran précédent. */
internal class PlayerLease(val player: Player, val adopted: Boolean) {
    var streamUrl = ""
    var taken = false
    private var fresh = adopted

    /** Vrai la première fois seulement : rien à charger, la chaîne est déjà à l'écran. */
    fun isAlreadyPlaying(): Boolean = fresh.also { fresh = false }
}

/**
 * Chaîne en cours de lecture. En passant de l'aperçu au plein écran, ou l'inverse, le nouvel écran reprend le
 * même lecteur : l'image continue au lieu de se reconnecter.
 */
internal object LiveSession {
    private var current: PlayerLease? = null

    fun playing(lease: PlayerLease, streamUrl: String) {
        lease.streamUrl = streamUrl
        current = lease
    }

    /** Le lecteur de [streamUrl] s'il tourne déjà, sinon un nouveau. VLC ne sait pas changer d'écran sans couper l'image. */
    fun takeOrCreate(streamUrl: String, create: () -> Player): PlayerLease {
        val lease = current?.takeIf {
            it.streamUrl == streamUrl && it.player !is VlcPlayer && it.player.playerError == null &&
                (it.player.playbackState == Player.STATE_READY || it.player.playbackState == Player.STATE_BUFFERING)
        } ?: return PlayerLease(create(), adopted = false)
        lease.taken = true
        current = null
        return PlayerLease(lease.player, adopted = true)
    }

    /** Libère le lecteur, sauf si un autre écran le reprend : l'aperçu s'affiche un instant après la fin du plein écran. */
    fun release(lease: PlayerLease) {
        if (lease.taken) return
        if (current !== lease || lease.player is VlcPlayer) return lease.player.release()
        lease.player.volume = 0f
        Handler(Looper.getMainLooper()).postDelayed({
            if (lease.taken) return@postDelayed
            if (current === lease) current = null
            lease.player.release()
        }, HANDOVER_MS)
    }
}
