package dev.eireader.app.features.library.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiContinueCard
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.app.R
import dev.eireader.app.design.logRangeSelect
import dev.eireader.app.shell.TabBarDecoration
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.isLargeText
import dev.eireader.uikit.eiCardBorder
import dev.eireader.uikit.eiCardElevation
import dev.eireader.uikit.eiCardSurface
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.design.components.CardStylePicker
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.ChipRail
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.FilterChipGroup
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiPhotoZone
import dev.eireader.uikit.EiRoundIconButton
import dev.eireader.uikit.eiPhotoInk
import dev.eireader.uikit.EiSlider
import dev.eireader.uikit.SkeletonBar
import dev.eireader.uikit.SkeletonBox
import dev.eireader.uikit.SheetHeaderAction
import dev.eireader.uikit.SheetSection
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.app.core.libraryListKey
import dev.eireader.app.core.libraryRowKey
import dev.eireader.data.library.LibraryGenreFacet
import dev.eireader.data.library.genreKey
import dev.eireader.data.library.libraryBookKey
import dev.eireader.core.api.getOrNull
import dev.eireader.core.log.EiLog
import dev.eireader.app.di.ReaderGraph
import dev.eireader.app.features.library.data.BulkActionResult
import dev.eireader.app.features.library.data.FolderImportFile
import dev.eireader.app.features.library.data.ImportProgress
import dev.eireader.app.features.library.data.LibraryDataProvider
import dev.eireader.data.library.LibraryFacets
import dev.eireader.app.features.library.data.LibraryPageCursor
import dev.eireader.app.features.library.data.LibraryPageFilters
import dev.eireader.app.features.library.data.LibraryPageSize
import dev.eireader.app.features.library.data.LibraryShelfSummary
import dev.eireader.app.features.library.data.expandGenreKeys
import dev.eireader.app.features.library.data.pruneMissing
import dev.eireader.app.features.library.data.sortAppliesToQuery
import dev.eireader.app.design.ViewStateStore
import dev.eireader.app.design.rememberPersistedOptionalEnum
import dev.eireader.app.design.rememberPersistedState
import dev.eireader.app.design.rememberPersistedStringSet
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.LibraryBook
import dev.eireader.app.features.library.domain.LibraryDefaultShelf
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.SmartShelf
import dev.eireader.app.features.library.domain.defaultDirection
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.data.TitleSurface
import dev.eireader.app.features.translation.ui.TitleItem
import dev.eireader.app.features.translation.ui.rememberTranslatedTitles
import dev.eireader.app.features.library.domain.Shelf
import dev.eireader.app.features.library.domain.SortDirection
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiSearchDebounceMillis
import dev.eireader.uikit.EiSpinner

private enum class LayoutMode { Grid, List }

// Keep grid cards wide enough for a readable cover and title: the stored
// 2..6 column preference is a ceiling, narrowed to what the screen width fits.
internal const val LibraryMinGridCardWidthDp = 104f

internal fun libraryGridColumns(storedColumns: Int, contentWidthDp: Float, fontScale: Float): Int {
    if (fontScale >= 1.3f) return 2
    val stored = storedColumns.coerceIn(2, 6)
    val gap = EiSpace.CardGap.value
    val fit = ((contentWidthDp + gap) / (LibraryMinGridCardWidthDp + gap)).toInt()
    return stored.coerceAtMost(fit.coerceAtLeast(2))
}

private enum class BulkAction { Delete, Move, Read, Unread }

// Returning from a book/bulk action refreshes only the pages the user had
// actually scrolled through, capped so a deep list never refetches all rows.
private const val MaxReloadPages = 5

// Library order: search first, shelf chips, mini-filters, last-read block, then
// the grid. Full filter state lives here so the big sheet and the mini-filters
// stay in two-way sync.
@Composable
fun LibraryScreen(
    contentPadding: PaddingValues,
    readerGraph: ReaderGraph,
    provider: LibraryDataProvider,
    refreshKey: Int = 0,
    onBookOpen: (String) -> Unit = {},
    // Quick resume straight to the reader at [chapter]; the reader restores the
    // saved offset only when that chapter holds it (ReaderOpenResolver).
    onBookContinue: (bookKey: String, chapter: Int) -> Unit = { key, _ -> onBookOpen(key) },
    // A bulk delete drops the row, so cached catalogue/search snapshots keep a
    // stale inLibrary badge until the shell invalidates them.
    onLibraryChanged: () -> Unit = {},
) {
    // Shelves are one ordered list: Reading + Completed pinned on top,
    // everything else is manageable (08-library.md). Deleting a shelf is
    // safe: its books are reparented to Reading, never dropped.
    var shelves by remember { mutableStateOf<List<Shelf>>(emptyList()) }
    var lastRead by remember { mutableStateOf<LibraryBook?>(null) }
    // A repaired cover URL outlives a disposed card; keep it keyed by book so
    // scrolling away never brings the broken art back.
    val coverFixes = remember { mutableStateMapOf<String, String>() }
    // Facets and shelf counters come from SQL, not from every loaded page.
    var facets by remember { mutableStateOf(LibraryFacets(emptyList(), emptyList())) }
    // Only a real facet answer may prune a saved filter: a failed load must
    // not wipe the user's selection.
    var facetsLoaded by remember { mutableStateOf(false) }
    var shelfSummaries by remember { mutableStateOf<List<LibraryShelfSummary>>(emptyList()) }
    // Per-shelf tabs: every active filter applies, the shelf pick does not.
    var shelfCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    // A separate flag: an empty map is both "not loaded yet" and "the filter
    // matched nothing", and only the second one is a truthful All 0.
    var shelfCountsLoaded by remember { mutableStateOf(false) }
    var metaLoaded by remember { mutableStateOf(false) }
    // The list is a keyset/bm25 pager: only visible pages live in memory.
    var pager by remember { mutableStateOf(LibraryPagerState()) }
    var selectAllBusy by remember { mutableStateOf(false) }

    var query by rememberSaveable { mutableStateOf("") }
    // Seed from the restored query: an empty first pass would load the
    // unfiltered page and reload again after the debounce, which also resets
    // the restored scroll.
    var appliedQuery by remember { mutableStateOf(query.trim()) }
    // What the user picked stays picked: shelves and filters live in
    // PersistedState; sort defaults live in Settings so the library and
    // Settings > Library share one value.
    // Empty shelf set = the All tab; empty sets = no source/genre filter.
    // LIBRARY_DEFAULT_SHELF: used when no shelf pick is stored yet; the user's
    // own pick (including All) on either shelf key still wins once persisted.
    val context = LocalContext.current
    val prefs = remember(context) { ViewStateStore.get(context) }
    val hasSavedShelves = remember { prefs.contains("library.shelves") }
    val hasSavedSmartShelf = remember { prefs.contains("library.smartShelf") }
    val defaultShelf = AppSettings.libraryDefaultShelf
    var selShelves by rememberPersistedStringSet(
        "library.shelves",
        default = if (!hasSavedSmartShelf && defaultShelf == LibraryDefaultShelf.Reading) {
            setOf("reading")
        } else {
            emptySet()
        },
    )
    var selSources by rememberPersistedStringSet("library.sources")
    var type by rememberPersistedOptionalEnum<ContentType>("library.type")
    var genres by rememberPersistedStringSet("library.genres")
    var smartShelf by rememberPersistedOptionalEnum<SmartShelf>(
        "library.smartShelf",
        default = if (hasSavedShelves) {
            null
        } else {
            when (defaultShelf) {
                LibraryDefaultShelf.Unread -> SmartShelf.Unread
                LibraryDefaultShelf.Updates -> SmartShelf.Updates
                else -> null
            }
        },
    )
    var savedSearches by rememberPersistedState(
        key = "library.savedSearches",
        default = emptyList<LibrarySavedSearch>(),
        encode = ::encodeSavedSearches,
        decode = ::decodeSavedSearches,
    )
    var savedSearchesOpen by rememberSaveable { mutableStateOf(false) }
    val sort = AppSettings.librarySort
    val sortDir = AppSettings.librarySortDir
    // Layout and columns are shared with the catalogue grid and Settings ->
    // Library (BOOKS_LIST_LAYOUT_MODE / BOOKS_GRID_COLUMNS in AppSettings).
    val layout = if (AppSettings.listLayout == "list") LayoutMode.List else LayoutMode.Grid
    // At 200 % three columns leave 6–8 characters per line; the approved
    // rule is two columns from 1.3× up, while the stored setting stays.
    val fontScale = LocalDensity.current.fontScale
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val contentWidthDp = screenWidthDp - 2 * EiSize.ScreenPad.value
    val columns = libraryGridColumns(AppSettings.gridColumns, contentWidthDp, fontScale)
    // One shared style (LIBRARY_SOURCE_STRIP_POSITION): setting it here also
    // drives the dashboard rails and the catalog grid. List layout always
    // renders C (the file's horizontal variant).
    val cardStyle = AppSettings.cardStyle

    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var sourceSheetOpen by rememberSaveable { mutableStateOf(false) }
    var genresSheetOpen by rememberSaveable { mutableStateOf(false) }
    var sortSheetOpen by rememberSaveable { mutableStateOf(false) }
    var shelfManagerOpen by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    // True from the picker handoff until importFiles + the library reload
    // finish; the sheet stays open and shows a blocking progress state.
    var importing by remember { mutableStateOf(false) }
    // Multi-book imports report per-file progress after the user confirms.
    var importProgress by remember { mutableStateOf<ImportProgress?>(null) }
    // Folder import: the scanned files waiting for the picker sheet; null
    // means that sheet is closed.
    var folderScan by remember { mutableStateOf<List<FolderImportFile>?>(null) }
    var folderScanning by remember { mutableStateOf(false) }
    // Selection is UI-only and keyed by the stable book URL. Cleared after a
    // fully successful bulk action; failed URLs stay selected for a retry.
    var selection by remember { mutableStateOf(LibrarySelection()) }
    var bulkBusy by remember { mutableStateOf(false) }
    var bulkDeleteOpen by remember { mutableStateOf(false) }
    var bulkMoveOpen by remember { mutableStateOf(false) }
    // Per-book action menu (long-press outside selection mode). Move and
    // delete need their own confirming sheets, so they keep the target book
    // while the action sheet closes.
    var actionBook by remember { mutableStateOf<LibraryBook?>(null) }
    var actionMoveBook by remember { mutableStateOf<LibraryBook?>(null) }
    var actionDeleteBook by remember { mutableStateOf<LibraryBook?>(null) }
    val resources = LocalResources.current
    val ioScope = rememberCoroutineScope()

    val listState = rememberLazyListState()
    var scrollRestoreDone by remember { mutableStateOf(false) }
    // The list is rebuilt from keyset pages on every visit, so its own saved
    // index is clamped to the skeleton slots before the rows come back. The
    // position therefore lives outside the composition.
    DisposableEffect(listState) {
        onDispose {
            // A pending restore keeps its row: the top the user sees meanwhile
            // is not where they left, and saving it would lose the position.
            if (!scrollRestoreDone && LibraryScrollMemory.index != null) return@onDispose
            if (pager.books.isNotEmpty()) {
                LibraryScrollMemory.index = listState.firstVisibleItemIndex
                LibraryScrollMemory.offset = listState.firstVisibleItemScrollOffset
            }
        }
    }
    // The button appears once the user is more than one viewport into the
    // list; the first pass keeps a restored position instead of snapping up.
    val showScrollToTop by remember(listState) {
        derivedStateOf {
            // firstVisibleItemIndex ignores the pinned sticky header; a scan of
            // visibleItemsInfo would keep reporting index 0 and never show it.
            val first = listState.firstVisibleItemIndex
            shouldShowScrollToTop(
                firstVisibleItemIndex = first,
                visibleItemCount = scrollingItemCount(
                    visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index },
                    firstVisibleItemIndex = first,
                ),
            )
        }
    }
    var scrollResetPrimed by remember { mutableStateOf(false) }
    fun currentFilters() = LibraryPageFilters(
        shelfIds = selShelves,
        sources = selSources,
        contentType = type,
        // Chips select genre keys; SQL matches stored spellings, so a key
        // expands to its variants (the key itself until facets load).
        genres = expandGenreKeys(genres, facets.genres),
        smartShelf = smartShelf,
    )
    val filters = remember(selShelves, selSources, type, genres, facets, smartShelf) { currentFilters() }

    // Older builds persisted raw genre names; the chips are keyed by genreKey
    // now. PersistedState rewrites the store on this assignment.
    LaunchedEffect(Unit) {
        val keys = genres.mapTo(mutableSetOf(), ::genreKey)
        if (keys != genres) genres = keys
    }

    // One page-fetch loop for first load, retry and the post-mutation refresh;
    // [generation] makes a stale response a no-op.
    suspend fun loadPages(
        generation: Int,
        targetPages: Int,
        pageFilters: LibraryPageFilters,
    ) {
        var cursor: LibraryPageCursor? = null
        var loaded = 0
        var first = true
        while (loaded < targetPages) {
            val slice = try {
                provider.libraryPage(
                    query = appliedQuery,
                    cursor = cursor,
                    limit = LibraryPageSize,
                    filters = pageFilters,
                    sort = sort,
                    direction = sortDir,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("library", "Library page failed", e)
                if (generation == pager.generation) {
                    pager = if (first) pager.failFirst(generation) else pager.failMore(generation)
                }
                return
            }
            if (generation != pager.generation) return
            if (first) {
                pager = pager.applyFirst(generation, slice)
                first = false
                EiLog.event(
                    "library",
                    "page",
                    "queryLen" to appliedQuery.length,
                    "loaded" to pager.books.size,
                    "hasMore" to pager.hasMore,
                    "total" to (pager.total ?: -1),
                )
            } else {
                pager = pager.beginMore()
                pager = pager.applyMore(generation, slice)
            }
            loaded++
            cursor = slice.nextCursor ?: break
            if (!slice.hasMore) break
        }
    }

    fun requestFirstPage() {
        pager = pager.beginFirst()
        val generation = pager.generation
        val pageFilters = currentFilters()
        ioScope.launch { loadPages(generation, 1, pageFilters) }
    }

    fun requestMore() {
        if (!pager.hasMore || pager.loadMoreBlocked) return
        val cursor = pager.cursor ?: return
        pager = pager.beginMore()
        val generation = pager.generation
        val pageFilters = currentFilters()
        ioScope.launch {
            val slice = try {
                provider.libraryPage(
                    query = appliedQuery,
                    cursor = cursor,
                    limit = LibraryPageSize,
                    filters = pageFilters,
                    sort = sort,
                    direction = sortDir,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("library", "Library next page failed", e)
                pager = pager.failMore(generation)
                return@launch
            }
            pager = pager.applyMore(generation, slice)
        }
    }

    fun retryMore() {
        pager = pager.retryMore()
        requestMore()
    }

    // Errors keep the previous numbers: a tab that lost its count would read
    // as an empty shelf, which is worse than a stale number.
    suspend fun loadShelfCounts() {
        EiLog.d(
            "library",
            "event=shelf-counts start sources=${selSources.size} genres=${genres.size} " +
                "type=${type?.name ?: "all"} queryLen=${appliedQuery.length}",
        )
        val requested = currentFilters()
        val requestedQuery = appliedQuery
        val counts = try {
            provider.shelfBookCounts(requested, requestedQuery)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EiLog.w("library", "event=shelf-counts failed", e)
            return
        }
        EiLog.d("library", "event=shelf-counts done shelves=${counts.size}")
        // A bulk action or a new search can answer late: never overwrite counts
        // for the newer facets or query.
        val now = currentFilters()
        if (now.sources == requested.sources && now.genres == requested.genres &&
            now.contentType == requested.contentType && now.smartShelf == requested.smartShelf &&
            appliedQuery == requestedQuery
        ) {
            shelfCounts = counts
            // Only a real answer counts as loaded; on failure the All tab keeps
            // showing no number instead of a wrong zero.
            shelfCountsLoaded = true
        }
    }

    suspend fun reloadMeta() {
        shelves = runCatching { provider.shelves() }
            .onFailure { EiLog.w("library", "Shelf reload failed", it) }
            .getOrDefault(shelves)
        lastRead = runCatching { provider.lastRead() }
            .onFailure { EiLog.w("library", "Resume reload failed", it) }
            .getOrNull()
        facets = runCatching { provider.libraryFacets() }
            .onFailure { EiLog.w("library", "Facet reload failed", it) }
            .onSuccess { facetsLoaded = true }
            .getOrDefault(facets)
        shelfSummaries = runCatching { provider.shelfSummaries() }
            .onFailure { EiLog.w("library", "Shelf summary reload failed", it) }
            .getOrDefault(shelfSummaries)
        loadShelfCounts()
    }

    // Refresh the pages the user actually loaded, capped. A page-count change
    // or filter change in flight is handled by the generation guard.
    suspend fun refreshPages() {
        // A retry after a failed first load must also cover a pending restore.
        val target = maxOf(
            pager.pagesLoaded,
            restorePageCount(LibraryScrollMemory.index, columns),
        ).coerceIn(1, MaxReloadPages)
        pager = pager.beginFirst()
        val generation = pager.generation
        loadPages(generation, target, currentFilters())
    }

    // Meta reads are independent of paging. A live restore (refreshKey) also
    // refreshes the pages already on screen instead of only page one.
    var revisionHandled by remember { mutableStateOf(false) }
    LaunchedEffect(provider, refreshKey) {
        val refresh = revisionHandled
        val targetPages = if (refresh) pager.pagesLoaded.coerceIn(1, MaxReloadPages) else 0
        if (!refresh) metaLoaded = false
        shelves = runCatching { provider.shelves() }
            .onFailure { EiLog.w("library", "Shelf load failed", it) }
            .getOrDefault(emptyList())
        lastRead = runCatching { provider.lastRead() }
            .onFailure { EiLog.w("library", "Resume load failed", it) }
            .getOrNull()
        facets = runCatching { provider.libraryFacets() }
            .onFailure { EiLog.w("library", "Facet load failed", it) }
            .onSuccess { facetsLoaded = true }
            .getOrDefault(LibraryFacets(emptyList(), emptyList()))
        shelfSummaries = runCatching { provider.shelfSummaries() }
            .onFailure { EiLog.w("library", "Shelf summary load failed", it) }
            .getOrDefault(emptyList())
        metaLoaded = true
        revisionHandled = true
        if (targetPages > 0) {
            pager = pager.beginFirst()
            val generation = pager.generation
            loadPages(generation, targetPages, filters)
        }
    }

    // If a shelf was deleted externally or restored, prune deleted IDs from the active selection.
    LaunchedEffect(shelves) {
        if (shelves.isNotEmpty() && selShelves.isNotEmpty()) {
            val known = shelves.map { it.id }.toSet()
            val pruned = selShelves.intersect(known)
            if (pruned != selShelves) selShelves = pruned
        }
    }

    // A saved genre key or source id can outlive what it filtered (books
    // deleted, plugin removed, backup restored): the chip leaves the sheet
    // while the filter keeps binding, so the list is empty with nothing
    // visible to undo. Only a real facet answer prunes.
    LaunchedEffect(facetsLoaded, facets) {
        if (!facetsLoaded) return@LaunchedEffect
        val genreKeys = facets.genres.mapTo(HashSet()) { it.key }
        val prunedGenres = pruneMissing(genres, genreKeys)
        if (prunedGenres != genres) {
            EiLog.event("library", "prune-genres", "before" to genres.size, "after" to prunedGenres.size)
            genres = prunedGenres
        }
        val sourceIds = facets.sources.toHashSet()
        val prunedSources = pruneMissing(selSources, sourceIds)
        if (prunedSources != selSources) {
            EiLog.event("library", "prune-sources", "before" to selSources.size, "after" to prunedSources.size)
            selSources = prunedSources
        }
    }

    // Filter state is user-visible config, not content: safe to log as counts.
    LaunchedEffect(selShelves, selSources, type, genres, smartShelf, sort, sortDir) {
        EiLog.event(
            "library",
            "filters",
            "shelves" to selShelves.size,
            "sources" to selSources.size,
            "type" to (type?.name ?: "all"),
            "genres" to genres.size,
            "smart" to (smartShelf?.name ?: "none"),
            "sort" to sort.name,
            "dir" to sortDir.name,
        )
    }

    // The shelf pick is not a key: the other tabs keep their counts. A live
    // restore (refreshKey) changes the rows behind them without a filter change;
    // the search term is a facet of its own, so it reloads the counts too.
    LaunchedEffect(
        provider, selSources, type, genres, smartShelf, refreshKey, appliedQuery, metaLoaded, facets,
    ) {
        // Facets must be there before a genre key expands back to spellings:
        // a pass without them counts the raw key and reports "All 0" while the
        // list itself is full. metaLoaded is set after facets, never before;
        // facets stays a key so a restore that swaps them recounts.
        if (!metaLoaded) return@LaunchedEffect
        loadShelfCounts()
    }

    val sources = facets.sources
    val allGenres = facets.genres
    // The 300 ms debounce is still a real pending state, not an empty result.
    val searchPending = query.trim() != appliedQuery
    // Search is bm25 relevance; global sort is intentionally not applied while
    // a query is active, so its controls must not look live.
    val sortEnabled = sortAppliesToQuery(query)

    // Search is debounced, then the pager reloads from offset zero for the
    // current term; filters/sort change under it stay SQL-side.
    LaunchedEffect(provider, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            appliedQuery = ""
        } else {
            delay(EiSearchDebounceMillis)
            appliedQuery = trimmed
        }
        EiLog.event("library", "search", "queryLen" to trimmed.length)
    }

    LaunchedEffect(
        provider,
        selShelves,
        selSources,
        type,
        genres,
        smartShelf,
        sort,
        sortDir,
        appliedQuery,
        // Facets are NOT a key: they are assigned before metaLoaded flips, so
        // the first pass already has them, while a later facet change (after a
        // bulk action) must not collapse the pages the user already loaded.
        metaLoaded,
    ) {
        // Shelves are empty until meta lands, so a cold start cannot tell a
        // restored-but-deleted shelf from a real one. Wait for meta; the
        // skeleton covers this frame.
        if (!metaLoaded) return@LaunchedEffect
        // A restored shelf selection can name a shelf that no longer exists. The
        // prune effect below clears it and re-runs this one, so skip the stale
        // query instead of firing it and flashing an empty result.
        if (shelves.isNotEmpty() && selShelves.any { id -> shelves.none { it.id == id } }) {
            EiLog.event("library", "filters-wait-prune", "shelves" to selShelves.size)
            return@LaunchedEffect
        }
        // New filter/shelf/query = new list: start it at the top. The very
        // first pass is a restored screen, so it keeps its saved position.
        val firstPass = !scrollResetPrimed
        if (firstPass) {
            scrollResetPrimed = true
        } else {
            // A new filter/shelf/query owns a fresh list: a pending restore
            // from the previous one must not jump back into it.
            scrollRestoreDone = true
            LibraryScrollMemory.clear()
            listState.scrollToItem(0)
        }
        pager = pager.beginFirst()
        val generation = pager.generation
        // A restored row needs the pages under it back: the pager is keyset, so
        // the same page count is re-read, capped like a post-mutation refresh.
        val targetPages = if (firstPass) {
            restorePageCount(LibraryScrollMemory.index, columns)
        } else {
            1
        }
        loadPages(generation, targetPages, filters)
    }

    // FULL-mode titles: one batch per identical config, warmed before a card
    // leaves the original title. The state map is shared with the book page;
    // the resume block reads the same live map with the provider value as the
    // fallback (it can paint before the pager has rows).
    val titleItems = remember(pager.books, lastRead) {
        (pager.books + listOfNotNull(lastRead)).map { TitleItem(it.bookKey, it.title) }
    }
    val titles = rememberTranslatedTitles(
        controller = readerGraph.metadataTranslations,
        items = titleItems,
        surface = TitleSurface.Library,
    )
    // Pages are already deduped by the pager; the overlay is page-local.
    val fixCover: (LibraryBook) -> LibraryBook = { book ->
        coverFixes[book.bookKey]?.let { book.copy(coverUrl = it) } ?: book
    }
    val shown = remember(pager.books, titles) {
        pager.books.map { book ->
            titles[book.bookKey]?.let { book.copy(translatedTitle = it) } ?: book
        }
    }
    // One shot per visit: scroll back to the row the user left. Keyed on the
    // pager so a deep index waits for the pages re-read above instead of
    // clamping to the bottom of the first page.
    LaunchedEffect(pager.pagesLoaded, pager.hasMore, shown.size) {
        if (scrollRestoreDone) return@LaunchedEffect
        val savedIndex = LibraryScrollMemory.index
        if (savedIndex == null) {
            scrollRestoreDone = true
            return@LaunchedEffect
        }
        if (!scrollRestoreReady(savedIndex, shown.size, pager.pagesLoaded, pager.hasMore, columns)) {
            return@LaunchedEffect
        }
        // Claim the attempt before suspending: a key change must not queue a
        // second scroll, while a cancelled wait keeps the saved row for the
        // next visit.
        scrollRestoreDone = true
        val savedOffset = LibraryScrollMemory.offset
        // Scrolling by index needs that many items laid out: the skeleton and
        // the previous page both report items, but neither is where we go. A
        // library that shrank with nothing more to load scrolls to its end.
        val total = snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { it > savedIndex || (it > 0 && !pager.hasMore) }
        EiLog.event(
            "library",
            "scroll-restore",
            "index" to savedIndex,
            "pages" to pager.pagesLoaded,
            "items" to total,
        )
        listState.scrollToItem(savedIndex.coerceIn(0, total - 1), savedOffset)
        LibraryScrollMemory.clear()
    }
    // Near-end prefetch: one page ahead of the last visible row.
    LaunchedEffect(
        listState,
        pager.hasMore,
        pager.loadingFirst,
        pager.loadingMore,
        pager.moreError,
        shown.size,
    ) {
        if (!pager.hasMore || pager.loadMoreBlocked) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (shouldLoadMore(last, total, pager.hasMore, pager.loadMoreBlocked)) {
                    requestMore()
                }
            }
    }

    fun toggleSelection(bookKey: String) {
        selection = reduceLibrarySelection(
            selection,
            LibrarySelectionAction.Toggle(bookKey),
        )
    }

    fun openOrToggle(bookKey: String) {
        if (selection.active) {
            toggleSelection(bookKey)
        } else {
            onBookOpen(bookKey)
        }
    }

    fun longPressSelection(bookKey: String) {
        val next = reduceLibrarySelection(
            selection,
            LibrarySelectionAction.LongPress(bookKey, shown.map { it.bookKey }),
        )
        logRangeSelect("library", selection.count, next.count)
        selection = next
    }

    // Outside selection mode a long-press opens the per-book action menu;
    // inside it, long-press keeps its range-select meaning.
    fun onLongPressBook(book: LibraryBook) {
        if (selection.active) {
            longPressSelection(book.bookKey)
        } else {
            actionBook = book
        }
    }

    fun bulkMessage(action: BulkAction, result: BulkActionResult): String {
        val done = result.succeeded.size
        val failed = result.failed.size
        if (done == 0) return resources.getString(R.string.lib_bulk_none_fmt, failed)
        val doneText = when (action) {
            BulkAction.Delete -> resources.getQuantityString(
                R.plurals.plural_bulk_deleted,
                done,
                done,
            )
            BulkAction.Move -> resources.getQuantityString(R.plurals.plural_bulk_moved, done, done)
            BulkAction.Read -> resources.getQuantityString(R.plurals.plural_bulk_read, done, done)
            BulkAction.Unread -> resources.getQuantityString(
                R.plurals.plural_bulk_unread,
                done,
                done,
            )
        }
        return if (failed == 0) {
            doneText
        } else {
            resources.getString(R.string.lib_bulk_partial_fmt, doneText, failed)
        }
    }

    // Single-book actions reuse the bulk provider contract with one key.
    fun runOnBook(
        book: LibraryBook,
        action: BulkAction,
        block: suspend (Set<String>) -> BulkActionResult,
    ) {
        if (bulkBusy) return
        val keys = setOf(book.bookKey)
        bulkBusy = true
        ioScope.launch {
            EiLog.event("library", "book-action", "action" to action.name)
            val result = try {
                block(keys)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("library", "Book action $action failed", e)
                BulkActionResult(emptySet(), keys)
            }
            if (action == BulkAction.Delete && result.succeeded.isNotEmpty()) {
                onLibraryChanged()
            }
            reloadMeta()
            refreshPages()
            bulkBusy = false
            android.widget.Toast.makeText(
                context,
                bulkMessage(action, result),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun refreshBookCover(book: LibraryBook) {
        ioScope.launch {
            val fresh = provider.refreshCover(book.bookKey).getOrNull()
            if (fresh != null) coverFixes[book.bookKey] = fresh
            android.widget.Toast.makeText(
                context,
                if (fresh != null) R.string.book_cover_updated else R.string.book_cover_failed,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun runBulk(
        action: BulkAction,
        block: suspend (Set<String>) -> BulkActionResult,
    ) {
        if (bulkBusy || selection.isEmpty) return
        val urls = selection.selected
        // Flip immediately, before the coroutine starts: a second tap on the
        // same frame sees the pending flag and does nothing.
        bulkBusy = true
        ioScope.launch {
            EiLog.event("library", "bulk-start", "action" to action.name, "books" to urls.size)
            val result = try {
                block(urls)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("library", "Bulk $action failed", e)
                BulkActionResult(emptySet(), urls)
            }
            EiLog.event(
                "library",
                "bulk-result",
                "action" to action.name,
                "ok" to result.succeeded.size,
                "failed" to result.failed.size,
            )
            if (action == BulkAction.Delete && result.succeeded.isNotEmpty()) {
                onLibraryChanged()
            }
            // Refresh metadata and the pages already on screen with the
            // filters active at completion time.
            reloadMeta()
            refreshPages()
            selection = if (result.failed.isEmpty()) {
                LibrarySelection()
            } else {
                LibrarySelection(active = true, selected = result.failed)
            }
            bulkBusy = false
            android.widget.Toast.makeText(
                context,
                bulkMessage(action, result),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val gridRows = remember(shown, columns) { shown.chunked(columns) }
    // Scaffold's bottom inset ends at the docked bar; keep an 8dp gap above it
    // for the floating selection bar.
    val selectionBarBottom = contentPadding.calculateBottomPadding() -
        TabBarDecoration + EiSpace.S
    // Measured, never a constant: the bar grows with the font scale, and the
    // grid must still scroll its last row clear of it.
    var selectionBarHeightPx by remember { mutableStateOf(0) }
    val selectionBarInset = if (selection.active) {
        selectionBarBottom + with(LocalDensity.current) { selectionBarHeightPx.toDp() } +
            EiSpace.S
    } else {
        contentPadding.calculateBottomPadding() + EiSpace.Xl
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = EiSize.ScreenPad,
                end = EiSize.ScreenPad,
                // Search bar's 48dp touch box centers the 40dp plate, adding
                // 4dp above it: Xs here lands the visible gap at S like the
                // other main tabs.
                top = contentPadding.calculateTopPadding() + EiSpace.Xs,
                bottom = selectionBarInset,
            ),
        ) {
            item {
                // The exact Finder / Global Search field (one shared component):
                // 40dp, filled, clear button. The filter button stays its own
                // sibling control.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                ) {
                    val focusManager = LocalFocusManager.current
                    EiSearchBar(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.lib_search_hint),
                        onClear = { query = "" },
                        onSearch = { focusManager.clearFocus() },
                        modifier = Modifier.weight(1f),
                    )
                    EiRoundIconButton(
                        icon = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.lib_cd_filters),
                        onClick = { filterOpen = true },
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(EiSpace.Xxs))
            }
            item {
                ShelfTabsRow(
                    shelves = shelves,
                    selectedIds = selShelves,
                    counts = shelfCounts,
                    countsLoaded = shelfCountsLoaded,
                    // Counts ignore the shelf pick, so All keeps one number
                    // while tabs switch; zero stays a number once loaded.
                    allCount = if (shelfCountsLoaded) shelfCounts.values.sum() else null,
                    onToggle = { id ->
                        selShelves = if (id in selShelves) selShelves - id else selShelves + id
                    },
                    onSelectAll = { selShelves = emptySet() },
                    onManage = { shelfManagerOpen = true },
                    onTabLongPress = { shelfManagerOpen = true },
                    modifier = Modifier,
                )
            }

            item {
                SmartShelfChips(
                    selected = smartShelf,
                    onToggle = { shelf ->
                        smartShelf = if (smartShelf == shelf) null else shelf
                    },
                )
            }

            item {
                // A tight gap below the shelf plate: chip rows already carry
                // their own touch-target padding around the visual chip faces.
                // Import rides this line as an icon: the words cost a row and
                // the rail still scrolls on its own.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                    modifier = Modifier.padding(top = EiSpace.Xxs, bottom = EiSpace.Xxs),
                ) {
                    MiniFilters(
                        sources = selSources,
                        genres = genres,
                        layout = layout,
                        sort = sort,
                        sortDir = sortDir,
                        sortEnabled = sortEnabled,
                        savedCount = savedSearches.size,
                        onSource = { sourceSheetOpen = true },
                        onGenres = { genresSheetOpen = true },
                        onLayout = {
                            AppSettings.listLayout =
                                if (layout == LayoutMode.Grid) "list" else "grid"
                        },
                        onSort = { sortSheetOpen = true },
                        onSaved = { savedSearchesOpen = true },
                        modifier = Modifier.weight(1f),
                    )
                    EiIconButton(
                        icon = Icons.Filled.UploadFile,
                        contentDescription = stringResource(R.string.lib_cd_import),
                        onClick = { importOpen = true },
                        style = EiIconButtonStyle.Bare,
                        compact = true,
                        tint = eiPhotoInk(EiPhotoZone.Top),
                    )
                }
            }

            if (
                shown.isEmpty() &&
                !pager.firstError &&
                (searchPending || !metaLoaded || pager.pagesLoaded == 0)
            ) {
                // Skeleton in the final slots: same resume bar (while that card
                // is on) + cover grid geometry, so first paint never jumps.
                item {
                    LibrarySkeleton(
                        columns = columns,
                        showResume = AppSettings.libraryShowContinue,
                    )
                }
            } else if (pager.firstError && shown.isEmpty()) {
                item(key = "library-first-error") {
                    LibraryPageError(
                        message = stringResource(R.string.lib_page_error),
                        onRetry = { requestFirstPage() },
                    )
                }
            } else {
                if (lastRead != null &&
                    AppSettings.libraryShowContinue &&
                    (selShelves.isEmpty() || "reading" in selShelves)
                ) {
                    item {
                        lastRead?.let { book ->
                            val shown = fixCover(book)
                            val total = shown.totalChapters.coerceAtLeast(0)
                            val read = shown.readChapters.coerceIn(0, total)
                            val fraction = if (total > 0) read.toFloat() / total else 0f
                            val title = titles[book.bookKey] ?: shown.translatedTitle ?: shown.title
                            Box(modifier = Modifier.padding(top = EiSpace.Xxs)) {
                                EiContinueCard(
                                    title = title,
                                    meta = if (shown.progressChapter > 0) {
                                        stringResource(
                                            R.string.lib_resume_meta_chapter_fmt,
                                            read,
                                            total,
                                            shown.progressChapter,
                                            shown.sourceLabel,
                                            shown.lastReadLabel,
                                        )
                                    } else {
                                        stringResource(
                                            R.string.lib_resume_meta_fmt,
                                            read,
                                            total,
                                            shown.sourceLabel,
                                            shown.lastReadLabel,
                                        )
                                    },
                                    progressFraction = fraction,
                                    progressLabel = stringResource(
                                        R.string.lib_resume_complete_fmt,
                                        (fraction * 100).roundToInt(),
                                    ),
                                    onClick = { onBookOpen(book.bookKey) },
                                    cover = {
                                        BookCover(
                                            title = title,
                                            coverUrl = shown.coverUrl,
                                            hasUpdateDot = shown.hasUpdate,
                                            modifier = Modifier.fillMaxSize(),
                                            corner = EiRadius.Cover,
                                            onRetry = {
                                                provider.refreshCover(book.bookKey).getOrNull()?.also { fresh ->
                                                    coverFixes[book.bookKey] = fresh
                                                }
                                            },
                                            reloadKey = pager.generation,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // Stale-while-revalidate: the previous page stays visible and a
                // slim spinner says the next page/query is still running.
                if (pager.refreshing || (searchPending && shown.isNotEmpty())) {
                    item(key = "library-page-progress") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = EiSpace.S),
                        ) {
                            EiSpinner(
                                strokeWidth = 2.dp,
                                color = LocalEiExtraColors.current.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(EiSpace.S))
                            Text(
                                text = stringResource(
                                    if (appliedQuery.isBlank()) {
                                        R.string.loading_value
                                    } else {
                                        R.string.loading_searching
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                            )
                        }
                    }
                }
                if (pager.firstError && shown.isNotEmpty()) {
                    item(key = "library-refresh-error") {
                        LibraryPageError(
                            message = stringResource(R.string.lib_page_error),
                            onRetry = { requestFirstPage() },
                        )
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        EiEmptyState(
                            title = stringResource(R.string.lib_empty_title),
                            description = stringResource(R.string.lib_empty_hint),
                            actionLabel = stringResource(R.string.import_title),
                            onAction = { importOpen = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = EiSpace.M),
                        )
                    }
                } else if (layout == LayoutMode.Grid && cardStyle != CardStyle.Horizontal) {
                    gridRows.forEach { row ->
                        item(key = libraryRowKey(row.first().bookKey)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = EiSpace.CardGap),
                                // Minimal approved gutter: 4dp on both axes;
                                // the cover frame adds the visual separation.
                                horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
                            ) {
                                row.forEach { book ->
                                    LibraryCard(
                                        book = fixCover(book),
                                        style = cardStyle,
                                        selected = selection.isSelected(book.bookKey),
                                        selectionMode = selection.active,
                                        // Tap opens normally; in selection mode it toggles.
                                        onOpen = { openOrToggle(book.bookKey) },
                                        onLongPress = { onLongPressBook(book) },
                                        onRetry = {
                                            provider.refreshCover(book.bookKey).getOrNull()?.also { fresh ->
                                                coverFixes[book.bookKey] = fresh
                                            }
                                        },
                                        reloadKey = pager.generation,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(columns - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    // Horizontal C cards: full-width rows in grid, and the List
                    // layout always (C is the file's horizontal variant).
                    items(shown, key = { libraryListKey(it.bookKey) }) { book ->
                        LibraryCard(
                            book = fixCover(book),
                            style = CardStyle.Horizontal,
                            selected = selection.isSelected(book.bookKey),
                            selectionMode = selection.active,
                            onOpen = { openOrToggle(book.bookKey) },
                            onLongPress = { onLongPressBook(book) },
                            onRetry = {
                                provider.refreshCover(book.bookKey).getOrNull()?.also { fresh ->
                                    coverFixes[book.bookKey] = fresh
                                }
                            },
                            reloadKey = pager.generation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = EiSpace.CardGap),
                        )
                    }
                }
                if (showsLoadMoreFooter(pager.hasMore, pager.loadingMore, pager.moreError)) {
                    item(key = "library-pager-footer") {
                        LibraryPagerFooter(
                            loading = pager.loadingMore,
                            error = pager.moreError,
                            onRetry = { retryMore() },
                        )
                    }
                }
            }
        }

        if (selection.active) {
            // Overlay, not a sticky header: pinned at y=0 it sat behind the
            // app bar and no scroll position ever showed it. Bottom float, so
            // it matches the chapter-list bar; the plate keeps grid rows from
            // bleeding through.
            LibrarySelectionBar(
                selectedCount = selection.count,
                // SQL total when known; search has no count query.
                visibleCount = pager.total ?: shown.size,
                busy = bulkBusy || selectAllBusy,
                onClose = { selection = LibrarySelection() },
                onSelectAll = {
                    if (!selectAllBusy) {
                        selectAllBusy = true
                        val requestQuery = appliedQuery
                        val requestFilters = filters
                        ioScope.launch {
                            var failed = false
                            val keys = try {
                                val sources = try {
                                    provider.matchingLibrarySources(requestQuery, requestFilters)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    EiLog.w("library", "Select-all sources failed", e)
                                    failed = true
                                    emptyMap()
                                }
                                if (failed) {
                                    emptySet()
                                } else if (sources.isNotEmpty()) {
                                    sources.flatMap { (url, installs) ->
                                        if (installs.isEmpty()) {
                                            listOf(url)
                                        } else {
                                            installs.map { libraryBookKey(it, url) }
                                        }
                                    }.toSet()
                                } else {
                                    try {
                                        val urls = provider
                                            .matchingLibraryUrls(requestQuery, requestFilters)
                                            .toSet()
                                        shown.filter { it.bookUrl in urls }
                                            .map { it.bookKey }
                                            .toSet()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        EiLog.w("library", "Select-all failed", e)
                                        failed = true
                                        emptySet()
                                    }
                                }
                            } finally {
                                selectAllBusy = false
                            }
                            if (failed) {
                                android.widget.Toast.makeText(
                                    context,
                                    R.string.lib_select_all_failed,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else if (selection.active &&
                                appliedQuery == requestQuery &&
                                filters == requestFilters
                            ) {
                                selection = reduceLibrarySelection(
                                    selection,
                                    LibrarySelectionAction.SelectAll(keys),
                                )
                            }
                        }
                    }
                },
                onClear = {
                    selection = reduceLibrarySelection(selection, LibrarySelectionAction.Clear)
                },
                onMove = { bulkMoveOpen = true },
                onMarkRead = {
                    runBulk(BulkAction.Read) { provider.markBooksRead(it, read = true) }
                },
                onMarkUnread = {
                    runBulk(BulkAction.Unread) { provider.markBooksRead(it, read = false) }
                },
                onDelete = { bulkDeleteOpen = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = EiSize.ScreenPad,
                        end = EiSize.ScreenPad,
                        bottom = selectionBarBottom,
                    )
                    .onSizeChanged { selectionBarHeightPx = it.height },
            )
        }

        AnimatedVisibility(
            visible = showScrollToTop && !selection.active,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.9f, animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = EiSize.ScreenPad,
                    // Float above the shell's nav plate, not under it.
                    bottom = contentPadding.calculateBottomPadding() + EiSpace.L,
                ),
        ) {
            ScrollToTopButton(
                onClick = {
                    // Walking the pager one item at a time composes every
                    // intermediate page (covers + a fetch per page), which
                    // stutters and fires a burst of loads. Jump when the
                    // distance is long, animate only the last screenful.
                    val from = listState.firstVisibleItemIndex
                    val visible = scrollingItemCount(
                        visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index },
                        firstVisibleItemIndex = from,
                    )
                    val animated = shouldAnimateScrollToTop(from, visible)
                    EiLog.d("library", "scroll-to-top from=$from visible=$visible animated=$animated")
                    ioScope.launch {
                        if (animated) {
                            listState.animateScrollToItem(0)
                        } else {
                            listState.scrollToItem(0)
                        }
                    }
                },
            )
        }
    }

    if (savedSearchesOpen) {
        SavedSearchesSheet(
            saved = savedSearches,
            onClose = { savedSearchesOpen = false },
            onApply = { saved ->
                query = saved.query
                appliedQuery = saved.query.trim()
                selShelves = saved.shelves
                selSources = saved.sources
                type = saved.type
                genres = saved.genres
                smartShelf = saved.smartShelf
                AppSettings.librarySort = saved.sort
                AppSettings.librarySortDir = saved.sortDir
                savedSearchesOpen = false
            },
            onSaveCurrent = {
                val trimmedQuery = query.trim()
                val label = when {
                    trimmedQuery.isNotEmpty() -> trimmedQuery
                    smartShelf != null -> resources.getString(smartShelf!!.labelRes())
                    selShelves.isNotEmpty() -> shelves
                        .filter { it.id in selShelves }
                        .joinToString(", ") { it.label }
                        .ifBlank { resources.getString(R.string.lib_saved_default) }
                    else -> resources.getString(R.string.lib_saved_default)
                }
                val entry = LibrarySavedSearch.of(
                    query = trimmedQuery,
                    shelves = selShelves,
                    sources = selSources,
                    type = type,
                    genres = genres,
                    smartShelf = smartShelf,
                    sort = sort,
                    sortDir = sortDir,
                    label = label,
                )
                savedSearches = savedSearches.filterNot { it.id == entry.id } + entry
            },
            onDelete = { saved ->
                savedSearches = savedSearches.filterNot { it.id == saved.id }
            },
        )
    }
    if (filterOpen) {
        FilterSheet(
            sort = sort,
            sortDir = sortDir,
            sortEnabled = sortEnabled,
            selSources = selSources,
            sources = sources,
            genres = genres,
            allGenres = allGenres,
            type = type,
            layout = layout,
            columns = AppSettings.gridColumns.coerceIn(2, 6),
            cardStyle = cardStyle,
            sourceLabel = provider::sourceLabel,
            onClose = { filterOpen = false },
            onSort = { newSort, newDir ->
                AppSettings.librarySort = newSort
                AppSettings.librarySortDir = newDir
            },
            onSources = { selSources = it },
            onGenres = { genres = it },
            onType = { type = it },
            onLayout = { newLayout ->
                AppSettings.listLayout =
                    if (newLayout == LayoutMode.Grid) "grid" else "list"
            },
            onColumns = { AppSettings.gridColumns = it.coerceIn(2, 6) },
            onCardStyle = { AppSettings.cardStyle = it },
        )
    }
    if (sourceSheetOpen) {
        AppBottomSheet(
            title = stringResource(R.string.lib_source_title),
            description = stringResource(R.string.lib_source_desc),
            onClose = { sourceSheetOpen = false },
            headerAction = {
                SheetHeaderAction(
                    label = stringResource(R.string.lib_filter_reset),
                    enabled = selSources.isNotEmpty(),
                    onClick = { selSources = emptySet() },
                )
            },
        ) {
            SheetSection(title = stringResource(R.string.lib_source_title), collapsible = false) {
                SourcesOptions(
                    selected = selSources,
                    all = sources,
                    onToggle = {
                        selSources = if (it in selSources) selSources - it else selSources + it
                    },
                    onClearAll = { selSources = emptySet() },
                    sourceLabel = provider::sourceLabel,
                )
            }
        }
    }
    if (genresSheetOpen) {
        AppBottomSheet(
            title = stringResource(R.string.lib_genres_title),
            description = stringResource(R.string.lib_genres_desc),
            onClose = { genresSheetOpen = false },
            headerAction = {
                SheetHeaderAction(
                    label = stringResource(R.string.lib_filter_reset),
                    enabled = genres.isNotEmpty(),
                    onClick = { genres = emptySet() },
                )
            },
        ) {
            SheetSection(title = stringResource(R.string.lib_genres_title), collapsible = false) {
                GenresOptions(
                    selected = genres,
                    all = allGenres,
                    onToggle = {
                        genres = if (it in genres) genres - it else genres + it
                    },
                    onClearAll = { genres = emptySet() },
                )
            }
        }
    }
    if (sortSheetOpen && sortEnabled) {
        AppBottomSheet(
            title = stringResource(R.string.lib_sort_title),
            description = stringResource(R.string.lib_sort_desc),
            onClose = { sortSheetOpen = false },
            headerAction = {
                SheetHeaderAction(
                    label = stringResource(R.string.lib_filter_reset),
                    enabled = sort != LibrarySort.LastRead || sortDir != SortDirection.Desc,
                    onClick = {
                        AppSettings.librarySort = LibrarySort.LastRead
                        AppSettings.librarySortDir = SortDirection.Desc
                    },
                )
            },
        ) {
            SheetSection(title = stringResource(R.string.lib_section_sort), collapsible = false) {
                SortOptions(sort = sort, sortDir = sortDir) { option ->
                    if (option == sort) {
                        AppSettings.librarySortDir = sortDir.flip()
                    } else {
                        AppSettings.librarySort = option
                        AppSettings.librarySortDir = option.defaultDirection()
                    }
                }
            }
        }
    }
    fun performImport(
        files: List<dev.eireader.app.features.library.data.PickedImportFile>,
        onDone: () -> Unit,
    ) {
        if (files.isEmpty() || importing) return
        importing = true
        importProgress = ImportProgress(done = 0, total = files.size)
        EiLog.event("library", "import-start", "files" to files.size)
        val wasReading = selShelves.isEmpty() || "reading" in selShelves
        ioScope.launch {
            try {
                val summary = try {
                    provider.importFiles(files) { done, total ->
                        ioScope.launch {
                            if (importing) importProgress = ImportProgress(done, total)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    EiLog.w("library", "Import failed", e)
                    null
                }
                if (summary == null) {
                    EiLog.event("library", "import-result", "ok" to false)
                    android.widget.Toast.makeText(
                        context,
                        resources.getString(R.string.toast_import_failed),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    EiLog.event(
                        "library",
                        "import-result",
                        "ok" to true,
                        "imported" to summary.imported,
                        "duplicates" to summary.duplicates,
                        "failures" to summary.failures,
                    )
                    lastRead = provider.lastRead()
                    // New books land on Reading; make sure they are visible.
                    if (selShelves.isNotEmpty() && "reading" !in selShelves) {
                        selShelves = selShelves + "reading"
                    }
                    reloadMeta()
                    // A shelf change already starts its own page load.
                    if (wasReading) refreshPages()
                    val count = summary.accepted
                    val reason = summary.failureToReport
                    val message = if (reason != null) {
                        importFailureText(resources, reason)
                    } else if (count > 0 && summary.failures > 0) {
                        mixedImportText(resources, count, summary.failures)
                    } else if (count > 0) {
                        if (count == 1) {
                            resources.getString(R.string.toast_imported_one)
                        } else {
                            resources.getQuantityString(R.plurals.plural_local_books, count, count)
                        }
                    } else {
                        resources.getString(R.string.toast_import_failed)
                    }
                    android.widget.Toast.makeText(
                        context,
                        message,
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            } finally {
                importing = false
                importProgress = null
                // Close only after the import + reload finish: the sheet
                // owns the blocking progress state.
                onDone()
            }
        }
    }

    // Folder picker returns a tree grant; scan it before copying anything so
    // the user can pick files and files already in the library are skipped.
    fun scanImportFolder(treeUri: String) {
        if (folderScanning || importing) return
        folderScanning = true
        EiLog.event("library", "folder-scan-start")
        ioScope.launch {
            val files = try {
                provider.scanFolder(treeUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("library", "Folder scan failed", e)
                null
            } finally {
                folderScanning = false
            }
            when {
                files == null -> android.widget.Toast.makeText(
                    context,
                    resources.getString(R.string.toast_import_failed),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                files.isEmpty() -> android.widget.Toast.makeText(
                    context,
                    resources.getString(R.string.import_folder_empty),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                else -> {
                    importOpen = false
                    folderScan = files
                }
            }
        }
    }

    if (importOpen) {
        ImportSheet(
            busy = importing,
            progress = importProgress,
            folderBusy = folderScanning,
            onClose = { if (!importing && !folderScanning) importOpen = false },
            onImport = { file -> performImport(listOf(file)) { importOpen = false } },
            onImportUris = { files -> performImport(files) { importOpen = false } },
            onFolderPicked = { uri -> scanImportFolder(uri) },
        )
    }
    val scannedFolder = folderScan
    if (scannedFolder != null) {
        FolderImportSheet(
            files = scannedFolder,
            busy = importing,
            progress = importProgress,
            onClose = { if (!importing) folderScan = null },
            onImport = { files ->
                performImport(
                    files.map {
                        dev.eireader.app.features.library.data.PickedImportFile(
                            uri = it.uri,
                            fileName = it.fileName,
                            format = it.format,
                        )
                    },
                ) { folderScan = null }
            },
        )
    }
    if (shelfManagerOpen) {
        ShelfManagerSheet(
            shelves = shelves,
            summaries = shelfSummaries,
            onClose = { shelfManagerOpen = false },
            onCreateShelf = { label, skip ->
                val base = label.trim().lowercase().replace(Regex("\\s+"), "-")
                var id = base
                var n = 2
                while (shelves.any { it.id == id }) {
                    id = "$base-$n"
                    n++
                }
                val shelf = Shelf(id = id, label = label.trim(), excludeFromUpdates = skip)
                shelves = shelves + shelf
                selShelves = setOf(shelf.id)
                EiLog.event("library", "shelf", "action" to "create", "shelf" to id)
                ioScope.launch {
                    provider.saveShelf(shelf)
                    reloadMeta()
                }
            },
            onRenameShelf = { shelf, label, skip ->
                val updated = shelf.copy(label = label.trim(), excludeFromUpdates = skip)
                shelves = shelves.map { if (it.id == shelf.id) updated else it }
                EiLog.event("library", "shelf", "action" to "rename", "shelf" to shelf.id)
                ioScope.launch {
                    provider.saveShelf(updated)
                    reloadMeta()
                }
            },
            onDeleteShelf = { shelf ->
                val wasCurrent = shelf.id in selShelves
                shelves = shelves - shelf
                if (wasCurrent) selShelves = selShelves - shelf.id
                EiLog.event("library", "shelf", "action" to "delete", "shelf" to shelf.id)
                ioScope.launch {
                    provider.deleteShelf(shelf.id)
                    reloadMeta()
                    if (!wasCurrent) refreshPages()
                }
            },
            onMoveShelf = { shelf, dir ->
                val head = shelves.filter { it.isSystemShelf() }
                val tail = shelves.filterNot { it.isSystemShelf() }.toMutableList()
                val from = tail.indexOf(shelf)
                val to = from + dir
                if (from >= 0 && to in tail.indices) {
                    tail.add(to, tail.removeAt(from))
                    val reordered = head + tail
                    shelves = reordered
                    ioScope.launch {
                        provider.reorderShelves(reordered)
                        reloadMeta()
                    }
                }
            },
        )
    }
    if (bulkDeleteOpen) {
        BulkDeleteSheet(
            selectedCount = selection.count,
            onClose = { bulkDeleteOpen = false },
            onConfirm = {
                bulkDeleteOpen = false
                runBulk(BulkAction.Delete) { urls ->
                    provider.deleteBooks(urls)
                }
            },
        )
    }
    if (bulkMoveOpen) {
        BulkMoveShelfSheet(
            shelves = shelves,
            selectedCount = selection.count,
            onClose = { bulkMoveOpen = false },
            onPick = { target ->
                bulkMoveOpen = false
                runBulk(BulkAction.Move) { provider.moveBooks(it, target) }
            },
        )
    }
    actionBook?.let { book ->
        val finished = book.isFinished
        LibraryBookActionsSheet(
            title = book.translatedTitle?.takeIf { it.isNotBlank() } ?: book.title,
            description = listOf(book.author, book.sourceLabel)
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            finished = finished,
            onClose = { actionBook = null },
            onContinue = if (book.progressChapter > 0 || book.readChapters > 0) {
                {
                    actionBook = null
                    onBookContinue(book.bookKey, book.progressChapter)
                }
            } else {
                null
            },
            onToggleRead = {
                actionBook = null
                runOnBook(book, if (finished) BulkAction.Unread else BulkAction.Read) {
                    provider.markBooksRead(it, read = !finished)
                }
            },
            onMove = {
                actionBook = null
                actionMoveBook = book
            },
            onRefreshCover = {
                actionBook = null
                refreshBookCover(book)
            },
            updatesMuted = book.bookKey in AppSettings.libraryMutedBooks,
            onToggleUpdatesMute = {
                actionBook = null
                if (book.bookKey in AppSettings.libraryMutedBooks) {
                    AppSettings.libraryMutedBooks.remove(book.bookKey)
                } else {
                    AppSettings.libraryMutedBooks.add(book.bookKey)
                }
            },
            onSelect = {
                actionBook = null
                selection = reduceLibrarySelection(
                    selection,
                    LibrarySelectionAction.LongPress(book.bookKey, shown.map { it.bookKey }),
                )
            },
            onDelete = {
                actionBook = null
                actionDeleteBook = book
            },
        )
    }
    actionMoveBook?.let { book ->
        BulkMoveShelfSheet(
            shelves = shelves,
            selectedCount = 1,
            onClose = { actionMoveBook = null },
            onPick = { target ->
                actionMoveBook = null
                runOnBook(book, BulkAction.Move) { provider.moveBooks(it, target) }
            },
        )
    }
    actionDeleteBook?.let { book ->
        BulkDeleteSheet(
            selectedCount = 1,
            onClose = { actionDeleteBook = null },
            onConfirm = {
                actionDeleteBook = null
                runOnBook(book, BulkAction.Delete) { urls -> provider.deleteBooks(urls) }
            },
        )
    }
}

// Loading skeleton in the final geometry: resume bar + cover grid slots, so
// first paint never jumps when the single data commit lands. The resume slot
// is drawn only while that card is actually on, or the grid would shift up.
@Composable
private fun LibrarySkeleton(columns: Int, showResume: Boolean) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showResume) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = eiCardSurface(),
                border = eiCardBorder(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(EiSpace.M),
                ) {
                    SkeletonBox(width = 48.dp, height = 68.dp, corner = EiRadius.Cover)
                    Spacer(modifier = Modifier.width(EiSpace.M))
                    Column(modifier = Modifier.weight(1f)) {
                        SkeletonBar(modifier = Modifier.fillMaxWidth(0.6f))
                        Spacer(modifier = Modifier.height(EiSpace.S))
                        SkeletonBar(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        SkeletonCoverGrid(columns = columns)
    }
}

@Composable
private fun LibraryPageError(message: String, onRetry: () -> Unit) {
    EiCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = EiSpace.M),
        contentPadding = PaddingValues(EiSpace.Xl),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            EiButton(
                onClick = onRetry,
                style = EiButtonStyle.Secondary,
                modifier = Modifier.padding(top = EiSpace.M),
            ) {
                Text(text = stringResource(R.string.lib_retry))
            }
        }
    }
}

@Composable
private fun LibraryPagerFooter(loading: Boolean, error: Boolean, onRetry: () -> Unit) {
    val largeText = isLargeText()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.M),
    ) {
        when {
            loading -> EiSpinner(
                strokeWidth = 2.dp,
                color = LocalEiExtraColors.current.accent,
                modifier = Modifier.size(18.dp),
            )
            error -> EiCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = EiSpace.L,
                    vertical = EiSpace.S,
                ),
            ) {
                if (largeText) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.lib_page_more_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                        )
                        EiButton(
                            onClick = onRetry,
                            style = EiButtonStyle.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = stringResource(R.string.lib_retry))
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.lib_page_more_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                            modifier = Modifier.weight(1f),
                        )
                        Box(modifier = Modifier.width(IntrinsicSize.Max)) {
                            EiCompactButton(
                                label = stringResource(R.string.lib_retry),
                                onClick = onRetry,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonCoverGrid(columns: Int) {
    repeat(2) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = EiSpace.Xs),
            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
        ) {
            repeat(columns) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1 / 1.45f)
                        .clip(RoundedCornerShape(EiRadius.Cover))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
        }
    }
}

private data class MiniChip(
    val id: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun SmartShelfChips(
    selected: SmartShelf?,
    onToggle: (SmartShelf) -> Unit,
) {
    ChipRail {
        items(SmartShelf.entries, key = { it.name }) { shelf ->
            EiFilterChip(
                selected = selected == shelf,
                onClick = { onToggle(shelf) },
                label = stringResource(shelf.labelRes()),
            )
        }
    }
}

@StringRes
private fun SmartShelf.labelRes(): Int = when (this) {
    SmartShelf.Updates -> R.string.lib_smart_updates
    SmartShelf.Unread -> R.string.lib_smart_unread
    SmartShelf.Finished -> R.string.lib_smart_finished
    SmartShelf.Downloaded -> R.string.lib_smart_downloaded
}

@Composable
private fun SavedSearchesSheet(
    saved: List<LibrarySavedSearch>,
    onApply: (LibrarySavedSearch) -> Unit,
    onSaveCurrent: () -> Unit,
    onDelete: (LibrarySavedSearch) -> Unit,
    onClose: () -> Unit,
) {
    AppBottomSheet(
        title = stringResource(R.string.lib_saved_title),
        description = stringResource(R.string.lib_saved_desc),
        onClose = onClose,
        closeLabel = stringResource(R.string.lib_cancel),
    ) {
        EiButton(
            onClick = onSaveCurrent,
            style = EiButtonStyle.Primary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(R.string.lib_saved_save))
        }
        Spacer(modifier = Modifier.height(EiSpace.M))
        if (saved.isEmpty()) {
            Text(
                text = stringResource(R.string.lib_saved_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalEiExtraColors.current.muted,
            )
        } else {
            saved.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onApply(item) }
                        .padding(vertical = EiSpace.S),
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    EiIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.lib_saved_delete),
                        onClick = { onDelete(item) },
                        style = EiIconButtonStyle.Bare,
                    )
                }
            }
        }
    }
}

// One chip language with the shelf strip above (FilterChip everywhere).
@Composable
private fun MiniFilters(
    sources: Set<String>,
    genres: Set<String>,
    layout: LayoutMode,
    sort: LibrarySort,
    sortDir: SortDirection,
    sortEnabled: Boolean,
    savedCount: Int,
    onSource: () -> Unit,
    onGenres: () -> Unit,
    onLayout: () -> Unit,
    onSort: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allLabel = stringResource(R.string.lib_all)
    val sourceLabel = if (sources.isEmpty()) {
        allLabel
    } else {
        stringResource(R.string.lib_picked_fmt, sources.size)
    }
    val genresLabel = if (genres.isEmpty()) {
        allLabel
    } else {
        stringResource(R.string.lib_picked_fmt, genres.size)
    }
    val sortLabel = sort.label()
    val layoutLabel = if (layout == LayoutMode.Grid) {
        stringResource(R.string.lib_layout_grid)
    } else {
        stringResource(R.string.lib_layout_list)
    }
    val minis = listOfNotNull(
        MiniChip(
            id = "saved",
            label = stringResource(R.string.lib_saved_chip) +
                if (savedCount > 0) " · $savedCount" else "",
            selected = false,
            onClick = onSaved,
        ),
        MiniChip(
            id = "source",
            label = stringResource(R.string.lib_chip_source_fmt, sourceLabel),
            selected = sources.isNotEmpty(),
            onClick = onSource,
        ),
        MiniChip(
            id = "genres",
            label = stringResource(R.string.lib_chip_genres_fmt, genresLabel),
            selected = genres.isNotEmpty(),
            onClick = onGenres,
        ),
        MiniChip(
            id = "layout",
            label = layoutLabel,
            selected = false,
            onClick = onLayout,
        ),
        if (sortEnabled) {
            MiniChip(
                id = "sort",
                label = stringResource(
                    R.string.lib_chip_sort_fmt,
                    sortLabel,
                    sortDir.arrow(),
                ),
                selected = false,
                onClick = onSort,
            )
        } else {
            null
        },
    )
    // Four separate pills straight on the photo — each chip draws its own
    // ghost backing, no shared box; classic chips keep their look. The row
    // itself adds NO horizontal padding: the LazyColumn item inset (16dp)
    // already puts chips on the same left grid line as the cards/resume bar,
    // giving a symmetric start→end rhythm. Side inset follows the same rule.
    ChipRail(modifier = modifier) {
        items(minis, key = { it.id }) { item ->
            EiFilterChip(
                selected = item.selected,
                onClick = item.onClick,
                label = item.label,
            )
        }
    }
}

@Composable
private fun LibrarySort.label(): String = stringResource(
    when (this) {
        LibrarySort.LastRead -> R.string.lib_sort_last_read
        LibrarySort.Title -> R.string.lib_sort_name
        LibrarySort.Unread -> R.string.lib_sort_unread
        LibrarySort.LastUpdate -> R.string.lib_sort_updated
        LibrarySort.Added -> R.string.lib_sort_added
    },
)

private fun SortDirection.arrow(): String = when (this) {
    SortDirection.Asc -> "↑"
    SortDirection.Desc -> "↓"
}

private fun SortDirection.flip(): SortDirection = when (this) {
    SortDirection.Asc -> SortDirection.Desc
    SortDirection.Desc -> SortDirection.Asc
}

// Big filter sheet. Filters (sort, sources, genres, type) stay a draft until
// Apply; appearance settings (layout, columns, card style) apply immediately
// (FR-035 / 6.3). Close discards the filter draft.
@Composable
private fun FilterSheet(
    sort: LibrarySort,
    sortDir: SortDirection,
    sortEnabled: Boolean,
    selSources: Set<String>,
    sources: List<String>,
    genres: Set<String>,
    allGenres: List<LibraryGenreFacet>,
    type: ContentType?,
    layout: LayoutMode,
    columns: Int,
    cardStyle: CardStyle,
    sourceLabel: (String) -> String,
    onClose: () -> Unit,
    onSort: (LibrarySort, SortDirection) -> Unit,
    onSources: (Set<String>) -> Unit,
    onGenres: (Set<String>) -> Unit,
    onType: (ContentType?) -> Unit,
    onLayout: (LayoutMode) -> Unit,
    onColumns: (Int) -> Unit,
    onCardStyle: (CardStyle) -> Unit,
) {
    var draftSort by remember { mutableStateOf(sort) }
    var draftSortDir by remember { mutableStateOf(sortDir) }
    var draftSources by remember { mutableStateOf(selSources) }
    var draftGenres by remember { mutableStateOf(genres) }
    var draftType by remember { mutableStateOf(type) }
    AppBottomSheet(
        title = stringResource(R.string.lib_filter_title),
        description = stringResource(R.string.lib_filter_desc),
        onClose = onClose,
        headerAction = {
            SheetHeaderAction(
                label = stringResource(R.string.lib_filter_reset),
                enabled = draftSources.isNotEmpty() || draftGenres.isNotEmpty() ||
                    draftType != null ||
                    draftSort != LibrarySort.LastRead ||
                    draftSortDir != SortDirection.Desc,
                onClick = {
                    draftSort = LibrarySort.LastRead
                    draftSortDir = SortDirection.Desc
                    draftSources = emptySet()
                    draftGenres = emptySet()
                    draftType = null
                },
            )
        },
        doneLabel = stringResource(R.string.finder_apply),
        onDone = {
            onSort(draftSort, draftSortDir)
            onSources(draftSources)
            onGenres(draftGenres)
            onType(draftType)
            onClose()
        },
        // 55% body keeps the visible surface (handle + margins + 200% footer)
        // at/under 70%; content still scrolls.
        maxHeightFraction = 0.55f,
    ) {
        if (sortEnabled) {
            SheetSection(title = stringResource(R.string.lib_section_sort)) {
                SortOptions(sort = draftSort, sortDir = draftSortDir) { option ->
                    if (option == draftSort) {
                        draftSortDir = draftSortDir.flip()
                    } else {
                        draftSort = option
                        draftSortDir = option.defaultDirection()
                    }
                }
            }
        }
        SheetSection(title = stringResource(R.string.lib_section_source), initiallyExpanded = false) {
            SourcesOptions(
                selected = draftSources,
                all = sources,
                onToggle = {
                    draftSources = if (it in draftSources) draftSources - it else draftSources + it
                },
                onClearAll = { draftSources = emptySet() },
                sourceLabel = sourceLabel,
            )
        }
        SheetSection(title = stringResource(R.string.lib_section_genres), initiallyExpanded = false) {
            GenresOptions(
                selected = draftGenres,
                all = allGenres,
                onToggle = {
                    draftGenres = if (it in draftGenres) draftGenres - it else draftGenres + it
                },
                onClearAll = { draftGenres = emptySet() },
            )
        }
        SheetSection(title = stringResource(R.string.lib_section_type), initiallyExpanded = false) {
            TypeOptions(type = draftType) { draftType = it }
        }
        SheetSection(title = stringResource(R.string.lib_section_grid), initiallyExpanded = false) {
            Text(
                text = stringResource(R.string.lib_columns_fmt, columns),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            EiSlider(
                value = columns.toFloat(),
                onValueChange = { onColumns(it.roundToInt().coerceIn(2, 6)) },
                valueRange = 2f..6f,
                steps = 3,
                contentDescription = stringResource(R.string.lib_columns_fmt, columns),
            )
            LayoutOptions(layout = layout) {
                onLayout(it)
                // C lives in list mode only: entering List pins C, leaving
                // List restores a grid card (never C as a grid card).
                onCardStyle(
                    if (it == LayoutMode.List) {
                        CardStyle.Horizontal
                    } else if (cardStyle == CardStyle.Horizontal) {
                        CardStyle.Mat
                    } else {
                        cardStyle
                    },
                )
            }
        }
        // Appearance, so it applies at once like Grid/Cards and stays outside
        // the filter draft Reset. Before Cards on purpose: the card style is
        // the rarest control here and may sit below the fold, this one may not.
        SheetSection(title = stringResource(R.string.lib_section_continue), initiallyExpanded = false) {
            SettingsSwitchRow(
                title = stringResource(R.string.lib_continue_card_show),
                subtitle = stringResource(R.string.lib_continue_card_hint),
                checked = AppSettings.libraryShowContinue,
                onChange = { AppSettings.libraryShowContinue = it },
                horizontalPadding = 0.dp,
            )
        }
        SheetSection(title = stringResource(R.string.lib_section_cards), initiallyExpanded = false) {
            if (layout == LayoutMode.Grid) {
                CardStylePicker(
                    current = if (cardStyle == CardStyle.Horizontal) CardStyle.Mat else cardStyle,
                    onSelect = onCardStyle,
                )
            } else {
                Text(
                    text = stringResource(R.string.lib_list_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalEiExtraColors.current.muted,
                )
            }
        }
    }
}

// Sort options use the same selected chip language as Grid/CARDS: the
// chosen chip is accent-filled and carries the direction arrow; tapping it
// again flips direction. No separate check mark or lookalike rows.
@Composable
private fun SortOptions(
    sort: LibrarySort,
    sortDir: SortDirection,
    onSort: (LibrarySort) -> Unit,
) {
    Column {
        EiChipFlow {
            LibrarySort.entries.forEach { option ->
                val selected = sort == option
                EiFilterChip(
                    selected = selected,
                    onClick = { onSort(option) },
                    label = option.label() + if (selected) " ${sortDir.arrow()}" else "",
                )
            }
        }
        Text(
            text = stringResource(R.string.lib_tap_flip),
            style = MaterialTheme.typography.bodySmall,
            color = LocalEiExtraColors.current.muted,
            modifier = Modifier.padding(top = EiSpace.S),
        )
    }
}

@Composable
private fun GenresOptions(
    selected: Set<String>,
    all: List<LibraryGenreFacet>,
    onToggle: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    // The list is long (hundreds of facet names), so it keeps the shared
    // searchable group instead of a wall of chips. The chip id is the
    // genre key, the label the chosen spelling. "All" is not a genre: it rides
    // the group's leading slot, so it stays first and survives the search.
    FilterChipGroup(
        options = all.map { ChipOption(id = it.key, label = it.label) },
        selected = selected,
        onToggle = onToggle,
        leading = {
            EiFilterChip(
                selected = selected.isEmpty(),
                onClick = onClearAll,
                label = stringResource(R.string.lib_all),
            )
        },
    )
}

@Composable
private fun SourcesOptions(
    selected: Set<String>,
    all: List<String>,
    onToggle: (String) -> Unit,
    onClearAll: () -> Unit,
    sourceLabel: (String) -> String,
) {
    EiChipFlow {
        EiFilterChip(
            selected = selected.isEmpty(),
            onClick = onClearAll,
            label = stringResource(R.string.lib_all),
        )
        all.forEach { source ->
            EiFilterChip(
                selected = source in selected,
                onClick = { onToggle(source) },
                label = sourceLabel(source),
            )
        }
    }
}

// Single-select sets speak chips (the app's one chip language), not boxes.
@Composable
private fun TypeOptions(type: ContentType?, onType: (ContentType?) -> Unit) {
    val options = listOf(null) + ContentType.entries
    EiChipFlow {
        options.forEach { option ->
            EiFilterChip(
                selected = type == option,
                onClick = { onType(option) },
                label = option?.typeLabel() ?: stringResource(R.string.lib_all_types),
            )
        }
    }
}

@Composable
private fun LayoutOptions(layout: LayoutMode, onLayout: (LayoutMode) -> Unit) {
    EiChipFlow {
        LayoutMode.entries.forEach { option ->
            EiFilterChip(
                selected = layout == option,
                onClick = { onLayout(option) },
                label = option.layoutLabel(),
            )
        }
    }
}

@Composable
private fun ContentType.typeLabel(): String = stringResource(
    when (this) {
        ContentType.Novel -> R.string.type_novel
        ContentType.Manga -> R.string.type_manga
        ContentType.Video -> R.string.type_video
        ContentType.Audio -> R.string.type_audio
    },
)

@Composable
private fun LayoutMode.layoutLabel(): String = stringResource(
    when (this) {
        LayoutMode.Grid -> R.string.lib_layout_grid
        LayoutMode.List -> R.string.lib_layout_list
    },
)

// Floating "back to top" control: the shared 48dp hit box / 40dp plate.
@Composable
private fun ScrollToTopButton(onClick: () -> Unit) {
    EiRoundIconButton(
        icon = Icons.Filled.KeyboardArrowUp,
        contentDescription = stringResource(R.string.lib_cd_scroll_top),
        onClick = onClick,
    )
}

// shortcut: LazyListState exposes no pixel scroll position, so "more than one
// viewport" is approximated by the number of items that fit on screen.
internal fun shouldShowScrollToTop(
    firstVisibleItemIndex: Int,
    visibleItemCount: Int,
): Boolean = visibleItemCount > 0 && firstVisibleItemIndex >= visibleItemCount

// The rows that were on screen before a book page must be re-read before the
// saved index exists again: the pager holds one book per grid line, and the
// saved index also counts the header items above the grid.
internal fun restorePageCount(
    firstVisibleIndex: Int?,
    columns: Int,
    pageSize: Int = LibraryPageSize,
    maxPages: Int = MaxReloadPages,
): Int {
    if (firstVisibleIndex == null || firstVisibleIndex <= 0) return 1
    val books = firstVisibleIndex.toLong() * columns.coerceAtLeast(1)
    return ((books + pageSize - 1) / pageSize).toInt().coerceIn(1, maxPages)
}

// A restore needs the saved row back on screen: rows exist now, and either the
// pages under the row are loaded or the pager has nothing more to give (a
// shrunken library then restores as close as its last row).
internal fun scrollRestoreReady(
    savedIndex: Int,
    rows: Int,
    pagesLoaded: Int,
    hasMore: Boolean,
    columns: Int,
): Boolean = rows > 0 &&
    (pagesLoaded >= restorePageCount(savedIndex, columns) || !hasMore)

// Survives the library composition: a trip to a book page disposes the screen,
// and the list state alone cannot carry the position back (its saved index is
// clamped to the skeleton slots before the rows return).
private object LibraryScrollMemory {
    var index: Int? = null
    var offset: Int = 0

    fun clear() {
        index = null
        offset = 0
    }
}

// Smooth only while the whole trip is about one viewport: any longer and the
// animation would compose every intermediate pager page instead of snapping.
internal fun shouldAnimateScrollToTop(
    firstVisibleItemIndex: Int,
    visibleItemCount: Int,
): Boolean = visibleItemCount > 0 && firstVisibleItemIndex <= visibleItemCount

// A pinned sticky header is prepended to visibleItemsInfo. Count only rows
// from firstVisibleItemIndex on, otherwise the header row inflates the
// viewport size and the threshold is never reached.
internal fun scrollingItemCount(
    visibleIndices: List<Int>,
    firstVisibleItemIndex: Int,
): Int = visibleIndices.count { it >= firstVisibleItemIndex }

