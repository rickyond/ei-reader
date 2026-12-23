package dev.eireader.uikit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlin.math.roundToInt

// 6 grid presets + the 96 dp list. The preset changes
// placement/surface, never the data ownership. Catalog callers pass source,
// kind, read/total as null; the card then ends at the title.
enum class EiCardPreset { Mat, Above, Share, ShareOnCover, OnCover, OnCoverAbove, ProgressAbove, List }

internal data class CardLayoutSpec(
    val titleOnCover: Boolean,
    val statusAbove: Boolean,
    val progressFullWidth: Boolean,
    val surface: Boolean,
)

internal fun layoutSpec(preset: EiCardPreset): CardLayoutSpec = when (preset) {
    EiCardPreset.Mat -> CardLayoutSpec(false, false, false, true)
    EiCardPreset.Above -> CardLayoutSpec(false, true, false, true)
    // Internal flat preset for a tile inside a section card; not selectable.
    EiCardPreset.Share -> CardLayoutSpec(false, false, false, false)
    // Internal flat preset with the title on the cover: compact result rows.
    EiCardPreset.ShareOnCover -> CardLayoutSpec(true, false, false, false)
    EiCardPreset.OnCover -> CardLayoutSpec(true, false, false, true)
    EiCardPreset.OnCoverAbove -> CardLayoutSpec(true, true, false, true)
    EiCardPreset.ProgressAbove -> CardLayoutSpec(false, false, true, true)
    EiCardPreset.List -> CardLayoutSpec(false, false, false, true)
}

private const val CoverAspect = 1f / 1.45f
private val CardShape = RoundedCornerShape(EiRadius.Card)
private val CoverShape = RoundedCornerShape(EiRadius.Cover)

// Whole-percent reading progress for the card strip: 0% stays 0, any read
// chapter shows at least 1% instead of a rounded-down zero.
internal fun cardProgressPercent(read: Int?, total: Int?): Int? {
    if (total == null || total <= 0) return null
    val readValue = (read ?: 0).coerceIn(0, total)
    if (readValue == 0) return 0
    return (readValue.toFloat() / total * 100f).roundToInt().coerceAtLeast(1)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EiBookCard(
    preset: EiCardPreset,
    title: String,
    modifier: Modifier = Modifier,
    source: String? = null,
    rating: String? = null,
    readChapters: Int? = null,
    totalChapters: Int? = null,
    newChapters: Int = 0,
    progressDescription: String = "",
    kind: EiContentKind? = null,
    membership: EiMembershipBadge? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    hasUpdate: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    membershipDescription: String = "",
    contentTypeDescription: String = "",
    updateDescription: String = "",
    selectionDescription: String = "",
    footer: (@Composable () -> Unit)? = null,
    cover: @Composable BoxScope.() -> Unit,
) {
    val spec = layoutSpec(preset)
    val hasProgress = readChapters != null || totalChapters != null
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceIn(1f, 2f)
    val splitWidth = SplitProgressWidth * fontScale
    val titleSlot = with(density) { (EiCardType.Title.lineHeight * 2).toDp() } + 4.dp
    if (preset == EiCardPreset.List) {
        ListCard(
            title = title,
            source = source,
            rating = rating,
            readChapters = readChapters,
            totalChapters = totalChapters,
            newChapters = newChapters,
            progressDescription = progressDescription,
            kind = kind,
            membership = membership,
            selected = selected,
            selectionMode = selectionMode,
            hasUpdate = hasUpdate,
            onClick = onClick,
            onLongClick = onLongClick,
            membershipDescription = membershipDescription,
            contentTypeDescription = contentTypeDescription,
            updateDescription = updateDescription,
            selectionDescription = selectionDescription,
            footer = footer,
            splitWidth = splitWidth,
            titleSlot = titleSlot,
            cover = cover,
            modifier = modifier,
        )
        return
    }

    val selectedModifier = if (selected) {
        Modifier.border(2.dp, LocalEiExtraColors.current.accent, CardShape)
    } else {
        Modifier
    }
    val stateSemantics = if (selected || selectionMode) {
        Modifier.semantics(mergeDescendants = true) { this.selected = selected }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    val cardBorder = eiCardBorder()
    val surfaceModifier = if (spec.surface) {
        Modifier
            .eiCardShadow(CardShape)
            .clip(CardShape)
            .background(eiCardSurface())
            .then(if (!selected) Modifier.border(cardBorder, CardShape) else Modifier)
    } else {
        Modifier.clip(CardShape)
    }
    Column(
        modifier = modifier
            .then(surfaceModifier)
            .then(selectedModifier)
            .then(stateSemantics)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        if (spec.progressFullWidth && (readChapters != null || totalChapters != null)) {
            EiSplitProgress(
                read = readChapters,
                total = totalChapters,
                contentDescription = progressDescription,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = CoverInset, end = CoverInset, top = CoverInset),
            )
        }
        if (spec.statusAbove && (!source.isNullOrBlank() || hasProgress || newChapters > 0)) {
            StatusRow(
                source = source,
                read = readChapters,
                total = totalChapters,
                newChapters = newChapters,
                progressDescription = progressDescription,
                splitWidth = splitWidth,
                modifier = Modifier.padding(start = CoverInset, end = CoverInset, top = CoverInset),
            )
        }
        CoverBox(
            title = title,
            rating = rating,
            kind = kind,
            membership = membership,
            selected = selected,
            selectionMode = selectionMode,
            hasUpdate = hasUpdate,
            titleOnCover = spec.titleOnCover,
            membershipDescription = membershipDescription,
            contentTypeDescription = contentTypeDescription,
            updateDescription = updateDescription,
            selectionDescription = selectionDescription,
            // Progress-above cards carry the source on the cover's bottom-left
            // instead of a line under the title.
            bottomSource = if (spec.progressFullWidth) source else null,
            bottomNewChapters = if (spec.progressFullWidth) newChapters else 0,
            cover = cover,
        )
        if (!spec.progressFullWidth && readChapters != null && totalChapters != null && totalChapters > 0) {
            // Kept for every card with a chapter count so grid rows share one
            // height whether or not the book has been started yet.
            CardProgressStrip(
                read = readChapters,
                total = totalChapters,
                description = if (source.isNullOrBlank() && !spec.statusAbove) progressDescription else null,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp),
            )
        }
        val hasBottomStatus = !spec.progressFullWidth && !spec.statusAbove && !source.isNullOrBlank()
        if (spec.titleOnCover) {
            // The cover carries the only title; nothing below it.
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(titleSlot)
                    .padding(
                        start = 6.dp,
                        end = 6.dp,
                        bottom = if (!hasBottomStatus && footer == null) CoverInset else 0.dp,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                EiCardTitleText(
                    title = title,
                    maxLines = 2,
                    style = EiCardType.Title,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (hasBottomStatus) {
            val statusHorizontal = if (spec.titleOnCover) CoverInset else 6.dp
            StatusRow(
                source = source,
                read = readChapters,
                total = totalChapters,
                newChapters = newChapters,
                progressDescription = progressDescription,
                splitWidth = splitWidth,
                modifier = Modifier.padding(
                    start = statusHorizontal,
                    end = statusHorizontal,
                    bottom = 4.dp,
                ),
            )
        }
        footer?.invoke()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListCard(
    title: String,
    source: String?,
    rating: String?,
    readChapters: Int?,
    totalChapters: Int?,
    newChapters: Int,
    progressDescription: String,
    kind: EiContentKind?,
    membership: EiMembershipBadge?,
    selected: Boolean,
    selectionMode: Boolean,
    hasUpdate: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    membershipDescription: String,
    contentTypeDescription: String,
    updateDescription: String,
    selectionDescription: String,
    splitWidth: Dp,
    titleSlot: Dp,
    cover: @Composable BoxScope.() -> Unit,
    modifier: Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    val selectedModifier = if (selected) {
        Modifier.border(2.dp, LocalEiExtraColors.current.accent, CardShape)
    } else {
        Modifier
    }
    val stateSemantics = if (selected || selectionMode) {
        Modifier.semantics(mergeDescendants = true) { this.selected = selected }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    val cardBorder = eiCardBorder()
    Row(
        modifier = modifier
            .eiCardShadow(CardShape)
            .clip(CardShape)
            .background(eiCardSurface())
            .then(if (!selected) Modifier.border(cardBorder, CardShape) else Modifier)
            .then(selectedModifier)
            .then(stateSemantics)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(CoverAspect)
                .clip(CoverShape),
        ) {
            cover()
            rating?.let {
                EiRatingLabel(
                    text = it,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                )
            }
            membership?.let {
                EiMembershipBookmark(
                    badge = it,
                    contentDescription = membershipDescription,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(y = (-2).dp),
                )
            }
            if (selected) {
                EiSelectionCheck(
                    contentDescription = selectionDescription,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp),
                )
            } else if (selectionMode) {
                EiSelectionEmpty(
                    contentDescription = selectionDescription,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(titleSlot),
                contentAlignment = Alignment.CenterStart,
            ) {
                EiCardTitleText(
                    title = title,
                    maxLines = 2,
                    style = EiCardType.Title,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!source.isNullOrBlank() || readChapters != null || totalChapters != null || kind != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (kind != null) {
                        EiContentTypeIcon(
                            kind = kind,
                            contentDescription = contentTypeDescription,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    if (!source.isNullOrBlank()) {
                        EiSourceLabel(
                            text = source,
                            newChapters = newChapters,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (readChapters != null || totalChapters != null) {
                        EiSplitProgress(
                            read = readChapters,
                            total = totalChapters,
                            contentDescription = progressDescription,
                            modifier = Modifier
                                .width(splitWidth)
                                .padding(start = 6.dp),
                        )
                    }
                }
            }
            if (hasUpdate) {
                EiUpdateDot(
                    contentDescription = updateDescription,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            footer?.invoke()
        }
    }
}

@Composable
private fun CoverBox(
    title: String,
    rating: String?,
    kind: EiContentKind?,
    membership: EiMembershipBadge?,
    selected: Boolean,
    selectionMode: Boolean,
    hasUpdate: Boolean,
    titleOnCover: Boolean,
    membershipDescription: String,
    contentTypeDescription: String,
    updateDescription: String,
    selectionDescription: String,
    bottomSource: String? = null,
    bottomNewChapters: Int = 0,
    cover: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(CoverInset),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CoverAspect)
                .clip(CoverShape),
        ) {
            cover()
            if (titleOnCover) {
                OnCoverTitle(title = title)
            }
        }
        if (kind != null && membership == null) {
            EiContentTypeIcon(
                kind = kind,
                contentDescription = contentTypeDescription,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
            )
        }
        membership?.let {
            EiMembershipBookmark(
                badge = it,
                contentDescription = membershipDescription,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = (-2).dp)
                    .padding(start = 8.dp),
            )
        }
        if (rating != null && !selected && !selectionMode) {
            EiRatingLabel(
                text = rating,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
            )
        }
        if (hasUpdate || !bottomSource.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = EiSpace.S,
                        end = EiSpace.S,
                        bottom = EiSpace.Xs,
                    ),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
            ) {
                if (hasUpdate) {
                    EiUpdateDot(contentDescription = updateDescription)
                }
                if (!bottomSource.isNullOrBlank()) {
                    EiSourceLabel(
                        text = bottomSource,
                        newChapters = bottomNewChapters,
                        textStyle = EiCardType.CoverMeta,
                    )
                }
            }
        }
        if (selected) {
            EiSelectionCheck(
                contentDescription = selectionDescription,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
            )
        } else if (selectionMode) {
            EiSelectionEmpty(
                contentDescription = selectionDescription,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
            )
        }
    }
}

// Scannable reading progress under the cover: a 3dp accent line across the
// card plus the whole percent. The split-progress pill carries the read/total
// counts and the accessibility label; when the card has no source line (and
// therefore no pill) the strip exposes that description itself.
@Composable
private fun CardProgressStrip(
    read: Int?,
    total: Int,
    description: String?,
    modifier: Modifier = Modifier,
) {
    val percent = cardProgressPercent(read, total) ?: return
    val fraction = (read ?: 0).coerceIn(0, total).toFloat() / total
    val locale = LocalEiLocale.current
    val percentText = remember(percent, locale) {
        NumberFormat.getPercentInstance(locale).format(percent / 100.0)
    }
    val extra = LocalEiExtraColors.current
    val semanticsModifier = if (description.isNullOrEmpty()) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier.clearAndSetSemantics { contentDescription = description }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(semanticsModifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CardProgressBar(
            fraction = fraction,
            modifier = Modifier.weight(1f),
            height = 3.dp,
        )
        Text(
            text = percentText,
            style = EiCardType.Num,
            color = extra.muted,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

// Narrow tiles (the 140dp dashboard rails) cannot hold a source chip beside
// the 56dp split-progress pill: the chip ellipsized "Chikari Novel" to
// "Chikari ...". Stack them instead; wider cards keep the single row.
private val NarrowStatusRowWidth = 150.dp

@Composable
private fun StatusRow(
    source: String?,
    read: Int?,
    total: Int?,
    newChapters: Int,
    progressDescription: String,
    splitWidth: Dp,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth < NarrowStatusRowWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!source.isNullOrBlank()) {
                    EiSourceLabel(
                        text = source,
                        newChapters = newChapters,
                    )
                }
                if (read != null || total != null) {
                    EiSplitProgress(
                        read = read,
                        total = total,
                        contentDescription = progressDescription,
                        modifier = Modifier.width(splitWidth),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!source.isNullOrBlank()) {
                    EiSourceLabel(
                        text = source,
                        newChapters = newChapters,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (read != null || total != null) {
                    EiSplitProgress(
                        read = read,
                        total = total,
                        contentDescription = progressDescription,
                        modifier = Modifier.width(splitWidth),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.OnCoverTitle(title: String) {
    val extra = LocalEiExtraColors.current
    val density = LocalDensity.current
    // Narrow tiles break "Blacksmith's" into "Blacksmith" / "'s" because the
    // platform breaker may split at an apostrophe. Word joiners keep the
    // possessive on one line; they render as nothing.
    val wrappedTitle = remember(title) {
        title.replace("'", "\u2060'\u2060").replace("\u2019", "\u2060\u2019\u2060")
    }
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to extra.scrim.copy(alpha = 0f),
                    0.55f to extra.scrim.copy(alpha = 0.72f),
                    1f to extra.scrim,
                ),
            )
            .padding(top = 20.dp, bottom = 8.dp)
            .padding(start = 8.dp, end = 8.dp),
    ) {
        EiCardTitleText(
            title = wrappedTitle,
            maxLines = 3,
            preformat = false,
            textAlign = TextAlign.Center,
            style = EiCardType.Title.copy(fontWeight = FontWeight.Bold),
            color = extra.onScrim,
            stroke = Stroke(
                width = with(density) { 3.dp.toPx() },
                join = StrokeJoin.Round,
            ),
            strokeColor = MaterialTheme.colorScheme.scrim,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
