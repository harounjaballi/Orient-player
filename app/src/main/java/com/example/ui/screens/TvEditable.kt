package com.example.ui.screens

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
@Composable
internal fun TvEditable(shape: Shape, modifier: Modifier = Modifier, field: @Composable (Modifier) -> Unit) {
    val remote = usesRemote()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }

    LaunchedEffect(editing) {
        if (editing) {
            withFrameNanos { }
            requester.requestFocus()
            keyboard?.show()
        }
    }
    Box(modifier.then(if (remote && !editing) Modifier.tvClickable(shape) { editing = true } else Modifier)) {
        field(
            Modifier
                .onPreviewKeyEvent { event ->
                    if (!remote || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Clavier ouvert, les flèches vont au clavier ; ici, il est donc fermé.
                    when (event.key) {
                        Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                        Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                        Key.DirectionLeft -> focusManager.moveFocus(FocusDirection.Left)
                        Key.DirectionRight -> focusManager.moveFocus(FocusDirection.Right)
                        Key.DirectionCenter -> {
                            keyboard?.show()
                            true
                        }
                        else -> false
                    }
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
