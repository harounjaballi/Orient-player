package com.example.ui.screens

import com.example.BuildConfig
import com.example.core.UpdateState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.core.i18n.tr
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.security.DeviceIdentity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientCoralRed
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.player.PlayerEngine
import com.example.ui.player.PlayerEngines
import com.example.ui.player.IntroMode
import com.example.ui.player.SeriesPlayback
import com.example.ui.player.SubtitleSize
import com.example.ui.player.TrackLanguage
import com.example.ui.player.TrackPreferences
import com.example.ui.theme.OrientElectricBlue
import com.example.ui.theme.OrientSurfaceNavy
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.theme.OrientThemeStyle
import com.example.ui.theme.OrientTurquoise
import com.example.ui.viewmodel.AppLanguage
import com.example.ui.viewmodel.CatalogSection

@Composable
fun SettingsScreen(
    identity: DeviceIdentity,
    currentLanguage: AppLanguage,
    currentTheme: OrientThemeStyle,
    autoUpdatePlaylist: Boolean,
    parentalEnabled: Boolean,
    cacheSizeLabel: String,
    serverStatus: String,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (OrientThemeStyle) -> Unit,
    onSelectPlayer: (PlayerEngine) -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onUpdateParental: (enabled: Boolean, currentPin: String, newPin: String) -> Unit,
    onRefreshPlaylists: () -> Unit,
    onClearCache: () -> Unit,
    onResetApp: () -> Unit,
    update: UpdateState,
    onCheckUpdate: () -> Unit,
    startOnLastChannel: Boolean,
    onToggleStartOnLast: (Boolean) -> Unit,
    onOrganize: (CatalogSection) -> Unit,
    onDiagnostic: () -> Unit
) {
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Langue & Thème Visuel
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = OrientTurquoise)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("Langue de l'Interface"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(tr("Version %1", BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = currentLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrientElectricBlue,
                                    selectedLabelColor = Color.White,
                                    containerColor = OrientSurfaceNavy,
                                    labelColor = OrientTextSecondary
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ColorLens, contentDescription = null, tint = OrientTurquoise)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("Thème Graphique ORIENT PLAYER"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OrientThemeStyle.entries.forEach { style ->
                            FilterChip(
                                selected = currentTheme == style,
                                onClick = { onSelectTheme(style) },
                                label = { Text(tr(style.label)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrientElectricBlue,
                                    selectedLabelColor = Color.White,
                                    containerColor = OrientSurfaceNavy,
                                    labelColor = OrientTextSecondary
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, tint = OrientTurquoise)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("Lecteur vidéo"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayerEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = PlayerEngines.choice == engine,
                                onClick = { onSelectPlayer(engine) },
                                label = { Text(tr(engine.label)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrientElectricBlue,
                                    selectedLabelColor = Color.White,
                                    containerColor = OrientSurfaceNavy,
                                    labelColor = OrientTextSecondary
                                )
                            )
                        }
                    }
                    Text(
                        text = tr("Automatique : ExoPlayer, puis VLC si un son ou une image n’est pas pris en charge."),
                        style = MaterialTheme.typography.bodySmall,
                        color = OrientTextSecondary
                    )
                }
            }
        }

        // 2. Mise à jour de Playlist & Synchronisation
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Mise à jour automatique des Playlists & EPG"),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("Actualise automatiquement les flux M3U, Xtream Codes et Stalker Portal au démarrage"),
                                style = MaterialTheme.typography.bodySmall,
                                color = OrientTextSecondary
                            )
                        }
                        Switch(
                            checked = autoUpdatePlaylist,
                            onCheckedChange = onToggleAutoUpdate
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRefreshPlaylists,
                        colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue),
                        modifier = Modifier.testTag("settings_refresh_playlist_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Forcer la synchronisation des Playlists & EPG"))
                    }
                }
            }
        }

        // Bouquets et démarrage
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp)).testTag("settings_categories")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(tr("Masquer et ranger les bouquets"), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(tr("Gardez seulement les bouquets utiles, dans l'ordre que vous voulez."), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CatalogSection.entries.forEach { section ->
                            PillButton(tr(section.label), null, primary = false, modifier = Modifier.testTag("organize_${section.name}")) { onOrganize(section) }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Démarrer sur la dernière chaîne"), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(tr("À l'ouverture, la dernière chaîne regardée s'affiche en plein écran."), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                        }
                        Switch(checked = startOnLastChannel, onCheckedChange = onToggleStartOnLast, modifier = Modifier.testTag("settings_start_last"))
                    }
                }
            }
        }

        // Langues du son et des sous-titres
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp)).testTag("settings_tracks")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ChoiceRow(tr("Langue du son préférée"), listOf(null) + TrackLanguage.entries, TrackPreferences.audio, { it?.label ?: tr("Automatique") }) { TrackPreferences.chooseAudio(it) }
                    Spacer(modifier = Modifier.height(14.dp))
                    ChoiceRow(tr("Sous-titres préférés"), listOf(null) + TrackLanguage.entries, TrackPreferences.subtitles, { it?.label ?: tr("Désactivés") }) { TrackPreferences.chooseSubtitles(it) }
                    Spacer(modifier = Modifier.height(14.dp))
                    ChoiceRow(tr("Taille des sous-titres"), SubtitleSize.entries, TrackPreferences.subtitleSize, { tr(it.label) }) { TrackPreferences.chooseSubtitleSize(it) }
                    Text(tr("Appliqué quand la vidéo propose cette langue. Vous pouvez toujours changer pendant la lecture."), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                }
            }
        }

        // Séries
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp)).testTag("settings_series")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Lire l'épisode suivant automatiquement"), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(tr("À la fin d'un épisode, le suivant commence tout seul."), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                        }
                        Switch(checked = SeriesPlayback.autoNext, onCheckedChange = { SeriesPlayback.chooseAutoNext(it) })
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(tr("Intro des séries"), style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(tr("Notez le début et la fin de l'intro avec le bouton Intro du lecteur, une seule fois par série."), style = MaterialTheme.typography.bodySmall, color = OrientTextSecondary)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IntroMode.entries.forEach { mode ->
                            FilterChip(
                                selected = SeriesPlayback.introMode == mode,
                                onClick = { SeriesPlayback.chooseIntroMode(mode) },
                                label = { Text(tr(mode.label)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OrientElectricBlue, selectedLabelColor = Color.White,
                                    containerColor = OrientSurfaceNavy, labelColor = OrientTextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }

        // 3. Contrôle Parental
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = OrientTurquoise)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = tr("Contrôle Parental (PIN Sécurisé)"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tr("Verrouille les contenus adultes. Saisissez le code actuel (0000 par défaut) avant toute modification."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OrientTextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = parentalEnabled,
                            onCheckedChange = {
                                onUpdateParental(it, currentPinInput, "")
                                currentPinInput = ""
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PinField(currentPinInput, tr("Code PIN actuel")) { currentPinInput = it }
                        PinField(newPinInput, tr("Nouveau code")) { newPinInput = it }
                        Button(
                            onClick = {
                                onUpdateParental(parentalEnabled, currentPinInput, newPinInput)
                                currentPinInput = ""
                                newPinInput = ""
                            },
                            enabled = currentPinInput.length == 4 && newPinInput.length == 4,
                            colors = ButtonDefaults.buttonColors(containerColor = OrientElectricBlue)
                        ) {
                            Text(tr("Enregistrer PIN"))
                        }
                    }
                }
            }
        }

        // 4. Gestion du Cache & Réinitialisation
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = tr("Gestion du Cache Vidéo & EPG"),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr("Taille actuelle du cache : %1", tr(cacheSizeLabel)),
                                style = MaterialTheme.typography.bodySmall,
                                color = OrientTurquoise
                            )
                        }

                        OutlinedButton(
                            onClick = onClearCache,
                            modifier = Modifier.testTag("settings_clear_cache_btn")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, tint = OrientTurquoise)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Vider le Cache"), color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("settings_reset_app_btn")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, tint = OrientCoralRed)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Effacer les playlists et le contenu"), color = OrientCoralRed)
                    }
                }
            }
        }

        // 5. Informations de l'Application & Appareil
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = OrientDeepNavy),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, OrientBorderBlue, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = OrientTurquoise)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("Informations Système ORIENT PLAYER"),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(tr("Version %1", BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = Color.White)
                        PillButton(tr("Rechercher une mise à jour"), null, primary = false, modifier = Modifier.testTag("settings_update"), onClick = onCheckUpdate)
                        PillButton(tr("Diagnostic"), null, primary = false, modifier = Modifier.testTag("settings_diagnostic"), onClick = onDiagnostic)
                        val result = when (update) {
                            UpdateState.Checking -> tr("Recherche…")
                            UpdateState.UpToDate -> tr("Vous avez la dernière version.")
                            UpdateState.CheckFailed -> tr("Recherche impossible. Vérifiez Internet.")
                            else -> ""
                        }
                        Text(result, style = MaterialTheme.typography.bodySmall, color = OrientTurquoise)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr("Adresse MAC Virtuelle : %1", identity.virtualMac),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        color = OrientTurquoise
                    )
                    Text(
                        text = tr("Code d'Activation : %1  •  Clé Appareil : %2", identity.activationCode, identity.deviceKey),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    Text(
                        text = tr("Plateforme : %1 (%2) • Lecteurs : ExoPlayer et VLC", identity.deviceType, identity.deviceModel),
                        style = MaterialTheme.typography.bodySmall,
                        color = OrientTextSecondary
                    )
                    Text(
                        text = tr("VLC : moteur LibVLC de VideoLAN, licence LGPL 2.1 (code.videolan.org/videolan/libvlcjni)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = OrientTextSecondary
                    )
                    Text(
                        text = tr("Serveur : %1", tr(serverStatus)),
                        style = MaterialTheme.typography.bodySmall,
                        color = OrientTurquoise
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(tr("Réinitialiser ORIENT PLAYER ?")) },
            text = {
                Text(tr("Les chaînes, films, favoris et playlists de cet appareil seront effacés. L'adresse MAC et l'abonnement sont conservés, et les playlists enregistrées sur le serveur seront récupérées de nouveau."))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetApp()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OrientCoralRed)
                ) {
                    Text(tr("Confirmer la Réinitialisation"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(tr("Annuler"))
                }
            }
        )
    }
}

@Composable
private fun PinField(value: String, label: String, onChange: (String) -> Unit) = TvEditable(RoundedCornerShape(6.dp)) { field ->
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) onChange(it) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = field.width(170.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(title: String, choices: List<T>, selected: T, label: @Composable (T) -> String, onChoose: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        choices.forEach { choice ->
            FilterChip(
                selected = choice == selected,
                onClick = { onChoose(choice) },
                label = { Text(label(choice)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = OrientElectricBlue, selectedLabelColor = Color.White,
                    containerColor = OrientSurfaceNavy, labelColor = OrientTextSecondary
                )
            )
        }
    }
}
