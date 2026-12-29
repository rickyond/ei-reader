package dev.eireader.app.features.book.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.core.chapterRowKey
import dev.eireader.app.design.RangeSelection
import dev.eireader.app.design.logRangeSelect
import dev.eireader.app.design.rememberPersistedEnum
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.book.domain.ChapterFilter
import dev.eireader.app.features.book.domain.inReadingOrder
import dev.eireader.app.features.book.domain.matches
import dev.eireader.app.features.reader.document.chapterKey
import dev.eireader.app.features.translation.data.ChapterTranslation
import dev.eireader.app.features.translation.data.ChapterTranslationStatus
import dev.eireader.app.features.video.data.VideoDownloadAction
import dev.eireader.app.features.video.data.VideoDownloadItem
import dev.eireader.app.features.video.data.VideoDownloadState
import dev.eireader.app.shell.LocalImeBottom
import dev.eireader.core.log.EiLog
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.isLargeText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Chapter list window: its own scroll viewport inside the page, capped so
// the page stays navigable (the chapter list scrolls in its own window).
private val ChapterWindowHeight = 310.dp

// Chapters: count + read/downloaded summary on the left, the reading-order
// toggle on the right of the SAME header, and the whole browser (search,
// bulk buttons, list) on the same plate under the hairline — the order is a
// property of the list below, so it sits where the list is named. Tap flips
// it; the chapters follow live. Default is newest first (plugins serve
// 1 -> last).
@Composable
internal fun ChaptersSection(
    book: BookDetails,
    newestFirst: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    newCount: Int = 0,
    onToggleOrder: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val refreshLabel = stringResource(R.string.book_chapters_refreshing)
    val largeText = isLargeText()
    val extra = LocalEiExtraColors.current
    val actions: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        ) {
            if (refreshing) {
                EiSpinner(
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .size(16.dp)
                        .semantics { contentDescription = refreshLabel },
                )
            } else {
                // One normal refresh path. Full reparse is explicit in the gear
                // menu, never a hidden long-press on this icon.
                val refreshCd = stringResource(R.string.book_chapters_refresh_cd)
                Box(
                    modifier = Modifier
                        .size(EiSize.Touch)
                        .clip(RoundedCornerShape(EiRadius.Cover))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = refreshCd,
                            onClick = onRefresh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = extra.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            ChapterOrderToggle(newestFirst = newestFirst, onClick = onToggleOrder)
        }
    }
    val headerText: @Composable () -> Unit = {
        Column {
            Text(
                text = stringResource(R.string.book_chapters_header_fmt, book.totalChapters),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (newCount > 0) {
                Text(
                    text = stringResource(R.string.book_chapters_new_fmt, newCount),
                    style = EiCardType.Meta,
                    color = extra.accent,
                )
            }
        }
    }
    EiCard(contentPadding = PaddingValues(EiSpace.M)) {
        if (largeText) {
            headerText()
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                actions()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) { headerText() }
                Spacer(modifier = Modifier.width(EiSpace.S))
                actions()
            }
        }
        Spacer(modifier = Modifier.height(EiSpace.M))
        content()
    }
}

@Composable
private fun ChapterOrderToggle(newestFirst: Boolean, onClick: () -> Unit) {
    val accent = LocalEiExtraColors.current.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
        modifier = Modifier
            .clip(RoundedCornerShape(EiRadius.Control))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.book_order_cd),
                onClick = onClick,
            )
            .defaultMinSize(minHeight = EiSize.Touch)
            .padding(horizontal = EiSpace.S),
    ) {
        Icon(
            imageVector = if (newestFirst) {
                Icons.Filled.ArrowDownward
            } else {
                Icons.Filled.ArrowUpward
            },
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(EiSize.IconSmall),
        )
        Text(
            text = stringResource(
                if (newestFirst) R.string.book_order_newest else R.string.book_order_oldest,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
        )
    }
}

// Window position of a node that may be clipped by its scroll viewport:
// positionInWindow() clamps to the clip rect, so walk the parents unclipped.
private fun LayoutCoordinates.positionInWindowUnclipped(): Offset {
    var node: LayoutCoordinates = this
    var position = Offset.Zero
    while (true) {
        position += node.positionInParent()
        node = node.parentLayoutCoordinates ?: return position
    }
}

// Chapter browser: search field, the Download / Select / Last read buttons and
// filter chips, then the chapter list in its own scroll window (trails the
// READING ORDER switch). The selection bar floats over that window's bottom.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChapterBrowser(
    book: BookDetails,
    listState: LazyListState,
    // The page's own scroll: the bar floats over the chapter window's bottom
    // edge, and bringing it into view needs pixel scrolling, not item bounds.
    pageListState: LazyListState,
    searchFocused: Boolean,
    onSearchFocusChanged: (Boolean) -> Unit,
    translatedTitles: Map<Int, String>,
    newestFirst: Boolean,
    bulkBusy: BulkAction?,
    isVideoBook: Boolean,
    videoDownloads: Map<Int, VideoDownloadItem>,
    newChapters: Set<Int> = emptySet(),
    onVideoDownloadAction: (Int, VideoDownloadAction) -> Unit,
    translationStates: Map<String, ChapterTranslation>,
    translationConfigured: Boolean,
    downloadAvailable: Boolean,
    showDownload: Boolean = true,
    onOpenChapter: (Int) -> Unit,
    onDownloadNext100: () -> Unit,
    downloadRunning: Boolean,
    downloadQueued: Boolean,
    downloadPercent: Float?,
    onStopDownload: () -> Unit,
    onSelectChapters: () -> Unit,
    onTranslate: (Set<Int>, () -> Unit) -> Unit,
    onMarkRead: (Set<Int>, Boolean, () -> Unit) -> Unit,
    onDeleteTranslations: (Set<Int>, () -> Unit) -> Unit,
    onDownloadSelected: (Set<Int>) -> Unit,
    onDeleteDownloads: (Set<Int>, () -> Unit) -> Unit,
    onRetryTranslation: (Int) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberPersistedEnum("book.chapter_filter.${book.bookUrl}", ChapterFilter.All)
    var selectionState by remember(book.bookUrl) { mutableStateOf(RangeSelection<Int>()) }
    val selection = selectionState.selected
    val focusManager = LocalFocusManager.current
    // Long-press starts manual range selection; the Select toolbar button is a
    // separate range sheet for marking a from-to span read/unread.
    val selectionActive = selectionState.active
    LaunchedEffect(book.chapters) {
        selectionState = selectionState.prune(
            validKeys = book.chapters.map { it.index }.toSet(),
            autoDeactivateWhenEmpty = true,
        )
    }
    // Chapter the "Last read" button should land on; consumed once the list
    // (possibly un-filtered by clearing the search) contains it.
    var jumpTo by remember { mutableStateOf<Int?>(null) }
    val lastRead = book.lastReadIndex
    // The rail only exists while the list actually has somewhere to go.
    val listScrollable by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }

    val visible = remember(book, query, newestFirst, translatedTitles, filter) {
        val needle = query.trim()
        val matched = book.chapters.filter {
            filter.matches(it.isRead) && (
                needle.isBlank() ||
                    it.title.contains(needle, ignoreCase = true) ||
                    it.index.toString() == needle ||
                    translatedTitles[it.index]?.contains(needle, ignoreCase = true) == true
                )
        }
        matched.inReadingOrder(newestFirst)
    }

    // Truthful availability for destructive actions: only enabled when at
    // least one selected chapter actually has a translation / download.
    val selectedTranslated = if (selection.isEmpty()) {
        0
    } else {
        remember(book, selection, translationStates) {
            book.chapters.count { chapter ->
                chapter.index in selection && (
                    chapter.translated ||
                        translationStates[chapter.url ?: chapterKey(book.bookUrl, chapter.index)]
                            ?.status == ChapterTranslationStatus.Ready
                    )
            }
        }
    }
    val selectedDownloaded = if (selection.isEmpty()) {
        0
    } else {
        remember(book, selection, isVideoBook, videoDownloads) {
            book.chapters.count { chapter ->
                chapter.index in selection && if (isVideoBook) {
                    videoDownloads[chapter.index]?.state == VideoDownloadState.Completed
                } else {
                    chapter.downloaded || chapter.offline
                }
            }
        }
    }

    LaunchedEffect(jumpTo, visible) {
        val target = jumpTo ?: return@LaunchedEffect
        val position = chapterJumpPosition(visible, target)
        if (position >= 0) {
            listState.animateScrollToItem(position)
            jumpTo = null
        }
    }

    val searchFocusRequester = remember { FocusRequester() }
    val searchBringIntoView = remember { BringIntoViewRequester() }
    // The bar docks to the bottom of one very tall page item, and LazyList's
    // bring-into-view only resolves item bounds: it stops as soon as the item
    // is visible, never reaching the bar's sub-rect at its bottom. So scroll
    // the leftover pixels explicitly, once, on entering selection mode. Later
    // selection changes, busy and bar-height changes never move the page.
    val density = LocalDensity.current
    val gapPx = with(density) { EiSpace.S.toPx() }
    val navBarBottomPx = with(density) { WindowInsets.navigationBars.getBottom(this) }.toFloat()
    // The chapter search field sits right above the list, so an open keyboard
    // squeezes the usable strip exactly like the nav bar does.
    val imeBottomPx = with(density) { LocalImeBottom.current.toPx() }
    val windowHeightPx = LocalWindowInfo.current.containerSize.height.toFloat()
    var selectionBarBottomPx by remember { mutableStateOf(0f) }
    LaunchedEffect(selectionActive) {
        if (!selectionActive) {
            // Stale bounds must not short-circuit the next transition.
            selectionBarBottomPx = 0f
            return@LaunchedEffect
        }
        // The bar enters composition this frame; measure it after layout.
        withFrameNanos { }
        val barBottom = selectionBarBottomPx
        if (barBottom <= 0f) {
            // Nothing laid out this frame: never scroll blind.
            EiLog.event("book", "selection-bar-reveal-skipped", "reason" to "unmeasured")
            return@LaunchedEffect
        }
        val visibleBottomPx = windowHeightPx - maxOf(navBarBottomPx, imeBottomPx)
        val overflow = barBottom + gapPx - visibleBottomPx
        EiLog.event(
            "book",
            "selection-bar-reveal",
            "barBottom" to barBottom,
            "window" to windowHeightPx,
            "navInset" to navBarBottomPx,
            "ime" to imeBottomPx,
            "overflow" to overflow,
        )
        // Clamps at the content end: no loop, no overscroll guesswork.
        if (overflow > 0f) pageListState.scrollBy(overflow)
    }
    val resultsPeek = with(LocalDensity.current) { 320.dp.toPx() }
    LaunchedEffect(searchFocused) {
        if (!searchFocused) return@LaunchedEffect
        repeat(7) {
            // Keep the field and a slice of the results above the keyboard,
            // not just the 40dp input row.
            searchBringIntoView.bringIntoView(Rect(0f, 0f, 1f, resultsPeek))
            delay(80)
        }
    }
    Column {
        EiSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.book_ch_search_hint),
            onClear = { query = "" },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(searchBringIntoView),
            focusRequester = searchFocusRequester,
            onFocusChanged = onSearchFocusChanged,
            plate = false,
        )
        Spacer(modifier = Modifier.height(EiSpace.S))
        // Three compact plates. They are secondary tools, not page-level
        // actions; at large text they stack so no label is clipped.
        val largeText = isLargeText()
        val allDownloaded = remember(book.chapters, isVideoBook, videoDownloads) {
            allChaptersDownloaded(book.chapters, isVideoBook, videoDownloads)
        }
        val downloadButton: @Composable (Modifier) -> Unit = { modifier ->
            if (downloadRunning) {
                val fraction = downloadPercent?.coerceIn(0f, 1f)
                Row(
                    modifier = modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                ) {
                    EiCompactButton(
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
                    label = stringResource(
                        when {
                            allDownloaded -> R.string.book_chapters_all_downloaded
                            largeText -> R.string.book_action_download
                            else -> R.string.book_btn_download
                        },
                    ),
                    enabled = !allDownloaded,
                    onClick = onDownloadNext100,
                    modifier = modifier,
                )
            }
        }
        val selectButton: @Composable (Modifier) -> Unit = { modifier ->
            EiCompactButton(
                label = stringResource(R.string.book_btn_select),
                onClick = onSelectChapters,
                modifier = modifier,
            )
        }
        val lastReadButton: @Composable (Modifier) -> Unit = { modifier ->
            EiCompactButton(
                label = if (lastRead > 0) {
                    stringResource(R.string.book_btn_last_read_fmt, lastRead)
                } else {
                    stringResource(R.string.book_btn_last_read)
                },
                enabled = lastRead > 0,
                onClick = {
                    focusManager.clearFocus()
                    query = ""
                    filter = ChapterFilter.All
                    jumpTo = lastRead
                },
                modifier = modifier,
            )
        }
        if (largeText) {
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                if (showDownload) downloadButton(Modifier.weight(1f))
                selectButton(Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(EiSpace.S))
            lastReadButton(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                if (showDownload) downloadButton(Modifier.weight(1f))
                selectButton(Modifier.weight(1f))
                lastReadButton(Modifier.weight(1f))
            }
        }
        EiChipFlow {
            EiFilterChip(
                selected = filter == ChapterFilter.All,
                onClick = {
                    focusManager.clearFocus()
                    filter = ChapterFilter.All
                },
                label = stringResource(R.string.book_filter_all),
            )
            EiFilterChip(
                selected = filter == ChapterFilter.Read,
                onClick = {
                    focusManager.clearFocus()
                    filter = ChapterFilter.Read
                },
                label = stringResource(R.string.book_filter_read),
            )
            EiFilterChip(
                selected = filter == ChapterFilter.Unread,
                onClick = {
                    focusManager.clearFocus()
                    filter = ChapterFilter.Unread
                },
                label = stringResource(R.string.book_filter_unread),
            )
        }
        val scrollbarDragThumbTop = remember { mutableStateOf<Float?>(null) }
        // The selection bar floats over the window's bottom edge, so its
        // measured height is what the list reserves below the last chapter.
        // Measuring beats a constant: the bar grows with the font scale.
        var selectionBarHeightPx by remember { mutableStateOf(0) }
        val selectionBarInset = if (selectionActive) {
            with(LocalDensity.current) { selectionBarHeightPx.toDp() } + EiSpace.S
        } else {
            0.dp
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            // Rail and its drag gesture stay on the list window alone: the
            // bar sits above them and keeps every touch it gets.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .chapterScrollbarDrag(listState, listScrollable) {
                        scrollbarDragThumbTop.value = it
                    },
            ) {
                if (visible.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = selectionBarInset)
                            .heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.book_ch_empty_no_match),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = selectionBarInset),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = ChapterWindowHeight),
                    ) {
                        items(visible, key = { chapterRowKey(it.index) }) { chapter ->
                            val chapterUrl =
                                chapter.url ?: chapterKey(book.bookUrl, chapter.index)
                            ChapterRow(
                                chapter = chapter,
                                title = translatedTitles[chapter.index] ?: chapter.title,
                                isLastRead = chapter.index == lastRead,
                                isNew = chapter.index in newChapters,
                                translationStatus = translationStates[chapterUrl]?.status,
                                videoDownload = videoDownloads[chapter.index],
                                isVideoBook = isVideoBook,
                                onVideoDownloadAction = { action ->
                                    onVideoDownloadAction(chapter.index, action)
                                },
                                selectionActive = selectionActive,
                                selected = chapter.index in selection,
                                onClick = {
                                    if (selectionActive) {
                                        selectionState = selectionState.toggle(
                                            chapter.index,
                                            autoDeactivateWhenEmpty = true,
                                        )
                                    } else {
                                        onOpenChapter(chapter.index)
                                    }
                                },
                                onLongClick = {
                                    val next = selectionState.longPress(
                                        chapter.index,
                                        visible.map { it.index },
                                    )
                                    logRangeSelect("chapters", selectionState.count, next.count)
                                    selectionState = next
                                },
                                onRetryTranslation = { onRetryTranslation(chapter.index) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (listScrollable) {
                        ChapterScrollbar(
                            state = listState,
                            dragThumbTop = scrollbarDragThumbTop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
            if (selectionActive) {
                val allSelected = remember(visible, selection) {
                    visible.isNotEmpty() && visible.all { it.index in selection }
                }
                SelectionBar(
                    selectionCount = selection.size,
                    allSelected = allSelected,
                    translationConfigured = translationConfigured,
                    downloadAvailable = downloadAvailable,
                    showDownload = showDownload,
                    translatedCount = selectedTranslated,
                    downloadedCount = selectedDownloaded,
                    busy = bulkBusy,
                    onSelectAll = {
                        selectionState = selectionState.selectAll(
                            visible.map { it.index },
                            additive = true,
                        )
                    },
                    onTranslate = { onTranslate(selection) { selectionState = selectionState.close() } },
                    onMarkRead = { read ->
                        onMarkRead(selection, read) { selectionState = selectionState.close() }
                    },
                    onDeleteTranslations = {
                        onDeleteTranslations(selection) { selectionState = selectionState.close() }
                    },
                    onDownloadSelected = { onDownloadSelected(selection) },
                    onDeleteDownloads = {
                        onDeleteDownloads(selection) { selectionState = selectionState.close() }
                    },
                    onClear = { selectionState = selectionState.clear(keepActive = true) },
                    onClose = { selectionState = selectionState.close() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        // The stock window accessors clamp to the scroll
                        // viewport's clip rect, which is exactly the case we
                        // must measure (bar below the fold), so ask unclipped.
                        .onGloballyPositioned { coords ->
                            selectionBarBottomPx =
                                coords.positionInWindowUnclipped().y + coords.size.height
                        }
                        .onSizeChanged { selectionBarHeightPx = it.height },
                )
            }
        }
    }
}
