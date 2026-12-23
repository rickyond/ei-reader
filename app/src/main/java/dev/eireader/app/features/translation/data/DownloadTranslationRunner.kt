package dev.eireader.app.features.translation.data

import dev.eireader.core.log.EiLog
import dev.eireader.app.features.downloads.data.DownloadFileStore
import dev.eireader.app.features.translation.domain.TranslationEngine
import dev.eireader.core.api.EiError
import dev.eireader.core.api.Outcome
import dev.eireader.core.api.PluginError
import dev.eireader.data.library.ChapterTranslationEntity
import dev.eireader.data.library.ChapterTranslationQueueRow
import dev.eireader.data.library.libraryBookKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration

/** Counts one background translation pass; no UI state is fabricated. */
data class TranslationRunOutcome(
    val translated: Int = 0,
    val cached: Int = 0,
    val failed: Int = 0,
    /** Left PENDING for a bounded WorkManager retry. */
    val retryable: Int = 0,
    /** Body not downloaded yet (or queue paused); not attempted. */
    val waiting: Int = 0,
) {
    val shouldRetry: Boolean get() = retryable > 0
}

/**
 * Translates chapters whose downloaded body already exists and whose
 * `chapter_translations` intent row is PENDING. Room is both queue and cache,
 * so process death resumes from the same rows; a duplicate worker for the same
 * book is prevented by unique WorkManager work, not by an in-memory set.
 */
class DownloadTranslationRunner(
    private val store: TranslationQueueStore,
    private val engine: TranslationEngine,
    private val cache: ChapterTranslationCache,
    private val files: DownloadFileStore,
    private val configFor: (bookUrl: String) -> ChapterTranslationConfig? =
        { ChapterTranslationPlanner.config(it, activeTranslationMode(it)) },
    private val now: () -> Long = System::currentTimeMillis,
    private val chapterDelayMs: () -> Long = { DEFAULT_CHAPTER_DELAY_MS },
    private val sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    // Null follows the configured request timeout (see chapterBudget).
    private val chapterTimeout: Duration? = null,
) {
    suspend fun run(bookId: Long, attempt: Int = 1): TranslationRunOutcome {
        val book = store.book(bookId) ?: return TranslationRunOutcome()
        val allRows = store.queueRows(bookId)
        // The worker sees the stored raw URL; per-book settings live under the
        // route BookKey. Without this fallback every row reports configured=false.
        val config = translationConfigKeys(book.url, book.installId)
            .firstNotNullOfOrNull(configFor)
        EiLog.event(
            "translation",
            "download-translation-start",
            "bookId" to bookId,
            "rows" to allRows.size,
            "pending" to allRows.count {
                it.status.equals(DownloadTranslationQueue.STATUS_PENDING, true)
            },
            "configured" to (config != null),
        )
        if (config == null) return TranslationRunOutcome()
        val source = config.mode.source
        val target = config.mode.target
        val provider = config.mode.provider
        val promptHash = ChapterTranslationPlanner.promptHash(config.prompt)
        val pending = allRows
            .filter { it.status.equals(DownloadTranslationQueue.STATUS_PENDING, true) }

        var translated = 0
        var cached = 0
        var failed = 0
        var retryable = 0
        var waiting = 0
        val rows = ArrayList(pending)
        for ((position, row) in rows.withIndex()) {
            // The snapshot is stale when the reader finished this chapter while
            // we ran: a COMPLETE row must never be downgraded or lose its blocks.
            val finished = store.latest(
                chapterId = row.chapterId,
                source = row.source,
                target = row.target,
                provider = row.provider,
                promptHash = row.promptHash,
                pipelineVersion = row.pipelineVersion,
            )?.status.equals(DownloadTranslationQueue.STATUS_COMPLETE, true)
            val sameConfig = row.source == source &&
                row.target == target &&
                row.provider == provider &&
                row.promptHash == promptHash &&
                row.pipelineVersion == ChapterTranslationPlanner.PIPELINE_VERSION
            if (!sameConfig) {
                // Settings changed without a new enqueue. The stored row can
                // never become a valid cache key, but the work is still wanted:
                // re-arm the same chapter under the current config instead of
                // dropping the chapter until the user downloads it again.
                if (!finished) {
                    val pages = store.hasPages(row.chapterId)
                    val cached = !pages && store.latestCompleteAnyProvider(
                        chapterId = row.chapterId,
                        source = source,
                        target = target,
                        promptHash = promptHash,
                        pipelineVersion = ChapterTranslationPlanner.PIPELINE_VERSION,
                    ) != null
                    if (!pages && !cached) {
                        store.save(
                            entity(row).copy(
                                translationId = 0,
                                source = source,
                                target = target,
                                provider = provider,
                                model = null,
                                promptHash = promptHash,
                                sourceHash = ChapterTranslationPlanner.PENDING_SOURCE_HASH,
                                pipelineVersion = ChapterTranslationPlanner.PIPELINE_VERSION,
                                status = DownloadTranslationQueue.STATUS_PENDING,
                                updatedAt = now(),
                            ),
                        )
                    }
                    mark(row, DownloadTranslationQueue.STATUS_CANCELLED)
                }
                continue
            }
            if (store.book(bookId) == null) {
                // The book was deleted while this pass was running; its
                // chapter_translations rows are already gone with the cascade.
                store.deleteIfNotComplete(row.translationId)
                continue
            }
            val chapter = store.chapter(row.chapterId)
            if (chapter == null) {
                failed++
                mark(row, DownloadTranslationQueue.STATUS_FAILED)
                continue
            }
            if (store.downloadState(row.chapterId) == PAUSED) {
                waiting++
                continue
            }
            val body = store.body(row.chapterId)
            if (body == null) {
                waiting++
                continue
            }
            val html = files.readText(body.path)
            if (html == null) {
                failed++
                mark(row, DownloadTranslationQueue.STATUS_FAILED)
                EiLog.w(
                    "translation",
                    "download-translation missing body chapterId=${row.chapterId}",
                )
                continue
            }
            val request = ChapterTranslationPlanner.requestFromHtml(
                // The reader identifies a book by the route key; the raw URL
                // can be ambiguous (two installs, one URL) and the cache would
                // never resolve the chapter.
                bookUrl = libraryBookKey(book.installId, book.url),
                chapterUrl = chapter.url,
                html = html,
                config = config,
            )
            if (request == null) {
                // Nothing textual (image-only or empty parse); not an error and
                // not a cache entry.
                mark(row, DownloadTranslationQueue.STATUS_SKIPPED)
                continue
            }
            val actualHash = request.revision.sourceHash
            val exact = store.exact(
                chapterId = row.chapterId,
                source = source,
                target = target,
                provider = provider,
                promptHash = promptHash,
                sourceHash = actualHash,
                pipelineVersion = ChapterTranslationPlanner.PIPELINE_VERSION,
            )
            if (exact != null &&
                exact.status.equals(DownloadTranslationQueue.STATUS_COMPLETE, true) &&
                store.blocks(exact.translationId).isNotEmpty()
            ) {
                if (exact.translationId == row.translationId) {
                    mark(row, DownloadTranslationQueue.STATUS_COMPLETE)
                } else {
                    // A reader run already produced this exact cache entry.
                    store.deleteIfNotComplete(row.translationId)
                }
                cached++
                continue
            }
            // A complete translation from another provider is reused instead of
            // paying to translate the downloaded chapter again after a switch.
            // Conditional delete: the reader may have just completed this row.
            if (cache.load(request)?.isNotEmpty() == true) {
                store.deleteIfNotComplete(row.translationId)
                cached++
                continue
            }
            if ((exact == null || exact.translationId == row.translationId) && !finished) {
                mark(row, DownloadTranslationQueue.STATUS_PENDING, sourceHash = actualHash)
            }
            val budget = chapterTimeout ?: chapterBudget(effectiveRequestTimeoutSeconds())
            when (
                val outcome = try {
                    withTimeout(budget) { engine.translateChapter(request) }
                } catch (timeout: TimeoutCancellationException) {
                    EiLog.w(
                        "translation",
                        "download-translation timeout chapterId=${row.chapterId} " +
                            "timeoutMs=${budget.inWholeMilliseconds}",
                    )
                    null
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    EiLog.e("translation", "download-translation failed", error)
                    null
                }
            ) {
                is Outcome.Ok -> {
                    if (store.book(bookId) == null || store.chapter(row.chapterId) == null) {
                        store.deleteIfNotComplete(row.translationId)
                        continue
                    }
                    try {
                        cache.save(request, outcome.value)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        EiLog.e("translation", "download-translation save failed", e)
                        try {
                            if (!finished) cache.markFailed(request)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            // Best effort; the row will be retried on the next pass.
                        }
                        failed++
                        continue
                    }
                    if (exact != null && exact.translationId != row.translationId) {
                        store.deleteIfNotComplete(row.translationId)
                    }
                    translated++
                    if (position < rows.lastIndex) waitBetweenChapters()
                }
                is Outcome.Err -> {
                    if (outcome.error.isRetryable() && attempt < MAX_ATTEMPTS) {
                        retryable++
                    } else {
                        if (!finished) cache.markFailed(request)
                        if (exact != null && exact.translationId != row.translationId) {
                            store.deleteIfNotComplete(row.translationId)
                        }
                        failed++
                    }
                }
                null -> {
                    if (!finished) cache.markFailed(request)
                    if (exact != null && exact.translationId != row.translationId) {
                        store.deleteIfNotComplete(row.translationId)
                    }
                    failed++
                }
            }
        }
        EiLog.i(
            "translation",
            "download-translation-summary bookId=$bookId pending=${rows.size} " +
                "translated=$translated cached=$cached failed=$failed " +
                "retryable=$retryable waiting=$waiting attempt=$attempt",
        )
        return TranslationRunOutcome(
            translated = translated,
            cached = cached,
            failed = failed,
            retryable = retryable,
            waiting = waiting,
        )
    }

    private suspend fun mark(
        row: ChapterTranslationQueueRow,
        status: String,
        sourceHash: String? = null,
    ) {
        store.save(entity(row).copy(status = status, sourceHash = sourceHash ?: row.sourceHash, updatedAt = now()))
    }

    private fun entity(row: ChapterTranslationQueueRow) = ChapterTranslationEntity(
        translationId = row.translationId,
        chapterId = row.chapterId,
        source = row.source,
        target = row.target,
        provider = row.provider,
        model = null,
        promptHash = row.promptHash,
        sourceHash = row.sourceHash,
        pipelineVersion = row.pipelineVersion,
        status = row.status,
        updatedAt = row.updatedAt,
    )

    private suspend fun waitBetweenChapters() {
        val millis = chapterDelayMs().coerceAtLeast(0L)
        if (millis > 0) sleep(millis)
    }

    private fun dev.eireader.core.api.EiError.isRetryable(): Boolean = when (this) {
        is PluginError.Network,
        is PluginError.DnsFailure,
        is dev.eireader.translator.TranslationError.Network,
        is dev.eireader.translator.TranslationError.RateLimited,
        is dev.eireader.translator.TranslationError.Server,
        -> true
        else -> false
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val DEFAULT_CHAPTER_DELAY_MS = 1_000L
        private const val PAUSED = "PAUSED"
    }
}
