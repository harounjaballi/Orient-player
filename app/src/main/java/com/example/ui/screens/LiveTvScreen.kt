package com.example.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LiveChannelEntity
import com.example.ui.player.OrientMiniPlayerPreview
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientGold
import com.example.ui.viewmodel.OrientNavTab
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ALL = "Toutes"
private const val FAVORITES = "Favoris"
private const val HISTORY = "Historique Récent"

/** Hauteur minimale prévue par la maquette : en dessous (téléphone), tout l'écran est réduit en proportion. */
private const val DESIGN_MIN_HEIGHT = 440f

private val NightBlue = Color(0xFF020720)
private val PanelBlue = Color(0xFF0A1540)
private val LineBlue = Color(0xFF26408F)
private val Blue = Color(0xFF1C6CFF)
private val Violet = Color(0xFF7B2FF7)
private val VioletLight = Color(0xFFB06CFF)
private val SoftText = Color(0xFFB9C6F2)

private val ActiveBrush = Brush.linearGradient(listOf(Violet, Color(0xFF3D4DFF), Blue))
private val ActiveBorder = Brush.linearGradient(listOf(VioletLight, Color(0xFF5AA2FF)))
private val PanelBrush = Brush.linearGradient(listOf(PanelBlue.copy(alpha = 0.92f), Color(0xFF060D2C).copy(alpha = 0.92f)))
private val PanelShape = RoundedCornerShape(12.dp)

@Composable
fun LiveTvScreen(
    channels: List<LiveChannelEntity>,
    selectedCategory: String,
    selectedChannel: LiveChannelEntity?,
    searchQuery: String,
    parentalEnabled: Boolean,
    isAdultUnlocked: Boolean,
    isImporting: Boolean,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectChannel: (LiveChannelEntity, Boolean) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onZapChannel: (Int) -> Unit,
    onVerifyParentalPin: (String) -> Boolean
) {
    var pendingLockedChannel by remember { mutableStateOf<LiveChannelEntity?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    val categoryCounts = remember(channels) { channels.groupingBy { it.category }.eachCount() }
    val favoriteCount = remember(channels) { channels.count { it.isFavorite } }
    val historyCount = remember(channels) { channels.count { it.lastWatchedMillis > 0L } }

    val filteredChannels = remember(channels, selectedCategory, searchQuery) {
        val byCategory = when (selectedCategory) {
            ALL -> channels
            FAVORITES -> channels.filter { it.isFavorite }
            HISTORY -> channels.filter { it.lastWatchedMillis > 0L }.sortedByDescending { it.lastWatchedMillis }
            else -> channels.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
        if (searchQuery.isBlank()) byCategory
        else byCategory.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.currentProgramTitle.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    fun isLocked(channel: LiveChannelEntity) = channel.isAdult && parentalEnabled && !isAdultUnlocked

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawWaves() }
            .testTag("live_tv_screen")
    ) {
        val density = LocalDensity.current
        val scale = (maxHeight.value / DESIGN_MIN_HEIGHT).coerceIn(0.7f, 1f)
        val showPromo = maxHeight.value >= 500f

        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveHeader(tabTitle = tabTitle, onSelectTab = onSelectTab)

                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryPanel(
                            totalCount = channels.size,
                            categoryCounts = categoryCounts,
                            favoriteCount = favoriteCount,
                            historyCount = historyCount,
                            selectedCategory = selectedCategory,
                            onSelectCategory = onSelectCategory,
                            modifier = Modifier.weight(1f)
                        )
                        if (showPromo) PromoCard()
                    }

                    ChannelPanel(
                        channels = filteredChannels,
                        selectedChannelId = selectedChannel?.id,
                        listKey = selectedCategory + searchQuery,
                        hasPlaylist = channels.isNotEmpty(),
                        isImporting = isImporting,
                        isLocked = ::isLocked,
                        onClick = { channel ->
                            if (isLocked(channel)) {
                                pendingLockedChannel = channel
                                pinInput = ""
                                pinError = false
                            } else {
                                // Un second appui sur la chaîne déjà choisie l'ouvre en plein écran.
                                onSelectChannel(channel, channel.id == selectedChannel?.id)
                            }
                        },
                        onToggleFavorite = onToggleFavorite,
                        onAddPlaylist = { onSelectTab(OrientNavTab.PLAYLISTS) },
                        modifier = Modifier.weight(0.295f)
                    )

                    Column(modifier = Modifier.weight(0.49f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedChannel == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .panel(),
                                contentAlignment = Alignment.Center
                            ) { Label("Choisissez une chaîne", 14.sp, color = SoftText) }
                        } else {
                            OrientMiniPlayerPreview(
                                streamUrl = selectedChannel.streamUrl,
                                channelName = selectedChannel.name,
                                programTitle = selectedChannel.currentProgramTitle.ifEmpty { selectedChannel.category },
                                onOpenFullscreen = { onSelectChannel(selectedChannel, true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            CurrentProgramCard(selectedChannel)
                            NextProgramCard(selectedChannel)
                        }
                    }
                }

                CommandBar(
                    selectedChannel = selectedChannel,
                    onOpenMenu = onOpenMenu,
                    onBack = { onSelectTab(OrientNavTab.HOME_HUB) },
                    onZapChannel = onZapChannel,
                    onToggleFavorite = onToggleFavorite,
                    onFullscreen = { onSelectChannel(it, true) }
                )
            }
        }
    }

    // Parental PIN Verification Dialog
    if (pendingLockedChannel != null) {
        AlertDialog(
            onDismissRequest = { pendingLockedChannel = null },
            title = { Text("Contrôle Parental ORIENT PLAYER") },
            text = {
                Column {
                    Text(
                        text = "Entrez le code PIN à 4 chiffres pour déverrouiller « ${pendingLockedChannel?.name} » (PIN par défaut : 0000).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4) pinInput = it },
                        label = { Text("Code PIN Parental") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        isError = pinError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parental_pin_input")
                    )
                    if (pinError) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Code PIN incorrect. Veuillez réessayer.",
                            color = OrientCoralRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onVerifyParentalPin(pinInput)) {
                            val unlocked = pendingLockedChannel
                            pendingLockedChannel = null
                            if (unlocked != null) {
                                onSelectChannel(unlocked, false)
                            }
                        } else {
                            pinError = true
                        }
                    },
                    modifier = Modifier.testTag("parental_pin_confirm_button")
                ) {
                    Text("Déverrouiller")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLockedChannel = null }) {
                    Text("Annuler")
                }
            }
        )
    }}

// --- BARRE DU HAUT ---

@Composable
private fun LiveHeader(tabTitle: (OrientNavTab) -> String, onSelectTab: (OrientNavTab) -> Unit) {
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
            NavItem(Icons.Default.LiveTv, tabTitle(OrientNavTab.LIVE_TV), selected = true) {}
            NavItem(Icons.Default.Theaters, tabTitle(OrientNavTab.MOVIES)) { onSelectTab(OrientNavTab.MOVIES) }
            NavItem(Icons.Default.Movie, tabTitle(OrientNavTab.SERIES)) { onSelectTab(OrientNavTab.SERIES) }
            NavItem(Icons.Default.Favorite, tabTitle(OrientNavTab.FAVORITES)) { onSelectTab(OrientNavTab.FAVORITES) }
        }
        Spacer(modifier = Modifier.weight(1f))

        RoundIcon(Icons.Default.Search, tabTitle(OrientNavTab.SEARCH)) { onSelectTab(OrientNavTab.SEARCH) }
        Spacer(modifier = Modifier.width(10.dp))
        RoundIcon(Icons.Default.Settings, tabTitle(OrientNavTab.SETTINGS)) { onSelectTab(OrientNavTab.SETTINGS) }
        Spacer(modifier = Modifier.width(14.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), 15.sp, FontWeight.Bold)
            Label(SimpleDateFormat("EEE d MMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }, 9.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = if (online) Icons.Default.Wifi else Icons.Default.WifiOff,
            contentDescription = if (online) "Connecté à Internet" else "Pas de connexion Internet",
            tint = if (online) Color(0xFF7FB2FF) else OrientCoralRed,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
    return manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

@Composable
private fun BrandName(size: TextUnit) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White)) { append("Orient ") }
            withStyle(SpanStyle(color = Color(0xFF9A4DFF), fontStyle = FontStyle.Italic)) { append("Player") }
        },
        fontSize = size,
        fontWeight = FontWeight.Bold,
        maxLines = 1
    )
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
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
            .padding(horizontal = 15.dp, vertical = 9.dp)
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

@Composable
private fun CategoryPanel(
    totalCount: Int,
    categoryCounts: Map<String, Int>,
    favoriteCount: Int,
    historyCount: Int,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .panel()
    ) {
        CategoryRow(ALL, totalCount, selectedCategory == ALL) { onSelectCategory(ALL) }
        LazyColumn(modifier = Modifier.weight(1f)) {
            if (historyCount > 0) {
                item(key = HISTORY) { CategoryRow(HISTORY, historyCount, selectedCategory == HISTORY) { onSelectCategory(HISTORY) } }
            }
            items(categoryCounts.entries.toList(), key = { "c:" + it.key }) { (category, count) ->
                CategoryRow(category, count, selectedCategory == category) { onSelectCategory(category) }
            }
        }
        // Toujours visible, même avec des centaines de catégories.
        CategoryRow(FAVORITES, favoriteCount, selectedCategory == FAVORITES) { onSelectCategory(FAVORITES) }
    }
}

@Composable
private fun CategoryRow(category: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val (icon, tint) = remember(category) { categoryIcon(category) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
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
            .testTag("live_category_chip_$category")
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.White else tint, modifier = Modifier.size(21.dp))
        Spacer(modifier = Modifier.width(11.dp))
        Label(category, 13.sp, if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(5.dp))
        Label("($count)", 12.sp, color = if (selected) Color.White else SoftText)
        if (selected) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

private fun categoryIcon(category: String): Pair<ImageVector, Color> {
    val name = category.lowercase()
    fun has(vararg words: String) = words.any { it in name }
    return when {
        category == ALL -> Icons.Default.GridView to Color.White
        category == FAVORITES -> Icons.Default.Star to OrientGold
        category == HISTORY -> Icons.Default.History to Color(0xFF7FB2FF)
        has("bein", "sport", "foot", "رياض") -> Icons.Default.SportsSoccer to Color(0xFFE4EAFF)
        has("news", "info", "actu", "أخبار", "اخبار") -> Icons.Default.Newspaper to Color(0xFFC9D4FF)
        has("cin", "film", "movie", "vod", "أفلام", "افلام") -> Icons.Default.Theaters to Color(0xFFC9D4FF)
        has("kid", "enfant", "jeunesse", "cartoon", "أطفال", "اطفال") -> Icons.Default.ChildCare to OrientGold
        has("doc", "وثائق") -> Icons.Default.Tv to Color(0xFF26C6FF)
        has("musi", "radio", "موسيق") -> Icons.Default.MusicNote to VioletLight
        has("seri", "séri", "مسلسل") -> Icons.Default.VideoLibrary to Color(0xFFC9D4FF)
        has("adult", "xxx", "18") -> Icons.Default.Lock to OrientCoralRed
        has("world", "monde", "inter") -> Icons.Default.Public to VioletLight
        else -> Icons.Default.Folder to Color(0xFF8C9BE8)
    }
}

@Composable
private fun PromoCard() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .panel(Brush.linearGradient(listOf(Color(0xFF0B1F5C), Color(0xFF3B1590))))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Icon(Icons.Default.SatelliteAlt, contentDescription = null, tint = Color(0xFF7FB2FF), modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            BrandName(15.sp)
            Text("Votre univers TV", color = SoftText, fontSize = 11.sp, fontStyle = FontStyle.Italic, maxLines = 1)
        }
    }
}

// --- CHAÎNES ---

@Composable
private fun ChannelPanel(
    channels: List<LiveChannelEntity>,
    selectedChannelId: Long?,
    listKey: String,
    hasPlaylist: Boolean,
    isImporting: Boolean,
    isLocked: (LiveChannelEntity) -> Boolean,
    onClick: (LiveChannelEntity) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = remember(listKey) { LazyListState() }
    LaunchedEffect(selectedChannelId, listState) {
        val index = channels.indexOfFirst { it.id == selectedChannelId }
        val visible = listState.layoutInfo.visibleItemsInfo.drop(1).dropLast(1).any { it.index == index }
        if (index >= 0 && !visible) listState.scrollToItem((index - 2).coerceAtLeast(0))
    }

    if (channels.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxHeight()
                .panel()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val loading = isImporting && !hasPlaylist
            if (loading) CircularProgressIndicator(color = VioletLight, modifier = Modifier.size(32.dp))
            Label(
                text = if (hasPlaylist) "Aucune chaîne ici" else if (loading) "Téléchargement en cours…" else "Aucune playlist",
                size = 14.sp,
                color = SoftText
            )
            if (!hasPlaylist && !loading) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ActiveBrush)
                        .tvClickable(CircleShape, onClick = onAddPlaylist)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Label("Ajouter une playlist", 13.sp, FontWeight.Bold) }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(end = 7.dp),
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .drawWithContent {
                drawContent()
                val info = listState.layoutInfo
                val shown = info.visibleItemsInfo.size
                if (shown in 1 until info.totalItemsCount) {
                    val barHeight = (size.height * shown / info.totalItemsCount).coerceAtLeast(28.dp.toPx())
                    val progress = listState.firstVisibleItemIndex.toFloat() / (info.totalItemsCount - shown).coerceAtLeast(1)
                    drawRoundRect(
                        color = Color(0xFF6E86E8),
                        topLeft = Offset(size.width - 5.dp.toPx(), (size.height - barHeight) * progress.coerceIn(0f, 1f)),
                        size = Size(3.dp.toPx(), barHeight),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
            }
    ) {
        items(channels, key = { it.id }) { channel ->
            ChannelRow(
                channel = channel,
                selected = channel.id == selectedChannelId,
                locked = isLocked(channel),
                onClick = { onClick(channel) },
                onToggleFavorite = { onToggleFavorite(channel) }
            )
        }
    }
}

@Composable
private fun ChannelRow(
    channel: LiveChannelEntity,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (selected) Modifier
                        .clip(PanelShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF12389B), Color(0xFF0B1F63))))
                        .border(2.dp, Color(0xFF55B4FF), PanelShape)
                    else Modifier
                )
                .tvClickable(PanelShape, onClick = onClick)
                .padding(start = 10.dp, end = 3.dp, top = 4.dp, bottom = 4.dp)
                .testTag("live_channel_card_${channel.channelNumber}")
        ) {
            Label(String.format(Locale.ROOT, "%03d", channel.channelNumber), 12.sp, FontWeight.Medium)
            Spacer(modifier = Modifier.width(9.dp))
            ChannelLogo(channel, width = 40.dp, height = 26.dp)
            Spacer(modifier = Modifier.width(9.dp))
            Label(channel.name, 13.sp, if (selected) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
            if (locked) Icon(Icons.Default.Lock, "Verrouillée", tint = OrientCoralRed, modifier = Modifier.size(16.dp))
            if (selected) Icon(Icons.Default.PlayArrow, null, tint = VioletLight, modifier = Modifier.size(22.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .tvClickable(CircleShape, onClick = onToggleFavorite)
                    .testTag("fav_channel_btn_${channel.channelNumber}")
            ) { FavoriteIcon(channel.isFavorite, 19.dp) }
        }
        if (!selected) HorizontalDivider(color = LineBlue.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** Logo fourni par la playlist ; les initiales de la chaîne restent visibles s'il manque. */
@Composable
private fun ChannelLogo(channel: LiveChannelEntity, width: Dp, height: Dp) {
    var loaded by remember(channel.logoUrl) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width, height)
            .clip(RoundedCornerShape(5.dp))
            .then(if (loaded) Modifier else Modifier.background(Color(0xFF1B2C72)))
    ) {
        if (!loaded) Label(channel.name.filter { it.isLetterOrDigit() }.take(3).uppercase(), 10.sp, FontWeight.Bold, SoftText)
        if (channel.logoUrl.isNotEmpty()) {
            AsyncImage(
                model = channel.logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FavoriteIcon(isFavorite: Boolean, size: Dp) {
    Icon(
        imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
        contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris",
        tint = if (isFavorite) OrientGold else Color(0xFF9DB2FF),
        modifier = Modifier.size(size)
    )
}

// --- PROGRAMMES ---

@Composable
private fun CurrentProgramCard(channel: LiveChannelEntity) {
    val hasProgram = channel.currentProgramTitle.isNotEmpty()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .padding(10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF5B21C9), Color(0xFF36108A))))
                .padding(6.dp)
        ) { ChannelLogo(channel, width = 56.dp, height = 56.dp) }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Label(channel.currentProgramTitle.ifEmpty { channel.name }, 16.sp, FontWeight.Bold)
            if (hasProgram) {
                Label("${channel.currentProgramStart} – ${channel.currentProgramEnd}", 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(LineBlue)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(channel.currentProgramProgress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(Violet, VioletLight)))
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    val total = minutesBetween(channel.currentProgramStart, channel.currentProgramEnd)
                    Label("+" + formatMinutes((total * (1 - channel.currentProgramProgress)).toInt()), 13.sp)
                }
            }
            val detail = if (hasProgram) channel.currentProgramDesc else "Guide TV non disponible pour cette chaîne"
            if (detail.isNotEmpty()) Label(detail, 12.sp, color = SoftText)
        }
    }
}

@Composable
private fun NextProgramCard(channel: LiveChannelEntity) {
    if (channel.nextProgramTitle.isEmpty()) return
    // « début-fin », voir OrientViewModel.withPrograms
    val start = channel.nextProgramTime.substringBefore('-')
    val end = channel.nextProgramTime.substringAfter('-', "")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Icon(Icons.Default.Schedule, contentDescription = null, tint = SoftText, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Label("Prochain programme :", 10.sp, color = SoftText)
            Label("$start    ${channel.nextProgramTitle}", 12.sp, FontWeight.Medium)
        }
        if (end.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 14.dp)
                    .size(width = 1.dp, height = 24.dp)
                    .background(LineBlue)
            )
            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = SoftText, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Label("Durée : ${formatMinutes(minutesBetween(start, end))}", 12.sp)
        }
    }
}

private fun minutesBetween(start: String, end: String): Int {
    fun minutes(time: String) = time.split(":").let { (hours, minutes) -> hours.toInt() * 60 + minutes.toInt() }
    return (minutes(end) - minutes(start) + 1440) % 1440
}

private fun formatMinutes(minutes: Int): String =
    if (minutes < 60) "$minutes min" else "${minutes / 60}h" + String.format(Locale.ROOT, "%02d", minutes % 60)

// --- BARRE DE COMMANDES ---

@Composable
private fun CommandBar(
    selectedChannel: LiveChannelEntity?,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onZapChannel: (Int) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onFullscreen: (LiveChannelEntity) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Command("Menu", onOpenMenu) { CommandBadge { Icon(Icons.Default.Menu, null, tint = Color.White, modifier = Modifier.size(15.dp)) } }
        Command("Sélectionner", { selectedChannel?.let(onFullscreen) }) {
            CommandBadge(ActiveBrush) { Label("OK", 10.sp, FontWeight.Bold) }
        }
        Command("Retour", onBack) {
            CommandBadge { Icon(Icons.AutoMirrored.Filled.Undo, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
        }
        Command("Chaîne +", { onZapChannel(1) }) { CommandBadge { Label("CH+", 10.sp, FontWeight.Bold) } }
        Command("Chaîne -", { onZapChannel(-1) }) { CommandBadge { Label("CH-", 10.sp, FontWeight.Bold) } }
        val isFavorite = selectedChannel?.isFavorite == true
        Command(if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris", { selectedChannel?.let(onToggleFavorite) }) {
            FavoriteIcon(isFavorite, 22.dp)
        }
        Command("Plein écran", { selectedChannel?.let(onFullscreen) }) {
            Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Command(label: String, onClick: () -> Unit, badge: @Composable () -> Unit) {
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
private fun CommandBadge(brush: Brush = Brush.verticalGradient(listOf(Color(0xFF2A4087), Color(0xFF152456))), content: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(brush)
            .border(1.dp, Color(0xFF5B78D8), CircleShape)
            .padding(horizontal = 6.dp),
        content = content
    )
}

// --- OUTILS ---

@Composable
private fun Label(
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

private fun Modifier.panel(brush: Brush = PanelBrush): Modifier = this
    .clip(PanelShape)
    .background(brush)
    .border(1.dp, LineBlue.copy(alpha = 0.7f), PanelShape)

/** Cliquable au doigt et à la télécommande, avec un contour bien visible quand l'élément a le focus. */
private fun Modifier.tvClickable(shape: Shape, onClick: () -> Unit): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .then(if (focused) Modifier.background(Color.White.copy(alpha = 0.14f)).border(2.dp, Color.White, shape) else Modifier)
        .clickable(onClick = onClick)
}

private fun DrawScope.drawWaves() {
    drawRect(Brush.verticalGradient(listOf(NightBlue, Color(0xFF040B33), NightBlue)))
    drawRect(
        Brush.radialGradient(
            listOf(Violet.copy(alpha = 0.45f), Color.Transparent),
            center = Offset(size.width, size.height * 0.95f), radius = size.width * 0.3f
        )
    )
    val lineBrush = Brush.horizontalGradient(listOf(Blue.copy(alpha = 0.1f), Color(0xFF2E9BFF), Violet, Color(0xFFD13BFF)))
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
