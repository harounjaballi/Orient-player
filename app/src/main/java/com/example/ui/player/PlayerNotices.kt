package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.i18n.tr
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientMidnightDark
import com.example.ui.theme.OrientTurquoise

private const val STEP_MS = 5_000L

/** Petit message posé sur la vidéo, avec un bouton. */
@Composable
internal fun PlayerNotice(title: String, detail: String, action: String, tag: String, modifier: Modifier = Modifier, buttonModifier: Modifier = Modifier, onAction: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .background(OrientMidnightDark.copy(alpha = 0.92f), shape)
            .border(1.dp, OrientTurquoise.copy(alpha = 0.6f), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(tag)
    ) {
        if (title.isNotEmpty()) Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, color = OrientTurquoise, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue, contentColor = Color.White),
            modifier = buttonModifier.testTag("${tag}_action")
        ) { Text(action) }
    }
}

/** Début et fin de l'intro de la série. [positionMs] est l'endroit du film à l'ouverture. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IntroDialog(seriesId: Long, positionMs: Long, onClose: () -> Unit) {
    val known = remember(seriesId) { SeriesPlayback.introOf(seriesId) }
    var start by remember { mutableLongStateOf(known?.startMs ?: 0L) }
    var end by remember { mutableLongStateOf(known?.endMs ?: positionMs) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Intro de la série")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Valable pour tous les épisodes de cette série."), style = MaterialTheme.typography.bodySmall)
                TimeRow(tr("Début"), start, positionMs, "intro_start") { start = it }
                TimeRow(tr("Fin"), end, positionMs, "intro_end") { end = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IntroMode.entries.forEach { mode ->
                        FilterChip(selected = SeriesPlayback.introMode == mode, onClick = { SeriesPlayback.chooseIntroMode(mode) }, label = { Text(tr(mode.label)) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = end > start,
                onClick = { SeriesPlayback.setIntro(seriesId, Intro(start, end)); onClose() },
                modifier = Modifier.testTag("intro_save")
            ) { Text(tr("Enregistrer")) }
        },
        dismissButton = {
            if (known != null) TextButton(onClick = { SeriesPlayback.setIntro(seriesId, null); onClose() }) { Text(tr("Supprimer")) }
            TextButton(onClick = onClose) { Text(tr("Fermer")) }
        }
    )
}

@Composable
private fun TimeRow(label: String, value: Long, positionMs: Long, tag: String, onChange: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label  ${formatDurationMs(value)}", modifier = Modifier.width(104.dp), fontWeight = FontWeight.Bold)
        TextButton(onClick = { onChange((value - STEP_MS).coerceAtLeast(0L)) }) { Text("−5 s") }
        TextButton(onClick = { onChange(value + STEP_MS) }) { Text("+5 s") }
        OutlinedButton(onClick = { onChange(positionMs) }, modifier = Modifier.testTag("${tag}_here")) { Text(tr("Ici")) }
    }
}
