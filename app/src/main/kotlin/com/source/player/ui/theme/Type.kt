@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.source.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.source.player.R

// ─── Font family (bundled in res/font/, SIL OFL — see third_party/fonts) ──

/** The single app-wide family: Roboto Flex, variable weight axis. */
val RobotoFlex =
        FontFamily(
                Font(
                        R.font.roboto_flex_variable,
                        FontWeight.Normal,
                        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
                ),
                Font(
                        R.font.roboto_flex_variable,
                        FontWeight.Medium,
                        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
                ),
                Font(
                        R.font.roboto_flex_variable,
                        FontWeight.SemiBold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
                ),
                Font(
                        R.font.roboto_flex_variable,
                        FontWeight.Bold,
                        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
                ),
        )

// ─── Named type scale ──────────────────────────────────────────────────────

@Immutable
data class SourceTextStyles(
        /** Screen titles — 32sp Medium. */
        val editorialHeadline32: TextStyle,
        /** Player title — 26sp Bold, auto-fits down. */
        val playerTitle26: TextStyle,
        /** Primary line of a list row — 17sp Medium. */
        val listTitle17: TextStyle,
        /** Secondary line of a list row — 14sp Regular. */
        val listMeta14: TextStyle,
        /** Chips, small buttons — 13sp Medium. */
        val pillLabel13: TextStyle,
        /** Small muted labels and counters — 13sp. */
        val meta13: TextStyle,
        /** Tabular durations / timestamps — 13sp. */
        val duration13: TextStyle,
) {
        companion object {
                fun build(): SourceTextStyles =
                        SourceTextStyles(
                                editorialHeadline32 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 32.sp,
                                                lineHeight = 40.sp,
                                        ),
                                playerTitle26 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 26.sp,
                                                lineHeight = 32.sp,
                                        ),
                                listTitle17 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 17.sp,
                                                lineHeight = 24.sp,
                                        ),
                                listMeta14 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                        ),
                                pillLabel13 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                        ),
                                meta13 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                        ),
                                duration13 =
                                        TextStyle(
                                                fontFamily = RobotoFlex,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                                fontFeatureSettings = "tnum",
                                        ),
                        )
        }
}

val LocalSourceText = compositionLocalOf { SourceTextStyles.build() }

// ─── Legacy AppFont enum (kept so Settings picker keeps compiling) ────────
// The font-family picker is retired: every entry resolves to Roboto Flex.
enum class AppFont(val label: String) {
        PlusJakartaSans("Plus Jakarta Sans"),
        Inter("Inter"),
        Roboto("Roboto"),
        Montserrat("Montserrat"),
        Poppins("Poppins"),
}

fun AppFont.toFontFamily(): FontFamily = RobotoFlex

// ─── Material3 Typography ─────────────────────────────────────────────────
fun buildTypography(fontFamily: FontFamily = RobotoFlex): Typography {
        fun s(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
                TextStyle(
                        fontFamily = fontFamily,
                        fontWeight = weight,
                        fontSize = size.sp,
                        lineHeight = line.sp,
                )
        return Typography(
                displayLarge = s(40, 48, FontWeight.Medium),
                displayMedium = s(34, 42, FontWeight.Medium),
                displaySmall = s(30, 38, FontWeight.Medium),
                headlineLarge = s(32, 40, FontWeight.Medium),
                headlineMedium = s(26, 32, FontWeight.Medium),
                headlineSmall = s(22, 28, FontWeight.Medium),
                titleLarge = s(20, 26, FontWeight.Medium),
                titleMedium = s(17, 24, FontWeight.Medium),
                titleSmall = s(14, 20, FontWeight.Medium),
                bodyLarge = s(16, 24),
                bodyMedium = s(14, 20),
                bodySmall = s(13, 18),
                labelLarge = s(14, 20, FontWeight.Medium),
                labelMedium = s(13, 18, FontWeight.Medium),
                labelSmall = s(12, 16, FontWeight.Medium),
        )
}

val SourceTypography = buildTypography(RobotoFlex)
