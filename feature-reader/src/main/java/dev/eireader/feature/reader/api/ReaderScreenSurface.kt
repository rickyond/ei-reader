package dev.eireader.feature.reader.api

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.app.features.reader.document.ReadingAnchor
import dev.eireader.feature.reader.MangaFeedPage
import dev.eireader.feature.reader.MangaReaderStyle
import dev.eireader.feature.reader.R
import dev.eireader.feature.reader.ReaderMode
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.session.ReaderSessionState
import dev.eireader.feature.reader.session.RestorePhase
import dev.eireader.feature.reader.ui.MangaScrubberState
import dev.eireader.feature.reader.ui.ReaderFeed
import dev.eireader.feature.reader.ui.ReaderMangaPager
import dev.eireader.feature.reader.ui.ReaderPaged
import dev.eireader.feature.reader.ui.SelectionActions
import dev.eireader.feature.tts.api.TtsHighlight
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import java.io.File

/**
 * The reading surface: restore states, the manga viewer and both text
 * readers. It is an extension of the caller's Box so a restore spinner can
 * centre itself. Split out of [ReaderScreen]: a single composable above the
 * ART method limit (16384 code units) is never JIT-compiled.
 */
@Composable
internal fun BoxScope.ReaderContent(
    state: ReaderSessionState,
    activeDocument: ReaderDocument?,
    mangaPages: List<ReaderBlock>,
    mangaStyle: MangaReaderStyle,
    chapterPosition: Int,
    chapterCount: Int,
    chromeVisible: Boolean,
    chapterTitle: String,
    displayStyle: ReaderStyle,
    contentPadding: PaddingValues,
    listState: LazyListState,
    labelFor: (Int) -> String?,
    pagedTranslations: Map<BlockId, String>,
    visibleTranslations: Map<String, ReaderChapterTranslation>,
    chapterTitles: Map<Int, String>,
    parallel: Boolean,
    translationFirst: Boolean,
    doubleTapMenu: Boolean,
    ttsHighlight: TtsHighlight?,
    focusToken: Int,
    textColor: Color,
    mangaScrubber: MangaScrubberState,
    nextChapterFirstPage: String?,
    mangaFeed: List<MangaFeedPage>,
    mangaPageFile: suspend (String) -> File?,
    mangaInvalidatePageFile: suspend (String) -> Unit,
    mangaTranslatedPages: Set<String>,
    mangaPageRevisions: Map<String, Int>,
    mangaProgressLabel: String?,
    mangaOnCancel: () -> Unit,
    mangaPreloadAhead: Int,
    autoScrollRunning: Boolean,
    autoScrollSpeed: Int,
    onAutoScrollEnd: () -> Unit,
    onAnchor: (ReadingAnchor, Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onChapterFinished: (Int) -> Unit,
    onToggleChrome: () -> Unit,
    onVisiblePage: (Int) -> Unit,
    onVisibleChapter: (Int, ReadingAnchor?, Int) -> Unit,
    onNearStart: (Int) -> Unit,
    onNearEnd: () -> Unit,
    onRefreshPages: () -> Unit,
    onRefreshChapter: (Int) -> Unit,
    onRetry: (Int) -> Unit,
    onLoadPrevious: (Int) -> Unit,
    onLoadNext: (Int) -> Unit,
    onStartOver: () -> Unit,
    onOpenAuth: (String) -> Unit,
    onSolveChallenge: ((Int, String?, String?) -> Unit)?,
    selectionActions: SelectionActions?,
    onUserScrollChange: (Boolean) -> Unit,
    onExitReader: () -> Unit,
    onRetryOpen: () -> Unit,
) {
    when {
        state.restorePhase == RestorePhase.Restoring -> {
            EiSpinner(Modifier.align(Alignment.Center), color = textColor)
        }
        state.restorePhase == RestorePhase.Failed -> {
            val errorText = when (state.error) {
                "Book not found" -> stringResource(R.string.rd_book_not_found)
                "No chapters" -> stringResource(R.string.rd_no_chapters)
                "Could not load chapter", null, "" -> stringResource(R.string.rd_chapter_error)
                else -> state.error ?: stringResource(R.string.rd_chapter_error)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(EiSpace.Xl),
                ) {
                    Text(
                        text = errorText,
                        color = textColor,
                    )
                    Spacer(Modifier.height(EiSpace.M))
                    Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        EiButton(
                            onClick = onExitReader,
                            style = EiButtonStyle.Secondary,
                        ) {
                            Text(stringResource(R.string.header_back))
                        }
                        EiButton(
                            onClick = onRetryOpen,
                            style = EiButtonStyle.Primary,
                        ) {
                            Text(stringResource(R.string.rd_retry))
                        }
                    }
                }
            }
        }
        activeDocument != null && mangaPages.isNotEmpty() -> ReaderMangaPager(
            document = activeDocument,
            pages = mangaPages,
            chapterIndex = state.activeChapterIndex,
            anchor = state.anchor,
            offsetPx = state.offsetPx,
            scrollToken = state.scrollToken,
            style = mangaStyle,
            chromeVisible = chromeVisible,
            canPrevChapter = chapterPosition > 0,
            canNextChapter = chapterPosition >= 0 && chapterPosition < chapterCount - 1,
            onPrevChapter = onPrevChapter,
            onNextChapter = onNextChapter,
            onAnchor = onAnchor,
            onChapterFinished = onChapterFinished,
            onToggleChrome = onToggleChrome,
            scrubber = mangaScrubber,
            onVisiblePage = onVisiblePage,
            nextChapterFirstPage = nextChapterFirstPage,
            onNearEnd = onNearEnd,
            pageFile = mangaPageFile,
            onInvalidatePageFile = mangaInvalidatePageFile,
            isTranslated = { url -> url in mangaTranslatedPages },
            pageRevision = { url -> mangaPageRevisions[url] ?: 0 },
            translationProgress = mangaProgressLabel,
            onCancelTranslation = mangaOnCancel,
            preloadAhead = mangaPreloadAhead,
            feed = mangaFeed,
            onVisibleChapter = onVisibleChapter,
            onNearStart = onNearStart,
            // A page that still fails after 2x/1s means the chapter's CDN
            // tokens rotated: reuse the session retry, no second data path.
            onRefreshPages = onRefreshPages,
            onRefreshChapter = onRefreshChapter,
            autoScroll = autoScrollRunning,
            autoScrollSpeed = autoScrollSpeed,
            onAutoScrollEnd = onAutoScrollEnd,
        )
        state.mode == ReaderMode.Paged -> ReaderPaged(
            document = activeDocument,
            status = state.statuses[state.activeChapterIndex],
            style = displayStyle,
            contentPadding = contentPadding,
            chapterIndex = state.activeChapterIndex,
            chapterTitle = chapterTitle,
            translationLabel = labelFor(state.activeChapterIndex),
            translations = pagedTranslations,
            parallel = parallel,
            translationFirst = translationFirst,
            ttsHighlight = ttsHighlight,
            focusToken = focusToken,
            doubleTapMenu = doubleTapMenu,
            anchor = state.anchor,
            scrollToken = state.scrollToken,
            canPrevChapter = chapterPosition > 0,
            canNextChapter = chapterPosition >= 0 && chapterPosition < chapterCount - 1,
            onPrevChapter = onPrevChapter,
            onNextChapter = onNextChapter,
            onRetry = onRetry,
            onOpenAuth = onOpenAuth,
            onSolveChallenge = onSolveChallenge,
            onAnchor = onAnchor,
            onChapterFinished = onChapterFinished,
            onToggleChrome = onToggleChrome,
            selectionActions = selectionActions,
        )
        else -> ReaderFeed(
            state = state,
            style = displayStyle,
            listState = listState,
            contentPadding = contentPadding,
            translationLabelFor = labelFor,
            translations = visibleTranslations,
            chapterTitles = chapterTitles,
            parallel = parallel,
            translationFirst = translationFirst,
            ttsHighlight = ttsHighlight,
            focusToken = focusToken,
            selectionActions = selectionActions,
            onAnchor = onAnchor,
            onRetry = onRetry,
            onLoadPrevious = onLoadPrevious,
            onLoadNext = onLoadNext,
            onOpenAuth = onOpenAuth,
            onSolveChallenge = onSolveChallenge,
            onChapterFinished = onChapterFinished,
            onStartOver = onStartOver,
            onUserScrollChange = onUserScrollChange,
        )
    }
}
