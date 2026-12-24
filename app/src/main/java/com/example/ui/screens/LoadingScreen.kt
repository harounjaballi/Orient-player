package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.tr
import com.example.ui.theme.SoftText
import com.example.ui.theme.VioletLight
import kotlinx.coroutines.delay

private const val SKIP_DELAY_MS = 20_000L

/** Entre l'activation (ou le lancement) et l'accueil : la playlist est téléchargée et lue avant d'ouvrir l'application. */
@Composable
internal fun LoadingScreen(isDownloading: Boolean, onSkip: () -> Unit) {
    var canSkip by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SKIP_DELAY_MS)
        canSkip = true
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawWaves() }
            .padding(24.dp)
            .testTag("loading_screen"),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandName(34.sp)
        CircularProgressIndicator(color = VioletLight, modifier = Modifier.size(38.dp))
        Label(if (isDownloading) tr("Téléchargement de la playlist…") else tr("Chargement de la playlist…"), 17.sp, FontWeight.Medium)
        if (isDownloading) {
            Text(
                tr("Le premier téléchargement peut prendre une à deux minutes."),
                color = SoftText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
        if (canSkip) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            PillButton(tr("Ouvrir sans attendre"), null, primary = true, modifier = Modifier.focusRequester(focus), onClick = onSkip)
        }
    }
}
