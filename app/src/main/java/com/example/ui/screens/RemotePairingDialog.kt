package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.i18n.tr
import com.example.core.security.QrCodeGenerator
import com.example.remote.OrientRemote
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import kotlinx.coroutines.delay

private const val NEW_CODE_MS = 4 * 60_000L

/** QR code à scanner pour transformer un téléphone en télécommande. */
@Composable
internal fun RemotePairingDialog(remote: OrientRemote, onDismiss: () -> Unit) {
    val phones = remote.pairing.phones
    // Nouveau QR à chaque connexion, et avant que l'ancien ne soit périmé.
    LaunchedEffect(phones) {
        while (true) {
            remote.openPairing()
            delay(if (remote.address == null) 3_000L else NEW_CODE_MS)
        }
    }
    DisposableEffect(Unit) { onDispose { remote.closePairing() } }
    val address = remote.address
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = OrientDeepNavy, shape = shape,
            modifier = Modifier.padding(24.dp).widthIn(max = 600.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("remote_pairing")
        ) {
            Row(modifier = Modifier.padding(22.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                if (address != null) {
                    val qr = remember(address) { QrCodeGenerator.bitmap(address).asImageBitmap() }
                    Image(qr, contentDescription = tr("QR code de la télécommande"), modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)).testTag("remote_qr"))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Orient Remote", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (address == null) {
                        Text(tr("Connectez la télévision au Wi-Fi ou au câble réseau, puis revenez ici."), color = OrientTextSecondary, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(tr("1. Mettez le téléphone sur le même Wi-Fi que la télévision."), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text(tr("2. Scannez ce code avec l'appareil photo."), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text(tr("3. Ouvrez le lien : la télécommande s'affiche."), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text(tr("Ce code sert une seule fois. Ne le montrez qu'aux personnes de la maison."), color = OrientTextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (phones.isNotEmpty()) Text(
                        tr("Connecté : %1", phones.joinToString { it.name }), color = OrientTurquoise,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("remote_phones")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(tr("Fermer"), null, primary = true, modifier = Modifier.testTag("remote_close"), onClick = onDismiss)
                        if (phones.isNotEmpty()) PillButton(tr("Déconnecter"), null, primary = false) { remote.pairing.forgetAll() }
                    }
                }
            }
        }
    }
}
