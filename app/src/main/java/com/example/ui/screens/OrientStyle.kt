package com.example.ui.screens

import com.example.ui.theme.FocusedRow
import com.example.ui.theme.staysInList
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.example.ui.theme.TvFocusIndication
import com.example.ui.theme.rememberTvFocusScope
import com.example.ui.theme.WavePink
import com.example.ui.theme.WaveBlue
import com.example.ui.theme.VioletLight
import com.example.data.remote.imageSize
import com.example.ui.theme.Violet
import com.example.ui.theme.TileBlue
import com.example.ui.theme.StarBlue
import com.example.ui.theme.SoftText
import com.example.ui.theme.SelectedBorder
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.PanelBlue
import com.example.ui.theme.OrientColors
import com.example.ui.theme.NightMid
import com.example.ui.theme.NightBlue
import com.example.ui.theme.LineBlue
import com.example.ui.theme.FolderBlue
import com.example.ui.theme.BrandViolet
import com.example.ui.theme.Blue
import com.example.ui.theme.BadgeBorder
import com.example.ui.theme.ArtStart
import com.example.ui.theme.ArtEnd
import com.example.core.i18n.AppText
import com.example.core.i18n.tr
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.SeriesEntity
import com.example.data.local.VodMovieEntity
import com.example.data.remote.IptvProtocolService
import com.example.ui.theme.BrandFontFamily
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientGold
import com.example.ui.viewmodel.OrientNavTab
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** Hauteur minimale prévue par la maquette : en dessous (téléphone), tout l'écran est réduit en proportion. */
private const val DESIGN_MIN_HEIGHT = 440f

internal val ActiveBrush: Brush get() = OrientColors.palette.activeBrush
internal val ActiveBorder: Brush get() = OrientColors.palette.activeBorder
internal val PanelBrush: Brush get() = OrientColors.palette.panelBrush
internal val PanelShape = RoundedCornerShape(12.dp)

/**
 * Cadre commun aux écrans TV, Films, Séries, Radios et Favoris : fond, barre du haut et barre de commandes.
 */
@Composable
internal fun OrientFrame(
    currentTab: OrientNavTab,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    commands: @Composable RowScope.() -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val tvFocus = rememberTvFocusScope(currentTab)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawWaves() }
            .testTag("screen_${currentTab.name}")
            .then(tvFocus.root)
    ) {
        val density = LocalDensity.current
        val scale = (maxHeight.value / DESIGN_MIN_HEIGHT).coerceIn(0.7f, 1f)

        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OrientHeader(currentTab, tabTitle, onSelectTab)
                Row(modifier = Modifier.weight(1f).then(tvFocus.target), horizontalArrangement = Arrangement.spacedBy(12.dp)) { content() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .panel()
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    content = commands
                )
            }
        }
    }
}

// --- BARRE DU HAUT ---

@Composable
private fun OrientHeader(currentTab: OrientNavTab, tabTitle: (OrientNavTab) -> String, onSelectTab: (OrientNavTab) -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            online = isOnline(context)
            delay(10_000)
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .tvClickable(RoundedCornerShape(10.dp)) { onSelectTab(OrientNavTab.HOME_HUB) }
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .testTag("subscreen_back_home_btn")
        ) {
            Image(
                painter = painterResource(R.drawable.ic_orient_brand_logo),
                contentDescription = tabTitle(OrientNavTab.HOME_HUB),
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            BrandName(21.sp)
        }

        Spacer(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(PanelBlue.copy(alpha = 0.75f))
                .border(1.dp, LineBlue.copy(alpha = 0.6f), CircleShape)
        ) {
            val tabs = buildList {
                add(OrientNavTab.LIVE_TV to Icons.Default.LiveTv)
                add(OrientNavTab.GUIDE to Icons.Default.CalendarMonth)
                add(OrientNavTab.MOVIES to Icons.Default.Theaters)
                add(OrientNavTab.SERIES to Icons.Default.Movie)
                // Radios s'ouvre depuis l'accueil ou le menu : l'onglet n'apparaît que sur son écran.
                if (currentTab == OrientNavTab.RADIOS) add(OrientNavTab.RADIOS to Icons.Default.Radio)
                add(OrientNavTab.FAVORITES to Icons.Default.Favorite)
            }
            tabs.forEach { (tab, icon) ->
                NavItem(icon, tabTitle(tab), selected = tab == currentTab, space = if (tabs.size > 5) 10.dp else 15.dp) { onSelectTab(tab) }
            }
        }
        Spacer(modifier = Modifier.weight(1f))

        RoundIcon(Icons.Default.Search, tabTitle(OrientNavTab.SEARCH)) { onSelectTab(OrientNavTab.SEARCH) }
        Spacer(modifier = Modifier.width(10.dp))
        RoundIcon(Icons.Default.Settings, tabTitle(OrientNavTab.SETTINGS)) { onSelectTab(OrientNavTab.SETTINGS) }
        Spacer(modifier = Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), 15.sp, FontWeight.Bold)
            Label(SimpleDateFormat("EEE d MMM", AppText.locale).format(now).replaceFirstChar { it.uppercase() }, 9.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = if (online) Icons.Default.Wifi else Icons.Default.WifiOff,
            contentDescription = if (online) tr("Connecté à Internet") else tr("Pas de connexion Internet"),
            tint = if (online) Color(0xFF7FB2FF) else OrientCoralRed,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    @Suppress("DEPRECATION")
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return manager.activeNetworkInfo?.isConnected == true
    return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

@Composable
internal fun BrandName(size: TextUnit, playerBrush: Brush = SolidColor(BrandViolet)) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White)) { append("Orient ") }
            withStyle(SpanStyle(brush = playerBrush)) { append("Player") }
        },
        fontFamily = BrandFontFamily,
        fontSize = size,
        lineHeight = size * 1.2f,
        fontWeight = FontWeight.Bold,
        maxLines = 1
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean = false, space: Dp = 15.dp, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(
                if (selected) Modifier
                    .clip(CircleShape)
                    .background(ActiveBrush)
                    .border(1.5.dp, ActiveBorder, CircleShape)
                else Modifier
            )
            .tvClickable(CircleShape, onClick = onClick)
            .padding(horizontal = space, vertical = 9.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.White else SoftText, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Label(label, 13.sp, FontWeight.Medium)
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(PanelBlue)
            .border(1.dp, LineBlue, CircleShape)
            .tvClickable(CircleShape, onClick = onClick)
    ) { Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

// --- CATÉGORIES ---

internal data class OrientCategory(val name: String, val count: Int, val icon: Pair<ImageVector, Color>? = null)

/** [first] et [pinned] restent toujours visibles, même avec des centaines de catégories entre les deux. */
@Composable
internal fun CategoryPanel(
    first: OrientCategory?,
    categories: List<OrientCategory>,
    pinned: OrientCategory?,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    defaultIcon: ImageVector = Icons.Default.Folder,
    /** Liste à droite. La première ligne est à la hauteur du champ de recherche : la flèche droite irait dans ce champ. */
    list: FocusRequester? = null,
    /** Haut et bas s'arrêtent aux deux bouts, au lieu de passer dans la liste des chaînes. */
    isClosed: Boolean = false
) {
    val focusedRow = remember { FocusedRow() }
    val lastRow = categories.size + 1
    Column(
        modifier = modifier
            .then(if (isClosed) Modifier.staysInList(focusedRow, if (pinned != null) lastRow else lastRow - 1) else Modifier)
            .fillMaxWidth()
            .panel()
    ) {
        if (first != null) {
            val toList = if (list == null) Modifier else Modifier.focusProperties { right = list }
            CategoryRow(first, selected == first.name, defaultIcon, toList.then(focusedRow.row(0))) { onSelect(first.name) }
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(categories) { index, category ->
                CategoryRow(category, selected == category.name, defaultIcon, focusedRow.row(index + 1)) { onSelect(category.name) }
            }
        }
        if (pinned != null) CategoryRow(pinned, selected == pinned.name, defaultIcon, focusedRow.row(lastRow)) { onSelect(pinned.name) }
    }
}

@Composable
private fun CategoryRow(category: OrientCategory, selected: Boolean, defaultIcon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val (icon, tint) = remember(category.name, OrientColors.palette) { category.icon ?: categoryIcon(category.name, defaultIcon) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier
                    .clip(PanelShape)
                    .background(ActiveBrush)
                    .border(1.5.dp, ActiveBorder, PanelShape)
                else Modifier
            )
            .tvClickable(PanelShape, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp)
            .testTag("category_${category.name}")
    ) {
        Icon(icon, contentDescription = null, tint = if (selected && tint != FolderYellow) Color.White else tint, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.width(11.dp))
        Label(tr(category.name), 12.sp, if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(5.dp))
        Label("(${category.count})", 12.sp, color = if (selected) Color.White else SoftText)
        if (selected) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Dossier d'un bouquet, jaune même quand il est choisi. */
private val FolderYellow = Color(0xFFFFD23F)

private fun categoryIcon(category: String, defaultIcon: ImageVector): Pair<ImageVector, Color> {
    val name = category.lowercase()
    fun has(vararg words: String) = words.any { it in name }
    return when {
        category == "Toutes" || category == "Tous" -> Icons.Default.GridView to Color.White
        category == "Favoris" -> Icons.Default.Star to OrientGold
        category == "Historique Récent" || category == "Reprise de lecture" -> Icons.Default.History to Color(0xFF7FB2FF)
        IptvProtocolService.isAdultLabel(category) -> Icons.Default.Lock to OrientCoralRed
        has("bein", "sport", "foot", "رياض") -> Icons.Default.SportsSoccer to Color(0xFFE4EAFF)
        has("news", "info", "actu", "أخبار", "اخبار") -> Icons.Default.Newspaper to Color(0xFFC9D4FF)
        has("cin", "film", "movie", "vod", "أفلام", "افلام") -> Icons.Default.Theaters to Color(0xFFC9D4FF)
        has("kid", "enfant", "jeunesse", "cartoon", "أطفال", "اطفال") -> Icons.Default.ChildCare to OrientGold
        has("doc", "وثائق") -> Icons.Default.Tv to Color(0xFF26C6FF)
        has("musi", "radio", "موسيق") -> Icons.Default.MusicNote to VioletLight
        has("seri", "séri", "مسلسل") -> Icons.Default.VideoLibrary to Color(0xFFC9D4FF)
        has("world", "monde", "inter") -> Icons.Default.Public to VioletLight
        defaultIcon == Icons.Default.Folder -> defaultIcon to FolderYellow
        else -> defaultIcon to FolderBlue
    }
}

@Composable
internal fun FavoriteIcon(isFavorite: Boolean, size: Dp) {
    Icon(
        imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
        contentDescription = if (isFavorite) tr("Retirer des favoris") else tr("Ajouter aux favoris"),
        tint = if (isFavorite) OrientGold else StarBlue,
        modifier = Modifier.size(size)
    )
}

@Composable
internal fun Command(label: String, onClick: () -> Unit, badge: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .tvClickable(CircleShape, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        badge()
        Spacer(modifier = Modifier.width(7.dp))
        Label(label, 12.sp)
    }
}

@Composable
internal fun CommandBadge(brush: Brush = OrientColors.palette.badgeBrush, content: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(brush)
            .border(1.dp, BadgeBorder, CircleShape)
            .padding(horizontal = 6.dp),
        content = content
    )
}

@Composable
internal fun MenuCommand(onClick: () -> Unit) = Command(tr("Menu"), onClick) {
    CommandBadge { Icon(Icons.Default.Menu, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
}

@Composable
internal fun OkCommand(label: String, onClick: () -> Unit) = Command(label, onClick) {
    CommandBadge(ActiveBrush) { Label("OK", 10.sp, FontWeight.Bold) }
}

@Composable
internal fun BackCommand(onClick: () -> Unit) = Command(tr("Retour"), onClick) {
    CommandBadge { Icon(Icons.AutoMirrored.Filled.Undo, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
}

@Composable
internal fun FavoriteCommand(isFavorite: Boolean, onClick: () -> Unit) =
    Command(if (isFavorite) tr("Retirer des favoris") else tr("Ajouter aux favoris"), onClick) { FavoriteIcon(isFavorite, 22.dp) }

// --- AFFICHES ET FICHES ---

internal data class PosterItem(
    val id: Long,
    val title: String,
    val posterUrl: String,
    val badge: String,
    val isFavorite: Boolean,
    val progress: Float = 0f
)

internal fun VodMovieEntity.toPoster() = PosterItem(
    id = id,
    title = title,
    posterUrl = posterUrl,
    badge = if (rating > 0) "★ $rating" else if (year > 0) "$year" else "",
    isFavorite = isFavorite,
    progress = if (resumePositionMs > 0L && totalDurationMs > 0L) resumePositionMs.toFloat() / totalDurationMs else 0f
)

internal fun SeriesEntity.toPoster() = PosterItem(
    id = id,
    title = title,
    posterUrl = posterUrl,
    badge = if (rating > 0) "★ $rating" else if (seasonsCount > 1) tr("%1 saisons", seasonsCount) else "",
    isFavorite = isFavorite
)

@Composable
internal fun <T> PosterGrid(
    items: List<T>,
    idOf: (T) -> Long,
    toPoster: (T) -> PosterItem,
    selectedId: Long?,
    listKey: String,
    onClick: (T) -> Unit,
    onToggleFavorite: (T) -> Unit,
    modifier: Modifier = Modifier,
    showSelected: Boolean = true
) {
    val gridState = remember(listKey) { LazyGridState() }
    LaunchedEffect(selectedId, gridState) {
        val index = if (selectedId == null || !showSelected) -1 else items.indexOfFirst { idOf(it) == selectedId }
        if (index >= 0 && gridState.layoutInfo.visibleItemsInfo.none { it.index == index }) gridState.scrollToItem(index)
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        contentPadding = PaddingValues(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .testTag("poster_grid")
    ) {
        items(items, key = idOf) { item ->
            PosterCard(toPoster(item), idOf(item) == selectedId, { onClick(item) }, { onToggleFavorite(item) })
        }
    }
}

@Composable
private fun PosterCard(poster: PosterItem, selected: Boolean, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) SelectedBlue else TileBlue)
            .border(if (selected) 2.dp else 1.dp, if (selected) SelectedBorder else LineBlue.copy(alpha = 0.6f), shape)
            .tvClickable(shape, onClick = onClick)
            .testTag("poster_${poster.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
        ) {
            Artwork(poster.posterUrl.imageSize("w342"), poster.title, Modifier.fillMaxSize())
            if (poster.badge.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(NightBlue.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) { Label(poster.badge, 10.sp, FontWeight.Bold) }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(NightBlue.copy(alpha = 0.65f))
                    .tvClickable(CircleShape, onClick = onToggleFavorite)
            ) { FavoriteIcon(poster.isFavorite, 17.dp) }
            if (poster.progress > 0f) {
                ProgressLine(
                    poster.progress,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }
        }
        Label(poster.title, 10.sp, FontWeight.Medium, modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp))
    }
}

/** Image distante ; le titre s'affiche à sa place tant qu'elle n'est pas chargée ou si elle manque. */
@Composable
internal fun Artwork(url: String, title: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(Brush.verticalGradient(listOf(ArtStart, ArtEnd)))
    ) {
        if (!loaded) {
            Text(
                text = title,
                color = SoftText,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(6.dp)
            )
        }
        if (url.isNotEmpty()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = contentScale,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(5.dp)
            .clip(CircleShape)
            .background(LineBlue)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                .fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Violet, VioletLight)))
        )
    }
}

@Composable
internal fun PillButton(label: String, icon: ImageVector?, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(if (primary) ActiveBrush else Brush.linearGradient(listOf(PanelBlue, PanelBlue)))
            .border(1.dp, if (primary) ActiveBorder else Brush.linearGradient(listOf(LineBlue, LineBlue)), CircleShape)
            .tvClickable(CircleShape, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Label(label, 13.sp, FontWeight.Bold)
    }
}

/** Panneau affiché quand une liste est vide. */
@Composable
internal fun EmptyPanel(
    message: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    onAddPlaylist: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (loading) CircularProgressIndicator(color = VioletLight, modifier = Modifier.size(32.dp))
        Text(message, color = SoftText, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (onAddPlaylist != null) PillButton(tr("Ajouter une playlist"), null, primary = true, onClick = onAddPlaylist)
    }
}

/** Message et bouton adaptés à une liste vide : import en cours, aucune playlist, ou catégorie vide. */
@Composable
internal fun EmptyCatalog(hasContent: Boolean, isImporting: Boolean, emptyMessage: String, onAddPlaylist: () -> Unit, modifier: Modifier) {
    when {
        hasContent -> EmptyPanel(emptyMessage, modifier)
        isImporting -> EmptyPanel(tr("Téléchargement en cours…"), modifier, loading = true)
        else -> EmptyPanel(tr("Aucun contenu. Ajoutez une playlist ou actualisez la vôtre."), modifier, onAddPlaylist = onAddPlaylist)
    }
}

// --- OUTILS ---

@Composable
internal fun Label(
    text: String,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = size * 1.25f,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private const val SCROLL_PAUSE_MS = 1_000L
private const val SCROLL_DP_PER_SECOND = 45

/** Si [scrolls], un texte trop long défile vers la gauche pour être lu en entier, puis recommence (vers la droite en arabe). */
@Composable
internal fun ScrollingLabel(text: String, size: TextUnit, weight: FontWeight, scrolls: Boolean, modifier: Modifier = Modifier) {
    if (!scrolls) return Label(text, size, weight, modifier = modifier)
    val scroll = remember(text) { ScrollState(0) }
    val density = LocalDensity.current
    LaunchedEffect(scroll) {
        val hidden = snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
        if (hidden == 0) return@LaunchedEffect
        val isArabic = text.firstNotNullOfOrNull {
            when (it.directionality) {
                CharDirectionality.LEFT_TO_RIGHT -> false
                CharDirectionality.RIGHT_TO_LEFT, CharDirectionality.RIGHT_TO_LEFT_ARABIC -> true
                else -> null
            }
        } == true
        val duration = with(density) { (hidden.toDp().value / SCROLL_DP_PER_SECOND * 1_000).toInt() }
        while (true) {
            scroll.scrollTo(if (isArabic) hidden else 0)
            delay(SCROLL_PAUSE_MS)
            scroll.animateScrollTo(if (isArabic) 0 else hidden, tween(duration, easing = LinearEasing))
            delay(SCROLL_PAUSE_MS)
        }
    }
    Label(text, size, weight, modifier = modifier.horizontalScroll(scroll, enabled = false))
}

internal fun Modifier.panel(brush: Brush = PanelBrush): Modifier = this
    .clip(PanelShape)
    .background(brush)
    .border(1.dp, LineBlue.copy(alpha = 0.7f), PanelShape)

/** Cliquable au doigt et à la télécommande, avec un contour bien visible quand l'élément a le focus. */
internal fun Modifier.tvClickable(shape: Shape, onClick: () -> Unit): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .then(if (focused) Modifier.background(Color.White.copy(alpha = 0.14f)).border(2.dp, Color.White, shape) else Modifier)
        .clickable(interactionSource = null, indication = TvFocusIndication.PressOnly, onClick = onClick)
}

internal fun DrawScope.drawWaves() {
    drawRect(Brush.verticalGradient(listOf(NightBlue, NightMid, NightBlue)))
    drawRect(
        Brush.radialGradient(
            listOf(Violet.copy(alpha = 0.3f), Color.Transparent),
            center = Offset(size.width, size.height * 0.95f), radius = size.width * 0.3f
        )
    )
    val lineBrush = Brush.horizontalGradient(listOf(Blue.copy(alpha = 0.1f), WaveBlue, Violet, WavePink))
    listOf(0.80f to 0.13f, 0.86f to 0.09f, 0.91f to 0.06f).forEachIndexed { index, (base, amplitude) ->
        val y = size.height * base
        val a = size.height * amplitude
        val wave = Path().apply {
            moveTo(0f, y + a * 0.4f)
            cubicTo(size.width * 0.18f, y + a * 1.4f, size.width * 0.28f, y - a * 0.5f, size.width * 0.45f, y + a * 0.3f)
            cubicTo(size.width * 0.62f, y + a * 1.2f, size.width * 0.78f, y + a, size.width, y - a * 1.6f)
        }
        val fill = Path().apply {
            addPath(wave)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, lineBrush, alpha = 0.10f + index * 0.04f)
        drawPath(wave, lineBrush, alpha = 0.7f - index * 0.18f, style = Stroke(width = 1.5.dp.toPx()))
    }
}
