package com.example.ui.screens

import androidx.compose.foundation.focusGroup
import kotlinx.coroutines.delay
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import com.example.ui.theme.FocusedRow
import com.example.ui.theme.staysInList
import com.example.ui.theme.usesRemote
import com.example.ui.theme.VioletLight
import com.example.ui.theme.Violet
import com.example.ui.theme.SoftText
import com.example.ui.theme.SelectedEnd
import com.example.ui.theme.SelectedBorder
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.ScrollBlue
import com.example.ui.theme.ProgramStart
import com.example.ui.theme.ProgramEnd
import com.example.ui.theme.LogoBox
import com.example.ui.theme.LineBlue
import com.example.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.LiveChannelEntity
import com.example.ui.player.OrientMiniPlayerPreview
import com.example.ui.theme.OrientCoralRed
import com.example.ui.viewmodel.Catalog
import com.example.ui.viewmodel.OrientNavTab
import java.util.Locale

private const val ALL = "Toutes"
private const val FAVORITES = "Favoris"
private const val HISTORY = "Historique Récent"

@Composable
fun LiveTvScreen(
    catalog: Catalog<LiveChannelEntity>,
    selectedCategory: String,
    selectedChannel: LiveChannelEntity?,
    searchQuery: String,
    parentalEnabled: Boolean,
    isAdultUnlocked: Boolean,
    isImporting: Boolean,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectChannel: (LiveChannelEntity, Boolean) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onZapChannel: (Int) -> Unit,
    onVerifyParentalPin: (String) -> Boolean
) {
    var pendingLockedChannel by remember { mutableStateOf<LiveChannelEntity?>(null) }

    val channels = catalog.all
    // La recherche porte sur toute la rubrique ; choisir ensuite un bouquet l'affine.
    val results = searched(channels, searchQuery, ::findChannels)
    val isSearching = results.query.isNotEmpty()
    val list = remember { FocusRequester() }
    val categories = remember(catalog, results.query, results.items) {
        if (isSearching) resultCategories(results.items) { it.category } else liveCategories(catalog)
    }
    val category = if (isSearching && categories.none { it.name == selectedCategory }) ALL else selectedCategory
    val shown = remember(catalog, results.query, results.items, category) {
        if (!isSearching) channelsIn(catalog, category) else if (category == ALL) results.items else results.items.filter { it.category == category }
    }

    fun isLocked(channel: LiveChannelEntity) = channel.isAdult && parentalEnabled && !isAdultUnlocked

    OrientFrame(
        currentTab = OrientNavTab.LIVE_TV,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            CommandBar(
                selectedChannel = selectedChannel,
                onOpenMenu = onOpenMenu,
                onBack = { onSelectTab(OrientNavTab.HOME_HUB) },
                onZapChannel = onZapChannel,
                onToggleFavorite = onToggleFavorite,
                onFullscreen = { onSelectChannel(it, true) }
            )
        }
    ) {
        Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryPanel(
                first = OrientCategory(ALL, if (isSearching) results.items.size else channels.size),
                categories = categories,
                pinned = if (isSearching) null else OrientCategory(FAVORITES, catalog.favorites.size),
                selected = category,
                onSelect = onSelectCategory,
                list = list,
                modifier = Modifier.weight(1f)
            )
        }

        Column(modifier = Modifier.weight(0.295f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionSearchField(searchQuery, results.isDone, tr("Rechercher une chaîne"), list, onSearchChange)
            ChannelPanel(
                channels = shown,
                selectedChannelId = selectedChannel?.id,
                listKey = category + results.query,
                emptyMessage = if (isSearching) tr("Aucun résultat pour « %1 »", results.query) else tr("Aucune chaîne ici"),
                showSelected = !isSearching,
                hasSearchAbove = true,
                hasPlaylist = channels.isNotEmpty(),
                isImporting = isImporting,
                isLocked = ::isLocked,
                onClick = { channel ->
                    if (isLocked(channel)) {
                        pendingLockedChannel = channel
                    } else {
                        // Un second appui sur la chaîne déjà choisie l'ouvre en plein écran.
                        onSelectChannel(channel, channel.id == selectedChannel?.id)
                    }
                },
                onToggleFavorite = onToggleFavorite,
                onAddPlaylist = { onSelectTab(OrientNavTab.PLAYLISTS) },
                modifier = Modifier.weight(1f).fillMaxWidth().focusRequester(list).focusGroup()
            )
        }

        Column(modifier = Modifier.weight(0.49f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedChannel == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .panel(),
                    contentAlignment = Alignment.Center
                ) { Label(tr("Choisissez une chaîne"), 14.sp, color = SoftText) }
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

    pendingLockedChannel?.let { channel ->
        ParentalPinDialog(
            channelName = channel.name,
            onVerify = onVerifyParentalPin,
            onDismiss = { pendingLockedChannel = null },
            onUnlocked = {
                pendingLockedChannel = null
                onSelectChannel(channel, false)
            }
        )
    }
}

/** Bouquets affichés entre « Toutes » et « Favoris ». */
internal fun liveCategories(catalog: Catalog<LiveChannelEntity>): List<OrientCategory> =
    listOfNotNull(if (catalog.recent.isNotEmpty()) OrientCategory(HISTORY, catalog.recent.size) else null) +
        catalog.categoryCounts.map { (name, count) -> OrientCategory(name, count) }

internal fun channelsIn(catalog: Catalog<LiveChannelEntity>, category: String): List<LiveChannelEntity> = when (category) {
    ALL -> catalog.all
    FAVORITES -> catalog.favorites
    HISTORY -> catalog.recent
    else -> catalog.category(category)
}

@Composable
internal fun ParentalPinDialog(channelName: String, onVerify: (String) -> Boolean, onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Contrôle parental")) },
        text = {
            Column {
                Text(
                    text = tr("Entrez le code PIN à 4 chiffres pour déverrouiller « %1 » (PIN par défaut : 0000).", channelName),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                TvEditable(RoundedCornerShape(6.dp)) { field -> OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4) pinInput = it },
                    label = { Text(tr("Code PIN Parental")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = pinError,
                    modifier = field
                        .fillMaxWidth()
                        .testTag("parental_pin_input")
                ) }
                if (pinError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr("Code PIN incorrect. Veuillez réessayer."),
                        color = OrientCoralRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (onVerify(pinInput)) onUnlocked() else pinError = true },
                modifier = Modifier.testTag("parental_pin_confirm_button")
            ) {
                Text(tr("Déverrouiller"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Annuler"))
            }
        }
    )
}

// --- CHAÎNES ---

@Composable
internal fun ChannelPanel(
    channels: List<LiveChannelEntity>,
    selectedChannelId: Long?,
    listKey: String,
    hasPlaylist: Boolean,
    isImporting: Boolean,
    isLocked: (LiveChannelEntity) -> Boolean,
    onClick: (LiveChannelEntity) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onAddPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String = tr("Aucune chaîne ici"),
    /** Faux pour une recherche : la liste commence par le meilleur résultat, pas par la chaîne en cours. */
    showSelected: Boolean = true,
    /** Un champ de recherche est au-dessus de la liste : haut doit pouvoir y mener. */
    hasSearchAbove: Boolean = false
) {
    val focusedRow = remember { FocusedRow() }
    val listState = remember(listKey) { LazyListState() }
    LaunchedEffect(selectedChannelId, listState) {
        val index = channels.indexOfFirst { it.id == selectedChannelId }
        val visible = listState.layoutInfo.visibleItemsInfo.drop(1).dropLast(1).any { it.index == index }
        if (showSelected && index >= 0 && !visible) listState.scrollToItem((index - 2).coerceAtLeast(0))
    }

    // À la télécommande, on revient sur la chaîne choisie en quittant le plein écran.
    val remote = usesRemote()
    val selectedRow = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (remote && channels.any { it.id == selectedChannelId }) repeat(8) {
            delay(40)
            if (runCatching { selectedRow.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    if (channels.isEmpty()) {
        EmptyCatalog(hasPlaylist, isImporting, emptyMessage, onAddPlaylist, modifier)
        return
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(end = 7.dp),
        modifier = modifier
            .staysInList(focusedRow, channels.lastIndex, upLeaves = hasSearchAbove)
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
                        color = ScrollBlue,
                        topLeft = Offset(size.width - 5.dp.toPx(), (size.height - barHeight) * progress.coerceIn(0f, 1f)),
                        size = Size(3.dp.toPx(), barHeight),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
            }
    ) {
        itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
            ChannelRow(
                channel = channel,
                selected = channel.id == selectedChannelId,
                locked = isLocked(channel),
                onClick = { onClick(channel) },
                onToggleFavorite = { onToggleFavorite(channel) },
                modifier = focusedRow.row(index).then(if (channel.id == selectedChannelId) Modifier.focusRequester(selectedRow) else Modifier)
            )
        }
    }
}

@Composable
internal fun ChannelRow(
    channel: LiveChannelEntity,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (selected) Modifier
                        .clip(PanelShape)
                        .background(Brush.horizontalGradient(listOf(SelectedBlue, SelectedEnd)))
                        .border(2.dp, SelectedBorder, PanelShape)
                    else Modifier
                )
                .onFocusChanged { focused = it.hasFocus }
                .tvClickable(PanelShape, onClick = onClick)
                .padding(start = 7.dp, end = 3.dp, top = 4.dp, bottom = 4.dp)
                .testTag("live_channel_card_${channel.channelNumber}")
        ) {
            Label(String.format(Locale.ROOT, "%03d", channel.channelNumber), 11.sp, FontWeight.Medium)
            Spacer(modifier = Modifier.width(4.dp))
            ChannelLogo(channel, width = 40.dp, height = 26.dp)
            Spacer(modifier = Modifier.width(5.dp))
            ScrollingLabel(
                text = channel.name,
                size = 11.sp,
                weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                // À la télécommande, la chaîne sous la sélection ; au doigt, la chaîne choisie.
                scrolls = if (usesRemote()) focused else selected,
                modifier = Modifier.weight(1f)
            )
            if (locked) Icon(Icons.Default.Lock, tr("Verrouillée"), tint = OrientCoralRed, modifier = Modifier.size(16.dp))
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
internal fun ChannelLogo(channel: LiveChannelEntity, width: Dp, height: Dp) {
    var loaded by remember(channel.logoUrl) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width, height)
            .clip(RoundedCornerShape(5.dp))
            .then(if (loaded) Modifier else Modifier.background(LogoBox))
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
                .background(Brush.verticalGradient(listOf(ProgramStart, ProgramEnd)))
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
                    Label("\u200E+" + formatMinutes((total * (1 - channel.currentProgramProgress)).toInt()), 13.sp)
                }
            }
            val detail = if (hasProgram) channel.currentProgramDesc else tr("Guide TV non disponible pour cette chaîne")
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
            Label(tr("Prochain programme :"), 10.sp, color = SoftText)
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
            Label(tr("Durée : %1", formatMinutes(minutesBetween(start, end))), 12.sp)
        }
    }
}

private fun minutesBetween(start: String, end: String): Int {
    fun minutes(time: String) = time.split(":").let { (hours, minutes) -> hours.toInt() * 60 + minutes.toInt() }
    return (minutes(end) - minutes(start) + 1440) % 1440
}

private fun formatMinutes(minutes: Int): String =
    if (minutes < 60) tr("%1 min", minutes) else "${minutes / 60}h" + String.format(Locale.ROOT, "%02d", minutes % 60)

// --- BARRE DE COMMANDES ---

@Composable
private fun RowScope.CommandBar(
    selectedChannel: LiveChannelEntity?,
    onOpenMenu: () -> Unit,
    onBack: () -> Unit,
    onZapChannel: (Int) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onFullscreen: (LiveChannelEntity) -> Unit
) {
    MenuCommand(onOpenMenu)
    OkCommand(tr("Sélectionner")) { selectedChannel?.let(onFullscreen) }
    BackCommand(onBack)
    Command(tr("Chaîne +"), { onZapChannel(1) }) { CommandBadge { Label("CH+\u200E", 10.sp, FontWeight.Bold) } }
    Command(tr("Chaîne -"), { onZapChannel(-1) }) { CommandBadge { Label("CH-\u200E", 10.sp, FontWeight.Bold) } }
    FavoriteCommand(selectedChannel?.isFavorite == true) { selectedChannel?.let(onToggleFavorite) }
    Command(tr("Plein écran"), { selectedChannel?.let(onFullscreen) }) {
        Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
