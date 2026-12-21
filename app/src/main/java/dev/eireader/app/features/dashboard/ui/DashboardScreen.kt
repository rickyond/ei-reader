package dev.eireader.app.features.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.design.components.BookCover
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.app.design.components.BookTileWidth
import dev.eireader.uikit.CardProgressBar
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiContinueCard
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiPullToRefreshBox
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SectionHeader
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SkeletonBar
import dev.eireader.uikit.SkeletonBox
import dev.eireader.app.core.relativeTimeLabel
import dev.eireader.app.features.dashboard.data.DashboardDataProvider
import dev.eireader.app.features.dashboard.domain.DashboardBook
import dev.eireader.app.features.library.data.LibraryUpdateScheduler
import dev.eireader.app.features.library.data.LibraryUpdateStatus
import dev.eireader.app.features.settings.ui.uiLocale
import dev.eireader.app.features.dashboard.domain.HistoryEntry
import dev.eireader.app.features.dashboard.domain.ReadingStats
import dev.eireader.app.features.dashboard.domain.UpdateItem
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.library.domain.LibraryBook
import dev.eireader.app.features.library.ui.LibraryCard
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.translation.data.MetadataTranslationController
import dev.eireader.app.features.translation.data.TitleSurface
import dev.eireader.app.features.translation.ui.TitleItem
import dev.eireader.app.features.translation.ui.rememberTranslatedTitles
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope

// Dashboard books are library books without the shelf/ranking metadata; the
// shared library card consumes this mapped shape.
private fun DashboardBook.toLibraryBook(): LibraryBook = LibraryBook(
    bookUrl = bookUrl,
    title = title,
    translatedTitle = translatedTitle,
    source = source,
    installId = installId,
    sourceLabel = sourceLabel,
    author = author,
    rating = rating,
    contentType = contentType,
    totalChapters = totalChapters,
    readChapters = readChapters,
    hasUpdate = hasNewChapters,
    shelfId = "reading",
    genres = emptyList(),
    lastReadRank = 0,
    lastUpdateRank = 0,
    addedRank = 0,
    lastReadLabel = updatedLabel,
    continueLabel = "",
    coverUrl = coverUrl,
)

// Live title when the current config still matches, otherwise the provider's
// persisted value (already on the row) stays.
private fun DashboardBook.withTitle(titles: Map<String, String>): DashboardBook =
    titles[bookKey]?.let { copy(translatedTitle = it) } ?: this

// Pure dashboard rails filters: the hero is repeated nowhere (Up next and
// History), and Up next skips books already shown in History. Keeping them
// separate makes the dedup rule testable without Compose.
internal fun filterUpNext(
    books: List<DashboardBook>,
    continueKey: String?,
    historyKeys: Set<String>,
): List<DashboardBook> = books.filterNot { it.bookKey == continueKey || it.bookKey in historyKeys }

internal fun historyWithoutHero(
    history: List<HistoryEntry>,
    continueKey: String?,
): List<HistoryEntry> = history.filterNot { it.book.bookKey == continueKey }

// History rail estimate: hidden for unopened books (0% read) and when no
// per-chapter sample exists. Estimates past a sane ceiling (e.g. 2 of 2059
// chapters -> "≈ 1289 h left") are technically right but unreadable on a card.
internal const val MaxHistoryEstimateMs = 200L * 60 * 60 * 1000

internal fun historyLeftMs(book: DashboardBook, avgChapterMs: Long?): Long? {
    if (book.readChapters <= 0 || book.chaptersLeft <= 0) return null
    return avgChapterMs
        ?.takeIf { it >= 60_000L && book.chaptersLeft <= MaxHistoryEstimateMs / it }
        ?.let { it * book.chaptersLeft }
}

// Empty Updates card: a partial failure in the last run deserves a warning
// instead of the calm "up to date" line. Hard run errors are persisted in
// AppSettings.libraryLastRunFailed; scheduler sync errors are not check runs.
internal fun updatesEmptyIsFailed(status: LibraryUpdateStatus): Boolean =
    (status as? LibraryUpdateStatus.LastRun)?.failed?.let { it > 0 } == true

private data class DashboardState(
    val stats: ReadingStats? = null,
    val continueBook: DashboardBook? = null,
    val nextUp: List<DashboardBook> = emptyList(),
    val updates: List<UpdateItem> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val libraryCount: Int = 0,
    val failed: Boolean = false,
)

// Dashboard order: continue reading (hero), time stats, up next, history,
// updates. The tab bar is docked, so the shell's content padding already
// clears it.
@Composable
fun DashboardScreen(
    contentPadding: PaddingValues,
    provider: DashboardDataProvider,
    metadataTranslations: MetadataTranslationController,
    refreshKey: Int = 0,
    onBookOpen: (String) -> Unit = {},
    onUpdatesOpen: () -> Unit = {},
    onHistoryOpen: () -> Unit = {},
    onStatsOpen: () -> Unit = {},
    // Opens the Finder tab from the empty-library onboarding card.
    onBrowseSources: (() -> Unit)? = null,
    // Opens the reader's TTS directly from the hero (nullable: absent hides
    // the action, e.g. in previews/tests).
    onListenBook: ((bookKey: String, chapter: Int) -> Unit)? = null,
) {
    var state by remember { mutableStateOf(DashboardState()) }
    var retryTick by remember { mutableStateOf(0) }
    var goalEditOpen by remember { mutableStateOf(false) }
    var pullTick by remember { mutableStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshFailed by remember { mutableStateOf(false) }
    var lastLoadedAt by remember { mutableLongStateOf(0L) }
    val updateStatus by LibraryUpdateScheduler.status.collectAsState()
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowTick = System.currentTimeMillis()
        }
    }

    LaunchedEffect(provider, refreshKey, retryTick, pullTick) {
        // Pull-to-refresh keeps the loaded cards on screen; every other load
        // (first paint, retry, tab refresh, midnight rollover) resets.
        val keptCards = refreshing && state.stats != null
        refreshFailed = false
        if (!keptCards) state = DashboardState()
        try {
            // Concurrent, one commit: sequential loads popped the screen in parts.
            supervisorScope {
                val statsDeferred = async { provider.readingStats() }
                val continueDeferred = async { provider.continueReading() }
                val nextUpDeferred = async { provider.nextUp() }
                val updatesDeferred = async { provider.updates() }
                val historyDeferred = async { provider.history(6) }
                val countDeferred = async { provider.libraryBookCount() }
                state = DashboardState(
                    stats = statsDeferred.await(),
                    continueBook = continueDeferred.await(),
                    nextUp = nextUpDeferred.await(),
                    updates = updatesDeferred.await(),
                    history = historyDeferred.await(),
                    libraryCount = countDeferred.await(),
                )
                lastLoadedAt = System.currentTimeMillis()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // A failed pull keeps the last good cards and shows an inline note;
            // initial/retry loads fall back to the full error card.
            if (keptCards) {
                refreshFailed = true
            } else {
                state = DashboardState(failed = true)
            }
        } finally {
            refreshing = false
        }
    }

    // Stats are bucketed by local date; roll "today" over at midnight while
    // the dashboard stays on screen.
    LaunchedEffect(provider) {
        while (true) {
            delay(msUntilNextLocalMidnight(ZonedDateTime.now()))
            retryTick++
        }
    }

    // FULL-mode titles: the live lane warms the rails; the provider's persisted
    // overlay stays the first-paint fallback.
    val libraryTitles = rememberTranslatedTitles(
        controller = metadataTranslations,
        items = remember(state.continueBook, state.nextUp, state.updates) {
            (listOfNotNull(state.continueBook) + state.nextUp + state.updates.map { it.book })
                .map { TitleItem(it.bookKey, it.title) }
        },
        surface = TitleSurface.Library,
    )
    val historyTitles = rememberTranslatedTitles(
        controller = metadataTranslations,
        items = remember(state.history) {
            state.history.map { TitleItem(it.book.bookKey, it.book.title) }
        },
        surface = TitleSurface.History,
    )
    val display = remember(state, libraryTitles, historyTitles) {
        state.copy(
            continueBook = state.continueBook?.withTitle(libraryTitles),
            nextUp = state.nextUp.map { it.withTitle(libraryTitles) },
            updates = state.updates.map { it.copy(book = it.book.withTitle(libraryTitles)) },
            history = state.history.map { it.copy(book = it.book.withTitle(historyTitles)) },
        )
    }
    // The hero already shows the current book; Up next lists other unfinished
    // books and never repeats a book from History.
    val history = remember(display.history, display.continueBook?.bookKey) {
        historyWithoutHero(display.history, display.continueBook?.bookKey)
    }
    val upNext = remember(display.nextUp, display.continueBook?.bookKey, display.history) {
        filterUpNext(
            books = display.nextUp,
            continueKey = display.continueBook?.bookKey,
            historyKeys = display.history.map { it.book.bookKey }.toSet(),
        )
    }
    // A library with only finished/unopened books still has rails to show;
    // only a truly empty library gets the onboarding card.
    val libraryEmpty = display.libraryCount == 0

    if (state.failed) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = EiSize.ScreenPad,
                end = EiSize.ScreenPad,
                top = contentPadding.calculateTopPadding() + EiSpace.S,
                bottom = contentPadding.calculateBottomPadding(),
            ),
        ) {
            item {
                EiCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.dash_load_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(EiSpace.M))
                    EiButton(
                        onClick = { retryTick++ },
                        style = EiButtonStyle.Primary,
                    ) {
                        Text(text = stringResource(R.string.dash_retry))
                    }
                }
            }
        }
        return
    }

    if (state.stats == null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = EiSize.ScreenPad,
                end = EiSize.ScreenPad,
                top = contentPadding.calculateTopPadding() + EiSpace.S,
                bottom = contentPadding.calculateBottomPadding(),
            ),
        ) {
            item { DashboardSkeleton() }
        }
        return
    }

    EiPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            pullTick++
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(EiSize.Gap),
        contentPadding = PaddingValues(
            start = EiSize.ScreenPad,
            end = EiSize.ScreenPad,
            top = contentPadding.calculateTopPadding() + EiSpace.S,
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        if (refreshFailed) {
            item(key = "refresh_error") {
                Text(
                    text = stringResource(R.string.dash_load_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (lastLoadedAt > 0L) {
            item(key = "updated") {
                val relative = if (nowTick - lastLoadedAt < 60_000L) {
                    stringResource(R.string.dash_updated_just_now)
                } else {
                    relativeTimeLabel(lastLoadedAt, nowTick, uiLocale())
                }
                Text(
                    text = stringResource(R.string.dash_updated_fmt, relative),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        display.continueBook?.let { continueBook ->
            item(key = "continue") {
                val lastSession = remember(display.history, continueBook.bookKey) {
                    display.history.firstOrNull { it.book.bookKey == continueBook.bookKey }
                }
                ContinueCard(
                    book = continueBook,
                    lastSession = lastSession,
                    onOpenBook = onBookOpen,
                    onListenBook = onListenBook,
                )
            }
        }

        item(key = "today") {
            EiCard(
                onClick = onStatsOpen,
                contentPadding = PaddingValues(
                    horizontal = EiSpace.M,
                    vertical = EiSpace.S,
                ),
            ) {
                TimeStatsPanel(
                    stats = display.stats!!,
                    dailyGoalMinutes = AppSettings.dailyGoalMinutes,
                    onGoalEdit = { goalEditOpen = true },
                )
            }
        }

        if (libraryEmpty) {
            item(key = "empty") {
                EiEmptyState(
                    title = stringResource(R.string.dash_empty_title),
                    description = stringResource(R.string.dash_empty_desc),
                    actionLabel = onBrowseSources?.let { stringResource(R.string.dash_empty_action) },
                    onAction = onBrowseSources,
                )
            }
        } else {
            if (upNext.isNotEmpty()) {
                item(key = "next_up") {
                    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                        SectionHeader(
                            title = stringResource(R.string.dash_up_next),
                            compact = true,
                        )
                        UpNextRail(
                            books = upNext,
                            onOpenBook = onBookOpen,
                        )
                    }
                }
            }

            if (history.isNotEmpty()) {
                item(key = "history") {
                    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                        SectionHeader(
                            title = stringResource(R.string.dash_history),
                            compact = true,
                            actionLabel = stringResource(R.string.dash_show_history),
                            onAction = onHistoryOpen,
                        )
                        HistoryRail(
                            history = history,
                            onOpenBook = onBookOpen,
                            avgChapterMs = display.stats?.avgChapterMs,
                        )
                    }
                }
            }

            item(key = "updates") {
                val updatesTitle = stringResource(R.string.dash_updates)
                val showAll = stringResource(R.string.dash_updates_history)
                if (display.updates.isEmpty()) {
                    val lastRunAt = AppSettings.libraryLastRunAt
                    val now = nowTick
                    val relative = when {
                        lastRunAt <= 0L -> null
                        now - lastRunAt < 60_000L -> stringResource(R.string.updates_last_run_just_now)
                        else -> relativeTimeLabel(lastRunAt, now, uiLocale())
                    }
                    val description = when {
                        AppSettings.libraryLastRunFailed || updatesEmptyIsFailed(updateStatus) ->
                            stringResource(R.string.dash_updates_failed)
                        relative != null ->
                            stringResource(R.string.dash_updates_checked_fmt, relative)
                        else -> stringResource(R.string.dash_up_to_date)
                    }
                    // Empty state collapses to the card header: no body and no
                    // divider until there is something to list.
                    EiSectionCard(
                        title = updatesTitle,
                        description = description,
                        actionLabel = showAll,
                        onAction = onUpdatesOpen,
                        compact = true,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                        SectionHeader(
                            title = updatesTitle,
                            actionLabel = showAll,
                            onAction = onUpdatesOpen,
                            compact = true,
                        )
                        UpdatesRail(
                            updates = display.updates,
                            onOpenBook = onBookOpen,
                        )
                    }
                }
            }

            item(key = "insights") {
                EiCard(
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.M,
                        vertical = EiSpace.S,
                    ),
                ) {
                    ReadingInsights(stats = display.stats!!)
                }
            }
        }
    }
    }
    if (goalEditOpen) {
        GoalEditSheet(onClose = { goalEditOpen = false })
    }
}

// Dashboard adapter for the shared resume block (same card as the library):
// ratio · saved chapter · source · author · last-read label, with the cover
// driving the card height.
@Composable
private fun ContinueCard(
    book: DashboardBook,
    lastSession: HistoryEntry?,
    onOpenBook: (String) -> Unit,
    onListenBook: ((bookKey: String, chapter: Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val title = book.translatedTitle ?: book.title
    val total = book.totalChapters.coerceAtLeast(0)
    val read = book.readChapters.coerceIn(0, total)
    val fraction = if (total > 0) read.toFloat() / total else 0f
    val sessionChapter = lastSession?.chapter?.takeIf { it > 0 }
    // One-line meta: chapter · source · last-read time (author/ratio moved
    // into the progress line so the hero stays scannable).
    val meta = listOfNotNull(
        sessionChapter?.let { stringResource(R.string.card_next_ch_fmt, it) },
        book.sourceLabel.trim().takeIf { it.isNotBlank() },
        lastSession?.readLabel?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { stringResource(R.string.book_no_chapters) }
    val listeningChapter = sessionChapter ?: book.nextChapter
    val listen = onListenBook
        ?.takeIf { book.contentType == ContentType.Novel }
        ?.let { open -> { open(book.bookKey, listeningChapter) } }
    // Unopened books (0% read) have no meaningful time estimate yet.
    val leftMs = book.estimatedLeftMs?.takeIf { it > 0L && read > 0 }
    val progressLabel = listOfNotNull(
        if (total > 0) {
            stringResource(R.string.dash_chapter_of_fmt, book.nextChapter, total)
        } else {
            null
        },
        leftMs?.let { formatTimeLeftLocalized(it) },
    ).joinToString(" · ")
    EiContinueCard(
        title = title,
        meta = meta,
        progressFraction = fraction,
        progressLabel = progressLabel,
        onClick = { onOpenBook(book.bookKey) },
        modifier = modifier,
        eyebrow = stringResource(R.string.lib_section_continue),
        primaryActionLabel = stringResource(R.string.dash_read),
        onPrimaryAction = { onOpenBook(book.bookKey) },
        primaryActionIcon = Icons.AutoMirrored.Filled.MenuBook,
        actionLabel = listen?.let { stringResource(R.string.dash_listen) },
        onAction = listen,
        actionIcon = Icons.Filled.Headphones,
        cover = {
            BookCover(
                title = title,
                coverUrl = book.coverUrl,
                hasUpdateDot = book.hasNewChapters,
                modifier = Modifier.fillMaxSize(),
                corner = EiRadius.Cover,
            )
        },
    )
}

// Loading skeleton in the final geometry: continue hero, stat panel, then the
// library-tile rails, so first paint never jumps when the single data commit
// lands.
@Composable
private fun DashboardSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SkeletonBar(
            modifier = Modifier.fillMaxWidth(),
            height = 132.dp,
            corner = EiRadius.Card,
        )
        Spacer(modifier = Modifier.height(EiSpace.M))
        SkeletonBar(
            modifier = Modifier.fillMaxWidth(),
            height = 144.dp,
            corner = EiRadius.Card,
        )
        Spacer(modifier = Modifier.height(EiSpace.M))
        Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.M)) {
            repeat(2) {
                SkeletonBox(width = BookTileWidth, height = 272.dp, corner = EiRadius.Card)
            }
        }
    }
}

// Thin dashboard progress bar: accent fill on an ink-tinted track (visible on
// any plate; the old surfaceVariant track melted into same-toned cards).
@Composable
internal fun DashBar(fraction: Float, modifier: Modifier = Modifier) {
    CardProgressBar(fraction = fraction, modifier = modifier, height = 4.dp)
}

// Up next rail: unfinished library books other than the hero, same card as the
// other dashboard rails.
@Composable
private fun UpNextRail(
    books: List<DashboardBook>,
    onOpenBook: (String) -> Unit,
) {
    if (books.isEmpty()) return
    val railStyle = AppSettings.cardStyle
        .takeIf { it != CardStyle.Horizontal } ?: CardStyle.Mat
    val railScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val railWidth = EiSize.Tile * railScale
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            books,
            key = { "next_up:${it.bookKey}" },
        ) { book ->
            LibraryCard(
                book = book.toLibraryBook(),
                onOpen = { onOpenBook(book.bookKey) },
                modifier = Modifier.width(railWidth),
                style = railStyle,
            )
        }
    }
}

// Updates rail: the same library card as History, with the accent +N label.
// Both Dashboard rails are one visual language and one 4dp gap.
@Composable
private fun UpdatesRail(
    updates: List<UpdateItem>,
    onOpenBook: (String) -> Unit,
) {
    if (updates.isEmpty()) return
    val railStyle = AppSettings.cardStyle
        .takeIf { it != CardStyle.Horizontal } ?: CardStyle.Mat
    val railScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val railWidth = EiSize.Tile * railScale
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            updates,
            key = { "update:${it.book.bookKey}" },
        ) { update ->
            LibraryCard(
                book = update.book.toLibraryBook().copy(newChapters = update.newChapters),
                onOpen = { onOpenBook(update.book.bookKey) },
                modifier = Modifier.width(railWidth),
                style = railStyle,
            )
        }
    }
}

// History rail: the same library card as the library rails. The cover opens
// the book; the small play disc continues from the saved position (a finished
// book gets "replay" instead).
@Composable
private fun HistoryRail(
    history: List<HistoryEntry>,
    onOpenBook: (String) -> Unit,
    avgChapterMs: Long? = null,
) {
    val railStyle = AppSettings.cardStyle
        .takeIf { it != CardStyle.Horizontal } ?: CardStyle.Mat
    val railScale = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val railWidth = EiSize.Tile * railScale
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
        // Footer only exists on started books; top alignment keeps covers
        // aligned even though the taller card adds a footer line.
        verticalAlignment = Alignment.Top,
    ) {
        itemsIndexed(
            history,
            key = { index, entry -> "history:${entry.book.bookKey}:$index" },
        ) { _, entry ->
            val book = entry.book
            val leftMs = historyLeftMs(book, avgChapterMs)
            LibraryCard(
                book = book.toLibraryBook(),
                onOpen = { onOpenBook(book.bookKey) },
                modifier = Modifier.width(railWidth),
                style = railStyle,
                footer = leftMs?.let { ms ->
                    {
                        Text(
                            text = formatTimeLeftLocalized(ms),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalEiExtraColors.current.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                },
            )
        }
    }
}
