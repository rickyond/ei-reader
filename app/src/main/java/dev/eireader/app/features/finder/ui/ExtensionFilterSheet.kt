package dev.eireader.app.features.finder.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.SheetSection
import dev.eireader.app.features.finder.domain.ExtensionFilters
import dev.eireader.app.features.finder.domain.ExtensionStatus
import dev.eireader.app.features.library.domain.ContentType

// Manage-extensions filters in ONE bottom sheet. The query is edited inline
// on the search bar, so the sheet only carries type, language and — on the
// Installed tab only — status. Reset clears the filters but keeps the query.
@Composable
fun ExtensionFilterSheet(
    applied: ExtensionFilters,
    languages: List<String>,
    showStatus: Boolean,
    onApply: (ExtensionFilters) -> Unit,
    onClose: () -> Unit,
) {
    var draft by remember { mutableStateOf(applied) }

    // Draft-only until Apply (FR-035): chips edit the draft, Close discards.
    // The inline search owns the query; never write a stale copy back.
    AppBottomSheet(
        title = stringResource(R.string.finder_ext_sheet_title),
        description = stringResource(R.string.finder_ext_sheet_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.finder_apply),
        onDone = {
            onApply(
                draft.copy(
                    query = applied.query,
                    status = if (showStatus) draft.status else applied.status,
                ),
            )
            onClose()
        },
        // One Reset standard: the sheet header carries it (template:
        // CatalogFilterSheet). Reset clears the filters but keeps the query.
        headerAction = {
            EiButton(
                onClick = {
                    draft = draft.copy(
                        types = emptySet(),
                        languages = emptySet(),
                        status = if (showStatus) ExtensionStatus.Any else draft.status,
                    )
                },
                style = EiButtonStyle.Secondary,
                enabled = draft.types.isNotEmpty() ||
                    draft.languages.isNotEmpty() ||
                    (showStatus && draft.status != ExtensionStatus.Any),
            ) {
                Text(text = stringResource(R.string.finder_reset))
            }
        },
    ) {
        SheetSection(title = stringResource(R.string.finder_btn_type)) {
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
        SheetSection(title = stringResource(R.string.finder_btn_language)) {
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
        }
        if (showStatus) {
            SheetSection(title = stringResource(R.string.finder_status_title)) {
                EiChipFlow {
                    ExtensionStatus.entries.forEach { status ->
                        EiFilterChip(
                            selected = draft.status == status,
                            onClick = { draft = draft.copy(status = status) },
                            label = stringResource(
                                when (status) {
                                    ExtensionStatus.Any -> R.string.finder_filter_all
                                    ExtensionStatus.Enabled -> R.string.finder_ext_status_enabled
                                    ExtensionStatus.Disabled -> R.string.finder_ext_status_disabled
                                    ExtensionStatus.Updates -> R.string.finder_ext_status_updates
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}
