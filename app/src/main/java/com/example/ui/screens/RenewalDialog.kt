package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.Renewal
import com.example.core.i18n.tr
import com.example.core.security.QrCodeGenerator
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import com.example.ui.theme.usesRemote

/** Fin d'abonnement proche. [whatsapp] vide : le client est invité à contacter son revendeur, sans QR code. */
@Composable
internal fun RenewalDialog(renewal: Renewal, whatsapp: String, mac: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    val link = if (whatsapp.isEmpty()) null else Renewal.whatsappLink(whatsapp, mac)
    val title = when {
        renewal.daysLeft <= 1 -> if (renewal.isTrial) tr("Votre essai gratuit se termine dans moins de 24 heures") else tr("Votre abonnement se termine dans moins de 24 heures")
        renewal.isTrial -> tr("Votre essai gratuit se termine dans %1 jours", renewal.daysLeft)
        else -> tr("Votre abonnement se termine dans %1 jours", renewal.daysLeft)
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.padding(24.dp).widthIn(max = 620.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("renewal_dialog")) {
            Row(modifier = Modifier.padding(22.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                if (link != null) {
                    val qr = remember(link) { QrCodeGenerator.bitmap(link).asImageBitmap() }
                    Image(qr, contentDescription = tr("QR code WhatsApp"), modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)).testTag("renewal_qr"))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, color = Color.White, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (link == null) tr("Pour continuer, donnez l'adresse MAC à votre revendeur.") else tr("Pour renouveler, scannez ce code avec votre téléphone : WhatsApp s'ouvre avec le message déjà écrit."),
                        color = OrientTextSecondary, style = MaterialTheme.typography.bodyMedium
                    )
                    if (whatsapp.isNotEmpty()) Text("WhatsApp : +$whatsapp", color = OrientTurquoise, style = MaterialTheme.typography.bodyMedium)
                    Text("MAC : $mac", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Une télé n'a pas WhatsApp : le bouton sert aux téléphones.
                        if (link != null && !usesRemote()) PillButton(tr("Ouvrir WhatsApp"), null, primary = true) {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                        }
                        PillButton(tr("Fermer"), null, primary = link == null || usesRemote(), modifier = Modifier.testTag("renewal_close"), onClick = onDismiss)
                    }
                }
            }
        }
    }
}
