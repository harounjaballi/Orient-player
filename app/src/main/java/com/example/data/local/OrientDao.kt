package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface OrientDao {
    // --- APPAREIL ---
    @Query("SELECT * FROM devices WHERE virtualMac = :mac LIMIT 1")
    fun observeDeviceByMac(mac: String): Flow<DeviceEntity?>

    @Query("SELECT * FROM devices WHERE virtualMac = :mac LIMIT 1")
    suspend fun getDeviceByMac(mac: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    // --- PLAYLISTS ---
    @Query("SELECT * FROM playlists ORDER BY id ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistConfigEntity>>

    @Query("SELECT * FROM playlists ORDER BY id ASC")
    suspend fun getAllPlaylists(): List<PlaylistConfigEntity>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylist(id: Long): PlaylistConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistConfigEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistConfigEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylistRow(id: Long)

    /** Supprime une playlist et tout son contenu. */
    @Transaction
    suspend fun deletePlaylistWithContent(id: Long) {
        catalogVersion.incrementAndGet()
        deleteChannelsByPlaylist(id)
        deleteMoviesByPlaylist(id)
        deleteSeriesByPlaylist(id)
        deleteOrphanEpisodes()
        deleteEpgByPlaylist(id)
        deletePlaylistRow(id)
    }

    /**
     * Remplace le contenu d'une playlist en gardant les identifiants, favoris et positions de
     * lecture des éléments toujours présents.
     */
    @Transaction
    suspend fun replacePlaylistContent(
        playlistId: Long,
        channels: List<LiveChannelEntity>,
        movies: List<VodMovieEntity>,
        series: List<Pair<SeriesEntity, List<EpisodeEntity>>>
    ) {
        catalogVersion.incrementAndGet()
        val oldChannels = getChannelStates(playlistId).associateByTo(HashMap()) { it.contentKey }
        deleteChannelsByPlaylist(playlistId)
        var position = 0
        for (chunk in channels.chunked(WRITE_SIZE)) insertChannels(chunk.map { item ->
            (oldChannels.remove(item.streamUrl)?.applyTo(item) ?: item).copy(position = position++)
        })
        oldChannels.clear()

        val oldMovies = getMovieStates(playlistId).associateByTo(HashMap()) { it.contentKey }
        deleteMoviesByPlaylist(playlistId)
        position = 0
        for (chunk in movies.chunked(WRITE_SIZE)) insertMovies(chunk.map { item ->
            (oldMovies.remove(item.streamUrl)?.applyTo(item) ?: item).copy(position = position++)
        })
        oldMovies.clear()

        val oldSeries = getSeriesStates(playlistId).associateByTo(HashMap()) { it.contentKey }
        deleteSeriesByPlaylist(playlistId)
        position = 0
        val seriesIds = series.chunked(WRITE_SIZE).flatMap { chunk ->
            insertSeriesList(chunk.map { (item, _) ->
                (oldSeries.remove(item.remoteId.ifEmpty { item.title })?.applyTo(item) ?: item).copy(position = position++)
            })
        }
        series.forEachIndexed { index, (_, episodes) ->
            if (episodes.isNotEmpty()) replaceEpisodes(seriesIds[index], episodes)
        }
        deleteOrphanEpisodes()
    }

    // --- CHAÎNES ---
    /** Émet à chaque écriture dans la table. */
    @Query("SELECT COUNT(*) FROM live_channels")
    fun observeChannelsChanges(): Flow<Int>

    @Query("SELECT * FROM live_channels WHERE id > :after ORDER BY id ASC LIMIT :count")
    suspend fun getChannelsPage(after: Long, count: Int): List<LiveChannelEntity>

    @Query("SELECT id, isFavorite, lastWatchedMillis, streamUrl AS contentKey FROM live_channels WHERE playlistId = :playlistId")
    suspend fun getChannelStates(playlistId: Long): List<ChannelState>

    /** Éléments que l'utilisateur a mis en favori ou regardés : quelques lignes, même dans un très grand catalogue. */
    @Query("SELECT id, isFavorite, lastWatchedMillis, '' AS contentKey FROM live_channels WHERE isFavorite = 1 OR lastWatchedMillis > 0")
    suspend fun getUsedChannelStates(): List<ChannelState>

    /** Relit tout le catalogue s'il a changé depuis [known], sinon seulement les favoris et l'historique. */
    @Transaction
    suspend fun readChannels(known: CatalogSnapshot<LiveChannelEntity>?): CatalogSnapshot<LiveChannelEntity> {
        val version = catalogVersion.get()
        if (known?.version == version) {
            val states = getUsedChannelStates().associateBy { it.id }
            return known.updated { item -> (states[item.id] ?: ChannelState(item.id)).applyTo(item) }
        }
        val strings = SharedStrings()
        return CatalogSnapshot(version, readByPages({ after, count -> getChannelsPage(after, count).map(strings::share) }, { it.id })
            .sortedWith(compareBy({ it.playlistId }, { it.position }, { it.channelNumber })))
    }

    fun observeAllChannels(): Flow<List<LiveChannelEntity>> = observeCatalog(observeChannelsChanges(), ::readChannels)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<LiveChannelEntity>)

    @Query("UPDATE live_channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setChannelFavorite(channelId: Long, isFavorite: Boolean)

    @Query("UPDATE live_channels SET lastWatchedMillis = :timestamp WHERE id = :channelId")
    suspend fun markChannelWatched(channelId: Long, timestamp: Long)

    @Query("DELETE FROM live_channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsByPlaylist(playlistId: Long)

    // --- FILMS ---
    /** Émet à chaque écriture dans la table. */
    @Query("SELECT COUNT(*) FROM vod_movies")
    fun observeMoviesChanges(): Flow<Int>

    @Query("SELECT * FROM vod_movies WHERE id > :after ORDER BY id ASC LIMIT :count")
    suspend fun getMoviesPage(after: Long, count: Int): List<VodMovieEntity>

    @Query("SELECT id, isFavorite, resumePositionMs, totalDurationMs, lastWatchedMillis, watchCount, streamUrl AS contentKey FROM vod_movies WHERE playlistId = :playlistId")
    suspend fun getMovieStates(playlistId: Long): List<MovieState>

    /** Éléments que l'utilisateur a mis en favori ou regardés : quelques lignes, même dans un très grand catalogue. */
    @Query("SELECT id, isFavorite, resumePositionMs, totalDurationMs, lastWatchedMillis, watchCount, '' AS contentKey FROM vod_movies WHERE isFavorite = 1 OR resumePositionMs > 0 OR totalDurationMs > 0 OR lastWatchedMillis > 0 OR watchCount > 0")
    suspend fun getUsedMovieStates(): List<MovieState>

    /** Relit tout le catalogue s'il a changé depuis [known], sinon seulement les favoris et l'historique. */
    @Transaction
    suspend fun readMovies(known: CatalogSnapshot<VodMovieEntity>?): CatalogSnapshot<VodMovieEntity> {
        val version = catalogVersion.get()
        if (known?.version == version) {
            val states = getUsedMovieStates().associateBy { it.id }
            return known.updated { item -> (states[item.id] ?: MovieState(item.id)).applyTo(item) }
        }
        val strings = SharedStrings()
        return CatalogSnapshot(version, readByPages({ after, count -> getMoviesPage(after, count).map(strings::share) }, { it.id })
            .sortedWith(compareBy({ it.playlistId }, { it.position })))
    }

    fun observeAllMovies(): Flow<List<VodMovieEntity>> = observeCatalog(observeMoviesChanges(), ::readMovies)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovies(movies: List<VodMovieEntity>)

    @Query("UPDATE vod_movies SET isFavorite = :isFavorite WHERE id = :movieId")
    suspend fun setMovieFavorite(movieId: Long, isFavorite: Boolean)

    @Query("UPDATE vod_movies SET resumePositionMs = :positionMs, totalDurationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE totalDurationMs END, lastWatchedMillis = :timestamp, watchCount = watchCount + :views WHERE id = :movieId")
    suspend fun updateMovieProgress(movieId: Long, positionMs: Long, durationMs: Long, timestamp: Long, views: Int)

    @Query("DELETE FROM vod_movies WHERE playlistId = :playlistId")
    suspend fun deleteMoviesByPlaylist(playlistId: Long)

    // --- SÉRIES ET ÉPISODES ---
    /** Émet à chaque écriture dans la table. */
    @Query("SELECT COUNT(*) FROM series")
    fun observeSeriesChanges(): Flow<Int>

    @Query("SELECT * FROM series WHERE id > :after ORDER BY id ASC LIMIT :count")
    suspend fun getSeriesPage(after: Long, count: Int): List<SeriesEntity>

    @Query("SELECT id, isFavorite, lastWatchedEpisodeId, lastWatchedMillis, watchCount, CASE WHEN remoteId = '' THEN title ELSE remoteId END AS contentKey FROM series WHERE playlistId = :playlistId")
    suspend fun getSeriesStates(playlistId: Long): List<SeriesState>

    /** Éléments que l'utilisateur a mis en favori ou regardés : quelques lignes, même dans un très grand catalogue. */
    @Query("SELECT id, isFavorite, lastWatchedEpisodeId, lastWatchedMillis, watchCount, '' AS contentKey FROM series WHERE isFavorite = 1 OR lastWatchedEpisodeId > 0 OR lastWatchedMillis > 0 OR watchCount > 0")
    suspend fun getUsedSeriesStates(): List<SeriesState>

    /** Relit tout le catalogue s'il a changé depuis [known], sinon seulement les favoris et l'historique. */
    @Transaction
    suspend fun readSeries(known: CatalogSnapshot<SeriesEntity>?): CatalogSnapshot<SeriesEntity> {
        val version = catalogVersion.get()
        if (known?.version == version) {
            val states = getUsedSeriesStates().associateBy { it.id }
            return known.updated { item -> (states[item.id] ?: SeriesState(item.id)).applyTo(item) }
        }
        val strings = SharedStrings()
        return CatalogSnapshot(version, readByPages({ after, count -> getSeriesPage(after, count).map(strings::share) }, { it.id })
            .sortedWith(compareBy({ it.playlistId }, { it.position })))
    }

    fun observeAllSeries(): Flow<List<SeriesEntity>> = observeCatalog(observeSeriesChanges(), ::readSeries)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeriesList(series: List<SeriesEntity>): List<Long>

    @Query("DELETE FROM series WHERE playlistId = :playlistId")
    suspend fun deleteSeriesByPlaylist(playlistId: Long)

    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeEpisodesForSeries(seriesId: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY seasonNumber ASC, episodeNumber ASC")
    suspend fun getEpisodesForSeries(seriesId: Long): List<EpisodeEntity>

    @Query("SELECT episodes.* FROM series JOIN episodes ON episodes.id = series.lastWatchedEpisodeId WHERE series.lastWatchedEpisodeId > 0")
    fun observeCurrentEpisodes(): Flow<List<EpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>)

    @Query("DELETE FROM episodes WHERE seriesId = :seriesId")
    suspend fun deleteEpisodesForSeries(seriesId: Long)

    @Query("DELETE FROM episodes WHERE seriesId NOT IN (SELECT id FROM series)")
    suspend fun deleteOrphanEpisodes()

    @Transaction
    suspend fun replaceEpisodes(seriesId: Long, episodes: List<EpisodeEntity>) {
        val old = getEpisodesForSeries(seriesId).associateByTo(HashMap()) { it.streamUrl }
        deleteEpisodesForSeries(seriesId)
        insertEpisodes(
            episodes.map { item ->
                val previous = old.remove(item.streamUrl)
                if (previous == null) item.copy(seriesId = seriesId)
                else item.copy(
                    id = previous.id,
                    seriesId = seriesId,
                    resumePositionMs = previous.resumePositionMs,
                    totalDurationMs = previous.totalDurationMs
                )
            }
        )
    }

    @Query("UPDATE series SET isFavorite = :isFavorite WHERE id = :seriesId")
    suspend fun setSeriesFavorite(seriesId: Long, isFavorite: Boolean)

    @Query("UPDATE episodes SET resumePositionMs = :positionMs, totalDurationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE totalDurationMs END WHERE id = :episodeId")
    suspend fun updateEpisodeProgress(episodeId: Long, positionMs: Long, durationMs: Long)

    @Query("UPDATE series SET watchCount = watchCount + 1, lastWatchedMillis = :timestamp WHERE id = :seriesId")
    suspend fun addSeriesView(seriesId: Long, timestamp: Long)

    @Query("UPDATE series SET lastWatchedEpisodeId = :episodeId, lastWatchedMillis = :timestamp WHERE id = :seriesId")
    suspend fun updateSeriesLastWatched(seriesId: Long, episodeId: Long, timestamp: Long)

    // --- GUIDE TV ---
    @Transaction
    @Query("SELECT * FROM epg_programs WHERE endMillis > :from AND startMillis < :to ORDER BY startMillis ASC")
    fun observeEpgBetween(from: Long, to: Long): Flow<List<EpgProgramEntity>>

    @Query("SELECT * FROM epg_programs WHERE epgKey = :epgKey AND endMillis > :from AND startMillis < :to ORDER BY startMillis ASC")
    suspend fun getEpgForChannel(epgKey: String, from: Long, to: Long): List<EpgProgramEntity>

    @Insert
    suspend fun insertEpg(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE playlistId = :playlistId")
    suspend fun deleteEpgByPlaylist(playlistId: Long)

    @Query("DELETE FROM epg_programs WHERE epgKey = :epgKey")
    suspend fun deleteEpgByKey(epgKey: String)

    @Transaction
    suspend fun replaceEpgForChannel(epgKey: String, programs: List<EpgProgramEntity>) {
        deleteEpgByKey(epgKey)
        insertEpg(programs)
    }

    // --- RÉINITIALISATION ---
    @Transaction
    suspend fun clearContent() {
        catalogVersion.incrementAndGet()
        clearChannels()
        clearMovies()
        clearSeries()
        clearEpisodes()
        clearEpg()
        clearPlaylists()
    }

    @Query("DELETE FROM live_channels")
    suspend fun clearChannels()

    @Query("DELETE FROM vod_movies")
    suspend fun clearMovies()

    @Query("DELETE FROM series")
    suspend fun clearSeries()

    @Query("DELETE FROM episodes")
    suspend fun clearEpisodes()

    @Query("DELETE FROM epg_programs")
    suspend fun clearEpg()

    @Query("DELETE FROM playlists")
    suspend fun clearPlaylists()
}
