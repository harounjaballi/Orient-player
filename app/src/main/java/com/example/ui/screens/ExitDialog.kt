package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.i18n.tr
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients

/** « Non » est choisi d'avance : un appui de trop sur la télécommande ne ferme pas l'application. */
@Composable
internal fun ExitDialog(onExit: () -> Unit, onStay: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val stayFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(10) {
            withFrameNanos { }
            if (runCatching { stayFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    Dialog(onDismissRequest = onStay) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.widthIn(max = 460.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("exit_dialog")) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("Voulez-vous quitter l'application ?"), color = Color.White, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(tr("Non, rester"), null, primary = true, modifier = Modifier.focusRequester(stayFocus).testTag("exit_no"), onClick = onStay)
                    PillButton(tr("Oui, quitter"), null, primary = false, modifier = Modifier.testTag("exit_yes"), onClick = onExit)
                }
            }
        }
    }
}
