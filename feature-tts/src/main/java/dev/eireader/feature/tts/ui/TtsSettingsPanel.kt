package dev.eireader.feature.tts.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.Voice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.feature.tts.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSlider
import dev.eireader.uikit.EiSwatchDot
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SheetSection
import dev.eireader.feature.tts.TtsCapabilities
import dev.eireader.feature.tts.TtsCommonSkipSymbols
import dev.eireader.feature.tts.TtsMaxPitch
import dev.eireader.feature.tts.TtsMaxSpeed
import dev.eireader.feature.tts.TtsMinPitch
import dev.eireader.feature.tts.TtsMinSpeed
import dev.eireader.feature.tts.TtsPitchStep
import dev.eireader.feature.tts.TtsSettings
import dev.eireader.feature.tts.TtsSleepTimerState
import dev.eireader.feature.tts.TtsSpeedStep
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.feature.tts.ttsEngineLabel
import dev.eireader.feature.tts.ttsSkipSymbolsPreview
import dev.eireader.feature.tts.ttsSlotVoiceLabel
import dev.eireader.feature.tts.ttsSliderSteps
import dev.eireader.feature.tts.ttsTestPhrase
import dev.eireader.feature.tts.toggleTtsSkipSymbol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.eireader.uikit.EiTextField

private val TtsSpeedSliderSteps = ttsSliderSteps(TtsMinSpeed..TtsMaxSpeed, TtsSpeedStep)
private val TtsPitchSliderSteps = ttsSliderSteps(TtsMinPitch..TtsMaxPitch, TtsPitchStep)

// Names for ReaderPalette.highlightColors in the same order.
private val TtsHighlightColorLabels = listOf(
    R.string.tts_hl_gold,
    R.string.tts_hl_plum,
    R.string.tts_hl_orchid,
    R.string.tts_hl_sage,
    R.string.tts_hl_teal,
    R.string.tts_hl_sky,
    R.string.tts_hl_coral,
    R.string.tts_hl_salmon,
    R.string.tts_hl_honey,
    R.string.tts_hl_taupe,
    R.string.tts_hl_violet,
    R.string.tts_hl_sand,
)

private enum class TtsSettingSection { Playback, Highlight, PlayerDisplay, SleepTimer, TestVoice, Reset }

// Secondary TTS surfaces. They replace the settings sheet instead of stacking
// a second ModalBottomSheet on top of it (one sheet window at a time).
private enum class TtsOverlay { Voices, SavedVoices, DeleteSavedVoice, ResetConfirm }

private const val TtsSlotOriginal = "original"
private const val TtsSlotTranslated = "translated"

internal enum class TtsPrimaryAction { Start, Pause, Resume }

/** One primary button per transport state: Start when idle/failed, Resume when paused. */
internal fun ttsPrimaryAction(status: TtsStatus): TtsPrimaryAction = when (status) {
    TtsStatus.Playing, TtsStatus.Loading -> TtsPrimaryAction.Pause
    TtsStatus.Paused -> TtsPrimaryAction.Resume
    TtsStatus.Idle, TtsStatus.Failed -> TtsPrimaryAction.Start
}

/** A live transport session: Playing, Loading or Paused (Stop/Focus/sleep timer are session-only). */
internal fun ttsSessionActive(status: TtsStatus): Boolean =
    status == TtsStatus.Playing || status == TtsStatus.Loading || status == TtsStatus.Paused

internal fun ttsPrimaryActionLabelRes(action: TtsPrimaryAction): Int = when (action) {
    TtsPrimaryAction.Start -> R.string.rd_tts_start_tts
    TtsPrimaryAction.Pause -> R.string.rd_tts_action_pause
    TtsPrimaryAction.Resume -> R.string.rd_tts_action_resume
}

internal fun ttsStatusSummaryRes(status: TtsStatus): Int = when (status) {
    TtsStatus.Idle -> R.string.rd_tts_idle_desc
    TtsStatus.Loading -> R.string.rd_tts_loading
    TtsStatus.Playing -> R.string.rd_tts_playing
    TtsStatus.Paused -> R.string.rd_tts_paused
    TtsStatus.Failed -> R.string.rd_tts_status_failed
}

/**
 * The settings sheet in the reader, ordered by use: Player (status + one
 * Start/Pause/Resume action, session-only Stop/Focus, timer quick cancel) →
 * Voice → Speed/Pitch → Playback → Highlight → Player display → Sleep timer →
 * Test voice → Reset. Transport extras (chapter/chunk skips) stay in the mini
 * and floating players (FR-054, 6.6).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsSettingsPanel(
    settings: TtsSettings,
    capabilities: TtsCapabilities,
    status: TtsStatus,
    message: String?,
    ttsPreviewText: String = "",
    ttsPreviewTranslatedText: String = "",
    highlight: Boolean,
    highlightColor: Long,
    highlightParagraphColor: Long,
    highlightColors: List<Long>,
    onSettingsChange: (TtsSettings) -> Unit,
    onTest: (String) -> Unit,
    onReset: () -> Unit,
    onRetry: () -> Unit,
    onToggle: () -> Unit,
    onStop: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    onHighlightChange: (Boolean) -> Unit,
    onHighlightColorChange: (Long) -> Unit,
    onParagraphColorChange: (Long) -> Unit,
    onDismiss: () -> Unit,
    onDiscoverVoices: () -> Unit = {},
    onPreviewVoice: (String?, String?, Float, Float, String, () -> Unit) -> Unit =
        { _, _, _, _, _, _ -> },
    onPreviewStop: () -> Unit = {},
    onOverlayResync: () -> Unit = {},
    sleepTimer: StateFlow<TtsSleepTimerState?>? = null,
    onSleepTimerMinutes: (Int) -> Unit = {},
    onSleepTimerChapters: (Int) -> Unit = {},
    onSleepTimerCancel: () -> Unit = {},
) {
    val ready = capabilities.ready
    val failed = status == TtsStatus.Failed
    val session = ttsSessionActive(status)
    val primaryAction = ttsPrimaryAction(status)
    val testText = stringResource(R.string.rd_tts_test_text)
    val originalPreview = ttsPreviewText.ifBlank { testText }
    val translatedPreview = ttsPreviewTranslatedText.ifBlank { originalPreview }
    val testPhrase = ttsTestPhrase(ttsPreviewText, ttsPreviewTranslatedText, testText)
    var section by rememberSaveable { mutableStateOf<TtsSettingSection?>(null) }
    var overlay by rememberSaveable { mutableStateOf<TtsOverlay?>(null) }
    // Which voice slot the picker edits: the original-language voice or the
    // independent translated-text voice (FR-040).
    var voiceSlotTranslated by rememberSaveable { mutableStateOf(true) }
    val voicePreviewText = if (voiceSlotTranslated) translatedPreview else originalPreview
    var previewingSlot by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    // The floating player works in-app without any permission. The system
    // overlay over OTHER apps needs the non-standard overlay grant, so it is a
    // separate opt-in (never AlertDialog: our own sheet explains it).
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayPrompt by rememberSaveable { mutableStateOf(false) }
    // Read from the system on every resume/return, never persisted: the grant
    // can be revoked in system settings while the reader is in the background.
    var overlayAvailable by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    val currentOnOverlayResync by rememberUpdatedState(onOverlayResync)
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        overlayAvailable = Settings.canDrawOverlays(context)
        currentOnOverlayResync()
        overlayPrompt = false
    }
    // One collector for the timer: the Player summary and the Sleep timer
    // section share it, so the 1 Hz tick is not collected twice.
    val emptySleepTimer = remember { MutableStateFlow<TtsSleepTimerState?>(null) }
    val sleepTimerState = (sleepTimer ?: emptySleepTimer).collectAsState().value
    val engineLabels = remember(capabilities.engines) {
        capabilities.engines.associate { it.id to it.label }
    }
    val systemVoiceLabel = stringResource(R.string.rd_tts_voice_system)
    val unknownEngineLabel = stringResource(R.string.rd_tts_voice_engine_unknown)
    val sameAsOriginalLabel = stringResource(R.string.rd_tts_voice_same_as_original)
    val engineLabelOf: (String?) -> String = { id ->
        ttsEngineLabel(id, engineLabels, systemVoiceLabel, unknownEngineLabel)
    }
    val originalVoiceLabel = ttsSlotVoiceLabel(
        voiceId = settings.voiceId,
        engineId = settings.engineId,
        voices = capabilities.voices,
        engineLabel = engineLabelOf,
        fallback = systemVoiceLabel,
    )
    val translatedSlotEngine = settings.translatedEngineId ?: settings.engineId
    val translatedVoiceLabel = if (settings.translatedVoiceId == null) {
        sameAsOriginalLabel
    } else {
        ttsSlotVoiceLabel(
            voiceId = settings.translatedVoiceId,
            engineId = translatedSlotEngine,
            voices = capabilities.voices,
            engineLabel = engineLabelOf,
            fallback = sameAsOriginalLabel,
        )
    }
    // The engine accordion must also see engines installed after app start.
    LaunchedEffect(Unit) { onDiscoverVoices() }
    DisposableEffect(Unit) {
        onDispose { onPreviewStop() }
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayAvailable = Settings.canDrawOverlays(context)
                currentOnOverlayResync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun stopPreview() {
        onPreviewStop()
        previewingSlot = null
    }
    val previewVoiceForPicker: (String?, String?, Float, Float, String) -> Unit =
        { voiceId, engineId, speed, pitch, text ->
            onPreviewVoice(voiceId, engineId, speed, pitch, text) {}
        }

    when (overlay) {
        TtsOverlay.Voices -> {
            TtsVoicePickerSheet(
                capabilities = capabilities,
                settings = settings,
                onSettingsChange = onSettingsChange,
                currentVoiceId = if (voiceSlotTranslated) {
                    settings.translatedVoiceId ?: settings.voiceId
                } else {
                    settings.voiceId
                },
                currentEngineId = (if (voiceSlotTranslated) {
                    settings.translatedEngineId ?: settings.engineId
                } else {
                    settings.engineId
                }) ?: capabilities.currentEngineId,
                failed = failed,
                onSelect = { voiceId, voiceEngineId ->
                    onPreviewStop()
                    previewingSlot = null
                    onSettingsChange(
                        if (voiceSlotTranslated) {
                            settings.copy(
                                translatedVoiceId = voiceId,
                                translatedEngineId = voiceEngineId,
                            )
                        } else {
                            settings.copy(voiceId = voiceId, engineId = voiceEngineId)
                        },
                    )
                    overlay = null
                },
                onDismiss = {
                    previewingSlot = null
                    overlay = null
                },
                onDiscover = onDiscoverVoices,
                onPreviewVoice = previewVoiceForPicker,
                onPreviewStop = onPreviewStop,
                previewText = voicePreviewText,
                translatedSlot = voiceSlotTranslated,
            )
            return
        }
        TtsOverlay.SavedVoices -> {
            TtsSavedVoicesSheet(
                settings = settings,
                capabilities = capabilities,
                onSettingsChange = onSettingsChange,
                onDeleteRequest = { index ->
                    stopPreview()
                    deleteIndex = index
                    overlay = TtsOverlay.DeleteSavedVoice
                },
                onDismiss = {
                    previewingSlot = null
                    overlay = null
                },
                onPreviewVoice = previewVoiceForPicker,
                onPreviewStop = onPreviewStop,
                previewText = voicePreviewText,
                translatedSlot = voiceSlotTranslated,
            )
            return
        }
        TtsOverlay.DeleteSavedVoice -> {
            TtsDeleteSavedVoiceSheet(
                voice = deleteIndex?.let(settings.savedVoices::getOrNull),
                onDelete = {
                    val index = deleteIndex
                    if (index != null) {
                        onSettingsChange(
                            settings.copy(
                                savedVoices = settings.savedVoices
                                    .filterIndexed { i, _ -> i != index },
                            ),
                        )
                    }
                    deleteIndex = null
                    overlay = TtsOverlay.SavedVoices
                },
                onDismiss = {
                    deleteIndex = null
                    overlay = TtsOverlay.SavedVoices
                },
            )
            return
        }
        TtsOverlay.ResetConfirm -> {
            // Inline confirmation replaces the sheet body instead of stacking
            // a second modal on top of it.
            AppBottomSheet(
                title = stringResource(R.string.rd_tts_reset_confirm_title),
                description = stringResource(R.string.rd_tts_reset_confirm_desc),
                onClose = { overlay = null },
                closeLabel = stringResource(R.string.rd_tts_cancel),
                doneLabel = stringResource(R.string.rd_tts_reset),
                doneDanger = true,
                onDone = {
                    overlay = null
                    onPreviewStop()
                    previewingSlot = null
                    onReset()
                },
            ) {}
            return
        }
        null -> Unit
    }

    if (overlayPrompt) {
        AppBottomSheet(
            title = stringResource(R.string.rd_tts_overlay_permission_title),
            description = stringResource(R.string.rd_tts_overlay_permission_desc),
            onClose = { overlayPrompt = false },
            doneLabel = stringResource(R.string.rd_tts_overlay_permission_open),
            closeLabel = stringResource(R.string.rd_tts_cancel),
            onDone = {
                overlayPrompt = false
                overlayPermissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            },
            content = {},
        )
        return
    }

    AppBottomSheet(
        title = stringResource(R.string.rd_tts_panel_title),
        description = stringResource(R.string.rd_tts_panel_desc),
        onClose = {
            stopPreview()
            onDismiss()
        },
    ) {
        if (!ready) {
            if (failed) {
                Text(
                    text = stringResource(R.string.rd_tts_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                TtsInlineLoading(stringResource(R.string.rd_tts_voices_loading))
            }
        } else if (failed) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = EiSpace.S),
            ) {
                Text(
                    text = message ?: stringResource(R.string.rd_tts_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                EiButton(style = EiButtonStyle.Text, onClick = onRetry) {
                    Text(stringResource(R.string.rd_tts_retry))
                }
            }
        }

        // 1) Player: compact status, the one primary transport action (Start /
        // Pause / Resume) and session-only Stop, Focus and timer controls.
        Text(
            text = stringResource(ttsStatusSummaryRes(status)),
            style = MaterialTheme.typography.labelLarge,
            color = if (failed) {
                MaterialTheme.colorScheme.error
            } else {
                LocalEiExtraColors.current.muted
            },
            modifier = Modifier.padding(bottom = EiSpace.Xs),
        )
        EiButton(
            onClick = onToggle,
            style = EiButtonStyle.Primary,
            leadingIcon = if (primaryAction == TtsPrimaryAction.Pause) {
                Icons.Filled.Pause
            } else {
                Icons.Filled.PlayArrow
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(ttsPrimaryActionLabelRes(primaryAction)))
        }
        if (!session) {
            Text(
                text = stringResource(R.string.rd_tts_start_hint),
                style = MaterialTheme.typography.labelSmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
        } else {
            if (onStop != null || onFocus != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.S),
                ) {
                    if (onStop != null) {
                        EiButton(
                            onClick = onStop,
                            style = EiButtonStyle.Secondary,
                            leadingIcon = Icons.Filled.Stop,
                            enabled = ready,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.rd_tts_stop))
                        }
                    }
                    // Focus only exists while a session runs; it is never a
                    // disabled idle control.
                    if (onFocus != null) {
                        EiButton(
                            onClick = onFocus,
                            style = EiButtonStyle.Secondary,
                            leadingIcon = Icons.Filled.LocationOn,
                            enabled = ready,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.rd_tts_focus))
                        }
                    }
                }
            }
            if (sleepTimerState != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.Xs),
                ) {
                    Text(
                        text = stringResource(
                            R.string.rd_tts_sleep_timer_active_fmt,
                            ttsSleepTimerLabel(sleepTimerState),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalEiExtraColors.current.muted,
                        modifier = Modifier.weight(1f),
                    )
                    EiButton(
                        onClick = onSleepTimerCancel,
                        style = EiButtonStyle.Text,
                        contentPadding = PaddingValues(horizontal = EiSpace.S),
                    ) {
                        Text(stringResource(R.string.rd_tts_sleep_timer_cancel))
                    }
                }
            }
        }

        // 2) Voice: slot rows show the active voice name (or System default /
        // Same as original) and open the picker; each row can preview its slot.
        SheetSection(
            title = stringResource(R.string.rd_tts_voices),
            summary = "$originalVoiceLabel · $translatedVoiceLabel",
            initiallyExpanded = true,
        ) {
            EiActionRow(
                icon = Icons.Outlined.RecordVoiceOver,
                title = stringResource(R.string.rd_tts_voice_original_slot),
                subtitle = originalVoiceLabel,
                enabled = ready,
                onClick = {
                    stopPreview()
                    voiceSlotTranslated = false
                    overlay = TtsOverlay.Voices
                },
                trailing = {
                    VoicePreviewAction(
                        previewing = previewingSlot == TtsSlotOriginal,
                        enabled = ready,
                        onClick = {
                            if (previewingSlot == TtsSlotOriginal) {
                                stopPreview()
                            } else {
                                previewingSlot = TtsSlotOriginal
                                onPreviewVoice(
                                    settings.voiceId,
                                    settings.engineId,
                                    settings.speed,
                                    settings.pitch,
                                    originalPreview,
                                ) {
                                    if (previewingSlot == TtsSlotOriginal) {
                                        previewingSlot = null
                                    }
                                }
                            }
                        },
                    )
                },
            )
            EiActionRow(
                icon = Icons.Outlined.Translate,
                title = stringResource(R.string.rd_tts_voice_translation_slot),
                subtitle = translatedVoiceLabel,
                enabled = ready,
                onClick = {
                    stopPreview()
                    voiceSlotTranslated = true
                    overlay = TtsOverlay.Voices
                },
                trailing = {
                    VoicePreviewAction(
                        previewing = previewingSlot == TtsSlotTranslated,
                        enabled = ready,
                        onClick = {
                            if (previewingSlot == TtsSlotTranslated) {
                                stopPreview()
                            } else {
                                previewingSlot = TtsSlotTranslated
                                onPreviewVoice(
                                    settings.translatedVoiceId ?: settings.voiceId,
                                    settings.translatedEngineId ?: settings.engineId,
                                    settings.speed,
                                    settings.pitch,
                                    translatedPreview,
                                ) {
                                    if (previewingSlot == TtsSlotTranslated) {
                                        previewingSlot = null
                                    }
                                }
                            }
                        },
                    )
                },
            )
            EiActionRow(
                icon = Icons.Outlined.Bookmarks,
                title = stringResource(R.string.rd_tts_saved_voices),
                subtitle = stringResource(
                    R.string.rd_tts_saved_count_fmt,
                    settings.savedVoices.size,
                ),
                onClick = {
                    stopPreview()
                    overlay = TtsOverlay.SavedVoices
                },
            )
        }

        // 3) Speed and pitch: dragging edits the draft; release commits once so
        // the controller stops/re-queues the current chunk a single time. The
        // value label is a 48dp tap-to-reset target with a TalkBack click label.
        var speedDraft by remember(settings.speed) { mutableStateOf(settings.speed) }
        var pitchDraft by remember(settings.pitch) { mutableStateOf(settings.pitch) }
        val resetLabel = stringResource(R.string.rd_tts_reset)
        TtsSliderRow(
            label = stringResource(R.string.rd_tts_speed),
            valueText = stringResource(R.string.rd_tts_speed_value, speedDraft),
            resetDescription = resetLabel,
            enabled = ready,
            onReset = {
                speedDraft = 1f
                if (settings.speed != 1f) {
                    onSettingsChange(settings.copy(speed = 1f))
                }
            },
        ) {
            EiSlider(
                value = speedDraft,
                onValueChange = { speedDraft = it },
                valueRange = TtsMinSpeed..TtsMaxSpeed,
                steps = TtsSpeedSliderSteps,
                enabled = ready,
                contentDescription = stringResource(R.string.rd_tts_speed_desc),
                stateDescription = stringResource(R.string.rd_tts_speed_value, speedDraft),
                onValueChangeFinished = {
                    if (speedDraft != settings.speed) {
                        onSettingsChange(settings.copy(speed = speedDraft))
                    }
                },
            )
        }
        TtsSliderRow(
            label = stringResource(R.string.rd_tts_pitch),
            valueText = stringResource(R.string.rd_tts_pitch_value, pitchDraft),
            resetDescription = resetLabel,
            enabled = ready,
            onReset = {
                pitchDraft = 1f
                if (settings.pitch != 1f) {
                    onSettingsChange(settings.copy(pitch = 1f))
                }
            },
        ) {
            EiSlider(
                value = pitchDraft,
                onValueChange = { pitchDraft = it },
                valueRange = TtsMinPitch..TtsMaxPitch,
                steps = TtsPitchSliderSteps,
                enabled = ready,
                contentDescription = stringResource(R.string.rd_tts_pitch_desc),
                stateDescription = stringResource(R.string.rd_tts_pitch_value, pitchDraft),
                onValueChangeFinished = {
                    if (pitchDraft != settings.pitch) {
                        onSettingsChange(settings.copy(pitch = pitchDraft))
                    }
                },
            )
        }

        // 4) Playback behavior: set-once switches, symbol skipping and engine.
        val onLabel = stringResource(R.string.tts_state_on)
        val offLabel = stringResource(R.string.tts_state_off)
        val activeEngineLabel = capabilities.engines.firstOrNull {
            it.id == (settings.engineId ?: capabilities.currentEngineId)
        }?.label.orEmpty()
        val playbackSummary = listOfNotNull(
            "${stringResource(R.string.rd_tts_auto_next)}: " +
                if (settings.autoNextChapter) onLabel else offLabel,
            settings.skipSymbols.takeIf { it.isNotBlank() },
            activeEngineLabel.takeIf { capabilities.engines.size > 1 && it.isNotBlank() },
        ).joinToString(" · ")
        SheetSection(
            title = stringResource(R.string.rd_tts_playback),
            summary = playbackSummary,
            expanded = section == TtsSettingSection.Playback,
            onExpandedChange = {
                section = if (section == TtsSettingSection.Playback) {
                    null
                } else {
                    TtsSettingSection.Playback
                }
            },
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.rd_tts_auto_next),
                subtitle = stringResource(R.string.rd_tts_auto_next_desc),
                checked = settings.autoNextChapter,
                onChange = { onSettingsChange(settings.copy(autoNextChapter = it)) },
                horizontalPadding = 0.dp,
            )
            Text(
                text = stringResource(R.string.rd_tts_skip_symbols),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = EiSpace.S),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.Xs),
            ) {
                TtsCommonSkipSymbols.forEach { symbol ->
                    EiFilterChip(
                        selected = symbol in settings.skipSymbols,
                        onClick = {
                            onSettingsChange(
                                settings.copy(
                                    skipSymbols = toggleTtsSkipSymbol(settings.skipSymbols, symbol),
                                ),
                            )
                        },
                        label = symbol.toString(),
                    )
                }
            }
            EiTextField(
                value = settings.skipSymbols,
                onValueChange = { onSettingsChange(settings.copy(skipSymbols = it)) },
                modifier = Modifier.padding(top = EiSpace.S),
                label = stringResource(R.string.rd_tts_skip_symbols_custom),
                placeholder = stringResource(R.string.rd_tts_skip_symbols_placeholder),
                supportingText = stringResource(R.string.rd_tts_skip_symbols_hint),
                singleLine = true,
            )
            // Live example of the current sentence after the chosen symbols are
            // blanked, so the effect is clear without starting playback.
            Text(
                text = ttsSkipSymbolsPreview(originalPreview, settings.skipSymbols),
                style = MaterialTheme.typography.labelSmall,
                color = LocalEiExtraColors.current.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
            if (capabilities.engines.size > 1) {
                Text(
                    text = stringResource(R.string.rd_tts_engine),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = EiSpace.S),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.Xs),
                ) {
                    capabilities.engines.forEach { engine ->
                        EiFilterChip(
                            selected = (settings.engineId ?: capabilities.currentEngineId) ==
                                engine.id,
                            // Switching away from a failed engine is how the
                            // user recovers, so this must not wait for ready.
                            onClick = { onSettingsChange(settings.copy(engineId = engine.id)) },
                            label = if (engine.isDefault) {
                                "${engine.label} · ${stringResource(R.string.rd_tts_engine_default)}"
                            } else {
                                engine.label
                            },
                        )
                    }
                }
            }
        }

        // 5) Highlight: the spoken paragraph is always tinted; the word switch
        // and the two palettes stay together.
        SheetSection(
            title = stringResource(R.string.rd_tts_highlight),
            summary = stringResource(if (highlight) R.string.tts_state_on else R.string.tts_state_off),
            expanded = section == TtsSettingSection.Highlight,
            onExpandedChange = {
                section = if (section == TtsSettingSection.Highlight) {
                    null
                } else {
                    TtsSettingSection.Highlight
                }
            },
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.rd_tts_highlight),
                subtitle = stringResource(R.string.rd_tts_highlight_desc),
                checked = highlight,
                onChange = onHighlightChange,
                horizontalPadding = 0.dp,
            )
            Text(
                text = stringResource(R.string.tts_paragraph_color),
                style = MaterialTheme.typography.labelSmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(top = EiSpace.S),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.Xs),
            ) {
                highlightColors.forEachIndexed { index, color ->
                    EiSwatchDot(
                        fill = Color(color),
                        selected = highlightParagraphColor == color,
                        onClick = { onParagraphColorChange(color) },
                        contentDescription = stringResource(
                            TtsHighlightColorLabels.getOrElse(index) { R.string.tts_word_color },
                        ),
                    )
                }
            }
            Text(
                text = stringResource(R.string.tts_word_color),
                style = MaterialTheme.typography.labelSmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(top = EiSpace.S),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.Xs),
            ) {
                highlightColors.forEachIndexed { index, color ->
                    EiSwatchDot(
                        fill = Color(color),
                        selected = highlightColor == color,
                        onClick = { onHighlightColorChange(color) },
                        contentDescription = stringResource(
                            TtsHighlightColorLabels.getOrElse(index) { R.string.tts_word_color },
                        ),
                    )
                }
            }
        }

        // 6) Player display: dock mini player, floating player and the honest
        // system-overlay grant state in one place.
        val displaySummary = listOfNotNull(
            stringResource(R.string.rd_tts_mini_player).takeIf { settings.miniPlayerAlways },
            stringResource(R.string.rd_tts_floating_player).takeIf { settings.floatingPlayer },
        ).joinToString(" · ")
        SheetSection(
            title = stringResource(R.string.rd_tts_player_display),
            summary = displaySummary,
            expanded = section == TtsSettingSection.PlayerDisplay,
            onExpandedChange = {
                section = if (section == TtsSettingSection.PlayerDisplay) {
                    null
                } else {
                    TtsSettingSection.PlayerDisplay
                }
            },
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.rd_tts_mini_player),
                subtitle = stringResource(R.string.rd_tts_mini_player_desc),
                checked = settings.miniPlayerAlways,
                onChange = { onSettingsChange(settings.copy(miniPlayerAlways = it)) },
                horizontalPadding = 0.dp,
            )
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_tts_floating_player),
                subtitle = stringResource(R.string.rd_tts_floating_desc),
                checked = settings.floatingPlayer,
                onChange = { enabled -> onSettingsChange(settings.copy(floatingPlayer = enabled)) },
                horizontalPadding = 0.dp,
            )
            if (settings.floatingPlayer) {
                // Explicit opt-in stays: the row reports the grant honestly and
                // opens our explanation sheet, never the system prompt directly.
                EiActionRow(
                    icon = Icons.Filled.Settings,
                    title = stringResource(R.string.rd_tts_overlay_optin),
                    subtitle = stringResource(R.string.rd_tts_overlay_optin_desc),
                    onClick = { overlayPrompt = true },
                    trailing = {
                        Text(
                            text = stringResource(
                                if (overlayAvailable) {
                                    R.string.rd_tts_overlay_status_allowed
                                } else {
                                    R.string.rd_tts_overlay_status_needed
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (overlayAvailable) {
                                LocalEiExtraColors.current.muted
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            textAlign = TextAlign.End,
                        )
                    },
                )
                // Size/opacity/glow tuning stays in the floating player itself so
                // the controls are not duplicated here; the hint points there.
                Text(
                    text = stringResource(
                        R.string.rd_tts_floating_tune_hint,
                        stringResource(R.string.rd_tts_floating_tune),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                )
            }
        }

        // 7) Sleep timer sits next to playback; its active label is the
        // section summary and the Player card carries a quick cancel above.
        if (sleepTimer != null) {
            TtsSleepTimerAccordion(
                timerState = sleepTimerState,
                expanded = section == TtsSettingSection.SleepTimer,
                enabled = session,
                onToggle = {
                    section = if (section == TtsSettingSection.SleepTimer) {
                        null
                    } else {
                        TtsSettingSection.SleepTimer
                    }
                },
                onMinutes = onSleepTimerMinutes,
                onChapters = onSleepTimerChapters,
                onCancel = onSleepTimerCancel,
            )
        }

        // 8) Test voice speaks the visible paragraph (or the sample fallback).
        SheetSection(
            title = stringResource(R.string.rd_tts_test),
            summary = "",
            expanded = section == TtsSettingSection.TestVoice,
            onExpandedChange = {
                section = if (section == TtsSettingSection.TestVoice) {
                    null
                } else {
                    TtsSettingSection.TestVoice
                }
            },
        ) {
            EiButton(
                style = EiButtonStyle.Secondary,
                onClick = {
                    previewingSlot = null
                    onTest(testPhrase)
                },
                enabled = ready,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.rd_tts_test))
            }
        }

        // 9) Reset lives at the bottom and asks inline before discarding.
        SheetSection(
            title = stringResource(R.string.rd_tts_reset),
            summary = "",
            expanded = section == TtsSettingSection.Reset,
            onExpandedChange = {
                section = if (section == TtsSettingSection.Reset) {
                    null
                } else {
                    TtsSettingSection.Reset
                }
            },
        ) {
            EiButton(
                style = EiButtonStyle.Secondary,
                onClick = {
                    stopPreview()
                    overlay = TtsOverlay.ResetConfirm
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.rd_tts_reset))
            }
        }
    }
}
