package com.example.data.repository

import com.example.core.CrashReport
import com.example.core.i18n.tr
import android.content.Context
import android.net.Uri
import com.example.core.security.DeviceIdentity
import com.example.data.local.CatchUpProgram
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceStatus
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.OrientDao
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.PlaylistProtocol
import com.example.data.local.SeriesEntity
import com.example.data.local.SubscriptionPlan
import com.example.data.local.VodMovieEntity
import com.example.data.local.epgKey
import com.example.data.remote.CloudDeviceState
import com.example.data.remote.CloudPlaylist
import com.example.data.remote.CloudSyncResult
import com.example.data.remote.AdminInbox
import com.example.data.remote.IptvProtocolService
import com.example.data.remote.MediaDetails
import com.example.data.remote.ParsedPlaylistData
import com.example.data.remote.SupabaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class OrientRepository(
    private val context: Context,
    private val dao: OrientDao
) {
    val allPlaylists: Flow<List<PlaylistConfigEntity>> = dao.observeAllPlaylists()
    val allChannels: Flow<List<LiveChannelEntity>> = dao.observeAllChannels()
    val allMovies: Flow<List<VodMovieEntity>> = dao.observeAllMovies()
    val allSeries: Flow<List<SeriesEntity>> = dao.observeAllSeries()

    private val syncLock = Mutex()
    private val guideLock = Mutex()

    private val _importingIds = MutableStateFlow<Set<Long>>(emptySet())

    /** Playlists en cours de téléchargement. */
    val importingIds: StateFlow<Set<Long>> = _importingIds.asStateFlow()

    fun observeDevice(mac: String): Flow<DeviceEntity?> = dao.observeDeviceByMac(mac)

    fun observeEpisodes(seriesId: Long): Flow<List<EpisodeEntity>> = dao.observeEpisodesForSeries(seriesId)

    fun observeEpg(from: Long, to: Long): Flow<List<EpgProgramEntity>> = dao.observeEpgBetween(from, to)

    // --- SERVEUR : ABONNEMENT ET PLAYLISTS ---

    /** Demande au serveur le statut de l'appareil, puis aligne les playlists. Renvoie un état en français, à afficher avec tr(). */
    suspend fun syncWithServer(identity: DeviceIdentity): String = syncLock.withLock {
        if (!SupabaseService.isConfigured()) {
            // Version compilée sans serveur : pas de gestion d'abonnement possible.
            saveDevice(identity, CloudDeviceState(DeviceStatus.ACTIVE.name, SubscriptionPlan.PERMANENT.name, 0L, "", null))
            return@withLock "Mode local (aucun serveur configuré)"
        }
        when (val result = SupabaseService.syncDevice(identity)) {
            is CloudSyncResult.MacConflict -> "Adresse MAC déjà utilisée par un autre appareil. Contactez votre administrateur."
            is CloudSyncResult.Failure -> result.message
            is CloudSyncResult.Success -> {
                saveDevice(identity, result.state)
                result.state.playlists?.let { alignPlaylists(identity, it) }
                "Serveur connecté"
            }
        }
    }

    suspend fun loadInbox(identity: DeviceIdentity): AdminInbox? =
        if (SupabaseService.isConfigured()) SupabaseService.inbox(identity) else null

    suspend fun sendCrash(identity: DeviceIdentity, report: CrashReport): Boolean =
        SupabaseService.isConfigured() && SupabaseService.sendCrash(identity, report)

    suspend fun noticeRead(identity: DeviceIdentity, id: Long): Boolean = SupabaseService.noticeRead(identity, id)

    suspend fun isDeviceActive(mac: String): Boolean = dao.getDeviceByMac(mac)?.let {
        it.status == DeviceStatus.ACTIVE.name && (it.expirationDateMillis == 0L || it.expirationDateMillis > System.currentTimeMillis())
    } ?: false

    private suspend fun saveDevice(identity: DeviceIdentity, state: CloudDeviceState) {
        val now = System.currentTimeMillis()
        dao.upsertDevice(
            DeviceEntity(
                virtualMac = identity.virtualMac,
                installationId = identity.installationId,
                activationCode = identity.activationCode,
                deviceKey = identity.deviceKey,
                clientName = state.clientName,
                deviceModel = identity.deviceModel,
                deviceType = identity.deviceType,
                status = state.status,
                subscriptionPlan = state.plan,
                startDateMillis = now,
                expirationDateMillis = state.expiresAtMillis,
                lastConnectionMillis = now,
                securityToken = ""
            )
        )
    }

    private suspend fun alignPlaylists(identity: DeviceIdentity, remote: List<CloudPlaylist>) {
        val remoteById = remote.associateBy { it.id }
        val local = dao.getAllPlaylists()

        // Playlists supprimées depuis le site client.
        local.filter { it.cloudId.isNotEmpty() && it.cloudId !in remoteById }.forEach { dao.deletePlaylistWithContent(it.id) }

        // Playlists ajoutées sur l'appareil pendant que le serveur était injoignable.
        local.filter { it.cloudId.isEmpty() && !it.isLocalFile }.forEach { playlist ->
            SupabaseService.savePlaylist(identity, playlist)?.let { dao.updatePlaylist(playlist.copy(cloudId = it)) }
        }

        // Playlists ajoutées ou modifiées depuis le site client.
        for (item in remote) {
            val existing = local.find { it.cloudId == item.id }
            val updated = (existing ?: PlaylistConfigEntity(deviceMac = identity.virtualMac, name = "", protocol = "", serverUrl = "")).copy(
                cloudId = item.id,
                name = item.name,
                protocol = item.protocol,
                serverUrl = item.serverUrl,
                username = item.username,
                password = item.password,
                stalkerMac = item.stalkerMac
            )
            when {
                existing == null -> dao.insertPlaylist(updated)
                // lastUpdatedMillis = 0 force un nouvel import avec les nouveaux paramètres.
                updated.copy(name = existing.name) != existing -> dao.updatePlaylist(updated.copy(lastUpdatedMillis = 0L))
                updated != existing -> dao.updatePlaylist(updated)
            }
        }
    }

    // --- PLAYLISTS ---

    suspend fun addPlaylist(
        identity: DeviceIdentity,
        name: String,
        protocol: PlaylistProtocol,
        serverUrl: String,
        username: String,
        password: String,
        stalkerMac: String,
        onCreated: (Long) -> Unit = {}
    ): String {
        val playlist = PlaylistConfigEntity(
            deviceMac = identity.virtualMac,
            name = name.trim().ifEmpty { tr("Playlist %1", protocol.label) },
            protocol = protocol.name,
            serverUrl = IptvProtocolService.normalizeUrl(serverUrl),
            username = username.trim(),
            password = password.trim(),
            stalkerMac = stalkerMac.trim().uppercase()
        )
        val id = syncLock.withLock {
            val cloudId = if (SupabaseService.isConfigured()) SupabaseService.savePlaylist(identity, playlist) else null
            dao.insertPlaylist(playlist.copy(cloudId = cloudId.orEmpty()))
        }
        onCreated(id)
        val result = refreshPlaylist(id, identity) ?: return ""
        refreshGuide(listOf(result))
        return result.message
    }

    /**
     * Met à jour les playlists dont le contenu date de plus de [maxAgeMillis]. [onCatalogsReady] est appelé dès que
     * les chaînes, films et séries sont enregistrés : le guide TV, plus long, est chargé ensuite.
     */
    suspend fun refreshPlaylists(maxAgeMillis: Long, identity: DeviceIdentity? = null, onCatalogsReady: () -> Unit = {}): List<String> {
        val limit = System.currentTimeMillis() - maxAgeMillis
        val results = dao.getAllPlaylists()
            .filter { !it.isLocalFile && it.isOlderThan(limit) }
            .mapNotNull { refreshPlaylist(it.id, identity, limit) }
        onCatalogsReady()
        refreshGuide(results)
        return results.map { it.message }
    }

    private fun PlaylistConfigEntity.isOlderThan(limit: Long) = lastUpdatedMillis <= 1L || lastUpdatedMillis <= limit

    private class RefreshResult(val playlistId: Long, val message: String, val epgUrl: String = "", val epgChannelIds: Set<String> = emptySet())

    /** Avec [identity], un lien M3U refusé par un serveur Xtream est converti en playlist Xtream. */
    private suspend fun refreshPlaylist(id: Long, identity: DeviceIdentity?, limit: Long = Long.MAX_VALUE): RefreshResult? = whileImporting(id) {
        syncLock.withLock {
            val original = dao.getPlaylist(id) ?: return@withLock RefreshResult(id, tr("Playlist supprimée"))
            // Une autre synchronisation vient de la télécharger pendant l'attente.
            if (!original.isOlderThan(limit)) return@withLock null
            var playlist = original
            var result = IptvProtocolService.fetchCatalog(original.withStalkerMac())
            if (result.isFailure && identity != null) {
                convertToXtream(identity, original)?.let { (converted, catalog) ->
                    playlist = converted
                    result = Result.success(catalog)
                }
            }
            result.fold(
                onSuccess = { catalog ->
                    saveCatalog(playlist, catalog)
                    RefreshResult(
                        id,
                        tr("« %1 » : %2 chaînes, %3 films, %4 séries", playlist.name, catalog.channels.size, catalog.movies.size, catalog.series.size),
                        catalog.epgUrl,
                        catalog.guideChannelIds()
                    )
                },
                onFailure = { error ->
                    val message = error.localizedMessage ?: tr("erreur inconnue")
                    dao.updatePlaylist(playlist.copy(lastError = message))
                    RefreshResult(id, tr("Échec de « %1 » : %2", playlist.name, message))
                }
            )
        }
    }

    /** Certains serveurs Xtream désactivent le lien M3U : le même compte fonctionne alors en mode Xtream. */
    private suspend fun convertToXtream(
        identity: DeviceIdentity,
        playlist: PlaylistConfigEntity
    ): Pair<PlaylistConfigEntity, ParsedPlaylistData>? {
        if (playlist.protocol != PlaylistProtocol.M3U.name) return null
        val (server, username, password) = IptvProtocolService.xtreamCredentials(playlist.serverUrl) ?: return null
        val converted = playlist.copy(
            protocol = PlaylistProtocol.XTREAM.name, serverUrl = server, username = username, password = password
        )
        val catalog = IptvProtocolService.fetchCatalog(converted).getOrNull() ?: return null
        if (playlist.cloudId.isEmpty()) return converted to catalog
        val cloudId = SupabaseService.savePlaylist(identity, converted) ?: return null
        SupabaseService.deletePlaylist(identity, playlist.cloudId)
        return converted.copy(cloudId = cloudId) to catalog
    }

    private suspend fun <T> whileImporting(id: Long, block: suspend () -> T): T {
        _importingIds.update { it + id }
        return try {
            block()
        } finally {
            _importingIds.update { it - id }
        }
    }

    private suspend fun saveCatalog(playlist: PlaylistConfigEntity, catalog: ParsedPlaylistData) {
        dao.replacePlaylistContent(playlist.id, catalog.channels, catalog.movies, catalog.series)
        dao.updatePlaylist(
            playlist.copy(
                channelCount = catalog.channels.size,
                vodCount = catalog.movies.size,
                seriesCount = catalog.series.size,
                lastUpdatedMillis = System.currentTimeMillis(),
                epgUrl = catalog.epgUrl,
                lastError = ""
            )
        )
    }

    private fun ParsedPlaylistData.guideChannelIds(): Set<String> =
        channels.mapNotNullTo(HashSet()) { it.epgChannelId.lowercase().ifEmpty { null } }

    /** Hors de [syncLock] : un long guide TV ne doit bloquer ni le bouton Refresh ni une autre playlist. */
    private suspend fun refreshGuide(results: List<RefreshResult>) {
        results.forEach { refreshXmltv(it.playlistId, it.epgUrl, it.epgChannelIds) }
    }

    private suspend fun refreshXmltv(playlistId: Long, epgUrl: String, channelIds: Set<String>): Unit = guideLock.withLock {
        if (!epgUrl.startsWith("http") || channelIds.isEmpty() || dao.getPlaylist(playlistId) == null) return@withLock
        var cleared = false
        IptvProtocolService.fetchXmltv(epgUrl, playlistId, channelIds) { programs ->
            runBlocking {
                if (!cleared) dao.deleteEpgByPlaylist(playlistId)
                cleared = true
                dao.insertEpg(programs)
            }
        }
    }

    suspend fun importLocalM3u(identity: DeviceIdentity, uri: Uri, name: String, onCreated: (Long) -> Unit = {}): String = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return@withContext tr("Impossible de lire le fichier sélectionné")
            val playlist = PlaylistConfigEntity(
                deviceMac = identity.virtualMac,
                name = name.trim().ifEmpty { tr("Fichier M3U") },
                protocol = PlaylistProtocol.M3U.name,
                serverUrl = LOCAL_FILE_PREFIX + (uri.lastPathSegment ?: "playlist.m3u")
            )
            val id = dao.insertPlaylist(playlist)
            try {
                val catalog = whileImporting(id) {
                    input.bufferedReader().use { IptvProtocolService.parseM3uContent(it.lineSequence(), id) }
                }
                if (catalog.channels.isEmpty() && catalog.movies.isEmpty() && catalog.series.isEmpty()) {
                    throw Exception(tr("aucune chaîne trouvée dans ce fichier"))
                }
                saveCatalog(playlist.copy(id = id), catalog)
                onCreated(id)
                refreshXmltv(id, catalog.epgUrl, catalog.guideChannelIds())
                tr("Import réussi : %1 chaînes, %2 films, %3 séries", catalog.channels.size, catalog.movies.size, catalog.series.size)
            } catch (e: Exception) {
                dao.deletePlaylistWithContent(id)
                throw e
            }
        } catch (e: Exception) {
            tr("Échec de l'import : %1", e.localizedMessage ?: tr("format non reconnu"))
        }
    }

    suspend fun deletePlaylist(identity: DeviceIdentity, playlist: PlaylistConfigEntity): Boolean = syncLock.withLock {
        // Sans suppression côté serveur, la playlist reviendrait à la prochaine synchronisation.
        if (playlist.cloudId.isNotEmpty() && !SupabaseService.deletePlaylist(identity, playlist.cloudId)) return@withLock false
        dao.deletePlaylistWithContent(playlist.id)
        true
    }

    // --- SÉRIES, GUIDE TV ET REPLAY À LA DEMANDE ---

    suspend fun getEpisodes(seriesId: Long): List<EpisodeEntity> = dao.getEpisodesForSeries(seriesId)

    /** Épisode à regarder de chaque série commencée. */
    val currentEpisodes: Flow<List<EpisodeEntity>> = dao.observeCurrentEpisodes()

    suspend fun loadMovieDetails(movie: VodMovieEntity): MediaDetails? =
        dao.getPlaylist(movie.playlistId)?.let { IptvProtocolService.fetchXtreamMovieDetails(it, movie) }

    /** Renvoie un message d'erreur, ou null si les épisodes sont disponibles. */
    suspend fun loadEpisodes(series: SeriesEntity, onDetails: (MediaDetails) -> Unit = {}): String? {
        if (series.remoteId.isEmpty()) return null
        val playlist = dao.getPlaylist(series.playlistId) ?: return tr("Playlist introuvable")
        return IptvProtocolService.fetchXtreamEpisodes(playlist, series).fold(
            onSuccess = { (episodes, details) ->
                if (details != null) onDetails(details)
                if (episodes.isNotEmpty()) dao.replaceEpisodes(series.id, episodes)
                if (episodes.isEmpty()) tr("Aucun épisode disponible pour cette série") else null
            },
            onFailure = { tr("Épisodes indisponibles : %1", it.localizedMessage) }
        )
    }

    suspend fun loadEpg(channel: LiveChannelEntity) {
        if (channel.remoteId.isEmpty()) return
        val playlist = dao.getPlaylist(channel.playlistId) ?: return
        val programs = IptvProtocolService.fetchXtreamEpg(playlist, channel)
        if (programs.isNotEmpty()) dao.replaceEpgForChannel(channel.epgKey, programs)
    }

    /** Programmes d'une ligne du guide : ceux déjà téléchargés, sinon ceux que le serveur donne pour cette chaîne. */
    suspend fun loadGuide(channel: LiveChannelEntity, from: Long, to: Long): List<EpgProgramEntity> {
        val stored = if (channel.epgKey.endsWith("|")) emptyList() else dao.getEpgForChannel(channel.epgKey, from, to)
        if (channel.remoteId.isEmpty() && stored.isNotEmpty()) return stored
        val playlist = dao.getPlaylist(channel.playlistId) ?: return stored
        return IptvProtocolService.fetchGuide(playlist, channel).ifEmpty { stored }
    }

    suspend fun loadCatchUp(channel: LiveChannelEntity): Result<List<CatchUpProgram>> {
        val playlist = dao.getPlaylist(channel.playlistId) ?: return Result.failure(Exception(tr("Playlist introuvable")))
        return IptvProtocolService.fetchXtreamCatchUp(playlist, channel)
    }

    // --- FAVORIS ET REPRISE DE LECTURE ---

    suspend fun toggleChannelFavorite(channel: LiveChannelEntity) = dao.setChannelFavorite(channel.id, !channel.isFavorite)

    suspend fun markChannelWatched(channelId: Long) = dao.markChannelWatched(channelId, System.currentTimeMillis())

    suspend fun toggleMovieFavorite(movie: VodMovieEntity) = dao.setMovieFavorite(movie.id, !movie.isFavorite)

    suspend fun updateMovieProgress(movieId: Long, positionMs: Long, durationMs: Long, newView: Boolean = false) =
        dao.updateMovieProgress(movieId, positionMs, durationMs, System.currentTimeMillis(), if (newView) 1 else 0)

    suspend fun addSeriesView(seriesId: Long) = dao.addSeriesView(seriesId, System.currentTimeMillis())

    suspend fun toggleSeriesFavorite(series: SeriesEntity) = dao.setSeriesFavorite(series.id, !series.isFavorite)

    suspend fun updateEpisodeProgress(seriesId: Long, episodeId: Long, positionMs: Long, durationMs: Long, nextToWatchId: Long = episodeId) {
        dao.updateEpisodeProgress(episodeId, positionMs, durationMs)
        dao.updateSeriesLastWatched(seriesId, nextToWatchId, System.currentTimeMillis())
    }

    // --- CACHE ET RÉINITIALISATION ---

    suspend fun getCacheSizeFormatted(): String = withContext(Dispatchers.IO) {
        String.format(java.util.Locale.FRANCE, "%.2f Mo", directorySize(context.cacheDir) / (1024.0 * 1024.0))
    }

    suspend fun clearAppCache(): String {
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        return getCacheSizeFormatted()
    }

    /** Efface le contenu local. L'adresse MAC est conservée, car l'abonnement y est rattaché. */
    suspend fun resetContent() = dao.clearContent()

    private fun directorySize(directory: File): Long = directory.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    private fun PlaylistConfigEntity.withStalkerMac() =
        if (stalkerMac.isEmpty()) copy(stalkerMac = deviceMac) else this

    companion object {
        const val LOCAL_FILE_PREFIX = "fichier:"

        val PlaylistConfigEntity.isLocalFile: Boolean
            get() = serverUrl.startsWith(LOCAL_FILE_PREFIX)
    }
}
