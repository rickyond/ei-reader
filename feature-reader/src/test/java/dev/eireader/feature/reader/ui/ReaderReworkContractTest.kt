package dev.eireader.feature.reader.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Source-level contracts for the reader rework: solid reader-palette chrome,
// clean header (autoscroll only), TTS dock dedupe, 48dp targets, chapter jump
// sheet, shared reading controls, reset scope and the ReaderScreen file split.
class ReaderReworkContractTest {
    private val chrome = source("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderChrome.kt")
    private val panels = source("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderPanels.kt")
    private val controls = source("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt")
    private val screen = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreen.kt")
    private val screenTts = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenTts.kt")
    private val screenPanels = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenPanels.kt")
    private val screenChrome = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenChrome.kt")
    private val screenEffects = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenEffects.kt")
    private val ttsPanel = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsSettingsPanel.kt")
    private val ttsMiniPlayer = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsMiniPlayer.kt")
    private val ttsParts = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsPanelParts.kt")
    private val settings = source(
        "app/src/main/java/dev/eireader/app/features/settings/ui/ReaderSettingsScreen.kt",
    )

    @Test
    fun `chrome is solid reader-palette ink and not app card or app color scheme`() {
        assertFalse("chrome must not use app card plates", chrome.contains("eiCardSurface"))
        assertFalse(
            "chrome surfaces must not fall back to the app color scheme",
            chrome.contains("MaterialTheme.colorScheme"),
        )
        val header = chrome.substringAfter("EiPlateHeader(").substringBefore("Surface(")
        assertTrue(header.contains("containerColor = colors.surface"))
        assertTrue(header.contains("contentColor = colors.content"))
        assertTrue(header.contains("mutedColor = colors.muted"))
        val dock = chrome.substringAfter("Surface(").substringBefore("Row(")
        assertTrue(dock.contains("color = colors.surface"))
        assertTrue(dock.contains("tonalElevation = 0.dp"))
        assertTrue(dock.contains("shadowElevation = 0.dp"))
        assertTrue(screen.contains("ReaderChromeColors.from(pageBackground, textColor)"))
    }

    @Test
    fun `window padding and back chain stay wired in the split screen`() {
        assertTrue(screen.contains("WindowInsets.safeDrawing.asPaddingValues()"))
        assertTrue(screen.contains("WindowInsets.displayCutout.asPaddingValues()"))
        assertTrue(screen.contains("cutoutTopDp = cutoutInsets.calculateTopPadding().value"))
        assertTrue(screen.contains("cutoutBottomDp = cutoutInsets.calculateBottomPadding().value"))
        val back = screen.substringAfter("BackHandler {").substringBefore("val activeDocument")
        assertTrue(back.contains("readerBackAction(panelOpen = panel != null, chromeVisible = chromeVisible)"))
        assertTrue(back.contains("ReaderBackAction.ClosePanel -> panel = null"))
        assertTrue(back.contains("ReaderBackAction.HideChrome -> chromeVisible = false"))
        assertTrue(back.contains("ReaderBackAction.Exit ->"))
        assertTrue(back.contains("exitReader()"))
    }

    @Test
    fun `header keeps back, retranslate before autoscroll while translation and browser live in panels`() {
        val header = chrome.substringAfter("EiPlateHeader(").substringBefore("Surface(")
        assertTrue(header.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue(header.contains("Icons.Filled.Pause"))
        assertTrue(header.contains("Icons.Filled.PlayArrow"))
        assertTrue("retranslate is a header button", header.contains("Icons.Outlined.Translate"))
        assertTrue("retranslate uses its localized label", header.contains("rd_retranslate"))
        assertFalse("browser is no longer a header button", header.contains("Icons.Outlined.Public"))
        val actions = header.substringAfter("actions = {").substringBefore("progress = {")
        assertTrue("retranslate is gated by showRetranslate", actions.contains("if (showRetranslate) {"))
        assertTrue(actions.contains("onClick = onRetranslate"))
        assertTrue(actions.contains("busy = retranslateBusy"))
        assertTrue(actions.contains("enabled = retranslateEnabled"))
        assertTrue(
            "retranslate sits before the autoscroll toggle",
            actions.indexOf("rd_retranslate") in 0 until actions.indexOf("Icons.Filled.Pause"),
        )
        assertTrue(header.contains("ReaderAutoscrollPill("))
        assertTrue(chrome.contains("bookTitle \u00b7 \$translationStatus"))
        assertTrue(chrome.contains("stateDescription = translationStatus"))
        val more = panels.substringAfter("fun ReaderMorePanel(")
            .substringBefore("fun ReaderChaptersPanel(")
        assertTrue(more.contains("Icons.Outlined.Public"))
        assertTrue(more.contains("rd_open_web_desc"))
        assertTrue(more.contains("Icons.Outlined.Translate"))
        assertTrue(more.contains("rd_retranslate"))
        assertTrue(panels.contains("ReaderPanel.Translation -> translationPanel(bookUrl, manga, onDismiss)"))
    }

    @Test
    fun `reader screen passes retranslate state to the header action`() {
        val call = screen.substringAfter("ReaderChrome(")
        assertTrue(call.contains("showRetranslate = chapterReady && hasPair"))
        assertTrue(call.contains("retranslateEnabled = canRetranslate"))
        assertTrue(call.contains("retranslateBusy = state.activeChapterIndex in retranslatingChapters.value"))
        assertTrue(call.contains("onRetranslate = retranslateChapter"))
        assertTrue(chrome.contains("showRetranslate: Boolean = false"))
        assertTrue(chrome.contains("retranslateEnabled: Boolean = true"))
        assertTrue(chrome.contains("retranslateBusy: Boolean = false"))
        assertTrue(chrome.contains("onRetranslate: () -> Unit = {}"))
    }

    @Test
    fun `progress pill is accessible with a 48dp target and mini player buttons keep 48dp`() {
        val progress = chrome.substringAfter("private fun ReaderChapterProgress(")
        assertTrue(progress.contains(".heightIn(min = EiSize.Touch)"))
        assertTrue(progress.contains("clickable(role = Role.Button, onClickLabel = jumpLabel, onClick = onJumpToChapters)"))
        assertTrue(progress.contains("clearAndSetSemantics { contentDescription = description }"))
        assertTrue(progress.contains("readerProgressCaptionText(timerLabel, percentLabel)"))
        assertTrue(progress.contains("readerProgressDescription(timerDescription, chapterLabel, percentLabel)"))
        assertTrue(ttsMiniPlayer.contains("size(EiSize.Touch)"))
        assertTrue(ttsParts.contains("size(maxOf(size, EiSize.Touch))"))
    }

    @Test
    fun `mini player is the single tts affordance while visible and opens tts settings`() {
        assertTrue(chrome.contains("if (shouldShowDockTtsAction(ttsEnabled, ttsMiniPlayer != null))"))
        assertEquals(1, Regex("Icons\\.Outlined\\.RecordVoiceOver").findAll(chrome).count())
        assertTrue(chrome.contains("if (ttsMiniPlayer != null) {"))
        assertTrue(chrome.contains("ttsMiniPlayer()"))
        assertTrue(screen.contains("shouldShowTtsMiniPlayer("))
        assertTrue(screen.contains("miniPlayerAlways = ttsSettings.miniPlayerAlways"))
        assertTrue(screen.contains("readerTtsMiniPlayerContent("))
        assertTrue(screen.contains("panel = ReaderPanel.Tts"))
        assertTrue(screenTts.contains("TtsMiniPlayer("))
        assertTrue(screenTts.contains("onOpenSettings = onOpenSettings"))
        assertTrue(
            ttsMiniPlayer.contains(
                "ttsMiniPlayerActions(session = session, hasSettings = onOpenSettings != null)",
            ),
        )
        val miniPlayer = ttsMiniPlayer.substringAfter("fun TtsMiniPlayer(")
            .substringBefore("private fun MiniIconAction(")
        assertTrue(miniPlayer.contains("TtsMiniPlayerAction.Stop"))
        assertTrue(miniPlayer.contains("TtsMiniPlayerAction.StartHere"))
        assertFalse("Focus lives in the TTS sheet, not the dock row", miniPlayer.contains("Icons.Filled.Search"))
        val sheet = ttsPanel.substringAfter("fun TtsSettingsPanel(")
        assertFalse("Start here is not duplicated in the TTS sheet", sheet.contains("onStartHere"))
        assertTrue(ttsPanel.contains("onStop: (() -> Unit)? = null"))
        assertTrue(ttsPanel.contains("onFocus: (() -> Unit)? = null"))
        assertTrue(ttsPanel.contains("R.string.rd_tts_focus"))
        assertTrue(ttsMiniPlayer.contains("R.string.rd_tts_start_here"))
        assertFalse("Focus uses a location marker, not Search", ttsPanel.contains("Icons.Filled.Search"))
        assertTrue(screenPanels.contains("onTtsStop = stopTts"))
        assertTrue(screenPanels.contains("onTtsFocus = focusTts"))
        assertFalse(screenPanels.contains("onTtsStartHere"))
        assertTrue(screen.contains("stopTts = ttsActions.stop"))
    }

    @Test
    fun `chapter jump sheet maps stored indices and the scrubber helper drives the slider`() {
        assertTrue(panels.contains("ReaderPanel.Chapters -> ReaderChaptersPanel("))
        val chapterPanel = panels.substringAfter("private fun ReaderChaptersPanel(")
        assertTrue(chapterPanel.contains("chapterJumpItems("))
        assertTrue(chapterPanel.contains("contentScrollable = false"))
        assertTrue(chapterPanel.contains("LazyColumn("))
        assertTrue(chapterPanel.contains("items(items, key = { it.index })"))
        assertFalse("chapter rows must be lazy, not composed eagerly", chapterPanel.contains("items.forEach"))
        assertTrue(chapterPanel.contains("rememberLazyListState(initialFirstVisibleItemIndex = activePosition)"))
        assertTrue(chapterPanel.contains("rd_chapter_current"))
        assertTrue(chapterPanel.contains("onSelectChapter(item.index)"))
        assertTrue(screen.contains("panel = ReaderPanel.Chapters"))
        assertTrue(chrome.contains("value = mangaScrubberValue(page, pageCount)"))
        assertTrue(chrome.contains("onPageChange(mangaScrubberPage(value - 1f, pageCount))"))
        assertTrue(chrome.contains("onValueChangeFinished = onPageChangeFinished"))
    }

    @Test
    fun `reading controls have one source and reset stays scoped to style`() {
        val more = panels.substringAfter("fun ReaderMorePanel(")
            .substringBefore("fun ReaderChaptersPanel(")
        assertTrue(more.contains("ReaderReadingControls("))
        assertTrue(more.contains("hostedInSheet = true"))
        assertTrue(more.contains("showAutoScrollSpeed = false"))
        assertFalse(more.contains("SettingsSwitchRow("))
        assertTrue(settings.contains("ReaderReadingControls("))
        assertFalse(settings.contains("showAutoScrollSpeed = false"))
        assertTrue(controls.contains("fun ReaderReadingControls("))
        assertTrue(controls.contains("if (showAutoScrollSpeed)"))
        assertTrue(controls.contains("rd_reset_confirm_desc"))
        assertTrue(controls.contains("if (resetConfirm && !hostedInSheet)"))
        assertTrue(settings.contains("onReset = { updateStyle(ReaderStyle.Default) }"))
        val stylePanel = panels.substringAfter("private fun ReaderStylePanel(")
            .substringBefore("@Composable\nprivate fun ReaderMorePanel(")
        assertTrue(stylePanel.contains("onStylePreview(ReaderStyle.Default)"))
        assertFalse(stylePanel.contains("onStyleCommit(ReaderStyle.Default)"))
        assertFalse(stylePanel.contains("onMangaStyleChange"))
        val resetBlock = controls.substringAfter("description = stringResource(R.string.rd_reset_confirm_desc)")
        assertTrue(resetBlock.substringBefore("content = {}").contains("onReset()"))
    }

    @Test
    fun `error state back exits through exitReader instead of raw onBack`() {
        val surface = source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenSurface.kt")
        assertTrue(screen.contains("onExitReader = exitReader"))
        assertTrue(surface.contains("onExitReader: () -> Unit"))
        assertTrue(surface.contains("onClick = onExitReader"))
        assertTrue(surface.contains("R.string.header_back"))
        assertFalse("surface must not keep a raw onBack parameter", surface.contains("onBack"))
        assertFalse("error state must not bypass exitReader", screen.contains("onBack = onBack"))
    }

    @Test
    fun `auto hide keys active chapter and floating player uses the list ordinal`() {
        val autoHide = screenEffects.substringAfter("internal fun ReaderChromeAutoHideEffect(")
        val keys = autoHide.substringAfter("LaunchedEffect(").substringBefore(") {")
        assertTrue("activeChapterIndex must restart auto-hide", keys.contains("activeChapterIndex"))
        assertTrue(screen.contains("floatingChapterOrdinal(chapterPosition, chapterCount)"))
        assertFalse(screen.contains("chapterNumber = state.activeChapterIndex"))
    }

    @Test
    fun `pending chrome hide and retranslate cleanup stay cancellation safe`() {
        val focus = screenTts.substringAfter("val focusTtsBlock: () -> Unit = {")
            .substringBefore("val ttsAdjacentParagraph")
        assertTrue(focus.contains("pendingHideChrome?.cancel()"))
        assertTrue(focus.contains("pendingHideChrome = scope.launch"))
        assertTrue(screenTts.contains("LaunchedEffect(chromeVisible)"))
        assertTrue(screenTts.contains("onDispose { pendingHideChrome?.cancel() }"))
        assertTrue(screen.contains("chromeVisible = chromeVisible"))
        assertFalse(screenChrome.contains(".invokeOnCompletion"))
        val retranslate = screenChrome.substringAfter("internal fun retranslateChapterAction(")
        assertTrue(retranslate.contains("finally"))
        assertTrue(retranslate.contains("retranslatingChapters.value = retranslatingChapters.value - index"))
    }

    @Test
    fun `reader screen is split into cohesive layers while keeping the entry point`() {
        assertTrue(screen.contains("fun ReaderScreen("))
        assertTrue(screen.contains("ReaderRulesReloadEffects("))
        assertTrue(screen.contains("ReaderTtsFollowEffect("))
        assertTrue(screen.contains("readerTtsMiniPlayerContent("))
        assertTrue(screen.contains("ReaderTtsFloatingLayer("))
        assertTrue(screen.contains("ReaderPanelsLayer("))
        assertTrue(
            source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenEffects.kt")
                .contains("internal fun ReaderRulesReloadEffects("),
        )
        assertTrue(
            source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenSurface.kt")
                .contains("internal fun BoxScope.ReaderContent("),
        )
        assertTrue(
            source("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenState.kt")
                .contains("internal fun pausedFollowAction("),
        )
        assertTrue(screenPanels.contains("internal fun ReaderPanelsLayer("))
    }

    @Test
    fun `tts notification permission is requested only when starting`() {
        val toggle = screenTts.substringAfter("val toggleTts: () -> Unit = {")
            .substringBefore("val stopTts")
        val beforeStart = toggle
            .substringBefore("if (status == TtsStatus.Idle || status == TtsStatus.Failed) {")
        assertFalse(beforeStart.contains("ensureTtsNotificationPermission()"))
        val startBranch = toggle
            .substringAfter("if (status == TtsStatus.Idle || status == TtsStatus.Failed) {")
            .substringBefore("} else {")
        assertTrue(startBranch.contains("ensureTtsNotificationPermission()"))
        val toggleBranch = toggle.substringAfter("} else {")
        assertFalse(toggleBranch.contains("ensureTtsNotificationPermission()"))
        val startHere = screenTts.substringAfter("val startTtsHere: () -> Unit = {")
            .substringBefore("// Focus closes")
        assertTrue(startHere.contains("ensureTtsNotificationPermission()"))
        assertTrue(screenTts.contains("shouldShowRequestPermissionRationale"))
        assertTrue(screenTts.contains("notificationRequested"))
        assertTrue(screenTts.contains("notificationDenied"))
    }

    private fun source(path: String): String = File(repoRoot, path).readText()

    private companion object {
        val repoRoot: File = generateSequence(
            File(requireNotNull(System.getProperty("user.dir"))),
        ) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile }
            ?: error("repository root not found")
    }
}
