package dev.eireader.feature.tts.ui

import dev.eireader.feature.tts.R
import dev.eireader.feature.tts.TtsSavedVoice
import dev.eireader.feature.tts.TtsSettings
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.TtsVoice
import dev.eireader.feature.tts.ttsResetSettings
import dev.eireader.feature.tts.ttsSkipSymbolsPreview
import dev.eireader.feature.tts.ttsSlotVoiceLabel
import dev.eireader.feature.tts.ttsTestPhrase
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsSettingsPanelContractTest {
    private val panel = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsSettingsPanel.kt")
    private val mini = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsMiniPlayer.kt")
    private val picker = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsVoicePicker.kt")
    private val sleep = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsSleepTimerSection.kt")
    private val parts = source("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsPanelParts.kt")
    private val panels = source("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderPanels.kt")
    private val screenPanels = source(
        "feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreenPanels.kt",
    )

    @Test
    fun `primary action maps every status to its Start Pause Resume label`() {
        val expected = mapOf(
            TtsStatus.Idle to R.string.rd_tts_start_tts,
            TtsStatus.Failed to R.string.rd_tts_start_tts,
            TtsStatus.Playing to R.string.rd_tts_action_pause,
            TtsStatus.Loading to R.string.rd_tts_action_pause,
            TtsStatus.Paused to R.string.rd_tts_action_resume,
        )
        for ((status, labelRes) in expected) {
            assertEquals(labelRes, ttsPrimaryActionLabelRes(ttsPrimaryAction(status)))
        }
        assertEquals(TtsPrimaryAction.Resume, ttsPrimaryAction(TtsStatus.Paused))
        assertEquals(TtsPrimaryAction.Pause, ttsPrimaryAction(TtsStatus.Playing))
        assertEquals(TtsPrimaryAction.Pause, ttsPrimaryAction(TtsStatus.Loading))
        assertEquals(TtsPrimaryAction.Start, ttsPrimaryAction(TtsStatus.Idle))
        assertEquals(TtsPrimaryAction.Start, ttsPrimaryAction(TtsStatus.Failed))
        assertTrue(panel.contains("val primaryAction = ttsPrimaryAction(status)"))
        assertTrue(panel.contains("ttsPrimaryActionLabelRes(primaryAction)"))
    }

    @Test
    fun `session is active only while playing loading or paused`() {
        assertTrue(ttsSessionActive(TtsStatus.Playing))
        assertTrue(ttsSessionActive(TtsStatus.Loading))
        assertTrue(ttsSessionActive(TtsStatus.Paused))
        assertFalse(ttsSessionActive(TtsStatus.Idle))
        assertFalse(ttsSessionActive(TtsStatus.Failed))
        assertTrue(panel.contains("val session = ttsSessionActive(status)"))
    }

    @Test
    fun `reset keeps saved voices and returns everything else to defaults`() {
        val saved = listOf(TtsSavedVoice("Morning", "v1", 1.5f, 0.8f, "engine"))
        val current = TtsSettings(
            voiceId = "v1",
            speed = 2f,
            pitch = 1.6f,
            floatingPlayer = true,
            skipSymbols = "#",
            savedVoices = saved,
        )

        val reset = ttsResetSettings(current)

        assertEquals(saved, reset.savedVoices)
        assertEquals(TtsSettings(savedVoices = saved), reset)
        assertEquals(1f, reset.speed, 0f)
        assertEquals(1f, reset.pitch, 0f)
        assertFalse(reset.floatingPlayer)
    }

    @Test
    fun `voice slot label falls back from voice name to engine then slot wording`() {
        val anna = TtsVoice(
            id = "v1",
            name = "Anna",
            locale = Locale.forLanguageTag("ru-RU"),
            quality = 1,
            engineId = "eng",
        )
        val voices = listOf(anna)
        val engineLabel: (String?) -> String = { id -> if (id == "eng") "Engine Label" else id.orEmpty() }

        assertEquals("Anna", ttsSlotVoiceLabel("v1", "eng", voices, engineLabel, "System default"))
        assertEquals("System default", ttsSlotVoiceLabel(null, null, voices, engineLabel, "System default"))
        assertEquals("Engine Label", ttsSlotVoiceLabel("gone", "eng", voices, engineLabel, "System default"))
        assertEquals(
            "Same as original",
            ttsSlotVoiceLabel("gone", null, voices, engineLabel, "Same as original"),
        )
        assertEquals(
            "System default",
            ttsSlotVoiceLabel("", null, voices, { "" }, "System default"),
        )
    }

    @Test
    fun `skip preview blanks chosen symbols and test phrase prefers visible text`() {
        assertEquals("Hello world", ttsSkipSymbolsPreview("*Hello* _world_", "*_"))
        assertEquals("*Hello*", ttsSkipSymbolsPreview("*Hello*", ""))
        assertEquals("Visible text", ttsTestPhrase("Visible text", "Translated", "Sample"))
        assertEquals("Translated", ttsTestPhrase(" ", "Translated", "Sample"))
        assertEquals("Sample", ttsTestPhrase("", "", "Sample"))
    }

    @Test
    fun `reset is a bottom section with inline confirm and stops preview`() {
        assertFalse("Reset must not be a sheet-header action", panel.contains("headerAction"))
        assertFalse(panel.contains("SheetHeaderAction"))
        assertTrue(panel.contains("TtsOverlay.ResetConfirm"))
        assertTrue(panel.contains("R.string.rd_tts_reset_confirm_title"))
        assertTrue(panel.contains("R.string.rd_tts_reset_confirm_desc"))
        val confirm = panel.substringAfter("TtsOverlay.ResetConfirm ->")
            .substringBefore("null -> Unit")
        assertTrue(confirm.contains("onPreviewStop()"))
        assertTrue(confirm.contains("onReset()"))
        val resetSection = panel.substringAfter("// 9) Reset")
        assertTrue(resetSection.contains("overlay = TtsOverlay.ResetConfirm"))
        assertTrue(resetSection.contains("stopPreview()"))
        assertTrue(resetSection.indexOf("R.string.rd_tts_reset") >= 0)
    }

    @Test
    fun `stop and focus wire only for an active session and Focus uses a location icon`() {
        assertTrue(panel.contains("onStop: (() -> Unit)? = null"))
        assertTrue(panel.contains("R.string.rd_tts_stop"))
        val sheet = panel.substringAfter("fun TtsSettingsPanel(")
        assertFalse("Start here is not duplicated in the sheet", sheet.contains("onStartHere"))
        assertFalse("the sheet never renders a Start here label", sheet.contains("R.string.rd_tts_start_here"))
        assertTrue(panels.contains("onTtsStop: (() -> Unit)? = null"))
        assertTrue(panels.contains("onStop = onTtsStop"))
        assertTrue(screenPanels.contains("stopTts: () -> Unit"))
        assertTrue(screenPanels.contains("onTtsStop = stopTts"))
        val player = panel.substringAfter("// 1) Player").substringBefore("// 2) Voice")
        assertTrue(player.contains("if (!session) {"))
        assertTrue(player.contains("if (onStop != null) {"))
        assertTrue(player.contains("if (onFocus != null) {"))
        val focus = panel.substringAfter("if (onFocus != null)").substringBefore("Text(stringResource(R.string.rd_tts_focus))")
        assertTrue(focus.contains("Icons.Filled.LocationOn"))
        assertFalse(panel.contains("Icons.Filled.Search"))
        assertTrue(panel.contains("R.string.rd_tts_start_hint"))
    }

    @Test
    fun `voice rows are action rows with slot labels and inline preview`() {
        assertFalse(
            "voice slots must not be selected=false chips",
            Regex("EiFilterChip\\(\\s*selected = false").containsMatchIn(panel),
        )
        assertTrue(Regex("EiActionRow\\(").findAll(panel).count() >= 3)
        assertTrue(panel.contains("R.string.rd_tts_voice_original_slot"))
        assertTrue(panel.contains("R.string.rd_tts_voice_translation_slot"))
        assertTrue(panel.contains("R.string.rd_tts_voice_same_as_original"))
        assertTrue(panel.contains("R.string.rd_tts_voice_system"))
        assertTrue(panel.contains("ttsSlotVoiceLabel("))
        val voiceSection = panel.substringAfter("// 2) Voice").substringBefore("// 3) Speed and pitch")
        assertTrue(voiceSection.contains("previewingSlot = TtsSlotOriginal"))
        assertTrue(voiceSection.contains("previewingSlot = TtsSlotTranslated"))
        assertTrue(voiceSection.contains("VoicePreviewAction("))
        assertTrue(voiceSection.contains("onPreviewVoice("))
        val preview = parts.substringAfter("internal fun VoicePreviewAction(")
            .substringBefore("internal fun TtsPlayPauseButton(")
        assertTrue(preview.contains("EiIconButton("))
        assertTrue(preview.contains("R.string.rd_tts_stop"))
        assertTrue(preview.contains("R.string.rd_tts_voice_preview"))
        assertTrue(panel.contains("onPreviewStop()"))
        // Each slot row passes the slot's own preview sample and stop handles.
        assertTrue(voiceSection.contains("originalPreview"))
        assertTrue(voiceSection.contains("translatedPreview"))
    }

    @Test
    fun `pitch and speed values are reset targets with 48dp touch and TalkBack labels`() {
        assertTrue(panel.contains("TtsSliderRow("))
        assertTrue(panel.contains("R.string.rd_tts_pitch_value"))
        val sliderRow = parts.substringAfter("internal fun TtsSliderRow(")
            .substringBefore("internal fun VoicePreviewAction(")
        assertTrue(sliderRow.contains("onClickLabel = resetDescription"))
        assertTrue(sliderRow.contains(".heightIn(min = EiSize.Touch)"))
        assertTrue(sliderRow.contains(".widthIn(min = EiSize.Touch)"))
        assertTrue(sliderRow.contains("onClick = onReset"))
        val speedBlock = panel.substringAfter("TtsSliderRow(")
            .substringBefore("TtsSliderRow(")
        val pitchBlock = panel.substringAfter("TtsSliderRow(\n            label = stringResource(R.string.rd_tts_pitch)")
        assertTrue(speedBlock.contains("label = stringResource(R.string.rd_tts_speed)"))
        assertTrue(speedBlock.contains("onReset = {"))
        assertTrue(speedBlock.contains("speedDraft = 1f"))
        assertTrue(pitchBlock.contains("onReset = {"))
        assertTrue(pitchBlock.contains("pitchDraft = 1f"))
        assertTrue(panel.contains("stateDescription = stringResource(R.string.rd_tts_speed_value"))
        assertTrue(panel.contains("stateDescription = stringResource(R.string.rd_tts_pitch_value"))
        assertTrue(panel.contains("R.string.rd_tts_reset"))
    }

    @Test
    fun `section order follows player voice speed playback highlight display sleep test reset`() {
        val tokens = listOf(
            "ttsStatusSummaryRes(status)",
            "R.string.rd_tts_voice_original_slot",
            "label = stringResource(R.string.rd_tts_speed)",
            "title = stringResource(R.string.rd_tts_playback)",
            "R.string.rd_tts_highlight)",
            "title = stringResource(R.string.rd_tts_player_display)",
            "timerState = sleepTimerState",
            "onTest(testPhrase)",
            "overlay = TtsOverlay.ResetConfirm",
        )
        val positions = tokens.map { token ->
            panel.indexOf(token).also { index -> assertTrue("missing $token", index >= 0) }
        }
        assertEquals(positions.sorted(), positions)
        assertTrue(picker.contains("contentScrollable = false"))
        assertTrue(picker.contains("LazyColumn("))
        assertTrue(panel.contains("if (!ready)"))
        assertTrue(panel.contains("TtsInlineLoading"))
        assertTrue(panel.contains("else if (failed)"))
        assertTrue(panel.contains("onRetry"))
        assertTrue(panel.contains("capabilities.engines.size > 1"))
        assertTrue(panel.contains("ttsSkipSymbolsPreview("))
        assertTrue(panel.contains("ttsTestPhrase("))
    }

    @Test
    fun `player card shows the active sleep timer summary and quick cancel`() {
        val player = panel.substringAfter("// 1) Player")
            .substringBefore("// 2) Voice")
        assertTrue(player.contains("R.string.rd_tts_sleep_timer_active_fmt"))
        assertTrue(player.contains("ttsSleepTimerLabel(sleepTimerState)"))
        assertTrue(player.contains("onSleepTimerCancel"))
        assertTrue(player.contains("R.string.rd_tts_sleep_timer_cancel"))
        val accordion = panel.substringAfter("TtsSleepTimerAccordion(")
            .substringBefore("// 8) Test voice")
        assertTrue(accordion.contains("timerState = sleepTimerState"))
        assertTrue(accordion.contains("enabled = session"))
        assertTrue(accordion.contains("onSleepTimerMinutes"))
        assertTrue(accordion.contains("onSleepTimerChapters"))
        assertTrue(accordion.contains("onSleepTimerCancel"))
    }

    @Test
    fun `sleep timer section keeps presets custom input and cancel behind the shared state`() {
        assertTrue(sleep.contains("internal fun TtsSleepTimerAccordion("))
        assertTrue(sleep.contains("timerState: TtsSleepTimerState?"))
        assertTrue(sleep.contains("enabled: Boolean"))
        assertTrue(sleep.contains("TtsSleepTimerPresetMinutes"))
        assertTrue(sleep.contains("TtsSleepTimerPresetChapters"))
        assertTrue(sleep.contains("EiFilterChip("))
        assertTrue(sleep.contains("EiCompactTextField("))
        assertTrue(sleep.contains("R.string.rd_tts_sleep_timer_cancel"))
        assertTrue(sleep.contains("R.string.rd_tts_sleep_timer_apply"))
        assertTrue(sleep.contains("enabled = enabled"))
        assertTrue(sleep.contains("LaunchedEffect(timerState)"))
        assertTrue(sleep.contains("minutesDraft = \"\""))
        assertTrue(sleep.contains("chaptersDraft = \"\""))
    }

    @Test
    fun `player display reports overlay permission honestly and points to tuning`() {
        val display = panel.substringAfter("// 6) Player display")
            .substringBefore("// 7) Sleep timer")
        assertTrue(display.contains("R.string.rd_tts_mini_player"))
        assertTrue(display.contains("R.string.rd_tts_floating_player"))
        assertTrue(display.contains("R.string.rd_tts_overlay_status_allowed"))
        assertTrue(display.contains("R.string.rd_tts_overlay_status_needed"))
        assertTrue(display.contains("overlayAvailable"))
        assertTrue(display.contains("overlayPrompt = true"))
        assertTrue(display.contains("R.string.rd_tts_floating_tune_hint"))
        assertTrue(panel.contains("Settings.canDrawOverlays(context)"))
    }

    @Test
    fun `overlay permission refreshes on resume and launcher return`() {
        assertFalse(panel.contains("overlayAvailable by rememberSaveable"))
        assertTrue(panel.contains("overlayAvailable by remember {"))
        assertTrue(panel.contains("LifecycleEventObserver"))
        assertTrue(panel.contains("Lifecycle.Event.ON_RESUME"))
        assertTrue(panel.contains("overlayAvailable = Settings.canDrawOverlays(context)"))
        val launcher = panel
            .substringAfter("val overlayPermissionLauncher = rememberLauncherForActivityResult(")
            .substringBefore("// One collector")
        assertTrue(launcher.contains("overlayAvailable = Settings.canDrawOverlays(context)"))
        assertTrue(launcher.contains("currentOnOverlayResync()"))
        assertTrue(panel.contains("onOverlayResync: () -> Unit = {}"))
        assertTrue(panels.contains("onTtsOverlayResync: () -> Unit = {}"))
        assertTrue(panels.contains("onOverlayResync = onTtsOverlayResync"))
        assertTrue(screenPanels.contains("onTtsOverlayResync = graph.tts::resyncOverlay"))
        val service = source(
            "feature-tts/src/main/java/dev/eireader/feature/tts/service/TtsPlaybackService.kt",
        )
        assertTrue(service.contains(".combine(ttsController.overlayResync)"))
    }

    @Test
    fun `saved voices edit the selected slot and preview legacy presets on the current engine`() {
        assertTrue(panel.contains("translatedSlot = voiceSlotTranslated"))
        val savedBranch = panel.substringAfter("TtsOverlay.SavedVoices ->").substringBefore("return")
        assertTrue(savedBranch.contains("translatedSlot = voiceSlotTranslated"))
        val savedSheet = picker
            .substringAfter("internal fun TtsSavedVoicesSheet(")
            .substringBefore("internal fun TtsDeleteSavedVoiceSheet(")
        assertTrue(savedSheet.contains("translatedSlot: Boolean = false"))
        assertTrue(savedSheet.contains("ttsSlotSelection(settings, translatedSlot)"))
        assertTrue(savedSheet.contains("settings.applySavedVoice(preset, translatedSlot)"))
        assertTrue(savedSheet.contains("preset.engineId ?: settings.engineId"))
        assertTrue(picker.contains("settings.applySavedVoice(preset, translatedSlot)"))
        val savedList = picker
            .substringAfter("savedGroups.forEach")
            .substringBefore("if (voiceGroups.isNotEmpty())")
        assertTrue(savedList.contains("preset.engineId ?: settings.engineId"))
    }

    @Test
    fun `translated preview falls back to original and preview stops on navigation`() {
        assertTrue(panel.contains("settings.translatedVoiceId ?: settings.voiceId"))
        assertTrue(panel.contains("settings.translatedEngineId ?: settings.engineId"))
        assertTrue(panel.contains("fun stopPreview()"))
        val stopBody = panel.substringAfter("fun stopPreview()").substringBefore("}")
        assertTrue(stopBody.contains("onPreviewStop()"))
        assertTrue(stopBody.contains("previewingSlot = null"))
        assertTrue(Regex("stopPreview\\(\\)").findAll(panel).count() >= 5)
        assertTrue(panel.contains("if (previewingSlot == TtsSlotOriginal)"))
        assertTrue(panel.contains("if (previewingSlot == TtsSlotTranslated)"))
        val deleteRequest = panel
            .substringAfter("onDeleteRequest = { index ->")
            .substringBefore("}")
        assertTrue(deleteRequest.contains("stopPreview()"))
        assertTrue(panel.contains("onPreviewVoice(voiceId, engineId, speed, pitch, text) {}"))
        assertTrue(screenPanels.contains("onUnavailable = {"))
        assertTrue(screenPanels.contains("onFinished = onFinished"))
    }

    @Test
    fun `unknown engine ids fall back to the localized unknown label`() {
        assertTrue(panel.contains("R.string.rd_tts_voice_engine_unknown"))
        assertTrue(panel.contains("ttsEngineLabel(id, engineLabels, systemVoiceLabel, unknownEngineLabel)"))
        assertTrue(picker.contains("ttsEngineLabel(id, engineLabels, systemEngineLabel, unknownEngineLabel)"))
        assertTrue(picker.contains("ttsEngineLabel(id, engineLabels, unknownEngineLabel, unknownEngineLabel)"))
        assertTrue(picker.contains("ttsEngineLabel(id, engineLabels, unknownEngine, unknownEngine)"))
        assertFalse(panel.contains("engineLabels[it] ?: it"))
        assertFalse(picker.contains("engineLabels[it] ?: it"))
    }

    @Test
    fun `voice picker keeps its own surfaces and the saved empty copy stays muted`() {
        assertTrue(picker.contains("internal fun TtsVoicePickerSheet("))
        assertTrue(picker.contains("internal fun TtsSavedVoicesSheet("))
        assertTrue(picker.contains("internal fun TtsDeleteSavedVoiceSheet("))
        assertTrue(picker.contains("R.string.rd_tts_saved_empty"))
        val empty = picker.substringAfter("R.string.rd_tts_saved_empty")
        assertTrue(empty.substring(0, 240).contains("LocalEiExtraColors.current.muted"))
        val overlay = panel.substringAfter("when (overlay)")
            .substringBefore("if (overlayPrompt)")
        for (branch in listOf("TtsOverlay.Voices ->", "TtsOverlay.SavedVoices ->", "TtsOverlay.DeleteSavedVoice ->")) {
            val block = overlay.substringAfter(branch).substringBefore("return")
            assertTrue("branch $branch must return before the settings sheet", block.isNotBlank())
        }
    }

    @Test
    fun `split files keep cross-file entries internal and wiring intact`() {
        val files = listOf(picker, sleep, parts)
        for (file in files) {
            assertFalse("no new public top-level function in split files", Regex("(?m)^fun ").containsMatchIn(file))
        }
        assertEquals(1, Regex("(?m)^fun ").findAll(mini).count())
        assertEquals(1, Regex("(?m)^fun ").findAll(panel).count())
        assertTrue(mini.contains("fun TtsMiniPlayer("))
        assertTrue(mini.contains("internal fun ttsMiniPlayerActions("))
        assertTrue(mini.contains("private fun MiniStopButton("))
        assertTrue(parts.contains("internal fun TtsSliderRow("))
        assertTrue(parts.contains("internal fun VoicePreviewAction("))
        assertTrue(parts.contains("internal fun TtsPlayPauseButton("))
        assertTrue(parts.contains("internal fun TtsInlineLoading("))
        assertTrue(sleep.contains("internal fun TtsSleepTimerAccordion("))
        for (call in listOf("TtsVoicePickerSheet(", "TtsSavedVoicesSheet(", "TtsDeleteSavedVoiceSheet(")) {
            assertTrue("panel must call $call", panel.contains(call))
        }
        assertTrue(panel.contains("TtsSleepTimerAccordion("))
        assertTrue(panel.contains("TtsSliderRow("))
        assertTrue(panel.contains("VoicePreviewAction("))
        assertTrue(panel.contains("TtsInlineLoading("))
        assertTrue(panel.contains("fun TtsSettingsPanel("))
        assertTrue(panels.contains("TtsSettingsPanel("))
    }

    @Test
    fun `strings cover the reset scope and pitch format in every locale`() {
        val locales = listOf(
            "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
            "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
        )
        val required = listOf(
            "rd_tts_action_resume",
            "rd_tts_voice_same_as_original",
            "rd_tts_playback",
            "rd_tts_player_display",
            "rd_tts_reset_confirm_title",
            "rd_tts_reset_confirm_desc",
            "rd_tts_overlay_status_allowed",
            "rd_tts_overlay_status_needed",
            "rd_tts_saved_count_fmt",
            "rd_tts_floating_tune_hint",
        )
        for (dir in locales) {
            val xml = source("feature-tts/src/main/res/$dir/strings.xml")
            for (key in required) {
                assertTrue("$dir missing $key", xml.contains("name=\"$key\""))
            }
            val pitch = xml.substringAfter("name=\"rd_tts_pitch_value\">")
                .substringBefore("</string>")
            assertTrue("$dir pitch text must show ×", pitch.contains("\u00d7"))
            assertTrue("$dir pitch keeps two decimals", pitch.contains("%1$.2f"))
        }
        val values = source("feature-tts/src/main/res/values/strings.xml")
        val desc = values.substringAfter("name=\"rd_tts_reset_confirm_desc\">")
            .substringBefore("</string>")
        assertTrue("reset scope names saved voices", desc.contains("Saved voices", ignoreCase = true))
        assertTrue("reset scope names the sleep timer", desc.contains("sleep timer", ignoreCase = true))
        assertTrue("reset scope says playback restarts", desc.contains("restarts", ignoreCase = true))
        assertTrue("reset scope names defaults for the restart", desc.contains("default settings", ignoreCase = true))
        assertFalse("reset scope must not claim active playback is unchanged", desc.contains("unchanged"))
        val defaultWords = mapOf(
            "values" to "defaults",
            "values-ar" to "الافتراضي",
            "values-de" to "Standardwerte",
            "values-es" to "predeterminados",
            "values-fr" to "défaut",
            "values-in" to "bawaan",
            "values-it" to "predefiniti",
            "values-pt" to "padrões",
            "values-ru" to "умолчанию",
            "values-tr" to "varsayilan",
            "values-vi" to "mặc định",
        )
        for ((dir, defaultWord) in defaultWords) {
            val xml = source("feature-tts/src/main/res/$dir/strings.xml")
            assertFalse("$dir strings must not contain U+FFFD", xml.contains('\uFFFD'))
            val localeDesc = xml.substringAfter("name=\"rd_tts_reset_confirm_desc\">")
                .substringBefore("</string>")
            assertTrue(
                "$dir reset copy must name defaults",
                localeDesc.contains(defaultWord, ignoreCase = true),
            )
            assertFalse("$dir reset copy must not be empty", localeDesc.isBlank())
        }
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
