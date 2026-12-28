package com.example.ui.player

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.tr
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.usesRemote
import kotlinx.coroutines.delay

/** Arrêt programmé de la lecture. Il ne survit pas à la fermeture de l'application. */
object SleepTimer {
    val CHOICES = listOf(30, 60, 90, 120)
    private const val WARNING_MS = 60_000L

    /** Durée choisie, en minutes ; null : pas d'arrêt prévu. */
    var minutes by mutableStateOf<Int?>(null)
        private set
    private var endsAt by mutableStateOf(0L)

    /** Dernière minute : OK annule l'arrêt. */
    var isEnding by mutableStateOf(false)
        private set

    /** Le lecteur doit noter la position et se fermer. */
    var isDue by mutableStateOf(false)
        private set

    fun set(minutes: Int?, now: Long = SystemClock.elapsedRealtime()) {
        this.minutes = minutes
        endsAt = now + (minutes ?: 0) * 60_000L
        isEnding = false
        isDue = false
    }

    internal suspend fun run(now: () -> Long = SystemClock::elapsedRealtime) {
        if (minutes == null) return
        delay((endsAt - WARNING_MS - now()).coerceAtLeast(0L))
        isEnding = true
        delay((endsAt - now()).coerceAtLeast(0L))
        isEnding = false
        isDue = true
    }

    /** Relance l'attente à chaque nouveau choix, puis appelle [onStopped] quand plus rien ne joue. */
    @Composable
    internal fun Host(isPlaying: Boolean, modifier: Modifier, onStopped: () -> Unit) {
        LaunchedEffect(minutes, endsAt) { run() }
        LaunchedEffect(isDue, isPlaying) {
            if (isDue && !isPlaying) {
                set(null)
                onStopped()
            }
        }
        if (isEnding) Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
                .padding(bottom = 40.dp)
                .background(OrientDeepNavy.copy(alpha = 0.94f), RoundedCornerShape(16.dp))
                .border(1.5.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
                .clickable(enabled = !usesRemote()) { set(null) }
                .padding(horizontal = 26.dp, vertical = 14.dp)
                .testTag("sleep_warning")
        ) {
            Text(tr("La lecture s'arrête dans moins d'une minute"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(if (usesRemote()) tr("Appuyez sur OK pour continuer à regarder") else tr("Touchez ici pour continuer à regarder"), color = OrientTextSecondary, fontSize = 13.sp)
        }
    }

    @Composable
    internal fun Dialog(onDismiss: () -> Unit) = AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Arrêter la lecture dans")) },
        text = {
            Column {
                (listOf<Int?>(null) + CHOICES).forEach { choice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { set(choice); onDismiss() }.padding(vertical = 8.dp).testTag("sleep_${choice ?: 0}")
                    ) {
                        RadioButton(selected = minutes == choice, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (choice == null) tr("Jamais") else tr("%1 minutes", choice))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Fermer")) } }
    )
}
