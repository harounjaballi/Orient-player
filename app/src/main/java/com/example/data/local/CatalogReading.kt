package com.example.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import java.util.concurrent.atomic.AtomicLong

// Lecture et mise à jour des catalogues de plusieurs dizaines de milliers d'éléments, sur des box qui ont peu de mémoire.

/** Augmente à chaque import ou suppression de playlist, mais pas quand l'utilisateur ajoute un favori ou regarde un film. */
internal val catalogVersion = AtomicLong()

/** Un catalogue lu en mémoire, et la version de la base à laquelle il correspond. */
class CatalogSnapshot<T>(val version: Long, val items: List<T>) {
    /** Garde la même liste si aucun élément n'a changé, pour que les écrans ne soient pas recalculés. */
    fun updated(transform: (T) -> T): CatalogSnapshot<T> {
        val updated = items.map(transform)
        return if (updated.indices.all { updated[it] === items[it] }) this else CatalogSnapshot(version, updated)
    }
}

internal fun <T> observeCatalog(changes: Flow<Int>, read: suspend (CatalogSnapshot<T>?) -> CatalogSnapshot<T>): Flow<List<T>> = flow {
    var known: CatalogSnapshot<T>? = null
    changes.conflate().collect {
        val current = read(known)
        known = current
        emit(current.items)
    }
}

internal const val WRITE_SIZE = 1_000
private const val PAGE_SIZE = 1_000

/**
 * Lit une grande table page par page. Une seule requête de plusieurs mégaoctets serait relancée depuis le début
 * tous les 2 Mo, et échouerait si la playlist était remplacée pendant la lecture.
 */
internal suspend fun <T> readByPages(page: suspend (after: Long, count: Int) -> List<T>, idOf: (T) -> Long): List<T> {
    val all = ArrayList<T>()
    var after = Long.MIN_VALUE
    while (true) {
        val rows = page(after, PAGE_SIZE)
        all.addAll(rows)
        if (rows.size < PAGE_SIZE) return all
        after = idOf(rows.last())
    }
}

/** La base rend une copie de chaque texte : un même nom de bouquet serait en mémoire des milliers de fois. */
internal class SharedStrings {
    private val known = HashMap<String, String>()
    private fun share(text: String) = if (text.isEmpty()) "" else known.getOrPut(text) { text }

    fun share(item: LiveChannelEntity) = item.copy(
        category = share(item.category), streamFormat = share(item.streamFormat),
        currentProgramTitle = share(item.currentProgramTitle), currentProgramDesc = share(item.currentProgramDesc),
        currentProgramStart = share(item.currentProgramStart), currentProgramEnd = share(item.currentProgramEnd),
        nextProgramTitle = share(item.nextProgramTitle), nextProgramTime = share(item.nextProgramTime)
    )

    fun share(item: VodMovieEntity) = item.copy(
        category = share(item.category), genre = share(item.genre), director = share(item.director), cast = share(item.cast),
        backdropUrl = if (item.backdropUrl == item.posterUrl) item.posterUrl else item.backdropUrl
    )

    fun share(item: SeriesEntity) = item.copy(
        category = share(item.category), genre = share(item.genre),
        backdropUrl = if (item.backdropUrl == item.posterUrl) item.posterUrl else item.backdropUrl
    )
}

// Ce que l'utilisateur a fait d'un élément. [contentKey] le retrouve dans la playlist après une mise à jour.

data class ChannelState(val id: Long, val isFavorite: Boolean = false, val lastWatchedMillis: Long = 0L, val contentKey: String = "") {
    fun applyTo(item: LiveChannelEntity) =
        if (item.id == id && item.isFavorite == isFavorite && item.lastWatchedMillis == lastWatchedMillis) item
        else item.copy(id = id, isFavorite = isFavorite, lastWatchedMillis = lastWatchedMillis)
}

data class MovieState(
    val id: Long,
    val isFavorite: Boolean = false,
    val resumePositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val lastWatchedMillis: Long = 0L,
    val watchCount: Int = 0,
    val contentKey: String = ""
) {
    fun applyTo(item: VodMovieEntity) =
        if (item.id == id && item.isFavorite == isFavorite && item.resumePositionMs == resumePositionMs &&
            item.totalDurationMs == totalDurationMs && item.lastWatchedMillis == lastWatchedMillis && item.watchCount == watchCount
        ) item
        else item.copy(
            id = id, isFavorite = isFavorite, resumePositionMs = resumePositionMs, totalDurationMs = totalDurationMs,
            lastWatchedMillis = lastWatchedMillis, watchCount = watchCount
        )
}

data class SeriesState(
    val id: Long,
    val isFavorite: Boolean = false,
    val lastWatchedEpisodeId: Long = 0L,
    val lastWatchedMillis: Long = 0L,
    val watchCount: Int = 0,
    val contentKey: String = ""
) {
    fun applyTo(item: SeriesEntity) =
        if (item.id == id && item.isFavorite == isFavorite && item.lastWatchedEpisodeId == lastWatchedEpisodeId &&
            item.lastWatchedMillis == lastWatchedMillis && item.watchCount == watchCount
        ) item
        else item.copy(
            id = id, isFavorite = isFavorite, lastWatchedEpisodeId = lastWatchedEpisodeId,
            lastWatchedMillis = lastWatchedMillis, watchCount = watchCount
        )
}
