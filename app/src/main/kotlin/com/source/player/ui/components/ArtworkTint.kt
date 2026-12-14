package com.source.player.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.source.player.ui.theme.sourceColors
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Colours derived from a cover: a dark/pale [background] for the top of the
 * gradient, a [container] for tonal buttons, a bright [accent] for controls and
 * the [onAccent] ink that reads on it.
 */
@Immutable
class ArtworkTint(
        val background: Color,
        val container: Color,
        val accent: Color,
        val onAccent: Color,
)

/**
 * Tint of [artwork] (a Uri, byte array or anything Coil can load), computed once
 * per cover on a background thread from a 96px thumbnail. Falls back to the app
 * accent family while loading and when there is no cover. Colours animate.
 */
@Composable
fun rememberArtworkTint(artwork: Any?): ArtworkTint {
    val colors = MaterialTheme.sourceColors
    val dark = colors.bg.luminance() < 0.5f
    val context = LocalContext.current
    val seed by
            produceState<Int?>(initialValue = null, artwork) {
                value =
                        if (artwork == null) null
                        else
                                withContext(Dispatchers.Default) {
                                    runCatching {
                                                val request =
                                                        ImageRequest.Builder(context)
                                                                .data(artwork)
                                                                .size(Size(96, 96))
                                                                .allowHardware(false)
                                                                .build()
                                                val result =
                                                        SingletonImageLoader.get(context)
                                                                .execute(request) as? SuccessResult
                                                val bitmap: Bitmap? = result?.image?.toBitmap()
                                                bitmap?.let { seedColor(it) }
                                            }
                                            .getOrNull()
                                }
            }

    val target =
            seed?.let { tintFor(it, dark) }
                    ?: ArtworkTint(
                            background = colors.accentContainerLow,
                            container = colors.accentContainer,
                            accent = colors.accent,
                            onAccent = colors.onAccent,
                    )
    val spec = tween<Color>(450)
    val background by animateColorAsState(target.background, spec, label = "tintBg")
    val container by animateColorAsState(target.container, spec, label = "tintContainer")
    val accent by animateColorAsState(target.accent, spec, label = "tintAccent")
    val onAccent by animateColorAsState(target.onAccent, spec, label = "tintOnAccent")
    return ArtworkTint(background, container, accent, onAccent)
}

private fun seedColor(bitmap: Bitmap): Int? {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val swatch =
            palette.vibrantSwatch
                    ?: palette.dominantSwatch
                    ?: palette.mutedSwatch
                    ?: return null
    return swatch.rgb
}

private fun tint(hsl: FloatArray, saturation: Float, lightness: Float): Color {
    val out = floatArrayOf(hsl[0], saturation, lightness)
    return Color(ColorUtils.HSLToColor(out))
}

private fun tintFor(seed: Int, dark: Boolean): ArtworkTint {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed, hsl)
    val s = hsl[1].coerceIn(0.25f, 0.65f)
    return if (dark)
            ArtworkTint(
                    background = tint(hsl, s * 0.8f, 0.22f),
                    container = tint(hsl, s * 0.7f, 0.32f),
                    accent = tint(hsl, s.coerceAtLeast(0.4f), 0.80f),
                    onAccent = tint(hsl, s, 0.12f),
            )
    else
            ArtworkTint(
                    background = tint(hsl, s, 0.86f),
                    container = tint(hsl, s, 0.78f),
                    accent = tint(hsl, s, 0.32f),
                    onAccent = Color.White,
            )
}
