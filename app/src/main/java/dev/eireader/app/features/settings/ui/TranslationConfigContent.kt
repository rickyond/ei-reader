package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsRadioRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsTextField
import dev.eireader.uikit.SheetSection

// The one translation editor shared by the per-plugin sheet, the per-novel
// sheet and the book page's translator tool:
// enabled switch, service (inheriting the global one, named outright),
// language pair, scope, FULL-only title switches and the LLM prompt.
@Composable
internal fun TranslationConfigContent(
    config: TranslationConfig,
    // Hosts that already own the service can hide this section.
    showProvider: Boolean = true,
    // Reader opens the provider list directly so a chapter's service can be
    // switched without hunting in a folded section; other hosts keep it folded.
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
    if (showProvider) {
        // Ten radio rows would fill the whole sheet; keep the section folded so
        // the pair and scope stay reachable without scrolling.
        SheetSection(
            title = stringResource(R.string.st_tr_provider),
            initiallyExpanded = providerInitiallyExpanded,
            // Collapsed or expanded, the header states the service in effect.
            summary = listOfNotNull(stringResource(provider.label), compatibleEndpoint)
                .joinToString(" · "),
        ) {
            SettingsRadioRow(
                // Inheriting resolves to the global provider, so the row names it
                // outright instead of an abstract "from global".
                title = stringResource(R.string.st_pt_inherit_fmt, providerLabel(s.provider)),
                selected = config.provider.isBlank(),
                modifier = Modifier.padding(horizontal = EiSpace.S),
                onClick = { onChange(config.copy(provider = "")) },
            )
            TranslationProviderOption.entries.forEach { option ->
                EiRowDivider()
                // Same row as Settings > Provider: description under the name,
                // inset selection pill, and the Edit plate only for services
                // that actually have settings.
                SettingsRadioRow(
                    title = stringResource(option.label),
                    subtitle = stringResource(option.description),
                    selected = config.provider == option.key,
                    modifier = Modifier.padding(horizontal = EiSpace.S),
                    onClick = { onChange(config.copy(provider = option.key)) },
                    trailing = if (option.hasSettings) {
                        {
                            EiIconButton(
                                icon = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.st_edit),
                                style = EiIconButtonStyle.Plate,
                                tint = extra.accent,
                                modifier = Modifier.padding(end = EiSpace.S),
                                onClick = { onEditProvider(option) },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
    TranslationPairControls(
        source = config.source,
        target = config.target,
        onPairChange = { src, tgt -> onChange(config.copy(source = src, target = tgt)) },
        sourceFilter = sourceFilter,
        onDetectSource = onDetectSource,
        detectingSource = detectingSource,
    )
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
