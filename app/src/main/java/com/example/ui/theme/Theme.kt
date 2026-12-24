package com.example.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class OrientThemeStyle(val label: String, val palette: OrientPalette) {
    MIDNIGHT_BLUE("Bleu Nuit & Noir Haute-Contraste (Défaut)", OrientPalette.Midnight),
    AMOLED_BLACK("Noir Absolu AMOLED & Turquoise", OrientPalette.Amoled),
    CYBER_TURQUOISE("Océan Électrique & Cyan", OrientPalette.Ocean)
}

object OrientGradients {
    val PrimaryButtonBrush: Brush get() = OrientColors.palette.primaryButtonBrush
    val ActiveNavigationBrush: Brush get() = OrientColors.palette.activeNavigationBrush
    val ActiveBorderBrush: Brush get() = OrientColors.palette.activeBorderBrush
    val BackgroundVerticalBrush: Brush get() = OrientColors.palette.backgroundBrush
    val CardActiveSurfaceBrush: Brush get() = OrientColors.palette.cardActiveBrush
}

private fun colorSchemeOf(palette: OrientPalette) = darkColorScheme(
    primary = palette.electricBlue,
    onPrimary = Color.White,
    primaryContainer = palette.cardNavy,
    onPrimaryContainer = palette.turquoise,
    secondary = palette.turquoise,
    onSecondary = palette.midnightDark,
    secondaryContainer = palette.selectedEnd,
    onSecondaryContainer = palette.turquoiseGlow,
    tertiary = OrientGold,
    onTertiary = palette.midnightDark,
    background = palette.midnightDark,
    onBackground = OrientTextPrimary,
    surface = palette.deepNavy,
    onSurface = OrientTextPrimary,
    surfaceVariant = palette.surfaceNavy,
    onSurfaceVariant = palette.textSecondary,
    surfaceContainerHigh = palette.surfaceNavy,
    outline = palette.borderBlue,
    outlineVariant = palette.electricBlueLight,
    error = OrientCoralRed,
    onError = Color.White
)

val OrientShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrientPlayerTheme(
    themeStyle: OrientThemeStyle = OrientThemeStyle.MIDNIGHT_BLUE,
    content: @Composable () -> Unit
) {
    val colorScheme = remember(themeStyle) { colorSchemeOf(themeStyle.palette) }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = OrientShapes
    ) {
        CompositionLocalProvider(
            LocalIndication provides TvFocusIndication.Outline,
            // Boutons Material : la sélection à la télécommande est à peine visible par défaut.
            LocalRippleConfiguration provides RippleConfiguration(rippleAlpha = RippleAlpha(0.16f, 0.42f, 0.12f, 0.16f)),
            content = content
        )
    }
}

/**
 * Reusable high-contrast Electric Blue -> Turquoise gradient button for primary actions and active states.
 */
@Composable
fun OrientGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(OrientGradients.PrimaryButtonBrush)
            .border(1.dp, OrientTurquoiseGlow.copy(alpha = 0.65f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun OrientGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
) {
    OrientGradientButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    }
}

/**
 * Reusable high-contrast navigation / filter pill with Electric Blue -> Turquoise gradient when active.
 */
@Composable
fun OrientGradientPill(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) {
                    Modifier
                        .background(OrientGradients.ActiveNavigationBrush)
                        .border(1.2.dp, OrientTurquoiseGlow, shape)
                } else {
                    Modifier
                        .background(OrientSurfaceNavy)
                        .border(1.dp, OrientBorderBlue, shape)
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

@Composable
fun OrientGradientPill(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    OrientGradientPill(
        selected = selected,
        onClick = onClick,
        modifier = modifier
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) Color.White else OrientTurquoise,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else OrientTextPrimary
        )
    }
}
