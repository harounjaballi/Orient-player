package com.example.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.i18n.tr
import com.example.ui.theme.OrientBorderBlue
import com.example.ui.theme.OrientDeepNavy
import com.example.ui.theme.OrientTextSecondary
import com.example.ui.viewmodel.TypedChannel

/** Chiffre de la télécommande, ou null pour une autre touche. */
internal fun digitOf(keyCode: Int): Int? = when (keyCode) {
    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
    else -> null
}

/** Les chiffres composent un numéro ; OK l'ouvre tout de suite et Retour l'annule. Un champ de texte garde ses chiffres pour lui. */
internal fun Modifier.channelNumberKeys(isTyping: Boolean, onDigit: (Int) -> Boolean, onConfirm: () -> Unit, onCancel: () -> Unit, onGuide: () -> Boolean, onPreviousChannel: () -> Boolean) = this
    .onPreviewKeyEvent { event ->
        if (!isTyping) return@onPreviewKeyEvent false
        val released = event.nativeKeyEvent.action == KeyEvent.ACTION_UP
        when (event.nativeKeyEvent.keyCode) {
            // Au relâchement : sinon la chaîne sélectionnée dans la liste recevrait la fin de l'appui et s'ouvrirait à la place.
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (released) onConfirm()
            KeyEvent.KEYCODE_BACK -> if (!released) onCancel()
            else -> return@onPreviewKeyEvent false
        }
        true
    }
    .onKeyEvent { event ->
        if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_GUIDE && event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) return@onKeyEvent onGuide()
        if (event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_LAST_CHANNEL && event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) return@onKeyEvent onPreviousChannel()
        val digit = digitOf(event.nativeKeyEvent.keyCode)
        digit != null && event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && event.nativeKeyEvent.repeatCount == 0 && onDigit(digit)
    }

@Composable
internal fun TypedChannelCard(typed: TypedChannel, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .padding(32.dp)
            .background(OrientDeepNavy.copy(alpha = 0.94f), shape)
            .border(1.5.dp, OrientBorderBlue, shape)
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .widthIn(max = 320.dp)
            .testTag("typed_channel")
    ) {
        Label(typed.digits, 40.sp, FontWeight.Bold, color = Color.White)
        Label(typed.name ?: tr("Aucune chaîne à ce numéro"), 15.sp, color = if (typed.name == null) OrientTextSecondary else Color.White)
    }
}
