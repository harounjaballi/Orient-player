package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.toArgb

/** Thème en cours. Les couleurs ci-dessous le lisent : tous les écrans se redessinent quand il change. */
object OrientColors {
    var palette by mutableStateOf(OrientPalette.Midnight)
}

/**
 * Couleurs d'un thème, calculées à partir des couleurs vives d'origine ci-dessous.
 * [tint] transforme une couleur ; le second paramètre est vrai pour un fond de bouton, sur lequel le texte est blanc.
 * [artSaturation] règle l'intensité des images de l'accueil : 1 pour l'image d'origine.
 */
class OrientPalette private constructor(artSaturation: Float = 1f, tint: (Color, Boolean) -> Color) {
    val midnightDark = tint(Color(0xFF03060E), false)
    val deepNavy = tint(Color(0xFF081022), false)
    val surfaceNavy = tint(Color(0xFF0E1A36), false)
    val cardNavy = tint(Color(0xFF132347), false)
    val borderBlue = tint(Color(0xFF1E3566), false)
    val electricBlueLight = tint(Color(0xFF2979FF), false)
    val turquoise = tint(Color(0xFF00E5FF), false)
    val turquoiseGlow = tint(Color(0xFF64FFDA), false)
    val brandPurple = tint(Color(0xFF00E5FF), false)
    val textSecondary = tint(Color(0xFFA8C0E4), false)
    val nightBlue = tint(Color(0xFF020720), false)
    val nightMid = tint(Color(0xFF040B33), false)
    val panelBlue = tint(Color(0xFF0A1540), false)
    val panelEnd = tint(Color(0xFF060D2C), false)
    val lineBlue = tint(Color(0xFF26408F), false)
    val violetLight = tint(Color(0xFFB06CFF), false)
    val softText = tint(Color(0xFFB9C6F2), false)
    val selectedBlue = tint(Color(0xFF12389B), false)
    val selectedEnd = tint(Color(0xFF0B1F63), false)
    val selectedBorder = tint(Color(0xFF55B4FF), false)
    val tileBlue = tint(Color(0xFF0C1848), false)
    val artStart = tint(Color(0xFF2A1C7A), false)
    val artEnd = tint(Color(0xFF0D1B55), false)
    val badgeStart = tint(Color(0xFF2A4087), false)
    val badgeEnd = tint(Color(0xFF152456), false)
    val badgeBorder = tint(Color(0xFF5B78D8), false)
    val logoBox = tint(Color(0xFF1B2C72), false)
    val waveBlue = tint(Color(0xFF2E9BFF), false)
    val wavePink = tint(Color(0xFFD13BFF), false)
    val brandViolet = tint(Color(0xFF9A4DFF), false)
    val activeBorderEnd = tint(Color(0xFF5AA2FF), false)
    val promoStart = tint(Color(0xFF0B1F5C), false)
    val starBlue = tint(Color(0xFF9DB2FF), false)
    val scrollBlue = tint(Color(0xFF6E86E8), false)
    val folderBlue = tint(Color(0xFF8C9BE8), false)
    val electricBlue = tint(Color(0xFF0066FF), true)
    val blue = tint(Color(0xFF1C6CFF), true)
    val violet = tint(Color(0xFF7B2FF7), true)
    val accentMid = tint(Color(0xFF3D4DFF), true)
    val navMid = tint(Color(0xFF00A8FF), true)
    val promoEnd = tint(Color(0xFF3B1590), true)
    val programStart = tint(Color(0xFF5B21C9), true)
    val programEnd = tint(Color(0xFF36108A), true)

    val primaryButtonBrush = Brush.horizontalGradient(listOf(electricBlue, turquoise))
    val activeNavigationBrush = Brush.linearGradient(listOf(electricBlue, navMid, turquoise))
    val activeBorderBrush = Brush.linearGradient(listOf(turquoise, electricBlueLight, turquoiseGlow))
    val backgroundBrush = Brush.verticalGradient(listOf(midnightDark, deepNavy, midnightDark))
    val cardActiveBrush = Brush.horizontalGradient(listOf(cardNavy, tint(Color(0xFF0B2948), false)))
    val activeBrush = Brush.linearGradient(listOf(violet, accentMid, blue))
    val activeBorder = Brush.linearGradient(listOf(violetLight, activeBorderEnd))
    val panelBrush = Brush.linearGradient(listOf(panelBlue.copy(alpha = 0.92f), panelEnd.copy(alpha = 0.92f)))
    val badgeBrush = Brush.verticalGradient(listOf(badgeStart, badgeEnd))
    val artFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(artSaturation) })

    companion object {
        /** Bleu nuit grisé : les fonds restent discrets, l'œil va au contenu. */
        val Midnight = OrientPalette(artSaturation = 0.75f) { color, isFill ->
            color.shift { hue, saturation, value ->
                when {
                    isFill -> Triple(hue, saturation * 0.6f, value * 0.75f)
                    value < 0.25f -> Triple(222f, saturation * 0.55f, value * 0.95f)
                    value < 0.7f -> Triple(hue, saturation * 0.55f, value * 0.8f)
                    else -> Triple(hue, saturation * 0.6f, value * 0.95f)
                }
            }
        }

        /** Fonds noirs et accents turquoise. */
        val Amoled = OrientPalette { color, isFill ->
            color.shift { hue, saturation, value ->
                when {
                    isFill -> Triple(186f, 0.95f, 0.56f)
                    value < 0.25f -> Triple(190f, saturation * 0.4f, value * 0.22f)
                    value < 0.7f -> Triple(188f, saturation * 0.75f, value * 0.5f)
                    else -> Triple(if (hue in 150f..200f) hue else 184f, saturation * 0.8f, value)
                }
            }
        }

        /** Bleu-vert profond et accents cyan. */
        val Ocean = OrientPalette { color, isFill ->
            color.shift { hue, saturation, value ->
                val newHue = when {
                    hue in 150f..200f -> hue
                    hue > 245f -> 166f
                    else -> 188f
                }
                when {
                    isFill -> Triple(newHue, 0.92f, 0.58f)
                    value < 0.7f -> Triple(newHue, saturation, (value * 0.9f + 0.035f))
                    else -> Triple(newHue, saturation * 0.85f, value)
                }
            }
        }

        private fun Color.shift(change: (Float, Float, Float) -> Triple<Float, Float, Float>): Color {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(toArgb(), hsv)
            val (hue, saturation, value) = change(hsv[0], hsv[1], hsv[2])
            return Color.hsv(hue, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
        }
    }
}

val OrientMidnightDark: Color get() = OrientColors.palette.midnightDark
val OrientDeepNavy: Color get() = OrientColors.palette.deepNavy
val OrientSurfaceNavy: Color get() = OrientColors.palette.surfaceNavy
val OrientCardNavy: Color get() = OrientColors.palette.cardNavy
val OrientBorderBlue: Color get() = OrientColors.palette.borderBlue
val OrientElectricBlueLight: Color get() = OrientColors.palette.electricBlueLight
val OrientTurquoise: Color get() = OrientColors.palette.turquoise
val OrientTurquoiseGlow: Color get() = OrientColors.palette.turquoiseGlow
val OrientBrandPurple: Color get() = OrientColors.palette.brandPurple
val OrientTextSecondary: Color get() = OrientColors.palette.textSecondary
val NightBlue: Color get() = OrientColors.palette.nightBlue
val NightMid: Color get() = OrientColors.palette.nightMid
val PanelBlue: Color get() = OrientColors.palette.panelBlue
val PanelEnd: Color get() = OrientColors.palette.panelEnd
val LineBlue: Color get() = OrientColors.palette.lineBlue
val VioletLight: Color get() = OrientColors.palette.violetLight
val SoftText: Color get() = OrientColors.palette.softText
val SelectedBlue: Color get() = OrientColors.palette.selectedBlue
val SelectedEnd: Color get() = OrientColors.palette.selectedEnd
val SelectedBorder: Color get() = OrientColors.palette.selectedBorder
val TileBlue: Color get() = OrientColors.palette.tileBlue
val ArtStart: Color get() = OrientColors.palette.artStart
val ArtEnd: Color get() = OrientColors.palette.artEnd
val BadgeStart: Color get() = OrientColors.palette.badgeStart
val BadgeEnd: Color get() = OrientColors.palette.badgeEnd
val BadgeBorder: Color get() = OrientColors.palette.badgeBorder
val LogoBox: Color get() = OrientColors.palette.logoBox
val WaveBlue: Color get() = OrientColors.palette.waveBlue
val WavePink: Color get() = OrientColors.palette.wavePink
val BrandViolet: Color get() = OrientColors.palette.brandViolet
val ActiveBorderEnd: Color get() = OrientColors.palette.activeBorderEnd
val PromoStart: Color get() = OrientColors.palette.promoStart
val StarBlue: Color get() = OrientColors.palette.starBlue
val ScrollBlue: Color get() = OrientColors.palette.scrollBlue
val FolderBlue: Color get() = OrientColors.palette.folderBlue
val OrientElectricBlue: Color get() = OrientColors.palette.electricBlue
val Blue: Color get() = OrientColors.palette.blue
val Violet: Color get() = OrientColors.palette.violet
val AccentMid: Color get() = OrientColors.palette.accentMid
val NavMid: Color get() = OrientColors.palette.navMid
val PromoEnd: Color get() = OrientColors.palette.promoEnd
val ProgramStart: Color get() = OrientColors.palette.programStart
val ProgramEnd: Color get() = OrientColors.palette.programEnd

// Identiques dans tous les thèmes
val OrientGold = Color(0xFFFFB300)
val OrientEmerald = Color(0xFF00E676)
val OrientCoralRed = Color(0xFFFF3D57)
val OrientTextPrimary = Color(0xFFF8FAFC)
