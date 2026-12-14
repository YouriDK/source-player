package com.source.player.ui.theme

import androidx.compose.ui.graphics.Color

// ── Dark palette (default) — cool blue-grey surfaces ───────────────────────
val SurfaceBg       = Color(0xFF101418)
val SurfaceBase     = Color(0xFF161B20)
val SurfaceHigh     = Color(0xFF1D2329)
val OutlineDark     = Color(0xFF40484C)
val TextDark        = Color(0xFFE0E3E8)
val TextDimDark     = Color(0xFFC1C7CE)
val TextMuteDark    = Color(0xFF8B9297)

// ── Light palette — same tonal spirit ──────────────────────────────────────
val SurfaceBgLight       = Color(0xFFF6F9FC)
val SurfaceBaseLight     = Color(0xFFECF0F4)
val SurfaceHighLight     = Color(0xFFE1E6EB)
val OutlineLight         = Color(0xFFC0C8CD)
val TextLight            = Color(0xFF181C20)
val TextDimLight         = Color(0xFF40484C)
val TextMuteLight        = Color(0xFF70787D)

// ── Utility ────────────────────────────────────────────────────────────────
val ErrorRed     = Color(0xFFFFB4AB)
val ErrorRedLight = Color(0xFFBA1A1A)
val SuccessGreen = Color(0xFF2ECC71)

// ── Accent palettes ────────────────────────────────────────────────────────
/** One accent family: primary + its tonal containers. */
class AccentPalette(
        val primary: Color,
        val onPrimary: Color,
        val container: Color,
        val containerLow: Color,
        val onContainer: Color,
)

private fun c(argb: Long) = Color(argb)

val AccentTeal = c(0xFF7FD8C9)
val AccentPeach = c(0xFFFFB59B)
val AccentBlue = c(0xFFB4C5FF)
val AccentGold = c(0xFFE2C46A)

val DarkAccents: List<AccentPalette> =
        listOf(
                AccentPalette(AccentTeal, c(0xFF00201C), c(0xFF2C4A45), c(0xFF1F3A36), c(0xFFA8F0E3)),
                AccentPalette(AccentPeach, c(0xFF3A0B00), c(0xFF5A3426), c(0xFF45281D), c(0xFFFFDBCE)),
                AccentPalette(AccentBlue, c(0xFF00227C), c(0xFF2F4378), c(0xFF222F57), c(0xFFDCE2FF)),
                AccentPalette(AccentGold, c(0xFF3B2F00), c(0xFF514416), c(0xFF3C3211), c(0xFFFFE08B)),
        )

val LightAccents: List<AccentPalette> =
        listOf(
                AccentPalette(c(0xFF006B5F), Color.White, c(0xFFB5EEE3), c(0xFFD2F5EE), c(0xFF00201C)),
                AccentPalette(c(0xFF8F4C33), Color.White, c(0xFFFFDBCE), c(0xFFFFEAE2), c(0xFF3A0B00)),
                AccentPalette(c(0xFF3F5BA9), Color.White, c(0xFFDCE2FF), c(0xFFEBEEFF), c(0xFF00164E)),
                AccentPalette(c(0xFF735C00), Color.White, c(0xFFFFE08B), c(0xFFFFEDB8), c(0xFF241A00)),
        )
