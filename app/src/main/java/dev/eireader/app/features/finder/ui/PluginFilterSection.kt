package dev.eireader.app.features.finder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import dev.eireader.app.R
import dev.eireader.app.features.finder.domain.PluginFilter
import dev.eireader.app.features.finder.domain.PluginFilterType
import dev.eireader.app.features.finder.domain.PluginFilterValue
import dev.eireader.app.features.finder.domain.TriState
import dev.eireader.app.features.finder.domain.cycleTristate
import dev.eireader.app.features.finder.domain.toggleCheckbox
import dev.eireader.app.features.finder.domain.toggleSortDirection
import dev.eireader.app.features.finder.domain.toggleTag
import dev.eireader.app.features.finder.domain.withSort
import dev.eireader.uikit.FilterChipGroup
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsRadioRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SheetSection
import dev.eireader.uikit.EiTextField

// One plugin-declared catalogue filter, rendered by its declared type. The
// section title is the plugin's own label verbatim; the sheet never branches
// on a plugin id.
@Composable
internal fun PluginFilterSection(
    filter: PluginFilter,
    value: PluginFilterValue,
    textHistory: List<String>,
    onChange: (PluginFilterValue) -> Unit,
) {
    when (filter.type) {
        PluginFilterType.Sort -> SortFilter(filter, value, onChange)
        PluginFilterType.Select -> SelectFilter(filter, value, onChange)
        PluginFilterType.Checkbox -> CheckboxFilter(filter, value, onChange)
        PluginFilterType.Tristate -> TristateFilter(filter, value, onChange)
        PluginFilterType.Switch -> SwitchFilter(filter, value, onChange)
        PluginFilterType.Text -> TextFilter(filter, value, textHistory, onChange)
        PluginFilterType.TagInput -> TagInputFilter(filter, value, onChange)
    }
}

@Composable
private fun SortFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val current = value as? PluginFilterValue.Sort ?: PluginFilterValue.Sort(
        filter.defaultValue,
        filter.defaultAscending,
    )
    val draft = remember(filter.key, current) {
        mapOf<String, PluginFilterValue>(filter.key to current)
    }
    val currentLabel = filter.options.firstOrNull { it.value == current.value }?.label
    SheetSection(title = filter.label, summary = currentLabel, preserveCase = true) {
        filter.options.forEach { option ->
            val selected = current.value == option.value
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.RadioButton) {
                        if (selected) {
                            onChange(draft.toggleSortDirection(filter)[filter.key] ?: current)
                        } else {
                            onChange(draft.withSort(filter, option.value)[filter.key] ?: current)
                        }
                    }
                    .defaultMinSize(minHeight = EiSize.Touch),
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = EiSpace.M),
                )
                if (selected) {
                    Icon(
                        imageVector = if (current.ascending) {
                            Icons.Filled.ArrowUpward
                        } else {
                            Icons.Filled.ArrowDownward
                        },
                        contentDescription = stringResource(
                            if (current.ascending) {
                                R.string.finder_sort_asc_cd
                            } else {
                                R.string.finder_sort_desc_cd
                            },
                        ),
                        tint = extra.accent,
                        modifier = Modifier.size(EiSpace.L),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val current = (value as? PluginFilterValue.Select)?.value ?: filter.defaultValue
    val currentLabel = filter.options.firstOrNull { it.value == current }?.label ?: current

    // Summary on the section header shows the selected choice while collapsed.
    // When expanded, choices are immediately visible and clickable — no nested
    // second-tier accordion.
    SheetSection(
        title = filter.label,
        summary = currentLabel,
        preserveCase = true,
    ) {
        if (filter.options.size <= 8) {
            EiChipFlow(
                modifier = Modifier.padding(vertical = EiSpace.Xs),
            ) {
                filter.options.forEach { option ->
                    EiFilterChip(
                        selected = option.value == current,
                        onClick = { onChange(PluginFilterValue.Select(option.value)) },
                        label = option.label,
                    )
                }
            }
        } else {
            filter.options.forEach { option ->
                SettingsRadioRow(
                    title = option.label,
                    selected = option.value == current,
                    onClick = { onChange(PluginFilterValue.Select(option.value)) },
                )
            }
        }
    }
}

@Composable
private fun CheckboxFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val current = (value as? PluginFilterValue.Checkbox)?.included.orEmpty()
    val draft = remember(filter.key, current) {
        mapOf<String, PluginFilterValue>(filter.key to PluginFilterValue.Checkbox(current))
    }
    val onToggle: (String) -> Unit = { option ->
        val next = draft.toggleCheckbox(filter, option)[filter.key]
        if (next != null) onChange(next)
    }
    SheetSection(title = filter.label, preserveCase = true) {
        FilterChipGroup(
            options = filter.options.map { ChipOption(it.value, it.label) },
            selected = current,
            onToggle = onToggle,
            sortAlphabetically = false,
        )
    }
}

@Composable
private fun TristateFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val states = (value as? PluginFilterValue.Tristate)?.states.orEmpty()
    val draft = remember(filter.key, states) {
        mapOf<String, PluginFilterValue>(filter.key to PluginFilterValue.Tristate(states))
    }
    SheetSection(title = filter.label, preserveCase = true) {
        EiChipFlow {
            filter.options.forEach { option ->
                val state = states[option.value] ?: TriState.Neutral
                EiFilterChip(
                    selected = state != TriState.Neutral,
                    onClick = {
                        val next = draft.cycleTristate(filter, option.value)[filter.key]
                        if (next != null) onChange(next)
                    },
                    label = option.label,
                    leadingIcon = when (state) {
                        TriState.Include -> Icons.Filled.Check
                        TriState.Exclude -> Icons.Filled.Close
                        TriState.Neutral -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun SwitchFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val checked = (value as? PluginFilterValue.Toggle)?.enabled ?: false
    SettingsSwitchRow(
        title = filter.label,
        checked = checked,
        onChange = { onChange(PluginFilterValue.Toggle(it)) },
    )
}

@Composable
private fun TextFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    history: List<String>,
    onChange: (PluginFilterValue) -> Unit,
) {
    val text = (value as? PluginFilterValue.TextInput)?.value.orEmpty()
    SheetSection(
        title = filter.label,
        summary = text.takeIf { it.isNotBlank() },
        preserveCase = true,
    ) {
        EiTextField(
            value = text,
            onValueChange = { onChange(PluginFilterValue.TextInput(it)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {}),
            showClear = true,
            onClear = { onChange(PluginFilterValue.TextInput("")) },
            modifier = Modifier.fillMaxWidth(),
            plate = false,
        )
        // Optional inline hints (NoveLA text_history): only while the field is
        // empty, so a suggestion never fights what the user is typing.
        if (text.isBlank() && history.isNotEmpty()) {
            EiChipFlow(
                modifier = Modifier.padding(top = EiSpace.S),
            ) {
                history.take(5).forEach { entry ->
                    EiFilterChip(
                        selected = false,
                        onClick = { onChange(PluginFilterValue.TextInput(entry)) },
                        label = entry,
                    )
                }
            }
        }
    }
}

@Composable
private fun TagInputFilter(
    filter: PluginFilter,
    value: PluginFilterValue,
    onChange: (PluginFilterValue) -> Unit,
) {
    val selected = (value as? PluginFilterValue.Tags)?.values.orEmpty()
    var input by remember(filter.key) { mutableStateOf("") }
    val draft = remember(filter.key, selected) {
        mapOf<String, PluginFilterValue>(filter.key to PluginFilterValue.Tags(selected))
    }
    val add: (String) -> Unit = { tag ->
        val next = draft.toggleTag(filter, tag)[filter.key]
        if (next != null) onChange(next)
        input = ""
    }
    val clean = input.trim()
    val suggestions = filter.options
        .filter { it.value !in selected }
        .filter { clean.isBlank() || it.label.contains(clean, ignoreCase = true) }
        .take(10)
    val customAllowed = filter.allowCustom && clean.isNotEmpty() &&
        clean !in selected && filter.options.none { it.value.equals(clean, ignoreCase = true) }

    SheetSection(title = filter.label, preserveCase = true) {
        if (selected.isNotEmpty()) {
            EiChipFlow {
                selected.forEach { tag ->
                    val label = filter.options.firstOrNull { it.value == tag }?.label ?: tag
                    EiFilterChip(
                        selected = true,
                        onClick = { add(tag) },
                        label = label,
                        leadingIcon = Icons.Filled.Close,
                    )
                }
            }
            Spacer(modifier = Modifier.size(EiSpace.S))
        }
        EiTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = stringResource(R.string.finder_tag_hint),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = { if (clean.isNotEmpty()) add(clean) },
            ),
            modifier = Modifier.fillMaxWidth(),
            plate = false,
        )
        if (suggestions.isNotEmpty() || customAllowed) {
            EiChipFlow(
                modifier = Modifier.padding(top = EiSpace.S),
            ) {
                suggestions.forEach { option ->
                    EiFilterChip(
                        selected = false,
                        onClick = { add(option.value) },
                        label = option.label,
                    )
                }
                if (customAllowed) {
                    EiFilterChip(
                        selected = false,
                        onClick = { add(clean) },
                        label = stringResource(R.string.finder_tag_add_fmt, clean),
                        leadingIcon = Icons.Filled.Add,
                    )
                }
            }
        }
    }
}
