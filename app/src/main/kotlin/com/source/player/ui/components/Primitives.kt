package com.source.player.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import com.source.player.ui.theme.sourceColors
import com.source.player.ui.theme.sourceText

/** Small muted sentence-case label (counters, secondary headings). */
@Composable
fun SectionKicker(
        label: String,
        modifier: Modifier = Modifier,
        color: Color = MaterialTheme.sourceColors.textMute,
        align: TextAlign = TextAlign.Unspecified,
) {
    Text(
            text = label,
            style = MaterialTheme.sourceText.pillLabel13.copy(textAlign = align),
            color = color,
            modifier = modifier,
    )
}

/** Section header row: label on the left, optional counter on the right. */
@Composable
fun EditorialDivider(
        label: String,
        modifier: Modifier = Modifier,
        counter: String? = null,
        labelColor: Color = MaterialTheme.sourceColors.accent,
) {
    Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
        )
        if (counter != null) SectionKicker(counter)
    }
}

/** Material3 filter chip, 12dp radius, filled primary container with a check when selected. */
@Composable
fun PillTab(
        label: String,
        selected: Boolean,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.sourceColors
    FilterChip(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            label = { Text(text = label, style = MaterialTheme.sourceText.pillLabel13) },
            leadingIcon =
                    if (selected) {
                        {
                            Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else null,
            shape = MaterialTheme.shapes.small,
            colors =
                    FilterChipDefaults.filterChipColors(
                            containerColor = Color.Transparent,
                            labelColor = colors.textDim,
                            selectedContainerColor = colors.accent,
                            selectedLabelColor = colors.onAccent,
                            selectedLeadingIconColor = colors.onAccent,
                    ),
            border =
                    FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.hair,
                            selectedBorderColor = Color.Transparent,
                    ),
    )
}

/** Tabular-number metadata text (durations, counts, timestamps). */
@Composable
fun MetaText(
        text: String,
        modifier: Modifier = Modifier,
        color: Color = MaterialTheme.sourceColors.textMute,
) {
    Text(text = text, modifier = modifier, style = MaterialTheme.sourceText.duration13, color = color)
}
