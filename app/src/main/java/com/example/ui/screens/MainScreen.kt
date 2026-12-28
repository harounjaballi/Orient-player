package com.example.ui.screens

import com.example.ui.theme.rememberTvFocusScope
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.SwapHoriz
import com.example.ui.theme.NightBlue
import com.example.ui.theme.Blue
import com.example.core.i18n.tr
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.core.ResumeNotification
import com.example.R
import com.example.remote.OrientRemote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.CalendarMonth
import com.example.BuildConfig
import com.example.core.UpdateState
import com.example.ui.viewmodel.CatalogSection
import com.example.data.local.DeviceStatus
import com.example.ui.player.OrientFullscreenVideoPlayer
import com.example.ui.player.SleepTimer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientCardNavy
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientEmerald
import com.example.ui.theme.OrientGradientButton
import com.example.ui.theme.OrientGradientPill
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import com.example.ui.viewmodel.OrientNavTab
import com.example.ui.viewmodel.OrientViewModel

/** Les écrans de l'app, et par-dessus les messages de l'administrateur, visibles même avant l'activation. */
@Composable
fun OrientMainScreen(viewModel: OrientViewModel, remote: OrientRemote) {
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val playback by viewModel.fullscreenPlayback.collectAsStateWithLifecycle()
    val renewal by viewModel.renewal.collectAsStateWithLifecycle()
    val whatsapp by viewModel.whatsapp.collectAsStateWithLifecycle()
    val identity by viewModel.deviceIdentity.collectAsStateWithLifecycle()
    val typedChannel by viewModel.typedChannel.collectAsStateWithLifecycle()
    val showActivation by viewModel.showActivation.collectAsStateWithLifecycle()
    val isContentReady by viewModel.isContentReady.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    var askExit by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            // Dernière minute de la minuterie : OK garde la lecture, sans rien ouvrir d'autre.
            val isOk = event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER
            val wasEnding = SleepTimer.isEnding
            if (wasEnding && isOk && event.nativeKeyEvent.action == KeyEvent.ACTION_UP) SleepTimer.set(null)
            wasEnding && isOk
        }.channelNumberKeys(
            isTyping = typedChannel != null, onDigit = { viewModel.typeChannelDigit(it) },
            onConfirm = { viewModel.openTypedChannel() }, onCancel = { viewModel.cancelTypedChannel() }, onGuide = { viewModel.openGuide() }, onPreviousChannel = { viewModel.openPreviousChannel() }
        )
    ) {
        // Avant le contenu : chaque écran garde son propre Retour, et seul celui qui fermerait l'application arrive ici.
        BackHandler { askExit = true }
        MainContent(viewModel, remote, onExit = { askExit = true })
        SleepTimer.Host(isPlaying = playback != null, modifier = Modifier.align(Alignment.BottomCenter)) { viewModel.selectTab(OrientNavTab.HOME_HUB) }
        typedChannel?.let { TypedChannelCard(it, Modifier.align(Alignment.TopEnd)) }
        // Jamais pendant une vidéo.
        if (playback == null) UpdateDialog(
            update, onDownload = { viewModel.downloadUpdate(it) }, onInstall = { viewModel.installUpdate(it) },
            onOpenPermission = { viewModel.openUpdatePermission() }, onDismiss = { viewModel.dismissUpdate() }
        )
        // Une seule fenêtre à la fois : la mise à jour et les messages passent avant.
        val updateIsSilent = update is UpdateState.None || update is UpdateState.Checking || update is UpdateState.UpToDate || update is UpdateState.CheckFailed
        if (playback == null && showActivation == false && isContentReady && notices.isEmpty() && updateIsSilent) renewal?.let { due ->
            RenewalDialog(due, whatsapp, identity.virtualMac, onDismiss = { viewModel.closeRenewal(due) })
        }
        if (askExit) ExitDialog(onExit = { activity?.finishAndRemoveTask() }, onStay = { askExit = false })
        AdminNoticeHost(notices, isPlaying = playback != null, onClose = { viewModel.closeNotice(it) })
    }
}

@Composable
private fun MainContent(viewModel: OrientViewModel, remote: OrientRemote, onExit: () -> Unit) {
    val identity by viewModel.deviceIdentity.collectAsStateWithLifecycle()
    val previousChannel by viewModel.previousChannel.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val selectedHomeCardIndex by viewModel.selectedHomeCardIndex.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sectionSearch by viewModel.sectionSearch.collectAsStateWithLifecycle()
    fun sectionQuery(tab: OrientNavTab) = sectionSearch?.takeIf { it.first == tab }?.second.orEmpty()
    val selectedLiveCat by viewModel.selectedLiveCategory.collectAsStateWithLifecycle()
    val selectedMovieCat by viewModel.selectedMovieCategory.collectAsStateWithLifecycle()
    val selectedSeriesCat by viewModel.selectedSeriesCategory.collectAsStateWithLifecycle()
    val selectedChannel by viewModel.selectedChannel.collectAsStateWithLifecycle()
    val selectedMovieDetail by viewModel.selectedMovieDetail.collectAsStateWithLifecycle()
    val selectedSeriesDetail by viewModel.selectedSeriesDetail.collectAsStateWithLifecycle()
    val fullscreenPlayback by viewModel.fullscreenPlayback.collectAsStateWithLifecycle()
    val showMacModal by viewModel.showMacActivationModal.collectAsStateWithLifecycle()
    val showRemotePairing by viewModel.showRemotePairing.collectAsStateWithLifecycle()
    val showQuickMenu by viewModel.showQuickMenuModal.collectAsStateWithLifecycle()

    val currentDeviceRecord by viewModel.device.collectAsStateWithLifecycle()
    val deviceStatus by viewModel.deviceStatus.collectAsStateWithLifecycle()
    val showActivation by viewModel.showActivation.collectAsStateWithLifecycle()
    val isContentReady by viewModel.isContentReady.collectAsStateWithLifecycle()
    val isCheckingActivation by viewModel.isCheckingActivation.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val importingPlaylistIds by viewModel.importingPlaylistIds.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val liveCatalog by viewModel.liveCatalog.collectAsStateWithLifecycle()
    val movieCatalog by viewModel.movieCatalog.collectAsStateWithLifecycle()
    val seriesCatalog by viewModel.seriesCatalog.collectAsStateWithLifecycle()
    val visibleChannels by viewModel.visibleChannels.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val continueItems by viewModel.continueWatching.collectAsStateWithLifecycle()
    val isDetailOpen by viewModel.isDetailOpen.collectAsStateWithLifecycle()
    val seriesDetails by viewModel.seriesDetails.collectAsStateWithLifecycle()
    val recommendedItems by viewModel.recommendedItems.collectAsStateWithLifecycle()
    val radioStations by viewModel.radioStations.collectAsStateWithLifecycle()
    val radiosMessage by viewModel.radiosMessage.collectAsStateWithLifecycle()
    val movies by viewModel.movies.collectAsStateWithLifecycle()
    val seriesList by viewModel.seriesList.collectAsStateWithLifecycle()
    val selectedEpisodes by viewModel.selectedEpisodes.collectAsStateWithLifecycle()
    val episodesMessage by viewModel.episodesMessage.collectAsStateWithLifecycle()
    val catchUpPrograms by viewModel.catchUpPrograms.collectAsStateWithLifecycle()
    val catchUpChannel by viewModel.catchUpChannel.collectAsStateWithLifecycle()
    val catchUpMessage by viewModel.catchUpMessage.collectAsStateWithLifecycle()

    val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val parentalEnabled by viewModel.parentalEnabled.collectAsStateWithLifecycle()
    val isAdultUnlocked by viewModel.isAdultUnlockedSession.collectAsStateWithLifecycle()
    val autoUpdatePlaylist by viewModel.autoUpdatePlaylist.collectAsStateWithLifecycle()
    val cacheSizeLabel by viewModel.cacheSizeLabel.collectAsStateWithLifecycle()
    val serverStatus by viewModel.serverStatus.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBannerMessage.collectAsStateWithLifecycle()

    val activePlaylistId by viewModel.activePlaylistId.collectAsStateWithLifecycle()
    val activePlaylist = playlists.find { it.id == activePlaylistId }
    var showPlaylistChooser by rememberSaveable { mutableStateOf(false) }
    var showAddPlaylist by rememberSaveable { mutableStateOf(false) }

    var organizedSection by rememberSaveable { mutableStateOf<CatalogSection?>(null) }
    var showDiagnostic by rememberSaveable { mutableStateOf(false) }
    val startOnLastChannel by viewModel.startOnLastChannel.collectAsStateWithLifecycle()

    var favoriteSection by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(currentTab) {
        if (currentTab == OrientNavTab.RADIOS || currentTab == OrientNavTab.SEARCH) viewModel.loadRadios()
    }

    val whatsapp by viewModel.whatsapp.collectAsStateWithLifecycle()
    AskForReminders(shouldAsk = fullscreenPlayback == null && continueItems.isNotEmpty())

    if (showActivation != false) {
        // Null : la base n'est pas encore lue, on garde le fond pour ne pas faire clignoter l'écran d'activation.
        if (showActivation == null) Box(modifier = Modifier.fillMaxSize().background(NightBlue))
        else ActivationScreen(
            identity = identity,
            device = currentDeviceRecord,
            status = deviceStatus,
            serverStatus = serverStatus,
            whatsapp = whatsapp,
            isChecking = isCheckingActivation,
            onRefresh = { viewModel.refreshActivation() },
            onExit = onExit
        )
        return
    }

    if (!isContentReady) {
        LoadingScreen(isDownloading = importingPlaylistIds.isNotEmpty(), onSkip = { viewModel.openWithoutWaiting() })
        return
    }

    if (fullscreenPlayback == null && currentTab != OrientNavTab.HOME_HUB) {
        BackHandler {
            viewModel.selectTab(if (currentTab == OrientNavTab.GUIDE) OrientNavTab.LIVE_TV else OrientNavTab.HOME_HUB)
        }
    }

    if (fullscreenPlayback != null) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { OrientFullscreenVideoPlayer(
            item = fullscreenPlayback!!,
            onClose = { posMs, durMs -> viewModel.savePlaybackProgressAndClose(posMs, durMs) },
            onZapChannel = { delta -> viewModel.zapChannel(delta) },
            onPreviousChannel = if (previousChannel == null) null else ({ viewModel.openPreviousChannel() }),
            onSaveProgress = { posMs, durMs -> fullscreenPlayback?.let { viewModel.savePlaybackProgress(it, posMs, durMs) } },
            onNextEpisode = { durMs -> viewModel.triggerNextEpisodeIfAvailable(durMs) },
            channelMenu = { close ->
                ChannelMenu(
                    catalog = liveCatalog,
                    initialCategory = selectedLiveCat,
                    selectedChannel = selectedChannel,
                    isLocked = { it.isAdult && parentalEnabled && !isAdultUnlocked },
                    onSelectCategory = { viewModel.selectLiveCategory(it) },
                    onSelectChannel = { viewModel.selectChannel(it, openFullscreen = true) },
                    onToggleFavorite = { viewModel.toggleChannelFavorite(it) },
                    onVerifyParentalPin = { viewModel.verifyParentalPin(it) },
                    onClose = close
                )
            }
        ) }
        return
    }

    organizedSection?.let { section ->
        CategoryOrganizer(
            section = section,
            serverCategories = when (section) {
                CatalogSection.LIVE -> liveCatalog.serverCategories
                CatalogSection.MOVIES -> movieCatalog.serverCategories
                CatalogSection.SERIES -> seriesCatalog.serverCategories
            },
            layout = viewModel.categoryLayout(section).value,
            onSave = { viewModel.setCategoryLayout(section, it) },
            onDismiss = { organizedSection = null }
        )
    }
    if (showDiagnostic) DiagnosticDialog(
        identity, if (activePlaylist == null) playlists else listOf(activePlaylist),
        hasNewerVersion = { viewModel.hasNewerVersion() }, onDismiss = { showDiagnostic = false }
    )

    // Ces écrans ont leur propre barre du haut et leur propre barre de commandes (OrientFrame).
    val hasOwnFrame = currentTab in setOf(
        OrientNavTab.LIVE_TV, OrientNavTab.GUIDE, OrientNavTab.MOVIES, OrientNavTab.SERIES, OrientNavTab.RADIOS, OrientNavTab.FAVORITES
    )
    val showsLiveTv = currentTab == OrientNavTab.LIVE_TV
    val tvFocus = rememberTvFocusScope(currentTab, enabled = !hasOwnFrame)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OrientGradients.BackgroundVerticalBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .then(tvFocus.root)
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            if (showsLiveTv) {
                                viewModel.zapChannel(if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1)
                            }
                            showsLiveTv
                        }
                        KeyEvent.KEYCODE_MENU -> {
                            viewModel.setShowQuickMenuModal(true)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
    ) {
        if (currentTab != OrientNavTab.HOME_HUB && !hasOwnFrame) {
            OrientSubScreenTopBar(
                currentTab = currentTab,
                virtualMac = identity.virtualMac,
                onBackToHome = { viewModel.selectTab(OrientNavTab.HOME_HUB) },
                onSelectTab = { viewModel.selectTab(it) },
                onOpenMacDialog = { viewModel.setShowMacActivationModal(true) }
            )
        }

        AnimatedVisibility(visible = bannerMessage != null) {
            Surface(
                color = OrientCardNavy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .border(1.dp, OrientGradients.ActiveBorderBrush, RoundedCornerShape(10.dp))
                    .clickable { viewModel.dismissBannerMessage() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bannerMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = tr("Fermer"),
                        style = MaterialTheme.typography.labelSmall,
                        color = OrientTurquoise,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).then(tvFocus.target)) {
            when (currentTab) {
                OrientNavTab.HOME_HUB -> HomeHubScreen(
                    selectedCardIndex = selectedHomeCardIndex,
                    recommendedItems = recommendedItems,
                    continueItems = continueItems,
                    onContinue = { viewModel.resumeItem(it) },
                    virtualMac = identity.virtualMac,
                    activePlaylistName = playlists.takeIf { it.isNotEmpty() }?.let { activePlaylist?.name ?: tr("Toutes les playlists") },
                    onFocusCard = { viewModel.selectHomeCardIndex(it) },
                    onChoosePlaylist = { showPlaylistChooser = true },
                    onAddPlaylist = { showAddPlaylist = true },
                    onSelectCard = { index, targetTab ->
                        viewModel.selectHomeCardIndex(index)
                        viewModel.selectTab(targetTab)
                    },
                    onPlayRecommended = { item -> viewModel.openRecommendedItem(item) },
                    onSeeAllRecommended = { viewModel.selectTab(OrientNavTab.MOVIES) },
                    onOpenSettings = { viewModel.selectTab(OrientNavTab.SETTINGS) },
                    onOpenRemote = { viewModel.setShowRemotePairing(true) },
                    onOpenMacDialog = { viewModel.setShowMacActivationModal(true) }
                )

                OrientNavTab.LIVE_TV -> LiveTvScreen(
                    catalog = liveCatalog,
                    selectedCategory = selectedLiveCat,
                    selectedChannel = selectedChannel,
                    searchQuery = sectionQuery(OrientNavTab.LIVE_TV),
                    onSearchChange = { viewModel.searchInSection(it) },
                    parentalEnabled = parentalEnabled,
                    isAdultUnlocked = isAdultUnlocked,
                    isImporting = importingPlaylistIds.isNotEmpty(),
                    tabTitle = { tr(it.titleFr) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                    onSelectCategory = { viewModel.selectLiveCategory(it) },
                    onSelectChannel = { ch, fullscreen -> viewModel.selectChannel(ch, fullscreen) },
                    onToggleFavorite = { viewModel.toggleChannelFavorite(it) },
                    onZapChannel = { viewModel.zapChannel(it) },
                    onVerifyParentalPin = { viewModel.verifyParentalPin(it) }
                )

                OrientNavTab.GUIDE -> {
                    val guidePrograms by viewModel.guidePrograms.collectAsStateWithLifecycle()
                    GuideScreen(
                        catalog = liveCatalog,
                        programs = guidePrograms,
                        selectedCategory = selectedLiveCat,
                        selectedChannel = selectedChannel,
                        isLocked = { it.isAdult && parentalEnabled && !isAdultUnlocked },
                        tabTitle = { tr(it.titleFr) },
                        onSelectTab = { viewModel.selectTab(it) },
                        onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                        onSelectCategory = { viewModel.selectLiveCategory(it) },
                        onShowRows = { viewModel.showGuideRows(it) },
                        onOpenChannel = { viewModel.selectChannel(it, openFullscreen = true) },
                        onVerifyParentalPin = { viewModel.verifyParentalPin(it) },
                        onAddPlaylist = { viewModel.selectTab(OrientNavTab.PLAYLISTS) }
                    )
                }

                OrientNavTab.MOVIES -> MoviesScreen(
                    catalog = movieCatalog,
                    selectedCategory = selectedMovieCat,
                    searchQuery = sectionQuery(OrientNavTab.MOVIES),
                    onSearchChange = { viewModel.searchInSection(it) },
                    selectedMovie = selectedMovieDetail,
                    isImporting = importingPlaylistIds.isNotEmpty(),
                    tabTitle = { tr(it.titleFr) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                    onSelectCategory = { viewModel.selectMovieCategory(it) },
                    onSelectMovie = { viewModel.openMovieDetail(it) },
                    onPlayMovie = { movie, resume -> viewModel.playMovie(movie, resume) },
                    onToggleFavorite = { viewModel.toggleMovieFavorite(it) },
                    isDetailOpen = isDetailOpen,
                    onOpenDetail = { viewModel.setDetailOpen(it) },
                    loadDetails = { viewModel.detailsOf(it) }
                )

                OrientNavTab.SERIES -> SeriesScreen(
                    catalog = seriesCatalog,
                    episodes = selectedEpisodes,
                    episodesMessage = tr(episodesMessage),
                    selectedCategory = selectedSeriesCat,
                    searchQuery = sectionQuery(OrientNavTab.SERIES),
                    onSearchChange = { viewModel.searchInSection(it) },
                    selectedSeries = selectedSeriesDetail,
                    isImporting = importingPlaylistIds.isNotEmpty(),
                    tabTitle = { tr(it.titleFr) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                    onSelectCategory = { viewModel.selectSeriesCategory(it) },
                    onSelectSeries = { viewModel.openSeriesDetail(it) },
                    onPlayEpisode = { series, ep, resume -> viewModel.playEpisode(series, ep, resume) },
                    onToggleFavorite = { viewModel.toggleSeriesFavorite(it) },
                    details = seriesDetails?.takeIf { it.first == selectedSeriesDetail?.id }?.second,
                    isDetailOpen = isDetailOpen,
                    onOpenDetail = { viewModel.setDetailOpen(it) }
                )

                OrientNavTab.RADIOS -> RadiosScreen(
                    stations = radioStations,
                    message = tr(radiosMessage),
                    searchQuery = searchQuery,
                    tabTitle = { tr(it.titleFr) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                    onOpenFullscreen = { viewModel.playRadioStation(it) }
                )

                OrientNavTab.FAVORITES -> FavoritesScreen(
                    channels = visibleChannels,
                    movies = movies,
                    seriesList = seriesList,
                    selectedSection = favoriteSection,
                    tabTitle = { tr(it.titleFr) },
                    onSelectTab = { viewModel.selectTab(it) },
                    onOpenMenu = { viewModel.setShowQuickMenuModal(true) },
                    onSelectSection = { favoriteSection = it },
                    onPlayChannel = { viewModel.selectChannel(it, true) },
                    onOpenMovie = { viewModel.selectTab(OrientNavTab.MOVIES); viewModel.openMovieDetail(it) },
                    onOpenSeries = { viewModel.selectTab(OrientNavTab.SERIES); viewModel.openSeriesDetail(it) },
                    onToggleChannelFav = { viewModel.toggleChannelFavorite(it) },
                    onToggleMovieFav = { viewModel.toggleMovieFavorite(it) },
                    onToggleSeriesFav = { viewModel.toggleSeriesFavorite(it) }
                )

                OrientNavTab.SEARCH -> GlobalSearchScreen(
                    searchQuery = searchQuery,
                    channels = visibleChannels,
                    movies = movies,
                    seriesList = seriesList,
                    radios = radioStations,
                    onSearchChange = { viewModel.updateSearchQuery(it) },
                    onPlayChannel = { viewModel.selectChannel(it, true) },
                    onOpenMovie = {
                        viewModel.selectTab(OrientNavTab.MOVIES)
                        viewModel.openMovieDetail(it)
                    },
                    onOpenSeries = {
                        viewModel.selectTab(OrientNavTab.SERIES)
                        viewModel.openSeriesDetail(it)
                    },
                    onPlayRadio = { viewModel.playRadioStation(it) }
                )

                OrientNavTab.CATCH_UP -> CatchUpScreen(
                    channels = visibleChannels,
                    selectedChannel = catchUpChannel,
                    message = tr(catchUpMessage),
                    onSelectChannel = { viewModel.selectCatchUpChannel(it) },
                    programs = catchUpPrograms,
                    searchQuery = searchQuery,
                    onPlayCatchUp = { viewModel.playCatchUpProgram(it) }
                )

                OrientNavTab.PLAYLISTS -> PlaylistsScreen(
                    playlists = playlists,
                    activeId = activePlaylistId,
                    onSelect = { viewModel.selectPlaylist(it) },
                    clientSiteUrl = BuildConfig.CLIENT_SITE_URL,
                    isRefreshing = isRefreshing,
                    importingIds = importingPlaylistIds,
                    onAdd = { showAddPlaylist = true },
                    onImportFile = { viewModel.importM3uFile(it) },
                    onRefresh = { viewModel.syncNow() },
                    onDelete = { viewModel.deletePlaylist(it) }
                )

                OrientNavTab.SETTINGS -> SettingsScreen(
                    update = update,
                    onCheckUpdate = { viewModel.checkForUpdate() },
                    startOnLastChannel = startOnLastChannel,
                    onToggleStartOnLast = { viewModel.setStartOnLastChannel(it) },
                    onOrganize = { organizedSection = it },
                    onDiagnostic = { showDiagnostic = true },
                    identity = identity,
                    currentLanguage = language,
                    currentTheme = themeStyle,
                    autoUpdatePlaylist = autoUpdatePlaylist,
                    parentalEnabled = parentalEnabled,
                    cacheSizeLabel = cacheSizeLabel,
                    serverStatus = serverStatus,
                    onSelectLanguage = { viewModel.setAppLanguage(it) },
                    onSelectTheme = { viewModel.setThemeStyle(it) },
                    onSelectPlayer = { viewModel.setPlayerEngine(it) },
                    onToggleAutoUpdate = { viewModel.setAutoUpdatePlaylist(it) },
                    onUpdateParental = { enabled, currentPin, newPin -> viewModel.updateParentalControl(enabled, currentPin, newPin) },
                    onRefreshPlaylists = { viewModel.syncNow() },
                    onClearCache = { viewModel.clearCache() },
                    onResetApp = { viewModel.resetEntireApplication() }
                )
            }
        }

        // BOTTOM STATUS & REMOTE CONTROL BAR
        if (!hasOwnFrame) OrientTvBottomStatusBar(
            serverStatusText = serverStatus,
            isServerActive = deviceStatus == DeviceStatus.ACTIVE.name,
            onOkSelect = {
                if (currentTab == OrientNavTab.HOME_HUB) {
                    viewModel.activateSelectedHomeCard()
                }
            },
            onReturnBack = {
                if (currentTab != OrientNavTab.HOME_HUB) {
                    viewModel.selectTab(OrientNavTab.HOME_HUB)
                } else {
                    viewModel.setShowMacActivationModal(true)
                }
            },
            onOpenMenu = { viewModel.setShowQuickMenuModal(true) }
        )
    }

    if (showRemotePairing) RemotePairingDialog(remote) { viewModel.setShowRemotePairing(false) }

    if (showQuickMenu) {
        OrientQuickMenuDialog(
            virtualMac = identity.virtualMac,
            activationCode = identity.activationCode,
            onDismiss = { viewModel.setShowQuickMenuModal(false) },
            onNavigateTab = { tab ->
                viewModel.setShowQuickMenuModal(false)
                viewModel.selectTab(tab)
            },
            onOpenRemote = {
                viewModel.setShowQuickMenuModal(false)
                viewModel.setShowRemotePairing(true)
            },
            activePlaylistName = activePlaylist?.name ?: tr("Toutes les playlists"),
            onChoosePlaylist = {
                viewModel.setShowQuickMenuModal(false)
                showPlaylistChooser = true
            },
            onOpenMacModal = {
                viewModel.setShowQuickMenuModal(false)
                viewModel.setShowMacActivationModal(true)
            }
        )
    }

    if (showPlaylistChooser) {
        PlaylistChooserDialog(
            playlists = playlists,
            activeId = activePlaylistId,
            importingIds = importingPlaylistIds,
            onSelect = {
                showPlaylistChooser = false
                viewModel.selectPlaylist(it)
            },
            onAdd = {
                showPlaylistChooser = false
                showAddPlaylist = true
            },
            onDismiss = { showPlaylistChooser = false }
        )
    }

    if (showAddPlaylist) {
        AddPlaylistDialog(
            onDismiss = { showAddPlaylist = false },
            onConfirm = { name, protocol, url, user, pass, mac ->
                showAddPlaylist = false
                viewModel.addPlaylist(name, protocol, url, user, pass, mac)
            }
        )
    }

    if (showMacModal) {
        ActivationMacDialog(
            identity = identity,
            deviceRecord = currentDeviceRecord,
            deviceStatus = deviceStatus,
            serverStatus = serverStatus,
            onDismiss = { viewModel.setShowMacActivationModal(false) },
            onSyncBackend = { viewModel.syncNow() },
            onCopyFeedback = { viewModel.postMessage(it) }
        )
    }
}

/** Téléphone, Android 13 et plus : l'autorisation du rappel de reprise est demandée une seule fois, après une lecture interrompue. */
@Composable
private fun AskForReminders(shouldAsk: Boolean) {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(shouldAsk) {
        if (!shouldAsk || Build.VERSION.SDK_INT < 33 || !ResumeNotification.isUseful(context)) return@LaunchedEffect
        val prefs = context.getSharedPreferences("orient_settings_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("reminders_asked", false)) return@LaunchedEffect
        prefs.edit().putBoolean("reminders_asked", true).apply()
        runCatching { request.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}

@Composable
private fun OrientTvBottomStatusBar(
    serverStatusText: String,
    isServerActive: Boolean,
    onOkSelect: () -> Unit,
    onReturnBack: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(OrientMidnightDark)
    ) {
        HorizontalDivider(color = OrientBorderBlue, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("footer_server_status")
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (isServerActive) OrientEmerald else OrientCoralRed)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr(serverStatusText),
                    color = if (isServerActive) OrientEmerald else OrientCoralRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // (OK) Sélectionner with Electric Blue -> Turquoise gradient badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOkSelect() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("footer_ok_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(OrientGradients.PrimaryButtonBrush)
                            .border(1.dp, OrientTurquoise, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OK",
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Sélectionner"),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // (↩) Retour
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onReturnBack() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("footer_retour_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.2.dp, OrientTurquoise, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = tr("Retour"),
                            tint = OrientTurquoise,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Retour"),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // (≡) Menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenMenu() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("footer_menu_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.2.dp, OrientTurquoise, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = tr("Menu"),
                            tint = OrientTurquoise,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = tr("Menu"),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun OrientSubScreenTopBar(
    currentTab: OrientNavTab,
    virtualMac: String,
    onBackToHome: () -> Unit,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMacDialog: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(OrientMidnightDark)
            .border(width = 1.dp, color = OrientBorderBlue)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onBackToHome() }
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("subscreen_back_home_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = tr("Retour à l'accueil"),
                tint = OrientTurquoise,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Image(
                painter = painterResource(id = R.drawable.ic_orient_brand_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            BrandName(18.sp, OrientGradients.PrimaryButtonBrush)
        }

        // Scrollable Module Tabs with Electric Blue -> Turquoise Gradient Active Pill
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(OrientNavTab.entries) { tab ->
                val isSelected = tab == currentTab
                val label = tr(tab.titleFr)
                OrientGradientPill(
                    selected = isSelected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("top_nav_chip_${tab.name}")
                ) {
                    Icon(
                        imageVector = iconForTab(tab),
                        contentDescription = null,
                        tint = if (isSelected) Color.White else OrientTextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else OrientTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Virtual MAC QR Button with Active Gradient Border
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(OrientGradients.CardActiveSurfaceBrush)
                .border(1.dp, OrientGradients.ActiveBorderBrush, RoundedCornerShape(8.dp))
                .clickable { onOpenMacDialog() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("subscreen_mac_qr_btn")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = "MAC QR",
                    tint = OrientTurquoise,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = virtualMac,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OrientQuickMenuDialog(
    virtualMac: String,
    activationCode: String,
    onDismiss: () -> Unit,
    onNavigateTab: (OrientNavTab) -> Unit,
    activePlaylistName: String,
    onChoosePlaylist: () -> Unit,
    onOpenMacModal: () -> Unit,
    onOpenRemote: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = OrientDeepNavy,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .border(
                    width = 1.5.dp,
                    brush = OrientGradients.ActiveBorderBrush,
                    shape = RoundedCornerShape(22.dp)
                )
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("MENU PRINCIPAL ORIENT PLAYER"),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "MAC: $virtualMac",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = OrientTurquoise
                    )
                }

                HorizontalDivider(color = OrientBorderBlue)

                QuickMenuOptionButton(
                    icon = Icons.Default.Home,
                    title = tr("Accueil Orient Player"),
                    subtitle = tr("Interface principale TV en direct, Films, Séries, Radios"),
                    onClick = { onNavigateTab(OrientNavTab.HOME_HUB) }
                )

                QuickMenuOptionButton(
                    icon = Icons.Default.SwapHoriz,
                    title = tr("Changer de playlist"),
                    subtitle = tr("Playlist affichée : %1", activePlaylistName),
                    onClick = onChoosePlaylist
                )

                QuickMenuOptionButton(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Orient Remote",
                    subtitle = tr("Utiliser le téléphone comme télécommande"),
                    onClick = onOpenRemote
                )

                QuickMenuOptionButton(
                    icon = Icons.Default.QrCode2,
                    title = tr("Adresse MAC Virtuelle & QR Code"),
                    subtitle = tr("MAC : %1 • Code : %2", virtualMac, activationCode),
                    onClick = onOpenMacModal
                )

                QuickMenuOptionButton(
                    icon = Icons.Default.History,
                    title = "Catch Up TV / Replay",
                    subtitle = tr("Revoir les programmes TV diffusés ces derniers jours"),
                    onClick = { onNavigateTab(OrientNavTab.CATCH_UP) }
                )

                QuickMenuOptionButton(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    title = tr("Mes playlists"),
                    subtitle = tr("Ajouter, actualiser ou supprimer une playlist Xtream, M3U ou Stalker"),
                    onClick = { onNavigateTab(OrientNavTab.PLAYLISTS) }
                )

                QuickMenuOptionButton(
                    icon = Icons.Default.Settings,
                    title = tr("Paramètres & Contrôle Parental"),
                    subtitle = tr("Langue, Thème, Cache, Mise à jour playlist et Code PIN"),
                    onClick = { onNavigateTab(OrientNavTab.SETTINGS) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(tr("Fermer"), color = OrientTurquoise)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMenuOptionButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        color = OrientCardNavy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OrientBorderBlue, RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(OrientGradients.PrimaryButtonBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTextSecondary
                )
            }
        }
    }
}

private fun iconForTab(tab: OrientNavTab): ImageVector {
    return when (tab) {
        OrientNavTab.HOME_HUB -> Icons.Default.Home
        OrientNavTab.LIVE_TV -> Icons.Default.LiveTv
        OrientNavTab.GUIDE -> Icons.Default.CalendarMonth
        OrientNavTab.MOVIES -> Icons.Default.Movie
        OrientNavTab.SERIES -> Icons.Default.VideoLibrary
        OrientNavTab.RADIOS -> Icons.Default.Radio
        OrientNavTab.FAVORITES -> Icons.Default.Star
        OrientNavTab.SEARCH -> Icons.Default.Search
        OrientNavTab.CATCH_UP -> Icons.Default.History
        OrientNavTab.PLAYLISTS -> Icons.AutoMirrored.Filled.PlaylistPlay
        OrientNavTab.SETTINGS -> Icons.Default.Settings
    }
}
