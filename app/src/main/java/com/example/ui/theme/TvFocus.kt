package com.example.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Vrai quand l'utilisateur se sert de la télécommande et non du doigt. */
@Composable
internal fun usesRemote(): Boolean = LocalInputModeManager.current.inputMode == InputMode.Keyboard

/**
 * Garde toujours un élément sélectionné pour la télécommande. Quand l'élément sélectionné disparaît
 * (changement de page, retour du lecteur), la sélection revient dans [target], sinon les flèches ne répondent plus.
 */
internal class TvFocusScope {
    var hasFocus by mutableStateOf(false)
    private val rootRequester = FocusRequester()
    private val targetRequester = FocusRequester()

    val root: Modifier get() = Modifier.focusRequester(rootRequester).onFocusChanged { hasFocus = it.hasFocus }.focusGroup()
    val target: Modifier get() = Modifier.focusRequester(targetRequester).focusGroup()

    suspend fun restore() {
        delay(80) // laisse l'écran choisir lui-même son premier élément
        var attempt = 0
        while (!hasFocus) {
            runCatching { (if (attempt++ % 4 == 3) rootRequester else targetRequester).requestFocus() }
            delay(60)
        }
    }
}

@Composable
internal fun rememberTvFocusScope(enabled: Boolean = true): TvFocusScope {
    val scope = remember { TvFocusScope() }
    val active = enabled && usesRemote()
    LaunchedEffect(active, scope.hasFocus) { if (active && !scope.hasFocus) scope.restore() }
    return scope
}

/** Contour blanc autour de l'élément sélectionné à la télécommande, pour tout ce qui est cliquable. */
internal object TvFocusIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = OutlineNode(interactionSource)
    override fun hashCode() = 1
    override fun equals(other: Any?) = other === this

    private class OutlineNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private var focused = false
        private var pressed = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                        is PressInteraction.Press -> pressed = true
                        is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val corner = CornerRadius(10.dp.toPx())
            if (pressed || focused) drawRoundRect(Color.White.copy(alpha = 0.14f), cornerRadius = corner)
            if (focused) {
                val line = 2.5.dp.toPx()
                drawRoundRect(
                    Color.White, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), corner, style = Stroke(line)
                )
            }
        }
    }
}
