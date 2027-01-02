package com.example.ui.player

import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.example.ui.theme.usesRemote
import com.example.ui.theme.PromoEnd
import androidx.media3.common.TrackSelectionOverride
import com.example.core.i18n.tr
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientEmerald
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTurquoise
import com.example.ui.screens.digitOf
import com.example.ui.viewmodel.ActivePlaybackItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val SAVE_INTERVAL_MS = 20_000L
private const val RESUME_NOTICE_MS = 8_000L

/** L'épisode suivant est proposé pendant les dernières secondes. */
private const val NEXT_NOTICE_MS = 20_000L
private const val SHORTEST_EPISODE_MS = 120_000L

@OptIn(UnstableApi::class)
@Composable
fun OrientFullscreenVideoPlayer(
    item: ActivePlaybackItem,
    onClose: (positionMs: Long, durationMs: Long) -> Unit,
    onZapChannel: (delta: Int) -> Unit,
    /** Null : aucune autre chaîne n'a encore été regardée. */
    onPreviousChannel: (() -> Unit)?,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit,
    onNextEpisode: (durationMs: Long) -> Unit,
    /** Bouquets et chaînes, ouverts par OK pendant une chaîne en direct. Reçoit de quoi se fermer. */
    channelMenu: @Composable (close: () -> Unit) -> Unit
) {
    val context = LocalContext.current

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var autoReconnectCount by remember { mutableIntStateOf(0) }
    var showControls by remember { mutableStateOf(true) }
    var showChannelMenu by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(item.startPositionMs) }
    var totalDurMs by remember { mutableLongStateOf(0L) }
    var volumeLevel by remember { mutableFloatStateOf(1f) }
    var isMuted by remember { mutableStateOf(false) }

    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var selectedQualityLabel by remember { mutableStateOf("Auto (UHD/FHD)") }
    var selectedAudioLabel by remember { mutableStateOf("") }
    var selectedSubtitleLabel by remember { mutableStateOf("Désactivés") }

    var showQualityDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    var availableAudioTracks by remember { mutableStateOf(emptyMap<String, TrackSelectionOverride>()) }
    var unsupportedAudioTracks by remember { mutableStateOf(emptySet<String>()) }
    var availableSubtitles by remember { mutableStateOf(emptyMap<String, TrackSelectionOverride>()) }

    var useVlc by remember(item.streamUrl, PlayerEngines.choice) { mutableStateOf(PlayerEngines.startsWithVlc(item.streamUrl)) }
    // Position à reprendre quand on change de lecteur au milieu d'une vidéo.
    var switchPositionMs by remember(item.streamUrl) { mutableLongStateOf(-1L) }
    val isLive by rememberUpdatedState(item.isLiveChannel)
    val lease = remember(context, useVlc) {
        val create = { PlayerEngines.create(context, useVlc) { isLive } }
        if (item.isLiveChannel && !useVlc) LiveSession.takeOrCreate(item.streamUrl, create) else PlayerLease(create(), adopted = false)
    }
    val player = lease.player
    val pace = remember { ZapPace() }
    // Vrai dès que cette vidéo a affiché une image.
    var hasStarted by remember(item.streamUrl) { mutableStateOf(false) }

    fun changeEngine(vlc: Boolean) {
        if (!item.isLiveChannel) switchPositionMs = player.currentPosition.coerceAtLeast(0L).takeIf { it > 0L } ?: item.startPositionMs
        useVlc = vlc
    }

    // Load or switch stream when item changes
    LaunchedEffect(player, item.streamUrl, item.startPositionMs) {
        errorMessage = null
        autoReconnectCount = 0
        player.volume = if (isMuted) 0f else volumeLevel
        if (lease.isAlreadyPlaying()) {
            LiveSession.playing(lease, item.streamUrl)
            hasStarted = player.playbackState == Player.STATE_READY
            isBuffering = !hasStarted
            player.play()
            return@LaunchedEffect
        }
        isBuffering = true
        if (item.isLiveChannel) {
            pace.leaveChannel(player)
            LiveSession.playing(lease, item.streamUrl)
        } else if (player.mediaItemCount > 0) player.stop()
        val mediaItem = MediaItem.fromUri(if (item.isLiveChannel) LiveFormats.resolve(item.streamUrl) else item.streamUrl)
        player.setMediaItem(mediaItem)
        val startMs = if (switchPositionMs >= 0L) switchPositionMs else item.startPositionMs
        if (!item.isLiveChannel && startMs > 0L) {
            player.seekTo(startMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    PauseInBackground(player, item.isLiveChannel)

    // Film ou épisode : la position est notée en pause, en quittant l'application, et régulièrement au cas où la télé serait éteinte.
    fun saveProgress() {
        if (!item.isLiveChannel && hasStarted) onSaveProgress(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { saveProgress() }
    LaunchedEffect(player, item, isPlaying) {
        if (!isPlaying && !player.playWhenReady) saveProgress()
        while (isPlaying) {
            delay(SAVE_INTERVAL_MS)
            saveProgress()
        }
    }
    val scope = rememberCoroutineScope()

    // Séries : intro à passer, épisode suivant. Reprise : rappel de l'endroit, avec retour au début.
    var showIntroDialog by remember { mutableStateOf(false) }
    var introPassed by remember(item) { mutableStateOf(false) }
    var stopAfterEpisode by remember(item) { mutableStateOf(false) }
    var showResumeNotice by remember(item) { mutableStateOf(item.startPositionMs > 0L && !item.isLiveChannel) }
    val noticeFocus = remember { FocusRequester() }
    val intro = SeriesPlayback.introOf(item.seriesId)
    val isInIntro = hasStarted && intro != null && SeriesPlayback.introMode != IntroMode.OFF && !introPassed &&
        currentPosMs >= intro.startMs && currentPosMs < intro.endMs - 1_000L
    val leftMs = totalDurMs - currentPosMs
    val showNextNotice = item.nextEpisode != null && hasStarted && !stopAfterEpisode &&
        totalDurMs > SHORTEST_EPISODE_MS && currentPosMs > 0L && leftMs in 0L..NEXT_NOTICE_MS
    val chainsEpisodes by rememberUpdatedState(SeriesPlayback.autoNext && !stopAfterEpisode)

    fun skipIntro() {
        introPassed = true
        intro?.let { player.seekTo(it.endMs) }
    }
    LaunchedEffect(isInIntro) { if (isInIntro && SeriesPlayback.introMode == IntroMode.AUTO) skipIntro() }
    LaunchedEffect(item, hasStarted) {
        if (hasStarted && showResumeNotice) {
            delay(RESUME_NOTICE_MS)
            showResumeNotice = false
        }
    }
    DisposableEffect(player, item) {
        val session = NowPlaying.Session(player, item) { if (item.nextEpisode != null) { saveProgress(); onNextEpisode(0L) } }
        NowPlaying.start(session)
        onDispose { NowPlaying.stop(session) }
    }

    // Attach Player.Listener for buffering, errors, auto-reconnect, tracks, and auto-next episode
    DisposableEffect(player, item) {
        var reconnection: Job? = null
        val listener = object : Player.Listener {
            fun reconnectOrGiveUp(reason: String) {
                // Une chaîne qui marchait revient dès que possible : une coupure d'Internet peut durer.
                if (item.isLiveChannel && hasStarted) {
                    val wait = if (autoReconnectCount == 0) 300L else (1_000L * autoReconnectCount).coerceAtMost(5_000L)
                    autoReconnectCount++
                    errorMessage = tr("Coupure : retour au direct…")
                    isBuffering = true
                    reconnection?.cancel()
                    reconnection = scope.launch {
                        delay(wait)
                        player.reconnectToLive()
                    }
                    return
                }
                if (autoReconnectCount < 3) {
                    autoReconnectCount++
                    errorMessage = tr("Reconnexion automatique au flux (%1/3)…", autoReconnectCount)
                    isBuffering = true
                    reconnection?.cancel()
                    reconnection = scope.launch {
                        delay(1_000L * autoReconnectCount)
                        if (item.isLiveChannel) player.reconnectToLive() else player.prepare()
                    }
                } else {
                    errorMessage = tr("Flux temporairement indisponible (%1)", reason)
                    isBuffering = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // À l'arrêt après une coupure, onPlayerError décide : reconnexion en cours ou message final.
                if (playbackState != Player.STATE_IDLE) isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                    autoReconnectCount = 0
                    totalDurMs = player.duration.coerceAtLeast(0L)
                    if (item.isLiveChannel) {
                        LiveFormats.started(item.streamUrl)
                        DecoderReuse.started()
                    }
                    hasStarted = true
                } else if (playbackState == Player.STATE_ENDED && item.isLiveChannel) {
                    // Une chaîne en direct ne se termine pas : le serveur a coupé.
                    player.stop()
                    reconnectOrGiveUp("ENDED")
                } else if (playbackState == Player.STATE_ENDED && !item.isLiveChannel && item.nextEpisode != null) {
                    val duration = player.duration.coerceAtLeast(0L)
                    if (chainsEpisodes) onNextEpisode(duration) else onClose(duration, duration)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!useVlc && tracks.needsVlc() && PlayerEngines.switchToVlc(item.streamUrl)) {
                    changeEngine(vlc = true)
                    return
                }
                val unsupported = HashSet<String>()
                val audioTracks = LinkedHashMap<String, TrackSelectionOverride>()
                val textTracks = LinkedHashMap<String, TrackSelectionOverride>()
                var playingAudio = ""
                var shownText = "Désactivés"
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val label = format.label ?: format.language?.uppercase(Locale.ROOT) ?: tr("Piste Audio #%1", audioTracks.size + 1)
                            val channels = when {
                                format.channelCount > 2 -> " (5.1)"
                                format.channelCount > 0 -> " (${tr("Stéréo")})"
                                else -> ""
                            }
                            val name = "$label$channels".let { if (it in audioTracks) "$it #${audioTracks.size + 1}" else it }
                            audioTracks[name] = TrackSelectionOverride(group.mediaTrackGroup, i)
                            if (group.isTrackSelected(i)) playingAudio = name
                            if (!group.isTrackSupported(i)) unsupported += name
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val label = format.label ?: format.language?.uppercase(Locale.ROOT) ?: tr("Sous-titre #%1", textTracks.size + 1)
                            val name = if (label in textTracks) "$label #${textTracks.size + 1}" else label
                            textTracks[name] = TrackSelectionOverride(group.mediaTrackGroup, i)
                            if (group.isTrackSelected(i)) shownText = name
                        }
                    }
                }
                availableAudioTracks = audioTracks
                unsupportedAudioTracks = unsupported
                availableSubtitles = textTracks
                selectedAudioLabel = playingAudio
                selectedSubtitleLabel = shownText
            }

            override fun onPlayerError(error: PlaybackException) {
                if (item.isLiveChannel && DecoderReuse.shouldRetry(error)) {
                    player.reconnectToLive()
                    return
                }
                if (item.isLiveChannel && !hasStarted && LiveFormats.fallBackToHls(item.streamUrl)) {
                    reconnection?.cancel()
                    reconnection = scope.launch {
                        player.setMediaItem(MediaItem.fromUri(item.streamUrl))
                        player.prepare()
                    }
                    return
                }
                // Format illisible : VLC tout de suite. Coupure : VLC seulement après trois essais.
                if (!useVlc && (error.needsVlc() || (autoReconnectCount >= 3 && !(item.isLiveChannel && hasStarted))) && PlayerEngines.switchToVlc(item.streamUrl)) {
                    changeEngine(vlc = true)
                } else {
                    reconnectOrGiveUp(error.errorCodeName)
                }
            }
        }
        player.addListener(listener)
        // Lecteur repris de l'aperçu : ses pistes sont déjà connues et ne seront pas annoncées de nouveau.
        if (lease.adopted && lease.streamUrl.ifEmpty { item.streamUrl } == item.streamUrl) listener.onTracksChanged(player.currentTracks)
        onDispose {
            reconnection?.cancel()
            player.removeListener(listener)
        }
    }

    // La chaîne se fige ou prend du retard : on revient au direct.
    StayLive(player, item.streamUrl, item.isLiveChannel) {
        errorMessage = tr("Coupure : retour au direct…")
        player.stop()
        isBuffering = true
        player.reconnectToLive()
    }

    // Libère le lecteur en quittant l'écran ou en changeant de moteur
    DisposableEffect(lease) {
        onDispose { LiveSession.release(lease) }
    }

    // Poll playback position
    LaunchedEffect(player, isPlaying) {
        while (true) {
            currentPosMs = player.currentPosition.coerceAtLeast(0L)
            totalDurMs = player.duration.coerceAtLeast(0L)
            delay(500L)
        }
    }

    // Télécommande : la vidéo reçoit les touches ; HAUT, ou les flèches en direct, mène aux boutons.
    val remote = usesRemote()
    val videoFocus = remember { FocusRequester() }
    val buttonsFocus = remember { FocusRequester() }
    var videoFocused by remember { mutableStateOf(false) }
    var anyFocus by remember { mutableStateOf(false) }
    var openButtons by remember { mutableIntStateOf(0) }
    var keyCount by remember { mutableIntStateOf(0) }

    // Auto-hide controls after 5 seconds when playing
    LaunchedEffect(showControls, isPlaying, keyCount) {
        if (showControls && isPlaying && errorMessage == null) {
            delay(5500L)
            showControls = false
        }
    }

    // Si le bouton sélectionné disparaît, la vidéo reprend les touches.
    LaunchedEffect(remote, anyFocus, showChannelMenu) {
        while (remote && !anyFocus && !showChannelMenu) {
            runCatching { videoFocus.requestFocus() }
            delay(60)
        }
    }
    LaunchedEffect(showControls) { if (!showControls && remote && !showChannelMenu) runCatching { videoFocus.requestFocus() } }
    LaunchedEffect(openButtons) {
        if (openButtons > 0) repeat(10) {
            withFrameNanos { }
            if (runCatching { buttonsFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    fun reconnect() {
        errorMessage = null
        autoReconnectCount = 0
        isBuffering = true
        if (item.isLiveChannel) player.reconnectToLive() else player.prepare()
        player.play()
    }

    BackHandler {
        // Retour pendant l'annonce : l'épisode se termine sans enchaîner.
        if (showNextNotice && SeriesPlayback.autoNext && (!remote || videoFocused)) stopAfterEpisode = true
        else if (remote && anyFocus && !videoFocused) videoFocus.requestFocus()
        else onClose(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onFocusChanged { anyFocus = it.hasFocus }
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN || showChannelMenu) return@onKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                // Les chiffres composent un numéro de chaîne, affiché par l'écran principal.
                if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_GUIDE || code == KeyEvent.KEYCODE_LAST_CHANNEL || digitOf(code) != null) return@onKeyEvent false
                showControls = true
                keyCount++
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (player.isPlaying) player.pause() else player.play()
                        return@onKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (!item.isLiveChannel) {
                        if (code == KeyEvent.KEYCODE_MEDIA_REWIND) player.seekBack() else player.seekForward()
                        return@onKeyEvent true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> if (item.nextEpisode != null) {
                        saveProgress()
                        onNextEpisode(0L)
                        return@onKeyEvent true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> if (item.isLiveChannel) {
                        onZapChannel(if (code == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1)
                        return@onKeyEvent true
                    }
                }
                // Un bouton est sélectionné : les flèches servent à passer de l'un à l'autre.
                if (!videoFocused) return@onKeyEvent false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> when {
                        errorMessage != null && !isBuffering -> reconnect()
                        item.isLiveChannel -> {
                            showControls = false
                            showChannelMenu = true
                        }
                        isInIntro -> skipIntro()
                        showNextNotice -> {
                            saveProgress()
                            onNextEpisode(0L)
                        }
                        player.isPlaying -> player.pause()
                        else -> player.play()
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> if (item.isLiveChannel) onZapChannel(-1) else openButtons++
                    KeyEvent.KEYCODE_DPAD_DOWN -> when {
                        item.isLiveChannel -> onZapChannel(1)
                        showResumeNotice -> runCatching { noticeFocus.requestFocus() }
                        else -> openButtons++
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> if (item.isLiveChannel) openButtons++ else player.seekBack()
                    KeyEvent.KEYCODE_DPAD_RIGHT -> if (item.isLiveChannel) openButtons++ else player.seekForward()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusRequester(videoFocus)
            .onFocusChanged { videoFocused = it.isFocused }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { showControls = !showControls } }
            .testTag("fullscreen_video_player")
    ) {
        VideoSurface(player, resizeMode, keepScreenOn = isPlaying || isBuffering, Modifier.fillMaxSize())

        // Chaîne en direct : une barre fine en bas. Le nom est déjà dans les commandes quand elles restent affichées.
        val isOpening = item.isLiveChannel && !hasStarted && errorMessage == null
        val showsChannel = isOpening && !showChannelMenu && (!showControls || (remote && videoFocused))
        if (showsChannel) OpeningChannel(item, Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 32.dp, bottom = 32.dp))
        if (item.isLiveChannel && isBuffering && errorMessage == null) {
            SlowChannelText(item.streamUrl, Modifier.align(Alignment.Center))
            OpeningBar(item.streamUrl, Modifier.align(Alignment.BottomCenter))
        }

        // Film ou épisode qui charge, chaîne qui revient après une coupure
        if (isBuffering && (!item.isLiveChannel || errorMessage != null)) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = OrientTurquoise,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorMessage ?: tr("Chargement de la vidéo…"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White
                )
            }
        }

        // Error Recovery Banner
        if (errorMessage != null && !isBuffering) {
            Surface(
                color = OrientMidnightDark.copy(alpha = 0.92f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .border(1.dp, OrientCoralRed, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = tr("Erreur de flux"),
                        tint = OrientCoralRed,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: tr("Erreur de lecture"),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { reconnect() },
                        colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                        modifier = Modifier.testTag("player_reconnect_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Reconnecter maintenant"))
                    }
                }
            }
        }

        if (showChannelMenu && item.isLiveChannel) channelMenu { showChannelMenu = false }

        // Custom OSD Overlay Controls
        AnimatedVisibility(
            visible = showControls && !showsChannel,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            // Seulement derrière les textes : le reste de l'image garde sa luminosité.
                            0f to Color.Black.copy(alpha = 0.8f),
                            0.2f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            ) {
                // TOP BAR: Back, Stream Title, Live Badge, Quality/Audio/Subtitles/Ratio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            onClose(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
                        },
                        modifier = Modifier
                            .background(OrientMidnightDark.copy(alpha = 0.7f), CircleShape)
                            .testTag("player_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = tr("Quitter le lecteur"),
                            tint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.isLiveChannel) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(OrientCoralRed)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = OrientTurquoise,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Track & Aspect Ratio Controls
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showAudioDialog = true },
                            modifier = Modifier.focusRequester(buttonsFocus).testTag("player_audio_button")
                        ) {
                            Icon(Icons.Default.Audiotrack, contentDescription = "Audio", tint = OrientTurquoise, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Audio", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = { showSubtitleDialog = true },
                            modifier = Modifier.testTag("player_subtitle_button")
                        ) {
                            Icon(Icons.Default.ClosedCaption, contentDescription = tr("Sous-titres"), tint = OrientTurquoise, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CC", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }

                        if (Vlc.isAvailable) OutlinedButton(
                            onClick = { changeEngine(vlc = !useVlc) },
                            modifier = Modifier.testTag("player_engine_button")
                        ) {
                            Text(if (useVlc) "VLC" else "ExoPlayer", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }

                        if (item.seriesId != null) OutlinedButton(
                            onClick = { showIntroDialog = true },
                            modifier = Modifier.testTag("player_intro_button")
                        ) { Text(tr("Intro"), color = Color.White, style = MaterialTheme.typography.labelMedium) }

                        // VLC choisit lui-même la qualité.
                        if (!useVlc) OutlinedButton(
                            onClick = { showQualityDialog = true },
                            modifier = Modifier.testTag("player_quality_button")
                        ) {
                            Icon(Icons.Default.Hd, contentDescription = tr("Qualité"), tint = OrientEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(selectedQualityLabel.substringBefore(" "), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }

                        if (item.isLiveChannel && onPreviousChannel != null) IconButton(onClick = onPreviousChannel, modifier = Modifier.testTag("player_previous_button")) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = tr("Revenir à la chaîne d'avant"), tint = Color.White)
                        }

                        IconButton(onClick = { showSleepDialog = true }, modifier = Modifier.testTag("player_sleep_button")) {
                            Icon(Icons.Default.Bedtime, contentDescription = tr("Minuterie de sommeil"), tint = if (SleepTimer.minutes == null) Color.White else OrientTurquoise)
                        }

                        IconButton(
                            onClick = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier.testTag("player_aspect_button")
                        ) {
                            Icon(Icons.Default.AspectRatio, contentDescription = tr("Format d'écran"), tint = Color.White)
                        }
                    }
                }

                // CENTER CONTROLS: Play/Pause, Seek -10/+10s OR Rapid Channel Zapping CH-/CH+
                // Cachés pendant le chargement ou une erreur, affichés au même endroit.
                if (errorMessage == null) Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isLiveChannel) {
                        Button(
                            onClick = { onZapChannel(-1) },
                            colors = ButtonDefaults.buttonColors(containerColor = OrientMidnightDark.copy(alpha = 0.8f)),
                            modifier = Modifier.testTag("player_zap_prev_button")
                        ) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = tr("Chaîne précédente"), tint = OrientTurquoise)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CH -", color = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = { player.seekBack() },
                            modifier = Modifier
                                .size(56.dp)
                                .background(OrientMidnightDark.copy(alpha = 0.75f), CircleShape)
                                .testTag("player_replay10_button")
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = tr("Reculer 10s"), tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }

                    IconButton(
                        onClick = {
                            if (player.isPlaying) player.pause() else player.play()
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .background(OrientElectricBlue, CircleShape)
                            .testTag("player_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else tr("Lecture"),
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    if (item.isLiveChannel) {
                        Button(
                            onClick = { onZapChannel(1) },
                            colors = ButtonDefaults.buttonColors(containerColor = OrientMidnightDark.copy(alpha = 0.8f)),
                            modifier = Modifier.testTag("player_zap_next_button")
                        ) {
                            Text("CH +", color = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.SkipNext, contentDescription = tr("Chaîne suivante"), tint = OrientTurquoise)
                        }
                    } else {
                        IconButton(
                            onClick = { player.seekForward() },
                            modifier = Modifier
                                .size(56.dp)
                                .background(OrientMidnightDark.copy(alpha = 0.75f), CircleShape)
                                .testTag("player_forward10_button")
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = tr("Avancer 10s"), tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }

                // BOTTOM BAR: Seekbar (for VOD/Series), Volume Slider, and Next Episode button
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    if (!item.isLiveChannel && totalDurMs > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatDurationMs(currentPosMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Slider(
                                value = currentPosMs.toFloat(),
                                onValueChange = { newPos ->
                                    currentPosMs = newPos.toLong()
                                    player.seekTo(currentPosMs)
                                },
                                valueRange = 0f..totalDurMs.toFloat().coerceAtLeast(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = OrientTurquoise,
                                    activeTrackColor = OrientElectricBlue
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            )
                            Text(
                                text = formatDurationMs(totalDurMs),
                                fontFamily = JetBrainsMonoFontFamily,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Volume Control
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.width(220.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    player.volume = if (isMuted) 0f else volumeLevel
                                }
                            ) {
                                Icon(
                                    imageVector = if (isMuted || volumeLevel == 0f) {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = "Volume",
                                    tint = OrientTurquoise
                                )
                            }
                            Slider(
                                value = if (isMuted) 0f else volumeLevel,
                                onValueChange = { v ->
                                    isMuted = false
                                    volumeLevel = v
                                    player.volume = v
                                },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = OrientTurquoise,
                                    activeTrackColor = OrientTurquoise
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Next Episode Button for Series
                        if (item.nextEpisode != null) {
                            Button(
                                onClick = { saveProgress(); onNextEpisode(0L) },
                                colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                                modifier = Modifier.testTag("player_next_episode_button")
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Épisode suivant : S%1E%2", item.nextEpisode.seasonNumber, item.nextEpisode.episodeNumber))
                            }
                        } else {
                            Text(
                                text = tr("Lecteur %1 • Audio : %2", if (useVlc) "VLC" else "ExoPlayer", selectedAudioLabel),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        if (errorMessage == null) when {
            showNextNotice -> PlayerNotice(
                title = item.nextEpisode?.let { tr("Épisode suivant : S%1E%2", it.seasonNumber, it.episodeNumber) }.orEmpty(),
                detail = if (SeriesPlayback.autoNext) tr("Dans %1 s • Retour pour annuler", leftMs / 1000L) else item.nextEpisode?.title.orEmpty(),
                action = tr("Lire maintenant"), tag = "next_notice", modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 128.dp)
            ) { saveProgress(); onNextEpisode(0L) }

            isInIntro && SeriesPlayback.introMode == IntroMode.BUTTON -> PlayerNotice(
                title = "", detail = "", action = tr("Passer l'intro"), tag = "intro_notice",
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 128.dp)
            ) { skipIntro() }

            showResumeNotice && hasStarted -> PlayerNotice(
                title = tr("Reprise à %1", formatDurationMs(item.startPositionMs)), detail = if (remote) tr("Bas puis OK pour revenir au début") else "",
                action = tr("Depuis le début"), tag = "resume_notice",
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 128.dp), buttonModifier = Modifier.focusRequester(noticeFocus)
            ) {
                showResumeNotice = false
                player.seekTo(0L)
            }
        }
    }

    if (showIntroDialog && item.seriesId != null) {
        val openedAt = remember { player.currentPosition.coerceAtLeast(0L) }
        IntroDialog(item.seriesId, openedAt) { showIntroDialog = false }
    }

    if (showSleepDialog) SleepTimer.Dialog { showSleepDialog = false }
    LaunchedEffect(SleepTimer.isDue) {
        if (SleepTimer.isDue) onClose(player.currentPosition.coerceAtLeast(0L), player.duration.coerceAtLeast(0L))
    }

    // Quality Selection Dialog
    if (showQualityDialog) {
        val qualities = listOf(
            "Auto (UHD/FHD)" to Int.MAX_VALUE,
            "1080p Full HD (8 Mbps)" to 1080,
            "720p HD (4 Mbps)" to 720,
            tr("480p Économie de données") to 480
        )
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text(tr("Qualité Vidéo du Flux")) },
            text = {
                Column {
                    qualities.forEach { (label, maxHeight) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedQualityLabel = label
                                    player.trackSelectionParameters = player.trackSelectionParameters
                                        .buildUpon()
                                        .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
                                        .build()
                                    showQualityDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = selectedQualityLabel == label,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) {
                    Text(tr("Fermer"))
                }
            }
        )
    }

    // Audio Track Selection Dialog
    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { Text(tr("Sélection de la Piste Audio")) },
            text = {
                Column {
                    if (availableAudioTracks.isEmpty()) Text(tr("Aucun choix pour cette vidéo"))
                    availableAudioTracks.forEach { (trackLabel, track) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showAudioDialog = false
                                    if (!useVlc && trackLabel in unsupportedAudioTracks && PlayerEngines.switchToVlc(item.streamUrl)) {
                                        changeEngine(vlc = true)
                                        return@clickable
                                    }
                                    selectedAudioLabel = trackLabel
                                    player.trackSelectionParameters = player.trackSelectionParameters
                                        .buildUpon()
                                        .setOverrideForType(track)
                                        .build()
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(selected = selectedAudioLabel == trackLabel, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(trackLabel)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) {
                    Text(tr("Fermer"))
                }
            }
        )
    }

    // Subtitle Selection Dialog
    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text(tr("Sous-titres (DVB / WebVTT / SRT)")) },
            text = {
                Column {
                    if (availableSubtitles.isEmpty()) Text(tr("Aucun choix pour cette vidéo"))
                    (listOf("Désactivés") + availableSubtitles.keys).forEach { subLabel ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSubtitleLabel = subLabel
                                    player.trackSelectionParameters = player.trackSelectionParameters
                                        .buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subLabel == "Désactivés")
                                        .apply { availableSubtitles[subLabel]?.let { setOverrideForType(it) } }
                                        .build()
                                    showSubtitleDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(selected = selectedSubtitleLabel == subLabel, onClick = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr(subLabel))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) {
                    Text(tr("Fermer"))
                }
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
fun OrientMiniPlayerPreview(
    streamUrl: String,
    channelName: String,
    programTitle: String,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isBuffering by remember { mutableStateOf(true) }

    var useVlc by remember(streamUrl, PlayerEngines.choice) { mutableStateOf(PlayerEngines.startsWithVlc(streamUrl)) }
    val lease = remember(context, useVlc) {
        val create = { PlayerEngines.create(context, useVlc) { true } }
        if (useVlc) PlayerLease(create(), adopted = false) else LiveSession.takeOrCreate(streamUrl, create)
    }
    val miniPlayer = lease.player
    val pace = remember { ZapPace() }
    val scope = rememberCoroutineScope()
    var hasStarted by remember(streamUrl) { mutableStateOf(false) }

    LaunchedEffect(miniPlayer, streamUrl) {
        miniPlayer.volume = 0.85f
        if (lease.isAlreadyPlaying()) {
            LiveSession.playing(lease, streamUrl)
            hasStarted = miniPlayer.playbackState == Player.STATE_READY
            isBuffering = !hasStarted
            miniPlayer.play()
            return@LaunchedEffect
        }
        isBuffering = true
        pace.leaveChannel(miniPlayer)
        LiveSession.playing(lease, streamUrl)
        miniPlayer.setMediaItem(MediaItem.fromUri(LiveFormats.resolve(streamUrl)))
        miniPlayer.prepare()
        miniPlayer.playWhenReady = true
    }

    PauseInBackground(miniPlayer, isLive = true)

    DisposableEffect(miniPlayer, streamUrl) {
        var reconnection: Job? = null
        var cuts = 0
        val listener = object : Player.Listener {
            fun reconnectSoon() {
                val wait = if (cuts == 0) 300L else (1_000L * cuts).coerceAtMost(5_000L)
                cuts++
                isBuffering = true
                reconnection?.cancel()
                reconnection = scope.launch {
                    delay(wait)
                    miniPlayer.reconnectToLive()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    LiveFormats.started(streamUrl)
                    DecoderReuse.started()
                    hasStarted = true
                    cuts = 0
                } else if (playbackState == Player.STATE_ENDED) {
                    miniPlayer.stop()
                    if (hasStarted) reconnectSoon()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!useVlc && tracks.needsVlc() && PlayerEngines.switchToVlc(streamUrl)) useVlc = true
            }

            override fun onPlayerError(error: PlaybackException) {
                if (DecoderReuse.shouldRetry(error)) miniPlayer.reconnectToLive()
                else if (!hasStarted && LiveFormats.fallBackToHls(streamUrl)) {
                    reconnection = scope.launch {
                        miniPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
                        miniPlayer.prepare()
                    }
                } else if (!useVlc && error.needsVlc() && PlayerEngines.switchToVlc(streamUrl)) useVlc = true
                else if (hasStarted) reconnectSoon()
            }
        }
        miniPlayer.addListener(listener)
        onDispose {
            reconnection?.cancel()
            miniPlayer.removeListener(listener)
        }
    }

    StayLive(miniPlayer, streamUrl, isLive = true) {
        miniPlayer.stop()
        isBuffering = true
        miniPlayer.reconnectToLive()
    }

    DisposableEffect(lease) {
        onDispose { LiveSession.release(lease) }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background( Color.Black)
            .border(1.dp, OrientElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable { onOpenFullscreen() }
            .testTag("mini_player_preview")
    ) {
        VideoSurface(miniPlayer, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, keepScreenOn = false, Modifier.fillMaxSize())

        if (isBuffering) {
            SlowChannelText(streamUrl, Modifier.align(Alignment.Center))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(Brush.horizontalGradient(listOf(PromoEnd.copy(alpha = 0.9f), Color.Transparent)))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = channelName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = programTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isBuffering) OpeningBar(streamUrl, Modifier.align(Alignment.BottomCenter))
    }
}

internal fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
