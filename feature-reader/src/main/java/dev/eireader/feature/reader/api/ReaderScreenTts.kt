package dev.eireader.feature.reader.api

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.core.log.EiLog
import dev.eireader.feature.reader.R
import dev.eireader.feature.reader.inlinePlainText
import dev.eireader.feature.reader.session.ReaderSessionStore
import dev.eireader.feature.tts.TtsPlayerText
import dev.eireader.feature.tts.TtsSettings
import dev.eireader.feature.tts.TtsSleepTimerState
import dev.eireader.feature.tts.TtsState
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.api.TtsHighlight
import dev.eireader.feature.tts.ttsSentencePreviewInfo
import dev.eireader.feature.tts.ui.TtsFloatingPlayer
import dev.eireader.feature.tts.ui.TtsMiniPlayer
import dev.eireader.feature.tts.R as TtsR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class ReaderTtsActions(
    val ensureNotificationPermission: () -> Unit,
    val startAtAnchor: () -> Unit,
    val toggle: () -> Unit,
    val stop: () -> Unit,
    val startHere: () -> Unit,
    val focusBlock: () -> Unit,
    val adjacentParagraph: (Int) -> Unit,
)

/**
 * TTS transport actions of the reader: notification permission request, start
 * at the visible anchor, toggle/stop, focus and adjacent-paragraph skips.
 */
@Composable
internal fun rememberReaderTtsActions(
    graph: ReaderUiGraph,
    store: ReaderSessionStore,
    activeDocument: ReaderDocument?,
    ttsSource: (ReaderDocument) -> TtsTextSource,
    scope: CoroutineScope,
    ttsActive: Boolean,
    chromeVisible: Boolean,
    onDismissPanel: () -> Unit,
    onHideChrome: () -> Unit,
    onFocusToken: () -> Unit,
): ReaderTtsActions {
    val context = LocalContext.current
    var notificationDenied by rememberSaveable { mutableStateOf(false) }
    var notificationRequested by rememberSaveable { mutableStateOf(false) }
    var pendingHideChrome by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(chromeVisible) {
        if (chromeVisible) {
            pendingHideChrome?.cancel()
            pendingHideChrome = null
        }
    }
    DisposableEffect(Unit) {
        onDispose { pendingHideChrome?.cancel() }
    }
    // Permission is requested only when a new session starts (Idle/Failed) or
    // via "Start here", never on pause/resume. A denied grant (including "don't
    // ask again") stays remembered per screen and in-app playback stays on.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationRequested = true
        if (granted) {
            notificationDenied = false
            if (ttsActive) graph.ttsCoordinator.ensurePlayback()
        } else {
            notificationDenied = true
            Toast.makeText(context, R.string.tts_notifications_off, Toast.LENGTH_LONG).show()
        }
    }
    val ensureTtsNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !notificationDenied &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val showRationale = context.findActivity()
                ?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                ?: true
            if (!notificationRequested || showRationale) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // The OS will ignore another request without a rationale.
                notificationDenied = true
            }
        }
    }
    // One start path for "start"/"start here": begin at the visible anchor, not
    // the chapter top, so a restarted TTS (including after a sleep-timer stop)
    // continues where the reader is. The anchor is written by the feed/pager.
    fun startTtsAtAnchor() {
        val document = activeDocument ?: return
        val anchor = store.state.value.anchor?.takeIf { it.chapterUrl == document.chapterUrl }
        val source = ttsSource(document)
        EiLog.event(
            "reader",
            "tts-start",
            "parallel" to graph.settings.parallelEnabled,
            "order" to graph.settings.parallelOrder,
            "translations" to source.translations.size,
            "chapter" to document.chapterIndex,
        )
        graph.tts.playFrom(
            document = document,
            translations = source.translations,
            blockIndex = anchor?.blockId?.index,
            charOffset = anchor?.charOffset ?: 0,
            language = source.language,
        )
    }
    val toggleTts: () -> Unit = {
        val document = activeDocument
        if (document != null) {
            val status = graph.tts.state.value.status
            if (status == TtsStatus.Idle || status == TtsStatus.Failed) {
                ensureTtsNotificationPermission()
                startTtsAtAnchor()
            } else {
                val source = ttsSource(document)
                graph.tts.toggle(document, source.translations, source.language)
            }
        }
    }
    val stopTts: () -> Unit = {
        graph.ttsCoordinator.stop()
    }
    // "Start here" uses the reader's own visible anchor.
    val startTtsHere: () -> Unit = {
        ensureTtsNotificationPermission()
        startTtsAtAnchor()
    }
    // Focus closes the sheet first: scrolling behind an open sheet would not
    // let the user see the paragraph that was just brought into view.
    val focusTtsBlock: () -> Unit = {
        onDismissPanel()
        // The tap that triggered Focus can still reach the page gesture layer
        // for this frame; hide the chrome after the gesture settles so it is
        // not immediately reopened by the same tap. Reopening the chrome or
        // disposing the reader cancels the pending hide.
        pendingHideChrome?.cancel()
        pendingHideChrome = scope.launch {
            delay(600)
            onHideChrome()
        }
        onFocusToken()
    }
    // Move speech to the neighbouring spoken paragraph (a blank-line paragraph,
    // several sentences long). A paused session only moves its cursor; a playing
    // one continues from the new paragraph. At the chapter edge the cursor stays.
    val ttsAdjacentParagraph: (Int) -> Unit = { delta ->
        if (delta < 0) graph.tts.skipPreviousParagraph() else graph.tts.skipNextParagraph()
    }
    return ReaderTtsActions(
        ensureNotificationPermission = ensureTtsNotificationPermission,
        startAtAnchor = ::startTtsAtAnchor,
        toggle = toggleTts,
        stop = stopTts,
        startHere = startTtsHere,
        focusBlock = focusTtsBlock,
        adjacentParagraph = ttsAdjacentParagraph,
    )
}

internal data class ReaderTtsPreview(
    val sentence: String?,
    val sentenceStart: Int,
    val sentenceEnd: Int,
    val previewText: String,
    val previewTranslatedText: String,
    val paragraph: String?,
    val counterpart: String?,
    val sentenceNumber: Int,
    val chunkCount: Int,
)

/**
 * Computes the sentence/paragraph previews shared by the TTS settings panel,
 * floating player and system overlay, and publishes them to the controller.
 */
@Composable
internal fun rememberReaderTtsPreview(
    graph: ReaderUiGraph,
    activeDocument: ReaderDocument?,
    ttsState: TtsState,
    visibleTranslations: Map<String, ReaderChapterTranslation>,
    chapterPercent: Int,
    highlightColorArgb: Long,
): ReaderTtsPreview {
    // The player only shows text it can point at; during a chapter hand-off or
    // before restore lands the preview stays null and the sheet says so.
    // Translations live in the chapter cache, not in ReaderBlock.translation.
    val ttsPreviewTranslation = if (ttsState.translated) {
        ttsState.blockId?.let { blockId ->
            visibleTranslations[blockId.chapterUrl]?.translations?.get(blockId.index)
                ?.let(::inlinePlainText)
        }
    } else {
        null
    }
    val ttsPreviewInfo = ttsSentencePreviewInfo(activeDocument, ttsState, ttsPreviewTranslation)
    val previewBlock = activeDocument?.blocks?.firstOrNull {
        it.kind == BlockKind.Paragraph && it.original.isNotBlank()
    }
    val ttsPreviewText = previewBlock?.original?.trim()?.take(240)
        ?.takeIf { it.isNotBlank() }
        ?: stringResource(TtsR.string.rd_tts_test_text)
    val ttsPreviewTranslatedText = previewBlock?.let { block ->
        visibleTranslations[block.id.chapterUrl]?.translations?.get(block.id.index)
            ?.let(::inlinePlainText)
            ?.trim()
            ?.take(240)
            ?.takeIf { it.isNotBlank() }
    } ?: ttsPreviewText
    val ttsPreview = ttsPreviewInfo?.text
    // The floating player can show the whole spoken block plus the other
    // language, matching NoveLA's spoken/both/translation paragraph modes.
    val ttsBlock = ttsState.blockId?.let { activeDocument?.blockAt(it) }
    val ttsBlockTranslation = ttsState.blockId?.let { blockId ->
        visibleTranslations[blockId.chapterUrl]?.translations?.get(blockId.index)
            ?.let(::inlinePlainText)
    }
    val ttsParagraph = if (ttsState.translated) {
        ttsPreviewTranslation ?: ttsBlock?.translation?.let(::inlinePlainText)
    } else {
        ttsBlock?.original
    }
    val ttsCounterpart = if (ttsState.translated) ttsBlock?.original else ttsBlockTranslation
    val ttsSentenceNumber = if (ttsState.blockId != null) ttsState.currentChunk + 1 else 0
    val ttsChunkCount = ttsState.chunkCount
    // The system overlay has no document: publish the rich player's text here so
    // it can render the same plate the in-app player shows.
    LaunchedEffect(ttsPreview, ttsParagraph, ttsCounterpart, chapterPercent, highlightColorArgb) {
        graph.tts.updatePlayerText(
            TtsPlayerText(
                sentence = ttsPreview,
                paragraph = ttsParagraph,
                counterpart = ttsCounterpart,
                sentenceHighlightStart = ttsPreviewInfo?.start ?: 0,
                sentenceHighlightEnd = ttsPreviewInfo?.end ?: 0,
                chapterPercent = chapterPercent,
                glowColorArgb = highlightColorArgb,
            ),
        )
    }
    return ReaderTtsPreview(
        sentence = ttsPreview,
        sentenceStart = ttsPreviewInfo?.start ?: 0,
        sentenceEnd = ttsPreviewInfo?.end ?: 0,
        previewText = ttsPreviewText,
        previewTranslatedText = ttsPreviewTranslatedText,
        paragraph = ttsParagraph,
        counterpart = ttsCounterpart,
        sentenceNumber = ttsSentenceNumber,
        chunkCount = ttsChunkCount,
    )
}

/** Persistent mini player hosted by the bottom dock when a TTS session exists. */
internal fun readerTtsMiniPlayerContent(
    visible: Boolean,
    status: TtsStatus,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onStartHere: () -> Unit,
    onPrevParagraph: () -> Unit,
    onNextParagraph: () -> Unit,
    onOpenSettings: () -> Unit,
): (@Composable () -> Unit)? = if (visible) {
    {
        TtsMiniPlayer(
            status = status,
            onToggle = onToggle,
            onStop = onStop,
            onStartHere = onStartHere,
            onPrevParagraph = onPrevParagraph,
            onNextParagraph = onNextParagraph,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.fillMaxWidth(),
        )
    }
} else {
    null
}

/** Rich in-app TTS surface shown while chrome and panels are hidden. */
@Composable
internal fun ReaderTtsFloatingLayer(
    visible: Boolean,
    ttsState: TtsState,
    chapterTitle: String,
    preview: ReaderTtsPreview,
    ttsHighlight: TtsHighlight?,
    chapterNumber: Int,
    chapterCount: Int,
    chapterPercent: Int,
    sleepTimer: StateFlow<TtsSleepTimerState?>,
    onSleepTimerClick: () -> Unit,
    glowColorArgb: Long,
    settings: TtsSettings,
    onSettingsChange: (TtsSettings) -> Unit,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onStartHere: () -> Unit,
    onFocus: () -> Unit,
    onPreviousChunk: () -> Unit,
    onNextChunk: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    if (!visible) return
    // Optional floating player: the rich in-app surface while the reader is
    // on screen. The system overlay takes over only once the whole app goes
    // to the background, so the two never show the same session at once.
    // Hidden while the chrome or a sheet is open so it never duplicates the
    // bottom-menu player or sits under a modal scrim.
    TtsFloatingPlayer(
        status = ttsState.status,
        chapterTitle = chapterTitle,
        sentencePreview = preview.sentence,
        paragraphText = preview.paragraph,
        counterpartText = preview.counterpart,
        spokenIsTranslation = ttsState.translated,
        ttsHighlight = ttsHighlight,
        sentenceHighlightStart = preview.sentenceStart,
        sentenceHighlightEnd = preview.sentenceEnd,
        sentenceNumber = preview.sentenceNumber,
        chunkCount = preview.chunkCount,
        chapterNumber = chapterNumber,
        chapterCount = chapterCount,
        chapterPercent = chapterPercent,
        remainingSeconds = ttsState.estimatedRemainingSeconds,
        sleepTimer = sleepTimer,
        onSleepTimerClick = onSleepTimerClick,
        atEnd = ttsState.atEnd,
        glowColorArgb = glowColorArgb,
        settings = settings,
        onSettingsChange = onSettingsChange,
        onToggle = onToggle,
        onStop = onStop,
        onStartHere = onStartHere,
        onFocus = onFocus,
        onPreviousChunk = onPreviousChunk,
        onNextChunk = onNextChunk,
        onOpenSettings = onOpenSettings,
    )
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
