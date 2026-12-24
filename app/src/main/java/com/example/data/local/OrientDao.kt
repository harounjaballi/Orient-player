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
    @Query("SELECT * FROM live_channels ORDER BY playlistId ASC, channelNumber ASC")
    fun observeAllChannels(): Flow<List<LiveChannelEntity>>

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
    @Query("SELECT * FROM vod_movies ORDER BY id ASC")
    fun observeAllMovies(): Flow<List<VodMovieEntity>>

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
    @Query("SELECT * FROM series ORDER BY id ASC")
    fun observeAllSeries(): Flow<List<SeriesEntity>>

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
