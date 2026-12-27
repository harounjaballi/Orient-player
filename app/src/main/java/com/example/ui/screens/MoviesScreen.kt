package com.example.ui.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import com.example.ui.theme.SoftText
import com.example.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.local.VodMovieEntity
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGold
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTurquoise
import com.example.ui.viewmodel.Catalog
import com.example.data.remote.MediaDetails
import com.example.data.remote.imageSize
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.example.ui.viewmodel.OrientNavTab

private const val ALL_MOVIES = "Tous"
private const val FAVORITE_MOVIES = "Favoris"
private const val RESUME_MOVIES = "Reprise de lecture"
internal const val WATCHED = "Historique Récent"

@Composable
fun MoviesScreen(
    catalog: Catalog<VodMovieEntity>,
    selectedCategory: String,
    searchQuery: String,
    selectedMovie: VodMovieEntity?,
    isImporting: Boolean,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectMovie: (VodMovieEntity) -> Unit,
    onPlayMovie: (VodMovieEntity, Boolean) -> Unit,
    onToggleFavorite: (VodMovieEntity) -> Unit,
    isDetailOpen: Boolean,
    onOpenDetail: (Boolean) -> Unit,
    loadDetails: suspend (VodMovieEntity) -> MediaDetails?
) {
    val movies = catalog.all
    // La recherche porte sur toute la rubrique ; choisir ensuite un bouquet l'affine.
    val results = searched(movies, searchQuery, ::findMovies)
    val isSearching = results.query.isNotEmpty()
    val list = remember { FocusRequester() }
    val started = remember(catalog) { catalog.recent.filter { it.resumePositionMs > 0L } }
    val categories = remember(catalog, results.query, results.items) {
        if (isSearching) resultCategories(results.items) { it.category }
        else listOf(OrientCategory(RESUME_MOVIES, started.size), OrientCategory(WATCHED, catalog.recent.size)).filter { it.count > 0 } +
            catalog.categoryCounts.map { (name, count) -> OrientCategory(name, count) }
    }
    val category = if (isSearching && categories.none { it.name == selectedCategory }) ALL_MOVIES else selectedCategory
    val shown = remember(catalog, results.query, results.items, category) {
        if (isSearching) {
            if (category == ALL_MOVIES) results.items else results.items.filter { it.category == category }
        } else when (category) {
            ALL_MOVIES -> movies
            FAVORITE_MOVIES -> catalog.favorites
            RESUME_MOVIES -> started
            WATCHED -> catalog.recent
            else -> catalog.category(category)
        }
    }
    val current = remember(movies, selectedMovie?.id) { selectedMovie?.let { selected -> movies.find { it.id == selected.id } } } ?: shown.firstOrNull()
    val details by produceState<MediaDetails?>(null, current?.id) {
        value = null
        // Rien n'est demandé pour un film qu'on ne fait que survoler.
        delay(250)
        value = current?.let { loadDetails(it) }
    }

    if (isDetailOpen && current != null) {
        MovieDetailPage(current, details, onPlayMovie, onToggleFavorite, onClose = { onOpenDetail(false) })
        return
    }

    OrientFrame(
        currentTab = OrientNavTab.MOVIES,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            MenuCommand(onOpenMenu)
            OkCommand(tr("Regarder")) { current?.let { onPlayMovie(it, true) } }
            BackCommand { onSelectTab(OrientNavTab.HOME_HUB) }
            FavoriteCommand(current?.isFavorite == true) { current?.let(onToggleFavorite) }
        }
    ) {
        Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryPanel(
                first = OrientCategory(ALL_MOVIES, if (isSearching) results.items.size else movies.size),
                categories = categories,
                pinned = if (isSearching) null else OrientCategory(FAVORITE_MOVIES, catalog.favorites.size),
                selected = category,
                onSelect = onSelectCategory,
                defaultIcon = Icons.Default.Theaters,
                list = list,
                modifier = Modifier.weight(1f)
            )
        }
        Column(modifier = Modifier.weight(0.425f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionSearchField(searchQuery, results.isDone, tr("Rechercher un film"), list, onSearchChange)
            if (shown.isEmpty()) {
                EmptyCatalog(movies.isNotEmpty(), isImporting, if (isSearching) tr("Aucun résultat pour « %1 »", results.query) else tr("Aucun film ici"), { onSelectTab(OrientNavTab.PLAYLISTS) }, Modifier.weight(1f).fillMaxWidth().focusRequester(list).focusGroup())
            } else {
                PosterGrid(
                    items = shown,
                    idOf = { it.id },
                    toPoster = { it.toPoster() },
                    selectedId = current?.id,
                    listKey = category + results.query,
                    // Un second appui sur le film déjà choisi le lance.
                    onClick = { if (it.id == current?.id) onPlayMovie(it, true) else onSelectMovie(it) },
                    onToggleFavorite = onToggleFavorite,
                    showSelected = !isSearching,
                    modifier = Modifier.weight(1f).fillMaxWidth().focusRequester(list).focusGroup()
                )
            }
        }
        if (current == null) EmptyPanel(tr("Choisissez un film"), Modifier.weight(0.36f))
        else MoviePanel(current, details, onPlayMovie, onToggleFavorite, { onSelectMovie(current); onOpenDetail(true) }, Modifier.weight(0.36f))
    }
}

@Composable
private fun MoviePanel(
    movie: VodMovieEntity,
    details: MediaDetails?,
    onPlayMovie: (VodMovieEntity, Boolean) -> Unit,
    onToggleFavorite: (VodMovieEntity) -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .testTag("movie_detail")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row {
                Artwork(
                    movie.posterUrl.imageSize("w500"), movie.title,
                    Modifier
                        .width(112.dp)
                        .aspectRatio(0.7f)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = movie.title,
                        color = Color.White,
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (movie.rating > 0) Label("★ ${movie.rating}", 14.sp, FontWeight.Bold, OrientGold)
                    if (movie.year > 0) Label("${movie.year}", 13.sp)
                    Label(movie.genre, 13.sp, color = SoftText)
                }
            }
            if (movie.resumePositionMs > 0L && movie.totalDurationMs > 0L) {
                ProgressLine(movie.resumePositionMs.toFloat() / movie.totalDurationMs, Modifier.fillMaxWidth())
            }
            Text(
                text = details?.description.orEmpty().ifEmpty { movie.description }.ifEmpty { tr("Résumé non disponible") },
                color = SoftText,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 4.dp)
        ) {
            val canResume = movie.resumePositionMs > 5_000L
            PillButton(
                label = if (canResume) tr("Reprendre (%1 min)", (movie.resumePositionMs / 60_000L).coerceAtLeast(1L)) else tr("Regarder"),
                icon = Icons.Default.PlayArrow,
                primary = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("play_movie_button")
            ) { onPlayMovie(movie, true) }
            if (canResume) PillButton(tr("Début"), Icons.Default.Replay, primary = false) { onPlayMovie(movie, false) }
            DetailButton(onOpenDetail)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .tvClickable(CircleShape) { onToggleFavorite(movie) }
            ) { FavoriteIcon(movie.isFavorite, 24.dp) }
        }
    }
}

@Composable
fun MoviePosterCard(
    movie: VodMovieEntity,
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
            .testTag("movie_card_${movie.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.7f)
            ) {
                AsyncImage(
                    model = movie.posterUrl,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Top Rating & Favorite
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = OrientMidnightDark.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = OrientGold, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (movie.rating > 0) "${movie.rating}" else "–",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(30.dp)
                            .background(OrientMidnightDark.copy(alpha = 0.75f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (movie.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = tr("Favori"),
                            tint = if (movie.isFavorite) OrientGold else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Resume Progress Bar if partially watched
                if (movie.resumePositionMs > 0L && movie.totalDurationMs > 0L) {
                    val progress = (movie.resumePositionMs.toFloat() / movie.totalDurationMs.toFloat()).coerceIn(0.05f, 0.98f)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = OrientTurquoise,
                        trackColor = Color.Black.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .align(Alignment.BottomCenter)
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = movie.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (movie.year > 0) "${movie.year}" else movie.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTurquoise
                )
            }
        }
    }
}
