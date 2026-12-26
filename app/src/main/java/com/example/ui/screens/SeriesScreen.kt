package com.example.ui.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.example.ui.theme.VioletLight
import com.example.ui.theme.TileBlue
import com.example.ui.theme.SoftText
import com.example.ui.theme.SelectedBlue
import com.example.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.EpisodeEntity
import com.example.data.local.SeriesEntity
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientGold
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTurquoise
import com.example.ui.viewmodel.Catalog
import com.example.data.remote.MediaDetails
import com.example.data.remote.imageSize
import com.example.ui.viewmodel.OrientNavTab

private const val ALL_SERIES = "Toutes"
private const val FAVORITE_SERIES = "Favoris"

@Composable
fun SeriesScreen(
    catalog: Catalog<SeriesEntity>,
    episodes: List<EpisodeEntity>,
    episodesMessage: String,
    selectedCategory: String,
    searchQuery: String,
    selectedSeries: SeriesEntity?,
    isImporting: Boolean,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectSeries: (SeriesEntity) -> Unit,
    onPlayEpisode: (SeriesEntity, EpisodeEntity, Boolean) -> Unit,
    onToggleFavorite: (SeriesEntity) -> Unit,
    details: MediaDetails?,
    isDetailOpen: Boolean,
    onOpenDetail: (Boolean) -> Unit
) {
    val seriesList = catalog.all
    // La recherche porte sur toute la rubrique ; choisir ensuite un bouquet l'affine.
    val results = searched(seriesList, searchQuery, ::findSeries)
    val isSearching = results.query.isNotEmpty()
    val list = remember { FocusRequester() }
    val categories = remember(catalog, results.query, results.items) {
        if (isSearching) resultCategories(results.items) { it.category }
        else listOf(OrientCategory(WATCHED, catalog.recent.size)).filter { it.count > 0 } +
            catalog.categoryCounts.map { (name, count) -> OrientCategory(name, count) }
    }
    val category = if (isSearching && categories.none { it.name == selectedCategory }) ALL_SERIES else selectedCategory
    val shown = remember(catalog, results.query, results.items, category) {
        if (isSearching) {
            if (category == ALL_SERIES) results.items else results.items.filter { it.category == category }
        } else when (category) {
            ALL_SERIES -> seriesList
            FAVORITE_SERIES -> catalog.favorites
            WATCHED -> catalog.recent
            else -> catalog.category(category)
        }
    }
    val current = remember(seriesList, selectedSeries?.id) { selectedSeries?.let { selected -> seriesList.find { it.id == selected.id } } }
    val first = shown.firstOrNull()
    LaunchedEffect(current == null, first?.id) {
        if (current == null) first?.let(onSelectSeries)
    }
    val resumeEpisode = remember(episodes, current?.lastWatchedEpisodeId) {
        episodes.find { it.id == current?.lastWatchedEpisodeId } ?: episodes.find { it.resumePositionMs > 0L } ?: episodes.firstOrNull()
    }
    val playResume = { if (current != null && resumeEpisode != null) onPlayEpisode(current, resumeEpisode, true) }

    if (isDetailOpen && current != null) {
        SeriesDetailPage(
            current, details, episodes, episodesMessage, resumeEpisode, onPlayResume = playResume,
            onPlayEpisode = { onPlayEpisode(current, it, true) }, onToggleFavorite = { onToggleFavorite(current) }, onClose = { onOpenDetail(false) }
        )
        return
    }

    OrientFrame(
        currentTab = OrientNavTab.SERIES,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            MenuCommand(onOpenMenu)
            OkCommand(tr("Regarder"), playResume)
            BackCommand { onSelectTab(OrientNavTab.HOME_HUB) }
            FavoriteCommand(current?.isFavorite == true) { current?.let(onToggleFavorite) }
        }
    ) {
        Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryPanel(
                first = OrientCategory(ALL_SERIES, if (isSearching) results.items.size else seriesList.size),
                categories = categories,
                pinned = if (isSearching) null else OrientCategory(FAVORITE_SERIES, catalog.favorites.size),
                selected = category,
                onSelect = onSelectCategory,
                defaultIcon = Icons.Default.VideoLibrary,
                list = list,
                modifier = Modifier.weight(1f)
            )
        }
        Column(modifier = Modifier.weight(0.425f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionSearchField(searchQuery, results.isDone, tr("Rechercher une série"), list, onSearchChange)
            if (shown.isEmpty()) {
                EmptyCatalog(seriesList.isNotEmpty(), isImporting, if (isSearching) tr("Aucun résultat pour « %1 »", results.query) else tr("Aucune série ici"), { onSelectTab(OrientNavTab.PLAYLISTS) }, Modifier.weight(1f).fillMaxWidth().focusRequester(list).focusGroup())
            } else {
                PosterGrid(
                    items = shown,
                    idOf = { it.id },
                    toPoster = { it.toPoster() },
                    selectedId = current?.id,
                    listKey = category + results.query,
                    // Un second appui sur la série déjà choisie reprend la lecture.
                    onClick = { if (it.id == current?.id) playResume() else onSelectSeries(it) },
                    onToggleFavorite = onToggleFavorite,
                    showSelected = !isSearching,
                    modifier = Modifier.weight(1f).fillMaxWidth().focusRequester(list).focusGroup()
                )
            }
        }
        if (current == null) EmptyPanel(tr("Choisissez une série"), Modifier.weight(0.36f))
        else SeriesPanel(
            series = current,
            episodes = episodes,
            message = episodesMessage,
            resumeEpisode = resumeEpisode,
            onPlayResume = playResume,
            onPlayEpisode = { onPlayEpisode(current, it, true) },
            onToggleFavorite = { onToggleFavorite(current) },
            onOpenDetail = { onOpenDetail(true) },
            modifier = Modifier.weight(0.36f)
        )
    }
}

@Composable
private fun SeriesPanel(
    series: SeriesEntity,
    episodes: List<EpisodeEntity>,
    message: String,
    resumeEpisode: EpisodeEntity?,
    onPlayResume: () -> Unit,
    onPlayEpisode: (EpisodeEntity) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct().sorted() }
    var chosenSeason by remember(series.id) { mutableStateOf<Int?>(null) }
    val season = chosenSeason ?: resumeEpisode?.seasonNumber
    val seasonEpisodes = remember(episodes, season) { episodes.filter { it.seasonNumber == season } }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .testTag("series_detail")
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Artwork(
                series.posterUrl.imageSize("w500"), series.title,
                Modifier
                    .width(72.dp)
                    .aspectRatio(0.7f)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Label(series.title, 17.sp, FontWeight.Bold)
                val details = listOfNotNull(
                    series.rating.takeIf { it > 0 }?.let { "★ $it" },
                    series.year.takeIf { it > 0 }?.toString(),
                    series.genre.ifEmpty { null }
                )
                Label(details.joinToString(" • "), 12.sp, color = OrientGold)
                Text(
                    text = series.description,
                    color = SoftText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (seasons.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
            ) {
                seasons.forEach { number ->
                    PillButton(tr("Saison %1", number), null, primary = number == season, modifier = Modifier.testTag("season_tab_$number")) {
                        chosenSeason = number
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (episodes.isEmpty()) item { Label(message.ifEmpty { tr("Aucun épisode disponible") }, 13.sp, color = SoftText) }
            items(seasonEpisodes, key = { it.id }) { episode ->
                EpisodeRow(episode, isCurrent = episode.id == resumeEpisode?.id) { onPlayEpisode(episode) }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
        ) {
            if (resumeEpisode != null) {
                val action = if (resumeEpisode.resumePositionMs > 0L) tr("Reprendre") else tr("Regarder")
                PillButton(
                    label = "$action S${resumeEpisode.seasonNumber} E${resumeEpisode.episodeNumber}",
                    icon = Icons.Default.PlayArrow,
                    primary = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("resume_series_button"),
                    onClick = onPlayResume
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            DetailButton(onOpenDetail)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .tvClickable(CircleShape, onClick = onToggleFavorite)
            ) { FavoriteIcon(series.isFavorite, 24.dp) }
        }
    }
}

@Composable
private fun EpisodeRow(episode: EpisodeEntity, isCurrent: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isCurrent) SelectedBlue else TileBlue)
            .tvClickable(shape, onClick = onClick)
            .testTag("episode_card_s${episode.seasonNumber}e${episode.episodeNumber}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Label("${episode.episodeNumber}", 13.sp, FontWeight.Bold, VioletLight, Modifier.width(28.dp))
            Label(episode.title, 13.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
            if (episode.durationMinutes > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Label(tr("%1 min", episode.durationMinutes), 11.sp, color = SoftText)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = SoftText, modifier = Modifier.size(18.dp))
        }
        if (episode.resumePositionMs > 0L && episode.totalDurationMs > 0L) {
            ProgressLine(episode.resumePositionMs.toFloat() / episode.totalDurationMs, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun SeriesPosterCard(
    series: SeriesEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("series_card_${series.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
            ) {
                AsyncImage(
                    model = series.posterUrl,
                    contentDescription = series.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (series.seasonsCount == 0) Spacer(modifier = Modifier.width(1.dp)) else Surface(
                        color = OrientElectricBlue,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (series.seasonsCount == 1) tr("1 saison") else tr("%1 saisons", series.seasonsCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(30.dp)
                            .background(OrientMidnightDark.copy(alpha = 0.75f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (series.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = tr("Favori"),
                            tint = if (series.isFavorite) OrientGold else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = series.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (series.rating > 0) "★ ${series.rating} • ${series.genre}" else series.genre,
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTurquoise,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
