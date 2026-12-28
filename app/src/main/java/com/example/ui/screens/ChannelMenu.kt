package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.LiveChannelEntity
import com.example.ui.theme.rememberTvFocusScope
import com.example.ui.viewmodel.Catalog

/** Bouquets et chaînes par-dessus la chaîne en plein écran, qui continue de jouer. */
@Composable
internal fun ChannelMenu(
    catalog: Catalog<LiveChannelEntity>,
    initialCategory: String,
    selectedChannel: LiveChannelEntity?,
    isLocked: (LiveChannelEntity) -> Boolean,
    onSelectCategory: (String) -> Unit,
    onSelectChannel: (LiveChannelEntity) -> Unit,
    onToggleFavorite: (LiveChannelEntity) -> Unit,
    onVerifyParentalPin: (String) -> Boolean,
    onClose: () -> Unit
) {
    // Le zapping a pu quitter le bouquet choisi : on ouvre alors celui de la chaîne en cours.
    var category by remember {
        val isInside = selectedChannel == null || channelsIn(catalog, initialCategory).any { it.id == selectedChannel.id }
        mutableStateOf(if (isInside) initialCategory else selectedChannel!!.category)
    }
    var lockedChannel by remember { mutableStateOf<LiveChannelEntity?>(null) }
    val categories = remember(catalog) { liveCategories(catalog) }
    val focus = rememberTvFocusScope("channel_menu", enabled = lockedChannel == null)

    fun open(channel: LiveChannelEntity) {
        onSelectCategory(category)
        onSelectChannel(channel)
        onClose()
    }

    BackHandler(onBack = onClose)

    // L'appui sur OK qui a ouvert le menu, s'il est long, ne doit pas aussi choisir une chaîne.
    var isReady by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.62f)
            .background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.75f), 0.85f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent))
            .onPreviewKeyEvent { event ->
                val key = event.nativeKeyEvent
                // Compose se servirait de Retour pour changer la sélection au lieu de fermer.
                if (key.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (key.action == KeyEvent.ACTION_UP) onClose()
                    return@onPreviewKeyEvent true
                }
                if (isReady || key.keyCode != KeyEvent.KEYCODE_DPAD_CENTER && key.keyCode != KeyEvent.KEYCODE_ENTER) return@onPreviewKeyEvent false
                val isNewPress = key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0
                if (isNewPress || key.action == KeyEvent.ACTION_UP) isReady = true
                !isNewPress
            }
            .testTag("channel_menu")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.94f)
                .padding(14.dp)
                .then(focus.root)
        ) {
            CategoryPanel(
                first = OrientCategory("Toutes", catalog.all.size),
                categories = categories,
                pinned = OrientCategory("Favoris", catalog.favorites.size),
                selected = category,
                onSelect = { category = it },
                isClosed = true,
                modifier = Modifier.weight(0.42f).fillMaxHeight()
            )
            Box(modifier = Modifier.weight(0.58f).fillMaxHeight().then(focus.target)) {
                ChannelPanel(
                    channels = channelsIn(catalog, category),
                    selectedChannelId = selectedChannel?.id,
                    listKey = category,
                    hasPlaylist = true,
                    isImporting = false,
                    isLocked = isLocked,
                    onClick = { if (isLocked(it)) lockedChannel = it else open(it) },
                    onToggleFavorite = onToggleFavorite,
                    onAddPlaylist = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    lockedChannel?.let { channel ->
        ParentalPinDialog(
            channelName = channel.name,
            onVerify = onVerifyParentalPin,
            onDismiss = { lockedChannel = null },
            onUnlocked = { open(channel) }
        )
    }
}
