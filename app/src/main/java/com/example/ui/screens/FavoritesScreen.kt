package com.example.ui.screens

import com.example.ui.theme.VioletLight
import com.example.core.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.LiveChannelEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.ui.viewmodel.OrientNavTab

private const val CHANNELS = "Chaînes"
private const val MOVIES = "Films"
private const val SERIES = "Séries"
private const val IN_PROGRESS = "À reprendre"

@Composable
fun FavoritesScreen(
    channels: List<LiveChannelEntity>,
    movies: List<VodMovieEntity>,
    seriesList: List<SeriesEntity>,
    selectedSection: String?,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSelectSection: (String) -> Unit,
    onPlayChannel: (LiveChannelEntity) -> Unit,
    onOpenMovie: (VodMovieEntity) -> Unit,
    onOpenSeries: (SeriesEntity) -> Unit,
    onToggleChannelFav: (LiveChannelEntity) -> Unit,
    onToggleMovieFav: (VodMovieEntity) -> Unit,
    onToggleSeriesFav: (SeriesEntity) -> Unit
) {
    val favChannels = remember(channels) { channels.filter { it.isFavorite } }
    val favMovies = remember(movies) { movies.filter { it.isFavorite } }
    val favSeries = remember(seriesList) { seriesList.filter { it.isFavorite } }
    val inProgress = remember(movies) { movies.filter { it.resumePositionMs > 0L }.sortedByDescending { it.lastWatchedMillis } }

    val sections = listOf(
        OrientCategory(CHANNELS, favChannels.size, Icons.Default.LiveTv to Color(0xFF7FB2FF)),
        OrientCategory(MOVIES, favMovies.size, Icons.Default.Theaters to Color(0xFFC9D4FF)),
        OrientCategory(SERIES, favSeries.size, Icons.Default.VideoLibrary to VioletLight),
        OrientCategory(IN_PROGRESS, inProgress.size, Icons.Default.History to Color(0xFF26C6FF))
    )
    // Au départ, la première rubrique qui contient quelque chose.
    val section = selectedSection ?: (sections.find { it.count > 0 } ?: sections.first()).name

    OrientFrame(
        currentTab = OrientNavTab.FAVORITES,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            MenuCommand(onOpenMenu)
            BackCommand { onSelectTab(OrientNavTab.HOME_HUB) }
        }
    ) { showPromo ->
        Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryPanel(
                first = null,
                categories = sections,
                pinned = null,
                selected = section,
                onSelect = onSelectSection,
                modifier = Modifier.weight(1f)
            )
            if (showPromo) PromoCard()
        }
        val area = Modifier.weight(0.785f)
        when (section) {
            CHANNELS -> if (favChannels.isEmpty()) {
                EmptyPanel(tr("Aucune chaîne favorite. Touchez l'étoile d'une chaîne pour l'ajouter ici."), area)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(300.dp),
                    modifier = area
                        .fillMaxHeight()
                        .panel()
                        .testTag("favorite_channels")
                ) {
                    items(favChannels, key = { it.id }) { channel ->
                        ChannelRow(channel, selected = false, locked = false, { onPlayChannel(channel) }, { onToggleChannelFav(channel) })
                    }
                }
            }

            SERIES -> FavoritePosters(favSeries, section, area, tr("Aucune série favorite. Touchez l'étoile d'une série pour l'ajouter ici."),
                { it.toPoster() }, { it.id }, onOpenSeries, onToggleSeriesFav)

            MOVIES -> FavoritePosters(favMovies, section, area, tr("Aucun film favori. Touchez l'étoile d'un film pour l'ajouter ici."),
                { it.toPoster() }, { it.id }, onOpenMovie, onToggleMovieFav)

            else -> FavoritePosters(inProgress, section, area, tr("Aucun film en cours de lecture."),
                { it.toPoster() }, { it.id }, onOpenMovie, onToggleMovieFav)
        }
    }
}

@Composable
private fun <T> FavoritePosters(
    items: List<T>,
    section: String,
    modifier: Modifier,
    emptyMessage: String,
    toPoster: (T) -> PosterItem,
    idOf: (T) -> Long,
    onOpen: (T) -> Unit,
    onToggleFavorite: (T) -> Unit
) {
    if (items.isEmpty()) {
        EmptyPanel(emptyMessage, modifier)
        return
    }
    PosterGrid(
        posters = remember(items) { items.map(toPoster) },
        selectedId = null,
        listKey = section,
        onClick = { id -> items.find { idOf(it) == id }?.let(onOpen) },
        onToggleFavorite = { id -> items.find { idOf(it) == id }?.let(onToggleFavorite) },
        modifier = modifier
    )
}
