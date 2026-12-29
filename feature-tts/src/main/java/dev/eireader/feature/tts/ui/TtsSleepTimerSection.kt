package dev.eireader.feature.tts.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import dev.eireader.feature.tts.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.ChipRail
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiCompactTextField
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.SheetSection
import dev.eireader.feature.tts.TtsSleepTimerMaxChapters
import dev.eireader.feature.tts.TtsSleepTimerMaxMinutes
import dev.eireader.feature.tts.TtsSleepTimerMode
import dev.eireader.feature.tts.TtsSleepTimerPresetChapters
import dev.eireader.feature.tts.TtsSleepTimerPresetMinutes
import dev.eireader.feature.tts.TtsSleepTimerState
import dev.eireader.feature.tts.isSleepTimerChaptersPresetActive
import dev.eireader.feature.tts.isSleepTimerPresetActive
import dev.eireader.uikit.EiIconButton

@Composable
internal fun TtsSleepTimerAccordion(
    timerState: TtsSleepTimerState?,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onMinutes: (Int) -> Unit,
    onChapters: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    var minutesDraft by rememberSaveable { mutableStateOf("") }
    var chaptersDraft by rememberSaveable { mutableStateOf("") }
    // Clear stale drafts when the timer expires or is cancelled; typing while
    // no timer runs does not retrigger this effect because the key stays null.
    LaunchedEffect(timerState) {
        if (timerState == null) {
            minutesDraft = ""
            chaptersDraft = ""
        }
    }
    val value = if (timerState != null) {
        ttsSleepTimerLabel(timerState)
    } else {
        stringResource(R.string.rd_tts_sleep_timer_off)
    }
    SheetSection(
        title = stringResource(R.string.rd_tts_sleep_timer),
        summary = value,
        expanded = expanded,
        onExpandedChange = { onToggle() },
    ) {
        SleepTimerRow(
            label = stringResource(R.string.rd_tts_sleep_timer_minutes),
            active = timerState?.mode == TtsSleepTimerMode.Minutes,
            enabled = enabled,
            value = minutesDraft,
            max = TtsSleepTimerMaxMinutes,
            presets = TtsSleepTimerPresetMinutes,
            presetLabel = { minutes ->
                stringResource(R.string.rd_tts_sleep_timer_minutes_value_fmt, minutes)
            },
            isPresetActive = { minutes -> isSleepTimerPresetActive(timerState, minutes) },
            onPreset = { minutes ->
                minutesDraft = minutes.toString()
                onMinutes(minutes)
            },
            onValueChange = { minutesDraft = it },
            onApply = {
                minutesDraft = it.toString()
                onMinutes(it)
            },
            onCancel = onCancel,
        )
        SleepTimerRow(
            label = stringResource(R.string.rd_tts_sleep_timer_chapters),
            active = timerState?.mode == TtsSleepTimerMode.Chapters,
            enabled = enabled,
            value = chaptersDraft,
            max = TtsSleepTimerMaxChapters,
            presets = TtsSleepTimerPresetChapters,
            presetLabel = { chapters ->
                stringResource(R.string.rd_tts_sleep_timer_chapters_preset_fmt, chapters)
            },
            isPresetActive = { chapters ->
                isSleepTimerChaptersPresetActive(timerState, chapters)
            },
            onPreset = { chapters ->
                chaptersDraft = chapters.toString()
                onChapters(chapters)
            },
            onValueChange = { chaptersDraft = it },
            onApply = {
                chaptersDraft = it.toString()
                onChapters(it)
            },
            onCancel = onCancel,
        )
        Text(
            text = stringResource(
                if (enabled) {
                    R.string.rd_tts_sleep_timer_pause_cancels
                } else {
                    R.string.rd_tts_sleep_timer_start_hint
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = LocalEiExtraColors.current.muted,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
    }
}

@Composable
private fun SleepTimerRow(
    label: String,
    active: Boolean,
    enabled: Boolean,
    value: String,
    max: Int,
    presets: List<Int>,
    presetLabel: @Composable (Int) -> String,
    isPresetActive: (Int) -> Boolean,
    onPreset: (Int) -> Unit,
    onValueChange: (String) -> Unit,
    onApply: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    val parsed = value.toIntOrNull()
    val valid = parsed != null && parsed in 1..max
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EiSize.Touch)
            .padding(top = EiSpace.Xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        // The preset rail takes the remaining width and scrolls sideways when
        // it runs out, so the custom field and the action stay visible.
        ChipRail(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = EiSpace.Xxs),
        ) {
            items(presets, key = { "sleep-preset-$it" }) { preset ->
                EiFilterChip(
                    selected = isPresetActive(preset),
                    onClick = { onPreset(preset) },
                    label = presetLabel(preset),
                    enabled = enabled,
                )
            }
        }
        EiCompactTextField(
            value = value,
            onValueChange = { input ->
                onValueChange(input.filter { it.isDigit() }.take(max.toString().length))
            },
            enabled = enabled,
            isError = value.isNotEmpty() && !valid,
            contentDescription = label,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (!active && valid) parsed?.let(onApply) },
            ),
        )
        EiIconButton(
            icon = if (active) Icons.Filled.Close else Icons.Filled.Check,
            contentDescription = stringResource(
                    if (active) {
                        R.string.rd_tts_sleep_timer_cancel
                    } else {
                        R.string.rd_tts_sleep_timer_apply
                    },
                ),
            onClick = { if (active) onCancel() else parsed?.let(onApply) },
            enabled = enabled && (active || valid),
        )
    }
}
