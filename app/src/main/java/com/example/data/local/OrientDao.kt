package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map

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
        val oldChannels = getChannelsByPlaylist(playlistId).associateByTo(HashMap()) { it.streamUrl }
        deleteChannelsByPlaylist(playlistId)
        insertChannels(
            channels.map { item ->
                val old = oldChannels.remove(item.streamUrl)
                if (old == null) item
                else item.copy(id = old.id, isFavorite = old.isFavorite, lastWatchedMillis = old.lastWatchedMillis)
            }
        )

        val oldMovies = getMoviesByPlaylist(playlistId).associateByTo(HashMap()) { it.streamUrl }
        deleteMoviesByPlaylist(playlistId)
        insertMovies(
            movies.map { item ->
                val old = oldMovies.remove(item.streamUrl)
                if (old == null) item
                else item.copy(
                    id = old.id,
                    isFavorite = old.isFavorite,
                    resumePositionMs = old.resumePositionMs,
                    totalDurationMs = old.totalDurationMs,
                    lastWatchedMillis = old.lastWatchedMillis,
                    watchCount = old.watchCount
                )
            }
        )

        val oldSeries = getSeriesByPlaylist(playlistId).associateByTo(HashMap()) { it.remoteId.ifEmpty { it.title } }
        deleteSeriesByPlaylist(playlistId)
        val seriesIds = insertSeriesList(
            series.map { (item, _) ->
                val old = oldSeries.remove(item.remoteId.ifEmpty { item.title })
                if (old == null) item
                else item.copy(
                    id = old.id,
                    isFavorite = old.isFavorite,
                    lastWatchedEpisodeId = old.lastWatchedEpisodeId,
                    lastWatchedMillis = old.lastWatchedMillis,
                    watchCount = old.watchCount
                )
            }
        )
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

    @Transaction
    suspend fun getAllChannels(): List<LiveChannelEntity> = readByPages({ after, count -> getChannelsPage(after, count) }, { it.id })
        .sortedWith(compareBy({ it.playlistId }, { it.channelNumber }))

    fun observeAllChannels(): Flow<List<LiveChannelEntity>> = observeChannelsChanges().conflate().map { getAllChannels() }

    @Query("SELECT * FROM live_channels WHERE playlistId = :playlistId")
    suspend fun getChannelsByPlaylist(playlistId: Long): List<LiveChannelEntity>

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

    @Transaction
    suspend fun getAllMovies(): List<VodMovieEntity> = readByPages({ after, count -> getMoviesPage(after, count) }, { it.id })

    fun observeAllMovies(): Flow<List<VodMovieEntity>> = observeMoviesChanges().conflate().map { getAllMovies() }

    @Query("SELECT * FROM vod_movies WHERE playlistId = :playlistId")
    suspend fun getMoviesByPlaylist(playlistId: Long): List<VodMovieEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovies(movies: List<VodMovieEntity>)

    @Query("UPDATE vod_movies SET isFavorite = :isFavorite WHERE id = :movieId")
    suspend fun setMovieFavorite(movieId: Long, isFavorite: Boolean)

    @Query("UPDATE vod_movies SET resumePositionMs = :positionMs, totalDurationMs = :durationMs, lastWatchedMillis = :timestamp, watchCount = watchCount + :views WHERE id = :movieId")
    suspend fun updateMovieProgress(movieId: Long, positionMs: Long, durationMs: Long, timestamp: Long, views: Int)

    @Query("DELETE FROM vod_movies WHERE playlistId = :playlistId")
    suspend fun deleteMoviesByPlaylist(playlistId: Long)

    // --- SÉRIES ET ÉPISODES ---
    /** Émet à chaque écriture dans la table. */
    @Query("SELECT COUNT(*) FROM series")
    fun observeSeriesChanges(): Flow<Int>

    @Query("SELECT * FROM series WHERE id > :after ORDER BY id ASC LIMIT :count")
    suspend fun getSeriesPage(after: Long, count: Int): List<SeriesEntity>

    @Transaction
    suspend fun getAllSeries(): List<SeriesEntity> = readByPages({ after, count -> getSeriesPage(after, count) }, { it.id })

    fun observeAllSeries(): Flow<List<SeriesEntity>> = observeSeriesChanges().conflate().map { getAllSeries() }

    @Query("SELECT * FROM series WHERE playlistId = :playlistId")
    suspend fun getSeriesByPlaylist(playlistId: Long): List<SeriesEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeriesList(series: List<SeriesEntity>): List<Long>

    @Query("DELETE FROM series WHERE playlistId = :playlistId")
    suspend fun deleteSeriesByPlaylist(playlistId: Long)

    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeEpisodesForSeries(seriesId: Long): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY seasonNumber ASC, episodeNumber ASC")
    suspend fun getEpisodesForSeries(seriesId: Long): List<EpisodeEntity>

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

    @Query("UPDATE episodes SET resumePositionMs = :positionMs, totalDurationMs = :durationMs WHERE id = :episodeId")
    suspend fun updateEpisodeProgress(episodeId: Long, positionMs: Long, durationMs: Long)

    @Query("UPDATE series SET watchCount = watchCount + 1, lastWatchedMillis = :timestamp WHERE id = :seriesId")
    suspend fun addSeriesView(seriesId: Long, timestamp: Long)

    @Query("UPDATE series SET lastWatchedEpisodeId = :episodeId, lastWatchedMillis = :timestamp WHERE id = :seriesId")
    suspend fun updateSeriesLastWatched(seriesId: Long, episodeId: Long, timestamp: Long)

    // --- GUIDE TV ---
    @Transaction
    @Query("SELECT * FROM epg_programs WHERE endMillis > :from AND startMillis < :to ORDER BY startMillis ASC")
    fun observeEpgBetween(from: Long, to: Long): Flow<List<EpgProgramEntity>>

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

private const val PAGE_SIZE = 1_000

/**
 * Lit une grande table page par page. Une seule requête de plusieurs mégaoctets serait relancée depuis le début
 * tous les 2 Mo, et échouerait si la playlist était remplacée pendant la lecture.
 */
private suspend fun <T> readByPages(page: suspend (after: Long, count: Int) -> List<T>, idOf: (T) -> Long): List<T> {
    val all = ArrayList<T>()
    var after = Long.MIN_VALUE
    while (true) {
        val rows = page(after, PAGE_SIZE)
        all.addAll(rows)
        if (rows.size < PAGE_SIZE) return all
        after = idOf(rows.last())
    }
}
