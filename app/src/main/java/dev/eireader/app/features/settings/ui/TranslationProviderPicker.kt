package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiPickerHeader
import dev.eireader.uikit.EiPickerRow
import dev.eireader.uikit.EiRadioButton
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTag
import dev.eireader.uikit.LocalEiExtraColors

// Single-layer provider picker opened from the Global translation provider card.
// Tapping a row selects the provider and closes the sheet; the Edit plate only
// opens that provider's detail page and never changes the active provider.
@Composable
internal fun TranslationProviderSheet(
    activeKey: String,
    onClose: () -> Unit,
    onEdit: (TranslationProviderOption) -> Unit,
) {
    val s = AppSettings
    // Persisted provider keys can be legacy/non-canonical; match rows against
    // the canonical enum key so the Active badge/radio still appears.
    val resolvedActiveKey = TranslationProviderOption.from(activeKey).key
    val select: (TranslationProviderOption) -> Unit = { option ->
        s.provider = option.key
        // Yandex PA caps concurrency lower than the rest.
        s.chunkConcurrency = s.chunkConcurrency.coerceAtMost(option.maxChunkConcurrency)
        onClose()
    }
    AppBottomSheet(
        title = stringResource(R.string.st_tr_provider),
        description = stringResource(R.string.st_tr_provider_desc),
        onClose = onClose,
    ) {
        ProviderGroup(
            title = stringResource(R.string.st_tr_provider_group_ai),
            options = TranslationProviderOption.entries.filter { it.isLlm },
            activeKey = resolvedActiveKey,
            onSelect = select,
            onEdit = onEdit,
        )
        ProviderGroup(
            title = stringResource(R.string.st_tr_provider_group_machine),
            options = TranslationProviderOption.entries.filterNot { it.isLlm },
            activeKey = resolvedActiveKey,
            onSelect = select,
            onEdit = onEdit,
        )
    }
}

@Composable
private fun ProviderGroup(
    title: String,
    options: List<TranslationProviderOption>,
    activeKey: String,
    onSelect: (TranslationProviderOption) -> Unit,
    onEdit: (TranslationProviderOption) -> Unit,
) {
    if (options.isEmpty()) return
    val extra = LocalEiExtraColors.current
    EiPickerHeader(
        text = title,
        modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xxs),
    )
    options.forEachIndexed { index, option ->
        if (index > 0) EiRowDivider()
        val active = option.key == activeKey
        val experimental = option.isExperimental()
        val missingKey = option.keyMissing()
        val hasBadge = active || experimental || missingKey
        EiPickerRow(
            title = stringResource(option.label),
            meta = stringResource(option.description),
            selected = active,
            onClick = { onSelect(option) },
            leading = { EiRadioButton(selected = active, onClick = null) },
            trailing = if (hasBadge || option.hasSettings) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                    ) {
                        if (active) {
                            EiTag(label = stringResource(R.string.st_tr_compatible_active))
                        }
                        if (experimental) {
                            EiTag(label = stringResource(R.string.st_tr_provider_experimental))
                        }
                        if (missingKey) {
                            EiTag(
                                label = stringResource(R.string.st_tr_provider_key_missing),
                                emphasized = true,
                            )
                        }
                        if (option.hasSettings) {
                            EiIconButton(
                                icon = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.st_tr_edit_provider_cd, stringResource(option.label)),
                                style = EiIconButtonStyle.Plate,
                                tint = extra.accent,
                                onClick = { onEdit(option) },
                            )
                        }
                    }
                }
            } else {
                null
            },
        )
    }
}
