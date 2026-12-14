package com.source.player.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.theme.sourceColors
import com.source.player.ui.theme.sourceText

/*
 * Rows shared by the folder-style browsers (local Folders, Freebox): chip
 * breadcrumbs, folder rows on tonal cards, plain track rows with a tabular
 * trailing duration.
 */

@Composable
fun BreadcrumbChip(
        label: String,
        selected: Boolean,
        leading: ImageVector?,
        onClick: () -> Unit,
) {
        val colors = MaterialTheme.sourceColors
        val text = MaterialTheme.sourceText
        val bg = if (selected) colors.accentContainer else colors.surface
        val fg = if (selected) colors.onAccentContainer else colors.textDim
        Row(
                modifier =
                        Modifier.clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable(onClick = onClick)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
                if (leading != null) {
                        Icon(leading, null, modifier = Modifier.size(14.dp), tint = fg)
                }
                Text(text = label, style = text.pillLabel13, color = fg, maxLines = 1)
        }
}

/**
 * Folder row on a tonal card. [cover] is the cover of an album inside the folder when
 * known (a small folder badge sits on its corner); otherwise a tonal square with a
 * folder glyph. [selected] non-null = the browser is in selection mode: the row shows a
 * check mark instead of its cover and is tinted when selected.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserFolderRow(
        name: String,
        meta: String?,
        onClick: () -> Unit,
        icon: ImageVector = AppIcons.Folder,
        onLongClick: (() -> Unit)? = null,
        selected: Boolean? = null,
        enabled: Boolean = true,
        cover: Any? = null,
) {
        val colors = MaterialTheme.sourceColors
        val text = MaterialTheme.sourceText
        CardRow(
                onClick = onClick,
                onLongClick = onLongClick,
                enabled = enabled,
                containerColor = if (selected == true) colors.accentContainer else null,
        ) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        if (selected != null) {
                                SelectionMark(selected, Modifier.size(32.dp))
                        } else {
                                CoverBox(
                                        model = cover,
                                        modifier = Modifier.fillMaxSize(),
                                        icon = icon,
                                        iconSize = 28.dp,
                                )
                                if (cover != null) {
                                        Box(
                                                modifier =
                                                        Modifier.align(Alignment.BottomEnd)
                                                                .offset(x = 4.dp, y = 4.dp)
                                                                .size(24.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(colors.accentContainer),
                                                contentAlignment = Alignment.Center,
                                        ) {
                                                Icon(
                                                        icon,
                                                        null,
                                                        tint = colors.onAccentContainer,
                                                        modifier = Modifier.size(14.dp),
                                                )
                                        }
                                }
                        }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                        Text(
                                name,
                                style = text.listTitle17,
                                color = if (enabled) colors.text else colors.textMute,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                        if (!meta.isNullOrEmpty()) {
                                Text(
                                        meta,
                                        style = text.meta13,
                                        color = colors.textDim,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                )
                        }
                }
                if (selected == null) {
                        Icon(AppIcons.ChevronRight, null, tint = colors.textMute)
                }
        }
}

@Composable
private fun Modifier.selectionBackground(selected: Boolean?): Modifier =
        if (selected == true) background(MaterialTheme.sourceColors.accentContainer) else this

/** Check mark of a row in selection mode: filled accent when selected, muted otherwise. */
@Composable
fun SelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
        val colors = MaterialTheme.sourceColors
        Icon(
                AppIcons.CheckCircle,
                if (selected) "Selected" else "Not selected",
                tint = if (selected) colors.accent else colors.textMute.copy(alpha = 0.5f),
                modifier = modifier,
        )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserTrackRow(
        title: String,
        subtitle: String?,
        trailingMeta: String?,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        selected: Boolean? = null,
        cover: Any? = null,
) {
        val colors = MaterialTheme.sourceColors
        val text = MaterialTheme.sourceText
        Row(
                modifier =
                        Modifier.fillMaxWidth()
                                .selectionBackground(selected)
                                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                                .padding(
                                        start = 16.dp,
                                        end = if (trailing != null) 8.dp else 16.dp,
                                        top = 8.dp,
                                        bottom = 8.dp,
                                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
                if (selected != null) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                SelectionMark(selected, Modifier.size(28.dp))
                        }
                } else {
                        CoverBox(model = cover, modifier = Modifier.size(48.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                        Text(
                                title,
                                style = text.listTitle17,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrEmpty()) {
                                Text(
                                        subtitle,
                                        style = text.meta13,
                                        color = colors.textDim,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                )
                        }
                }
                if (trailingMeta != null) {
                        MetaText(text = trailingMeta, color = colors.textMute)
                }
                if (selected == null) trailing?.invoke()
        }
}
