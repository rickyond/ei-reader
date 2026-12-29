package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiPickerHeader
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTag
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsRadioRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsTextField
import dev.eireader.uikit.SheetSection

// The one translation editor shared by the per-plugin sheet, the per-novel
// sheet and the book page's translator tool:
// enabled switch, language pair, service (inheriting the global one, named
// outright), scope, FULL-only title switches and the LLM prompt.
@Composable
internal fun TranslationConfigContent(
    config: TranslationConfig,
    // Hosts that already own the service can hide this section.
    showProvider: Boolean = true,
    // The service list starts folded so the pair and scope stay reachable;
    // hosts can open it directly when the service is the main task.
    providerInitiallyExpanded: Boolean = false,
    showScope: Boolean = true,
    // Reader inserts its global parallel control where scope sits elsewhere.
    afterPair: (@Composable () -> Unit)? = null,
    // Manga: only the scripts it can recognise are offered as a source.
    sourceFilter: Set<String>? = null,
    // Per-book editors pass a detector; settings levels leave it null.
    onDetectSource: (() -> Unit)? = null,
    detectingSource: Boolean = false,
    // Opens the service's own page; hosts render it instead of stacking a
    // dialog over the sheet (CompatibleProfilesSection has its own sub-page).
    onEditProvider: (TranslationProviderOption) -> Unit,
    onChange: (TranslationConfig) -> Unit,
) {
    val s = AppSettings
    val provider = TranslationProviderOption.from(config.provider.ifBlank { s.provider })
    val isLlm = provider.isLlm
    val extra = LocalEiExtraColors.current
    val compatibleEndpoint = if (provider == TranslationProviderOption.OpenAiCompatible) {
        activeCompatibleProfile(s.compatibleProfiles, s.compatibleProfileId)?.label
    } else {
        null
    }

    SettingsSwitchRow(
        title = stringResource(R.string.st_translation_enable),
        checked = config.enabled,
        onChange = { onChange(config.copy(enabled = it)) },
        horizontalPadding = 0.dp,
    )
    TranslationPairControls(
        source = config.source,
        target = config.target,
        onPairChange = { src, tgt -> onChange(config.copy(source = src, target = tgt)) },
        sourceFilter = sourceFilter,
        onDetectSource = onDetectSource,
        detectingSource = detectingSource,
    )
    if (showProvider) {
        // Ten radio rows would fill the whole sheet; keep the section folded so
        // the pair and scope stay reachable without scrolling.
        val effectiveLabel = stringResource(provider.label)
        val inheritedLabel = stringResource(R.string.st_pt_inherit_fmt, effectiveLabel)
        val inheritSelected = config.provider.isBlank()
        val effectiveMissingKey = provider.keyMissing()
        val inheritKeyMissing = inheritRowKeyMissing(inheritSelected, effectiveMissingKey)
        SheetSection(
            title = stringResource(R.string.st_tr_provider),
            initiallyExpanded = providerInitiallyExpanded,
            // Collapsed or expanded, the header names the active or inherited service.
            summary = providerSummary(
                configuredProvider = config.provider,
                activeLabel = effectiveLabel,
                inheritedLabel = inheritedLabel,
                compatibleEndpoint = compatibleEndpoint,
            ),
        ) {
            SettingsRadioRow(
                // Inheriting resolves to the global provider, so the row names it
                // outright instead of an abstract "from global".
                title = stringResource(R.string.st_pt_inherit_fmt, providerLabel(s.provider)),
                selected = inheritSelected,
                modifier = Modifier.padding(horizontal = EiSpace.S),
                onClick = { onChange(config.copy(provider = "")) },
                trailing = if (inheritSelected) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                        ) {
                            EiTag(label = stringResource(R.string.st_tr_provider_inherited))
                            if (inheritKeyMissing) {
                                EiTag(
                                    label = stringResource(R.string.st_tr_provider_key_missing),
                                    emphasized = true,
                                )
                            }
                        }
                    }
                } else {
                    null
                },
            )
            ProviderOptionGroup(
                title = stringResource(R.string.st_tr_provider_group_ai),
                options = TranslationProviderOption.entries.filter { it.isLlm },
                selectedKey = config.provider,
                onSelect = { option -> onChange(config.copy(provider = option.key)) },
                onEditProvider = onEditProvider,
            )
            ProviderOptionGroup(
                title = stringResource(R.string.st_tr_provider_group_machine),
                options = TranslationProviderOption.entries.filterNot { it.isLlm },
                selectedKey = config.provider,
                onSelect = { option -> onChange(config.copy(provider = option.key)) },
                onEditProvider = onEditProvider,
            )
            Text(
                text = stringResource(R.string.st_tr_provider_edit_global_hint),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
            )
        }
    }
    afterPair?.invoke()
    if (showScope) {
        SheetSection(title = stringResource(R.string.st_pt_scope)) {
            SettingsRadioRow(
                title = stringResource(R.string.st_pt_scope_standard),
                selected = !config.full,
                onClick = { onChange(config.copy(full = false)) },
            )
            SettingsRadioRow(
                title = stringResource(R.string.st_pt_scope_full),
                selected = config.full,
                onClick = { onChange(config.copy(full = true)) },
            )
        }
        if (config.full) {
            // Full scope also covers chapter lists, so translating those titles
            // and choosing where they show belong to one section.
            SheetSection(title = stringResource(R.string.st_pt_titles)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_pt_chapter_titles),
                    subtitle = stringResource(R.string.st_pt_chapter_titles_desc),
                    checked = config.chapterTitles,
                    onChange = { onChange(config.copy(chapterTitles = it)) },
                    horizontalPadding = 0.dp,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.st_pt_titles_library),
                    subtitle = stringResource(R.string.st_pt_titles_library_desc),
                    checked = !config.hideLibrary,
                    onChange = { onChange(config.copy(hideLibrary = !it)) },
                    horizontalPadding = 0.dp,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.st_pt_titles_history),
                    subtitle = stringResource(R.string.st_pt_titles_history_desc),
                    checked = !config.hideHistory,
                    onChange = { onChange(config.copy(hideHistory = !it)) },
                    horizontalPadding = 0.dp,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.st_pt_titles_catalog),
                    subtitle = stringResource(R.string.st_pt_titles_catalog_desc),
                    checked = !config.hideCatalog,
                    onChange = { onChange(config.copy(hideCatalog = !it)) },
                    horizontalPadding = 0.dp,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.st_pt_titles_search),
                    subtitle = stringResource(R.string.st_pt_titles_search_desc),
                    checked = !config.hideSearch,
                    onChange = { onChange(config.copy(hideSearch = !it)) },
                    horizontalPadding = 0.dp,
                )
            }
        }
    }
    if (isLlm) {
        // Visible straight away: choosing an LLM provider is where the
        // per-source override prompt becomes relevant.
        SheetSection(title = stringResource(R.string.st_tr_prompts), initiallyExpanded = false) {
            SettingsTextField(
                label = stringResource(R.string.st_tr_prompt_label),
                value = config.prompt,
                onChange = { onChange(config.copy(prompt = it)) },
                tip = stringResource(R.string.st_pt_prompt_tip),
                singleLine = false,
                minLines = 3,
                maxLines = 8,
            )
        }
    }
}

// Missing-key badge belongs to the inherit row only while it is the selected
// row; an explicit provider row carries its own keyMissing() badge.
internal fun inheritRowKeyMissing(
    inheritSelected: Boolean,
    effectiveProviderMissingKey: Boolean,
): Boolean = inheritSelected && effectiveProviderMissingKey

internal fun translationConfigSaveableRow(config: TranslationConfig): List<Any> = listOf(
    config.enabled,
    config.source,
    config.target,
    config.provider,
    config.full,
    config.prompt,
    config.hideLibrary,
    config.hideHistory,
    config.hideCatalog,
    config.hideSearch,
    config.chapterTitles,
)

internal fun translationConfigFromSaveableRow(row: List<Any>): TranslationConfig = TranslationConfig(
    enabled = row[0] as Boolean,
    source = row[1] as String,
    target = row[2] as String,
    provider = row[3] as String,
    full = row[4] as Boolean,
    prompt = row[5] as String,
    hideLibrary = row[6] as Boolean,
    hideHistory = row[7] as Boolean,
    hideCatalog = row[8] as Boolean,
    hideSearch = row[9] as Boolean,
    chapterTitles = row[10] as Boolean,
)

internal val TranslationConfigSaver: Saver<TranslationConfig, Any> = listSaver(
    save = { translationConfigSaveableRow(it) },
    restore = { translationConfigFromSaveableRow(it) },
)

// Summary of the service section: an inherited setting names the global
// service ("Global — X"), an explicit one carries the active service label.
internal fun providerSummary(
    configuredProvider: String,
    activeLabel: String,
    inheritedLabel: String,
    compatibleEndpoint: String?,
): String = listOfNotNull(
    if (configuredProvider.isBlank()) inheritedLabel else activeLabel,
    compatibleEndpoint?.takeIf { it.isNotBlank() },
).joinToString(" · ")

@Composable
private fun ProviderOptionGroup(
    title: String,
    options: List<TranslationProviderOption>,
    selectedKey: String,
    onSelect: (TranslationProviderOption) -> Unit,
    onEditProvider: (TranslationProviderOption) -> Unit,
) {
    if (options.isEmpty()) return
    val extra = LocalEiExtraColors.current
    EiPickerHeader(
        text = title,
        modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xxs),
    )
    options.forEachIndexed { index, option ->
        if (index > 0) EiRowDivider()
        val selected = option.key == selectedKey
        val experimental = option.isExperimental()
        val missingKey = option.keyMissing()
        val hasBadge = selected || experimental || missingKey
        // Same row as Settings > Provider: description under the name, inset
        // selection pill, badges, and the Edit plate only for services that
        // actually have settings.
        SettingsRadioRow(
            title = stringResource(option.label),
            subtitle = stringResource(option.description),
            selected = selected,
            modifier = Modifier.padding(horizontal = EiSpace.S),
            onClick = { onSelect(option) },
            trailing = if (hasBadge || option.hasSettings) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                    ) {
                        if (selected) {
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
                                modifier = Modifier.padding(end = EiSpace.S),
                                onClick = { onEditProvider(option) },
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

// Pair gate: an inherited side resolves to the global value, and only a
// resolved, non-identical pair can translate.
internal fun isTranslationPairValid(config: TranslationConfig): Boolean {
    val s = AppSettings
    val source = config.source.ifBlank { s.globalSource }
    val target = config.target.ifBlank { s.globalTarget }
    return source.isNotBlank() && target.isNotBlank() && source != target
}

// Save gate shared by all translation editors: "off" is always savable, so the
// user can store a disabled config (or just a provider) without inventing a
// pair first. An enabled config still needs a usable pair.
internal fun isTranslationSaveEnabled(config: TranslationConfig): Boolean =
    !config.enabled || isTranslationPairValid(config)

// Override sheets also treat a clean draft as non-savable so Save never writes
// an override the user did not change.
internal fun overrideTranslationSaveEnabled(
    existing: TranslationConfig?,
    draft: TranslationConfig,
): Boolean = draft != (existing ?: TranslationConfig()) && isTranslationSaveEnabled(draft)
