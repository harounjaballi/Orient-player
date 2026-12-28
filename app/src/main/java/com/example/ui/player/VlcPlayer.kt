package com.example.ui.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.concurrent.Executors

/** Moteur VLC, chargé une seule fois. */
internal object Vlc {
    private var shared: LibVLC? = null

    /** Faux sur un processeur sans VLC. À vérifier avant tout : LibVLC ferme l'application s'il ne trouve pas son moteur. */
    val isAvailable: Boolean by lazy {
        try {
            System.loadLibrary("c++_shared")
            System.loadLibrary("vlc")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun instance(context: Context): LibVLC =
        shared ?: LibVLC(context.applicationContext, arrayListOf("--no-stats", "--http-reconnect")).also { shared = it }
}

/**
 * VLC présenté comme un lecteur Media3 : l'écran de lecture se sert des mêmes commandes qu'avec ExoPlayer.
 * Les ordres passent par [worker], car l'arrêt de VLC peut attendre le réseau et bloquerait l'écran.
 */
@OptIn(UnstableApi::class)
internal class VlcPlayer(context: Context, private val isLive: () -> Boolean) : SimpleBasePlayer(Looper.getMainLooper()) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val vlc = Vlc.instance(context)
    private val player = MediaPlayer(vlc)

    private var item: MediaItem? = null
    private var status = Player.STATE_IDLE
    private var error: PlaybackException? = null
    private var playing = false
    private var positionMs = 0L
    private var lengthMs = 0L
    private var volumeLevel = 1f
    private var tracks = Tracks.EMPTY
    private var selection: TrackSelectionParameters = TrackPreferences.addTo(TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT)

    /** Langue préférée déjà appliquée à cette vidéo : on ne revient pas sur un choix fait ensuite. */
    @Volatile private var preferredAudioSet = false
    private var layout: VLCVideoLayout? = null
    private var attached = false
    private var released = false

    init {
        player.setEventListener { event -> if (!released) onEvent(event) }
    }

    // --- IMAGE ---

    fun attach(view: VLCVideoLayout? = layout) {
        layout = view
        if (attached || view == null) return
        player.attachViews(view, null, true, false)
        attached = true
    }

    fun detach() {
        if (attached) player.detachViews()
        attached = false
    }

    fun setResizeMode(mode: Int) {
        val scale = when (mode) {
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> MediaPlayer.ScaleType.SURFACE_FILL
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
        }
        if (player.videoScale != scale) player.videoScale = scale
    }

    // --- ÉTAT ---

    private fun onEvent(event: MediaPlayer.Event) {
        if (status == Player.STATE_IDLE) return // message tardif d'une vidéo déjà arrêtée
        when (event.type) {
            MediaPlayer.Event.Buffering -> status = if (event.buffering < 100f) Player.STATE_BUFFERING else Player.STATE_READY
            MediaPlayer.Event.Playing -> {
                status = Player.STATE_READY
                readTracks()
            }
            MediaPlayer.Event.TimeChanged -> {
                positionMs = event.timeChanged
                if (status != Player.STATE_BUFFERING) return
                status = Player.STATE_READY
            }
            MediaPlayer.Event.LengthChanged -> lengthMs = event.lengthChanged
            MediaPlayer.Event.ESAdded, MediaPlayer.Event.ESDeleted, MediaPlayer.Event.ESSelected -> {
                readTracks()
                return
            }
            // Une chaîne en direct ne se termine pas : c'est une coupure.
            MediaPlayer.Event.EndReached -> if (isLive()) fail() else status = Player.STATE_ENDED
            MediaPlayer.Event.EncounteredError -> fail()
            else -> return
        }
        invalidateState()
    }

    private fun fail() {
        status = Player.STATE_IDLE
        error = PlaybackException("VLC", null, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
    }

    private fun readTracks() = onWorker {
        val audio = player.audioTracks.orEmpty().filter { it.id >= 0 }
        val text = player.spuTracks.orEmpty().filter { it.id >= 0 }
        val wanted = TrackPreferences.audio?.takeIf { !preferredAudioSet && selection.chosenTrack(C.TRACK_TYPE_AUDIO) == null }
        audio.find { track -> wanted?.isIn(track.name) == true }?.let { track ->
            preferredAudioSet = true
            if (player.audioTrack != track.id) player.audioTrack = track.id
        }
        val playingAudio = player.audioTrack
        // Sans choix ni langue préférée, pas de sous-titres, comme avec ExoPlayer.
        val chosenText = selection.chosenTrack(C.TRACK_TYPE_TEXT) ?: text.find { TrackPreferences.subtitles?.isIn(it.name) == true }?.id ?: -1
        if (text.isNotEmpty() && player.spuTrack != chosenText) player.spuTrack = chosenText
        val groups = audio.map { it.toGroup(MimeTypes.AUDIO_UNKNOWN, it.id == playingAudio) } +
            text.map { it.toGroup(MimeTypes.TEXT_UNKNOWN, it.id == chosenText) }
        main.post {
            if (!released) {
                tracks = Tracks(groups)
                invalidateState()
            }
        }
    }

    private fun MediaPlayer.TrackDescription.toGroup(mimeType: String, selected: Boolean): Tracks.Group {
        val format = Format.Builder().setId(id).setSampleMimeType(mimeType).setLabel(name).build()
        return Tracks.Group(TrackGroup("$mimeType$id", format), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(selected))
    }

    private fun TrackSelectionParameters.chosenTrack(type: Int): Int? {
        if (type in disabledTrackTypes) return -1
        val override = overrides.values.firstOrNull { it.type == type } ?: return null
        return override.trackIndices.firstOrNull()?.let { override.mediaTrackGroup.getFormat(it).id?.toIntOrNull() }
    }

    override fun getState(): State {
        val state = State.Builder()
            .setAvailableCommands(COMMANDS)
            .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(if (item == null) Player.STATE_IDLE else status)
            .setPlayerError(error)
            .setSeekBackIncrementMs(SEEK_STEP_MS)
            .setSeekForwardIncrementMs(SEEK_STEP_MS)
            .setVolume(volumeLevel)
            .setTrackSelectionParameters(selection)
        item?.let { current ->
            state.setPlaylist(
                listOf(
                    MediaItemData.Builder(current).setMediaItem(current).setTracks(tracks).setIsSeekable(!isLive())
                        .setDurationUs(if (lengthMs > 0 && !isLive()) lengthMs * 1000 else C.TIME_UNSET).build()
                )
            )
            state.setContentPositionMs(PositionSupplier { positionMs })
        }
        return state.build()
    }

    // --- COMMANDES ---

    private fun onWorker(command: () -> Unit) {
        if (!released) worker.execute { if (!player.isReleased) command() }
    }

    private fun open() {
        val uri = Uri.parse(item?.localConfiguration?.uri?.toString() ?: return)
        val startSeconds = if (isLive()) 0L else positionMs / 1000
        val paused = !playing
        status = Player.STATE_BUFFERING
        error = null
        tracks = Tracks.EMPTY
        preferredAudioSet = false
        val subtitleScale = (TrackPreferences.subtitleSize.scale * 100).toInt()
        onWorker {
            player.stop()
            val media = Media(vlc, uri)
            media.setHWDecoderEnabled(true, false)
            media.addOption(":network-caching=1500")
            if (subtitleScale != 100) media.addOption(":sub-text-scale=$subtitleScale")
            if (startSeconds > 0) media.addOption(":start-time=$startSeconds")
            if (paused) media.addOption(":start-paused")
            player.media = media
            media.release()
            player.play()
        }
    }

    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        item = mediaItems.firstOrNull()
        positionMs = startPositionMs.coerceAtLeast(0L)
        lengthMs = 0L
        tracks = Tracks.EMPTY
        selection = TrackPreferences.addTo(TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT)
        if (status != Player.STATE_IDLE) open()
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        if (status == Player.STATE_IDLE) open()
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        playing = playWhenReady
        when {
            status == Player.STATE_ENDED && playWhenReady -> {
                positionMs = 0L
                open()
            }
            status != Player.STATE_IDLE -> onWorker { if (playWhenReady) player.play() else player.pause() }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        this.positionMs = positionMs.coerceAtLeast(0L)
        val target = this.positionMs
        when {
            isLive() || status == Player.STATE_IDLE -> Unit // appliqué à l'ouverture
            status == Player.STATE_ENDED -> open()
            else -> onWorker { player.time = target }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        status = Player.STATE_IDLE
        onWorker { player.stop() }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetVolume(volume: Float): ListenableFuture<*> {
        volumeLevel = volume
        onWorker { player.volume = (volume * 100).toInt() }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetTrackSelectionParameters(trackSelectionParameters: TrackSelectionParameters): ListenableFuture<*> {
        selection = trackSelectionParameters
        val audio = trackSelectionParameters.chosenTrack(C.TRACK_TYPE_AUDIO)
        onWorker { if (audio != null && player.audioTrack != audio) player.audioTrack = audio }
        readTracks()
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        player.setEventListener(null)
        detach()
        onWorker {
            player.stop()
            player.release()
        }
        released = true
        worker.shutdown()
        return Futures.immediateVoidFuture()
    }

    private companion object {
        const val SEEK_STEP_MS = 10_000L
        val COMMANDS: Player.Commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_RELEASE,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
            Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_TRACKS,
            Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS, Player.COMMAND_GET_VOLUME, Player.COMMAND_SET_VOLUME
        ).build()
    }
}
