package com.example.ui.screens

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import com.example.ui.viewmodel.OrientViewModel
import com.example.ui.theme.SoftText
import com.example.ui.theme.TileBlue
import com.example.ui.theme.SelectedBlue
import com.example.ui.theme.SelectedBorder
import androidx.compose.material.icons.filled.CheckCircle
import com.example.core.i18n.tr
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.PlaylistConfigEntity
import com.example.data.local.PlaylistProtocol
import com.example.data.remote.IptvProtocolService
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientTurquoise
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistConfigEntity>,
    clientSiteUrl: String,
    isRefreshing: Boolean,
    importingIds: Set<Long>,
    activeId: Long,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
    onImportFile: (Uri) -> Unit,
    onRefresh: () -> Unit,
    onDelete: (PlaylistConfigEntity) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<PlaylistConfigEntity?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("playlists_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                    modifier = Modifier.testTag("add_playlist_btn")
                ) {
                    ButtonLabel(Icons.Default.Add, tr("Ajouter"))
                }
                OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                    ButtonLabel(Icons.Default.FolderOpen, tr("Fichier M3U"))
                }
                OutlinedButton(onClick = onRefresh, enabled = !isRefreshing) {
                    ButtonLabel(Icons.Default.Refresh, if (isRefreshing) tr("Mise à jour…") else tr("Actualiser"))
                }
            }
        }
        if (clientSiteUrl.startsWith("https://")) {
            item {
                Text(
                    text = tr("Plus simple au clavier : ajoutez vos playlists depuis %1 avec votre adresse MAC et votre clé appareil.", clientSiteUrl),
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTextSecondary
                )
            }
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    text = tr("Aucune playlist pour le moment. Ajoutez la vôtre pour voir vos chaînes, films et séries."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OrientTextSecondary,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            PlaylistCard(
                playlist = playlist,
                isActive = playlist.id == activeId,
                isImporting = playlist.id in importingIds,
                // Un second appui sur la playlist affichée revient à toutes les playlists.
                onSelect = { onSelect(if (playlist.id == activeId) OrientViewModel.ALL_PLAYLISTS else playlist.id) },
                onDelete = { pendingDelete = playlist }
            )
        }
    }

    pendingDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Supprimer « %1 » ?", playlist.name)) },
            text = { Text(tr("Ses chaînes, films, séries et favoris seront retirés de l'application.")) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDelete(playlist)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrientCoralRed)
                ) { Text(tr("Supprimer")) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(tr("Annuler")) } }
        )
    }
}

@Composable
private fun ButtonLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(6.dp))
    Text(label, color = Color.White)
}

@Composable
private fun PlaylistCard(playlist: PlaylistConfigEntity, isActive: Boolean, isImporting: Boolean, onSelect: () -> Unit, onDelete: () -> Unit) {
    val protocolLabel = PlaylistProtocol.entries.find { it.name == playlist.protocol }?.label ?: playlist.protocol
    val updated = if (playlist.lastUpdatedMillis > 0L) {
        tr("Mise à jour le %1", SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(playlist.lastUpdatedMillis)))
    } else {
        tr("Pas encore importée")
    }
    // La corbeille est dans la carte : à la télécommande, il faut indiquer le chemin pour y aller et en revenir.
    val cardFocus = remember { FocusRequester() }
    val deleteFocus = remember { FocusRequester() }
    Surface(
        color = OrientDeepNavy,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .focusRequester(cardFocus)
            .focusProperties { if (!isImporting) end = deleteFocus }
            .fillMaxWidth()
            .border(if (isActive) 2.dp else 1.dp, if (isActive) SelectedBorder else OrientBorderBlue, RoundedCornerShape(16.dp))
            .tvClickable(RoundedCornerShape(16.dp), onClick = onSelect)
            .testTag("playlist_card_${playlist.id}")
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    text = tr("%1 • %2 chaînes • %3 films • %4 séries", protocolLabel, playlist.channelCount, playlist.vodCount, playlist.seriesCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTurquoise
                )
                if (isImporting) {
                    Text(
                        text = tr("Téléchargement en cours… Cela peut prendre quelques minutes pour une grande playlist."),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    LinearProgressIndicator(
                        color = OrientTurquoise,
                        trackColor = OrientBorderBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("playlist_importing")
                    )
                } else {
                    Text(updated, style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                    if (playlist.lastError.isNotEmpty()) {
                        Text(tr("Erreur : %1", playlist.lastError), style = MaterialTheme.typography.bodySmall, color = OrientCoralRed)
                    }
                }
            }
            if (isActive) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SelectedBorder, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("Affichée"), style = MaterialTheme.typography.bodySmall, color = SelectedBorder)
                Spacer(modifier = Modifier.width(8.dp))
            }
            if (!isImporting) IconButton(onClick = onDelete, modifier = Modifier.focusRequester(deleteFocus).focusProperties { start = cardFocus }.testTag("delete_playlist_${playlist.id}")) {
                Icon(Icons.Default.Delete, contentDescription = tr("Supprimer %1", playlist.name), tint = OrientCoralRed)
            }
        }
    }
}

/** Choix de la playlist affichée, ouvert depuis l'accueil ou le menu. */
@Composable
internal fun PlaylistChooserDialog(
    playlists: List<PlaylistConfigEntity>,
    activeId: Long,
    importingIds: Set<Long>,
    onSelect: (Long) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Choisissez la playlist à afficher")) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    ChooserRow(tr("Toutes les playlists"), "", activeId == OrientViewModel.ALL_PLAYLISTS, "choose_playlist_all") {
                        onSelect(OrientViewModel.ALL_PLAYLISTS)
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    val detail = if (playlist.id in importingIds) tr("Téléchargement en cours…")
                    else tr("%1 chaînes • %2 films • %3 séries", playlist.channelCount, playlist.vodCount, playlist.seriesCount)
                    ChooserRow(playlist.name, detail, playlist.id == activeId, "choose_playlist_${playlist.id}") { onSelect(playlist.id) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onAdd) { Text(tr("Ajouter une playlist")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Annuler")) } }
    )
}

@Composable
private fun ChooserRow(title: String, detail: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) SelectedBlue else TileBlue)
            .border(if (selected) 2.dp else 1.dp, if (selected) SelectedBorder else OrientBorderBlue, shape)
            .tvClickable(shape, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Label(title, 15.sp, FontWeight.Bold)
            if (detail.isNotEmpty()) Label(detail, 12.sp, color = SoftText)
        }
        if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun AddPlaylistDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, PlaylistProtocol, String, String, String, String) -> Unit
) {
    var protocol by remember { mutableStateOf(PlaylistProtocol.XTREAM) }
    var name by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var stalkerMac by remember { mutableStateOf("") }

    var error by remember { mutableStateOf("") }

    fun submit() {
        error = when {
            serverUrl.isBlank() -> tr("Collez d'abord le lien ou l'adresse du serveur.")
            protocol == PlaylistProtocol.XTREAM && (username.isBlank() || password.isBlank()) ->
                tr("Saisissez le nom d'utilisateur et le mot de passe, ou choisissez M3U si vous avez un lien complet.")
            else -> ""
        }
        if (error.isEmpty()) onConfirm(name, protocol, serverUrl, username, password, stalkerMac)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Ajouter une playlist")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PlaylistProtocol.XTREAM to "Xtream", PlaylistProtocol.M3U to "M3U", PlaylistProtocol.STALKER to "Stalker")
                        .forEach { (value, label) ->
                            FilterChip(selected = protocol == value, onClick = { protocol = value }, label = { Text(label) })
                        }
                }
                DialogField(serverUrl, if (protocol == PlaylistProtocol.M3U) tr("Adresse du fichier M3U (http…)") else tr("Adresse du serveur (http…)"), isUrl = true) {
                    serverUrl = it
                    if (IptvProtocolService.looksLikeM3uUrl(it)) protocol = PlaylistProtocol.M3U
                }
                if (error.isNotEmpty()) {
                    Text(error, style = MaterialTheme.typography.bodySmall, color = OrientCoralRed)
                }
                if (protocol == PlaylistProtocol.XTREAM) {
                    DialogField(username, tr("Nom d'utilisateur")) { username = it }
                    DialogField(password, tr("Mot de passe"), isPassword = true) { password = it }
                }
                if (protocol == PlaylistProtocol.STALKER) {
                    DialogField(stalkerMac, tr("Adresse MAC du portail (vide : celle de l'app)")) { stalkerMac = it }
                }
                DialogField(name, tr("Nom (facultatif)")) { name = it }
            }
        },
        confirmButton = {
            Button(onClick = { submit() }) {
                Text(tr("Ajouter"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Annuler")) } }
    )
}

@Composable
private fun DialogField(value: String, label: String, isPassword: Boolean = false, isUrl: Boolean = false, onChange: (String) -> Unit) = TvEditable(RoundedCornerShape(6.dp)) { field ->
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isUrl) KeyboardType.Uri else if (isPassword) KeyboardType.Password else KeyboardType.Text
        ),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = field.fillMaxWidth()
    )
}
