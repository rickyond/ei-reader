package dev.eireader.feature.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.eireader.app.features.reader.document.ReaderChapter
import dev.eireader.uikit.EiDockAction
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiPlateHeader
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSlider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSplitProgress
import dev.eireader.feature.reader.Autoscroll
import dev.eireader.feature.reader.R
import dev.eireader.feature.tts.R as TtsR
import dev.eireader.feature.tts.TtsSleepTimerState
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.ui.ttsSleepTimerDescription
import dev.eireader.feature.tts.ui.ttsSleepTimerLabel
import kotlinx.coroutines.flow.StateFlow

internal const val ReaderChromeMutedAlpha = 0.70f
internal const val ReaderChromeBorderAlpha = 0.16f

/**
 * Solid reader chrome palette: the bars take the page background and ink, so
 * page text never bleeds through the menu regardless of the app theme and the
 * custom photo plates in :ui-kit.
 */
@Immutable
internal data class ReaderChromeColors(
    val surface: Color,
    val content: Color,
    val muted: Color,
    val border: Color,
) {
    companion object {
        fun from(surface: Color, content: Color): ReaderChromeColors = ReaderChromeColors(
            surface = surface,
            content = content,
            muted = content.copy(alpha = ReaderChromeMutedAlpha),
            border = content.copy(alpha = ReaderChromeBorderAlpha),
        )
    }
}

internal data class ReaderChapterJumpItem(
    val index: Int,
    val ordinal: Int,
    val title: String,
    val selected: Boolean,
)

// Chapter indices can have holes after edits; jump rows map by stored index,
// show the ordinal position, and fall back to the localized "Chapter n / N".
internal fun chapterJumpItems(
    chapters: List<ReaderChapter>,
    activeChapterIndex: Int,
    fallbackTitle: (ordinal: Int, total: Int) -> String,
): List<ReaderChapterJumpItem> = chapters.mapIndexed { position, chapter ->
    ReaderChapterJumpItem(
        index = chapter.index,
        ordinal = position + 1,
        title = chapter.title.trim().ifBlank { fallbackTitle(position + 1, chapters.size) },
        selected = chapter.index == activeChapterIndex,
    )
}

// The caption under the chapter pill names the chapter percent; a running
// sleep timer replaces it. TalkBack gets both: the timer plus chapter/percent.
internal fun readerProgressCaptionText(timerLabel: String?, percentLabel: String): String =
    timerLabel ?: percentLabel

internal fun readerProgressDescription(
    timerDescription: String?,
    chapterLabel: String,
    percentLabel: String,
): String {
    val chapter = "$chapterLabel · $percentLabel"
    return if (timerDescription == null) chapter else "$timerDescription · $chapter"
}

internal fun shouldShowTtsMiniPlayer(
    ttsSessionActive: Boolean,
    miniPlayerAlways: Boolean,
    isManga: Boolean,
): Boolean = (ttsSessionActive || miniPlayerAlways) && !isManga

internal fun shouldShowDockTtsAction(ttsEnabled: Boolean, hasMiniPlayer: Boolean): Boolean =
    ttsEnabled && !hasMiniPlayer

@Composable
internal fun ReaderChrome(
    title: String,
    bookTitle: String,
    // 1-based ordinal position in the chapter list, not the stored index.
    chapterOrdinal: Int,
    chapterCount: Int,
    chapterPercent: Int,
    canPrev: Boolean,
    canNext: Boolean,
    /** A prev/next chapter load is running: the arrows report it instead of a spinner. */
    busyPrev: Boolean = false,
    busyNext: Boolean = false,
    ttsStatus: TtsStatus,
    sleepTimer: StateFlow<TtsSleepTimerState?>,
    ttsEnabled: Boolean = true,
    manga: Boolean = false,
    mangaPage: Int = 0,
    mangaPageCount: Int = 0,
    onMangaPageChange: (Int) -> Unit = {},
    onMangaPageChangeFinished: () -> Unit = {},
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    // Translation state: shown as a subtitle suffix and dock action state
    // instead of a header button.
    translationOn: Boolean = false,
    translationStatus: String? = null,
    showRetranslate: Boolean = false,
    retranslateEnabled: Boolean = true,
    retranslateBusy: Boolean = false,
    onRetranslate: () -> Unit = {},
    autoScrollEnabled: Boolean = false,
    autoScrollSupported: Boolean = true,
    autoScrollUnsupportedHint: String? = null,
    autoScrollSpeed: Int = Autoscroll.DefaultSpeed,
    onAutoScrollToggle: () -> Unit = {},
    onAutoScrollSpeedChange: (Int) -> Unit = {},
    onAutoScrollSpeedDragChange: (Boolean) -> Unit = {},
    onTts: () -> Unit,
    onTranslation: () -> Unit,
    onJumpToChapters: () -> Unit = {},
    // Manga lettering is optional at the build level; the action appears only where it exists.
    translationAvailable: Boolean = false,
    onStyle: () -> Unit,
    onMore: () -> Unit,
    onDismiss: () -> Unit,
    colors: ReaderChromeColors,
    modifier: Modifier = Modifier,
    ttsMiniPlayer: (@Composable () -> Unit)? = null,
) {
    val ttsActive = ttsStatus == TtsStatus.Playing || ttsStatus == TtsStatus.Loading
    val ttsSession = ttsActive || ttsStatus == TtsStatus.Paused
    val headerSubtitle = if (translationStatus.isNullOrBlank()) {
        bookTitle
    } else {
        "$bookTitle · $translationStatus"
    }
    Box(modifier = modifier.fillMaxSize()) {
        // A tap outside the bars closes the menu. This layer lives inside the
        // chrome so it is guaranteed above the page and below both surfaces.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        waitForUpOrCancellation()?.consume()
                        onDismiss()
                    }
                },
        )
        Column(
            Modifier
                .zIndex(1f)
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            EiPlateHeader(
                title = title,
                subtitle = headerSubtitle,
                subtitleFirst = true,
                titleMaxLines = 1,
                containerColor = colors.surface,
                contentColor = colors.content,
                mutedColor = colors.muted,
                navigation = {
                    ReaderIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.header_back),
                        tint = colors.content,
                        onClick = onBack,
                    )
                },
                actions = {
                    if (showRetranslate) {
                        ReaderIconButton(
                            icon = Icons.Outlined.Translate,
                            contentDescription = stringResource(R.string.rd_retranslate),
                            tint = if (retranslateEnabled) colors.content else colors.muted,
                            enabled = retranslateEnabled,
                            busy = retranslateBusy,
                            busyDescription = stringResource(R.string.rd_translation_loading),
                            onClick = onRetranslate,
                        )
                    }
                    ReaderIconButton(
                        icon = if (autoScrollEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = when {
                            !autoScrollSupported -> autoScrollUnsupportedHint
                                ?: stringResource(R.string.rd_autoscroll)
                            autoScrollEnabled -> stringResource(R.string.rd_autoscroll_stop)
                            else -> stringResource(R.string.rd_autoscroll)
                        },
                        tint = if (autoScrollEnabled) colors.content else colors.muted,
                        selected = autoScrollEnabled,
                        enabled = autoScrollSupported,
                        onClick = onAutoScrollToggle,
                    )
                },
                progress = {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(colors.border),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth((chapterPercent / 100f).coerceIn(0f, 1f))
                                .height(2.dp)
                                .background(colors.content),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (autoScrollEnabled && autoScrollSupported) {
                Spacer(Modifier.height(EiSpace.Xs))
                ReaderAutoscrollPill(
                    speed = autoScrollSpeed,
                    onSpeedChange = onAutoScrollSpeedChange,
                    onDragChange = onAutoScrollSpeedDragChange,
                    containerColor = colors.surface,
                    contentColor = colors.content,
                    borderColor = colors.border,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EiSize.ScreenPad),
                )
            }
        }

        Surface(
            modifier = Modifier
                .zIndex(1f)
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = EiSize.ScreenPad, vertical = EiSpace.Xs)
                .fillMaxWidth(),
            shape = RoundedCornerShape(EiRadius.Sheet),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(Modifier.padding(horizontal = EiSpace.M, vertical = EiSpace.S)) {
                if (ttsMiniPlayer != null) {
                    ttsMiniPlayer()
                    Spacer(Modifier.height(EiSpace.Xs))
                }
                if (manga && mangaPageCount > 1) {
                    MangaPageScrubber(
                        page = mangaPage,
                        pageCount = mangaPageCount,
                        onPageChange = onMangaPageChange,
                        onPageChangeFinished = onMangaPageChangeFinished,
                        colors = colors,
                    )
                    Spacer(Modifier.height(EiSpace.Xs))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ReaderIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.rd_prev_chapter),
                        tint = colors.content,
                        enabled = canPrev && !busyPrev,
                        busy = busyPrev,
                        busyDescription = stringResource(R.string.rd_chapter_loading),
                        onClick = onPrev,
                    )
                    ReaderChapterProgress(
                        chapterOrdinal = chapterOrdinal,
                        chapterCount = chapterCount,
                        chapterPercent = chapterPercent,
                        sleepTimer = sleepTimer,
                        colors = colors,
                        onJumpToChapters = onJumpToChapters,
                    )
                    ReaderIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.rd_next_chapter),
                        tint = colors.content,
                        enabled = canNext && !busyNext,
                        busy = busyNext,
                        busyDescription = stringResource(R.string.rd_chapter_loading),
                        onClick = onNext,
                    )
                }
                Spacer(Modifier.height(EiSpace.Xs))
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // While the mini player shows transport and status it owns
                    // the TTS controls, including its settings entry; the dock
                    // keeps only one TTS affordance.
                    if (shouldShowDockTtsAction(ttsEnabled, ttsMiniPlayer != null)) {
                        EiDockAction(
                            icon = Icons.Outlined.RecordVoiceOver,
                            label = ttsLabel(ttsStatus),
                            active = ttsSession,
                            contentColor = colors.content,
                            labelColor = colors.muted,
                            activeColor = colors.content,
                            onClick = onTts,
                        )
                    }
                    if (!manga || translationAvailable) {
                        EiDockAction(
                            icon = Icons.Outlined.Translate,
                            label = stringResource(R.string.rd_translation),
                            active = translationOn,
                            stateDescription = translationStatus,
                            contentColor = colors.content,
                            labelColor = colors.muted,
                            activeColor = colors.content,
                            onClick = onTranslation,
                        )
                    }
                    EiDockAction(
                        icon = if (manga) Icons.Outlined.Tune else Icons.Outlined.FormatSize,
                        label = if (manga) {
                            stringResource(R.string.rd_settings)
                        } else {
                            stringResource(R.string.rd_style)
                        },
                        contentColor = colors.content,
                        labelColor = colors.muted,
                        activeColor = colors.content,
                        onClick = onStyle,
                    )
                    if (!manga) {
                        EiDockAction(
                            icon = Icons.Outlined.MoreVert,
                            label = stringResource(R.string.rd_more),
                            contentColor = colors.content,
                            labelColor = colors.muted,
                            activeColor = colors.content,
                            onClick = onMore,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ttsLabel(status: TtsStatus): String {
    val active = status == TtsStatus.Playing || status == TtsStatus.Loading
    return when {
        status == TtsStatus.Loading -> stringResource(TtsR.string.rd_tts_loading)
        active -> stringResource(TtsR.string.rd_tts_playing)
        status == TtsStatus.Paused -> stringResource(TtsR.string.rd_tts_paused)
        else -> stringResource(R.string.rd_tts)
    }
}

// A pill above the chapter dock: page text plus a full-width 48dp slider. It
// exists only while the manga chrome is open, and the drag only seeks the
// viewer; the reading anchor is saved once when the drag finishes.
@Composable
private fun MangaPageScrubber(
    page: Int,
    pageCount: Int,
    onPageChange: (Int) -> Unit,
    onPageChangeFinished: () -> Unit,
    colors: ReaderChromeColors,
) {
    val label = stringResource(R.string.rd_manga_page_fmt, page + 1, pageCount)
    Surface(
        shape = RoundedCornerShape(EiRadius.Plate),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = EiSize.Touch)
                .padding(start = EiSpace.L, end = EiSpace.S),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.content,
                maxLines = 1,
            )
            Spacer(Modifier.width(EiSpace.M))
            EiSlider(
                value = mangaScrubberValue(page, pageCount),
                onValueChange = { value ->
                    onPageChange(mangaScrubberPage(value - 1f, pageCount))
                },
                valueRange = 1f..pageCount.toFloat(),
                steps = (pageCount - 2).coerceAtLeast(0),
                onValueChangeFinished = onPageChangeFinished,
                contentDescription = label,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun ReaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean? = null,
    busy: Boolean = false,
    busyDescription: String? = null,
) {
    EiIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        enabled = enabled,
        selected = selected,
        tint = tint,
        busy = busy,
        busyDescription = busyDescription,
    )
}

/**
 * Chapter progress in the bottom dock: a card-style split pill (chapters X/Y)
 * with the chapter percent under it. Tapping the block opens the chapter jump
 * sheet. While a sleep timer runs the caption shows its countdown instead of
 * the percent. Width follows the font scale, exactly like the book cards, or
 * the split numbers clip at 200% text.
 */
@Composable
private fun ReaderChapterProgress(
    chapterOrdinal: Int,
    chapterCount: Int,
    chapterPercent: Int,
    sleepTimer: StateFlow<TtsSleepTimerState?>,
    colors: ReaderChromeColors,
    onJumpToChapters: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val timer by sleepTimer.collectAsState()
    val timerState = timer
    val timerLabel = timerState?.let { ttsSleepTimerLabel(it) }
    val timerDescription = timerState?.let { ttsSleepTimerDescription(it) }
    val percentLabel = stringResource(R.string.rd_percent_fmt, chapterPercent)
    val chapterLabel = stringResource(R.string.rd_chapter_fmt, chapterOrdinal, chapterCount)
    val caption = readerProgressCaptionText(timerLabel, percentLabel)
    val description = readerProgressDescription(timerDescription, chapterLabel, percentLabel)
    val jumpLabel = stringResource(R.string.rd_chapters)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = EiSize.Touch)
            .clip(RoundedCornerShape(EiRadius.Large))
            .clickable(role = Role.Button, onClickLabel = jumpLabel, onClick = onJumpToChapters),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = EiSpace.S)
                .clearAndSetSemantics { contentDescription = description },
        ) {
            EiSplitProgress(
                read = chapterOrdinal,
                total = chapterCount,
                modifier = Modifier
                    .width(EiSize.SplitProgress * fontScale)
                    .height(EiSize.SplitProgressHeight * fontScale),
                contentDescription = null,
                contentColor = colors.content,
                accentColor = colors.content,
                onAccentColor = colors.surface,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
