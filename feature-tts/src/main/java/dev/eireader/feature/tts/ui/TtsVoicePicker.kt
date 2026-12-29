package dev.eireader.feature.tts.ui

import android.speech.tts.Voice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.feature.tts.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiPickerHeader
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSize
import dev.eireader.feature.tts.TtsCapabilities
import dev.eireader.feature.tts.TtsSavedVoice
import dev.eireader.feature.tts.TtsSettings
import dev.eireader.feature.tts.TtsVoice
import dev.eireader.feature.tts.applySavedVoice
import dev.eireader.feature.tts.ttsAddSavedVoice
import dev.eireader.feature.tts.ttsEngineLabel
import dev.eireader.feature.tts.ttsFilterSavedVoices
import dev.eireader.feature.tts.ttsFilterVoices
import dev.eireader.feature.tts.ttsGroupSavedVoices
import dev.eireader.feature.tts.ttsGroupVoicesByEngine
import dev.eireader.feature.tts.ttsIsVoiceFavorite
import dev.eireader.feature.tts.ttsSlotSelection
import dev.eireader.feature.tts.ttsSortVoices
import dev.eireader.feature.tts.ttsToggleVoiceFavorite
import dev.eireader.feature.tts.ttsVoiceLabel
import kotlinx.coroutines.delay
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.EiSearchDebounceMillis
import dev.eireader.uikit.EiIconButton

/**
 * Voice list as its own sheet surface. It replaces the settings sheet while
 * open (the panel renders one sheet at a time) instead of stacking a second
 * ModalBottomSheet window on top: that ordering breaks back/dismiss handling.
 * Close or a selection returns to the settings sheet.
 *
 * Hierarchy follows LanguagePickerSheet: current voice first, saved voices
 * grouped per engine, then the full catalog grouped per engine. A star on a
 * catalog row saves/removes an auto-named favorite (voice + current rate and
 * pitch); user-renamed presets are only editable in the Saved voices sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TtsVoicePickerSheet(
    capabilities: TtsCapabilities,
    settings: TtsSettings,
    onSettingsChange: (TtsSettings) -> Unit,
    currentVoiceId: String?,
    currentEngineId: String?,
    failed: Boolean,
    onSelect: (String?, String?) -> Unit,
    onDismiss: () -> Unit,
    onDiscover: () -> Unit,
    onPreviewVoice: (String?, String?, Float, Float, String) -> Unit,
    onPreviewStop: () -> Unit,
    previewText: String,
    translatedSlot: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var debouncedQuery by rememberSaveable { mutableStateOf("") }
    // Engines installed after app start are only visible after a fresh system
    // query; do it when the picker opens instead of requiring a restart.
    LaunchedEffect(Unit) { onDiscover() }
    // Typing stays immediate; filtering waits briefly so a large all-engine
    // catalog is not searched on every keystroke.
    LaunchedEffect(query) {
        if (query.isNotBlank()) delay(EiSearchDebounceMillis)
        debouncedQuery = query
    }
    val engineLabels = remember(capabilities.engines) {
        capabilities.engines.associate { it.id to it.label }
    }
    val engineOrder = remember(capabilities.engines) { capabilities.engines.map { it.id } }
    val systemEngineLabel = stringResource(R.string.rd_tts_voice_system)
    val unknownEngineLabel = stringResource(R.string.rd_tts_voice_engine_unknown)
    val labelOf: (String?) -> String = { id ->
        ttsEngineLabel(id, engineLabels, systemEngineLabel, unknownEngineLabel)
    }
    val currentVoice = remember(capabilities.voices, currentVoiceId, currentEngineId) {
        currentVoiceId?.let { id ->
            capabilities.voices.firstOrNull {
                it.id == id && (currentEngineId == null || it.engineId == currentEngineId)
            }
        }
    }
    val filtered = remember(
        capabilities.voices,
        capabilities.currentEngineId,
        debouncedQuery,
        currentVoiceId,
        currentEngineId,
        engineLabels,
        systemEngineLabel,
    ) {
        ttsSortVoices(
            voices = ttsFilterVoices(
                voices = capabilities.voices,
                query = debouncedQuery,
                engineId = null,
                engineLabel = labelOf,
            ),
            voiceId = currentVoiceId,
            engineId = currentEngineId,
            currentEngineId = capabilities.currentEngineId,
        )
    }
    // An engine with zero voices must still be visible; only during a search
    // does an empty section become noise instead of information.
    val emptyEngineIds = remember(capabilities.engines, debouncedQuery) {
        if (debouncedQuery.isBlank()) capabilities.engines.map { it.id } else emptyList()
    }
    val voiceGroups = remember(
        filtered,
        engineOrder,
        engineLabels,
        systemEngineLabel,
        emptyEngineIds,
    ) {
        ttsGroupVoicesByEngine(
            voices = filtered,
            engineOrder = engineOrder,
            emptyEngineIds = emptyEngineIds,
            engineLabel = { id ->
                ttsEngineLabel(id, engineLabels, systemEngineLabel, unknownEngineLabel)
            },
        )
    }
    val savedFiltered = remember(
        settings.savedVoices,
        debouncedQuery,
        engineLabels,
        unknownEngineLabel,
    ) {
        ttsFilterSavedVoices(
            voices = settings.savedVoices,
            query = debouncedQuery,
            engineId = null,
        ) { id ->
            ttsEngineLabel(id, engineLabels, unknownEngineLabel, unknownEngineLabel)
        }
    }
    val savedGroups = remember(savedFiltered, engineOrder, engineLabels, unknownEngineLabel) {
        ttsGroupSavedVoices(savedFiltered, engineOrder) { id ->
            ttsEngineLabel(id, engineLabels, unknownEngineLabel, unknownEngineLabel)
        }
    }

    AppBottomSheet(
        title = stringResource(R.string.rd_tts_voices),
        description = stringResource(R.string.rd_tts_voices_desc),
        onClose = {
            onPreviewStop()
            onDismiss()
        },
        // The LazyColumn below owns scrolling; wrapping it in the sheet's
        // verticalScroll would measure it with an infinite height.
        contentScrollable = false,
    ) {
        EiSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.rd_tts_voice_search),
            onClear = { query = "" },
            clearContentDescription = stringResource(R.string.rd_tts_voice_search_clear),
            enabled = capabilities.voices.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!capabilities.ready) {
            if (failed) {
                Text(
                    text = stringResource(R.string.rd_tts_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = EiSpace.S),
                )
            } else {
                TtsInlineLoading(stringResource(R.string.rd_tts_voices_loading))
            }
            // The selected engine is down and no other engine reported a
            // usable catalog: there is nothing to list, but the error above
            // explains why instead of a fake empty list.
            if (capabilities.voices.isEmpty()) return@AppBottomSheet
        }
        Spacer(Modifier.height(EiSpace.S))
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            item(key = "current-header") {
                EiPickerHeader(
                    stringResource(R.string.rd_tts_voice_current),
                    modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xxs),
                )
            }
            item(key = "system-default") {
                TtsVoiceRow(
                    title = stringResource(R.string.rd_tts_voice_system),
                    subtitle = stringResource(R.string.rd_tts_voice_system_desc),
                    voiceId = null,
                    selected = currentVoiceId == null,
                    enabled = true,
                    onClick = { onSelect(null, null) },
                    onPreview = {
                        onPreviewVoice(
                            null,
                            currentEngineId,
                            settings.speed,
                            settings.pitch,
                            previewText,
                        )
                    },
                )
            }
            if (currentVoiceId != null) {
                item(key = "current-voice") {
                    if (currentVoice != null) {
                        TtsVoiceRow(
                            title = ttsVoiceLabel(currentVoice),
                            subtitle = voiceMetaLabel(currentVoice, labelOf),
                            voiceId = currentVoice.id,
                            selected = true,
                            enabled = true,
                            onClick = { onSelect(currentVoice.id, currentVoice.engineId) },
                            onPreview = {
                                onPreviewVoice(
                                    currentVoice.id,
                                    currentVoice.engineId,
                                    settings.speed,
                                    settings.pitch,
                                    previewText,
                                )
                            },
                        )
                    } else {
                        // The saved voice was removed by the engine; keep the
                        // row honest and let the user pick another one below.
                        TtsVoiceRow(
                            title = stringResource(R.string.rd_tts_voice_missing),
                            subtitle = labelOf(currentEngineId),
                            voiceId = currentVoiceId,
                            selected = true,
                            enabled = false,
                            onClick = {},
                        )
                    }
                }
            }
            if (savedGroups.isNotEmpty()) {
                item(key = "saved-divider") { TtsPickerDivider() }
                item(key = "saved-header") {
                    EiPickerHeader(
                        stringResource(R.string.rd_tts_saved_voices),
                        modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xxs),
                    )
                }
                savedGroups.forEach { group ->
                    item(key = "saved-engine-${group.engineId ?: "unknown"}") {
                        TtsGroupHeader(group.label)
                    }
                    items(
                        items = group.voices,
                        key = { preset ->
                            "saved-${preset.engineId}\u0000${preset.voiceId}\u0000" +
                                "${preset.name}\u0000${preset.speed}\u0000${preset.pitch}"
                        },
                    ) { preset ->
                        val voiceLabel = if (preset.voiceId == null) {
                            stringResource(R.string.rd_tts_voice_system)
                        } else {
                            capabilities.voices.firstOrNull {
                                it.id == preset.voiceId &&
                                    (preset.engineId == null || it.engineId == preset.engineId)
                            }?.let(::ttsVoiceLabel)
                                ?: stringResource(R.string.rd_tts_voice_missing)
                        }
                        val detail = listOfNotNull(
                            voiceLabel.takeIf { it != preset.name },
                            stringResource(
                                R.string.rd_tts_saved_detail_fmt,
                                preset.speed,
                                preset.pitch,
                            ),
                        ).joinToString(" · ")
                        TtsSavedVoiceRow(
                            preset = preset,
                            detail = detail,
                            onClick = {
                                onPreviewStop()
                                onSettingsChange(settings.applySavedVoice(preset, translatedSlot))
                                onDismiss()
                            },
                            onPreview = {
                                onPreviewVoice(
                                    preset.voiceId,
                                    preset.engineId ?: settings.engineId,
                                    preset.speed,
                                    preset.pitch,
                                    previewText,
                                )
                            },
                        )
                    }
                }
            }
            if (voiceGroups.isNotEmpty()) {
                item(key = "all-divider") { TtsPickerDivider() }
                item(key = "all-header") {
                    EiPickerHeader(
                        stringResource(R.string.rd_tts_voice_all),
                        modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xxs),
                    )
                }
                voiceGroups.forEach { group ->
                    item(key = "all-engine-${group.engineId ?: "unknown"}") {
                        TtsGroupHeader(group.label)
                    }
                    if (group.voices.isEmpty()) {
                        item(key = "all-engine-empty-${group.engineId ?: "unknown"}") {
                            Text(
                                text = stringResource(R.string.rd_tts_voice_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    start = EiSpace.S,
                                    bottom = EiSpace.Xs,
                                ),
                            )
                        }
                    }
                    items(
                        items = group.voices,
                        key = { voice -> "voice-${voice.engineId}\u0000${voice.id}" },
                    ) { voice ->
                        val selected = currentVoiceId == voice.id &&
                            (currentEngineId == null || voice.engineId == currentEngineId)
                        val favorite = ttsIsVoiceFavorite(settings.savedVoices, voice)
                        TtsVoiceRow(
                            title = ttsVoiceLabel(voice),
                            // The group header already names the engine.
                            subtitle = voiceMetaLabel(voice, labelOf, includeEngine = false),
                            voiceId = voice.id,
                            selected = selected,
                            enabled = true,
                            favorite = favorite,
                            onToggleFavorite = {
                                onSettingsChange(
                                    settings.copy(
                                        savedVoices = ttsToggleVoiceFavorite(
                                            settings.savedVoices,
                                            voice,
                                            settings.speed,
                                            settings.pitch,
                                        ),
                                    ),
                                )
                            },
                            onClick = { onSelect(voice.id, voice.engineId) },
                            onPreview = {
                                onPreviewVoice(
                                    voice.id,
                                    voice.engineId,
                                    settings.speed,
                                    settings.pitch,
                                    previewText,
                                )
                            },
                        )
                    }
                }
            }
            if (voiceGroups.isEmpty() && savedGroups.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = if (capabilities.voices.isEmpty()) {
                            stringResource(R.string.rd_tts_voice_empty)
                        } else {
                            stringResource(R.string.rd_tts_voice_no_match)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = EiSpace.S),
                    )
                }
            }
        }
    }
}

@Composable
private fun TtsGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = EiSpace.S, bottom = EiSpace.Xxs, start = EiSpace.S),
    )
}

@Composable
private fun TtsPickerDivider() {
    HorizontalDivider(Modifier.padding(vertical = EiSpace.S))
}

@Composable
private fun TtsSavedVoiceRow(
    preset: TtsSavedVoice,
    detail: String,
    onClick: () -> Unit,
    onPreview: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EiSize.Touch)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = EiSpace.S, top = EiSpace.Xs, bottom = EiSpace.Xs),
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = extra.accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(EiSpace.S))
        Column(Modifier.weight(1f)) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onPreview != null) {
            Box(
                modifier = Modifier
                    .size(EiSize.Touch)
                    .clickable(role = Role.Button, onClick = onPreview),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        R.string.rd_tts_voice_preview_named,
                        preset.name,
                    ),
                    tint = extra.muted,
                )
            }
        }
    }
}

@Composable
internal fun TtsSavedVoicesSheet(
    settings: TtsSettings,
    capabilities: TtsCapabilities,
    onSettingsChange: (TtsSettings) -> Unit,
    onDeleteRequest: (Int) -> Unit,
    onDismiss: () -> Unit,
    onPreviewVoice: (String?, String?, Float, Float, String) -> Unit,
    onPreviewStop: () -> Unit,
    previewText: String,
    translatedSlot: Boolean = false,
) {
    var presetName by rememberSaveable { mutableStateOf("") }
    val slot = ttsSlotSelection(settings, translatedSlot)
    val currentVoiceName = capabilities.voices.firstOrNull {
        it.id == slot.voiceId &&
            (slot.engineId == null || it.engineId == slot.engineId)
    }?.locale?.displayName ?: stringResource(R.string.rd_tts_voice_system)
    val engineLabels = remember(capabilities.engines) {
        capabilities.engines.associate { it.id to it.label }
    }
    val unknownEngine = stringResource(R.string.rd_tts_voice_engine_unknown)
    val engineLabelOf: (String?) -> String = { id ->
        ttsEngineLabel(id, engineLabels, unknownEngine, unknownEngine)
    }
    val newPreset = TtsSavedVoice(
        name = presetName.trim().ifEmpty { currentVoiceName },
        voiceId = slot.voiceId,
        speed = settings.speed,
        pitch = settings.pitch,
        engineId = slot.engineId,
    )
    val duplicate = ttsAddSavedVoice(settings.savedVoices, newPreset)
        .size == settings.savedVoices.size
    val grouped = remember(settings.savedVoices, engineLabels, unknownEngine) {
        settings.savedVoices.withIndex()
            .groupBy { it.value.engineId }
            .entries
            .sortedBy { engineLabelOf(it.key) }
    }

    AppBottomSheet(
        title = stringResource(R.string.rd_tts_saved_voices),
        description = currentVoiceName,
        onClose = {
            onPreviewStop()
            onDismiss()
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            modifier = Modifier.fillMaxWidth(),
        ) {
            EiTextField(
                value = presetName,
                onValueChange = { presetName = it },
                placeholder = stringResource(R.string.rd_tts_saved_name),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            EiButton(style = EiButtonStyle.Primary, onClick = {
                    onSettingsChange(
                        settings.copy(
                            savedVoices = ttsAddSavedVoice(
                                settings.savedVoices,
                                newPreset,
                            ),
                        ),
                    )
                    presetName = ""
                }, enabled = !duplicate) {
                Text(stringResource(R.string.rd_tts_saved_save))
            }
        }
        if (settings.savedVoices.isEmpty()) {
            Text(
                text = stringResource(R.string.rd_tts_saved_empty),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(vertical = EiSpace.M),
            )
        } else {
            grouped.forEach { (engineId, presets) ->
                Text(
                    text = engineLabelOf(engineId),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.padding(top = EiSpace.S),
                )
                presets.forEach { indexed ->
                    val preset = indexed.value
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                // One write: engine, voice, speed and pitch.
                                onPreviewStop()
                                onSettingsChange(
                                    settings.applySavedVoice(preset, translatedSlot),
                                )
                                onDismiss()
                            },
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    R.string.rd_tts_saved_detail_fmt,
                                    preset.speed,
                                    preset.pitch,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        EiIconButton(
                            icon = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                    R.string.rd_tts_voice_preview_named,
                                    preset.name,
                                ),
                            onClick = {
                                onPreviewVoice(
                                    preset.voiceId,
                                    preset.engineId ?: settings.engineId,
                                    preset.speed,
                                    preset.pitch,
                                    previewText,
                                )
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        EiIconButton(
                            icon = Icons.Filled.Delete,
                            contentDescription = stringResource(
                                    R.string.rd_tts_saved_delete,
                                ),
                            onClick = {
                                onPreviewStop()
                                onDeleteRequest(indexed.index)
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TtsDeleteSavedVoiceSheet(
    voice: TtsSavedVoice?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val voiceName = voice?.name.orEmpty()
    AppBottomSheet(
        title = stringResource(R.string.rd_tts_saved_delete_title),
        description = if (voiceName.isBlank()) {
            ""
        } else {
            stringResource(R.string.rd_tts_saved_delete_desc, voiceName)
        },
        onClose = onDismiss,
        closeLabel = stringResource(R.string.rd_tts_cancel),
        doneLabel = stringResource(R.string.rd_tts_saved_delete_confirm),
        onDone = onDelete,
        doneDanger = true,
    ) {}
}


@Composable
private fun TtsVoiceRow(
    title: String,
    subtitle: String?,
    voiceId: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    favorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onPreview: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (selected) {
                    Modifier
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                } else {
                    Modifier
                },
            )
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(start = EiSpace.S, top = EiSpace.Xs, bottom = EiSpace.Xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    selected -> extra.accent
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (voiceId != null) {
                Text(
                    text = stringResource(R.string.rd_tts_voice_id_fmt, voiceId),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // The preview target is separate from selection; 48dp keeps it usable.
        if (onPreview != null) {
            Box(
                modifier = Modifier
                    .size(EiSize.Touch)
                    .clickable(role = Role.Button, onClick = onPreview),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        R.string.rd_tts_voice_preview_named,
                        title,
                    ),
                    tint = extra.muted,
                )
            }
        }
        // The star is a separate 48dp target; selection stays on the row.
        if (favorite != null && onToggleFavorite != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(role = Role.Button, onClick = onToggleFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(
                        if (favorite) {
                            R.string.rd_tts_voice_favorite_remove
                        } else {
                            R.string.rd_tts_voice_favorite_add
                        },
                    ),
                    tint = if (favorite) extra.accent else extra.muted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}


@Composable
private fun voiceMetaLabel(
    voice: TtsVoice,
    engineLabel: (String?) -> String,
    includeEngine: Boolean = true,
): String {
    val quality = when {
        voice.quality >= Voice.QUALITY_HIGH -> R.string.rd_tts_quality_high
        voice.quality >= Voice.QUALITY_NORMAL -> R.string.rd_tts_quality_normal
        else -> R.string.rd_tts_quality_basic
    }
    val connection = if (voice.needsInternet) {
        R.string.rd_tts_voice_online
    } else {
        R.string.rd_tts_voice_offline
    }
    return buildList {
        // A null engine id means "the live engine"; do not mislabel it as the
        // System default voice in a row that is an actual voice.
        if (includeEngine && voice.engineId != null) add(engineLabel(voice.engineId))
        add(stringResource(R.string.rd_tts_quality_fmt, stringResource(quality)))
        add(stringResource(connection))
    }.filter { it.isNotBlank() }.joinToString(" · ")
}
