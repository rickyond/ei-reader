package dev.eireader.app.features.finder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.app.features.finder.domain.BrowseFilters
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.finder.domain.SourceSort
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.uikit.EiSwitch
import dev.eireader.uikit.EiRadioButton

enum class BrowseSheetKind { Type, Language, Sort, Pins }

// The four Finder filter sheets (each filter is a bottom
// sheet). Type / language / sort edit a draft that Apply commits; pins act
// immediately (a pin is a per-source switch, not a filter) and Done just
// closes. Multi-selects: nothing selected = no restriction.
@Composable
fun BrowseFilterSheet(
    kind: BrowseSheetKind,
    filters: BrowseFilters,
    sources: List<CatalogSource>,
    languages: List<String>,
    onApply: (BrowseFilters) -> Unit,
    onTogglePin: (String) -> Unit,
    onClose: () -> Unit,
    // Reorder pinned rows; pinnedOrder is the persisted pin list order.
    onMovePin: (String, Boolean) -> Unit = { _, _ -> },
    pinnedOrder: List<String> = emptyList(),
    // Source whose pin write is in flight: the row stays visible and keeps the
    // optimistic switch state; the other switches wait for the write.
    pinningId: String? = null,
) {
    var draft by remember { mutableStateOf(filters) }
    val extra = LocalEiExtraColors.current

    val title = stringResource(
        when (kind) {
            BrowseSheetKind.Type -> R.string.finder_sheet_type_title
            BrowseSheetKind.Language -> R.string.finder_sheet_language_title
            BrowseSheetKind.Sort -> R.string.finder_sheet_sort_title
            BrowseSheetKind.Pins -> R.string.finder_sheet_pins_title
        },
    )
    val description = stringResource(
        when (kind) {
            BrowseSheetKind.Type -> R.string.finder_sheet_type_desc
            BrowseSheetKind.Language -> R.string.finder_sheet_language_desc
            BrowseSheetKind.Sort -> R.string.finder_sheet_sort_desc
            BrowseSheetKind.Pins -> R.string.finder_sheet_pins_desc
        },
    )

    AppBottomSheet(
        title = title,
        description = description,
        onClose = onClose,
        doneLabel = stringResource(
            if (kind == BrowseSheetKind.Pins) R.string.lib_done else R.string.finder_apply,
        ),
        onDone = {
            if (kind != BrowseSheetKind.Pins) onApply(draft)
            onClose()
        },
        // One Reset standard: the sheet header carries it (template:
        // CatalogFilterSheet), only for the kinds with something to reset.
        headerAction = when (kind) {
            BrowseSheetKind.Type -> {
                { ResetHeaderButton(draft.types.isNotEmpty()) { draft = draft.copy(types = emptySet()) } }
            }
            BrowseSheetKind.Language -> {
                { ResetHeaderButton(draft.languages.isNotEmpty()) { draft = draft.copy(languages = emptySet()) } }
            }
            else -> null
        },
    ) {
        when (kind) {
            BrowseSheetKind.Type -> {
                EiChipFlow {
                    PluginContentTypes.forEach { type ->
                        EiFilterChip(
                            selected = type in draft.types,
                            onClick = {
                                draft = draft.copy(
                                    types = if (type in draft.types) draft.types - type else draft.types + type,
                                )
                            },
                            label = typeLabel(type),
                        )
                    }
                }
            }
            BrowseSheetKind.Language -> {
                EiChipFlow {
                    languages.forEach { language ->
                        EiFilterChip(
                            selected = language in draft.languages,
                            onClick = {
                                draft = draft.copy(
                                    languages = if (language in draft.languages) {
                                        draft.languages - language
                                    } else {
                                        draft.languages + language
                                    },
                                )
                            },
                            label = language,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.finder_sheet_language_local_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    modifier = Modifier.padding(top = EiSpace.S),
                )
            }
            BrowseSheetKind.Sort -> {
                SourceSort.entries.forEach { sort ->
                    val selected = draft.sort == sort
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) {
                                draft = if (selected) {
                                    draft.copy(descending = !draft.descending)
                                } else {
                                    // Name reads A-Z, the others biggest first.
                                    draft.copy(
                                        sort = sort,
                                        descending = sort == SourceSort.Library ||
                                            sort == SourceSort.MostUsed,
                                    )
                                }
                            }
                            .defaultMinSize(minHeight = EiSize.Touch),
                    ) {
                        EiRadioButton(selected = selected, onClick = null)
                        Text(
                            text = stringResource(
                                when (sort) {
                                    SourceSort.Name -> R.string.finder_source_sort_name
                                    SourceSort.Library -> R.string.finder_source_sort_library
                                    SourceSort.Language -> R.string.finder_source_sort_language
                                    SourceSort.MostUsed -> R.string.finder_source_sort_most_used
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = EiSpace.M),
                        )
                        if (selected) {
                            Icon(
                                imageVector = if (draft.descending) {
                                    Icons.Filled.ArrowDownward
                                } else {
                                    Icons.Filled.ArrowUpward
                                },
                                contentDescription = stringResource(
                                    if (draft.descending) {
                                        R.string.finder_sort_desc_cd
                                    } else {
                                        R.string.finder_sort_asc_cd
                                    },
                                ),
                                tint = extra.accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            BrowseSheetKind.Pins -> {
                val pinIndex = pinnedOrder.withIndex().associate { it.value to it.index }
                val ordered = remember(sources, pinnedOrder) {
                    sources.sortedWith(
                        compareBy<CatalogSource> { !(it.pinned && it.local) }
                            .thenBy { !it.pinned }
                            .thenBy {
                                if (it.pinned) pinIndex[it.id] ?: Int.MAX_VALUE else Int.MAX_VALUE
                            }
                            .thenBy { it.name.lowercase() },
                    )
                }
                ordered.forEachIndexed { index, source ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            // Toggleable (not clickable+R Switch) so the row's
                            // on/off state is announced; Switch itself carries
                            // no semantics when onCheckedChange is null.
                            .toggleable(
                                value = source.pinned,
                                enabled = pinningId == null,
                                role = Role.Switch,
                                onValueChange = { onTogglePin(source.id) },
                            )
                            .defaultMinSize(minHeight = EiSize.Row),
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
                    ) {
                        SourceIconTile(source)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sourceDisplayName(source),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (source.local) {
                                Text(
                                    text = stringResource(R.string.finder_pins_local_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.muted,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (source.pinned && !source.local) {
                            val pinnedPosition = ordered.take(index)
                                .count { it.pinned && !it.local }
                            val pinnedTotal = ordered.count { it.pinned && !it.local }
                            EiIconButton(
                                icon = Icons.Filled.ArrowUpward,
                                contentDescription = stringResource(R.string.finder_pin_move_up),
                                onClick = { onMovePin(source.id, true) },
                                enabled = pinningId == null && pinnedPosition > 0,
                            )
                            EiIconButton(
                                icon = Icons.Filled.ArrowDownward,
                                contentDescription = stringResource(R.string.finder_pin_move_down),
                                onClick = { onMovePin(source.id, false) },
                                enabled = pinningId == null && pinnedPosition < pinnedTotal - 1,
                            )
                        }
                        EiSwitch(checked = source.pinned, onCheckedChange = null, enabled = pinningId == null)
                    }
                }
            }
        }
    }
}

@Composable
private fun ResetHeaderButton(enabled: Boolean, onClick: () -> Unit) {
    EiButton(
        onClick = onClick,
        style = EiButtonStyle.Secondary,
        enabled = enabled,
    ) {
        Text(text = stringResource(R.string.finder_reset))
    }
}
