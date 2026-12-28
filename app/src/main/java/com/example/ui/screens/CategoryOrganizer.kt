package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.tr
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.SoftText
import com.example.ui.viewmodel.CatalogSection
import com.example.ui.viewmodel.CategoryLayout
import kotlinx.coroutines.launch

/** Range les bouquets d'une rubrique. Les choix sont enregistrés à la fermeture, pour rester rapide avec des milliers de titres. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryOrganizer(section: CatalogSection, serverCategories: List<Pair<String, Int>>, layout: CategoryLayout, onSave: (CategoryLayout) -> Unit, onDismiss: () -> Unit) {
    val counts = remember { serverCategories.toMap() }
    val serverOrder = remember { serverCategories.map { it.first } }
    var names by remember { mutableStateOf(layout.arrange(serverOrder)) }
    var hidden by remember { mutableStateOf(serverOrder.filterTo(HashSet()) { it in layout.hidden } as Set<String>) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val doneFocus = remember { FocusRequester() }
    // Bouquet dont le bouton « En premier » doit prendre la sélection, une fois le précédent parti en haut.
    var nextTop by remember { mutableStateOf<String?>(null) }

    fun close() {
        onSave(layout.with(names, hidden, keepServerOrder = names == serverOrder))
        onDismiss()
    }

    fun move(name: String, to: Int) {
        val from = names.indexOf(name)
        if (to !in names.indices || from == to) return
        names = names.toMutableList().apply { add(to, removeAt(from)) }
        scope.launch {
            val shown = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (shown.isNotEmpty() && (to <= shown.first() || to >= shown.last())) listState.scrollToItem((to - shown.size / 2).coerceAtLeast(0))
        }
    }

    LaunchedEffect(Unit) {
        repeat(10) {
            withFrameNanos { }
            if (runCatching { doneFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = ::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.padding(16.dp).widthIn(max = 780.dp).fillMaxHeight().border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("category_organizer")) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(tr("Bouquets : %1", tr(section.label)), 20.sp, FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(tr("Terminé"), null, primary = true, modifier = Modifier.focusRequester(doneFocus).testTag("organizer_done"), onClick = ::close)
                    PillButton(tr("Tout afficher"), null, primary = false) { hidden = emptySet() }
                    PillButton(tr("Tout masquer"), null, primary = false) { hidden = names.toSet() }
                    PillButton(tr("Ordre du serveur"), null, primary = false) { names = serverOrder }
                }
                if (names.isEmpty()) Label(tr("Aucun bouquet dans cette rubrique"), 14.sp, color = SoftText)
                else if (hidden.size == names.size) Label(tr("Laissez au moins un bouquet visible, sinon tous restent affichés."), 13.sp, color = SoftText)
                LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(names, key = { _, name -> name }) { index, name ->
                        val isHidden = name in hidden
                        val topFocus = remember { FocusRequester() }
                        LaunchedEffect(nextTop) {
                            if (nextTop == name) {
                                withFrameNanos { }
                                runCatching { topFocus.requestFocus() }
                                nextTop = null
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().panel().padding(horizontal = 12.dp, vertical = 4.dp)) {
                            Label("$name  (${counts[name] ?: 0})", 14.sp, FontWeight.Medium, color = if (isHidden) SoftText.copy(alpha = 0.55f) else Color.White, modifier = Modifier.weight(1f))
                            OrderButton(Icons.Default.VerticalAlignTop, tr("Mettre %1 en premier", name), Modifier.focusRequester(topFocus).testTag("top_$name")) {
                                val following = names.getOrNull(index + 1)
                                if (index > 0) {
                                    // On reste à la même place dans la liste, pour pouvoir remonter d'autres bouquets.
                                    names = listOf(name) + (names - name)
                                    nextTop = following
                                }
                            }
                            OrderButton(Icons.Default.KeyboardArrowUp, tr("Monter %1", name), Modifier.testTag("up_$name")) { move(name, index - 1) }
                            OrderButton(Icons.Default.KeyboardArrowDown, tr("Descendre %1", name), Modifier.testTag("down_$name")) { move(name, index + 1) }
                            OrderButton(
                                if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                if (isHidden) tr("Afficher %1", name) else tr("Masquer %1", name), Modifier.testTag("hide_$name"), dimmed = isHidden
                            ) { hidden = if (isHidden) hidden - name else hidden + name }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderButton(icon: ImageVector, label: String, modifier: Modifier, dimmed: Boolean = false, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(44.dp).tvClickable(CircleShape, onClick)) {
        Icon(icon, contentDescription = label, tint = if (dimmed) SoftText.copy(alpha = 0.55f) else Color.White, modifier = Modifier.size(24.dp))
    }
}
