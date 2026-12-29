package dev.eireader.app.features.book.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.book.domain.bookChaptersCountKnown
import dev.eireader.app.features.dashboard.ui.formatDurationLocalized
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSplitProgress
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.eiDecimal
import dev.eireader.uikit.isLargeText
import java.util.Locale

// Stat strip cells: a missing rating is not a cell ("-" never eats a third of
// the card); only real numbers earn the rating slot.
internal enum class StatCell { Rating, Progress, Time }

internal fun statStripCells(rating: Float): List<StatCell> =
    if (rating > 0f) {
        listOf(StatCell.Rating, StatCell.Progress, StatCell.Time)
    } else {
        listOf(StatCell.Progress, StatCell.Time)
    }

// "4.5" / "5" from a float, no trailing zeros (stat strip).
internal fun formatRating(value: Float, locale: Locale): String = eiDecimal(value, 1, locale)

// Honest sub-percent progress: 5/1432 must read 0.35%, not 0%.
internal fun formatPercent(read: Int, total: Int, locale: Locale): String {
    if (read <= 0 || total <= 0) return eiDecimal(0, 0, locale)
    val value = read * 100.0 / total
    return when {
        value < 1.0 -> String.format(locale, "%.2f", value)
        value < 10.0 -> String.format(locale, "%.1f", value)
        else -> String.format(locale, "%.0f", value)
    }
}

// Two or three compartments: rating only when the plugin gives a score (a
// missing rating never leaves a "-" slot taking a third of the card); read /
// total + percent; total reading time with its estimate mark. Each cell owns
// one merged accessibility description instead of three loose labels.
@Composable
internal fun StatStrip(
    book: BookDetails,
    chaptersLoading: Boolean,
    downloadedOverride: Int? = null,
) {
    val extra = LocalEiExtraColors.current
    val locale = LocalEiLocale.current
    val ttsLabel = formatDurationLocalized(book.ttsMinutes * 60_000L)
    val chaptersKnown = bookChaptersCountKnown(chaptersLoading, book.totalChapters)
    val novelDownloaded = remember(book.chapters) {
        book.chapters.count { it.downloaded || it.offline }
    }
    val downloaded = downloadedOverride ?: novelDownloaded
    val largeText = isLargeText()
    val noneLabel = stringResource(R.string.book_stat_none)
    val ratingLabel = stringResource(R.string.book_stat_rating)
    val percentLabel = stringResource(
        R.string.book_stat_read_pct_dec_fmt,
        formatPercent(book.readCount, book.totalChapters, locale),
    )
    val downloadedLabel = if (book.contentType == ContentType.Audio) {
        stringResource(R.string.book_stat_tracks_fmt, book.totalChapters)
    } else {
        stringResource(R.string.book_stat_downloaded_fmt, downloaded)
    }
    val readTime = formatDurationLocalized(book.readMinutes * 60_000L)
    val totalTime = formatDurationLocalized((book.readMinutes + book.ttsMinutes) * 60_000L)
    val totalTimeLabel = stringResource(R.string.book_stat_total_time_fmt, totalTime)
    val readTimeLabel = stringResource(R.string.book_stat_read_fmt, readTime)
    val ttsValue = if (book.ttsMinutes > 0) {
        stringResource(R.string.book_stat_tts_value_fmt, ttsLabel)
    } else {
        null
    }
    val cells = statStripCells(book.rating)

    val ratingCell: @Composable (Modifier) -> Unit = { modifier ->
        val ratingValue = formatRating(book.rating, locale)
        Column(
            modifier = modifier.clearAndSetSemantics {
                contentDescription = "$ratingValue $ratingLabel"
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = ratingValue,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = extra.accent,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = ratingLabel,
                    style = EiCardType.Meta,
                    color = extra.muted,
                    maxLines = 1,
                )
            }
        }
    }
    val progressCell: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier.clearAndSetSemantics {
                contentDescription = if (chaptersKnown) {
                    listOf(percentLabel, downloadedLabel).joinToString(" · ")
                } else {
                    noneLabel
                }
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (chaptersKnown) {
                EiSplitProgress(
                    read = book.readCount,
                    total = book.totalChapters,
                    modifier = Modifier.width(
                        EiSize.SplitProgress * LocalDensity.current.fontScale.coerceIn(1f, 2f),
                    ),
                    contentDescription = stringResource(
                        R.string.card_ratio_fmt,
                        book.readCount,
                        book.totalChapters,
                    ),
                )
                Spacer(modifier = Modifier.height(EiSpace.Xxs))
                Text(
                    text = percentLabel,
                    style = EiCardType.Meta,
                    color = extra.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    // Audio has no downloads by design: show the track count
                    // instead of a permanent fake "0 downloaded".
                    text = downloadedLabel,
                    style = EiCardType.Meta,
                    color = if (book.contentType == ContentType.Audio) extra.muted else extra.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = noneLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = noneLabel,
                    style = EiCardType.Meta,
                    color = extra.muted,
                    maxLines = 1,
                )
            }
        }
    }
    val timeCell: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier = modifier.clearAndSetSemantics {
                contentDescription = listOfNotNull(totalTimeLabel, readTimeLabel, ttsValue)
                    .joinToString(" · ")
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = totalTimeLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = readTimeLabel,
                style = EiCardType.Meta,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ttsValue != null) {
                Text(
                    text = ttsValue,
                    style = EiCardType.Meta,
                    color = extra.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val renderCell: @Composable (StatCell, Modifier) -> Unit = { cell, modifier ->
        when (cell) {
            StatCell.Rating -> ratingCell(modifier)
            StatCell.Progress -> progressCell(modifier)
            StatCell.Time -> timeCell(modifier)
        }
    }

    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    EiCard(contentPadding = PaddingValues(horizontal = EiSpace.L, vertical = EiSpace.M)) {
        if (largeText) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) HorizontalDivider(color = dividerColor)
                    renderCell(cell, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = EiSize.StatStripHeight),
            ) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) {
                        VerticalDivider(
                            modifier = Modifier
                                .height(EiSize.StatStripHeight)
                                .padding(vertical = EiSpace.Xs),
                            color = dividerColor,
                        )
                    }
                    renderCell(cell, Modifier.weight(1f))
                }
            }
        }
    }
}

// Chapters an export can write: downloaded remote bodies plus every chapter of
// a local file book (its content is already on the device, `offline`).
internal fun downloadedChapterCount(
    book: BookDetails,
    isVideoBook: Boolean,
    videoCompletedCount: Int,
): Int = if (isVideoBook) videoCompletedCount else book.chapters.count { it.downloaded || it.offline }
