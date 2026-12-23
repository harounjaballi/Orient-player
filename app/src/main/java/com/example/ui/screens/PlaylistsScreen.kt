package com.example.ui.screens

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
    onAdd: (name: String, protocol: PlaylistProtocol, serverUrl: String, username: String, password: String, stalkerMac: String) -> Unit,
    onImportFile: (Uri) -> Unit,
    onRefresh: () -> Unit,
    onDelete: (PlaylistConfigEntity) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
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
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                    modifier = Modifier.testTag("add_playlist_btn")
                ) {
                    ButtonLabel(Icons.Default.Add, "Ajouter")
                }
                OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) {
                    ButtonLabel(Icons.Default.FolderOpen, "Fichier M3U")
                }
                OutlinedButton(onClick = onRefresh, enabled = !isRefreshing) {
                    ButtonLabel(Icons.Default.Refresh, if (isRefreshing) "Mise à jour…" else "Actualiser")
                }
            }
        }
        if (clientSiteUrl.startsWith("https://")) {
            item {
                Text(
                    text = "Plus simple au clavier : ajoutez vos playlists depuis $clientSiteUrl avec votre adresse MAC et votre clé appareil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTextSecondary
                )
            }
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    text = "Aucune playlist pour le moment. Ajoutez la vôtre pour voir vos chaînes, films et séries.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OrientTextSecondary,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            PlaylistCard(playlist = playlist, isImporting = playlist.id in importingIds, onDelete = { pendingDelete = playlist })
        }
    }

    if (showAddDialog) {
        AddPlaylistDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, protocol, url, user, pass, mac ->
                showAddDialog = false
                onAdd(name, protocol, url, user, pass, mac)
            }
        )
    }
    pendingDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer « ${playlist.name} » ?") },
            text = { Text("Ses chaînes, films, séries et favoris seront retirés de l'application.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onDelete(playlist)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrientCoralRed)
                ) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Annuler") } }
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
private fun PlaylistCard(playlist: PlaylistConfigEntity, isImporting: Boolean, onDelete: () -> Unit) {
    val protocolLabel = PlaylistProtocol.entries.find { it.name == playlist.protocol }?.label ?: playlist.protocol
    val updated = if (playlist.lastUpdatedMillis > 0L) {
        "Mise à jour le " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(playlist.lastUpdatedMillis))
    } else {
        "Pas encore importée"
    }
    Surface(
        color = OrientDeepNavy,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    text = "$protocolLabel • ${playlist.channelCount} chaînes • ${playlist.vodCount} films • ${playlist.seriesCount} séries",
                    style = MaterialTheme.typography.bodySmall,
                    color = OrientTurquoise
                )
                if (isImporting) {
                    Text(
                        text = "Téléchargement en cours… Cela peut prendre quelques minutes pour une grande playlist.",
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
                        Text("Erreur : ${playlist.lastError}", style = MaterialTheme.typography.bodySmall, color = OrientCoralRed)
                    }
                }
            }
            if (!isImporting) IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_playlist_${playlist.id}")) {
                Icon(Icons.Default.Delete, contentDescription = "Supprimer ${playlist.name}", tint = OrientCoralRed)
            }
        }
    }
}

@Composable
private fun AddPlaylistDialog(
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
            serverUrl.isBlank() -> "Collez d'abord le lien ou l'adresse du serveur."
            protocol == PlaylistProtocol.XTREAM && (username.isBlank() || password.isBlank()) ->
                "Saisissez le nom d'utilisateur et le mot de passe, ou choisissez M3U si vous avez un lien complet."
            else -> ""
        }
        if (error.isEmpty()) onConfirm(name, protocol, serverUrl, username, password, stalkerMac)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter une playlist") },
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
                DialogField(serverUrl, if (protocol == PlaylistProtocol.M3U) "Adresse du fichier M3U (http…)" else "Adresse du serveur (http…)", isUrl = true) {
                    serverUrl = it
                    if (IptvProtocolService.looksLikeM3uUrl(it)) protocol = PlaylistProtocol.M3U
                }
                if (error.isNotEmpty()) {
                    Text(error, style = MaterialTheme.typography.bodySmall, color = OrientCoralRed)
                }
                if (protocol == PlaylistProtocol.XTREAM) {
                    DialogField(username, "Nom d'utilisateur") { username = it }
                    DialogField(password, "Mot de passe", isPassword = true) { password = it }
                }
                if (protocol == PlaylistProtocol.STALKER) {
                    DialogField(stalkerMac, "Adresse MAC du portail (vide : celle de l'app)") { stalkerMac = it }
                }
                DialogField(name, "Nom (facultatif)") { name = it }
            }
        },
        confirmButton = {
            Button(onClick = { submit() }) {
                Text("Ajouter")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun DialogField(value: String, label: String, isPassword: Boolean = false, isUrl: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isUrl) KeyboardType.Uri else if (isPassword) KeyboardType.Password else KeyboardType.Text
        ),
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth()
    )
}
