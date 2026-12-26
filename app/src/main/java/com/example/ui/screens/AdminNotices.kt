package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.i18n.tr
import com.example.data.remote.AdminNotice
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientGradients
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import kotlinx.coroutines.delay

private const val BANNER_MS = 15_000L

/** Message de l'administrateur. Pendant une vidéo, un bandeau suffit ; la fenêtre s'ouvre ensuite, à la sortie du lecteur. */
@Composable
internal fun AdminNoticeHost(notices: List<AdminNotice>, isPlaying: Boolean, onClose: (Long) -> Unit) {
    val notice = notices.firstOrNull() ?: return
    if (isPlaying) NoticeBanner(notice) else NoticeDialog(notice) { onClose(notice.id) }
}

@Composable
private fun NoticeDialog(notice: AdminNotice, onClose: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Dialog(onDismissRequest = onClose) {
        Surface(color = OrientDeepNavy, shape = shape, modifier = Modifier.widthIn(max = 520.dp).border(1.5.dp, OrientGradients.ActiveBorderBrush, shape).testTag("admin_notice")) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = OrientTurquoise)
                    Text(notice.title, color = Color.White, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    notice.body, color = OrientTextSecondary, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())
                )
                PillButton(tr("Fermer"), null, primary = true, modifier = Modifier.align(Alignment.End).testTag("admin_notice_close"), onClick = onClose)
            }
        }
    }
}

@Composable
private fun NoticeBanner(notice: AdminNotice) {
    var visible by remember(notice.id) { mutableStateOf(true) }
    LaunchedEffect(notice.id) {
        delay(BANNER_MS)
        visible = false
    }
    if (!visible) return
    val shape = RoundedCornerShape(12.dp)
    Box(modifier = Modifier.fillMaxSize().padding(top = 84.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.TopCenter) {
        Surface(color = OrientDeepNavy.copy(alpha = 0.92f), shape = shape, modifier = Modifier.widthIn(max = 620.dp).border(1.dp, OrientTurquoise.copy(alpha = 0.6f), shape).testTag("admin_notice_banner")) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = OrientTurquoise)
                Column {
                    Text(notice.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(notice.body, color = OrientTextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
