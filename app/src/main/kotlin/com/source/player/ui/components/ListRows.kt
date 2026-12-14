package com.source.player.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.theme.CardRadius
import com.source.player.ui.theme.ThumbRadius
import com.source.player.ui.theme.sourceColors

/**
 * Artwork square: a tonal tile with a glyph underneath, the image on top. A
 * missing or failing cover therefore shows the tile instead of a hole.
 */
@Composable
fun CoverBox(
        model: Any?,
        modifier: Modifier = Modifier,
        shape: Shape = RoundedCornerShape(ThumbRadius),
        icon: ImageVector? = AppIcons.MusicNote,
        iconSize: Dp = 24.dp,
        contentDescription: String? = null,
) {
    val colors = MaterialTheme.sourceColors
    Box(
            modifier = modifier.clip(shape).background(colors.surface2),
            contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textMute, modifier = Modifier.size(iconSize))
        }
        if (model != null) {
            AsyncImage(
                    model = model,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * A list row on a tonal card (20dp radius). Rows are separated by a 4dp gap, not
 * by dividers. [onClick] null = not clickable.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardRow(
        modifier: Modifier = Modifier,
        onClick: (() -> Unit)? = null,
        onLongClick: (() -> Unit)? = null,
        enabled: Boolean = true,
        containerColor: Color? = null,
        content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.sourceColors
    val shape = RoundedCornerShape(CardRadius)
    Row(
            modifier =
                    modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .clip(shape)
                            .background(containerColor ?: colors.surface)
                            .then(
                                    if (onClick != null)
                                            Modifier.combinedClickable(
                                                    enabled = enabled,
                                                    onClick = onClick,
                                                    onLongClick = onLongClick,
                                            )
                                    else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
    )
}

/**
 * 2x2 mosaic of up to four covers. One cover: shown whole. None: a tonal square
 * with the [fallbackIcon].
 */
@Composable
fun CoverMosaic(
        covers: List<Any?>,
        modifier: Modifier = Modifier,
        shape: Shape = RoundedCornerShape(ThumbRadius),
        fallbackIcon: ImageVector = AppIcons.Playlist,
) {
    val colors = MaterialTheme.sourceColors
    when {
        covers.isEmpty() ->
                CoverBox(null, modifier, shape, icon = fallbackIcon)
        covers.size == 1 -> CoverBox(covers[0], modifier, shape, icon = fallbackIcon)
        else ->
                Column(modifier.clip(shape).background(colors.surface2)) {
                    for (r in 0..1) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            for (c in 0..1) {
                                CoverBox(
                                        covers.getOrNull(r * 2 + c),
                                        Modifier.weight(1f).fillMaxHeight(),
                                        shape = RoundedCornerShape(0.dp),
                                        icon = null,
                                )
                            }
                        }
                    }
                }
    }
}
