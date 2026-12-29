package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// The standard list row inside a section card (tools, source page, add-book,
// ...): 36dp Bento tinted icon badge, title + muted subtitle, optional
// trailing slot (default: a small forward arrow). 56dp minimum, the whole row
// is the touch target. Rows are separated by EiRowDivider and sit in a card
// with zero content padding — the row pads itself, so the ripple reaches the
// card edges.
@Composable
fun EiActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    // Defaults to the gold accent; a section can pass the plum secondary so
    // the reader group reads as its own voice next to App and System.
    tone: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onClickLabel: String? = null,
) {
    val extra = LocalEiExtraColors.current
    val mainTone = when {
        destructive -> MaterialTheme.colorScheme.error
        tone != null -> tone
        else -> extra.accent
    }
    val badgeBg = if (enabled) mainTone.copy(alpha = 0.14f) else extra.muted.copy(alpha = 0.10f)
    val badgeShape = RoundedCornerShape(EiRadius.Control)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = enabled,
                onClickLabel = onClickLabel,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .defaultMinSize(minHeight = EiSize.Row)
            .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(badgeShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) mainTone else extra.muted,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    !enabled -> extra.muted
                    destructive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = extra.muted,
                modifier = Modifier.size(EiSize.Indicator),
            )
        }
    }
}

@Composable
fun EiRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EiSpace.L)
            .height(EiSize.Stroke)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    )
}
