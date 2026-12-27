package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.UpdateState
import com.example.core.i18n.tr
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise

/** Nouvelle version : proposition, téléchargement, puis installation par Android. */
@Composable
internal fun UpdateDialog(state: UpdateState, onDownload: (Int) -> Unit, onInstall: (Int) -> Unit, onOpenPermission: () -> Unit, onDismiss: () -> Unit) {
    val text: String
    val action: String?
    val onAction: () -> Unit
    when (state) {
        is UpdateState.Available -> {
            text = tr("La version %1 est prête. Vos playlists, favoris et réglages sont conservés.", "1.0.${state.build}")
            action = tr("Mettre à jour")
            onAction = { onDownload(state.build) }
        }
        is UpdateState.Downloading -> {
            text = tr("Téléchargement : %1 %", state.percent)
            action = null
            onAction = {}
        }
        is UpdateState.NeedsPermission -> {
            text = tr("Android demande votre accord une seule fois : autorisez Orient Player à installer des applications. Si l'app se ferme, rouvrez-la et choisissez Mettre à jour.")
            action = tr("Ouvrir les réglages")
            onAction = onOpenPermission
        }
        is UpdateState.Ready -> {
            text = tr("Le téléchargement est terminé. Confirmez l'installation à l'écran.")
            action = tr("Installer")
            onAction = { onInstall(state.build) }
        }
        is UpdateState.Failed -> {
            text = tr("La mise à jour n'a pas pu être téléchargée. Vérifiez Internet et l'espace libre, puis réessayez.")
            action = tr("Réessayer")
            onAction = { onDownload(state.build) }
        }
        else -> return
    }
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.widthIn(max = 520.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("update_dialog")) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = OrientTurquoise)
                    Text(tr("Nouvelle version disponible"), color = Color.White, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                }
                Text(text, color = OrientTextSecondary, style = MaterialTheme.typography.bodyLarge)
                if (state is UpdateState.Downloading) LinearProgressIndicator(progress = { state.percent / 100f }, color = OrientTurquoise, modifier = Modifier.fillMaxWidth())
                if (action != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.align(Alignment.End)) {
                    PillButton(action, null, primary = true, modifier = Modifier.testTag("update_action"), onClick = onAction)
                    PillButton(tr("Plus tard"), null, primary = false, modifier = Modifier.testTag("update_later"), onClick = onDismiss)
                }
            }
        }
    }
}
