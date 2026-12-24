package com.example.ui.screens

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

/** Champ de texte : à la télécommande, le clavier s'ouvre seulement avec OK, pas au passage de la sélection. */
@Composable
internal fun TvEditable(shape: Shape, modifier: Modifier = Modifier, field: @Composable (Modifier) -> Unit) {
    val remote = usesRemote()
    val keyboard = LocalSoftwareKeyboardController.current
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
                .focusRequester(requester)
                .onFocusChanged {
                    if (wasFocused && !it.isFocused) editing = false
                    wasFocused = it.isFocused
                }
                .focusProperties { canFocus = !remote || editing }
        )
    }
}
