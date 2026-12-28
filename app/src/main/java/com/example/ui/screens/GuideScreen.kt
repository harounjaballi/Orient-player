package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.tr
import com.example.data.local.EpgProgramEntity
import com.example.data.local.LiveChannelEntity
import com.example.ui.theme.LineBlue
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.PanelBlue
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.SoftText
import com.example.ui.theme.usesRemote
import com.example.ui.viewmodel.Catalog
import com.example.ui.viewmodel.GuideCell
import com.example.ui.viewmodel.GuideCursor
import com.example.ui.viewmodel.OrientNavTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val NAME_PART = 0.24f
private const val ROW_DP = 46
private const val PAGE_ROWS = 6
private const val LOAD_DELAY_MS = 250L

/** Guide TV en grille : une ligne par chaîne, les heures de gauche à droite. */
@Composable
fun GuideScreen(
    catalog: Catalog<LiveChannelEntity>,
    programs: Map<Long, List<EpgProgramEntity>>,
    selectedCategory: String,
    selectedChannel: LiveChannelEntity?,
    isLocked: (LiveChannelEntity) -> Boolean,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onShowRows: (List<LiveChannelEntity>) -> Unit,
    onOpenChannel: (LiveChannelEntity) -> Unit,
    onVerifyParentalPin: (String) -> Boolean,
    onAddPlaylist: () -> Unit
) {
    val channels = remember(catalog, selectedCategory) { channelsIn(catalog, selectedCategory) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(20_000)
        }
    }
    val first = GuideCursor.slotOf(now)
    val listState = remember(selectedCategory) { LazyListState() }
    var position by remember(selectedCategory) {
        mutableStateOf(GuideCursor(channels.indexOfFirst { it.id == selectedChannel?.id }.coerceAtLeast(0), now, first))
    }
    val cursor = position.notBefore(first).let { it.copy(row = it.row.coerceIn(0, (channels.size - 1).coerceAtLeast(0))) }
    val channel = channels.getOrNull(cursor.row)
    fun programsOf(channel: LiveChannelEntity?) = if (channel == null || isLocked(channel)) emptyList() else programs[channel.id].orEmpty()

    var lockedChannel by remember { mutableStateOf<LiveChannelEntity?>(null) }
    fun open(target: LiveChannelEntity) = if (isLocked(target)) lockedChannel = target else onOpenChannel(target)

    OrientFrame(
        currentTab = OrientNavTab.GUIDE,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            MenuCommand(onOpenMenu)
            OkCommand(tr("Regarder la chaîne")) { channel?.let(::open) }
            BackCommand { onSelectTab(OrientNavTab.LIVE_TV) }
            Command(tr("Plus tôt"), { position = cursor.shifted(-GuideCursor.STEP_MS, first) }) { CommandBadge { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Color.White) } }
            Command(tr("Maintenant"), { position = cursor.copy(time = now, windowStart = first) }) { CommandBadge { Icon(Icons.Default.Schedule, null, tint = Color.White) } }
            Command(tr("Plus tard"), { position = cursor.shifted(GuideCursor.STEP_MS, first) }) { CommandBadge { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White) } }
        }
    ) {
        // Les heures vont de gauche à droite dans toutes les langues ; les flèches gardent ainsi leur sens.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            CategoryPanel(
                first = OrientCategory("Toutes", catalog.all.size),
                categories = remember(catalog) { liveCategories(catalog) },
                pinned = OrientCategory("Favoris", catalog.favorites.size),
                selected = selectedCategory,
                onSelect = onSelectCategory,
                modifier = Modifier.weight(0.2f).fillMaxHeight()
            )
            Column(modifier = Modifier.weight(0.8f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (channel == null) {
                    EmptyCatalog(catalog.all.isNotEmpty(), false, tr("Aucune chaîne ici"), onAddPlaylist, Modifier.weight(1f).fillMaxWidth())
                } else {
                    ProgramDetails(channel, cursor.cell(programsOf(channel)), isLocked(channel), isLoaded = channel.id in programs, now)
                    GuideGrid(
                        channels, cursor, listState, now, ::programsOf, isLocked, isLoaded = { it.id in programs }, first,
                        onMove = { position = it }, onOpen = ::open, onShowRows = onShowRows, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    lockedChannel?.let { target ->
        ParentalPinDialog(target.name, onVerifyParentalPin, onDismiss = { lockedChannel = null }, onUnlocked = {
            lockedChannel = null
            onOpenChannel(target)
        })
    }
}

private fun clock(time: Long) = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(time))

@Composable
private fun ProgramDetails(channel: LiveChannelEntity, cell: GuideCell, locked: Boolean, isLoaded: Boolean, now: Long) {
    val program = cell.program
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().height(96.dp).panel().padding(horizontal = 14.dp, vertical = 8.dp).testTag("guide_details")
    ) {
        ChannelLogo(channel, width = 74.dp, height = 50.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(program?.title ?: channel.name, 16.sp, FontWeight.Bold)
            val hours = "${clock(cell.start)} - ${clock(cell.end)}"
            Label(
                when {
                    program == null -> tr("Chaîne %1", channel.channelNumber)
                    now in program.startMillis until program.endMillis -> "${channel.name}  •  $hours  •  " + tr("en cours")
                    else -> "${channel.name}  •  $hours"
                }, 12.sp, color = SoftText
            )
            val text = when {
                locked -> tr("Verrouillée")
                program != null -> program.description
                !isLoaded -> tr("Chargement du guide…")
                else -> tr("Aucun programme annoncé par votre fournisseur pour ces heures.")
            }
            Text(text, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * La grille prend la sélection en un seul bloc et gère elle-même les flèches : passer d'une ligne à l'autre
 * garde ainsi la même heure, même quand les programmes n'ont pas la même longueur.
 */
@Composable
private fun GuideGrid(
    channels: List<LiveChannelEntity>, cursor: GuideCursor, listState: LazyListState, now: Long,
    programsOf: (LiveChannelEntity) -> List<EpgProgramEntity>, isLocked: (LiveChannelEntity) -> Boolean, isLoaded: (LiveChannelEntity) -> Boolean,
    first: Long, onMove: (GuideCursor) -> Unit, onOpen: (LiveChannelEntity) -> Unit, onShowRows: (List<LiveChannelEntity>) -> Unit, modifier: Modifier
) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val remote = usesRemote()

    LaunchedEffect(Unit) {
        if (remote) repeat(8) {
            delay(40)
            if (runCatching { focus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    LaunchedEffect(cursor.row, listState) {
        val info = listState.layoutInfo
        val whole = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }.map { it.index }
        when {
            whole.isEmpty() || cursor.row !in (whole.first() - 1)..(whole.last() + 1) -> listState.scrollToItem((cursor.row - 2).coerceAtLeast(0))
            cursor.row < whole.first() -> listState.scrollToItem(cursor.row)
            cursor.row > whole.last() -> listState.scrollToItem((cursor.row - whole.size + 1).coerceAtLeast(0))
        }
    }
    val shownChannels by rememberUpdatedState(channels)
    val lockedNow by rememberUpdatedState(isLocked)
    LaunchedEffect(listState) {
        snapshotFlow { Triple(shownChannels, listState.firstVisibleItemIndex, listState.layoutInfo.visibleItemsInfo.size) }.collectLatest { (list, from, count) ->
            delay(LOAD_DELAY_MS) // un défilement rapide ne demande rien
            onShowRows(list.drop(from).take(count).filterNot(lockedNow))
        }
    }

    val channel = channels[cursor.row]
    val current by rememberUpdatedState(cursor)
    val firstNow by rememberUpdatedState(first)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .panel()
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val key = event.nativeKeyEvent
                if (key.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || key.keyCode == KeyEvent.KEYCODE_ENTER) {
                    // Un appui commencé sur l'écran précédent ne compte pas.
                    if (key.action == KeyEvent.ACTION_DOWN) pressed = true
                    else if (pressed) {
                        pressed = false
                        onOpen(channel)
                    }
                    return@onKeyEvent true
                }
                if (key.action != KeyEvent.ACTION_DOWN) return@onKeyEvent false
                val target = when (key.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> if (cursor.row > 0) cursor.copy(row = cursor.row - 1) else null
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (cursor.row < channels.lastIndex) cursor.copy(row = cursor.row + 1) else null
                    KeyEvent.KEYCODE_CHANNEL_UP -> cursor.copy(row = (cursor.row - PAGE_ROWS).coerceAtLeast(0))
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> cursor.copy(row = (cursor.row + PAGE_ROWS).coerceAtMost(channels.lastIndex))
                    KeyEvent.KEYCODE_DPAD_LEFT -> cursor.left(programsOf(channel), first)
                    // Au bout du guide, la sélection reste dans la grille.
                    KeyEvent.KEYCODE_DPAD_RIGHT -> cursor.right(programsOf(channel), first) ?: cursor
                    else -> null
                } ?: return@onKeyEvent false
                onMove(target)
                true
            }
            .focusable()
            .testTag("guide_grid")
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(dayOf(cursor.windowStart, now), 11.sp, FontWeight.Bold, color = SoftText, modifier = Modifier.weight(NAME_PART).padding(start = 8.dp))
            Row(modifier = Modifier.weight(1f - NAME_PART)) {
                repeat((GuideCursor.WINDOW_MS / GuideCursor.SLOT_MS).toInt()) { slot ->
                    Label(clock(cursor.windowStart + slot * GuideCursor.SLOT_MS), 11.sp, FontWeight.Medium, color = SoftText, modifier = Modifier.weight(1f).padding(start = 6.dp))
                }
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp)) {
            itemsIndexed(channels, key = { _, item -> item.id }) { row, item ->
                val rowPrograms = programsOf(item)
                val cells = remember(rowPrograms, cursor.windowStart) { cursor.cells(rowPrograms) }
                val isRow = row == cursor.row
                Row(modifier = Modifier.fillMaxWidth().height(ROW_DP.dp).testTag("guide_row_${item.channelNumber}"), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(NAME_PART).fillMaxHeight()
                            .pointerInput(item) { detectTapGestures { if (current.row == row) onOpen(item) else onMove(current.copy(row = row)) } }
                            .padding(horizontal = 6.dp)
                    ) {
                        Label(item.channelNumber.toString(), 10.sp, color = SoftText)
                        ChannelLogo(item, width = 36.dp, height = 24.dp)
                        Label(item.name, 11.sp, if (isRow) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f - NAME_PART)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                var dragged = 0f
                                detectHorizontalDragGestures(onDragStart = { dragged = 0f }) { _, amount ->
                                    dragged += amount
                                    val slot = size.width / (GuideCursor.WINDOW_MS / GuideCursor.SLOT_MS)
                                    val steps = (dragged / slot).toInt()
                                    if (steps != 0) {
                                        dragged -= steps * slot
                                        onMove(current.shifted(-steps * GuideCursor.SLOT_MS, firstNow))
                                    }
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val x = size.width * (now - cursor.windowStart) / GuideCursor.WINDOW_MS
                                if (x in 0f..size.width) drawLine(OrientCoralRed, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                            }
                    ) {
                        for (cell in cells) {
                            val from = maxOf(cell.start, cursor.windowStart)
                            val to = minOf(cell.end, cursor.windowStart + GuideCursor.WINDOW_MS)
                            val chosen = isRow && cursor.time >= from && cursor.time < to
                            ProgramCell(
                                cell, now, chosen, focused || !remote,
                                empty = if (isLocked(item)) tr("Verrouillée") else if (isLoaded(item)) tr("Pas d'information") else tr("Chargement du guide…"),
                                modifier = Modifier.weight((to - from).toFloat()).pointerInput(cell, row) {
                                    detectTapGestures {
                                        val at = current
                                        if (at.row == row && at.time >= from && at.time < to) onOpen(item) else onMove(at.copy(row = row, time = from))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun dayOf(time: Long, now: Long): String {
    fun day(millis: Long) = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date(millis))
    return if (day(time) == day(now)) tr("Aujourd'hui") else tr("Demain")
}

@Composable
private fun ProgramCell(cell: GuideCell, now: Long, chosen: Boolean, highlight: Boolean, empty: String, modifier: Modifier) {
    val shape = RoundedCornerShape(7.dp)
    val program = cell.program
    val isNow = program != null && now in program.startMillis until program.endMillis
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxSize()
            .padding(1.5.dp)
            .clip(shape)
            .background(if (chosen) SelectedBlue else if (isNow) SelectedBlue.copy(alpha = 0.45f) else PanelBlue.copy(alpha = if (program == null) 0.35f else 0.9f))
            .border(if (chosen && highlight) 2.dp else 1.dp, if (chosen && highlight) Color.White else LineBlue.copy(alpha = 0.6f), shape)
            .padding(horizontal = 6.dp)
    ) {
        Label(program?.title ?: empty, 11.sp, if (chosen) FontWeight.Bold else FontWeight.Medium, color = if (program == null) SoftText.copy(alpha = 0.7f) else Color.White)
    }
}
