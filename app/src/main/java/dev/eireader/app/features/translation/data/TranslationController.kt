package dev.eireader.app.features.translation.data

import dev.eireader.core.log.EiLog
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import dev.eireader.app.features.translation.domain.TranslationEngine
import dev.eireader.app.features.translation.domain.TranslationRequest
import dev.eireader.core.api.EiError
import dev.eireader.core.api.Outcome
import dev.eireader.translator.PromptSpec
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationUnit
import dev.eireader.translator.internal.defaultTranslationPromptTemplate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Hard cap for one chapter; a hung request must never leave Loading forever.
 * Null in the constructor means "follow the configured request timeout": the
 * slider reaches 600 s, and one slow chunk retried a few times is already
 * longer than a fixed 300 s cap, so the setting would never take effect.
 */
internal val DefaultChapterTimeout = 300.seconds

internal fun chapterBudget(requestTimeoutSeconds: Int): Duration =
    maxOf(DefaultChapterTimeout, (requestTimeoutSeconds.coerceAtLeast(1) * 2).seconds)

/**
 * Timeout the engine will really run with: an active profile that sets its own
 * (up to 600 s) wins over the global setting, exactly as the resolver does. The
 * budget has to follow it, or it kills a slow-endpoint request before the
 * timeout and its bisection can ever apply.
 */
internal fun effectiveRequestTimeoutSeconds(): Int =
    (activeCompatibleProfile(AppSettings.compatibleProfiles, AppSettings.compatibleProfileId)
        ?.timeoutSeconds ?: 0)
        .takeIf { it > 0 }
        ?: AppSettings.timeoutSeconds

enum class ChapterTranslationStatus { Loading, Ready, Failed }

/** Actionable failures worth naming instead of generic "translation failed". */
enum class ChapterTranslationFailure { LocalNetworkRequired, CleartextNotAllowed }

data class ChapterTranslation(
    val status: ChapterTranslationStatus,
    val translations: Map<Int, String>,
    val configKey: String,
    // Owning book: per-novel cleanup rules are resolved from it at read time.
    val bookUrl: String = "",
    val failure: ChapterTranslationFailure? = null,
    // One-line cause from describeTranslationFailure(): the reader shows it so a
    // failed chapter is actionable without exporting the log.
    val failureDetail: String? = null,
    // Glossary terms this chapter's source used but the text does not honour.
    // Measured after the fact: a prompt instruction cannot be enforced by us.
    val glossaryDrift: List<String> = emptyList(),
)

/**
 * Runs chapter translations one at a time and exposes their state by chapter
 * URL. Successful results are cached, failures stay in the state so the reader
 * can retry with the same request.
 */
class TranslationController(
    private val engine: TranslationEngine,
    private val scope: CoroutineScope,
    private val cache: ChapterTranslationCache? = null,
    // Null follows the configured request timeout (see chapterBudget).
    private val chapterTimeout: Duration? = null,
) {
    private val _state = MutableStateFlow<Map<String, ChapterTranslation>>(emptyMap())
    val state: StateFlow<Map<String, ChapterTranslation>> = _state.asStateFlow()

    private data class PendingRequest(
        val request: TranslationRequest,
        val force: Boolean,
        val previous: Map<Int, String>? = null,
        val previousKey: String? = null,
        val outcome: CompletableDeferred<Boolean>? = null,
        val queueId: Long = 0,
        val translationMemoryHits: Map<Int, String> = emptyMap(),
    )

    private val pending = ArrayDeque<PendingRequest>()
    // Bulk/whole-book passes wait here; a chapter the reader asked for
    // (submit) jumps ahead of them instead of sitting behind a whole book.
    private val backgroundPending = ArrayDeque<PendingRequest>()
    private val queued = TranslationQueueBookkeeping()
    // submit() is called from UI, bulk translation and the reader; the worker
    // and forget() touch the same collections from their own contexts.
    private val queueLock = Any()
    // shortcut: one worker and a 12-entry cache; the translator already
    // retries, so no backoff or circuit breaker here. Only foreground/bulk
    // lanes keep the opened chapter from waiting behind a bulk selection.
    private val memoryCache = LinkedHashMap<String, Map<Int, String>>()
    // configKey -> chapterUrl: forget() must be able to drop L1 entries, and
    // configKey starts with the BOOK url, so a chapter-url prefix never matched.
    private val memoryCacheChapter = HashMap<String, String>()
    // Bumped by forget(): an in-flight worker from the old epoch must not
    // persist or publish a translation the user asked to discard.
    private val epochs = LinkedHashMap<String, Int>()
    // Per-chapter job of the request the worker is running right now. forget()
    // cancels it, so a re-translate does not wait behind its own stale request.
    private val inflightLock = Any()
    private val inflight = HashMap<String, Job>()
    private var worker: Job? = null

    /**
     * Returns false when the chapter is already current or queued unchanged.
     * [background] puts a bulk/whole-book request behind reader requests that
     * are already queued or arrive while the bulk pass is still draining.
     */
    fun submit(request: TranslationRequest, background: Boolean = false): Boolean {
        val key = translationConfigKey(request)
        val queueKey = queueKey(request.chapterUrl, key)
        val lookupEpoch = epochOf(request.chapterUrl)
        val translationMemoryHits = lookupTranslationMemory(request)

        synchronized(queueLock) {
            // A chapter a bulk pass already queued moves to the front when
            // the reader asks for it; already running/foreground is a no-op.
            if (!background && queued.isQueued(queueKey)) {
                val index = backgroundPending.indexOfFirst {
                    it.request.chapterUrl == request.chapterUrl &&
                        translationConfigKey(it.request) == key
                }
                if (index >= 0) {
                    pending.addLast(backgroundPending.removeAt(index))
                    return true
                }
            }
            val current = _state.value[request.chapterUrl]
            if (current != null && current.configKey == key &&
                current.status != ChapterTranslationStatus.Failed
            ) return false
            if (queued.isQueued(queueKey)) return false
            // A forget/delete that raced the memory read owns this chapter now.
            if ((epochs[request.chapterUrl] ?: 0) != lookupEpoch) return false

            if (request.units.isNotEmpty() && translationMemoryHits.size == request.units.size) {
                _state.update {
                    it + (request.chapterUrl to ChapterTranslation(
                        status = ChapterTranslationStatus.Ready,
                        translations = translationMemoryHits,
                        configKey = key,
                        bookUrl = request.bookUrl,
                    ))
                }
                EiLog.event(
                    "translation",
                    "chapter-cache",
                    "hit" to true,
                    "kind" to "translation-memory",
                    "chapter" to chapterHash(request.chapterUrl),
                    "blocks" to translationMemoryHits.size,
                )
                return true
            }

            val cached = memoryCache[key]
            if (cached != null) {
                EiLog.event(
                    "translation",
                    "chapter-cache",
                    "hit" to true,
                    "kind" to "memory",
                    "chapter" to chapterHash(request.chapterUrl),
                    "blocks" to cached.size,
                )
                _state.update {
                    it + (request.chapterUrl to ChapterTranslation(
                        status = ChapterTranslationStatus.Ready,
                        translations = cached,
                        configKey = key,
                        bookUrl = request.bookUrl,
                    ))
                }
                return true
            }

            // A retry of the same identity keeps the text that is already on
            // screen: publishing an empty Loading blanked a chapter that merely
            // failed once, which read as "the translation was lost".
            val keep = current?.takeIf { it.configKey == key }?.translations.orEmpty()
            _state.update {
                it + (request.chapterUrl to ChapterTranslation(
                    status = ChapterTranslationStatus.Loading,
                    translations = keep,
                    configKey = key,
                    bookUrl = request.bookUrl,
                ))
            }
            val queueId = queued.claim(queueKey)
            (if (background) backgroundPending else pending).addLast(
                PendingRequest(
                    request = request,
                    force = false,
                    queueId = queueId,
                    translationMemoryHits = translationMemoryHits,
                ),
            )
            startWorkerLocked()
        }
        EiLog.event(
            "translation",
            "chapter-submit",
            "chapter" to chapterHash(request.chapterUrl),
            "provider" to request.provider.name,
            "units" to request.units.size,
        )
        return true
    }

    /**
     * Re-runs one chapter while keeping the existing translation on screen.
     *
     * The ready text is captured only when the config identity is unchanged and
     * is published as Ready while the retry runs. A changed config publishes
     * Loading and never relabels old text. A failure restores only same-identity
     * text (same prompt/pipeline, any revision), otherwise publishes Failed; it
     * never writes a FAILED row.
     */
    suspend fun submitForced(request: TranslationRequest): Boolean {
        val key = translationConfigKey(request)
        val current = _state.value[request.chapterUrl]
        val previousKey = current?.configKey
        val captured = current
            ?.takeIf { it.status == ChapterTranslationStatus.Ready }
            ?.translations
        // Old text belongs to the old config; keep it only when the identity
        // is unchanged, otherwise publish Loading and never relabel it.
        val previous = captured.takeIf { previousKey == key }
        forget(listOf(request.chapterUrl))
        _state.update {
            it + (request.chapterUrl to ChapterTranslation(
                status = if (previous != null) {
                    ChapterTranslationStatus.Ready
                } else {
                    ChapterTranslationStatus.Loading
                },
                translations = previous.orEmpty(),
                configKey = key,
                bookUrl = request.bookUrl,
            ))
        }
        val outcome = CompletableDeferred<Boolean>()
        val queueKey = queueKey(request.chapterUrl, key)
        val queueId = synchronized(queueLock) { queued.claim(queueKey) }
        // A manual retry is the user's foreground action; do not put it
        // behind a bulk queue.
        val entry = PendingRequest(
            request = request,
            force = true,
            previous = previous,
            previousKey = previousKey,
            outcome = outcome,
            queueId = queueId,
        )
        synchronized(queueLock) {
            pending.addFirst(entry)
            startWorkerLocked()
        }
        // A worker that already finished this request is not a dead worker:
        // only abandon when the outcome is still open.
        val alive = synchronized(queueLock) { worker?.isActive == true }
        if (!alive && !outcome.isCompleted) {
            // The claim is released under the same lock that owns the queue:
            // `owners` is a plain map and must not be touched from outside.
            synchronized(queueLock) {
                pending.removeAll { it.outcome === outcome }
                queued.release(queueKey, queueId)
            }
            abandon(entry)
            outcome.complete(false)
        }
        EiLog.event(
            "translation",
            "chapter-submit",
            "chapter" to chapterHash(request.chapterUrl),
            "provider" to request.provider.name,
            "units" to request.units.size,
            "forced" to true,
        )
        return outcome.await()
    }

    /**
     * Publishes an already cached chapter before the reader renders it: memory
     * first, then Room. Returns false on a miss without setting Loading or
     * starting the engine, so the caller keeps its normal submit fallback.
     */
    suspend fun preload(request: TranslationRequest): Boolean {
        val key = translationConfigKey(request)
        val current = _state.value[request.chapterUrl]
        if (current?.configKey == key) return current.status == ChapterTranslationStatus.Ready
        val fromMemory = synchronized(queueLock) { memoryCache[key] }
        val cached = fromMemory ?: cacheRead { cache?.load(request) }
        if (cached == null) return false
        if (fromMemory == null) remember(key, request.chapterUrl, cached)
        _state.update {
            it + (request.chapterUrl to ChapterTranslation(
                status = ChapterTranslationStatus.Ready,
                translations = cached,
                configKey = key,
                bookUrl = request.bookUrl,
            ))
        }
        EiLog.event(
            "translation",
            "chapter-cache",
            "hit" to true,
            "kind" to if (fromMemory != null) "memory" else "disk",
            "chapter" to chapterHash(request.chapterUrl),
            "blocks" to cached.size,
        )
        return true
    }

    /** Drops live state/cache entries after their persisted rows were deleted. */
    fun forget(chapterUrls: Collection<String>) {
        if (chapterUrls.isEmpty()) return
        TranslationMemory.forgetChapters(chapterUrls)
        val urls = chapterUrls.toSet()
        val dropped = synchronized(queueLock) {
            _state.update { state -> state - urls }
            val removed = pending.filter { it.request.chapterUrl in urls } +
                backgroundPending.filter { it.request.chapterUrl in urls }
            pending.removeAll { it.request.chapterUrl in urls }
            backgroundPending.removeAll { it.request.chapterUrl in urls }
            queued.removeAll { key -> urls.any { key.startsWith("$it\u0000") } }
            memoryCacheChapter.keys
                .filter { memoryCacheChapter[it] in urls }
                .forEach { key ->
                    memoryCache.remove(key)
                    memoryCacheChapter.remove(key)
                }
            urls.forEach { epochs.merge(it, 1, Int::plus) }
            // Snapshot the in-flight set outside its own lock so the lock order
            // stays inflightLock -> queueLock (forget holds only queueLock here).
            removed
        }
        // Cancel first, then prune: the prune must see the chapters that are
        // still running so it never drops their epoch.
        val running = synchronized(inflightLock) {
            urls.forEach { inflight.remove(it)?.cancel() }
            // Forgotten chapters keep their epoch until the prune: a cancelled
            // worker must never see epoch 0 again and publish late results.
            inflight.keys.toSet() + urls
        }
        synchronized(queueLock) { pruneEpochs(epochs, running, EPOCH_LIMIT) }
        // A forced caller is suspended on its outcome; dropping the queue entry
        // without completing it would leave the reader's spinner forever.
        dropped.forEach { it.outcome?.complete(false) }
    }

    private fun chapterHash(url: String): String = url.hashCode().toString(16)

    private fun startWorkerLocked() {
        if (worker?.isActive == true) return
        worker = scope.launch {
            try {
                while (true) {
                    val work = synchronized(queueLock) {
                        val next = pending.removeFirstOrNull()
                            ?: backgroundPending.removeFirstOrNull()
                        next?.let { it to (epochs[it.request.chapterUrl] ?: 0) }
                    } ?: break
                    val entry = work.first
                    val epoch = work.second
                    val request = entry.request
                    val key = translationConfigKey(request)
                    val job = scope.launch(start = CoroutineStart.LAZY) { runRequest(entry, key, epoch) }
                    synchronized(inflightLock) {
                        inflight[request.chapterUrl] = job
                        job.start()
                    }
                    try {
                        job.join()
                    } finally {
                        synchronized(inflightLock) { inflight.remove(request.chapterUrl, job) }
                    }
                }
            } finally {
                // Null the worker before abandoning: a reentrant submit from a
                // completed outcome must be able to start a fresh worker. The
                // defereds are completed after the lock so caller code never
                // runs inside the controller's critical section.
                val abandoned = ArrayList<PendingRequest>()
                synchronized(queueLock) {
                    worker = null
                    if ((pending.isNotEmpty() || backgroundPending.isNotEmpty()) && scope.isActive) {
                        // A record was queued while this worker was stopping:
                        // hand it to a fresh worker instead of dropping it.
                        // Its claim stays with the entry.
                        startWorkerLocked()
                    } else {
                        val remaining = pending.toList() + backgroundPending.toList()
                        pending.clear()
                        backgroundPending.clear()
                        remaining.forEach { entry ->
                            val key = translationConfigKey(entry.request)
                            queued.release(queueKey(entry.request.chapterUrl, key), entry.queueId)
                            abandon(entry)
                            abandoned += entry
                        }
                    }
                }
                abandoned.forEach { it.outcome?.complete(false) }
            }
        }
    }

    private suspend fun runRequest(
        entry: PendingRequest,
        key: String,
        epoch: Int,
    ) {
        val request = entry.request
        fun forgotten(): Boolean = epochOf(request.chapterUrl) != epoch

        // A cancelled scope means the screen is gone: the cancellation must
        // propagate. An inner cancellation (a cancelled cache read) must not
        // leave the chapter in Loading forever - every later submit would be
        // a no-op then.
        suspend fun handleInnerCancellation(cancellation: CancellationException) {
            if (!currentCoroutineContext().isActive) throw cancellation
            EiLog.event(
                "translation",
                "request-cancelled",
                "chapter" to chapterHash(request.chapterUrl),
            )
            if (!forgotten()) fail(request.chapterUrl, key, request.bookUrl)
        }

        try {
            if (forgotten()) return
            if (!entry.force) {
                val disk = cacheRead { cache?.load(request) }
                if (disk != null && !forgotten()) {
                    EiLog.event(
                        "translation",
                        "chapter-cache",
                        "hit" to true,
                        "kind" to "disk",
                        "chapter" to chapterHash(request.chapterUrl),
                        "blocks" to disk.size,
                    )
                    remember(key, request.chapterUrl, disk)
                    rememberTranslationMemory(request, disk)
                    _state.update {
                        it + (request.chapterUrl to ChapterTranslation(
                            status = ChapterTranslationStatus.Ready,
                            translations = disk,
                            configKey = key,
                            bookUrl = request.bookUrl,
                        ))
                    }
                    return
                }
            }
            if (forgotten()) return
            var exceptionReason: String? = null
            val budget = chapterTimeout ?: chapterBudget(effectiveRequestTimeoutSeconds())
            val outcome = try {
                withTimeout(budget) {
                    EiLog.event(
                        "translation",
                        "chapter-cache",
                        "hit" to false,
                        "kind" to "disk",
                        "chapter" to chapterHash(request.chapterUrl),
                    )
                    val requestForEngine = if (entry.translationMemoryHits.isEmpty()) {
                        request
                    } else {
                        request.copy(
                            units = request.units.filter { unit ->
                                unit.id.toIntOrNull() !in entry.translationMemoryHits.keys
                            },
                        )
                    }
                    engine.translateChapter(requestForEngine)
                }
            } catch (timeout: TimeoutCancellationException) {
                if (forgotten()) return
                // Bounded attempt: a normal request persists the failure;
                // a forced one keeps whatever the user already had.
                EiLog.w(
                    "translation",
                    "chapter timeout chapterHash=${chapterHash(request.chapterUrl)} " +
                        "provider=${request.provider.name} " +
                        "timeoutMs=${budget.inWholeMilliseconds}",
                )
                // The same shape as every other failure so one grep finds it.
                EiLog.event(
                    "translation",
                    "chapter-result",
                    "ok" to false,
                    "chapter" to chapterHash(request.chapterUrl),
                    "error" to "timeout ${budget.inWholeMilliseconds}ms",
                )
                handleFailure(
                    entry = entry,
                    key = key,
                    error = null,
                    detail = "timeout ${budget.inWholeMilliseconds}ms",
                )
                return
            } catch (cancellation: CancellationException) {
                handleInnerCancellation(cancellation)
                return
            } catch (error: Exception) {
                EiLog.e("translation", "chapter translation failed", error)
                exceptionReason =
                    "exception ${error::class.simpleName.orEmpty()} ${error.message.orEmpty().take(160)}"
                null
            }
            when (outcome) {
                null -> {
                    if (forgotten()) return
                    EiLog.event(
                        "translation",
                        "chapter-result",
                        "ok" to false,
                        "chapter" to chapterHash(request.chapterUrl),
                        "error" to (exceptionReason ?: "unknown"),
                    )
                    handleFailure(entry, key, null, detail = exceptionReason)
                }
                is Outcome.Ok -> {
                    if (forgotten()) return
                    val completeResult = outcome.value.copy(
                        translations = entry.translationMemoryHits + outcome.value.translations,
                    )
                    // A chunk can come back intact yet untranslated (the model
                    // echoed the source). Saving it would caption source text as
                    // a translation, so a mostly untranslated run fails here and
                    // can be retried; a partial leak is saved and only logged.
                    val quality = assessTranslationQuality(
                        units = request.units,
                        translations = completeResult.translations,
                    )
                    if (quality.mostlyUntranslated) {
                        EiLog.event(
                            "translation",
                            "chapter-result",
                            "ok" to false,
                            "chapter" to chapterHash(request.chapterUrl),
                            "error" to "untranslated ${quality.untranslated}/${quality.total}",
                        )
                        handleFailure(
                            entry = entry,
                            key = key,
                            error = null,
                            detail = "still in source language; " +
                                "${quality.untranslated} of ${quality.total} blocks untranslated",
                        )
                        return
                    }
                    // Prompt-only glossary enforcement is not a guarantee: check
                    // the finished text against the pairs the prompt demanded.
                    val drift = glossaryDrift(
                        sources = request.units.map { it.text },
                        translations = completeResult.translations.values,
                        pairs = glossaryPairsFromPrompt(request.prompt?.text.orEmpty()),
                    )
                    if (drift.isNotEmpty()) {
                        EiLog.event(
                            "translation",
                            "glossary-drift",
                            "chapter" to chapterHash(request.chapterUrl),
                            "terms" to drift.joinToString(","),
                        )
                    }
                    harvestTerms(request.bookUrl, request.source?.value, request.units.map { it.text })
                    rememberTranslationMemory(request, completeResult.translations)
                    // Tokens are billed per request, so a failed chapter never
                    // reaches this point; a cache hit above wrote nothing either.
                    outcome.value.usage?.let { usage ->
                        TranslationUsageStore.record(request.bookUrl, usage)
                        EiLog.event(
                            "translation",
                            "chapter-usage",
                            "chapter" to chapterHash(request.chapterUrl),
                            "tokens" to usage.total,
                        )
                    }
                    // An orphan write (the chapter url no longer resolves to a
                    // row) is logged by the cache itself; here only a missing L2
                    // cache must not read as "saved".
                    val hasCache = cache != null
                    cacheWrite { cache?.save(request, completeResult) }
                    EiLog.event(
                        "translation",
                        "chapter-result",
                        "ok" to true,
                        "chapter" to chapterHash(request.chapterUrl),
                        "blocks" to completeResult.translations.size,
                        "quality" to "${quality.passed}/${quality.total}",
                        // A cache exists here, not "the row was written": an
                        // unresolvable chapter url logs event=chapter-url-miss.
                        "dbCache" to hasCache,
                    )
                    // Publish only while this key still owns the chapter: a
                    // newer config may have taken the screen meanwhile, and the
                    // saved row must not be relabelled under its key. The
                    // request still succeeded, so the caller is not told it
                    // failed (the text is already persisted).
                    val live = _state.value[request.chapterUrl]
                    if (live == null || live.configKey == key) {
                        remember(key, request.chapterUrl, completeResult.translations)
                        _state.update {
                            it + (request.chapterUrl to ChapterTranslation(
                                status = ChapterTranslationStatus.Ready,
                                translations = completeResult.translations,
                                configKey = key,
                                bookUrl = request.bookUrl,
                                glossaryDrift = drift,
                            ))
                        }
                    }
                    entry.outcome?.complete(true)
                }
                is Outcome.Err -> {
                    if (forgotten()) return
                    EiLog.event(
                        "translation",
                        "chapter-result",
                        "ok" to false,
                        "chapter" to chapterHash(request.chapterUrl),
                        "error" to describeFailure(outcome.error),
                    )
                    handleFailure(entry, key, outcome.error)
                }
            }
        } catch (cancellation: CancellationException) {
            // The cache read was cancelled: the chapter must not stay in
            // Loading, or no later submit would ever start.
            handleInnerCancellation(cancellation)
        } finally {
            synchronized(queueLock) {
                queued.release(queueKey(request.chapterUrl, key), entry.queueId)
            }
            entry.outcome?.complete(false)
        }
    }

    private suspend fun handleFailure(
        entry: PendingRequest,
        key: String,
        error: EiError?,
        detail: String? = null,
    ) {
        val request = entry.request
        if (entry.force) {
            // Forced retry: the previous translation wins over a FAILED row.
            // A known different config must not inherit it; an empty state may
            // restore only a row with the same prompt/pipeline (any revision).
            val sameKey = entry.previousKey == key
            val previous = when {
                entry.previousKey == null -> cacheRead { cache?.loadSameConfig(request) }
                sameKey -> entry.previous
                else -> null
            }
            if (previous != null && isCurrent(request.chapterUrl, key)) {
                // Only the text of this exact revision may enter L1: a row
                // loaded by config alone can belong to another revision.
                if (sameKey) remember(key, request.chapterUrl, previous)
                _state.update {
                    it + (request.chapterUrl to ChapterTranslation(
                        status = ChapterTranslationStatus.Ready,
                        translations = previous,
                        configKey = key,
                        bookUrl = request.bookUrl,
                    ))
                }
                return
            }
            fail(request.chapterUrl, key, request.bookUrl, error, detail)
            return
        }
        // A regular retry may fail because the source changed. Keep the usable
        // text of the same prompt on screen but stay Failed, so the badge
        // explains it and the chapter remains retryable. A row made with
        // another prompt is a different translation and must not be shown.
        val previous = cacheRead { cache?.loadSameConfig(request) }
        if (previous == null) {
            cacheWrite { cache?.markFailed(request) }
            fail(request.chapterUrl, key, request.bookUrl, error, detail)
        } else if (isCurrent(request.chapterUrl, key)) {
            _state.update {
                it + (request.chapterUrl to ChapterTranslation(
                    status = ChapterTranslationStatus.Failed,
                    translations = previous,
                    configKey = key,
                    bookUrl = request.bookUrl,
                    failure = failureFor(error),
                    failureDetail = detail ?: error?.let(::describeFailure),
                ))
            }
        }
    }

    private fun failureFor(error: EiError?): ChapterTranslationFailure? = when (error) {
        is TranslationError.LocalNetworkRequired -> ChapterTranslationFailure.LocalNetworkRequired
        is TranslationError.CleartextNotAllowed -> ChapterTranslationFailure.CleartextNotAllowed
        else -> null
    }

    /**
     * One-line cause for the exported log. Without it a failing chapter only
     * showed `ok=false`, so an auth/quota/parse error was indistinguishable from
     * a network one. The shared formatter also feeds the settings provider test.
     */
    private fun describeFailure(error: EiError): String = describeTranslationFailure(error)

    /** Restores or fails a queued entry the worker could not process. */
    private fun abandon(entry: PendingRequest) {
        if (entry.outcome?.isCompleted == true) return
        val request = entry.request
        val key = translationConfigKey(request)
        if (entry.force && entry.previousKey == key && entry.previous != null &&
            isCurrent(request.chapterUrl, key)
        ) {
            remember(key, request.chapterUrl, entry.previous)
            _state.update {
                it + (request.chapterUrl to ChapterTranslation(
                    status = ChapterTranslationStatus.Ready,
                    translations = entry.previous,
                    configKey = key,
                    bookUrl = request.bookUrl,
                ))
            }
        } else {
            fail(request.chapterUrl, key, request.bookUrl)
        }
    }

    private fun fail(
        chapterUrl: String,
        key: String,
        bookUrl: String,
        error: EiError? = null,
        detail: String? = null,
    ) {
        if (!isCurrent(chapterUrl, key)) return
        val failure = when (error) {
            is TranslationError.LocalNetworkRequired -> ChapterTranslationFailure.LocalNetworkRequired
            is TranslationError.CleartextNotAllowed -> ChapterTranslationFailure.CleartextNotAllowed
            else -> null
        }
        _state.update {
            it + (chapterUrl to ChapterTranslation(
                status = ChapterTranslationStatus.Failed,
                translations = emptyMap(),
                configKey = key,
                bookUrl = bookUrl,
                failure = failure,
                failureDetail = detail ?: error?.let(::describeFailure),
            ))
        }
    }

    private fun isCurrent(chapterUrl: String, key: String): Boolean =
        _state.value[chapterUrl]?.configKey == key

    private fun epochOf(chapterUrl: String): Int =
        synchronized(queueLock) { epochs[chapterUrl] ?: 0 }

    private suspend fun <T> cacheRead(block: suspend () -> T?): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        // Cancellation is not a cache miss: the caller must stop, and the
        // worker must not translate a chapter whose load was cancelled.
        throw cancellation
    } catch (error: Exception) {
        EiLog.w("translation", "chapter cache read failed ${error.javaClass.simpleName}")
        null
    }

    private suspend fun cacheWrite(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            EiLog.w("translation", "chapter cache write failed ${error.javaClass.simpleName}")
        }
    }

    private fun lookupTranslationMemory(request: TranslationRequest): Map<Int, String> {
        val source = request.source?.value ?: return emptyMap()
        val promptHash = ChapterTranslationPlanner.promptContentHash(request.prompt)
        val hits = request.units.mapNotNull { unit ->
            val id = unit.id.toIntOrNull() ?: return@mapNotNull null
            val key = translationMemoryKey(
                bookUrl = request.bookUrl,
                source = source,
                target = request.target.value,
                promptHash = promptHash,
                text = unit.text,
            )
            // Rows from before v0.1.25 were keyed with the provider; ask once more
            // so an upgrade does not silently drop the whole memory.
            val hit = TranslationMemory.get(key, request.chapterUrl)
                ?: TranslationMemory.get(
                    legacyTranslationMemoryKey(
                        bookUrl = request.bookUrl,
                        source = source,
                        target = request.target.value,
                        provider = request.provider.name,
                        promptHash = promptHash,
                        text = unit.text,
                    ),
                    request.chapterUrl,
                )
            hit?.let { id to it }
        }.toMap()
        TranslationMemory.flushOwnerChanges()
        return hits
    }

    private fun rememberTranslationMemory(request: TranslationRequest, translations: Map<Int, String>) {
        val source = request.source?.value ?: return
        val promptHash = ChapterTranslationPlanner.promptContentHash(request.prompt)
        request.units.forEach { unit ->
            val id = unit.id.toIntOrNull() ?: return@forEach
            val translated = translations[id] ?: return@forEach
            TranslationMemory.put(
                translationMemoryKey(
                    bookUrl = request.bookUrl,
                    source = source,
                    target = request.target.value,
                    promptHash = promptHash,
                    text = unit.text,
                ),
                translated,
                request.chapterUrl,
                request.bookUrl,
            )
        }
        TranslationMemory.flushOwnerChanges()
    }

    private fun remember(key: String, chapterUrl: String, translations: Map<Int, String>) {
        synchronized(queueLock) {
            memoryCache.remove(key)
            memoryCache[key] = translations
            memoryCacheChapter[key] = chapterUrl
            while (memoryCache.size > CACHE_LIMIT) {
                val oldest = memoryCache.keys.firstOrNull() ?: break
                memoryCache.remove(oldest)
                memoryCacheChapter.remove(oldest)
            }
        }
    }

    private fun queueKey(chapterUrl: String, key: String): String = "$chapterUrl\u0000$key"

    private companion object {
        const val CACHE_LIMIT = 12
        const val EPOCH_LIMIT = 128
    }
}

internal fun translationConfigKey(request: TranslationRequest): String = buildString {
    // The owning book is part of the identity: the same chapter URL under
    // another book must never satisfy this request.
    append(request.bookUrl)
    append('|')
    append(request.chapterUrl)
    append('|')
    append(request.provider.name)
    append('|')
    append(request.source?.value)
    append('|')
    append(request.target.value)
    append('|')
    // The glossary is prompt content, not identity: auto-harvest grows it after
    // every chapter, and keying on it dropped finished text back to the source.
    append(ChapterTranslationPlanner.promptIdentity(request.prompt))
    append('|')
    append(request.revision.sourceHash)
    append('|')
    append(request.revision.pipelineVersion)
}

/**
 * The prompt actually sent for a chapter: the global one by default, or the
 * novel prompt either replacing it or appended to it.
 */
internal fun composePrompt(
    base: String,
    override: String,
    append: Boolean,
    glossary: List<dev.eireader.app.features.settings.data.GlossaryTerm> = emptyList(),
    targetLanguage: String? = null,
): PromptSpec? {
    val activeGlossary = glossary.filter { it.enabled && it.source.isNotBlank() && it.target.isNotBlank() }
    val glossarySection = if (activeGlossary.isNotEmpty()) {
        ChapterTranslationPlanner.GLOSSARY_MARKER + "\n" +
            "GLOSSARY (mandatory; match source terms case-insensitively and preserve each target spelling exactly):\n" +
            activeGlossary.joinToString("\n") { "\"${it.source}\" → \"${it.target}\"" }
    } else ""

    val promptText = when {
        override.isBlank() -> base.trim()
        append && base.isNotBlank() -> base.trim() + "\n\n" + override.trim()
        else -> override.trim()
    }
    val completeText = when {
        promptText.isNotBlank() -> promptText + glossarySection
        activeGlossary.isNotEmpty() -> defaultTranslationPromptTemplate() + glossarySection
        else -> ""
    }
    val isIndonesianTarget =
        targetLanguage?.substringBefore('-')?.equals("id", ignoreCase = true) == true
    return when {
        completeText.isNotBlank() -> PromptSpec(
            text = completeText,
            version = ChapterTranslationPlanner.PROMPT_VERSION,
        )
        isIndonesianTarget -> PromptSpec(text = "", version = ChapterTranslationPlanner.PROMPT_VERSION)
        else -> null
    }
}
