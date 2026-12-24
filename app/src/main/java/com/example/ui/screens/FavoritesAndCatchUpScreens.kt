package com.example.ui.screens

import com.example.core.i18n.tr
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CatchUpProgram
import com.example.data.local.LiveChannelEntity
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientGold
import com.example.ui.theme.OrientSurfaceNavy
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise

@Composable
fun CatchUpScreen(
    channels: List<LiveChannelEntity>,
    selectedChannel: LiveChannelEntity?,
    message: String,
    onSelectChannel: (LiveChannelEntity) -> Unit,
    programs: List<CatchUpProgram>,
    searchQuery: String,
    onPlayCatchUp: (CatchUpProgram) -> Unit
) {
    val replayChannels = remember(channels) { channels.filter { it.hasCatchUp } }
    val dayFilters = remember(programs) { listOf("Tous les jours") + programs.map { it.dayLabel }.distinct() }
    var selectedDay by remember(selectedChannel?.id) { mutableStateOf("Tous les jours") }

    val filtered = remember(programs, selectedDay, searchQuery) {
        val byDay = if (selectedDay == "Tous les jours") {
            programs
        } else {
            programs.filter { it.dayLabel.equals(selectedDay, ignoreCase = true) }
        }
        if (searchQuery.isBlank()) {
            byDay
        } else {
            byDay.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.channelName.contains(searchQuery, ignoreCase = true) ||
                    it.category.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("catchup_screen")
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(replayChannels, key = { it.id }) { channel ->
                FilterChip(
                    selected = selectedChannel?.id == channel.id,
                    onClick = { onSelectChannel(channel) },
                    label = { Text(channel.name) }
                )
            }
        }
        val info = when {
            replayChannels.isEmpty() -> tr("Aucune de vos chaînes ne propose de replay.")
            selectedChannel == null -> tr("Choisissez une chaîne pour voir ses émissions en replay.")
            else -> message
        }
        if (info.isNotEmpty()) {
            Text(
                text = info,
                style = MaterialTheme.typography.bodyMedium,
                color = OrientTextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(dayFilters) { day ->
                FilterChip(
                    selected = selectedDay == day,
                    onClick = { selectedDay = day },
                    label = { Text(tr(day), style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OrientElectricBlue,
                        selectedLabelColor = Color.White,
                        containerColor = OrientSurfaceNavy,
                        labelColor = OrientTextSecondary
                    )
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filtered, key = { it.id }) { prog ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
                        .clickable { onPlayCatchUp(prog) }
                        .testTag("catchup_card_${prog.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = prog.channelLogo,
                            contentDescription = prog.channelName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = OrientTurquoise.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "${prog.dayLabel} • ${prog.timeSlot}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OrientTurquoise,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = prog.channelName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = OrientGold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = prog.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = prog.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = OrientTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Button(
                            onClick = { onPlayCatchUp(prog) },
                            colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                            modifier = Modifier.testTag("play_catchup_btn_${prog.id}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("Replay"))
                        }
                    }
                }
            }
        }
    }
}
