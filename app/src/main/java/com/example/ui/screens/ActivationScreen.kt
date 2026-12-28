package com.example.ui.screens

import com.example.ui.theme.usesRemote
import com.example.core.Renewal
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import android.content.Intent
import com.example.ui.theme.SoftText
import com.example.core.i18n.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.core.security.DeviceIdentity
import com.example.core.security.QrCodeGenerator
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceStatus
import com.example.data.local.SubscriptionPlan
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY_MS = 86_400_000L

/** Premier écran après l'installation, puis écran de blocage quand l'essai ou l'activation est terminé. */
@Composable
fun ActivationScreen(
    identity: DeviceIdentity,
    device: DeviceEntity?,
    status: String,
    serverStatus: String,
    isChecking: Boolean,
    whatsapp: String = "",
    onRefresh: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val refreshFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Sur un appareil lent, le bouton peut ne pas être encore posé.
        repeat(10) {
            if (runCatching { refreshFocus.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }

    val qrCode = remember(identity) {
        QrCodeGenerator.generateActivationQrBitmap(identity.virtualMac, identity.activationCode, identity.deviceKey, 420).asImageBitmap()
    }
    // Abonnement ou essai terminé : le QR code mène au revendeur, pas à l'ajout d'une playlist.
    val renewLink = if (whatsapp.isNotEmpty() && status == DeviceStatus.EXPIRED.name) Renewal.whatsappLink(whatsapp, identity.virtualMac) else null
    val renewQr = remember(renewLink) { renewLink?.let { QrCodeGenerator.bitmap(it).asImageBitmap() } }
    val isTrial = device?.subscriptionPlan == SubscriptionPlan.TRIAL.name
    val isActive = status == DeviceStatus.ACTIVE.name
    val expiresAt = device?.expirationDateMillis ?: 0L
    val daysLeft = ((expiresAt - System.currentTimeMillis() + DAY_MS - 1) / DAY_MS).coerceAtLeast(0L)
    val hasEndDate = expiresAt > 0L && device?.subscriptionPlan != SubscriptionPlan.PERMANENT.name

    val title = when {
        device == null -> if (isChecking) tr("Connexion au serveur…") else tr("Bienvenue")
        isActive && isTrial -> if (daysLeft > 1) tr("Essai gratuit : %1 jours restants", daysLeft) else tr("Essai gratuit : %1 jour restant", daysLeft)
        isActive -> tr("Application activée")
        status == DeviceStatus.EXPIRED.name && isTrial -> tr("Essai gratuit terminé")
        status == DeviceStatus.EXPIRED.name -> tr("Activation expirée")
        status == DeviceStatus.BLOCKED.name -> tr("Appareil bloqué")
        else -> tr("Activation nécessaire")
    }
    val help = when {
        device == null -> tr("Vérifiez la connexion Internet, puis choisissez Refresh.")
        isActive -> tr("Choisissez Refresh pour entrer dans l'application.")
        status == DeviceStatus.BLOCKED.name -> tr("Contactez votre revendeur en lui donnant l'adresse MAC.")
        else -> tr("Pour continuer, envoyez l'adresse MAC à votre revendeur. Après l'activation, choisissez Refresh.")
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawWaves() }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("activation_screen")
    ) {
        // Téléphone : tout doit tenir sans défiler, et l'adresse MAC rester entière.
        val compact = maxHeight < 440.dp || maxWidth < 800.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 16.dp else 28.dp, vertical = if (compact) 10.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandName(if (compact) 22.sp else 28.sp)
                Spacer(modifier = Modifier.weight(1f))
                Label(tr("Version %1", BuildConfig.VERSION_NAME), 12.sp, color = SoftText)
            }

            Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .panel()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (compact) 14.dp else 32.dp, vertical = if (compact) 10.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 13.dp, Alignment.CenterVertically)
                ) {
                    Text(
                        title,
                        color = if (isActive || device == null) Color.White else OrientCoralRed,
                        fontSize = if (compact) 19.sp else 30.sp,
                        lineHeight = if (compact) 24.sp else 37.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(help, color = SoftText, fontSize = if (compact) 13.sp else 17.sp, lineHeight = if (compact) 17.sp else 23.sp)
                    InfoRow(tr("Adresse MAC"), identity.virtualMac, compact, important = true)
                    InfoRow(tr("Code (clé appareil)"), identity.deviceKey, compact, important = true)
                    InfoRow(tr("Statut"), if (isActive && isTrial) tr("Essai gratuit") else DeviceStatus.entries.find { it.name == status }?.let { tr(it.label) } ?: status, compact)
                    if (hasEndDate) InfoRow(if (isActive) tr("Valable jusqu'au") else tr("Terminé le"), SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date(expiresAt)), compact)
                    InfoRow(tr("Appareil"), identity.deviceModel, compact)
                    InfoRow(tr("Serveur"), tr(serverStatus), compact)
                }

                Column(
                    modifier = Modifier
                        .width(if (compact) 196.dp else 300.dp)
                        .fillMaxHeight()
                        .panel()
                        .padding(if (compact) 8.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .padding(6.dp)
                    ) { Image(renewQr ?: qrCode, contentDescription = if (renewQr == null) tr("QR code pour ajouter une playlist") else tr("QR code WhatsApp"), modifier = Modifier.size(if (compact) 116.dp else 196.dp)) }
                    Text(if (renewLink != null) tr("Scannez ce code pour renouveler par WhatsApp :") else tr("Ajoutez votre playlist en scannant ce code ou sur :"), color = SoftText, fontSize = if (compact) 11.sp else 15.sp, lineHeight = if (compact) 15.sp else 20.sp, textAlign = TextAlign.Center)
                    Text(
                        if (renewLink != null) "\u200E+$whatsapp" else BuildConfig.CLIENT_SITE_URL.removePrefix("https://"),
                        color = OrientGold, fontSize = if (compact) 11.sp else 15.sp, lineHeight = if (compact) 15.sp else 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
                PillButton(
                    if (isChecking) tr("Vérification…") else "Refresh", Icons.Default.Refresh, primary = true,
                    modifier = Modifier.width(210.dp).focusRequester(refreshFocus).testTag("activation_refresh"), onClick = onRefresh
                )
                if (renewLink != null && !usesRemote()) PillButton(tr("Ouvrir WhatsApp"), null, primary = false, modifier = Modifier.testTag("activation_whatsapp")) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(renewLink))) }
                }
                PillButton("Exit", Icons.AutoMirrored.Filled.ExitToApp, primary = false, modifier = Modifier.width(210.dp).testTag("activation_exit"), onClick = onExit)
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, compact: Boolean, important: Boolean = false) {
    val size = when {
        important -> if (compact) 18.sp else 28.sp
        else -> if (compact) 13.sp else 18.sp
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(label, if (compact) 12.sp else 17.sp, color = SoftText, modifier = Modifier.width(if (compact) 118.dp else 200.dp))
        Label(value, size, if (important) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}
