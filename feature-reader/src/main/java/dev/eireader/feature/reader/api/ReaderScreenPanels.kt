package dev.eireader.feature.reader.api

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.eireader.feature.reader.MangaReaderStyle
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.session.ReaderSessionState
import dev.eireader.feature.reader.ui.ReaderPanel
import dev.eireader.feature.reader.ui.ReaderPanelHost
import dev.eireader.feature.tts.TtsCapabilities
import dev.eireader.feature.tts.TtsSettings
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.R as TtsR

/**
 * Wires the reader panel host to the graph and current session. Style preview
 * callbacks stay with the caller because they own the preview/asset state.
 */
@Composable
internal fun ReaderPanelsLayer(
    panel: ReaderPanel?,
    graph: ReaderUiGraph,
    state: ReaderSessionState,
    mangaStyle: MangaReaderStyle,
    committedStyle: ReaderStyle,
    previewStyle: ReaderStyle,
    onStylePreview: (ReaderStyle) -> Unit,
    onStyleCommit: (ReaderStyle) -> Unit,
    onStyleCancel: () -> Unit,
    onFontImported: (String) -> Unit,
    onBackgroundImported: (String) -> Unit,
    onDismiss: () -> Unit,
    bookUrl: String,
    onOpenRegex: (String) -> Unit,
    translationPanel: @Composable (bookUrl: String, isManga: Boolean, onDismiss: () -> Unit) -> Unit,
    chapterUrl: String,
    chapterTitle: String,
    onOpenWebView: (url: String, title: String) -> Unit,
    onSelectChapter: (Int) -> Unit,
    showRetranslate: Boolean,
    retranslateEnabled: Boolean,
    retranslateBusy: Boolean,
    onRetranslate: () -> Unit,
    ttsSettings: TtsSettings,
    ttsCapabilities: TtsCapabilities,
    ttsStatus: TtsStatus,
    ttsMessage: String?,
    ttsPreviewText: String,
    ttsPreviewTranslatedText: String,
    ttsHighlightSelected: Boolean,
    highlightColor: Long,
    paragraphHighlightColor: Long,
    toggleTts: () -> Unit,
    stopTts: () -> Unit,
    focusTts: () -> Unit,
) {
    val context = LocalContext.current
    val isManga = state.book?.isManga == true
    ReaderPanelHost(
        panel = panel,
        style = committedStyle,
        previewStyle = previewStyle,
        onStyleChange = graph.config::setStyle,
        onStylePreview = onStylePreview,
        onStyleCommit = onStyleCommit,
        onStyleCancel = onStyleCancel,
        onFontImported = onFontImported,
        onBackgroundImported = onBackgroundImported,
        onDismiss = onDismiss,
        bookUrl = bookUrl,
        onOpenRegex = onOpenRegex,
        mode = state.mode,
        onModeChange = graph.session::setMode,
        assets = graph.assets,
        translationPanel = translationPanel,
        showMode = !isManga,
        chapters = state.chapters,
        activeChapterIndex = state.activeChapterIndex,
        onSelectChapter = onSelectChapter,
        onOpenWeb = if (chapterUrl.isNotBlank()) {
            { onOpenWebView(chapterUrl, chapterTitle) }
        } else {
            null
        },
        // Manga letters only with a resolved pair too; novels already hide it.
        showRetranslate = showRetranslate,
        retranslateEnabled = retranslateEnabled,
        retranslateBusy = retranslateBusy,
        onRetranslate = onRetranslate,
        manga = isManga,
        mangaStyle = mangaStyle,
        onMangaStyleChange = graph.config::setMangaStyle,
        ttsSettings = ttsSettings,
        ttsCapabilities = ttsCapabilities,
        ttsStatus = ttsStatus,
        ttsMessage = ttsMessage,
        ttsPreviewText = ttsPreviewText,
        ttsPreviewTranslatedText = ttsPreviewTranslatedText,
        ttsHighlight = ttsHighlightSelected,
        highlightColor = highlightColor,
        paragraphHighlightColor = paragraphHighlightColor,
        onTtsSettingsChange = graph.tts::updateSettings,
        onTtsTest = graph.tts::testUtterance,
        onTtsReset = graph.tts::resetSettings,
        onTtsDiscoverVoices = graph.tts::refreshEngines,
        onTtsPreviewVoice = { voiceId, engineId, speed, pitch, text, onFinished ->
            graph.tts.previewVoice(
                voiceId = voiceId,
                engineId = engineId,
                speed = speed,
                pitch = pitch,
                text = text,
                onUnavailable = {
                    Toast.makeText(
                        context,
                        TtsR.string.rd_tts_voice_preview_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                },
                onFinished = onFinished,
            )
        },
        onTtsPreviewStop = graph.tts::stopVoicePreview,
        onTtsOverlayResync = graph.tts::resyncOverlay,
        sleepTimer = graph.tts.sleepTimer,
        onSleepTimerMinutes = graph.tts::setSleepTimer,
        onSleepTimerChapters = graph.tts::setSleepTimerChapters,
        onSleepTimerCancel = graph.tts::cancelSleepTimer,
        onTtsRetry = graph.tts::retry,
        onTtsToggle = toggleTts,
        onTtsStop = stopTts,
        onTtsFocus = focusTts,
        onTtsHighlightChange = { enabled ->
            graph.config.setStyle(committedStyle.copy(ttsHighlight = enabled).sanitized())
        },
        onHighlightColorChange = { color ->
            graph.config.setStyle(committedStyle.copy(highlightColor = color).sanitized())
        },
        onParagraphColorChange = { color ->
            graph.config.setStyle(committedStyle.copy(paragraphHighlightColor = color).sanitized())
        },
    )
}
