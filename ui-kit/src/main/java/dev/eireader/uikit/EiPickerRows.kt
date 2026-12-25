package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection

@Composable
fun EiPickerHeader(
    text: String,
    modifier: Modifier = Modifier,
    preserveCase: Boolean = false,
    // One line is the default for section headers: a starved width must
    // ellipsize the label, never stack it one character per line.
    maxLines: Int = 1,
) {
    Text(
        text = if (preserveCase) text else text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalEiExtraColors.current.muted,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Main selection and trailing actions are siblings; a disabled main never disables the star. */
@Composable
fun EiPickerRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    // Picker samples (e.g. font families) can override the row type while
    // keeping the selection, colour and touch target of the shared row.
    titleStyle: TextStyle? = null,
    metaStyle: TextStyle? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalEiExtraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            // primaryContainer is pure white on Monochrome, so a selected row
            // flooded the sheet. A wash keeps the row a surface, not a slab.
            .background(
                if (selected) scheme.primary.copy(alpha = 0.12f).compositeOver(scheme.surface)
                else Color.Transparent,
            )
            .drawBehind {
                if (selected) {
                    val edgeWidth = EiSpace.Xxs.toPx()
                    val startX = if (layoutDirection == LayoutDirection.Rtl) size.width - edgeWidth else 0f
                    drawRect(
                        color = extra.accent,
                        topLeft = Offset(startX, 0f),
                        size = Size(edgeWidth, size.height),
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = EiSize.Touch)
                .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
                .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = titleStyle ?: if (selected) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (enabled) scheme.onSurface else extra.muted,
                )
                if (meta != null) {
                    Text(
                        meta,
                        style = metaStyle ?: MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                }
            }
        }
        trailing?.invoke()
    }
}
