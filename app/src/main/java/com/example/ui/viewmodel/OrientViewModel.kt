package com.example.ui.viewmodel

import com.example.ui.player.PlayerEngine
import com.example.ui.player.PlayerEngines
import com.example.ui.player.SeriesPlayback
import com.example.ui.player.TrackPreferences
import com.example.core.ResumeNotification
import com.example.core.AppUpdater
import com.example.core.UpdateState
import android.os.SystemClock
import com.example.ui.theme.OrientColors
import com.example.core.i18n.AppText
import com.example.core.i18n.tr
import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.annotation.VisibleForTesting
import com.example.data.remote.AdminNotice
import com.example.data.remote.MediaDetails
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.security.DeviceIdentity
import com.example.core.security.VirtualMacManager
import com.example.data.local.CatchUpProgram
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceStatus
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.OrientDatabase
import com.example.data.local.PlaylistConfigEntity
import com.example.core.CrashReports
import com.example.core.Renewal
import com.example.data.local.PlaylistProtocol
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.local.epgKey
import com.example.data.remote.RadioService
import com.example.data.remote.RadioStation
import com.example.data.repository.OrientRepository
import com.example.ui.theme.OrientThemeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Numéro de chaîne en train d'être composé. [name] : chaîne trouvée, ou null. */
data class TypedChannel(val digits: String, val name: String?)

enum class OrientNavTab(val titleFr: String) {
    HOME_HUB("Accueil"),
    LIVE_TV("TV en direct"),
    GUIDE("Guide TV"),
    MOVIES("Films"),
    SERIES("Séries"),
    RADIOS("Radios"),
    FAVORITES("Favoris"),
    SEARCH("Recherche"),
    CATCH_UP("Catch Up"),
    PLAYLISTS("Mes playlists"),
    SETTINGS("Paramètres")
}

enum class AppLanguage(val code: String, val label: String) {
    FR("fr", "Français"),
    EN("en", "English"),
    AR("ar", "العربية")
}

data class ActivePlaybackItem(
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val logoOrPosterUrl: String,
    val isLiveChannel: Boolean,
    val channelId: Long? = null,
    val movieId: Long? = null,
    val seriesId: Long? = null,
    val episodeId: Long? = null,
    val nextEpisode: EpisodeEntity? = null,
    val startPositionMs: Long = 0L
)

/** Élément mis en avant sur l'accueil. [views] vaut 0 pour un ajout récent, affiché tant que rien n'a été regardé. */
data class RecommendedMediaItem(
    val id: String,
    val title: String,
    val categoryBadge: String,
    val posterUrl: String,
    val movie: VodMovieEntity? = null,
    val series: SeriesEntity? = null,
    val views: Int = 0
)

/** Film ou épisode à poursuivre depuis l'accueil. */
data class ContinueItem(
    val lastWatchedMillis: Long,
    val movie: VodMovieEntity? = null,
    val series: SeriesEntity? = null,
    val episode: EpisodeEntity? = null
) {
    val id: String get() = if (movie != null) "m${movie.id}" else "s${series?.id}"
    val title: String get() = movie?.title ?: series?.title.orEmpty()
    val posterUrl: String get() = movie?.posterUrl ?: series?.posterUrl.orEmpty()
    val positionMs: Long get() = movie?.resumePositionMs ?: episode?.resumePositionMs ?: 0L
    val durationMs: Long get() = movie?.totalDurationMs ?: episode?.totalDurationMs ?: 0L
    val progress: Float get() = if (durationMs > 0L) positionMs.toFloat() / durationMs else 0f
    val remainingMinutes: Long get() = if (positionMs > 0L && durationMs > positionMs) ((durationMs - positionMs) / 60_000L).coerceAtLeast(1L) else 0L
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrientViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val prefs = context.getSharedPreferences("orient_settings_prefs", Context.MODE_PRIVATE)
    private val db = OrientDatabase.getInstance(context)
    private val repository = OrientRepository(context, db.orientDao())

    private val _deviceIdentity = MutableStateFlow(VirtualMacManager.getOrCreateDeviceIdentity(context))
    val deviceIdentity: StateFlow<DeviceIdentity> = _deviceIdentity.asStateFlow()

    // Default to HOME_HUB so the app launches on the exact Orient Player TV Streaming interface
    private val _currentTab = MutableStateFlow(OrientNavTab.HOME_HUB)
    val currentTab: StateFlow<OrientNavTab> = _currentTab.asStateFlow()

    private val _selectedHomeCardIndex = MutableStateFlow(0)
    val selectedHomeCardIndex: StateFlow<Int> = _selectedHomeCardIndex.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /** Rubrique (Live, Films ou Séries) et texte cherché dans celle-ci. */
    private val _sectionSearch = MutableStateFlow<Pair<OrientNavTab, String>?>(null)
    val sectionSearch: StateFlow<Pair<OrientNavTab, String>?> = _sectionSearch.asStateFlow()

    private val _selectedLiveCategory = MutableStateFlow("Toutes")
    val selectedLiveCategory: StateFlow<String> = _selectedLiveCategory.asStateFlow()

    private val _selectedMovieCategory = MutableStateFlow("Tous")
    val selectedMovieCategory: StateFlow<String> = _selectedMovieCategory.asStateFlow()

    private val _selectedSeriesCategory = MutableStateFlow("Toutes")
    val selectedSeriesCategory: StateFlow<String> = _selectedSeriesCategory.asStateFlow()

    private val _selectedChannel = MutableStateFlow<LiveChannelEntity?>(null)
    val selectedChannel: StateFlow<LiveChannelEntity?> = _selectedChannel.asStateFlow()

    private val _selectedMovieDetail = MutableStateFlow<VodMovieEntity?>(null)
    val selectedMovieDetail: StateFlow<VodMovieEntity?> = _selectedMovieDetail.asStateFlow()

    private val _selectedSeriesDetail = MutableStateFlow<SeriesEntity?>(null)
    val selectedSeriesDetail: StateFlow<SeriesEntity?> = _selectedSeriesDetail.asStateFlow()

    private val _fullscreenPlayback = MutableStateFlow<ActivePlaybackItem?>(null)
    val fullscreenPlayback: StateFlow<ActivePlaybackItem?> = _fullscreenPlayback.asStateFlow()

    private val _showMacActivationModal = MutableStateFlow(false)
    val showMacActivationModal: StateFlow<Boolean> = _showMacActivationModal.asStateFlow()

    private val _showQuickMenuModal = MutableStateFlow(false)
    val showQuickMenuModal: StateFlow<Boolean> = _showQuickMenuModal.asStateFlow()

    private val _themeStyle = MutableStateFlow(
        OrientThemeStyle.entries.find { it.name == prefs.getString("theme_style", null) }
            ?: OrientThemeStyle.MIDNIGHT_BLUE
    )
    val themeStyle: StateFlow<OrientThemeStyle> = _themeStyle.asStateFlow()

    private val _language = MutableStateFlow(
        AppLanguage.entries.find { it.code == prefs.getString("app_lang", "fr") } ?: AppLanguage.FR
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _parentalPin = MutableStateFlow(prefs.getString("parental_pin", "0000") ?: "0000")
    val parentalPin: StateFlow<String> = _parentalPin.asStateFlow()

    private val _parentalEnabled = MutableStateFlow(prefs.getBoolean("parental_enabled", true))
    val parentalEnabled: StateFlow<Boolean> = _parentalEnabled.asStateFlow()

    private val _isAdultUnlockedSession = MutableStateFlow(false)
    val isAdultUnlockedSession: StateFlow<Boolean> = _isAdultUnlockedSession.asStateFlow()

    private val _autoUpdatePlaylist = MutableStateFlow(prefs.getBoolean("auto_update_playlist", true))
    val autoUpdatePlaylist: StateFlow<Boolean> = _autoUpdatePlaylist.asStateFlow()

    private val _cacheSizeLabel = MutableStateFlow("Calcul en cours…")
    val cacheSizeLabel: StateFlow<String> = _cacheSizeLabel.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _serverStatus = MutableStateFlow("Connexion au serveur…")
    val serverStatus: StateFlow<String> = _serverStatus.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val importingPlaylistIds: StateFlow<Set<Long>> = repository.importingIds

    private val _radioStations = MutableStateFlow<List<RadioStation>>(emptyList())
    val radioStations: StateFlow<List<RadioStation>> = _radioStations.asStateFlow()

    private val _radiosMessage = MutableStateFlow("Chargement des radios…")
    val radiosMessage: StateFlow<String> = _radiosMessage.asStateFlow()

    private val _episodesMessage = MutableStateFlow("")
    val episodesMessage: StateFlow<String> = _episodesMessage.asStateFlow()

    private val _catchUpChannel = MutableStateFlow<LiveChannelEntity?>(null)
    val catchUpChannel: StateFlow<LiveChannelEntity?> = _catchUpChannel.asStateFlow()

    private val _catchUpPrograms = MutableStateFlow<List<CatchUpProgram>>(emptyList())
    val catchUpPrograms: StateFlow<List<CatchUpProgram>> = _catchUpPrograms.asStateFlow()

    private val _catchUpMessage = MutableStateFlow("")
    val catchUpMessage: StateFlow<String> = _catchUpMessage.asStateFlow()

    private val clock: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(CLOCK_INTERVAL_MS)
        }
    }

    val device: StateFlow<DeviceEntity?> = repository.observeDevice(_deviceIdentity.value.virtualMac)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Statut réel de l'appareil : un abonnement échu est refusé même sans connexion au serveur. */
    val deviceStatus: StateFlow<String> = combine(device, clock, ::statusOf)
        .stateIn(viewModelScope, SharingStarted.Eagerly, DeviceStatus.PENDING.name)

    /** Vrai après le premier passage par l'écran d'activation. */
    private val _activationSeen = MutableStateFlow(prefs.getBoolean(KEY_ACTIVATION_SEEN, false))

    private val _isCheckingActivation = MutableStateFlow(false)
    val isCheckingActivation: StateFlow<Boolean> = _isCheckingActivation.asStateFlow()

    /** Écran d'activation : au premier lancement, puis dès que l'appareil n'est plus actif. Null tant que la base n'est pas lue. */
    val showActivation: StateFlow<Boolean?> = combine(
        repository.observeDevice(_deviceIdentity.value.virtualMac), clock, _activationSeen
    ) { current, now, seen -> !seen || statusOf(current, now) != DeviceStatus.ACTIVE.name }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Faux pendant l'écran de chargement : l'accueil ne s'ouvre qu'une fois les chaînes, films et séries en mémoire. */
    private val _isContentReady = MutableStateFlow(false)
    val isContentReady: StateFlow<Boolean> = _isContentReady.asStateFlow()

    val playlists: StateFlow<List<PlaylistConfigEntity>> = repository.allPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activePlaylistId = MutableStateFlow(prefs.getLong(KEY_ACTIVE_PLAYLIST, ALL_PLAYLISTS))

    /** Playlist affichée dans toute l'app ; [ALL_PLAYLISTS] les réunit, aussi quand la playlist choisie a été supprimée. */
    val activePlaylistId: StateFlow<Long> = combine(_activePlaylistId, repository.allPlaylists) { id, list ->
        if (list.any { it.id == id }) id else ALL_PLAYLISTS
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _activePlaylistId.value)

    fun selectPlaylist(id: Long) {
        _activePlaylistId.value = id
        prefs.edit().putLong(KEY_ACTIVE_PLAYLIST, id).apply()
        // Les catégories et les fiches ouvertes appartiennent à l'ancienne playlist.
        _selectedLiveCategory.value = "Toutes"
        _selectedMovieCategory.value = "Tous"
        _selectedSeriesCategory.value = "Toutes"
        _selectedMovieDetail.value = null
        openSeriesDetail(null)
    }

    /** Une nouvelle playlist est affichée aussitôt, sauf si l'utilisateur les regarde toutes ensemble. */
    private fun showNewPlaylist(id: Long) {
        if (activePlaylistId.value != ALL_PLAYLISTS) selectPlaylist(id)
    }

    private fun <T> Flow<List<T>>.ofActivePlaylist(playlistOf: (T) -> Long): Flow<List<T>> =
        combine(this, activePlaylistId) { list, id -> if (id == ALL_PLAYLISTS) list else list.filter { playlistOf(it) == id } }

    private val categoryLayouts = CatalogSection.entries.associateWith { MutableStateFlow(CategoryLayout.parse(prefs.getString("categories_${it.name}", null))) }

    fun categoryLayout(section: CatalogSection): StateFlow<CategoryLayout> = categoryLayouts.getValue(section)

    fun setCategoryLayout(section: CatalogSection, layout: CategoryLayout) {
        val current = categoryLayouts.getValue(section)
        if (current.value == layout) return
        current.value = layout
        prefs.edit().putString("categories_${section.name}", layout.toJson()).apply()
        // Le bouquet choisi vient peut-être d'être masqué.
        when (section) {
            CatalogSection.LIVE -> _selectedLiveCategory.value = "Toutes"
            CatalogSection.MOVIES -> _selectedMovieCategory.value = "Tous"
            CatalogSection.SERIES -> _selectedSeriesCategory.value = "Toutes"
        }
    }

    private val hideAdult: Flow<Boolean> = combine(_parentalEnabled, _isAdultUnlockedSession) { enabled, unlocked ->
        enabled && !unlocked
    }.distinctUntilChanged()

    private val epgByChannel: Flow<Map<String, List<EpgProgramEntity>>> = clock.flatMapLatest { now ->
        repository.observeEpg(now, now + EPG_WINDOW_MS).conflate().transform { programs ->
            emit(programs.groupBy { it.epgKey })
            // Pendant le téléchargement du guide, chaque lot écrit relirait sinon tout le guide.
            delay(EPG_REFRESH_MS)
        }
    }.onStart { emit(emptyMap()) } // Les chaînes s'affichent sans attendre la lecture du guide.

    /** Toutes les chaînes, avec leur programme en cours. Les chaînes adultes y sont marquées, pas retirées. */
    val channels: StateFlow<List<LiveChannelEntity>> = combine(repository.allChannels.ofActivePlaylist { it.playlistId }, epgByChannel) { list, epg ->
        val now = System.currentTimeMillis()
        if (epg.isEmpty()) list else list.map { channel -> epg[channel.epgKey]?.let { channel.withPrograms(it, now) } ?: channel }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Chaînes affichables sans code parental (recherche, favoris, zapping, replay). */
    val visibleChannels: StateFlow<List<LiveChannelEntity>> = combine(channels, hideAdult, categoryLayout(CatalogSection.LIVE)) { list, hide, layout ->
        (if (hide) list.filterNot { it.isAdult } else list).withoutHidden(layout, { it.category }, { it.isFavorite })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val everyMovie: StateFlow<List<VodMovieEntity>> = combine(repository.allMovies.ofActivePlaylist { it.playlistId }, hideAdult) { list, hide ->
        if (hide) list.filterNot { it.isAdult } else list
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val everySeries: StateFlow<List<SeriesEntity>> = combine(repository.allSeries.ofActivePlaylist { it.playlistId }, hideAdult) { list, hide ->
        if (hide) list.filterNot { it.isAdult } else list
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movies: StateFlow<List<VodMovieEntity>> = combine(everyMovie, categoryLayout(CatalogSection.MOVIES)) { list, layout ->
        list.withoutHidden(layout, { it.category }, { it.isFavorite })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesList: StateFlow<List<SeriesEntity>> = combine(everySeries, categoryLayout(CatalogSection.SERIES)) { list, layout ->
        list.withoutHidden(layout, { it.category }, { it.isFavorite })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveCatalog: StateFlow<Catalog<LiveChannelEntity>> = combine(channels, categoryLayout(CatalogSection.LIVE)) { list, layout ->
        Catalog.of(list, { it.category }, { categoryOrder(it.playlistId, it.categoryRank) }, { it.isFavorite }, layout) { it.lastWatchedMillis }
    }.prepared()

    val movieCatalog: StateFlow<Catalog<VodMovieEntity>> = combine(everyMovie, categoryLayout(CatalogSection.MOVIES)) { list, layout ->
        Catalog.of(list, { it.category }, { categoryOrder(it.playlistId, it.categoryRank) }, { it.isFavorite }, layout) { if (it.resumePositionMs > 0L) it.lastWatchedMillis.coerceAtLeast(1L) else it.lastWatchedMillis }
    }.prepared()

    val seriesCatalog: StateFlow<Catalog<SeriesEntity>> = combine(everySeries, categoryLayout(CatalogSection.SERIES)) { list, layout ->
        Catalog.of(list, { it.category }, { categoryOrder(it.playlistId, it.categoryRank) }, { it.isFavorite }, layout) { it.lastWatchedMillis }
    }.prepared()

    /** Avec plusieurs playlists affichées ensemble, les bouquets de la première viennent d'abord. */
    private fun categoryOrder(playlistId: Long, rank: Int) = (playlistId shl 32) + rank

    private fun <T> Flow<Catalog<T>>.prepared(): StateFlow<Catalog<T>> =
        flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Catalog.empty())

    /** Épisodes de la série dont la fiche est ouverte. */
    val selectedEpisodes: StateFlow<List<EpisodeEntity>> = _selectedSeriesDetail
        .map { it?.id }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeEpisodes(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recommendedItems: StateFlow<List<RecommendedMediaItem>> = combine(movies, seriesList) { movieList, series ->
        val mostWatched = (
            movieList.filter { it.watchCount > 0 }.map { it.lastWatchedMillis to it.toHomeItem() } +
                series.filter { it.watchCount > 0 }.map { it.lastWatchedMillis to it.toHomeItem() }
            ).sortedWith(compareByDescending<Pair<Long, RecommendedMediaItem>> { it.second.views }.thenByDescending { it.first })
            .take(MOST_WATCHED_COUNT).map { it.second }
        mostWatched.ifEmpty {
            movieList.asReversed().asSequence().filter { it.posterUrl.isNotEmpty() }.take(6).map { it.toHomeItem() }.toList() +
                series.asReversed().asSequence().filter { it.posterUrl.isNotEmpty() }.take(6).map { it.toHomeItem() }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Films interrompus et séries en cours, du plus récent au plus ancien. */
    val continueWatching: StateFlow<List<ContinueItem>> = combine(movies, seriesList, repository.currentEpisodes) { films, series, episodes ->
        val byId = episodes.associateBy { it.id }
        val started = films.filter { it.resumePositionMs > MIN_RESUME_MS }.map { ContinueItem(it.lastWatchedMillis, movie = it) }
        val inProgress = series.mapNotNull { item ->
            val episode = byId[item.lastWatchedEpisodeId] ?: return@mapNotNull null
            // Position à zéro et durée connue : le dernier épisode a été vu jusqu'au bout.
            if (episode.resumePositionMs == 0L && episode.totalDurationMs > 0L) null
            else ContinueItem(item.lastWatchedMillis, series = item, episode = episode)
        }
        (started + inProgress).sortedByDescending { it.lastWatchedMillis }.take(CONTINUE_COUNT)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun resumeItem(item: ContinueItem) {
        if (item.movie != null) playMovie(item.movie, resume = true)
        else if (item.series != null && item.episode != null) playEpisode(item.series, item.episode, resume = true)
    }

    // --- MISE À JOUR DE L'APP ---
    private val updater = AppUpdater(context)
    val update: StateFlow<UpdateState> = updater.state

    /** Appelée tant que l'app est à l'écran : cherche au démarrage, puis de temps en temps. */
    suspend fun watchUpdates() {
        updater.onReturn()
        if (!AppUpdater.isEnabled) return
        while (true) {
            delay((nextUpdateCheck - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            // Une télé qui vient de s'allumer n'a pas toujours Internet : on réessaie vite.
            val answered = updater.check(announce = false)
            nextUpdateCheck = SystemClock.elapsedRealtime() + if (answered) UPDATE_INTERVAL_MS else UPDATE_RETRY_MS
        }
    }

    private var nextUpdateCheck = 0L

    suspend fun hasNewerVersion(): Boolean? = updater.hasNewer()

    fun checkForUpdate() {
        viewModelScope.launch { updater.check(announce = true) }
    }

    fun downloadUpdate(build: Int) {
        viewModelScope.launch { updater.download(build) }
    }

    fun installUpdate(build: Int) = updater.install(build)

    fun openUpdatePermission() = updater.openPermissionSettings()

    fun dismissUpdate() = updater.dismiss()

    // --- NOTIFICATIONS DU PANEL ---
    private val _notices = MutableStateFlow<List<AdminNotice>>(emptyList())
    val notices: StateFlow<List<AdminNotice>> = _notices.asStateFlow()

    /** Fermées ici mais pas encore signalées au serveur (réseau coupé) : elles ne doivent pas revenir. */
    private val closedNotices = LinkedHashSet<Long>()

    /** Appelée tant que l'app est à l'écran. */
    suspend fun watchNotices() {
        while (true) {
            closedNotices.toList().forEach { if (repository.noticeRead(_deviceIdentity.value, it)) closedNotices -= it }
            val inbox = repository.loadInbox(_deviceIdentity.value)
            _notices.value = inbox?.notices.orEmpty().filter { it.id !in closedNotices }
            if (inbox != null) {
                _whatsapp.value = inbox.whatsapp
                prefs.edit().putString(KEY_WHATSAPP, inbox.whatsapp).apply()
            }
            _inboxAsked.value = true
            crashReports.send { repository.sendCrash(_deviceIdentity.value, it) }
            delay(NOTICE_INTERVAL_MS)
        }
    }

    fun closeNotice(id: Long) {
        closedNotices += id
        _notices.value = _notices.value.filter { it.id != id }
        viewModelScope.launch { if (repository.noticeRead(_deviceIdentity.value, id)) closedNotices -= id }
    }

    @VisibleForTesting
    fun showNotices(list: List<AdminNotice>) {
        _notices.value = list
    }

    // --- FIN D'ABONNEMENT ---
    private val crashReports = CrashReports(context)

    /** Numéro donné par le panel, gardé pour les moments sans Internet. */
    private val _whatsapp = MutableStateFlow(prefs.getString(KEY_WHATSAPP, null).orEmpty())
    val whatsapp: StateFlow<String> = _whatsapp.asStateFlow()

    /** Le rappel attend cette première réponse, sinon il s'ouvrirait sans le numéro. */
    private val _inboxAsked = MutableStateFlow(false)
    private val _renewalClosed = MutableStateFlow(prefs.getString(KEY_RENEWAL_CLOSED, null))

    val renewal: StateFlow<Renewal?> = combine(device, clock, _inboxAsked, _renewalClosed) { current, now, asked, closed ->
        if (!asked || statusOf(current, now) != DeviceStatus.ACTIVE.name) null else Renewal.of(current, now)?.takeIf { it.key != closed }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun closeRenewal(renewal: Renewal) {
        _renewalClosed.value = renewal.key
        prefs.edit().putString(KEY_RENEWAL_CLOSED, renewal.key).apply()
    }

    // --- NUMÉRO DE CHAÎNE ---
    private val _typedChannel = MutableStateFlow<TypedChannel?>(null)
    val typedChannel: StateFlow<TypedChannel?> = _typedChannel.asStateFlow()
    private var typingJob: Job? = null

    /** Faux quand l'écran affiché n'est pas celui des chaînes : la touche garde alors son rôle habituel. */
    fun typeChannelDigit(digit: Int): Boolean {
        if (!isOnChannels()) return false
        val digits = (_typedChannel.value?.digits.orEmpty() + digit).take(MAX_CHANNEL_DIGITS)
        _typedChannel.value = TypedChannel(digits, channelNumbered(digits)?.name)
        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            // 0 seul : la chaîne d'avant, sans attendre d'autres chiffres trop longtemps.
            delay(if (digits == "0") ZERO_TYPING_MS else CHANNEL_TYPING_MS)
            openTypedChannel()
        }
        return true
    }

    private fun channelNumbered(digits: String) =
        if (digits == "0") previousChannel.value else digits.toInt().let { number -> visibleChannels.value.find { it.channelNumber == number } }

    fun openTypedChannel() {
        val typed = _typedChannel.value ?: return
        cancelTypedChannel()
        val channel = channelNumbered(typed.digits) ?: return
        // La liste doit contenir cette chaîne quand on quitte le plein écran.
        if (_selectedLiveCategory.value != channel.category) _selectedLiveCategory.value = "Toutes"
        if (_sectionSearch.value?.first == OrientNavTab.LIVE_TV) _sectionSearch.value = null
        selectChannel(channel, openFullscreen = true)
    }

    fun cancelTypedChannel() {
        typingJob?.cancel()
        _typedChannel.value = null
    }

    // --- GUIDE TV EN GRILLE ---
    private val guide = GuideLoader(viewModelScope) { channel ->
        val from = GuideCursor.slotOf(System.currentTimeMillis())
        repository.loadGuide(channel, from, from + GuideCursor.LENGTH_MS)
    }
    val guidePrograms: StateFlow<Map<Long, List<EpgProgramEntity>>> = guide.programs

    fun showGuideRows(channels: List<LiveChannelEntity>) = guide.show(channels)

    /** Touche Guide de la télécommande. Faux pendant un film ou une radio : la touche ne coupe pas la lecture. */
    fun openGuide(): Boolean {
        val playing = _fullscreenPlayback.value
        if (showActivation.value != false || playing != null && playing.channelId == null) return false
        if (playing != null) savePlaybackProgressAndClose(0L, 0L)
        selectTab(OrientNavTab.GUIDE)
        return true
    }

    // --- DERNIÈRE CHAÎNE AU DÉMARRAGE ---
    private val _startOnLastChannel = MutableStateFlow(prefs.getBoolean(KEY_START_LAST, false))
    val startOnLastChannel: StateFlow<Boolean> = _startOnLastChannel.asStateFlow()

    fun setStartOnLastChannel(enabled: Boolean) {
        _startOnLastChannel.value = enabled
        prefs.edit().putBoolean(KEY_START_LAST, enabled).apply()
    }

    /** Au lancement seulement. Si la chaîne a fait planter l'app la dernière fois, on reste sur l'accueil. */
    fun openLastChannel() {
        if (!_startOnLastChannel.value) return
        val failedLastTime = prefs.getBoolean(KEY_STARTING, false)
        prefs.edit().remove(KEY_STARTING).apply()
        if (failedLastTime) return
        viewModelScope.launch {
            showActivation.first { it == false }
            isContentReady.first { it }
            val list = withTimeoutOrNull(MAX_READ_WAIT_MS) { visibleChannels.first { it.isNotEmpty() } } ?: return@launch
            val last = list.maxByOrNull { it.lastWatchedMillis }?.takeIf { it.lastWatchedMillis > 0L } ?: return@launch
            // L'utilisateur a déjà choisi autre chose.
            if (_fullscreenPlayback.value != null || _currentTab.value != OrientNavTab.HOME_HUB) return@launch
            // Écrit tout de suite : un plantage ne laisse pas le temps d'une écriture différée.
            prefs.edit().putBoolean(KEY_STARTING, true).commit()
            selectTab(OrientNavTab.LIVE_TV)
            selectChannel(last, openFullscreen = true)
            delay(START_PROOF_MS)
            prefs.edit().remove(KEY_STARTING).apply()
        }
    }

    // --- ORIENT REMOTE ---
    private val _showRemotePairing = MutableStateFlow(false)
    val showRemotePairing: StateFlow<Boolean> = _showRemotePairing.asStateFlow()

    fun setShowRemotePairing(show: Boolean) {
        _showRemotePairing.value = show
    }

    private fun currentMovie() = _selectedMovieDetail.value?.let { selected -> movies.value.find { it.id == selected.id } }
    private fun currentSeries() = _selectedSeriesDetail.value?.let { selected -> seriesList.value.find { it.id == selected.id } }

    /** Chaîne, film ou série en cours de lecture, sinon choisi dans la rubrique affichée. */
    private fun shownItem(): Any? {
        val playing = _fullscreenPlayback.value
        return when {
            playing?.channelId != null -> channels.value.find { it.id == playing.channelId }
            playing?.movieId != null -> movies.value.find { it.id == playing.movieId }
            playing?.seriesId != null -> seriesList.value.find { it.id == playing.seriesId }
            playing != null -> null
            _currentTab.value == OrientNavTab.LIVE_TV -> channels.value.find { it.id == _selectedChannel.value?.id }
            _currentTab.value == OrientNavTab.MOVIES -> currentMovie()
            _currentTab.value == OrientNavTab.SERIES -> currentSeries()
            else -> null
        }
    }

    /** Null quand rien n'est choisi. */
    fun shownFavorite(): Boolean? = when (val item = shownItem()) {
        is LiveChannelEntity -> item.isFavorite
        is VodMovieEntity -> item.isFavorite
        is SeriesEntity -> item.isFavorite
        else -> null
    }

    fun toggleShownFavorite() = toggleFavorite(shownItem())

    private fun toggleFavorite(item: Any?) {
        when (item) {
            is LiveChannelEntity -> toggleChannelFavorite(item)
            is VodMovieEntity -> toggleMovieFavorite(item)
            is SeriesEntity -> toggleSeriesFavorite(item)
        }
    }

    private fun findVisible(type: String, id: Long): Any? = when (type) {
        "channel" -> visibleChannels.value.find { it.id == id }
        "movie" -> movies.value.find { it.id == id }
        "series" -> seriesList.value.find { it.id == id }
        else -> null
    }

    fun removeFavorite(type: String, id: Long): Boolean {
        val item = findVisible(type, id) ?: return false
        toggleFavorite(item)
        return true
    }

    fun remoteOpen(type: String, id: Long): Boolean {
        when (val item = findVisible(type, id)) {
            is LiveChannelEntity -> selectChannel(item, openFullscreen = true)
            is VodMovieEntity -> openRecommendedItem(item.toHomeItem())
            is SeriesEntity -> openRecommendedItem(item.toHomeItem())
            else -> return false
        }
        return true
    }

    /** CH+ et CH- : change de chaîne, ou ouvre la dernière chaîne quand aucune n'est à l'écran. */
    fun remoteChannel(delta: Int) {
        if (_fullscreenPlayback.value?.isLiveChannel == true || (_fullscreenPlayback.value == null && _currentTab.value == OrientNavTab.LIVE_TV)) zapChannel(delta)
        else if (_fullscreenPlayback.value == null) _selectedChannel.value?.let { selectChannel(it, openFullscreen = true) }
    }

    /** Texte écrit sur le téléphone : cherche dans la rubrique affichée, ou partout. */
    fun remoteSearch(text: String) {
        when (_currentTab.value) {
            OrientNavTab.LIVE_TV, OrientNavTab.MOVIES, OrientNavTab.SERIES -> searchInSection(text)
            else -> {
                selectTab(OrientNavTab.SEARCH)
                updateSearchQuery(text)
            }
        }
    }

    private val openedAt = System.currentTimeMillis()

    /** L'app passe en arrière-plan : rappelle le film ou l'épisode commencé pendant cette utilisation. */
    fun remindToResume() {
        if (!ResumeNotification.isUseful(context)) return
        viewModelScope.launch {
            delay(500) // la position vient d'être envoyée à la base
            val item = continueWatching.value.firstOrNull() ?: return@launch
            if (item.lastWatchedMillis >= openedAt && item.positionMs > 0L) ResumeNotification.show(context, item.title, item.remainingMinutes)
        }
    }

    /** Appui sur le rappel : reprend la dernière lecture dès que le contenu est chargé. */
    fun resumeLast() {
        viewModelScope.launch {
            if (_fullscreenPlayback.value != null) return@launch
            isContentReady.first { it }
            withTimeoutOrNull(MAX_READ_WAIT_MS) { continueWatching.first { it.isNotEmpty() } }?.first()?.let(::resumeItem)
        }
    }

    /** Vrai quand la fiche du film ou de la série choisie est ouverte en grand. */
    private val _isDetailOpen = MutableStateFlow(false)
    val isDetailOpen: StateFlow<Boolean> = _isDetailOpen.asStateFlow()

    fun setDetailOpen(open: Boolean) {
        _isDetailOpen.value = open
    }

    private val movieDetails = LruCache<Long, MediaDetails>(DETAILS_KEPT)

    /** Fiche complète d'un film, gardée en mémoire. */
    suspend fun detailsOf(movie: VodMovieEntity): MediaDetails? =
        movieDetails[movie.id] ?: repository.loadMovieDetails(movie)?.also { movieDetails.put(movie.id, it) }

    /** Fiche de la série ouverte, avec son numéro. */
    private val _seriesDetails = MutableStateFlow<Pair<Long, MediaDetails>?>(null)
    val seriesDetails: StateFlow<Pair<Long, MediaDetails>?> = _seriesDetails.asStateFlow()

    private var catchUpJob: Job? = null
    private var episodesJob: Job? = null
    private var settledJob: Job? = null
    private var openingJob: Job? = null

    init {
        AppText.language = _language.value.code
        SeriesPlayback.load(context)
        TrackPreferences.load(context)
        PlayerEngines.choice = PlayerEngine.entries.find { it.name == prefs.getString("player_engine", null) } ?: PlayerEngine.AUTO
        OrientColors.palette = _themeStyle.value.palette
        val firstImport = MutableStateFlow(false)
        // Au lancement, un contenu déjà téléchargé suffit ; sa mise à jour se fait en arrière-plan.
        openWhenLoaded(firstImport) { list -> list.any { it.lastUpdatedMillis > 0L } }
        viewModelScope.launch {
            while (true) {
                sync(forceRefresh = false) { firstImport.value = true }
                delay(SYNC_INTERVAL_MS)
            }
        }
        viewModelScope.launch { _cacheSizeLabel.value = repository.getCacheSizeFormatted() }
        viewModelScope.launch {
            visibleChannels.collect { list ->
                val current = _selectedChannel.value
                _selectedChannel.value = list.find { it.id == current?.id } ?: list.firstOrNull()
            }
        }
    }

    private fun statusOf(device: DeviceEntity?, now: Long): String = when {
        device == null -> DeviceStatus.PENDING.name
        device.status == DeviceStatus.ACTIVE.name && device.expirationDateMillis in 1 until now -> DeviceStatus.EXPIRED.name
        else -> device.status
    }

    /** Ouvre l'application quand [canOpen] ou la fin de l'import le permet, puis que le contenu est lu en mémoire. */
    private fun openWhenLoaded(imported: Flow<Boolean>, canOpen: (List<PlaylistConfigEntity>) -> Boolean) {
        _isContentReady.value = false
        openingJob?.cancel()
        openingJob = viewModelScope.launch {
            withTimeoutOrNull(MAX_IMPORT_WAIT_MS) {
                combine(repository.allPlaylists, imported) { list, done -> done || canOpen(list) }.first { it }
            }
            withTimeoutOrNull(MAX_READ_WAIT_MS) {
                val shown = combine(repository.allPlaylists, activePlaylistId) { list, id -> if (id == ALL_PLAYLISTS) list else list.filter { it.id == id } }
                combine(shown, liveCatalog, movieCatalog, seriesCatalog) { list, live, films, series ->
                    (live.all.isNotEmpty() || list.all { it.channelCount == 0 }) &&
                        (films.all.isNotEmpty() || list.all { it.vodCount == 0 }) &&
                        (series.all.isNotEmpty() || list.all { it.seriesCount == 0 })
                }.first { it }
            }
            _isContentReady.value = true
        }
    }

    /** « Ouvrir sans attendre » : le téléchargement continue en arrière-plan. */
    fun openWithoutWaiting() {
        openingJob?.cancel()
        _isContentReady.value = true
    }

    private suspend fun sync(forceRefresh: Boolean, askServer: Boolean = true, onCatalogsReady: () -> Unit = {}): List<String> {
        _isRefreshing.value = true
        return try {
            if (askServer) _serverStatus.value = repository.syncWithServer(_deviceIdentity.value)
            val maxAge = when {
                forceRefresh -> 0L
                _autoUpdatePlaylist.value -> PLAYLIST_MAX_AGE_MS
                else -> NEVER_UPDATED_ONLY
            }
            if (repository.isDeviceActive(_deviceIdentity.value.virtualMac)) repository.refreshPlaylists(maxAge, _deviceIdentity.value, onCatalogsReady) else emptyList()
        } finally {
            onCatalogsReady()
            _isRefreshing.value = false
        }
    }

    fun selectTab(tab: OrientNavTab) {
        if (tab != _currentTab.value) {
            _sectionSearch.value = null
            _isDetailOpen.value = false
        }
        _currentTab.value = tab
    }

    fun selectHomeCardIndex(index: Int) {
        _selectedHomeCardIndex.value = index.coerceIn(0, 5)
    }

    fun activateSelectedHomeCard() {
        val targetTab = when (_selectedHomeCardIndex.value) {
            0 -> OrientNavTab.LIVE_TV
            1 -> OrientNavTab.MOVIES
            2 -> OrientNavTab.SERIES
            3 -> OrientNavTab.RADIOS
            4 -> OrientNavTab.FAVORITES
            5 -> OrientNavTab.SEARCH
            else -> OrientNavTab.LIVE_TV
        }
        _currentTab.value = targetTab
    }

    fun openRecommendedItem(item: RecommendedMediaItem) {
        if (item.movie != null) {
            _currentTab.value = OrientNavTab.MOVIES
            openMovieDetail(item.movie)
        } else if (item.series != null) {
            _currentTab.value = OrientNavTab.SERIES
            openSeriesDetail(item.series)
        }
        _isDetailOpen.value = true
    }

    fun loadRadios() {
        if (_radioStations.value.isNotEmpty()) return
        viewModelScope.launch {
            _radiosMessage.value = tr("Chargement des radios…")
            val localCountry = Locale.getDefault().country.takeIf { it.length == 2 }
            _radioStations.value = RadioService.fetchStations(listOfNotNull("TN", localCountry, "FR"))
            if (_radioStations.value.isEmpty()) _radiosMessage.value = tr("Radios indisponibles. Vérifiez la connexion Internet.")
        }
    }

    fun playRadioStation(station: RadioStation) {
        _fullscreenPlayback.value = ActivePlaybackItem(
            title = station.name,
            subtitle = listOf(station.country, station.genre).filter { it.isNotEmpty() }.joinToString(" • "),
            streamUrl = station.streamUrl,
            logoOrPosterUrl = station.logoUrl,
            isLiveChannel = true
        )
    }

    /** Recherche dans la rubrique affichée. Une nouvelle recherche repart de tous les bouquets. */
    fun searchInSection(query: String) {
        val tab = _currentTab.value
        _isDetailOpen.value = false
        val isNew = query.isNotEmpty() && _sectionSearch.value?.let { it.first == tab && it.second.isNotEmpty() } != true
        if (isNew) when (tab) {
            OrientNavTab.LIVE_TV -> _selectedLiveCategory.value = "Toutes"
            OrientNavTab.MOVIES -> _selectedMovieCategory.value = "Tous"
            OrientNavTab.SERIES -> _selectedSeriesCategory.value = "Toutes"
            else -> {}
        }
        _sectionSearch.value = tab to query
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectLiveCategory(cat: String) {
        _selectedLiveCategory.value = cat
    }

    fun selectMovieCategory(cat: String) {
        _selectedMovieCategory.value = cat
    }

    fun selectSeriesCategory(cat: String) {
        _selectedSeriesCategory.value = cat
    }

    fun setShowMacActivationModal(show: Boolean) {
        _showMacActivationModal.value = show
    }

    fun setShowQuickMenuModal(show: Boolean) {
        _showQuickMenuModal.value = show
    }

    fun dismissBannerMessage() {
        _statusBannerMessage.value = null
    }

    fun postMessage(msg: String) {
        _statusBannerMessage.value = msg
    }

    // --- LIVE TV PLAYBACK & RAPID ZAPPING ---
    fun selectChannel(channel: LiveChannelEntity, openFullscreen: Boolean = false) {
        _selectedChannel.value = channel
        channelSettled(channel)
        if (openFullscreen) {
            _fullscreenPlayback.value = ActivePlaybackItem(
                title = "${channel.channelNumber}. ${channel.name}",
                subtitle = channel.liveSubtitle(),
                streamUrl = channel.streamUrl,
                logoOrPosterUrl = channel.logoUrl,
                isLiveChannel = true,
                channelId = channel.id
            )
        }
    }

    /** Historique et guide TV : seulement pour la chaîne où l'on s'arrête, car chaque écriture relit tout le catalogue. */
    private fun channelSettled(channel: LiveChannelEntity) {
        settledJob?.cancel()
        settledJob = viewModelScope.launch {
            delay(CHANNEL_SETTLE_MS)
            if (_watched.value.first != channel.id) _watched.value = channel.id to _watched.value.first
            repository.markChannelWatched(channel.id)
            repository.loadEpg(channel)
        }
    }

    /** Chaîne où l'on s'est arrêté, et celle d'avant. Les chaînes traversées en zappant ne comptent pas. */
    private val _watched = MutableStateFlow<Pair<Long?, Long?>>(null to null)

    /** Celle que « chaîne d'avant » ouvrirait maintenant. */
    val previousChannel: StateFlow<LiveChannelEntity?> = combine(_watched, _selectedChannel, visibleChannels) { (last, before), selected, list ->
        val id = if (last != null && last != selected?.id) last else before
        list.find { it.id == id }?.takeIf { it.id != selected?.id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Faux quand il n'y a pas de chaîne d'avant, ou quand on ne regarde pas la télé. */
    fun openPreviousChannel(): Boolean {
        if (!isOnChannels()) return false
        selectChannel(previousChannel.value ?: return false, openFullscreen = true)
        return true
    }

    private fun isOnChannels(): Boolean {
        val playing = _fullscreenPlayback.value
        return if (playing != null) playing.channelId != null else _currentTab.value in setOf(OrientNavTab.LIVE_TV, OrientNavTab.GUIDE)
    }

    fun zapChannel(delta: Int) {
        val currentList = visibleChannels.value
        if (currentList.isEmpty()) return
        val currentId = _selectedChannel.value?.id ?: currentList.first().id
        val currentIndex = currentList.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        val nextIndex = (currentIndex + delta + currentList.size) % currentList.size
        val target = currentList[nextIndex]
        _selectedChannel.value = target
        channelSettled(target)
        if (_fullscreenPlayback.value?.isLiveChannel == true) {
            _fullscreenPlayback.value = ActivePlaybackItem(
                title = "${target.channelNumber}. ${target.name}",
                subtitle = target.liveSubtitle(),
                streamUrl = target.streamUrl,
                logoOrPosterUrl = target.logoUrl,
                isLiveChannel = true,
                channelId = target.id
            )
        }
    }

    fun toggleChannelFavorite(channel: LiveChannelEntity) {
        viewModelScope.launch {
            repository.toggleChannelFavorite(channel)
        }
    }

    // --- MOVIES PLAYBACK & DETAILS ---
    fun openMovieDetail(movie: VodMovieEntity?) {
        _selectedMovieDetail.value = movie
    }

    fun playMovie(movie: VodMovieEntity, resume: Boolean) {
        val startPos = if (resume && movie.resumePositionMs > MIN_RESUME_MS) movie.resumePositionMs else 0L
        _fullscreenPlayback.value = ActivePlaybackItem(
            title = movie.title,
            subtitle = listOfNotNull(movie.year.takeIf { it > 0 }?.toString(), movie.genre).joinToString(" • "),
            streamUrl = movie.streamUrl,
            logoOrPosterUrl = movie.posterUrl,
            isLiveChannel = false,
            movieId = movie.id,
            startPositionMs = startPos
        )
    }

    fun toggleMovieFavorite(movie: VodMovieEntity) {
        viewModelScope.launch {
            repository.toggleMovieFavorite(movie)
            if (_selectedMovieDetail.value?.id == movie.id) {
                _selectedMovieDetail.value = movie.copy(isFavorite = !movie.isFavorite)
            }
        }
    }

    // --- SERIES & AUTO-NEXT EPISODE PLAYBACK ---
    fun openSeriesDetail(series: SeriesEntity?) {
        _selectedSeriesDetail.value = series
        episodesJob?.cancel()
        if (series == null) return
        episodesJob = viewModelScope.launch {
            _episodesMessage.value = tr("Chargement des épisodes…")
            _episodesMessage.value = repository.loadEpisodes(series) { _seriesDetails.value = series.id to it }.orEmpty()
        }
    }

    fun playEpisode(series: SeriesEntity, episode: EpisodeEntity, resume: Boolean) {
        viewModelScope.launch { startEpisode(series, episode, resume) }
    }

    private suspend fun startEpisode(series: SeriesEntity, episode: EpisodeEntity, resume: Boolean) {
        val seriesEpisodes = repository.getEpisodes(series.id)
        val currentIndex = seriesEpisodes.indexOfFirst { it.id == episode.id }
        val nextEp = if (currentIndex == -1) null else seriesEpisodes.getOrNull(currentIndex + 1)

        val startPos = if (resume && episode.resumePositionMs > MIN_RESUME_MS) episode.resumePositionMs else 0L
        _fullscreenPlayback.value = ActivePlaybackItem(
            title = "${series.title} - S${episode.seasonNumber}E${episode.episodeNumber}",
            subtitle = episode.title,
            streamUrl = episode.streamUrl,
            logoOrPosterUrl = series.posterUrl,
            isLiveChannel = false,
            seriesId = series.id,
            episodeId = episode.id,
            nextEpisode = nextEp,
            startPositionMs = startPos
        )
    }

    fun toggleSeriesFavorite(series: SeriesEntity) {
        viewModelScope.launch {
            repository.toggleSeriesFavorite(series)
            if (_selectedSeriesDetail.value?.id == series.id) {
                _selectedSeriesDetail.value = series.copy(isFavorite = !series.isFavorite)
            }
        }
    }

    // --- CATCH-UP PLAYBACK ---
    fun selectCatchUpChannel(channel: LiveChannelEntity) {
        _catchUpChannel.value = channel
        _catchUpPrograms.value = emptyList()
        _catchUpMessage.value = tr("Chargement des replays…")
        catchUpJob?.cancel()
        catchUpJob = viewModelScope.launch {
            repository.loadCatchUp(channel).fold(
                onSuccess = {
                    _catchUpPrograms.value = it
                    _catchUpMessage.value = if (it.isEmpty()) tr("Aucun replay disponible sur cette chaîne") else ""
                },
                onFailure = { _catchUpMessage.value = tr("Replays indisponibles : %1", it.localizedMessage) }
            )
        }
    }

    fun playCatchUpProgram(program: CatchUpProgram) {
        _fullscreenPlayback.value = ActivePlaybackItem(
            title = "REPLAY • ${program.title}",
            subtitle = "${program.channelName} • ${program.dayLabel} (${program.timeSlot})",
            streamUrl = program.streamUrl,
            logoOrPosterUrl = program.channelLogo,
            isLiveChannel = false
        )
    }

    // --- POSITION DE LECTURE ---
    private var countedPlayback: ActivePlaybackItem? = null

    fun savePlaybackProgressAndClose(positionMs: Long, durationMs: Long) {
        val active = _fullscreenPlayback.value
        _fullscreenPlayback.value = null
        if (active != null) savePlaybackProgress(active, positionMs, durationMs)
    }

    /** Appelée aussi pendant la lecture : l'application peut être fermée, ou la télé éteinte, sans quitter le film. */
    fun savePlaybackProgress(active: ActivePlaybackItem, positionMs: Long, durationMs: Long) {
        // Fermé avant d'avoir démarré : on garde la position déjà connue.
        if (active.isLiveChannel || (durationMs <= 0L && positionMs <= MIN_RESUME_MS)) return
        // Arrivé au générique, le film est vu : la prochaine lecture part du début, ou de l'épisode suivant.
        val finished = durationMs > 0L && positionMs >= durationMs * FINISHED_RATIO
        val resumeAt = if (finished) 0L else positionMs
        val newView = positionMs >= VIEW_THRESHOLD_MS && isFirstView(active)
        viewModelScope.launch {
            // Si l'application se ferme maintenant, l'écriture doit quand même se terminer.
            withContext(NonCancellable) {
                if (active.movieId != null) {
                    repository.updateMovieProgress(active.movieId, resumeAt, durationMs, newView)
                } else if (active.seriesId != null && active.episodeId != null) {
                    val current = if (finished) active.nextEpisode?.id ?: active.episodeId else active.episodeId
                    repository.updateEpisodeProgress(active.seriesId, active.episodeId, resumeAt, durationMs, current)
                    if (newView) repository.addSeriesView(active.seriesId)
                }
            }
        }
    }

    /** Une lecture compte une fois, quand elle dépasse la première minute ; une reprise n'est pas comptée de nouveau. */
    private fun isFirstView(active: ActivePlaybackItem): Boolean {
        if (active.startPositionMs >= VIEW_THRESHOLD_MS || countedPlayback === active) return false
        countedPlayback = active
        return true
    }

    /** L'épisode est arrivé à sa fin. */
    fun triggerNextEpisodeIfAvailable(durationMs: Long = 0L) {
        val active = _fullscreenPlayback.value ?: return
        val nextEp = active.nextEpisode ?: return
        val series = seriesList.value.find { it.id == active.seriesId } ?: return
        if (durationMs > 0L) savePlaybackProgress(active, durationMs, durationMs)
        if (isFirstView(active)) viewModelScope.launch { repository.addSeriesView(series.id) }
        playEpisode(series, nextEp, resume = false)
    }

    // --- PLAYLISTS ---
    /** Bouton Refresh de l'écran d'activation : interroge le serveur, puis ouvre l'app si l'appareil est actif. */
    fun refreshActivation() {
        if (_isCheckingActivation.value) return
        viewModelScope.launch {
            _isCheckingActivation.value = true
            try {
                // Un import en cours prouve que le serveur vient de répondre ; l'attendre ici figerait le bouton.
                if (importingPlaylistIds.value.isEmpty()) _serverStatus.value = repository.syncWithServer(_deviceIdentity.value)
            } finally {
                _isCheckingActivation.value = false
            }
            if (repository.isDeviceActive(_deviceIdentity.value.virtualMac)) {
                val imported = MutableStateFlow(false)
                openWhenLoaded(imported) { list -> list.isNotEmpty() && list.all { it.lastUpdatedMillis > 0L } }
                prefs.edit().putBoolean(KEY_ACTIVATION_SEEN, true).apply()
                _activationSeen.value = true
                sync(forceRefresh = false, askServer = false) { imported.value = true }
            }
        }
    }

    fun syncNow() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _statusBannerMessage.value = tr("Mise à jour en cours…")
            val messages = sync(forceRefresh = true)
            _statusBannerMessage.value = (listOf(tr(_serverStatus.value)) + messages).joinToString("\n")
        }
    }

    fun addPlaylist(name: String, protocol: PlaylistProtocol, serverUrl: String, username: String, password: String, stalkerMac: String) {
        viewModelScope.launch {
            _statusBannerMessage.value = tr("Téléchargement de la playlist en cours…")
            _statusBannerMessage.value =
                repository.addPlaylist(_deviceIdentity.value, name, protocol, serverUrl, username, password, stalkerMac, ::showNewPlaylist)
        }
    }

    fun importM3uFile(uri: Uri) {
        viewModelScope.launch {
            _statusBannerMessage.value = tr("Import du fichier en cours…")
            _statusBannerMessage.value = repository.importLocalM3u(_deviceIdentity.value, uri, "", ::showNewPlaylist)
        }
    }

    fun deletePlaylist(playlist: PlaylistConfigEntity) {
        viewModelScope.launch {
            _statusBannerMessage.value = if (repository.deletePlaylist(_deviceIdentity.value, playlist)) {
                tr("Playlist « %1 » supprimée", playlist.name)
            } else {
                tr("Suppression impossible : serveur injoignable. Réessayez plus tard.")
            }
        }
    }

    // --- SETTINGS & PARENTAL CONTROL ---
    fun setThemeStyle(style: OrientThemeStyle) {
        _themeStyle.value = style
        OrientColors.palette = style.palette
        prefs.edit().putString("theme_style", style.name).apply()
    }

    fun setPlayerEngine(engine: PlayerEngine) {
        PlayerEngines.choice = engine
        prefs.edit().putString("player_engine", engine.name).apply()
    }

    fun setAppLanguage(lang: AppLanguage) {
        _language.value = lang
        AppText.language = lang.code
        prefs.edit().putString("app_lang", lang.code).apply()
        _statusBannerMessage.value = tr("Langue définie sur : %1", lang.label)
    }

    fun setAutoUpdatePlaylist(enabled: Boolean) {
        _autoUpdatePlaylist.value = enabled
        prefs.edit().putBoolean("auto_update_playlist", enabled).apply()
    }

    fun verifyParentalPin(inputPin: String): Boolean {
        val match = inputPin == _parentalPin.value
        if (match) {
            _isAdultUnlockedSession.value = true
            _statusBannerMessage.value = tr("Contrôle parental déverrouillé pour cette session")
        }
        return match
    }

    /** Toute modification exige le code actuel. [newPin] vide : le code ne change pas. */
    fun updateParentalControl(enabled: Boolean, currentPin: String, newPin: String) {
        if (currentPin != _parentalPin.value) {
            _statusBannerMessage.value = tr("Code PIN actuel incorrect")
            return
        }
        if (newPin.isNotEmpty()) {
            if (newPin.length != 4 || !newPin.all { it.isDigit() }) {
                _statusBannerMessage.value = tr("Le nouveau code PIN doit contenir 4 chiffres")
                return
            }
            _parentalPin.value = newPin
            prefs.edit().putString("parental_pin", newPin).apply()
        }
        _parentalEnabled.value = enabled
        prefs.edit().putBoolean("parental_enabled", enabled).apply()
        if (enabled) _isAdultUnlockedSession.value = false
        _statusBannerMessage.value = tr("Contrôle parental mis à jour")
    }

    fun clearCache() {
        viewModelScope.launch {
            _cacheSizeLabel.value = repository.clearAppCache()
            _statusBannerMessage.value = tr("Cache vidéo, images et EPG nettoyé avec succès")
        }
    }

    fun resetEntireApplication() {
        viewModelScope.launch {
            repository.resetContent()
            _isAdultUnlockedSession.value = false
            _statusBannerMessage.value = tr("Contenu réinitialisé")
            sync(forceRefresh = false)
        }
    }

    private fun VodMovieEntity.toHomeItem() =
        RecommendedMediaItem("m$id", title, tr("Film"), posterUrl, movie = this, views = watchCount)

    private fun SeriesEntity.toHomeItem() =
        RecommendedMediaItem("s$id", title, tr("Série"), posterUrl, series = this, views = watchCount)

    private fun LiveChannelEntity.liveSubtitle() =
        if (currentProgramTitle.isEmpty()) tr("EN DIRECT • %1", category)
        else tr("EN DIRECT • %1 (%2 - %3)", currentProgramTitle, currentProgramStart, currentProgramEnd)

    private fun LiveChannelEntity.withPrograms(programs: List<EpgProgramEntity>?, now: Long): LiveChannelEntity {
        if (programs == null) return this
        val current = programs.find { now in it.startMillis until it.endMillis }
        val next = programs.find { it.startMillis > now }
        if (current == null && next == null) return this
        val hour = SimpleDateFormat("HH:mm", Locale.FRANCE)
        return copy(
            currentProgramTitle = current?.title.orEmpty(),
            currentProgramDesc = current?.description.orEmpty(),
            currentProgramStart = current?.let { hour.format(Date(it.startMillis)) }.orEmpty(),
            currentProgramEnd = current?.let { hour.format(Date(it.endMillis)) }.orEmpty(),
            currentProgramProgress = current?.let { (now - it.startMillis).toFloat() / (it.endMillis - it.startMillis) } ?: 0f,
            nextProgramTitle = next?.title.orEmpty(),
            nextProgramTime = next?.let { "${hour.format(Date(it.startMillis))}-${hour.format(Date(it.endMillis))}" }.orEmpty()
        )
    }

    companion object {
        const val ALL_PLAYLISTS = 0L
        private const val KEY_ACTIVE_PLAYLIST = "active_playlist"
        private const val KEY_ACTIVATION_SEEN = "activation_seen"
        private const val KEY_WHATSAPP = "renewal_whatsapp"
        private const val KEY_RENEWAL_CLOSED = "renewal_closed"
        private const val KEY_START_LAST = "start_on_last_channel"
        private const val KEY_STARTING = "starting_on_channel"
        private const val START_PROOF_MS = 10_000L
        private const val CHANNEL_TYPING_MS = 1_800L
        private const val ZERO_TYPING_MS = 900L
        private const val MAX_CHANNEL_DIGITS = 5
        private const val MOST_WATCHED_COUNT = 16
        private const val UPDATE_RETRY_MS = 60_000L
        private const val UPDATE_INTERVAL_MS = 6 * 60 * 60_000L
        private const val NOTICE_INTERVAL_MS = 10 * 60_000L
        private const val CONTINUE_COUNT = 12
        private const val DETAILS_KEPT = 60
        private const val VIEW_THRESHOLD_MS = 60_000L
        private const val MIN_RESUME_MS = 5_000L
        private const val FINISHED_RATIO = 0.95
        private const val CHANNEL_SETTLE_MS = 1_200L
        private const val MAX_IMPORT_WAIT_MS = 180_000L
        private const val MAX_READ_WAIT_MS = 15_000L
        private const val CLOCK_INTERVAL_MS = 2 * 60_000L
        private const val SYNC_INTERVAL_MS = 15 * 60_000L
        private const val EPG_REFRESH_MS = 3_000L
        private const val EPG_WINDOW_MS = 5 * 3_600_000L
        private const val PLAYLIST_MAX_AGE_MS = 24 * 3_600_000L
        private const val NEVER_UPDATED_ONLY = Long.MAX_VALUE / 2
    }
}
