package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.core.Diagnostics
import com.example.core.i18n.tr
import com.example.core.security.DeviceIdentity
import com.example.data.local.PlaylistConfigEntity
import com.example.data.remote.IptvProtocolService
import com.example.data.remote.SupabaseService
import com.example.ui.player.OpeningTimes
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientEmerald
import com.example.ui.theme.OrientGold
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientTextSecondary
import java.util.Locale

private enum class Health { WAITING, INFO, GOOD, WEAK, BAD }
private data class Reading(val text: String, val health: Health)

/** Internet, serveurs et version, pour trouver d'où vient un problème. Les mesures se suivent : ensemble, elles se fausseraient. */
@Composable
internal fun DiagnosticDialog(identity: DeviceIdentity, playlists: List<PlaylistConfigEntity>, hasNewerVersion: suspend () -> Boolean?, onDismiss: () -> Unit) {
    val readings = remember { mutableStateMapOf<String, Reading>() }
    var run by remember { mutableIntStateOf(0) }
    val closeFocus = remember { FocusRequester() }
    val tested = remember { playlists.take(5) }

    LaunchedEffect(Unit) {
        repeat(10) {
            withFrameNanos { }
            if (runCatching { closeFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    LaunchedEffect(run) {
        readings.clear()
        val ping = Diagnostics.internetMillis()
        readings["internet"] = when {
            ping == null -> Reading(tr("Pas de réponse"), Health.BAD)
            else -> Reading("$ping ms", if (ping < 200) Health.GOOD else Health.WEAK)
        }
        val speed = if (ping == null) null else Diagnostics.megabits { readings["speed"] = Reading(megabits(it), Health.WAITING) }
        readings["speed"] = when {
            speed == null -> Reading(tr("Mesure impossible"), Health.BAD)
            speed >= 25 -> Reading(tr("%1 : suffisant pour la 4K", megabits(speed)), Health.GOOD)
            speed >= 10 -> Reading(tr("%1 : suffisant pour la Full HD", megabits(speed)), Health.GOOD)
            speed >= 4 -> Reading(tr("%1 : HD possible, avec des coupures", megabits(speed)), Health.WEAK)
            else -> Reading(tr("%1 : trop lent pour la HD", megabits(speed)), Health.BAD)
        }
        for (playlist in tested) {
            val check = IptvProtocolService.check(playlist)
            readings["playlist${playlist.id}"] = when {
                check.error != null -> Reading(check.error, Health.BAD)
                check.maxConnections > 0 && check.connections >= check.maxConnections ->
                    Reading(tr("%1 ms, connexions utilisées : %2 sur %3", check.millis, check.connections, check.maxConnections), Health.WEAK)
                check.maxConnections > 0 -> Reading(tr("%1 ms, connexions utilisées : %2 sur %3", check.millis, check.connections, check.maxConnections), if (check.millis < 1_500) Health.GOOD else Health.WEAK)
                check.millis < 0 -> Reading(tr("Fichier gardé sur l'appareil"), Health.GOOD)
                else -> Reading("${check.millis} ms", if (check.millis < 1_500) Health.GOOD else Health.WEAK)
            }
        }
        readings["version"] = when (hasNewerVersion()) {
            true -> Reading(tr("%1, une nouvelle version existe", BuildConfig.VERSION_NAME), Health.WEAK)
            false -> Reading(tr("%1, la dernière", BuildConfig.VERSION_NAME), Health.GOOD)
            null -> Reading(BuildConfig.VERSION_NAME, Health.INFO)
        }
        readings["opening"] = OpeningTimes.typical()?.let {
            Reading(tr("Connexion %1 s, image %2 s", seconds(it.connectionMs), seconds(it.imageMs)), if (it.connectionMs + it.imageMs < 2_000) Health.GOOD else Health.WEAK)
        } ?: Reading(tr("Regardez d'abord une chaîne"), Health.INFO)
        val orient = SupabaseService.responseMillis(identity)
        readings["orient"] = if (orient == null) Reading(tr("Pas de réponse"), Health.BAD) else Reading("$orient ms", if (orient < 1_500) Health.GOOD else Health.WEAK)
    }

    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.padding(20.dp).widthIn(max = 680.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("diagnostic_dialog")) {
            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Diagnostic"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Line(tr("Internet"), readings["internet"])
                    Line(tr("Vitesse"), readings["speed"])
                    tested.forEach { Line(tr("Serveur de %1", it.name), readings["playlist${it.id}"]) }
                    Line(tr("Ouverture des chaînes"), readings["opening"])
                    Line(tr("Serveur Orient Player"), readings["orient"])
                    Line(tr("Version de l'application"), readings["version"])
                    Line(tr("Appareil"), Reading("${identity.deviceModel}, Android ${Build.VERSION.RELEASE}", Health.INFO))
                    Line("MAC", Reading(identity.virtualMac, Health.INFO))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(tr("Fermer"), null, primary = true, modifier = Modifier.focusRequester(closeFocus).testTag("diagnostic_close"), onClick = onDismiss)
                    PillButton(tr("Recommencer"), null, primary = false) { run++ }
                }
            }
        }
    }
}

private fun seconds(ms: Long) = String.format(Locale.US, "%.1f", ms / 1_000.0)

private fun megabits(value: Double) = String.format(Locale.US, if (value < 10) "%.1f Mbit/s" else "%.0f Mbit/s", value)

@Composable
private fun Line(label: String, reading: Reading?) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = OrientTextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.4f))
        Text(
            reading?.text ?: tr("Mesure en cours…"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.6f),
            color = when (reading?.health) {
                null, Health.WAITING -> OrientTextSecondary
                Health.INFO -> Color.White
                Health.GOOD -> OrientEmerald
                Health.WEAK -> OrientGold
                Health.BAD -> OrientCoralRed
            }
        )
    }
}
