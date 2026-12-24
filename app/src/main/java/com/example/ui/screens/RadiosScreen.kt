package com.example.ui.screens

import com.example.ui.theme.VioletLight
import com.example.ui.theme.SoftText
import com.example.ui.theme.SelectedBorder
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.LineBlue
import com.example.core.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.RadioStation
import com.example.ui.player.RadioState
import com.example.ui.player.rememberRadioState
import com.example.ui.viewmodel.OrientNavTab

private const val ALL_COUNTRIES = "Toutes"

@Composable
fun RadiosScreen(
    stations: List<RadioStation>,
    message: String,
    searchQuery: String,
    tabTitle: (OrientNavTab) -> String,
    onSelectTab: (OrientNavTab) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenFullscreen: (RadioStation) -> Unit
) {
    var country by remember { mutableStateOf(ALL_COUNTRIES) }
    var chosen by remember { mutableStateOf<RadioStation?>(null) }
    var isListening by remember { mutableStateOf(false) }

    val countries = remember(stations) {
        stations.groupingBy { it.country.ifBlank { tr("Autres") } }.eachCount()
            .map { OrientCategory(it.key, it.value, Icons.Default.Public to Color(0xFF7FB2FF)) }
    }
    val visible = remember(stations, country, searchQuery) {
        stations.filter {
            (country == ALL_COUNTRIES || it.country.ifBlank { tr("Autres") } == country) &&
                (searchQuery.isBlank() || listOf(it.name, it.genre, it.country).any { text -> text.contains(searchQuery, ignoreCase = true) })
        }
    }
    val current = chosen ?: visible.firstOrNull()
    val state = rememberRadioState(if (isListening) current?.streamUrl else null)
    val toggle = { isListening = !isListening && current != null }

    OrientFrame(
        currentTab = OrientNavTab.RADIOS,
        tabTitle = tabTitle,
        onSelectTab = onSelectTab,
        commands = {
            MenuCommand(onOpenMenu)
            OkCommand(if (isListening) tr("Arrêter") else tr("Écouter"), toggle)
            BackCommand { onSelectTab(OrientNavTab.HOME_HUB) }
            Command(tr("Plein écran"), { current?.let(onOpenFullscreen) }) {
                Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
    ) { showPromo ->
        Column(modifier = Modifier.weight(0.215f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryPanel(
                first = OrientCategory(ALL_COUNTRIES, stations.size),
                categories = countries,
                pinned = null,
                selected = country,
                onSelect = { country = it },
                modifier = Modifier.weight(1f)
            )
            if (showPromo) PromoCard()
        }
        if (visible.isEmpty()) {
            EmptyPanel(if (stations.isEmpty()) message else tr("Aucune radio ici"), Modifier.weight(0.425f))
        } else {
            LazyColumn(
                state = remember(country, searchQuery) { LazyListState() },
                modifier = Modifier
                    .weight(0.425f)
                    .fillMaxHeight()
                    .panel()
            ) {
                items(visible, key = { it.id }) { station ->
                    StationRow(station, selected = station.id == current?.id, listening = isListening) {
                        if (station.id == current?.id) toggle()
                        else isListening = true
                        chosen = station
                    }
                }
            }
        }
        if (current == null) EmptyPanel(tr("Choisissez une radio"), Modifier.weight(0.36f))
        else StationPanel(current, isListening, state, toggle, Modifier.weight(0.36f))
    }
}

@Composable
private fun StationRow(station: RadioStation, selected: Boolean, listening: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier
                    .clip(PanelShape)
                    .background(SelectedBlue)
                    .border(2.dp, SelectedBorder, PanelShape)
                else Modifier
            )
            .tvClickable(PanelShape, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("radio_card_${station.id}")
    ) {
        Artwork(
            station.logoUrl, station.name.take(3).uppercase(),
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp)),
            ContentScale.Fit
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Label(station.name, 14.sp, if (selected) FontWeight.Bold else FontWeight.Medium)
            Label(station.genre.ifEmpty { station.country }, 11.sp, color = SoftText)
        }
        if (selected) {
            Icon(
                imageVector = if (listening) Icons.Default.GraphicEq else Icons.Default.PlayArrow,
                contentDescription = null, tint = VioletLight, modifier = Modifier.size(22.dp)
            )
        }
    }
    if (!selected) HorizontalDivider(color = LineBlue.copy(alpha = 0.35f), modifier = Modifier.padding(horizontal = 8.dp))
}

@Composable
private fun StationPanel(station: RadioStation, listening: Boolean, state: RadioState, onToggle: () -> Unit, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
        modifier = modifier
            .fillMaxHeight()
            .panel()
            .padding(16.dp)
            .testTag("radio_detail")
    ) {
        Artwork(
            station.logoUrl, station.name,
            Modifier
                .size(118.dp)
                .clip(RoundedCornerShape(16.dp)),
            ContentScale.Fit
        )
        Text(
            text = station.name,
            color = Color.White,
            fontSize = 19.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Label(listOf(station.country, station.quality).filter { it.isNotBlank() }.joinToString(" • "), 12.sp, color = SoftText)
        if (station.genre.isNotEmpty()) Label(station.genre, 12.sp, color = SoftText)
        PillButton(
            label = if (listening) tr("Arrêter") else tr("Écouter"),
            icon = if (listening) Icons.Default.Stop else Icons.Default.PlayArrow,
            primary = true,
            modifier = Modifier.testTag("radio_play_button"),
            onClick = onToggle
        )
        val status = when {
            !listening -> ""
            state == RadioState.PLAYING -> tr("En cours d'écoute")
            state == RadioState.ERROR -> tr("Cette radio ne répond pas")
            else -> tr("Connexion…")
        }
        Label(status, 12.sp, color = if (state == RadioState.ERROR) Color(0xFFFF7A8A) else VioletLight)
    }
}
