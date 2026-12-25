package dev.eireader.app.features.migration.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.app.core.buildPluginErrorReport
import dev.eireader.app.design.RangeSelection
import dev.eireader.app.design.logRangeSelect
import dev.eireader.app.di.MigrationGraph
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.migration.domain.MigrationCandidateBook
import dev.eireader.app.features.migration.domain.MigrationSearchHit
import dev.eireader.app.features.migration.domain.MigrationTargetDetails
import dev.eireader.app.features.migration.domain.MigrationTargetLoad
import dev.eireader.app.features.migration.domain.availableMigrationTargets
import dev.eireader.app.features.migration.domain.migrationContentType
import dev.eireader.app.features.migration.domain.migrationTargetSources
import dev.eireader.app.features.migration.domain.bestMigrationHit
import dev.eireader.app.features.migration.domain.migrationErrorMessage
import dev.eireader.app.features.migration.domain.similarMigrationHits
import dev.eireader.data.library.migration.BookMigrationOptions
import dev.eireader.data.library.migration.BookMigrationOutcome
import dev.eireader.data.library.migration.BookMigrationPlan
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

sealed interface MassBookOutcome {
    data class Matched(
        val target: MigrationTargetDetails,
        val plan: BookMigrationPlan,
    ) : MassBookOutcome
    data object NotFound : MassBookOutcome

    /** Near-title hits waiting for an explicit user pick; never auto-migrated. */
    data class Similar(val candidates: List<MigrationSearchHit>) : MassBookOutcome

    /** The matched source has no chapter list for the book. */
    data object NoChapters : MassBookOutcome
    /** [sourceFailure] picks the retry copy when the plugin gave no message. */
    data class Failed(val message: String, val sourceFailure: Boolean = false) : MassBookOutcome
}

data class MassBookResult(
    val candidate: MigrationCandidateBook,
    val outcome: MassBookOutcome,
)

data class MassFailure(val title: String, val message: String)

sealed interface MassSearchUi {
    data object Idle : MassSearchUi
    data object Searching : MassSearchUi
    data class Ready(val results: List<MassBookResult>) : MassSearchUi
    data class Failed(val message: String) : MassSearchUi
}

sealed interface MassRunUi {
    data object Idle : MassRunUi
    data class Running(val done: Int, val total: Int, val title: String) : MassRunUi
    data class Finished(
        val succeeded: Int,
        val failed: Int,
        val failures: List<MassFailure>,
    ) : MassRunUi
    data class Cancelled(
        val succeeded: Int,
        val failed: Int,
        val failures: List<MassFailure>,
    ) : MassRunUi
}

/**
 * Mass flow: one real search per selected old book, then one coordinator call
 * per matched target. Runs sequentially so retries are idempotent per batch
 * and the UI never owns more than one in-flight book migration.
 */
class MassMigrationState(
    private val graph: MigrationGraph,
    private val scope: CoroutineScope,
    private val sourceSelection: MigrationSourceSelection = MigrationSourceSelection(),
) {
    var selectedUrls by mutableStateOf<Set<String>>(emptySet())
    private var anchorUrl: String? = null
    val selectedSources: Set<String> get() = sourceSelection.selected
    var options by mutableStateOf(BookMigrationOptions())
    var searchUi by mutableStateOf<MassSearchUi>(MassSearchUi.Idle)
    var runUi by mutableStateOf<MassRunUi>(MassRunUi.Idle)
    // Per-book completion while the search is still running. The result
    // screen reads this; the fan-out itself is unchanged.
    var progress by mutableStateOf<List<MassBookResult>>(emptyList())
    var searchingUrls by mutableStateOf<Set<String>>(emptySet())
    // The UI is the only reader; one generation per search keeps a cancelled
    // run from overwriting the answers of the run that replaced it.
    private var searchJob: Job? = null
    private var runJob: Job? = null
    private val bookJobs = mutableMapOf<String, Job>()
    private var searchGeneration = 0

    fun syncSources(sources: List<CatalogSource>) {
        sourceSelection.sync(sources)
    }

    fun applySourceSelection(ids: Set<String>) {
        cancelSearch()
        sourceSelection.apply(ids)
    }

    fun resetForSource() {
        // A run owns the batch: switching the picker under it would strand the
        // progress UI and let a second batch start.
        if (runUi is MassRunUi.Running) return
        cancelSearch()
        selectedUrls = emptySet()
        anchorUrl = null
        searchUi = MassSearchUi.Idle
        runUi = MassRunUi.Idle
        progress = emptyList()
        searchingUrls = emptySet()
    }

    fun syncBooks(books: List<MigrationCandidateBook>) {
        if (selectedUrls.isEmpty() && anchorUrl == null) return
        val next = RangeSelection(
            active = true,
            selected = selectedUrls,
            anchor = anchorUrl,
        ).prune(books.map { it.bookUrl }.toSet())
        if (next.selected != selectedUrls) {
            selectedUrls = next.selected
            anchorUrl = next.anchor
            resetSearch()
        } else {
            anchorUrl = next.anchor
        }
    }

    fun toggleBook(url: String) {
        val next = RangeSelection(
            active = true,
            selected = selectedUrls,
            anchor = anchorUrl,
        ).toggle(url)
        selectedUrls = next.selected
        anchorUrl = next.anchor
        resetSearch()
    }

    fun longPressBook(url: String, orderedUrls: List<String>) {
        val current = RangeSelection(
            active = true,
            selected = selectedUrls,
            anchor = anchorUrl,
        )
        val next = current.longPress(url, orderedUrls)
        logRangeSelect("migration", current.count, next.count)
        selectedUrls = next.selected
        anchorUrl = next.anchor
        resetSearch()
    }

    fun toggleBooks(urls: Set<String>, select: Boolean) {
        selectedUrls = if (select) selectedUrls + urls else selectedUrls - urls
        anchorUrl = null
        resetSearch()
    }

    private fun resetSearch() {
        cancelSearch()
        searchUi = MassSearchUi.Idle
        runUi = MassRunUi.Idle
        progress = emptyList()
        searchingUrls = emptySet()
    }

    private fun cancelSearch() {
        searchGeneration++
        searchJob?.cancel()
        searchJob = null
        bookJobs.values.forEach { it.cancel() }
        bookJobs.clear()
        searchingUrls = emptySet()
    }

    fun search(
        books: List<MigrationCandidateBook>,
        sources: List<CatalogSource>,
    ) {
        if (runUi is MassRunUi.Running) return
        val selected = books.filter { it.bookUrl in selectedUrls }
        val targets = sources.filter { it.id in selectedSources }
        if (selected.isEmpty() || targets.isEmpty()) return
        cancelSearch()
        val generation = searchGeneration
        searchUi = MassSearchUi.Searching
        runUi = MassRunUi.Idle
        progress = emptyList()
        searchingUrls = selected.map { it.bookUrl }.toSet()
        searchJob = scope.launch {
            try {
                // shortcut: two books at a time; every plugin
                // call is capped by the shared MigrationSourceGate.
                val parallel = Dispatchers.IO.limitedParallelism(2)
                val results = coroutineScope {
                    selected.map { book ->
                        async(parallel) { searchOne(book, targets) }
                    }.map { deferred ->
                        val result = deferred.await()
                        if (generation == searchGeneration) {
                            progress = progress + result
                            searchingUrls = searchingUrls - result.candidate.bookUrl
                        }
                        result
                    }
                }
                if (generation == searchGeneration) searchUi = MassSearchUi.Ready(results)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == searchGeneration) {
                    searchUi = MassSearchUi.Failed(e.message.orEmpty())
                }
            } finally {
                if (generation == searchGeneration) searchingUrls = emptySet()
            }
        }
    }

    fun cancelRun() {
        if (runUi is MassRunUi.Running) runJob?.cancel()
    }

    /** Retry one search outcome without re-running the whole batch. */
    fun retryBook(book: MigrationCandidateBook, sources: List<CatalogSource>) {
        if (runUi is MassRunUi.Running) return
        if (searchUi !is MassSearchUi.Ready || book.bookUrl in searchingUrls) return
        val targets = sources.filter { it.id in selectedSources }
        if (targets.isEmpty()) return
        launchBookResult(book) { searchOne(book, targets) }
    }

    /** Promote a similar-title hit to a matched target after the user picked it. */
    fun confirmSimilar(book: MigrationCandidateBook, hit: MigrationSearchHit) {
        if (runUi is MassRunUi.Running) return
        if (searchUi !is MassSearchUi.Ready || book.bookUrl in searchingUrls) return
        launchBookResult(book) { resolveMatched(book, hit) }
    }

    private fun launchBookResult(
        book: MigrationCandidateBook,
        block: suspend () -> MassBookResult,
    ) {
        val generation = searchGeneration
        searchingUrls = searchingUrls + book.bookUrl
        val job = scope.launch {
            try {
                val result = try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    MassBookResult(book, MassBookOutcome.Failed(e.message.orEmpty()))
                }
                applySingleResult(book, result, generation)
            } finally {
                if (generation == searchGeneration) {
                    searchingUrls = searchingUrls - book.bookUrl
                }
            }
        }
        bookJobs[book.bookUrl] = job
        job.invokeOnCompletion {
            if (bookJobs[book.bookUrl] === job) bookJobs.remove(book.bookUrl)
        }
    }

    private fun applySingleResult(book: MigrationCandidateBook, result: MassBookResult, generation: Int) {
        if (generation != searchGeneration) return
        val ready = searchUi as? MassSearchUi.Ready ?: return
        val same: (MassBookResult) -> Boolean = { it.candidate.bookId == book.bookId }
        searchUi = MassSearchUi.Ready(
            ready.results.map { if (same(it)) result else it },
        )
        progress = progress.map { if (same(it)) result else it }
    }

    fun migrate(onMigrated: () -> Unit) {
        val ready = (searchUi as? MassSearchUi.Ready)?.results
            ?.filter { it.outcome is MassBookOutcome.Matched }
            .orEmpty()
        if (ready.isEmpty() || runUi is MassRunUi.Running) return
        runUi = MassRunUi.Running(0, ready.size, "")
        runJob = scope.launch {
            var succeeded = 0
            var failed = 0
            val failures = mutableListOf<MassFailure>()
            try {
                for ((index, result) in ready.withIndex()) {
                    val outcome = result.outcome as? MassBookOutcome.Matched ?: continue
                    runUi = MassRunUi.Running(index, ready.size, result.candidate.title)
                    try {
                        when (
                            val migrated = graph.coordinator.migrate(
                                result.candidate.bookId,
                                outcome.target.target,
                                options,
                            )
                        ) {
                            is BookMigrationOutcome.Success -> {
                                succeeded++
                                onMigrated()
                            }
                            is BookMigrationOutcome.Failure -> {
                                failed++
                                failures += MassFailure(result.candidate.title, migrated.error)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed++
                        failures += MassFailure(result.candidate.title, e.message.orEmpty())
                    }
                }
                runUi = MassRunUi.Finished(succeeded, failed, failures.toList())
            } catch (e: CancellationException) {
                // Already-migrated books stay committed; the in-flight one is
                // rolled back by the coordinator before it rethrows.
                if (runUi is MassRunUi.Running) {
                    runUi = MassRunUi.Cancelled(succeeded, failed, failures.toList())
                }
                throw e
            }
        }
    }

    private suspend fun searchOne(
        book: MigrationCandidateBook,
        sources: List<CatalogSource>,
    ): MassBookResult {
        // Same content type only: a manga plugin must never be searched for a
        // novel, and a mixed source bucket has no single type to filter by.
        val typed = migrationTargetSources(
            sources = availableMigrationTargets(sources),
            oldSourceId = null,
            type = migrationContentType(book.contentType),
        )
        if (typed.isEmpty()) return MassBookResult(book, MassBookOutcome.NotFound)
        val found = try {
            graph.search.search(book.title, typed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return MassBookResult(book, MassBookOutcome.Failed(e.message.orEmpty()))
        }
        // A search can return the old book itself from its current source.
        val candidates = found.hits.filterNot { it.book.bookUrl == book.bookUrl }
        val hit = bestMigrationHit(candidates, book.title)
        if (hit == null) {
            val similar = similarMigrationHits(candidates, book.title)
            return MassBookResult(
                book,
                if (similar.isNotEmpty()) {
                    MassBookOutcome.Similar(similar)
                } else {
                    MassBookOutcome.NotFound
                },
            )
        }
        return resolveMatched(book, hit)
    }

    private suspend fun resolveMatched(
        book: MigrationCandidateBook,
        hit: MigrationSearchHit,
    ): MassBookResult {
        val details = when (
            val load = graph.targets.load(
                sourceId = hit.sourceId,
                sourceName = hit.sourceName,
                bookUrl = hit.book.bookUrl,
                fallbackTitle = hit.book.title,
            )
        ) {
            is MigrationTargetLoad.Ready -> load.details
            MigrationTargetLoad.NoChapters ->
                return MassBookResult(book, MassBookOutcome.NoChapters)
            is MigrationTargetLoad.Failed -> {
                val report = buildPluginErrorReport(
                    error = load.error,
                    sourceId = hit.sourceId,
                    sourceName = hit.sourceName,
                    operation = "chapters",
                    fallbackMessage = load.message,
                )
                return MassBookResult(
                    book,
                    MassBookOutcome.Failed(report.text.message.orEmpty(), sourceFailure = true),
                )
            }
        }
        val plan = when (val outcome = graph.coordinator.plan(book.bookId, details.target)) {
            is BookMigrationOutcome.Success -> outcome.value
            is BookMigrationOutcome.Failure ->
                return MassBookResult(book, MassBookOutcome.Failed(outcome.error))
        }
        return MassBookResult(book, MassBookOutcome.Matched(details, plan))
    }
}

@Composable
fun MassFinishedCard(run: MassRunUi.Finished) {
    MassSummaryCard(
        title = stringResource(R.string.migration_result_title),
        succeeded = run.succeeded,
        failed = run.failed,
        failures = run.failures,
    )
}

@Composable
fun MassCancelledCard(run: MassRunUi.Cancelled) {
    MassSummaryCard(
        title = stringResource(R.string.migration_status_cancelled),
        succeeded = run.succeeded,
        failed = run.failed,
        failures = run.failures,
    )
}

@Composable
private fun MassSummaryCard(
    title: String,
    succeeded: Int,
    failed: Int,
    failures: List<MassFailure>,
) {
    EiCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(
                R.string.migration_bulk_summary_fmt,
                succeeded,
                failed,
            ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
        failures.take(10).forEach { failure ->
            Row(
                modifier = Modifier.padding(top = EiSpace.Xs),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(EiSize.Touch / 3),
                )
                Text(
                    text = stringResource(
                        R.string.migration_error_fmt,
                        "${failure.title}: ${migrationErrorMessage(failure.message)}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
