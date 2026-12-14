package com.source.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.abs

// ── Extended color slot — surface tokens + accent family ───────────────────
@Immutable
data class SourceColors(
        val bg: Color,
        val surface: Color,
        val surface2: Color,
        val hair: Color,
        val text: Color,
        val textDim: Color,
        val textMute: Color,
        // Accent family
        val accent: Color,
        val onAccent: Color,
        val accentContainer: Color,
        val accentContainerLow: Color,
        val onAccentContainer: Color,
        val accentDim: Color,
        // Utility
        val error: Color,
        val success: Color,
        // Aliases
        val surfaceCard: Color,
        val surfaceSheet: Color,
        val onSurfaceMid: Color,
        val onSurfaceLow: Color,
        val divider: Color,
)

// ── Accent selection ───────────────────────────────────────────────────────
// The stored preference is a hue in degrees. The four presets use hues of their
// own; hues written by earlier versions (amber, rust, ...) snap onto the
// closest of the four palettes, and any other custom hue gets a generated
// tonal family.
const val HUE_TEAL = 180f
const val HUE_PEACH = 45f
const val HUE_BLUE = 265f
const val HUE_GOLD = 95f

private val legacyHueToPalette =
        mapOf(60f to 0, 30f to 1, 15f to 1, 140f to 0, 220f to 2, 290f to 2, 350f to 1)
private val presetHues = listOf(HUE_TEAL, HUE_PEACH, HUE_BLUE, HUE_GOLD)

private fun paletteIndexFor(hue: Float): Int? {
        presetHues.indexOfFirst { abs(it - hue) < 0.5f }.takeIf { it >= 0 }?.let { return it }
        return legacyHueToPalette.entries.firstOrNull { abs(it.key - hue) < 0.5f }?.value
}

/** Display name of the palette a stored hue resolves to, null for a free custom hue. */
fun accentNameFor(hue: Float): String? =
        paletteIndexFor(hue)?.let { listOf("Teal", "Peach", "Blue", "Gold")[it] }

fun accentPaletteFor(hue: Float, dark: Boolean): AccentPalette {
        paletteIndexFor(hue)?.let { return (if (dark) DarkAccents else LightAccents)[it] }
        return if (dark)
                AccentPalette(
                        primary = oklchToColor(0.84f, 0.09f, hue),
                        onPrimary = oklchToColor(0.25f, 0.06f, hue),
                        container = oklchToColor(0.36f, 0.05f, hue),
                        containerLow = oklchToColor(0.30f, 0.04f, hue),
                        onContainer = oklchToColor(0.90f, 0.07f, hue),
                )
        else
                AccentPalette(
                        primary = oklchToColor(0.50f, 0.11f, hue),
                        onPrimary = Color.White,
                        container = oklchToColor(0.90f, 0.06f, hue),
                        containerLow = oklchToColor(0.94f, 0.04f, hue),
                        onContainer = oklchToColor(0.25f, 0.06f, hue),
                )
}

private fun sourceColors(dark: Boolean, a: AccentPalette): SourceColors =
        if (dark)
                SourceColors(
                        bg = SurfaceBg, surface = SurfaceBase, surface2 = SurfaceHigh,
                        hair = OutlineDark, text = TextDark, textDim = TextDimDark,
                        textMute = TextMuteDark,
                        accent = a.primary, onAccent = a.onPrimary,
                        accentContainer = a.container, accentContainerLow = a.containerLow,
                        onAccentContainer = a.onContainer, accentDim = a.primary.copy(alpha = 0.25f),
                        error = ErrorRed, success = SuccessGreen,
                        surfaceCard = SurfaceBase, surfaceSheet = SurfaceHigh,
                        onSurfaceMid = TextDimDark, onSurfaceLow = TextMuteDark,
                        divider = OutlineDark,
                )
        else
                SourceColors(
                        bg = SurfaceBgLight, surface = SurfaceBaseLight, surface2 = SurfaceHighLight,
                        hair = OutlineLight, text = TextLight, textDim = TextDimLight,
                        textMute = TextMuteLight,
                        accent = a.primary, onAccent = a.onPrimary,
                        accentContainer = a.container, accentContainerLow = a.containerLow,
                        onAccentContainer = a.onContainer, accentDim = a.primary.copy(alpha = 0.25f),
                        error = ErrorRedLight, success = SuccessGreen,
                        surfaceCard = SurfaceBaseLight, surfaceSheet = SurfaceHighLight,
                        onSurfaceMid = TextDimLight, onSurfaceLow = TextMuteLight,
                        divider = OutlineLight,
                )

val LocalSourceColors = staticCompositionLocalOf { sourceColors(true, DarkAccents[0]) }

// ── Material3 ColorScheme ─────────────────────────────────────────────────
private fun scheme(dark: Boolean, c: SourceColors) =
        if (dark)
                darkColorScheme(
                        primary = c.accent,
                        onPrimary = c.onAccent,
                        primaryContainer = c.accentContainer,
                        onPrimaryContainer = c.onAccentContainer,
                        secondary = c.accent,
                        secondaryContainer = c.accentContainer,
                        onSecondaryContainer = c.onAccentContainer,
                        tertiary = c.accent,
                        background = c.bg,
                        onBackground = c.text,
                        surface = c.bg,
                        onSurface = c.text,
                        surfaceVariant = c.surface,
                        onSurfaceVariant = c.textDim,
                        surfaceContainerLowest = c.bg,
                        surfaceContainerLow = c.surface,
                        surfaceContainer = c.surface,
                        surfaceContainerHigh = c.surface2,
                        surfaceContainerHighest = c.surface2,
                        outline = c.hair,
                        outlineVariant = c.hair,
                        error = c.error,
                )
        else
                lightColorScheme(
                        primary = c.accent,
                        onPrimary = c.onAccent,
                        primaryContainer = c.accentContainer,
                        onPrimaryContainer = c.onAccentContainer,
                        secondary = c.accent,
                        secondaryContainer = c.accentContainer,
                        onSecondaryContainer = c.onAccentContainer,
                        tertiary = c.accent,
                        background = c.bg,
                        onBackground = c.text,
                        surface = c.bg,
                        onSurface = c.text,
                        surfaceVariant = c.surface,
                        onSurfaceVariant = c.textDim,
                        surfaceContainerLowest = c.bg,
                        surfaceContainerLow = c.surface,
                        surfaceContainer = c.surface,
                        surfaceContainerHigh = c.surface2,
                        surfaceContainerHighest = c.surface2,
                        outline = c.hair,
                        outlineVariant = c.hair,
                        error = c.error,
                )

// ── SourceTheme — entry point ─────────────────────────────────────────────
@Composable
fun SourceTheme(
        darkTheme: Boolean = true,
        accentHue: Float = HUE_TEAL,
        // Kept for binary-compat with the old picker; the family is fixed.
        fontFamily: FontFamily = RobotoFlex,
        content: @Composable () -> Unit,
) {
        val sourceColors =
                remember(darkTheme, accentHue) {
                        sourceColors(darkTheme, accentPaletteFor(accentHue, darkTheme))
                }
        val colorScheme = remember(sourceColors) { scheme(darkTheme, sourceColors) }
        val textStyles = remember { SourceTextStyles.build() }
        val typography = remember(fontFamily) { buildTypography(fontFamily) }

        CompositionLocalProvider(
                LocalSourceColors provides sourceColors,
                LocalSourceText provides textStyles,
        ) {
                MaterialTheme(
                        colorScheme = colorScheme,
                        typography = typography,
                        shapes = SourceShapes,
                        content = content,
                )
        }
}

val MaterialTheme.sourceColors: SourceColors
        @Composable get() = LocalSourceColors.current

val MaterialTheme.sourceText: SourceTextStyles
        @Composable get() = LocalSourceText.current
