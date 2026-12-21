package dev.eireader.app.features.finder.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.core.PluginErrorReport
import dev.eireader.app.core.PluginRequestException
import dev.eireader.app.core.buildPluginErrorReport
import dev.eireader.app.core.globalBookKey
import dev.eireader.app.core.globalSourceKey
import dev.eireader.uikit.EiSearchBar
import dev.eireader.app.design.components.CatalogTile
import dev.eireader.app.design.components.SourceResultSection
import dev.eireader.app.design.components.SearchResultTile
import dev.eireader.app.design.components.PluginErrorState
import dev.eireader.app.design.components.toEiBadge
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.ChipRail
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.app.features.book.data.MembershipResult
import dev.eireader.app.features.finder.data.FinderDataProvider
import dev.eireader.app.features.finder.data.FinderSearchCache
import dev.eireader.app.features.finder.data.SourceResult
import dev.eireader.app.features.finder.data.dedupeSourceResults
import dev.eireader.app.features.finder.data.resumeGlobalSearch
import dev.eireader.app.features.finder.data.searchCacheKey
import dev.eireader.app.features.finder.data.searchTitleKey
import dev.eireader.app.features.finder.data.sourceCountByTitle
import dev.eireader.app.features.finder.domain.CatalogBook
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.finder.domain.dedupeCatalogBooks
import dev.eireader.app.features.finder.domain.SearchHistoryRules
import dev.eireader.app.features.finder.domain.setMembership
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.data.MetadataTranslationController
import dev.eireader.app.features.translation.data.TitleSurface
import dev.eireader.app.features.translation.data.TitleTranslationJob
import dev.eireader.app.features.translation.data.metadataConfigFor
import dev.eireader.app.features.translation.data.translationPresentationFor
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.core.log.EiLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiLinearProgress
import dev.eireader.uikit.EiIconButton

// Global search: ONE query fanned out to every installed
// + enabled source (optionally narrowed by a type chip). Answers arrive one by
// one, each source gets its own section card with a row of tiles and a
// shortcut into that source's catalogue with the same query; failed sources
// are summarised in one line, not as noise per source. History: max 5, shared
// rules with the per-source one.
@Composable
fun GlobalSearchScreen(
    contentPadding: PaddingValues,
    provider: FinderDataProvider,
    // Same metadata cache as the library/catalogue: search results show the
    // translated title instead of the source-language one.
    metadataTranslations: MetadataTranslationController,
    onBookOpen: (String) -> Unit = {},
    onOpenCatalogue: (sourceId: String, query: String) -> Unit = { _, _ -> },
    // In-app WebView for a source's auth/security URL (shared cookie store).
    onOpenWebView: ((url: String) -> Unit)? = null,
    // Visible solver for a typed challenge; true = solved, retry that source.
    onSolveCf: (suspend (url: String) -> Boolean)? = null,
    // Fired once per committed membership write so the shell can drop cached
    // snapshots and bump its data revision (library counts/badges).
    onLibraryChanged: () -> Unit = {},
    // Optional pre-filled query (e.g. tapping a book title searches its ORIGINAL
    // name). A non-blank value auto-starts the fan-out (FR-115/FR-116).
    initialQuery: String = "",
) {
    var field by rememberSaveable { mutableStateOf(initialQuery) }
    var submitted by rememberSaveable {
        mutableStateOf(initialQuery.takeIf { it.isNotBlank() })
    }
    var scopeType by rememberSaveable { mutableStateOf<String?>(null) }
    var hideInLibrary by rememberSaveable { mutableStateOf(false) }
    // Results survive navigation: the snapshot for this query/scope seeds the
    // state, so backing out of a book never re-runs the whole fan-out.
    val cacheKey = searchCacheKey(submitted, scopeType)
    val cached = remember(cacheKey) { FinderSearchCache.global(cacheKey) }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = cached?.scrollIndex ?: 0,
        initialFirstVisibleItemScrollOffset = cached?.scrollOffset ?: 0,
    )
    var sources by remember { mutableStateOf<List<CatalogSource>?>(null) }
    // Keyed by cacheKey so a query/scope switch reseeds instead of inheriting
    // the previous results. A finished empty snapshot is not seeded at all.
    var results by remember(cacheKey) {
        mutableStateOf(cached?.takeUnless { it.finishedEmpty }?.results.orEmpty())
    }
    var total by remember(cacheKey) {
        mutableIntStateOf(cached?.total ?: 0)
    }
    var done by remember(cacheKey) {
        mutableIntStateOf(if (cached?.finishedEmpty == true) 0 else cached?.done ?: 0)
    }
    // Typed failures per source id: mapped through the same report builder as
    // the catalogue and rendered with PluginErrorState (never "Nothing found").
    var failures by remember(cacheKey) {
        mutableStateOf<Map<String, PluginErrorReport>>(emptyMap())
    }
    var history by remember { mutableStateOf(AppSettings.searchHistoryFor(SearchHistoryRules.GlobalKey)) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    // Per-URL in-flight guard shared by every source section.
    var membershipPending by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(provider) { sources = provider.sources() }

    // Persist the snapshot (incl. scroll) when the screen leaves composition.
    // A PARTIAL snapshot is kept too, so an in-flight fan-out resumes where it
    // stopped instead of starting over. A finished empty search is never
    // cached: it would replay "Nothing found" instantly.
    DisposableEffect(cacheKey) {
        onDispose {
            val finishedEmpty = done >= total && results.none { it.books.isNotEmpty() }
            if (submitted != null && !finishedEmpty) {
                FinderSearchCache.putGlobal(
                    FinderSearchCache.GlobalSnapshot(
                        key = cacheKey,
                        results = results,
                        total = total,
                        done = done,
                        scrollIndex = listState.firstVisibleItemIndex,
                        scrollOffset = listState.firstVisibleItemScrollOffset,
                        storedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun submit(raw: String) {
        val clean = submitGlobalQuery(raw) ?: return
        field = clean
        history = SearchHistoryRules.push(history, clean)
        AppSettings.setSearchHistory(SearchHistoryRules.GlobalKey, history)
        submitted = clean
    }

    val targets = remember(sources, scopeType) {
        sources.orEmpty().filter { !it.broken && (scopeType == null || it.type.name == scopeType) }
    }

    // Fan-out: every target is asked in parallel, results land as they come.
    // Submit-only by design: the key is the explicitly
    // submitted query, never the live text field, so typing sends no requests.
    LaunchedEffect(submitted, targets) {
        val query = globalSearchRequestQuery(submitted) ?: return@LaunchedEffect
        if (sources == null) return@LaunchedEffect
        val resume = resumeGlobalSearch(cached, targets)
        // Every shown failure is re-queried below (or belongs to a source that
        // left the current scope): drop the old cards before the new answers.
        failures = emptyMap()
        if (cached == null) {
            // New query/scope: start clean, from the top.
            results = emptyList()
            total = targets.size
            done = 0
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0)
            }
        } else {
            // Cache hit (e.g. back from a book, possibly mid-fan-out): keep
            // every valid answer and ask only the sources still missing.
            // A badge is DB truth, not snapshot data: one batch read corrects
            // the replayed cards, so a write made on another screen (book page,
            // library delete) is never shown stale. Scroll and results stay.
            val books = resume.results.flatMap { it.books }
            val badges = if (books.isEmpty()) {
                emptyMap()
            } else {
                provider.withMembership(books).associateBy { it.bookKey }
            }
            results = resume.results.map { result ->
                result.copy(books = result.books.map { badges[it.bookKey] ?: it })
            }
            EiLog.d(
                "finder",
                "event=search-badges books=${books.size} " +
                    "inLibrary=${badges.values.count { it.inLibrary }}",
            )
            total = resume.total
            done = resume.done
            listState.scrollToItem(cached.scrollIndex, cached.scrollOffset)
        }
        coroutineScope {
            resume.missing.forEach { source ->
                launch {
                    var books = emptyList<CatalogBook>()
                    var failed = false
                    try {
                        books = provider.searchSource(source.id, query)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: PluginRequestException) {
                        failed = true
                        globalSearchFailureReport(source, e)?.let { report ->
                            failures = failures + (source.id to report)
                        }
                    } catch (e: Exception) {
                        failed = true
                    }
                    results = results + SourceResult(source, books, failed)
                    done++
                }
            }
        }
    }

    val ordered = remember(results, targets) {
        // One section per source: a resumed/partial snapshot can carry two
        // answers for the same source id, which would duplicate the LazyList
        // section key.
        dedupeSourceResults(results)
            .sortedBy { result -> targets.indexOfFirst { it.id == result.source.id } }
    }
    // "Not in library" narrows every section client-side; a source with no
    // remaining hits loses its section.
    val shown = remember(ordered, hideInLibrary) {
        if (!hideInLibrary) {
            ordered
        } else {
            ordered.map { result ->
                result.copy(books = result.books.filter { !it.inLibrary })
            }
        }
    }
    val withBooks = remember(shown) { shown.filter { it.books.isNotEmpty() } }
    val titleCounts = remember(ordered) { sourceCountByTitle(ordered) }
    val onlyInLibraryHidden = hideInLibrary && shown.isEmpty() &&
        ordered.any { it.books.isNotEmpty() }
    val failureReports = remember(ordered, failures) {
        ordered.mapNotNull { result ->
            failures[result.source.id]?.let { report -> result.source to report }
        }
    }
    // Typed failures already render a full card; only untyped ones keep the
    // one-line summary.
    val failedNames = remember(ordered, failureReports) {
        val typedIds = failureReports.mapTo(HashSet()) { it.first.id }
        ordered
            .filter { it.failed && it.source.id !in typedIds }
            .map { it.source.name }
    }

    // Translated titles: search is where a book is first seen, so it warms the
    // same metadata cache as the library and the catalogue (one batch per
    // config). A hidden Search surface keeps the source-language title.
    val allBooks = remember(withBooks) { withBooks.flatMap { it.books } }
    val metadata by metadataTranslations.state.collectAsState()
    val metadataJobs by remember(allBooks) {
        derivedStateOf {
            allBooks.mapNotNull { book ->
                if (!translationPresentationFor(book.bookUrl).showsTitle(TitleSurface.Search)) {
                    return@mapNotNull null
                }
                metadataConfigFor(book.bookUrl)?.let { config ->
                    TitleTranslationJob(book.bookUrl, book.title, config)
                }
            }
        }
    }
    LaunchedEffect(metadataJobs) {
        metadataTranslations.hydrateTitles(metadataJobs)
        metadataTranslations.submitTitles(metadataJobs)
    }
    val metadataConfigs = remember(metadataJobs) {
        metadataJobs.associate { it.bookKey to it.config }
    }
    val translatedTitles = remember(allBooks, metadata, metadataConfigs) {
        allBooks.mapNotNull { book ->
            metadata[book.bookUrl]
                ?.takeIf { it.config == metadataConfigs[book.bookUrl] }
                ?.title
                ?.let { book.bookUrl to it }
        }.toMap()
    }

    // Retry one failed source in place instead of re-running the whole fan-out.
    fun retrySource(source: CatalogSource, query: String) {
        failures = failures - source.id
        scope.launch {
            val report = try {
                val books = provider.searchSource(source.id, query)
                results = results.map {
                    if (it.source.id == source.id) SourceResult(source, books, false) else it
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                results = results.map {
                    if (it.source.id == source.id) SourceResult(source, emptyList(), true) else it
                }
                globalSearchFailureReport(source, e)
            }
            if (report != null) failures = failures + (source.id to report)
        }
    }

    // Explicit target, optimistic section state: only the tapped card flips;
    // a failed write restores the previous value with an error toast.
    fun toggleMembership(book: CatalogBook) {
        val key = book.bookKey
        if (key in membershipPending) return
        val target = !book.inLibrary
        membershipPending = membershipPending + key
        results = results.map { result ->
            result.copy(books = result.books.setMembership(key, target))
        }
        scope.launch {
            val result = try {
                provider.setInLibrary(key, target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MembershipResult(success = false)
            }
            membershipPending = membershipPending - key
            if (result.success) {
                // Keep the committed value even if a late source answer carried
                // the pre-toggle flag.
                results = results.map { source ->
                    source.copy(books = source.books.setMembership(key, target))
                }
                val message = when {
                    result.fileCleanupFailed -> R.string.book_library_cleanup_failed
                    target -> R.string.book_added_toast
                    else -> R.string.book_removed_toast
                }
                onLibraryChanged()
                Toast.makeText(context, resources.getString(message), Toast.LENGTH_SHORT).show()
            } else {
                results = results.map { source ->
                    source.copy(books = source.books.setMembership(key, !target))
                }
                Toast.makeText(
                    context,
                    resources.getString(R.string.book_library_update_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(EiSize.Gap),
        contentPadding = PaddingValues(
            start = EiSize.ScreenPad,
            end = EiSize.ScreenPad,
            top = contentPadding.calculateTopPadding() + EiSpace.S,
            bottom = contentPadding.calculateBottomPadding() + EiSpace.L,
        ),
    ) {
        item(key = "search-scope") {
            EiCard(contentPadding = PaddingValues(0.dp)) {
                Box(modifier = Modifier.padding(EiSpace.S)) {
                    EiSearchBar(
                        value = field,
                        onValueChange = { field = it },
                        placeholder = stringResource(R.string.finder_gs_hint),
                        onClear = {
                            field = ""
                            submitted = null
                            results = emptyList()
                        },
                        onSearch = { submit(field) },
                        plate = false,
                    )
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                ChipRail(
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.S,
                    ),
                ) {
                    item(key = "all") {
                        EiFilterChip(
                            selected = scopeType == null,
                            onClick = { scopeType = null },
                            label = stringResource(R.string.finder_filter_all),
                        )
                    }
                    items(PluginContentTypes, key = { it.name }) { type ->
                        EiFilterChip(
                            selected = scopeType == type.name,
                            onClick = { scopeType = if (scopeType == type.name) null else type.name },
                            label = typeLabel(type),
                        )
                    }
                    item(key = "not-in-library") {
                        EiFilterChip(
                            selected = hideInLibrary,
                            onClick = { hideInLibrary = !hideInLibrary },
                            label = stringResource(R.string.finder_gs_not_in_library),
                        )
                    }
                }
            }
        }

        val query = submitted
        if (query == null) {
            // Before the first search: history, or one calm hint.
            item(key = "idle") {
                if (history.isEmpty()) {
                    EiCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.finder_gs_idle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalEiExtraColors.current.muted,
                        )
                    }
                } else {
                    EiSectionCard(
                        title = stringResource(R.string.finder_history_title),
                        actionLabel = stringResource(R.string.finder_history_clear),
                        onAction = {
                            history = emptyList()
                            AppSettings.setSearchHistory(SearchHistoryRules.GlobalKey, history)
                        },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        history.forEachIndexed { index, entry ->
                            if (index > 0) EiRowDivider()
                            HistoryRow(
                                text = entry,
                                onClick = { submit(entry) },
                                onRemove = {
                                    history = SearchHistoryRules.remove(history, entry)
                                    AppSettings.setSearchHistory(SearchHistoryRules.GlobalKey, history)
                                },
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "progress") {
                if (done < total) {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.L,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.finder_gs_progress_fmt, done, total),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                            modifier = Modifier.padding(bottom = EiSpace.S),
                        )
                        EiLinearProgress(
                            progress = { if (total == 0) 0f else done.toFloat() / total },
                            color = LocalEiExtraColors.current.accent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            items(withBooks, key = { globalSourceKey(it.source.id) }) { result ->
                SourceResultSection(
                    name = sourceDisplayName(result.source),
                    count = result.books.size,
                    actionLabel = stringResource(R.string.finder_gs_open_catalogue),
                    onAction = { onOpenCatalogue(result.source.id, query) },
                ) {
                    val dedupedBooks = remember(result.books) { dedupeCatalogBooks(result.books) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap)) {
                        items(
                            dedupedBooks,
                            key = { globalBookKey(it.bookUrl) },
                        ) { book ->
                            SearchResultTile(
                                book = book,
                                inLibrary = book.inLibrary,
                                membership = book.badge?.toEiBadge(),
                                translatedTitle = translatedTitles[book.bookUrl],
                                caption = titleCounts[searchTitleKey(book.title)]
                                    ?.takeIf { it > 1 }
                                    ?.let { stringResource(R.string.finder_gs_also_on_fmt, it) },
                                onClick = { onBookOpen(book.bookKey) },
                                onLongClick = { toggleMembership(book) },
                            )
                        }
                    }
                }
            }
            items(failureReports, key = { "failure-${it.first.id}" }) { (source, report) ->
                val open = onOpenWebView
                val solve = onSolveCf
                val challengeUrl = report.cfUrl
                PluginErrorState(
                    title = report.title ?: stringResource(R.string.finder_error_title),
                    message = report.message.orEmpty(),
                    detailText = report.detailText,
                    reportText = report.reportText,
                    authUrl = report.authUrl,
                    onOpenAuth = if (open != null && report.authUrl != null) {
                        { url -> open(url) }
                    } else {
                        null
                    },
                    onSolveCf = if (solve != null && challengeUrl != null) {
                        {
                            scope.launch {
                                if (solve(challengeUrl)) retrySource(source, query)
                            }
                        }
                    } else {
                        null
                    },
                    onRetry = { retrySource(source, query) },
                )
            }
            item(key = "summary") {
                val finished = sources != null && done >= total
                when {
                    finished && withBooks.isEmpty() && failureReports.isEmpty() &&
                        failedNames.isEmpty() -> EiCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(
                                if (onlyInLibraryHidden) {
                                    R.string.finder_gs_nothing_outside_library
                                } else {
                                    R.string.finder_gs_nothing
                                },
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    finished && failedNames.isNotEmpty() -> EiCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.L,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.finder_gs_failed_fmt,
                                failedNames.joinToString(", "),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                        )
                    }
                }
            }
        }
    }
}

// Global search is submit-only: keystrokes mutate only
// `field`; the fan-out key below is the submitted query. Enter (IME Search)
// and history rows call submit() and run immediately — no auto-search, no
// debounce on an explicit submit.
internal fun globalSearchRequestQuery(submitted: String?): String? = submitted

// Explicit submit: trim, ignore a blank field (nothing to search for).
internal fun submitGlobalQuery(field: String): String? = field.trim().ifEmpty { null }

// Global search maps a typed source failure through the ONE shared report
// builder so it shows source+operation, HTTP code/class and request=host+path
// exactly like the catalogue. Untyped throwables stay a name-only summary.
internal fun globalSearchFailureReport(source: CatalogSource, error: Throwable): PluginErrorReport? {
    val failure = error as? PluginRequestException ?: return null
    return buildPluginErrorReport(
        error = failure.error,
        sourceId = failure.sourceId ?: source.id,
        sourceName = failure.sourceName ?: source.name,
        operation = failure.operation ?: "search",
        identity = source.id,
    )
}

@Composable
private fun HistoryRow(text: String, onClick: () -> Unit, onRemove: () -> Unit) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = EiSize.Touch)
            .padding(start = EiSpace.L),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        Icon(
            imageVector = Icons.Filled.History,
            contentDescription = null,
            tint = extra.muted,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        EiIconButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.finder_history_remove_cd),
            onClick = onRemove,
            tint = extra.muted,
            iconSize = 16.dp,
        )
    }
}
