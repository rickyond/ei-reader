package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// The one "continue reading" block: Dashboard and Library render the same
// card. The cover is a slot so this module stays free of app cover/domain
// code; the caller owns retry/reload and the update dot.
// Geometry: the cover is a 1:1.45 portrait sized from EiSize.ContinueCover
// and scaled with the font, so it stays the tallest element of the row and
// fills the card height instead of floating as a small thumb. A height-derived
// cover (IntrinsicSize.Min + fillMaxHeight) was tried and blows the card up:
// the weighted text column gets ~0 width during the intrinsic pass.
@Composable
fun EiContinueCard(
    title: String,
    meta: String,
    progressFraction: Float,
    progressLabel: String,
    continueDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Optional long-press action (e.g. open book details) kept separate from
    // the primary tap/continue action.
    onLongClick: (() -> Unit)? = null,
    // Optional context label (e.g. "Continue reading") shown inside the card
    // above the book title instead of a separate header plate.
    eyebrow: String? = null,
    // Optional reading-time estimate shown under the progress label.
    detail: String? = null,
    // Optional secondary action (e.g. "Listen") inside the card.
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    cover: @Composable BoxScope.() -> Unit,
) {
    val extra = LocalEiExtraColors.current
    // Same ladder as the dashboard rails: the cover grows with the text so the
    // card does not turn into a plate frame around a tiny cover at 200%.
    val coverScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    EiCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Row(
            modifier = Modifier.padding(EiSpace.M),
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(EiSize.ContinueCover * coverScale)
                    .aspectRatio(1f / 1.45f),
                content = cover,
            )
            Column(modifier = Modifier.weight(1f)) {
                if (!eyebrow.isNullOrBlank()) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = EiSpace.Xxs),
                    )
                }
                EiCardTitleText(
                    title = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                CardProgressBar(
                    fraction = progressFraction,
                    height = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.S),
                )
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.muted,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                )
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = EiSpace.Xxs),
                    )
                }
                if (!actionLabel.isNullOrBlank() && onAction != null) {
                    EiCompactButton(
                        label = actionLabel,
                        onClick = onAction,
                        modifier = Modifier.padding(top = EiSpace.Xs),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .compactTouchTarget(EiSize.ControlCompactLarge)
                    .size(EiSize.ControlCompactLarge)
                    .clip(CircleShape)
                    .background(extra.accent.copy(alpha = 0.16f))
                    .border(1.dp, extra.accent.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = continueDescription,
                    tint = extra.accent,
                    modifier = Modifier.size(EiSize.IconSlot),
                )
            }
        }
    }
}
