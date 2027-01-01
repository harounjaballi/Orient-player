package com.example.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.i18n.tr
import com.example.ui.theme.LineBlue
import com.example.ui.theme.LogoBox
import com.example.ui.theme.SoftText
import com.example.ui.theme.VioletLight
import com.example.ui.viewmodel.ActivePlaybackItem
import kotlinx.coroutines.delay

/** Une chaîne ouverte plus vite que ça n'affiche aucun chargement. */
private const val BAR_AFTER_MS = 500L
private const val SLOW_AFTER_MS = 6_000L
private const val BAR_TURN_MS = 1_300L
private const val BAR_PART = 0.35f

/** Vrai quand [streamUrl] s'ouvre depuis [afterMs]. */
@Composable
private fun isLate(streamUrl: String, afterMs: Long): Boolean {
    var late by remember(streamUrl) { mutableStateOf(false) }
    LaunchedEffect(streamUrl) {
        delay(afterMs)
        late = true
    }
    return late
}

/** Barre fine qui glisse pendant l'ouverture d'une chaîne. Sans pourcentage : la réponse du serveur ne se prévoit pas. */
@Composable
internal fun OpeningBar(streamUrl: String, modifier: Modifier = Modifier) {
    if (!isLate(streamUrl, BAR_AFTER_MS)) return
    // Suit l'horloge de l'écran : une animation ordinaire resterait figée sur une box où elles sont désactivées.
    val turn = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { turn.floatValue = FastOutSlowInEasing.transform((it - start) % BAR_TURN_MS / BAR_TURN_MS.toFloat()) }
    }
    val track = LineBlue.copy(alpha = 0.6f)
    val color = VioletLight
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .testTag("opening_bar")
            .drawBehind {
                drawRect(track)
                val from = ((1f + BAR_PART) * turn.floatValue - BAR_PART) * size.width
                val start = from.coerceAtLeast(0f)
                val end = (from + BAR_PART * size.width).coerceAtMost(size.width)
                drawRect(color, Offset(start, 0f), Size((end - start).coerceAtLeast(0f), size.height))
            }
    )
}

/** Après quelques secondes, dit que l'attente vient de la chaîne. */
@Composable
internal fun SlowChannelText(streamUrl: String, modifier: Modifier = Modifier) {
    if (isLate(streamUrl, SLOW_AFTER_MS)) Text(
        tr("La chaîne met du temps à répondre"), color = SoftText, style = MaterialTheme.typography.bodyMedium, modifier = modifier.testTag("opening_slow")
    )
}

/** Logo, numéro, nom et programme de la chaîne qui s'ouvre, en bas à gauche. */
@Composable
internal fun OpeningChannel(item: ActivePlaybackItem, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier.testTag("opening_channel")) {
        var loaded by remember(item.logoOrPosterUrl) { mutableStateOf(false) }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(76.dp, 54.dp).clip(RoundedCornerShape(8.dp)).then(if (loaded) Modifier else Modifier.background(LogoBox))
        ) {
            val initials = item.title.substringAfter(". ").filter { it.isLetterOrDigit() }.take(3).uppercase()
            if (!loaded) Text(initials, color = SoftText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (item.logoOrPosterUrl.isNotEmpty()) AsyncImage(
                model = item.logoOrPosterUrl, contentDescription = null, contentScale = ContentScale.Fit, onSuccess = { loaded = true }, modifier = Modifier.fillMaxSize()
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotEmpty()) Text(item.subtitle, color = SoftText, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
