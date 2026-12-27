package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.i18n.tr
import com.example.data.local.EpisodeEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.remote.MediaDetails
import com.example.data.remote.imageSize
import com.example.ui.theme.LineBlue
import com.example.ui.theme.NightBlue
import com.example.ui.theme.OrientGold
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.SoftText
import com.example.ui.theme.TileBlue
import com.example.ui.theme.rememberTvFocusScope

private const val PAGE_MIN_HEIGHT = 440f

@Composable
internal fun DetailButton(onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .tvClickable(CircleShape, onClick = onClick)
            .testTag("open_detail")
    ) { Icon(Icons.Default.Info, contentDescription = tr("Voir la fiche"), tint = Color.White, modifier = Modifier.size(24.dp)) }
}

/** Fiche d'un film sur tout l'écran, son image en fond. */
@Composable
internal fun MovieDetailPage(
    movie: VodMovieEntity,
    details: MediaDetails?,
    onPlay: (VodMovieEntity, Boolean) -> Unit,
    onToggleFavorite: (VodMovieEntity) -> Unit,
    onClose: () -> Unit
) = DetailPage(movie.id, movie.title, movie.posterUrl, movie.backdropUrl, posterHeight = 0.88f, details, onClose) { focus ->
    Heading(
        title = movie.title,
        facts = listOfNotNull(
            year(details, movie.year),
            (movie.totalDurationMs / 60_000L).toInt().takeIf { it > 0 }?.let(::duration) ?: details?.durationMinutes?.takeIf { it > 0 }?.let(::duration),
            details?.genre?.ifEmpty { null } ?: movie.genre.ifEmpty { null },
            details?.country?.ifEmpty { null }
        ),
        rating = rating(details, movie.rating),
        description = details?.description.orEmpty().ifEmpty { movie.description }.ifEmpty { tr("Résumé non disponible") },
        descriptionLines = 6
    )
    Credit(tr("Réalisation"), details?.director.orEmpty().ifEmpty { movie.director })
    Credit(tr("Avec"), details?.cast.orEmpty().ifEmpty { movie.cast })
    if (movie.resumePositionMs > 0L && movie.totalDurationMs > 0L) {
        ProgressLine(movie.resumePositionMs.toFloat() / movie.totalDurationMs, Modifier.width(320.dp))
    }
    val canResume = movie.resumePositionMs > 5_000L
    Actions(focus, movie.isFavorite, { onToggleFavorite(movie) }, onClose) {
        PillButton(
            if (canResume) tr("Reprendre (%1 min)", (movie.resumePositionMs / 60_000L).coerceAtLeast(1L)) else tr("Regarder"),
            Icons.Default.PlayArrow, primary = true, modifier = Modifier.testTag("detail_play")
        ) { onPlay(movie, true) }
        if (canResume) PillButton(tr("Depuis le début"), Icons.Default.Replay, primary = false) { onPlay(movie, false) }
    }
}

/** Fiche d'une série : saisons et épisodes, avec la progression de chacun. */
@Composable
internal fun SeriesDetailPage(
    series: SeriesEntity,
    details: MediaDetails?,
    episodes: List<EpisodeEntity>,
    message: String,
    resumeEpisode: EpisodeEntity?,
    onPlayResume: () -> Unit,
    onPlayEpisode: (EpisodeEntity) -> Unit,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit
) = DetailPage(series.id, series.title, series.posterUrl, series.backdropUrl, posterHeight = 0.55f, details, onClose) { focus ->
    val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct().sorted() }
    var chosenSeason by remember(series.id) { mutableStateOf<Int?>(null) }
    val season = chosenSeason ?: resumeEpisode?.seasonNumber
    val shown = remember(episodes, season) { episodes.filter { it.seasonNumber == season } }
    val list = rememberLazyListState()
    LaunchedEffect(season, resumeEpisode?.id) {
        list.scrollToItem(shown.indexOfFirst { it.id == resumeEpisode?.id }.coerceAtLeast(0))
    }

    Heading(
        title = series.title,
        facts = listOfNotNull(
            year(details, series.year),
            seasons.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 saison") else tr("%1 saisons", it) },
            details?.genre?.ifEmpty { null } ?: series.genre.ifEmpty { null }
        ),
        rating = rating(details, series.rating),
        description = details?.description.orEmpty().ifEmpty { series.description },
        descriptionLines = 3
    )
    Credit(tr("Avec"), details?.cast.orEmpty())
    Actions(focus, series.isFavorite, onToggleFavorite, onClose) {
        if (resumeEpisode != null) {
            val action = if (resumeEpisode.resumePositionMs > 0L) tr("Reprendre") else tr("Regarder")
            PillButton(
                "$action S${resumeEpisode.seasonNumber} E${resumeEpisode.episodeNumber}", Icons.Default.PlayArrow, primary = true,
                modifier = Modifier.testTag("detail_play"), onClick = onPlayResume
            )
        }
    }
    if (episodes.isEmpty()) Label(message.ifEmpty { tr("Aucun épisode disponible") }, 13.sp, color = SoftText)
    if (seasons.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        seasons.forEach { number ->
            PillButton(tr("Saison %1", number), null, primary = number == season) { chosenSeason = number }
        }
    }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        items(shown, key = { it.id }) { episode ->
            EpisodeCard(episode, series.posterUrl, isCurrent = episode.id == resumeEpisode?.id) { onPlayEpisode(episode) }
        }
    }
}

@Composable
private fun EpisodeCard(episode: EpisodeEntity, posterUrl: String, isCurrent: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .width(176.dp)
            .clip(shape)
            .background(if (isCurrent) SelectedBlue else TileBlue)
            .border(1.dp, LineBlue.copy(alpha = 0.6f), shape)
            .tvClickable(shape, onClick = onClick)
            .testTag("detail_episode_s${episode.seasonNumber}e${episode.episodeNumber}")
    ) {
        Box {
            Artwork(
                episode.thumbnailUrl.ifEmpty { posterUrl }.imageSize("w342"), "${episode.episodeNumber}",
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
            if (episode.resumePositionMs > 0L && episode.totalDurationMs > 0L) {
                ProgressLine(episode.resumePositionMs.toFloat() / episode.totalDurationMs, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            }
        }
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
            Label("${episode.episodeNumber}. ${episode.title}", 12.sp, FontWeight.Bold)
            Label(
                when {
                    episode.resumePositionMs > 0L -> tr("Commencé")
                    episode.totalDurationMs > 0L -> tr("Vu")
                    episode.durationMinutes > 0 -> tr("%1 min", episode.durationMinutes)
                    else -> " "
                }, 11.sp, color = SoftText
            )
        }
    }
}

@Composable
private fun DetailPage(
    id: Long,
    title: String,
    posterUrl: String,
    knownBackdrop: String,
    posterHeight: Float,
    details: MediaDetails?,
    onClose: () -> Unit,
    content: @Composable (focus: Modifier) -> Unit
) {
    BackHandler(onBack = onClose)
    val tvFocus = rememberTvFocusScope("detail$id")
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(NightBlue).then(tvFocus.root).testTag("detail_page")) {
        val scale = (maxHeight.value / PAGE_MIN_HEIGHT).coerceIn(0.7f, 1f)
        val backdrop = details?.backdropUrl.orEmpty().ifEmpty { knownBackdrop.takeIf { it != posterUrl }.orEmpty() }
        Backdrop(backdrop, posterUrl, title, posterHeight)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 20.dp)
            ) { content(tvFocus.target) }
        }
    }
}

/** Image large si le fournisseur en a une, sinon l'affiche entière à droite. Le côté du texte est assombri. */
@Composable
private fun Backdrop(url: String, posterUrl: String, title: String, posterHeight: Float) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier = Modifier.fillMaxSize()) {
        if (url.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.72f).align(Alignment.TopEnd)) {
                AsyncImage(
                    // Pleine qualité de couleur : en version allégée, les dégradés sombres montrent des bandes.
                    model = ImageRequest.Builder(LocalContext.current).data(url.imageSize("w1280")).allowRgb565(false).crossfade(true).build(),
                    contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().testTag("detail_backdrop")
                )
                val fade = arrayOf(0f to NightBlue, 0.45f to NightBlue.copy(alpha = 0.45f), 1f to Color.Transparent)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(colorStops = if (isRtl) fade.map { 1f - it.first to it.second }.reversed().toTypedArray() else fade)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to NightBlue)))
            }
        } else {
            Artwork(
                posterUrl.imageSize("w780"), title,
                Modifier.align(Alignment.TopEnd).padding(28.dp).fillMaxHeight(posterHeight).aspectRatio(0.7f).clip(RoundedCornerShape(14.dp))
            )
        }
    }
}

@Composable
private fun Heading(title: String, facts: List<String>, rating: Double, description: String, descriptionLines: Int) {
    Text(
        title, color = Color.White, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold,
        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.62f)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(0.62f)) {
        if (rating > 0) Label("★ $rating", 14.sp, FontWeight.Bold, OrientGold)
        Label(facts.joinToString("  •  "), 14.sp, FontWeight.Medium)
    }
    if (description.isNotEmpty()) Text(
        description, color = SoftText, fontSize = 14.sp, lineHeight = 20.sp,
        maxLines = descriptionLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.56f)
    )
}

@Composable
private fun Credit(label: String, names: String) {
    if (names.isEmpty()) return
    Row(modifier = Modifier.fillMaxWidth(0.56f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(label, 12.sp, color = SoftText)
        Label(names, 12.sp, FontWeight.Medium)
    }
}

@Composable
private fun Actions(focus: Modifier, isFavorite: Boolean, onToggleFavorite: () -> Unit, onClose: () -> Unit, play: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = focus.padding(vertical = 4.dp)) {
        play()
        PillButton(
            if (isFavorite) tr("Retirer des favoris") else tr("Ajouter aux favoris"),
            if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder, primary = false,
            modifier = Modifier.testTag("detail_favorite"), onClick = onToggleFavorite
        )
        PillButton(tr("Retour"), Icons.AutoMirrored.Filled.ArrowBack, primary = false, modifier = Modifier.testTag("detail_back"), onClick = onClose)
    }
}

private fun year(details: MediaDetails?, known: Int): String? = (details?.year?.takeIf { it > 0 } ?: known).takeIf { it > 0 }?.toString()

private fun rating(details: MediaDetails?, known: Double): Double = if (known > 0) known else details?.rating ?: 0.0

private fun duration(minutes: Int): String = if (minutes < 60) tr("%1 min", minutes) else "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
