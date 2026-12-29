package dev.eireader.app.features.book.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.book.domain.BookActionKind
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.book.domain.BookDownloadOption
import dev.eireader.app.features.book.domain.bookActionState
import dev.eireader.app.features.downloads.data.DownloadState
import dev.eireader.uikit.CardProgressBar
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.isLargeText
import kotlin.math.roundToInt

// The acquisition the CTA sends to the provider: a still-downloadable pick
// wins, then the feed's default, then the first option the server will hand
// over. Null leaves the choice to the provider (no options, or all of them
// sample/buy-only — the add then fails with its own reason).
internal fun opdsSelectedOption(
    options: List<BookDownloadOption>,
    selectedKey: String?,
): BookDownloadOption? =
    options.firstOrNull { it.key == selectedKey }?.takeIf { it.isDownloadable }
        ?: options.firstOrNull { it.isDefault && it.isDownloadable }
        ?: options.firstOrNull { it.isDownloadable }

// OPDS: the page's only action. The feed's acquisitions sit right above it —
// a rail of formats when there is a real choice, one plain label otherwise —
// and an option the server will not hand over keeps its reason under it.
private fun opdsReasonRes(reason: String): Int = when {
    reason.equals("Sample", true) -> R.string.opds_reason_sample
    reason.equals("Buy", true) -> R.string.opds_reason_buy
    reason.equals("Borrow", true) -> R.string.opds_reason_borrow
    reason.equals("Subscribe", true) -> R.string.opds_reason_subscribe
    reason.equals("IndirectOnly", true) -> R.string.opds_reason_indirect
    else -> R.string.opds_reason_unsupported
}

@Composable
internal fun OpdsActions(
    action: BookActionKind,
    options: List<BookDownloadOption>,
    selected: BookDownloadOption?,
    adding: Boolean,
    onSelect: (BookDownloadOption) -> Unit,
    onAdd: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCatalog: () -> Unit,
    onCancel: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val downloadable = remember(options) { options.filter { it.isDownloadable } }
    val label = when (action) {
        BookActionKind.AddToLibrary -> stringResource(R.string.opds_add_to_library)
        BookActionKind.OpenLibrary -> stringResource(R.string.opds_open)
        // Known entry with pdf/djvu/mobi only: say so instead of bouncing back
        // to the catalogue, which looks like an endless loop.
        BookActionKind.NotDownloadable -> stringResource(R.string.opds_no_format)
        else -> stringResource(R.string.opds_open_catalog)
    }
    val onClick = when (action) {
        BookActionKind.AddToLibrary -> onAdd
        BookActionKind.OpenLibrary -> onOpenLibrary
        BookActionKind.NotDownloadable -> ({})
        else -> onOpenCatalog
    }
    val leadingIcon = when (action) {
        BookActionKind.AddToLibrary -> Icons.Filled.BookmarkBorder
        BookActionKind.OpenLibrary -> Icons.Filled.PlayArrow
        BookActionKind.NotDownloadable -> Icons.Filled.Block
        else -> Icons.Filled.Public
    }
    Column {
        if (options.isNotEmpty()) {
            if (downloadable.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                ) {
                    options.forEach { option ->
                        EiFilterChip(
                            selected = option.key == selected?.key,
                            onClick = { onSelect(option) },
                            label = option.format,
                            enabled = option.isDownloadable,
                        )
                    }
                }
            } else {
                // One usable file is not a choice: a plain label, no selector.
                downloadable.firstOrNull()?.let { option ->
                    Text(
                        text = option.format,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            options.forEach { option ->
                val reason = option.unavailableReason ?: return@forEach
                Text(
                    text = "${option.format} · ${stringResource(opdsReasonRes(reason))}",
                    style = EiCardType.Meta,
                    color = extra.muted,
                )
            }
            Spacer(modifier = Modifier.height(EiSpace.S))
        }
        // The same 48dp pill in both states keeps the page from jumping while
        // the file is being added; Cancel sits beside it, never below it.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        ) {
            EiButton(
                onClick = onClick,
                style = EiButtonStyle.Primary,
                enabled = !adding && action != BookActionKind.NotDownloadable,
                busy = adding,
                busyDescription = label,
                leadingIcon = leadingIcon,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (adding) stringResource(R.string.opds_opening_book) else label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (adding) {
                EiButton(onClick = onCancel, style = EiButtonStyle.Text) {
                    Text(stringResource(R.string.st_cancel), maxLines = 1)
                }
            }
        }
    }
}

// Continue / Start / Read again as the page's loudest primary CTA. Under it a
// pair of compact pills — download, site/login, and options (download refuses
// with a hint until the book is in the library and shows progress in place).
@Composable
internal fun ActionRow(
    book: BookDetails,
    chaptersLoading: Boolean,
    continueTitle: String,
    continueIndexOverride: Int? = null,
    continueTitleOverride: String? = null,
    hasSavedProgress: Boolean = false,
    // A failed refresh with no stored rows is not a genuine empty list.
    chaptersFailed: Boolean = false,
    downloadEnabled: Boolean,
    showDownload: Boolean = true,
    // Audio has no tools (no translation/export/migration); the source row and
    // the library toggle remain.
    showTools: Boolean = true,
    downloadRunning: Boolean = false,
    downloadQueued: Boolean = false,
    downloadPercent: Float? = null,
    onStopDownload: () -> Unit = {},
    showSource: Boolean,
    toolCount: Int,
    toolsExpanded: Boolean,
    onContinue: () -> Unit,
    onOpenDownloadPanel: () -> Unit,
    onOpenSourcePanel: () -> Unit,
    onToggleTools: () -> Unit,
) {
    val continueChapter = book.continueChapter
    val continueIndex = continueIndexOverride ?: continueChapter?.index
    val resolvedContinueTitle = continueTitleOverride
        ?.takeIf { it.isNotBlank() }
        ?: continueTitle
    val action = bookActionState(
        chaptersLoading = chaptersLoading,
        totalChapters = book.totalChapters,
        readCount = book.readCount,
        chapterIndex = continueIndex,
        chapterTitle = resolvedContinueTitle.takeIf { it.isNotBlank() }
            ?: continueChapter?.title?.takeIf { it.isNotBlank() },
        hasSavedProgress = hasSavedProgress,
    )
    val chapterIndex = action.chapterIndex
    val chapterTitle = action.chapterTitle?.takeIf { it.isNotBlank() }
    // No fallback "Ch. 1": while loading there is no chapter to name yet, and
    // a real chapter list always answers with an index before this runs.
    val label = when (action.kind) {
        BookActionKind.LoadingChapters -> stringResource(R.string.book_chapters_loading)
        BookActionKind.NoChapters -> stringResource(
            if (chaptersFailed) {
                R.string.book_chapters_refresh_failed
            } else {
                R.string.book_no_chapters
            },
        )
        BookActionKind.ReadAgain -> chapterTitle?.let {
            stringResource(R.string.book_read_again_title_fmt, it)
        } ?: chapterIndex?.let {
            stringResource(R.string.book_read_again_fmt, it)
        } ?: stringResource(R.string.book_no_chapters)
        BookActionKind.Start -> stringResource(R.string.book_start)
        BookActionKind.Continue -> chapterTitle?.let {
            stringResource(R.string.book_continue_title_fmt, it)
        } ?: chapterIndex?.let {
            stringResource(R.string.book_continue_fmt, it)
        } ?: stringResource(R.string.book_no_chapters)
        // Catalogue entries never reach this row (the page swaps in the OPDS
        // action block); the labels only keep the enum mapping total.
        BookActionKind.AddToLibrary -> stringResource(R.string.opds_add_to_library)
        BookActionKind.OpenLibrary -> stringResource(R.string.opds_open)
        BookActionKind.OpenCatalog -> stringResource(R.string.opds_open_catalog)
        BookActionKind.NotDownloadable -> stringResource(R.string.opds_no_format)
    }
    Column {
        EiButton(
            onClick = onContinue,
            enabled = action.enabled,
            style = EiButtonStyle.Primary,
            busy = action.kind == BookActionKind.LoadingChapters,
            busyDescription = label,
            leadingIcon = Icons.Filled.PlayArrow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(EiSpace.S))
        val largeText = isLargeText()
        val download: @Composable (Modifier) -> Unit = { modifier ->
            if (downloadRunning) {
                val fraction = downloadPercent?.coerceIn(0f, 1f)
                Row(
                    modifier = modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                ) {
                    EiCompactButton(
                        icon = Icons.Filled.Download,
                        label = if (downloadQueued) {
                            stringResource(R.string.book_ch_dl_queued)
                        } else if (fraction != null) {
                            stringResource(
                                R.string.dl_downloading_fmt,
                                (fraction * 100).roundToInt(),
                            )
                        } else {
                            stringResource(R.string.book_action_download)
                        },
                        progress = if (downloadQueued) null else fraction,
                        enabled = false,
                        onClick = {},
                        modifier = Modifier.weight(1f),
                    )
                    EiIconButton(
                        icon = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.dl_action_stop),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onStopDownload,
                    )
                }
            } else {
                EiCompactButton(
                    icon = Icons.Filled.Download,
                    label = stringResource(R.string.book_action_download),
                    enabled = downloadEnabled,
                    onClick = onOpenDownloadPanel,
                    modifier = modifier,
                )
            }
        }
        val source: @Composable (Modifier) -> Unit = { modifier ->
            EiCompactButton(
                icon = Icons.Filled.Public,
                label = stringResource(R.string.book_action_source),
                onClick = onOpenSourcePanel,
                modifier = modifier,
            )
        }
        val options: @Composable (Modifier) -> Unit = { modifier ->
            EiCompactButton(
                icon = Icons.Filled.Tune,
                label = stringResource(R.string.book_action_options_fmt, toolCount),
                contentDescription = stringResource(R.string.book_action_tools_cd_fmt, toolCount),
                selected = toolsExpanded,
                onClick = onToggleTools,
                modifier = modifier,
            )
        }
        if (largeText) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                if (showDownload) download(Modifier.fillMaxWidth())
                if (showSource) source(Modifier.fillMaxWidth())
                if (showTools) options(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                if (showDownload) download(Modifier.weight(1f))
                if (showSource) source(Modifier.weight(1f))
                if (showTools) options(Modifier.weight(1f))
            }
        }
    }
}

// Honest book-level download block: the queue state plus the action that can
// actually change it. No fake "downloading" while CF/login or the network is
// blocking the source.
@Composable
internal fun DownloadQueueNotice(
    state: DownloadState,
    error: String?,
    progress: Float? = null,
    sourceUrl: String,
    onOpenSource: () -> Unit,
    onRetry: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = when (state) {
        DownloadState.NEEDS_SOURCE_ACTION -> R.string.dl_status_source_action
        DownloadState.WAITING_NETWORK -> R.string.dl_status_waiting_network
        DownloadState.PAUSED -> R.string.dl_status_paused
        else -> R.string.dl_status_failed_fmt
    }
    val titleText = if (state == DownloadState.FAILED) {
        stringResource(title, error ?: stringResource(R.string.dl_status_cancelled))
    } else {
        stringResource(title)
    }
    EiSectionCard(
        title = titleText,
        description = error?.takeIf { it.isNotBlank() } ?: stringResource(
            when (state) {
                DownloadState.NEEDS_SOURCE_ACTION -> R.string.book_dl_source_action_desc
                DownloadState.WAITING_NETWORK -> R.string.book_dl_waiting_network_desc
                DownloadState.PAUSED -> R.string.book_dl_paused_desc
                else -> R.string.book_dl_failed_desc
            },
        ),
        contentPadding = PaddingValues(horizontal = EiSpace.S, vertical = EiSpace.Xs),
    ) {
        if (progress != null) {
            CardProgressBar(
                fraction = progress,
                height = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
            )
        }
        EiChipFlow(modifier = Modifier.padding(horizontal = EiSpace.S)) {
            if (state == DownloadState.NEEDS_SOURCE_ACTION && sourceUrl.isNotBlank()) {
                Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                    EiCompactButton(
                        label = stringResource(R.string.dl_action_open_source),
                        onClick = onOpenSource,
                    )
                }
            }
            if (state != DownloadState.PAUSED) {
                Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                    EiCompactButton(
                        label = stringResource(R.string.dl_action_retry),
                        onClick = onRetry,
                    )
                }
            }
            if (state == DownloadState.PAUSED) {
                Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                    EiCompactButton(
                        label = stringResource(R.string.dl_action_resume),
                        onClick = onResume,
                    )
                }
            }
            if (state == DownloadState.WAITING_NETWORK) {
                Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                    EiCompactButton(
                        label = stringResource(R.string.dl_action_pause),
                        onClick = onPause,
                    )
                }
            }
            Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                EiCompactButton(
                    label = stringResource(R.string.dl_action_cancel),
                    onClick = onCancel,
                )
            }
        }
    }
}

// Persistent Resume for video downloads. Media3 keeps STOPPED rows across
// process death, so this block is derived from the real queue state instead of
// a transient notification.
@Composable
internal fun VideoDownloadPausedNotice(onResume: () -> Unit) {
    EiSectionCard(
        title = stringResource(R.string.dl_status_paused),
        description = stringResource(R.string.book_dl_paused_desc),
        contentPadding = PaddingValues(horizontal = EiSpace.S, vertical = EiSpace.Xs),
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = EiSpace.S)
                .width(IntrinsicSize.Max),
        ) {
            EiCompactButton(
                label = stringResource(R.string.dl_action_resume),
                onClick = onResume,
            )
        }
    }
}

// A failed delete is state, not a disappearing toast: the row stays above the
// chapter list with the same retry until it succeeds or the user dismisses it.
// The selection is untouched here; it is cleared by the action only on success.
@Composable
internal fun ChapterDeleteErrorNotice(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(EiRadius.Chip))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(start = EiSpace.M, top = EiSpace.Xxs, bottom = EiSpace.Xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .padding(end = EiSpace.Xs),
        ) {
            EiCompactButton(
                label = stringResource(R.string.dl_action_retry),
                onClick = onRetry,
            )
        }
        EiIconButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.book_delete_error_dismiss),
            tint = MaterialTheme.colorScheme.onErrorContainer,
            iconSize = EiSize.IconCompact,
            onClick = onDismiss,
        )
    }
}
