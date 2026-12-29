package dev.eireader.feature.reader.api

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.reader.document.ReaderChapter
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.app.features.reader.document.ReadingAnchor
import dev.eireader.core.log.EiLog
import dev.eireader.feature.reader.ChapterLoadStatus
import dev.eireader.feature.reader.R
import dev.eireader.feature.reader.session.ReaderSessionState
import dev.eireader.feature.reader.session.ReaderSessionStore
import dev.eireader.feature.reader.session.RestorePhase
import dev.eireader.feature.reader.session.TtsChapterCoordinator
import dev.eireader.feature.tts.TtsState
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.R as TtsR
import kotlinx.coroutines.delay

/** Re-parses the open chapter when original or translation cleanup rules change. */
@Composable
internal fun ReaderRulesReloadEffects(
    graph: ReaderUiGraph,
    store: ReaderSessionStore,
    bookUrl: String,
    ttsActive: Boolean,
) {
    // Original-stage cleanup rules changed: re-parse the open chapter so the
    // screen and TTS do not keep showing/speaking the old text. Translation
    // rules need no reload — the translation port recomputes on its revision.
    val rulesOriginalRevision by graph.rules.originalRevision.collectAsState()
    var seenRulesRevision by remember(bookUrl) { mutableStateOf(rulesOriginalRevision) }
    LaunchedEffect(rulesOriginalRevision) {
        if (rulesOriginalRevision == seenRulesRevision) return@LaunchedEffect
        seenRulesRevision = rulesOriginalRevision
        if (ttsActive) graph.tts.stop()
        // The re-parse changes the chapter's config key, so the cached entry no
        // longer matches and stays hidden; queue the translation here or it is
        // never requested again for this document.
        reloadActiveChapterForRules(store, graph.translation, bookUrl)
    }
    // Translation-only text is built from translated blocks, so translation
    // cleanup rules need a rebuild too: the port cannot recompute a document
    // that no longer has its original blocks.
    val rulesTranslationRevision by graph.rules.revision.collectAsState()
    var seenTranslationRulesRevision by remember(bookUrl) {
        mutableStateOf(rulesTranslationRevision)
    }
    LaunchedEffect(rulesTranslationRevision) {
        if (rulesTranslationRevision == seenTranslationRulesRevision) return@LaunchedEffect
        seenTranslationRulesRevision = rulesTranslationRevision
        val state = store.state.value
        if (state.documents[state.activeChapterIndex]?.translationOnly == true) {
            store.reloadActiveChapter(allowTranslationOnly = true)
        }
    }
}

/** Auto-hides the reader menu unless a drag, failure or busy retranslation holds it. */
@Composable
internal fun ReaderChromeAutoHideEffect(
    chromeVisible: Boolean,
    panelOpen: Boolean,
    ttsStatus: TtsStatus,
    ttsSessionActive: Boolean,
    mangaDragging: Boolean,
    autoScrollPillDragging: Boolean,
    retranslatingChapters: Set<Int>,
    activeChapterIndex: Int,
    onHideChrome: () -> Unit,
) {
    LaunchedEffect(
        chromeVisible,
        panelOpen,
        ttsStatus,
        ttsSessionActive,
        mangaDragging,
        autoScrollPillDragging,
        retranslatingChapters,
        activeChapterIndex,
    ) {
        // A failed speaker keeps its retry affordance visible instead of
        // disappearing with the rest of the auto-hidden chrome. Otherwise the
        // menu always auto-hides, independent of the floating-player option.
        // A scrub or a speed-slider drag holds it open; hiding would dispose
        // the slider and leave the reader thinking a drag is still active. A
        // running re-translation keeps its busy icon reachable: the request can
        // take minutes and the page shows no other progress.
        if (chromeVisible && !panelOpen && ttsStatus != TtsStatus.Failed &&
            !mangaDragging && !autoScrollPillDragging &&
            activeChapterIndex !in retranslatingChapters
        ) {
            delay(3500)
            onHideChrome()
        }
    }
}

/** Pauses the session when the activity stops and resumes it when TTS is idle. */
@Composable
internal fun rememberReaderResumed(
    lifecycleOwner: LifecycleOwner,
    ttsActive: Boolean,
    onStopped: () -> Unit,
    onStarted: () -> Unit,
    onDisposed: () -> Unit,
): Boolean {
    var readerResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    val currentTtsActive by rememberUpdatedState(ttsActive)
    val currentOnStopped by rememberUpdatedState(onStopped)
    val currentOnStarted by rememberUpdatedState(onStarted)
    val currentOnDisposed by rememberUpdatedState(onDisposed)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    readerResumed = false
                    currentOnStopped()
                }
                Lifecycle.Event.ON_START -> {
                    readerResumed = true
                    if (!currentTtsActive) currentOnStarted()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            // Activity recreation must not kill playback; explicit Back and the
            // manga switch call the coordinator instead.
            currentOnDisposed()
        }
    }
    return readerResumed
}

/** Leaving the novel reader stops the TTS hand-off before the page disposes. */
@Composable
internal fun ReaderMangaStopsTtsEffect(
    graph: ReaderUiGraph,
    isManga: Boolean,
) {
    LaunchedEffect(isManga) {
        if (isManga) {
            graph.ttsCoordinator.stop()
            graph.stopTtsSession()
        }
    }
}

/** Keeps the reading-session tracker in sync with TTS ownership. */
@Composable
internal fun ReaderTtsSessionTrackerEffect(
    graph: ReaderUiGraph,
    store: ReaderSessionStore,
    bookUrl: String,
    ttsActive: Boolean,
    activeChapterIndex: Int,
    restorePhase: RestorePhase,
) {
    LaunchedEffect(ttsActive, activeChapterIndex) {
        if (ttsActive) {
            store.pauseSession()
            graph.ttsSessionTracker?.start(bookUrl, activeChapterIndex)
        } else {
            graph.ttsSessionTracker?.stop()
            if (restorePhase == RestorePhase.Ready) store.resumeSession()
        }
    }
}

/** Warms translated book metadata and chapter titles while the book is open. */
@Composable
internal fun ReaderMetadataWarmEffect(
    graph: ReaderUiGraph,
    bookUrl: String,
    metadataConfig: String?,
    bookTitle: String?,
    chapterCount: Int,
    chapters: List<ReaderChapter>,
    chapterTitlesEnabled: Boolean?,
) {
    // In FULL mode the reader warms the book's chapter titles itself, so the
    // chrome and the in-content header read translated even when the reader was
    // entered straight from "continue reading" without visiting the book page.
    LaunchedEffect(
        bookUrl,
        metadataConfig,
        bookTitle,
        chapterCount,
        chapterTitlesEnabled,
    ) {
        if (metadataConfig == null) return@LaunchedEffect
        val title = bookTitle.orEmpty()
        if (title.isBlank()) return@LaunchedEffect
        graph.translation.hydrateMetadata(bookUrl)
        graph.translation.submitChapterTitles(
            bookUrl = bookUrl,
            title = title,
            chapters = chapters.map { it.index to it.title },
        )
    }
}

/** Warms the translation window around the visible manga page. */
@Composable
internal fun ReaderMangaPrefetchEffect(
    graph: ReaderUiGraph,
    state: ReaderSessionState,
    isManga: Boolean,
    mangaDragging: Boolean,
    mangaPage: Int,
    activeChapterUrl: String?,
    mangaPages: List<ReaderBlock>,
    mangaSettingsKey: String,
    nextChapterIndex: Int?,
    nextMangaPages: List<ReaderBlock>,
) {
    LaunchedEffect(
        isManga,
        state.restorePhase,
        mangaDragging,
        mangaPage,
        activeChapterUrl,
        mangaPages,
        mangaSettingsKey,
        nextChapterIndex,
        nextMangaPages,
    ) {
        if (!isManga || state.restorePhase != RestorePhase.Ready || mangaDragging) {
            return@LaunchedEffect
        }
        val chapterUrl = activeChapterUrl ?: return@LaunchedEffect
        val bookUrl = state.book?.bookUrl.orEmpty()
        // Prefetch needs the next chapter's identity even before its document is loaded.
        val next = nextChapterIndex?.let { idx -> state.chapters.firstOrNull { it.index == idx } }
        graph.onMangaPageVisible(
            bookUrl = bookUrl,
            chapterIndex = state.activeChapterIndex,
            chapterUrl = chapterUrl,
            pageUrls = mangaPages.map { it.imageRef.orEmpty() },
            index = mangaPage,
            nextChapterIndex = next?.index,
            nextChapterUrl = next?.chapterUrl,
            nextPageUrls = nextMangaPages.map { it.imageRef.orEmpty() },
        )
    }
}

/** Moves a paused TTS cursor when the reader changes chapter inside the same book. */
@Composable
internal fun ReaderTtsFollowEffect(
    graph: ReaderUiGraph,
    state: ReaderSessionState,
    sessionCaptured: Boolean,
    handoffInProgress: Boolean,
    ttsStatus: TtsStatus,
    ttsSource: (ReaderDocument) -> TtsTextSource,
) {
    LaunchedEffect(
        state.activeChapterIndex,
        state.documents[state.activeChapterIndex]?.chapterUrl,
        state.restorePhase,
        sessionCaptured,
        handoffInProgress,
        // Pause after the reader moved on: the chapter keys did not change, so
        // without the status the paused cursor never catches up.
        ttsStatus,
    ) {
        // Wait for the restore candidate to be copied into memory: stop()
        // clears the persisted slot, and must not erase it before that.
        if (!sessionCaptured) return@LaunchedEffect
        // A recreate reopens the session and briefly has no document for the
        // active index; that is not a manual chapter change.
        if (state.restorePhase != RestorePhase.Ready) return@LaunchedEffect
        val document = state.documents[state.activeChapterIndex] ?: return@LaunchedEffect
        // The coordinator owns the hand-off; a chapter change it caused must
        // not stop the speech it is about to restart. The key re-runs when the
        // hand-off finishes, so a manual change during it is still caught.
        if (handoffInProgress) return@LaunchedEffect
        val status = graph.tts.state.value.status
        val spokenUrl = graph.tts.state.value.blockId?.chapterUrl
        val follow = pausedFollowAction(
            status = status,
            spokenChapterUrl = spokenUrl,
            visibleChapterUrl = document.chapterUrl,
            bookChapterUrls = state.chapters.map { it.chapterUrl },
        )
        EiLog.event(
            "tts",
            "paused-follow",
            "action" to follow.name.lowercase(),
            "status" to status.name.lowercase(),
            "visible" to document.chapterIndex,
            "spoken" to (state.chapters.firstOrNull { it.chapterUrl == spokenUrl }?.index ?: -1),
            "active" to state.activeChapterIndex,
        )
        if (follow == PausedFollow.Seek) {
            // shortcut: block-level blank check; the chunker can still refuse
            // exotic documents. Nothing speakable would turn the pause into a
            // Failed session, so the old cursor stays.
            if (document.blocks.none { it.original.isNotBlank() }) {
                EiLog.event("tts", "paused-follow-skip", "reason" to "no-speakable-block")
                return@LaunchedEffect
            }
            // A paused session follows the user's chapter instead of dying
            // there: move only the cursor, keep Paused and start no speech.
            // The cursor lands on the block the reader sees, not on block 0:
            // the feed follows the highlight, so block 0 would yank the page.
            val visible = state.anchor?.takeIf { it.chapterUrl == document.chapterUrl }
            val source = ttsSource(document)
            EiLog.event(
                "tts",
                "follow-paused-chapter",
                "chapter" to document.chapterIndex,
                "block" to (visible?.blockId?.index ?: 0),
            )
            graph.tts.seekToBlock(
                document = document,
                translations = source.translations,
                blockIndex = visible?.blockId?.index ?: 0,
                charOffset = visible?.charOffset ?: 0,
                language = source.language,
            )
        } else if (follow == PausedFollow.Stop) {
            graph.tts.stop()
        }
    }
}

/** Translates every chapter the feed can currently show once a pair is active. */
@Composable
internal fun ReaderTranslationEnsureEffect(
    graph: ReaderUiGraph,
    mode: ReaderTranslationMode?,
    bookUrl: String,
    state: ReaderSessionState,
    nextChapterIndex: Int?,
    expectedConfigKeys: Map<String, String>,
    translations: Map<String, ReaderChapterTranslation>,
) {
    // Enabling translation (or changing the pair) must translate everything the
    // feed can show now, not on the next navigation. A chapter scrolled into
    // view is loaded by ensureNext/ensurePrevious without becoming active, so
    // keying on activeDocument alone leaves it untranslated until reopened.
    // Submits dedupe, so the chapter load path stays the only request owner on
    // a plain open.
    LaunchedEffect(mode, bookUrl, state.documents, state.activeChapterIndex, nextChapterIndex) {
        if (mode?.hasPair != true) return@LaunchedEffect
        translationEnsureTargets(
            activeChapterIndex = state.activeChapterIndex,
            loadedChapterIndices = state.documents.keys,
            nextChapterIndex = nextChapterIndex,
        ).forEach { index ->
            val document = state.documents[index] ?: return@forEach
            val expected = expectedConfigKeys[document.chapterUrl]
            val entry = translations[document.chapterUrl]
            // Already requested for this exact parse: don't re-hash the whole
            // chapter on every document-map change. Failed stays put until an
            // explicit retranslate, and Loading is already in the queue.
            val settled = entry != null && expected != null &&
                entry.configKey == expected &&
                (entry.status == ReaderTranslationStatus.Ready ||
                    entry.status == ReaderTranslationStatus.Loading ||
                    (entry.status == ReaderTranslationStatus.Failed &&
                        index != state.activeChapterIndex))
            if (!settled) {
                graph.translation.ensureChapter(bookUrl, index, document)
            }
        }
    }
}

/** Surfaces chapter hand-off outcomes from the TTS coordinator as toasts. */
@Composable
internal fun ReaderTtsCoordinatorEventsEffect(graph: ReaderUiGraph) {
    val context = LocalContext.current
    // The coordinator owns the chapter hand-off; the screen only reports its
    // user-visible outcomes.
    LaunchedEffect(graph.ttsCoordinator) {
        graph.ttsCoordinator.events.collect { event ->
            when (event) {
                TtsChapterCoordinator.Event.EndOfBook ->
                    Toast.makeText(
                        context,
                        R.string.rd_tts_end_of_book,
                        Toast.LENGTH_SHORT,
                    ).show()
                is TtsChapterCoordinator.Event.Failed ->
                    Toast.makeText(context, TtsR.string.rd_tts_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** Persists the spoken anchor so reading position follows TTS. */
@Composable
internal fun ReaderTtsAnchorSaveEffect(
    store: ReaderSessionStore,
    state: ReaderSessionState,
    ttsState: TtsState,
) {
    // TTS follows spoken units, not every word range, so saving stays debounced.
    LaunchedEffect(ttsState.status, ttsState.currentChunk, ttsState.blockId) {
        if (ttsState.status != TtsStatus.Playing && ttsState.status != TtsStatus.Paused) {
            return@LaunchedEffect
        }
        val blockId = ttsState.blockId ?: return@LaunchedEffect
        if (state.chapters.none { it.chapterUrl == blockId.chapterUrl }) return@LaunchedEffect
        store.adoptAnchor(
            ReadingAnchor(
                chapterUrl = blockId.chapterUrl,
                blockId = blockId,
                charOffset = ttsState.rangeStart,
                sentenceIndex = ttsState.sentenceIndex,
            ),
        )
    }
}

/** Shows one failure and one glossary-drift toast per chapter/result. */
@Composable
internal fun ReaderTranslationToastEffects(
    activeChapterUrl: String,
    activeTranslation: ReaderChapterTranslation?,
    failedSuffix: String,
) {
    val context = LocalContext.current
    // A failed chapter explains itself once. The badge stays a short label, so
    // an auth/quota/timeout cause would otherwise live only in the exported log.
    var failureToastShown by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(activeChapterUrl, activeTranslation?.status, activeTranslation?.failureDetail) {
        val detail = activeTranslation
            ?.takeIf { it.status == ReaderTranslationStatus.Failed }
            ?.failureDetail
            ?: return@LaunchedEffect
        if (failureToastShown[activeChapterUrl] == detail) return@LaunchedEffect
        failureToastShown = failureToastShown + (activeChapterUrl to detail)
        Toast.makeText(context, "$failedSuffix: $detail", Toast.LENGTH_LONG).show()
    }
    // Glossary drift is silent otherwise: the prompt asked for these terms, so
    // one warning per chapter is enough to act on. Keyed by the term list, so a
    // retranslation with the same result does not repeat it.
    val glossaryDriftFormat = LocalResources.current.getString(R.string.rd_glossary_drift_toast)
    var driftToastShown by remember { mutableStateOf(emptyMap<String, String>()) }
    LaunchedEffect(activeChapterUrl, activeTranslation?.status, activeTranslation?.glossaryDrift) {
        val drift = activeTranslation
            ?.takeIf { it.status == ReaderTranslationStatus.Ready }
            ?.glossaryDrift
            ?.takeIf { it.isNotEmpty() }
            ?: return@LaunchedEffect
        val key = drift.joinToString(", ")
        if (driftToastShown[activeChapterUrl] == key) return@LaunchedEffect
        driftToastShown = driftToastShown + (activeChapterUrl to key)
        Toast.makeText(context, glossaryDriftFormat.format(key), Toast.LENGTH_LONG).show()
    }
}
