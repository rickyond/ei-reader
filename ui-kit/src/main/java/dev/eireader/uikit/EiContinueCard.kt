package dev.eireader.uikit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// The one "continue reading" block: Dashboard and Library render the same
// card. The cover is a slot so this module stays free of app cover/domain
// code; the caller owns retry/reload and the update dot.
// Geometry: the cover is a 1:1.45 portrait at least EiSize.ContinueCover wide
// (scaled with the font), and it grows to the text column's height so its
// top/bottom margins match the 12dp side inset instead of floating short of
// the action buttons. A plain Row can't derive width from the sibling's
// height without intrinsic weight issues, so ContinueBody measures the column
// first, sizes the cover from that height, then re-measures at the final width.
@Composable
fun EiContinueCard(
    title: String,
    meta: String,
    progressFraction: Float,
    progressLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Optional context label (e.g. "Continue reading") shown inside the card
    // above the book title instead of a separate header plate.
    eyebrow: String? = null,
    // Optional reading-time estimate shown under the progress label.
    detail: String? = null,
    // Optional primary action (e.g. "Read"); renders beside [actionLabel].
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    primaryActionIcon: ImageVector? = null,
    // Optional secondary action (e.g. "Listen") inside the card.
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionIcon: ImageVector? = null,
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
    ) {
        ContinueBody(
            coverScale = coverScale,
            cover = cover,
            modifier = Modifier.padding(EiSpace.M),
        ) {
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
            val hasPrimary = !primaryActionLabel.isNullOrBlank() && onPrimaryAction != null
            val hasSecondary = !actionLabel.isNullOrBlank() && onAction != null
            if (hasPrimary || hasSecondary) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.Xs),
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                ) {
                    if (hasPrimary) {
                        EiCompactButton(
                            label = primaryActionLabel.orEmpty(),
                            onClick = onPrimaryAction!!,
                            selected = true,
                            icon = primaryActionIcon,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (hasSecondary) {
                        EiCompactButton(
                            label = actionLabel.orEmpty(),
                            onClick = onAction!!,
                            icon = actionIcon,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private const val CoverAspect = 1.45f

@Composable
private fun ContinueBody(
    coverScale: Float,
    cover: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { EiSpace.M.roundToPx() }
    val minCoverWidthPx = with(density) { (EiSize.ContinueCover * coverScale).roundToPx() }
    Layout(
        contents = listOf(
            { Box(modifier = Modifier.fillMaxSize(), content = cover) },
            { Column(content = content) },
        ),
        modifier = modifier,
    ) { measurables, constraints ->
        val coverMeasurable = measurables[0].first()
        val contentMeasurable = measurables[1].first()
        val maxCoverWidth = (constraints.maxWidth - gapPx).coerceAtLeast(0)
        val minCoverWidth = minCoverWidthPx.coerceAtMost(maxCoverWidth)
        val minCoverHeight = (minCoverWidth * CoverAspect).roundToInt()

        fun contentWidthFor(coverWidth: Int): Int =
            (constraints.maxWidth - coverWidth - gapPx).coerceAtLeast(0)

        // Intrinsic height lets us derive the cover ratio before the single
        // real measure pass (measuring the same node twice throws).
        var coverWidth = minCoverWidth
        repeat(3) {
            val intrinsicHeight = contentMeasurable.minIntrinsicHeight(contentWidthFor(coverWidth))
            val targetHeight = maxOf(intrinsicHeight, minCoverHeight)
            val nextCoverWidth = (targetHeight / CoverAspect).roundToInt().coerceAtMost(maxCoverWidth)
            if (nextCoverWidth == coverWidth) return@repeat
            coverWidth = nextCoverWidth
        }
        val contentWidth = contentWidthFor(coverWidth)
        val contentPlaceable = contentMeasurable.measure(
            Constraints(minWidth = contentWidth, maxWidth = contentWidth, maxHeight = constraints.maxHeight),
        )
        val coverHeight = maxOf(contentPlaceable.height, minCoverHeight)
        val coverPlaceable = coverMeasurable.measure(Constraints.fixed(coverWidth, coverHeight))
        val width = (coverWidth + gapPx + contentPlaceable.width)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = maxOf(coverHeight, contentPlaceable.height)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            coverPlaceable.placeRelative(0, 0)
            contentPlaceable.placeRelative(coverWidth + gapPx, (height - contentPlaceable.height) / 2)
        }
    }
}
