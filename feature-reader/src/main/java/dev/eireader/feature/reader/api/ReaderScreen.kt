package dev.eireader.feature.reader.api

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpace
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.app.features.reader.document.ReadingAnchor
import dev.eireader.app.features.reader.document.mangaPages
import dev.eireader.app.features.reader.document.pageIndexForAnchor
import dev.eireader.core.log.EiLog
import dev.eireader.feature.reader.ChapterLoadStatus
import dev.eireader.feature.reader.MangaFeedPage
import dev.eireader.feature.reader.MangaFeedPlanner
import dev.eireader.feature.reader.MangaReaderStyle
import dev.eireader.feature.reader.MangaReadingMode
import dev.eireader.feature.reader.R
import dev.eireader.feature.reader.ReaderMode
import dev.eireader.feature.reader.ReaderBackgroundScrimAlpha
import dev.eireader.feature.reader.ReaderPalette
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.SavedReading
import dev.eireader.feature.reader.session.ReaderSessionState
import dev.eireader.feature.reader.session.ReaderSessionStore
import dev.eireader.feature.reader.session.RestorePhase
import dev.eireader.feature.reader.session.TtsChapterCoordinator
import dev.eireader.feature.reader.ui.ReaderAutoscrollEffect
import dev.eireader.feature.reader.ui.ReaderBackAction
import dev.eireader.feature.reader.ui.ReaderChrome
import dev.eireader.feature.reader.ui.ReaderChromeColors
import dev.eireader.feature.reader.ui.ReaderFeed
import dev.eireader.feature.reader.ui.ReaderFullscreenEffect
import dev.eireader.feature.reader.ui.MangaScrubberState
import dev.eireader.feature.reader.ui.ReaderMangaPager
import dev.eireader.feature.reader.ui.ReaderPaged
import dev.eireader.feature.reader.ui.ReaderPanel
import dev.eireader.feature.reader.ui.ReaderPanelHost
import dev.eireader.feature.reader.ui.ReaderStyleAssetTracker
import dev.eireader.feature.reader.ui.ReaderStylePreviewState
import dev.eireader.feature.reader.ui.releaseReplacedStyleAssets
import dev.eireader.feature.reader.ui.ReaderTap
import dev.eireader.feature.reader.ui.SelectionActions
import dev.eireader.feature.reader.ui.readerBackAction
import dev.eireader.feature.reader.ui.awaitReaderTap
import dev.eireader.feature.reader.ui.menuTapToggles
import dev.eireader.feature.reader.ui.canProcessText
import dev.eireader.feature.reader.ui.openProcessText
import dev.eireader.feature.reader.ui.openShareText
import dev.eireader.feature.reader.ui.openWebSearch
import dev.eireader.feature.reader.ui.readerBottomPaddingDp
import dev.eireader.feature.reader.ui.readerTopPaddingDp
import dev.eireader.feature.reader.ui.restoreReaderBarsNow
import dev.eireader.feature.reader.ui.shouldShowTtsMiniPlayer
import dev.eireader.feature.tts.R as TtsR
import dev.eireader.feature.tts.TtsLanguage
import dev.eireader.feature.tts.TtsPlayerText
import dev.eireader.feature.tts.TtsSession
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.api.TtsHighlight
import dev.eireader.feature.tts.ttsSentencePreviewInfo
import dev.eireader.feature.tts.ui.TtsFloatingPlayer
import dev.eireader.feature.tts.ui.TtsMiniPlayer
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    bookUrl: String,
    startChapterIndex: Int,
    restoreSaved: Boolean,
    // True when opened from a "Listen" shortcut: start TTS once the first
    // chapter document is ready, at the restored anchor.
    startTtsOnOpen: Boolean = false,
    // True when the composable is restored after process death: the saved
    // anchor then wins over the chapter the route was first opened on.
    reopened: Boolean = false,
    onBack: () -> Unit,
    onOpenRegex: (String) -> Unit,
    /** Term-replacement destination prefilled with the selected text. */
    onOpenTermReplace: ((novelUrl: String, term: String) -> Unit)? = null,
    onOpenWebView: (url: String, title: String) -> Unit,
    // Login/auth link from a typed plugin failure. Defaults to the shared
    // in-app WebView so the clearance lands in the same cookie store.
    onOpenAuthUrl: (url: String) -> Unit = { url -> onOpenWebView(url, "") },
    // User-initiated CF/DDoS-Guard solve from a failed chapter. Null hides the
    // action; the host wires it to the shared visible solver.
    onSolveChallenge: (suspend (url: String?, host: String?) -> Boolean)? = null,
    graph: ReaderUiGraph,
    translationPanel: @Composable (bookUrl: String, isManga: Boolean, onDismiss: () -> Unit) -> Unit,
) {
    val store: ReaderSessionStore = graph.session
    val state by store.state.collectAsState()
    val config by graph.config.config.collectAsState()
    val translations by graph.translation.state.collectAsState()
    val retranslatingChapters = remember { mutableStateOf(emptySet<Int>()) }
    val metadata by graph.translation.metadata.collectAsState()
    val ttsState by graph.tts.state.collectAsState()
    val ttsSettings by graph.tts.settings.collectAsState()
    val ttsCapabilities by graph.tts.capabilities.collectAsState()
    val handoffInProgress by graph.ttsCoordinator.handoffInProgress.collectAsState()
    val ttsActive = ttsState.status == TtsStatus.Playing ||
        ttsState.status == TtsStatus.Loading
    val ttsErrorMessage = when (ttsState.message) {
        "TTS unavailable" -> stringResource(TtsR.string.rd_tts_unavailable)
        "Nothing to read" -> stringResource(TtsR.string.rd_tts_nothing)
        else -> stringResource(TtsR.string.rd_tts_failed)
    }
    val currentTtsActive by rememberUpdatedState(ttsActive)
    val committedStyle = config.style.sanitized()
    var stylePreview by remember { mutableStateOf(ReaderStylePreviewState(committedStyle)) }
    // Files imported while the Style sheet is open; cleaned up on Save/Cancel.
    val styleAssets = remember { ReaderStyleAssetTracker() }
    LaunchedEffect(committedStyle) {
        if (stylePreview.preview == null) {
            stylePreview = ReaderStylePreviewState(committedStyle)
        }
    }
    val style = stylePreview.effective
    val mangaStyle = config.mangaStyle.sanitized()
    // Active paragraph is always marked while TTS has a cursor; the optional
    // word range follows the style switch.
    val ttsHighlight = remember(
        ttsState.blockId,
        ttsState.rangeStart,
        ttsState.rangeEnd,
        style.highlightColor,
        style.paragraphHighlightColor,
        ttsState.translated,
        style.ttsHighlight,
    ) {
        ttsState.blockId?.let { blockId ->
            TtsHighlight(
                blockId = blockId,
                start = ttsState.rangeStart,
                end = ttsState.rangeEnd,
                colorArgb = style.highlightColor,
                paragraphColorArgb = style.paragraphHighlightColor,
                translated = ttsState.translated,
                rangeEnabled = style.ttsHighlight,
            )
        }
    }
    val autoTheme = style.backgroundId == "auto"
    val background = ReaderPalette.background(style.backgroundId)
    // "Auto" follows the app theme; the original style still goes to the
    // panels so picking a color or swatch keeps saving the user's choice.
    val pageBackground =
        if (autoTheme) MaterialTheme.colorScheme.background else Color(background.backgroundArgb)
    val displayStyle = if (autoTheme && style.textColor == null) {
        style.copy(
            textColor = MaterialTheme.colorScheme.onBackground.toArgb().toLong() and 0xFFFFFFFFL,
        )
    } else {
        style
    }
    val backgroundImage = remember(style.backgroundImagePath) {
        style.backgroundImagePath?.let(::File)?.takeIf { it.isFile }
    }
    val textColor = Color(displayStyle.effectiveTextColor())
    val chromeColors = remember(pageBackground, textColor) {
        ReaderChromeColors.from(pageBackground, textColor)
    }
    val scope = rememberCoroutineScope()
    // The app owns the solver; the reader only retries the chapter that failed.
    val solveChallenge: ((Int, String?, String?) -> Unit)? = onSolveChallenge?.let { solve ->
        { index, url, host ->
            scope.launch {
                if (solve(url, host)) store.retry(index)
            }
        }
    }
    val context = LocalContext.current
    // Selection actions: the reader is the only place that knows the open book,
    // so the menu handlers are bound here and handed down as one value.
    val dictionaryAvailable = remember(context) { canProcessText(context) }
    val selectionActions = remember(context, bookUrl, onOpenTermReplace, dictionaryAvailable) {
        SelectionActions(
            onSearch = { text -> openWebSearch(context, text) },
            onReplace = onOpenTermReplace?.let { open ->
                { text: String -> open(bookUrl, text) }
            },
            onShare = { text -> openShareText(context, text) },
            onDictionary = if (dictionaryAvailable) {
                { text -> openProcessText(context, text) }
            } else {
                null
            },
        )
    }
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var panel by remember { mutableStateOf<ReaderPanel?>(null) }
    val cancelStylePreview: () -> Unit = {
        // Every file imported during the preview is discarded; the persisted
        // font/background are never in the tracker, so they stay untouched.
        styleAssets.discardAll(graph.assets)
        stylePreview = stylePreview.cancel()
    }
    // Any panel-close path (BackHandler, Focus, dismiss) must drop a pending
    // style preview; otherwise it would stay applied and suppress anchor saves.
    LaunchedEffect(panel) {
        if (panel != ReaderPanel.Style && stylePreview.preview != null) {
            cancelStylePreview()
        }
    }
    val mangaScrubber = remember { MangaScrubberState() }
    // Bumped by the player's Focus action; the feed/pager scrolls to the
    // spoken block even when it did not change since the last follow.
    var ttsFocusToken by rememberSaveable { mutableStateOf(0) }
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    // Autoscroll is a session switch: speed is persisted in ReaderStyle, but
    // starting it is a deliberate per-chapter action.
    var autoScrollEnabled by rememberSaveable { mutableStateOf(false) }
    var autoScrollTouching by remember { mutableStateOf(false) }
    // A speed drag holds the chrome open: hiding it would dispose the slider
    // under the finger and leave the page moving.
    var autoScrollPillDragging by remember { mutableStateOf(false) }
    val ttsSessionActive = ttsState.status == TtsStatus.Playing ||
        ttsState.status == TtsStatus.Loading ||
        ttsState.status == TtsStatus.Paused
    // While speech runs, a stale feed scroll from the previous chapter must not
    // pull the session (and the guard) back. The TTS effect still adopts its own
    // chapter and within-chapter offsets. A paused session is not speech: it
    // follows the reader, so its anchor must land — dropping it froze the active
    // chapter and left the visible one without a translation request.
    // A dropped anchor is otherwise silent: when the visible chapter never
    // becomes active, this line is the only evidence why.
    var loggedAnchorDrop by remember { mutableStateOf("") }
    var loggedAnchorAccept by remember { mutableStateOf("") }
    val onReaderAnchor: (ReadingAnchor, Int) -> Unit = { anchor, offset ->
        // A style preview reflows the page; persisting the reflowed anchor
        // would lose the pre-preview reading position.
        if (stylePreview.preview == null) {
            // Live controller values: the collected state can lag a pause by a
            // frame, and the guard must not decide on a stale status.
            val liveStatus = graph.tts.state.value.status
            val spokenUrl = graph.tts.state.value.blockId?.chapterUrl
            val guardsCursor = ttsGuardsReaderAnchor(liveStatus)
            if (shouldApplyReaderAnchor(
                    ttsOwnsCursor = guardsCursor,
                    handoffInProgress = handoffInProgress,
                    spokenChapterUrl = spokenUrl,
                    anchorChapterUrl = anchor.chapterUrl,
                )
            ) {
                if (loggedAnchorAccept != anchor.chapterUrl) {
                    loggedAnchorAccept = anchor.chapterUrl
                    EiLog.event(
                        "reader",
                        "anchor-accept",
                        "chapter" to (state.chapters.firstOrNull { it.chapterUrl == anchor.chapterUrl }?.index ?: -1),
                        "spoken" to (state.chapters.firstOrNull { it.chapterUrl == spokenUrl }?.index ?: -1),
                        "guard" to guardsCursor,
                        "status" to liveStatus.name.lowercase(),
                    )
                }
                loggedAnchorDrop = ""
                store.onAnchorChanged(anchor, offset)
            } else if (loggedAnchorDrop != anchor.chapterUrl) {
                loggedAnchorDrop = anchor.chapterUrl
                // A later accept of the same chapter is a new decision.
                loggedAnchorAccept = ""
                EiLog.event(
                    "reader",
                    "anchor-drop",
                    "reason" to if (handoffInProgress) "handoff" else "tts-cursor",
                    "chapter" to (state.chapters.firstOrNull { it.chapterUrl == anchor.chapterUrl }?.index ?: -1),
                    "spoken" to (state.chapters.firstOrNull { it.chapterUrl == spokenUrl }?.index ?: -1),
                    "active" to state.activeChapterIndex,
                    "status" to liveStatus.name.lowercase(),
                )
            }
        }
    }
    // Captured before store.open() writes a newer reading position, so the
    // stale check compares against the previous session, not this open.
    var restoreSession by remember(bookUrl) { mutableStateOf<TtsSession?>(null) }
    var sessionCaptured by remember(bookUrl) { mutableStateOf(false) }

    LaunchedEffect(bookUrl, startChapterIndex, restoreSaved) {
        if (!sessionCaptured) {
            val progress = graph.positions.load(bookUrl)
            // A live controller already holds the session; restoring the
            // persisted copy here would pause playback on Activity recreation.
            val liveTts = graph.tts.state.value.blockId != null &&
                graph.tts.state.value.status != TtsStatus.Idle &&
                graph.tts.state.value.status != TtsStatus.Failed
            restoreSession = if (liveTts) {
                null
            } else {
                graph.ttsSessions.load()?.takeIf { session ->
                    session.bookUrl == bookUrl && isFreshTtsSession(session, progress)
                }
            }
            sessionCaptured = true
        }
        // Always honor the chapter computed by the caller (Continue uses
        // ReaderOpenResolver, rows pass their exact index). `restoreSaved`
        // only controls restoring the saved offset inside that chapter; the
        // old null target re-resolved a stale saved chapter and could open a
        // different chapter than the Continue label.
        store.open(
            bookUrl = bookUrl,
            requestedChapterIndex = startChapterIndex,
            restoreSaved = restoreSaved,
            reopened = reopened,
        )
    }

    ReaderRulesReloadEffects(graph, store, bookUrl, ttsActive)

    // A drag can end by the chrome closing under the finger (an outside tap
    // with a second finger), where no change-finished callback arrives. Never
    // leave the pill reported as dragging: it would disable auto-hide forever.
    LaunchedEffect(chromeVisible) {
        if (!chromeVisible) autoScrollPillDragging = false
    }
    ReaderChromeAutoHideEffect(
        chromeVisible = chromeVisible,
        panelOpen = panel != null,
        ttsStatus = ttsState.status,
        ttsSessionActive = ttsSessionActive,
        mangaDragging = mangaScrubber.dragging,
        autoScrollPillDragging = autoScrollPillDragging,
        retranslatingChapters = retranslatingChapters.value,
        activeChapterIndex = state.activeChapterIndex,
        onHideChrome = { chromeVisible = false },
    )

    val readerResumed = rememberReaderResumed(
        lifecycleOwner = lifecycleOwner,
        ttsActive = ttsActive,
        onStopped = { store.pauseSession() },
        onStarted = { store.resumeSession() },
        onDisposed = { store.flush() },
    )

    // Bars come back before the pop, not after it: the shell's Scaffold must
    // already see the real insets while the reader is leaving. The fullscreen
    // effect keeps its onDispose restore as the fallback for paths that skip
    // these buttons (route replacement, process teardown).
    val exitReader: () -> Unit = {
        restoreReaderBarsNow(context)
        // A paused session outlives Back so Continue can resume it; audio that
        // is still running must not keep playing behind the shell.
        if (shouldStopTtsOnExit(graph.tts.state.value.status)) graph.ttsCoordinator.stop()
        graph.stopTtsSession()
        // Leaving the reader stops only the chapter it left; bookshelf "translate all"
        // jobs for other chapters must keep running.
        graph.cancelMangaChapter(state.documents[state.activeChapterIndex]?.chapterUrl.orEmpty())
        onBack()
    }

    // Back peels the nearest layer first: sheet, then reader menu, then exit.
    BackHandler {
        when (readerBackAction(panelOpen = panel != null, chromeVisible = chromeVisible)) {
            ReaderBackAction.ClosePanel -> panel = null
            ReaderBackAction.HideChrome -> chromeVisible = false
            ReaderBackAction.Exit -> {
                store.flush()
                exitReader()
            }
        }
    }

    val activeDocument = state.documents[state.activeChapterIndex]
    val activeIsTranslationOnly = activeDocument?.translationOnly == true
    val isManga = state.book?.isManga == true
    val mangaPages = remember(activeDocument, isManga) {
        if (isManga) activeDocument?.mangaPages().orEmpty() else emptyList()
    }
    // The webtoon is one endless strip: the active chapter plus whatever
    // neighbour is loaded, so scrolling continues across chapter seams.
    val mangaFeed = remember(isManga, state.documents, state.chapters, state.activeChapterIndex) {
        if (isManga) {
            MangaFeedPlanner.plan(state.chapters, state.documents, state.activeChapterIndex)
        } else {
            emptyList()
        }
    }
    // Chrome scrubber position and the bridge to whichever manga viewer is
    // active. Reset on chapter change so a stale counter never flashes.
    var mangaPage by remember(state.activeChapterIndex, activeDocument?.chapterUrl) {
        mutableIntStateOf(activeDocument?.pageIndexForAnchor(state.anchor) ?: 0)
    }
    LaunchedEffect(state.activeChapterIndex) {
        mangaScrubber.reset()
    }
    // Positional neighbour: a removed chapter leaves a hole in idx, so
    // activeChapterIndex + 1 is not necessarily the next stored chapter.
    val nextChapterIndex = remember(state.activeChapterIndex, state.chapters) {
        val position = state.chapters.indexOfFirst { it.index == state.activeChapterIndex }
        if (position < 0) null else state.chapters.getOrNull(position + 1)?.index
    }
    val nextChapterFirstPage = remember(nextChapterIndex, state.documents) {
        nextChapterIndex?.let { state.documents[it] }
            ?.mangaPages()
            ?.firstOrNull()
            ?.imageRef
    }
    // The next chapter's reader refs, once its document is loaded: prefetch must
    // key artifacts by the same string the reader will display, not a re-derivation.
    val nextMangaPages = remember(nextChapterIndex, state.documents, isManga) {
        if (isManga) nextChapterIndex?.let { state.documents[it] }?.mangaPages().orEmpty() else emptyList()
    }
    val mangaPageFile: suspend (String) -> java.io.File? = remember(graph) {
        { url -> graph.mangaPageFile(url) }
    }
    val mangaInvalidatePageFile: suspend (String) -> Unit = remember(graph) {
        { url -> graph.invalidateMangaPageFile(url) }
    }
    val translatedMangaPages by graph.mangaTranslatedPages.collectAsState()
    val mangaPageRevisions by graph.mangaPageRevisions.collectAsState()
    val mangaProgress by graph.mangaProgress.collectAsState()
    val mangaProgressLabel = mangaProgress?.let { (done, total) ->
        stringResource(R.string.rd_manga_translation_progress, done, total)
    }
    val activeChapter = remember(state.chapters, state.activeChapterIndex) {
        state.chapters.firstOrNull { it.index == state.activeChapterIndex }
    }
    // Warm the translation window around the visible page; the app decides how far ahead.
    // The settings key is part of the keys: saving a pair in the translator sheet must start
    // lettering immediately, and it changes none of the other keys.
    val mangaSettingsKey = if (isManga) {
        graph.mangaSettingsKey(state.book?.bookUrl.orEmpty())
    } else {
        ""
    }
    ReaderMangaPrefetchEffect(
        graph = graph,
        state = state,
        isManga = isManga,
        mangaDragging = mangaScrubber.dragging,
        mangaPage = mangaPage,
        activeChapterUrl = activeChapter?.chapterUrl,
        mangaPages = mangaPages,
        mangaSettingsKey = mangaSettingsKey,
        nextChapterIndex = nextChapterIndex,
        nextMangaPages = nextMangaPages,
    )
    val view = LocalView.current
    val keepScreenOn = style.keepScreenOn || isManga
    ReaderFullscreenEffect(
        fullscreen = style.fullscreen,
        chromeVisible = chromeVisible,
        panelOpen = panel != null,
    )
    DisposableEffect(view, keepScreenOn) {
        val previous = view.keepScreenOn
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = previous }
    }
    ReaderMangaStopsTtsEffect(graph, isManga)
    ReaderTtsSessionTrackerEffect(
        graph = graph,
        store = store,
        bookUrl = bookUrl,
        ttsActive = ttsActive,
        activeChapterIndex = state.activeChapterIndex,
        restorePhase = state.restorePhase,
    )
    val chapterPosition = state.chapters.indexOfFirst { it.index == state.activeChapterIndex }
    val chapterCount = state.chapters.size
    val blockIndex = state.anchor?.blockId?.index ?: 0
    val chapterPercent = if (isManga && mangaPages.isNotEmpty()) {
        val shownPage = mangaScrubber.previewPage ?: mangaPage
        ((shownPage + 1f) / mangaPages.size * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    } else if (activeDocument != null && activeDocument.blocks.isNotEmpty()) {
        ((blockIndex + 1f) / activeDocument.blocks.size * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    } else {
        0
    }
    val chapterUrl = activeDocument?.chapterUrl
        ?: state.chapters.firstOrNull { it.index == state.activeChapterIndex }?.chapterUrl.orEmpty()
    val metadataConfig = graph.translation.metadataConfigKey(bookUrl)
    val mode = graph.translation.activeMode(bookUrl)
    ReaderMetadataWarmEffect(
        graph = graph,
        bookUrl = bookUrl,
        metadataConfig = metadataConfig,
        bookTitle = state.book?.title,
        chapterCount = state.chapters.size,
        chapters = state.chapters,
        chapterTitlesEnabled = mode?.chapterTitles,
    )
    val metadataEntry = metadata[bookUrl]?.takeIf { it.configKey == metadataConfig }
    // Full scope can switch chapter titles off while keeping the book metadata.
    val chapterTitle = metadataEntry?.chapterTitles
        ?.takeIf { mode?.chapterTitles != false }
        ?.get(state.activeChapterIndex)
        ?: activeDocument?.title
        ?: state.chapters.firstOrNull { it.index == state.activeChapterIndex }?.title.orEmpty()
    val promptKey = graph.translation.promptKey(bookUrl)
    // Hash keys are O(chapter text); memoize per chapter so a new load re-hashes
    // only the document that changed, not every loaded chapter.
    val configKeyCache = remember(bookUrl) { ChapterConfigKeyCache() }
    // Hide an entry produced for an older parse of the same chapter URL: block
    // indices may no longer match, which used to look like "partly untranslated".
    val expectedConfigKeys = remember(state.documents, bookUrl, mode, promptKey) {
        configKeyCache.retain(state.documents.values.mapTo(HashSet()) { it.chapterUrl })
        state.documents.values.mapNotNull { document ->
            val key = configKeyCache.keyFor(document, mode, promptKey) { target ->
                graph.translation.chapterConfigKey(bookUrl, target)
            }
                // A translation-only document already carries its text in the
                // blocks; a stale controller entry must never paint it twice.
                ?: if (document.translationOnly) TRANSLATION_ONLY_CONFIG_KEY else null
            key?.let { document.chapterUrl to it }
        }.toMap()
    }
    // A disabled mode must hide whatever is still cached from a previous
    // configuration instead of leaving translated text on screen.
    val visibleTranslations = remember(mode, bookUrl, translations, expectedConfigKeys) {
        visibleTranslations(mode, bookUrl, translations, expectedConfigKeys)
    }
    fun ttsSource(document: ReaderDocument): TtsTextSource =
        ttsTextSource(
            parallelEnabled = graph.settings.parallelEnabled,
            parallelOrder = graph.settings.parallelOrder,
            translations = visibleTranslations[document.chapterUrl]?.translations,
        )

    ReaderTtsFollowEffect(
        graph = graph,
        state = state,
        sessionCaptured = sessionCaptured,
        handoffInProgress = handoffInProgress,
        ttsStatus = ttsState.status,
        ttsSource = { document -> ttsSource(document) },
    )

    ReaderTranslationEnsureEffect(
        graph = graph,
        mode = mode,
        bookUrl = bookUrl,
        state = state,
        nextChapterIndex = nextChapterIndex,
        expectedConfigKeys = expectedConfigKeys,
        translations = translations,
    )

    val ttsPreview = rememberReaderTtsPreview(
        graph = graph,
        activeDocument = activeDocument,
        ttsState = ttsState,
        visibleTranslations = visibleTranslations,
        chapterPercent = chapterPercent,
        highlightColorArgb = style.highlightColor,
    )

    // One-shot: a process-death session only restores after the chapter is
    // ready, and only when it points at the chapter the reader actually opened.
    LaunchedEffect(sessionCaptured, state.restorePhase, state.activeChapterIndex, activeDocument) {
        val session = restoreSession ?: return@LaunchedEffect
        // Listen starts a fresh session at the reading anchor; restoring the
        // old paused cursor here would overwrite that playback as paused.
        if (startTtsOnOpen) {
            restoreSession = null
            return@LaunchedEffect
        }
        val document = activeDocument ?: return@LaunchedEffect
        if (state.restorePhase != RestorePhase.Ready) return@LaunchedEffect
        if (state.activeChapterIndex != session.chapterIndex ||
            document.chapterUrl != session.chapterUrl
        ) {
            restoreSession = null
            return@LaunchedEffect
        }
        val source = ttsSource(document)
        val restored = graph.tts.restore(
            document = document,
            translations = source.translations,
            session = session,
            language = source.language,
        )
        restoreSession = null
        if (restored) {
            store.adoptAnchor(
                ReadingAnchor(
                    chapterUrl = document.chapterUrl,
                    blockId = BlockId(document.chapterUrl, session.blockIndex),
                    charOffset = session.charOffset,
                    sentenceIndex = session.sentenceIndex,
                ),
            )
        }
    }

    ReaderTtsCoordinatorEventsEffect(graph)

    ReaderTtsAnchorSaveEffect(store, state, ttsState)

    val translationLabels = rememberReaderTranslationLabels(
        mode = mode,
        activeChapterIndex = state.activeChapterIndex,
        documents = state.documents,
        statuses = state.statuses,
        translations = translations,
        visibleTranslations = visibleTranslations,
        retranslatingChapters = retranslatingChapters.value,
        providerLabel = { provider -> graph.translation.providerLabel(provider) },
    )
    val translationLabel = translationLabels.translationLabel
    val loadingSuffix = translationLabels.loadingSuffix
    val failedSuffix = translationLabels.failedSuffix
    val hasPair = translationLabels.hasPair
    val activeChapterUrl = translationLabels.activeChapterUrl
    val activeTranslating = translationLabels.activeTranslating
    val chapterReady = translationLabels.chapterReady
    val labelFor = translationLabels.labelFor

    val activeTranslation = visibleTranslations[activeChapterUrl]
    ReaderTranslationToastEffects(activeChapterUrl, activeTranslation, failedSuffix)
    val pagedTranslations: Map<BlockId, String> = remember(activeDocument, visibleTranslations) {
        activeDocument?.let { document ->
            visibleTranslations[document.chapterUrl]?.translations
                ?.mapKeys { (index, _) -> BlockId(document.chapterUrl, index) }
        }.orEmpty()
    }
    val bookTitle = metadataEntry?.title ?: state.book?.title.orEmpty()
    val ttsActions = rememberReaderTtsActions(
        graph = graph,
        store = store,
        activeDocument = activeDocument,
        ttsSource = { document -> ttsSource(document) },
        scope = scope,
        ttsActive = ttsActive,
        chromeVisible = chromeVisible,
        onDismissPanel = { panel = null },
        onHideChrome = { chromeVisible = false },
        onFocusToken = { ttsFocusToken += 1 },
    )
    // "Listen" entry: fire once per open, after the chapter is restored. An
    // explicit tap takes over any paused/playing session instead of being
    // skipped as a "live" session.
    var autoTtsStarted by rememberSaveable(bookUrl) { mutableStateOf(false) }
    LaunchedEffect(startTtsOnOpen, state.restorePhase, activeDocument?.chapterUrl) {
        if (shouldAutoStartTts(
                startTtsOnOpen = startTtsOnOpen,
                alreadyStarted = autoTtsStarted,
                hasDocument = activeDocument != null,
                restorePhase = state.restorePhase,
            )
        ) {
            autoTtsStarted = true
            ttsActions.ensureNotificationPermission()
            ttsActions.startAtAnchor()
        }
    }
    // "Start here" and the other TTS actions live in ttsActions.
    val ttsDockMini = readerTtsMiniPlayerContent(
        visible = shouldShowTtsMiniPlayer(
            ttsSessionActive = ttsSessionActive,
            miniPlayerAlways = ttsSettings.miniPlayerAlways,
            isManga = isManga,
        ),
        status = ttsState.status,
        onToggle = ttsActions.toggle,
        onStop = ttsActions.stop,
        onStartHere = ttsActions.startHere,
        onPrevParagraph = { ttsActions.adjacentParagraph(-1) },
        onNextParagraph = { ttsActions.adjacentParagraph(1) },
        onOpenSettings = {
            chromeVisible = true
            panel = ReaderPanel.Tts
        },
    )
    LaunchedEffect(ttsState.status) {
        if (ttsState.status == TtsStatus.Failed) chromeVisible = true
    }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val cutoutInsets = WindowInsets.displayCutout.asPaddingValues()
    // Chrome floats over the page: the reading area never changes when a menu
    // opens, so Feed does not scroll and Paged does not repaginate. Fullscreen
    // drops the safe insets entirely; showing the bars back does not reflow.
    // The display cutout stays avoided in both modes.
    val contentPadding = PaddingValues(
        start = style.marginStartDp.dp,
        end = style.marginEndDp.dp,
        top = readerTopPaddingDp(
            fullscreen = style.fullscreen,
            safeTopDp = safeInsets.calculateTopPadding().value,
            cutoutTopDp = cutoutInsets.calculateTopPadding().value,
        ).dp,
        bottom = readerBottomPaddingDp(
            fullscreen = style.fullscreen,
            safeBottomDp = safeInsets.calculateBottomPadding().value,
            cutoutBottomDp = cutoutInsets.calculateBottomPadding().value,
        ).dp,
    )
    val mangaWebtoon = isManga && mangaStyle.mode == MangaReadingMode.Webtoon
    val autoScrollSupported = if (isManga) mangaWebtoon else state.mode == ReaderMode.Feed
    // Manga and novels keep their own pace; the pill is shared.
    val autoScrollSpeed = if (isManga) mangaStyle.autoScrollSpeed else style.autoScrollSpeed
    val autoScrollUnsupportedHint = if (isManga) {
        stringResource(R.string.rd_autoscroll_webtoon_only)
    } else {
        stringResource(R.string.rd_autoscroll_feed_only)
    }
    LaunchedEffect(state.mode, isManga, mangaStyle.mode) {
        if (!autoScrollSupported) autoScrollEnabled = false
    }
    val onAutoScrollEnd: () -> Unit = {
        autoScrollEnabled = false
        Toast.makeText(context, R.string.rd_autoscroll_end, Toast.LENGTH_SHORT).show()
    }
    // One pause set for both readers; they only differ in who owns the list.
    val autoScrollRunning = autoScrollEnabled &&
        autoScrollSupported &&
        !autoScrollTouching &&
        !chromeVisible &&
        panel == null &&
        !ttsActive &&
        readerResumed &&
        state.restorePhase == RestorePhase.Ready
    if (!isManga) {
        ReaderAutoscrollEffect(
            enabled = autoScrollRunning,
            listState = listState,
            speed = autoScrollSpeed,
            onReachedEnd = onAutoScrollEnd,
        )
    }

    val retranslateFailedMessage = stringResource(R.string.rd_retranslate_failed)
    val originalReloadFailedMessage = stringResource(R.string.rd_original_reload_failed)
    val canRetranslate = retranslateAvailability(
        hasPair = hasPair,
        chapterReady = chapterReady,
        translationLoading = activeTranslating,
    ) && state.activeChapterIndex !in retranslatingChapters.value
    val retranslateChapter: () -> Unit = retranslateChapterAction(
        scope = scope,
        context = context,
        graph = graph,
        store = store,
        bookUrl = bookUrl,
        isManga = isManga,
        activeIsTranslationOnly = activeIsTranslationOnly,
        chapterUrl = chapterUrl,
        mangaPages = mangaPages,
        retranslatingChapters = retranslatingChapters,
        retranslateFailedMessage = retranslateFailedMessage,
        originalReloadFailedMessage = originalReloadFailedMessage,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground),
    ) {
        // Custom art is ornamental: a palette-tinted scrim keeps the chosen
        // text/background pair readable, and the flat palette stays visible
        // underneath while the image loads or if the file is gone.
        if (backgroundImage != null) {
            AsyncImage(
                model = backgroundImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(pageBackground.copy(alpha = ReaderBackgroundScrimAlpha)),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.mode, style.doubleTapMenu, isManga, chromeVisible) {
                    // With chrome shown, the full-screen content gesture layer
                    // must not steal taps from the floating bottom buttons.
                    if (isManga || state.mode == ReaderMode.Paged || chromeVisible) return@pointerInput
                    // SelectionContainer sits inside this Box, so taps are read
                    // at the Initial pass: handled short taps consume their up
                    // before selection sees them, while long presses and drags
                    // pass through untouched.
                    var lastHandledTap: ReaderTap? = null
                    awaitEachGesture {
                        val tap = awaitReaderTap(lastHandledTap) { _, isDouble ->
                            if (menuTapToggles(isDouble = isDouble, doubleTapMenu = style.doubleTapMenu)) {
                                chromeVisible = !chromeVisible
                            }
                        }
                        // A recognized pair is closed: the next tap starts a new one.
                        lastHandledTap = if (tap?.isDouble == true) null else tap
                    }
                },
        ) {
            ReaderContent(
                state = state,
                activeDocument = activeDocument,
                mangaPages = mangaPages,
                mangaStyle = mangaStyle,
                chapterPosition = chapterPosition,
                chapterCount = chapterCount,
                chromeVisible = chromeVisible,
                chapterTitle = chapterTitle,
                displayStyle = displayStyle,
                contentPadding = contentPadding,
                listState = listState,
                labelFor = labelFor,
                pagedTranslations = pagedTranslations,
                visibleTranslations = visibleTranslations,
                chapterTitles = if (mode?.chapterTitles == false) {
                    emptyMap()
                } else {
                    metadataEntry?.chapterTitles.orEmpty()
                },
                parallel = graph.settings.parallelEnabled,
                translationFirst = graph.settings.parallelOrder == "TRANSLATION_FIRST",
                doubleTapMenu = style.doubleTapMenu,
                ttsHighlight = ttsHighlight,
                focusToken = ttsFocusToken,
                textColor = textColor,
                mangaScrubber = mangaScrubber,
                nextChapterFirstPage = nextChapterFirstPage,
                mangaFeed = mangaFeed,
                mangaPageFile = mangaPageFile,
                mangaInvalidatePageFile = mangaInvalidatePageFile,
                mangaTranslatedPages = translatedMangaPages,
                mangaPageRevisions = mangaPageRevisions,
                mangaProgressLabel = mangaProgressLabel,
                mangaOnCancel = { graph.cancelMangaTranslation() },
                mangaPreloadAhead = graph.mangaPreloadAhead,
                autoScrollRunning = autoScrollRunning,
                autoScrollSpeed = autoScrollSpeed,
                onAutoScrollEnd = onAutoScrollEnd,
                onAnchor = onReaderAnchor,
                onPrevChapter = {
                    state.chapters.getOrNull(chapterPosition - 1)?.let {
                        scope.launch { store.goToChapter(it.index, atEnd = true) }
                    }
                },
                onNextChapter = {
                    state.chapters.getOrNull(chapterPosition + 1)?.let {
                        scope.launch { store.goToChapter(it.index) }
                    }
                },
                onChapterFinished = { index ->
                    scope.launch { store.onChapterFinished(index) }
                },
                onToggleChrome = { chromeVisible = !chromeVisible },
                onVisiblePage = { mangaPage = it },
                onVisibleChapter = { index, chapterAnchor, chapterOffsetPx ->
                    scope.launch { store.adoptVisibleChapter(index, chapterAnchor, chapterOffsetPx) }
                },
                onNearStart = { chapterIdx ->
                    val pos = state.chapters.indexOfFirst { it.index == chapterIdx }
                    if (pos > 0) {
                        val prevIndex = state.chapters[pos - 1].index
                        scope.launch { store.ensurePrevious(prevIndex) }
                    }
                },
                onNearEnd = {
                    // continue forward through the same deduplicated path the
                    // novel feed uses; a Failed chapter is left to its Retry.
                    state.chapters.getOrNull(chapterPosition + 1)?.let { next ->
                        scope.launch { store.ensureNext(next.index) }
                    }
                },
                onRefreshPages = {
                    scope.launch { store.retry(state.activeChapterIndex) }
                },
                onRefreshChapter = { index ->
                    scope.launch { store.retry(index) }
                },
                onRetry = { index -> scope.launch { store.retry(index) } },
                onLoadPrevious = { index -> scope.launch { store.ensurePrevious(index) } },
                onLoadNext = { index -> scope.launch { store.ensureNext(index) } },
                onStartOver = {
                    state.chapters.firstOrNull()?.let { scope.launch { store.goToChapter(it.index) } }
                },
                onOpenAuth = onOpenAuthUrl,
                onSolveChallenge = solveChallenge,
                selectionActions = selectionActions,
                onUserScrollChange = { autoScrollTouching = it },
                // The error state's Back button shares the full exit path:
                // system bars, TTS session and manga preload are restored.
                onExitReader = exitReader,
                onRetryOpen = {
                    scope.launch {
                        store.open(
                            bookUrl = bookUrl,
                            requestedChapterIndex = startChapterIndex,
                            restoreSaved = restoreSaved,
                            reopened = reopened,
                        )
                    }
                },
            )
        }
        if (chromeVisible && state.restorePhase == RestorePhase.Ready) {
            val translationStatus = translationLabel?.let { base ->
                when {
                    activeTranslating || state.activeChapterIndex in retranslatingChapters.value ->
                        "$base · $loadingSuffix"
                    activeTranslation?.status == ReaderTranslationStatus.Failed ->
                        "$base · $failedSuffix"
                    else -> base
                }
            }
            ReaderChrome(
                title = chapterTitle,
                bookTitle = bookTitle,
                chapterOrdinal = (chapterPosition + 1).coerceAtLeast(1),
                chapterCount = chapterCount,
                chapterPercent = chapterPercent,
                canPrev = chapterPosition > 0,
                canNext = chapterPosition >= 0 && chapterPosition < chapterCount - 1,
                busyPrev = state.navigatingTo != null &&
                    state.navigatingTo == state.chapters.getOrNull(chapterPosition - 1)?.index,
                busyNext = state.navigatingTo != null &&
                    state.navigatingTo == state.chapters.getOrNull(chapterPosition + 1)?.index,
                translationOn = mode != null,
                translationStatus = translationStatus,
                showRetranslate = chapterReady && hasPair,
                retranslateEnabled = canRetranslate,
                retranslateBusy = state.activeChapterIndex in retranslatingChapters.value,
                onRetranslate = retranslateChapter,
                ttsStatus = ttsState.status,
                sleepTimer = graph.tts.sleepTimer,
                ttsEnabled = !isManga,
                manga = isManga,
                mangaPage = mangaScrubber.previewPage ?: mangaPage,
                mangaPageCount = mangaPages.size,
                onMangaPageChange = { page ->
                    chromeVisible = true
                    mangaScrubber.seek(page)
                },
                onMangaPageChangeFinished = { mangaScrubber.finish() },
                onBack = exitReader,
                onPrev = {
                    // A live-but-empty TTS session cannot resolve a chapter
                    // hand-off (requestChapter is a silent no-op without
                    // chunks), so navigate the reader instead of losing the tap.
                    if (ttsSessionActive && ttsState.chunkCount > 0) {
                        graph.tts.skipPreviousChapter()
                    } else {
                        state.chapters.getOrNull(chapterPosition - 1)?.let {
                            scope.launch { store.goToChapter(it.index, atEnd = true) }
                        }
                    }
                },
                onNext = {
                    if (ttsSessionActive && ttsState.chunkCount > 0) {
                        graph.tts.skipNextChapter()
                    } else {
                        state.chapters.getOrNull(chapterPosition + 1)?.let {
                            scope.launch { store.goToChapter(it.index) }
                        }
                    }
                },
                onJumpToChapters = {
                    chromeVisible = true
                    panel = ReaderPanel.Chapters
                },
                onTts = {
                    chromeVisible = true
                    panel = ReaderPanel.Tts
                },
                onTranslation = {
                    chromeVisible = true
                    panel = ReaderPanel.Translation
                },
                translationAvailable = graph.mangaTranslationSupported,
                onStyle = {
                    chromeVisible = true
                    panel = ReaderPanel.Style
                },
                onMore = {
                    chromeVisible = true
                    panel = ReaderPanel.More
                },
                onDismiss = { chromeVisible = false },
                colors = chromeColors,
                ttsMiniPlayer = ttsDockMini,
                autoScrollEnabled = autoScrollEnabled,
                autoScrollSupported = autoScrollSupported,
                autoScrollUnsupportedHint = autoScrollUnsupportedHint,
                autoScrollSpeed = autoScrollSpeed,
                onAutoScrollToggle = {
                    if (autoScrollEnabled) {
                        autoScrollEnabled = false
                    } else {
                        autoScrollEnabled = true
                        // The press came from the chrome: hide it so the page
                        // is clear before the first frame scrolls.
                        chromeVisible = false
                    }
                },
                onAutoScrollSpeedChange = { speed ->
                    if (isManga) {
                        graph.config.setMangaStyle(
                            mangaStyle.copy(autoScrollSpeed = speed).sanitized(),
                        )
                    } else {
                        graph.config.setStyle(
                            committedStyle.copy(autoScrollSpeed = speed).sanitized(),
                        )
                    }
                },
                onAutoScrollSpeedDragChange = { autoScrollPillDragging = it },
            )
        }

        // Optional floating player: the rich in-app surface while the reader is
        // on screen. The system overlay takes over only once the whole app goes
        // to the background, so the two never show the same session at once.
        // Hidden while the chrome or a sheet is open so it never duplicates the
        // bottom-menu player or sits under a modal scrim.
        ReaderTtsFloatingLayer(
            visible = ttsSessionActive &&
                ttsSettings.floatingPlayer &&
                panel == null &&
                !chromeVisible,
            ttsState = ttsState,
            chapterTitle = chapterTitle,
            preview = ttsPreview,
            ttsHighlight = ttsHighlight,
            chapterNumber = floatingChapterOrdinal(chapterPosition, chapterCount),
            chapterCount = chapterCount,
            chapterPercent = chapterPercent,
            sleepTimer = graph.tts.sleepTimer,
            onSleepTimerClick = { chromeVisible = true; panel = ReaderPanel.Tts },
            glowColorArgb = style.highlightColor,
            settings = ttsSettings,
            onSettingsChange = graph.tts::updateSettings,
            onToggle = ttsActions.toggle,
            onStop = ttsActions.stop,
            onStartHere = ttsActions.startHere,
            onFocus = ttsActions.focusBlock,
            onPreviousChunk = graph.tts::skipPreviousChunk,
            onNextChunk = graph.tts::skipNextChunk,
            onOpenSettings = { panel = ReaderPanel.Tts },
        )
    }

    ReaderPanelsLayer(
        panel = panel,
        graph = graph,
        state = state,
        mangaStyle = mangaStyle,
        committedStyle = committedStyle,
        previewStyle = style,
        onStylePreview = {
            // An asset import can finish after the sheet closed; never revive
            // a preview outside the Style panel.
            if (panel == ReaderPanel.Style) stylePreview = stylePreview.preview(it)
        },
        onStyleCommit = { previewed ->
            val previous = committedStyle
            graph.config.setStyle(previewed)
            releaseReplacedStyleAssets(previous, previewed, graph.assets)
            styleAssets.releaseUnreferenced(previewed, graph.assets)
            stylePreview = stylePreview.commit()
        },
        onStyleCancel = cancelStylePreview,
        onFontImported = { path ->
            if (panel == ReaderPanel.Style) {
                styleAssets.trackFont(path)
            } else {
                graph.assets.deleteFont(path)
            }
        },
        onBackgroundImported = { path ->
            if (panel == ReaderPanel.Style) {
                styleAssets.trackBackground(path)
            } else {
                graph.assets.deleteBackground(path)
            }
        },
        onDismiss = { panel = null },
        bookUrl = bookUrl,
        onOpenRegex = onOpenRegex,
        translationPanel = translationPanel,
        chapterUrl = chapterUrl,
        chapterTitle = chapterTitle,
        onOpenWebView = onOpenWebView,
        onSelectChapter = { index ->
            chromeVisible = false
            scope.launch { store.goToChapter(index) }
        },
        // Manga letters only with a resolved pair too; novels already hide it.
        showRetranslate = chapterReady && hasPair,
        retranslateEnabled = canRetranslate,
        retranslateBusy = state.activeChapterIndex in retranslatingChapters.value,
        onRetranslate = retranslateChapter,
        ttsSettings = ttsSettings,
        ttsCapabilities = ttsCapabilities,
        ttsStatus = ttsState.status,
        ttsMessage = ttsErrorMessage,
        ttsPreviewText = ttsPreview.previewText,
        ttsPreviewTranslatedText = ttsPreview.previewTranslatedText,
        ttsHighlightSelected = style.ttsHighlight,
        highlightColor = style.highlightColor,
        paragraphHighlightColor = style.paragraphHighlightColor,
        toggleTts = ttsActions.toggle,
        stopTts = ttsActions.stop,
        focusTts = ttsActions.focusBlock,
    )
}

/** A key no real translation can carry: hides cached entries for synthetic documents. */
private const val TRANSLATION_ONLY_CONFIG_KEY = "\u0000translation-only"
