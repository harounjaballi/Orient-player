package com.example.ui.screens

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.ui.theme.usesRemote

/**
 * Champ de texte : à la télécommande, le clavier s'ouvre seulement avec OK, pas au passage de la sélection.
 * Une fois le clavier fermé, les flèches servent de nouveau à se déplacer et non à bouger le curseur.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvEditable(shape: Shape, modifier: Modifier = Modifier, field: @Composable (Modifier) -> Unit) {
    val remote = usesRemote()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val frameRequester = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }

    LaunchedEffect(editing) {
        if (editing) {
            withFrameNanos { }
            requester.requestFocus()
            keyboard?.show()
        }
    }
    // Clavier fermé : le champ garde la sélection, mais n'est plus en saisie.
    val keyboardVisible = WindowInsets.isImeVisible
    var keyboardSeen by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardVisible, editing) {
        if (!editing) keyboardSeen = false
        else if (keyboardVisible) keyboardSeen = true
        else if (remote && keyboardSeen) {
            editing = false
            repeat(3) {
                withFrameNanos { }
                runCatching { frameRequester.requestFocus() }
            }
        }
    }

    Box(modifier.focusRequester(frameRequester).then(if (remote && !editing) Modifier.tvClickable(shape) { editing = true } else Modifier)) {
        field(
            Modifier
                .onPreviewKeyEvent { event ->
                    if (!remote || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                        Key.DirectionCenter -> keyboard?.show()
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .focusRequester(requester)
                .onFocusChanged {
                    if (wasFocused && !it.isFocused) editing = false
                    wasFocused = it.isFocused
                }
                .focusProperties { canFocus = !remote || editing }
        )
    }
}
