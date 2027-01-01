package com.example.ui.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

private const val KEPT_OPENINGS = 10

/** Au-delà, la chaîne était en panne : ce temps ne dit rien de la vitesse. */
private const val LONGEST_OPENING_MS = 15_000L

/** Temps d'ouverture des dernières chaînes, montré dans Diagnostic : attente du serveur, puis de l'image. */
@OptIn(UnstableApi::class)
internal object OpeningTimes : TransferListener {
    class Opening(val connectionMs: Long, val imageMs: Long)

    private val recent = ArrayDeque<Opening>()
    private var openedAt = 0L
    private var answeredAt = 0L

    @Synchronized
    fun opening(now: Long = SystemClock.elapsedRealtime()) {
        openedAt = now
        answeredAt = 0L
    }

    /** Le serveur a commencé à envoyer la chaîne. */
    @Synchronized
    fun answered(now: Long = SystemClock.elapsedRealtime()) {
        if (openedAt > 0L && answeredAt == 0L) answeredAt = now
    }

    @Synchronized
    fun imageShown(now: Long = SystemClock.elapsedRealtime()) {
        if (openedAt > 0L && answeredAt > 0L && now - openedAt <= LONGEST_OPENING_MS) {
            recent += Opening(answeredAt - openedAt, now - answeredAt)
            if (recent.size > KEPT_OPENINGS) recent.removeFirst()
        }
        openedAt = 0L
    }

    /** Valeurs du milieu : une seule chaîne lente ne les change pas. Null si aucune chaîne n'a été ouverte. */
    @Synchronized
    fun typical(): Opening? = if (recent.isEmpty()) null else Opening(middle { it.connectionMs }, middle { it.imageMs })

    private fun middle(value: (Opening) -> Long) = recent.map(value).sorted().let { it[it.size / 2] }

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = answered()
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) = Unit
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
}

/**
 * Le décodeur vidéo reste allumé entre deux chaînes : le rallumer à chaque fois ralentit le zapping.
 * Si un appareil ne le supporte pas, la chaîne est rouverte avec un décodeur neuf et on ne le garde plus.
 */
internal object DecoderReuse {
    private var works = true
    private var reused = false
    private var retrying = false

    fun isPossible(player: Player) = works && player !is VlcPlayer

    fun opening(withSameDecoder: Boolean) {
        reused = withSameDecoder
        retrying = false
    }

    /** Vrai si l'erreur peut venir du décodeur gardé : la chaîne mérite un essai avec un décodeur neuf. */
    fun shouldRetry(error: PlaybackException): Boolean {
        if (!reused || error.errorCode !in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED until PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED) return false
        reused = false
        retrying = true
        return true
    }

    fun started() {
        if (retrying) works = false
        retrying = false
    }
}
