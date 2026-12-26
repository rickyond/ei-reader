package dev.eireader.app.features.library.data

import dev.eireader.core.log.EiLog
import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.libraryBookKey
import dev.eireader.core.api.PluginError
import dev.eireader.app.features.library.domain.LibraryUpdateScope
import dev.eireader.app.features.settings.data.AppSettings
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

data class UpdateCheckSummary(
    val checked: Int,
    val updated: Int,
    val failed: Int,
    val firstError: PluginError? = null,
    val firstErrorSource: String? = null,
    val newChapters: Int = 0,
    val lines: List<Pair<String, Int>> = emptyList(),
    // Title + key + count of updated books, so a notification can deep-link
    // straight to the book with the most new chapters.
    val targets: List<UpdatedBook> = emptyList(),
    val skipped: Int = 0,
    // First CF challenge of the run. The URL is in-memory only (the UI needs it
    // to solve the challenge); it is never logged or put into a notification.
    val challengeUrl: String? = null,
    val challengeHost: String? = null,
    val challengeSource: String? = null,
)

/** One book that gained chapters in a run. */
data class UpdatedBook(
    val bookKey: String,
    val title: String,
    val newChapters: Int,
)

/** Live progress for the Updates screen: books finished / total. */
data class UpdateProgress(
    val done: Int,
    val total: Int,
    val title: String,
)

/** Consecutive failures of one source inside the current/most recent run. */
data class SourceHealth(val failures: Int = 0, val cooldownUntil: Long = 0L)

/**
 * Pulls the current chapter list for library books and records the delta.
 * It never deletes/updates a book on a failed fetch and serializes writers
 * through the repository's normal transactions.
 */
class LibraryUpdateService(
    private val provider: LibraryBookRefreshPort,
    private val library: LibraryRepository,
    private val now: () -> Long = System::currentTimeMillis,
    private val maxConcurrency: Int = 3,
    private val updateScope: () -> LibraryUpdateScope = { AppSettings.libraryUpdateScope },
    private val mutedBooks: () -> Set<String> = { AppSettings.libraryMutedBooks.toSet() },
    // Called after a book gains chapters; downloads only the new tail indexes.
    private val autoDownload: suspend (bookUrl: String, indexes: IntRange) -> Unit = { _, _ -> },
) {
    // Per-run source health: after a few consecutive failures one flaky source
    // must not spend the whole run timing out.
    private val sourceHealth = ConcurrentHashMap<String, SourceHealth>()

    suspend fun checkAll(
        onProgress: (UpdateProgress) -> Unit = {},
    ): UpdateCheckSummary = updateGate.withLock { runCheckAll(onProgress) }

    /** Retry one source only, clearing its cooldown first. */
    suspend fun checkSource(
        sourceId: String,
        onProgress: (UpdateProgress) -> Unit = {},
    ): UpdateCheckSummary = updateGate.withLock {
        sourceHealth.remove(sourceId)
        LibraryUpdateScheduler.clearSourceHealth(sourceId)
        runCheckAll(onProgress, onlySourceId = sourceId)
    }

    private suspend fun runCheckAll(
        onProgress: (UpdateProgress) -> Unit,
        onlySourceId: String? = null,
    ): UpdateCheckSummary {
        // A shelf or the global scope can opt out of update checks; honoring
        // it here keeps the worker and the manual check consistent.
        val excludedShelves = excludedShelfIds()
        val scope = updateScope()
        val muted = mutedBooks()
        val books = library.libraryBooks()
            .filterNot {
                it.isLocalOnly() ||
                    it.shelfId in excludedShelves ||
                    !scope.includes(it.shelfId) ||
                    libraryBookKey(it.installId, it.url) in muted
            }
            .filter { onlySourceId == null || it.installId == onlySourceId }
        if (onlySourceId == null) {
            sourceHealth.clear()
            LibraryUpdateScheduler.clearSourceHealth()
        }
        if (books.isEmpty()) return UpdateCheckSummary(0, 0, 0)
        val gate = Semaphore(maxConcurrency.coerceAtLeast(1))
        val total = books.size
        val done = AtomicInteger(0)
        val checked = AtomicInteger(0)
        val updated = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val newChapters = AtomicInteger(0)
        val lines = Collections.synchronizedList(mutableListOf<Pair<String, Int>>())
        val targets = Collections.synchronizedList(mutableListOf<UpdatedBook>())
        val firstError = AtomicReference<UpdateResult.Failed?>(null)
        val challenge = AtomicReference<Pair<String, PluginError.CfChallengeRequired>?>(null)
        val progressLock = Any()
        fun report(progress: UpdateProgress) = synchronized(progressLock) { onProgress(progress) }
        report(UpdateProgress(0, total, ""))
        coroutineScope {
            // One coroutine per source: books of a source are checked one by
            // one, while the global permit still bounds how many sources (and
            // therefore provider calls) run at once.
            books.groupBy { it.installId }.forEach { (sourceId, sourceBooks) ->
                launch {
                    // One CF challenge blocks the whole host: every remaining
                    // book of this source would fail the same way and spend a
                    // request, so the group stops and the rest is reported as
                    // skipped.
                    var challenged = false
                    for (row in sourceBooks) {
                        if (challenged) {
                            skipped.incrementAndGet()
                            report(UpdateProgress(done.incrementAndGet(), total, row.title))
                            continue
                        }
                        gate.withPermit {
                            report(UpdateProgress(done.get(), total, row.title))
                            when (
                                val result = check(
                                    row.bookId,
                                    row.url,
                                    row.totalChapters,
                                    row.chapterListHash,
                                    row.installId,
                                    row.chaptersLastPage,
                                )
                            ) {
                                is UpdateResult.Failed -> {
                                    failed.incrementAndGet()
                                    firstError.compareAndSet(null, result)
                                    val error = result.error
                                    if (error is PluginError.CfChallengeRequired) {
                                        challenge.compareAndSet(null, result.sourceId to error)
                                        challenged = true
                                        // Host only: the raw URL is never logged.
                                        EiLog.d(
                                            "updates",
                                            "event=cf-challenge source=$sourceId " +
                                                "host=${error.host} action=stop-source",
                                        )
                                    }
                                }
                                UpdateResult.Skipped -> skipped.incrementAndGet()
                                UpdateResult.NoChange -> checked.incrementAndGet()
                                is UpdateResult.Updated -> {
                                    checked.incrementAndGet()
                                    updated.incrementAndGet()
                                    newChapters.addAndGet(result.newChapters)
                                    lines += row.title to result.newChapters
                                    targets += UpdatedBook(
                                        bookKey = libraryBookKey(row.installId, row.url),
                                        title = row.title,
                                        newChapters = result.newChapters,
                                    )
                                    runAutoDownload(
                                        libraryBookKey(row.installId, row.url),
                                        row.bookId,
                                        result.newChapters,
                                    )
                                }
                            }
                            report(UpdateProgress(done.incrementAndGet(), total, row.title))
                        }
                    }
                }
            }
        }
        val first = firstError.get()
        val cf = challenge.get()
        // The Updates screen and the worker both treat the challenge as the
        // actionable failure (Solve card / challenge notification). Another
        // source may have failed first, so surface the challenge as the summary
        // error instead of an unrelated card the notification does not match.
        val summaryError = cf?.second ?: first?.error
        val summarySource = if (cf != null) cf.first else first?.takeIf { it.error != null }?.sourceId
        return UpdateCheckSummary(
            checked = checked.get(),
            updated = updated.get(),
            failed = failed.get(),
            firstError = summaryError,
            firstErrorSource = summarySource,
            newChapters = newChapters.get(),
            lines = lines.toList(),
            targets = targets.toList(),
            skipped = skipped.get(),
            challengeUrl = cf?.second?.url,
            challengeHost = cf?.second?.host,
            challengeSource = cf?.first,
        )
    }

    /** Refresh one book; returns the number of newly discovered chapters. */
    suspend fun checkBook(bookUrl: String): Int = updateGate.withLock { runCheckBook(bookUrl) }

    private suspend fun runCheckBook(bookUrl: String): Int {
        val row = library.book(bookUrl) ?: return 0
        if (
            row.isLocalOnly() ||
            row.shelfId in excludedShelfIds() ||
            !updateScope().includes(row.shelfId) ||
            libraryBookKey(row.installId, row.url) in mutedBooks()
        ) {
            return 0
        }
        return when (
            val result = check(
                row.bookId,
                row.url,
                row.totalChapters,
                row.chapterListHash,
                row.installId,
                row.chaptersLastPage,
            )
        ) {
            is UpdateResult.Failed, UpdateResult.NoChange, UpdateResult.Skipped -> 0
            is UpdateResult.Updated -> {
                runAutoDownload(
                    libraryBookKey(row.installId, row.url),
                    row.bookId,
                    result.newChapters,
                )
                result.newChapters
            }
        }
    }

    private suspend fun runAutoDownload(bookUrl: String, bookId: Long, newChapters: Int) {
        if (newChapters <= 0) return
        try {
            // Chapter indexes can have gaps, so totalChapters is not a valid
            // index. The refreshed tail ends at the actual highest stored index.
            val lastIndex = library.maxChapterIndex(bookId) ?: return
            val firstIndex = lastIndex - newChapters + 1
            if (firstIndex < 0) return
            autoDownload(bookUrl, firstIndex..lastIndex)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A download enqueue failure must never fail the update run.
            EiLog.w(
                "updates",
                "event=auto-download-failed class=${e::class.simpleName}",
            )
        }
    }

    suspend fun markSeen(bookUrl: String) {
        library.book(bookUrl)?.let { library.markUpdatesSeen(it.bookId, now()) }
    }

    private suspend fun excludedShelfIds(): Set<String> =
        library.shelves().filter { it.excludeFromUpdates }.map { it.id }.toSet()

    // Update checks only make sense for plugin/local-file sources. An OPDS
    // audiobook has no chapter feed to refresh; counting it as failed would
    // report every catalogue book as broken.
    private fun BookEntity.isLocalOnly(): Boolean =
        installId.startsWith("local-") ||
            url.startsWith("local://") ||
            installId.startsWith("opds:")

    private suspend fun check(
        bookId: Long,
        bookUrl: String,
        before: Int,
        localHash: String?,
        sourceId: String,
        lastPage: Int?,
    ): UpdateResult {
        val health = sourceHealth[sourceId]
        if (health != null && health.cooldownUntil > now()) {
            EiLog.d(
                "updates",
                "event=source-skip source=$sourceId consecutive=${health.failures}",
            )
            return UpdateResult.Skipped
        }
        // Variant 1 (NoveLA getChapterListHash): a plugin-provided hash that
        // matches the stored one means the list is unchanged; skip the full
        // chapter fetch entirely. A known page means the source is paginated,
        // so the hash is ignored there and probing it only costs a request.
        val bookKey = libraryBookKey(sourceId, bookUrl)
        val remoteHash = if (lastPage == null) {
            try {
                provider.chapterListHash(bookKey)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        if (lastPage == null && remoteHash != null && remoteHash == localHash) {
            recordHealth(sourceId, failed = false)
            EiLog.d(
                "updates",
                "event=check-book source=$sourceId before=$before after=$before " +
                    "hashPresent=${remoteHash != null} lastPage=$lastPage result=hash-skip",
            )
            return UpdateResult.NoChange
        }
        val refreshed = try {
            provider.refreshChapterCountResult(bookKey, lastPage)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            library.stampLastUpdateCheck(bookId, now())
            recordHealth(sourceId, failed = true)
            EiLog.d(
                "updates",
                "event=check-book source=$sourceId before=$before after=null " +
                    "hashPresent=${remoteHash != null} lastPage=$lastPage result=failed",
            )
            return UpdateResult.Failed(null, sourceId)
        }
        val error = refreshed.error
        val after = refreshed.count
        if (after == null || after <= 0) {
            // The fetch failed, but the row was checked; an unstamped row would
            // keep looking overdue forever.
            library.stampLastUpdateCheck(bookId, now())
            recordHealth(sourceId, failed = true)
            EiLog.d(
                "updates",
                "event=check-book source=$sourceId before=$before after=$after " +
                    "hashPresent=${remoteHash != null} lastPage=$lastPage result=failed",
            )
            return UpdateResult.Failed(error, sourceId)
        }
        // The count delta comes from the provider, which already saw the new
        // chapter list; the local row may be stale after a failed write.
        val newChapters = refreshed.added.coerceAtLeast(0)
        library.recordUpdateCheck(bookId, after, remoteHash, now())
        recordHealth(sourceId, failed = false)
        EiLog.d(
            "updates",
            "event=check-book source=$sourceId before=$before after=$after " +
                "hashPresent=${remoteHash != null} lastPage=$lastPage added=$newChapters " +
                "result=${if (newChapters > 0) "updated" else "unchanged"}",
        )
        return if (newChapters > 0) {
            UpdateResult.Updated(newChapters)
        } else {
            UpdateResult.NoChange
        }
    }

    private fun recordHealth(sourceId: String, failed: Boolean) {
        if (!failed) {
            sourceHealth.remove(sourceId)
            LibraryUpdateScheduler.updateSourceHealth(sourceId, null)
            return
        }
        val at = now()
        // compute is atomic: parallel books of one source must not lose counts.
        val next = sourceHealth.compute(sourceId) { _, old ->
            val failures = (old?.failures ?: 0) + 1
            SourceHealth(
                failures = failures,
                cooldownUntil = if (failures >= FailureCooldownThreshold) {
                    at + FailureCooldownMs
                } else {
                    0L
                },
            )
        }
        if (next != null) LibraryUpdateScheduler.updateSourceHealth(sourceId, next)
    }

    private sealed interface UpdateResult {
        data object NoChange : UpdateResult
        data object Skipped : UpdateResult
        data class Failed(val error: PluginError?, val sourceId: String) : UpdateResult
        data class Updated(val newChapters: Int) : UpdateResult
    }

    private companion object {
        const val FailureCooldownThreshold = 3
        const val FailureCooldownMs = 10 * 60_000L

        /**
         * One check run at a time per process. A run reads the library
         * snapshot, then rewrites chapter rows; two overlapping runs would act
         * on the same stale totals.
         */
        val updateGate = Mutex()
    }
}
