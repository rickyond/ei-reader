package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.ChipRow

import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.uikit.SheetHeaderAction
import dev.eireader.uikit.SheetSection
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.data.providerKeyCount
import dev.eireader.app.features.translation.data.providerKeysCount
import dev.eireader.data.library.LibraryRepository
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle

private enum class PromptSheetTarget { System, Manga }

// Translation (ported from NoveLA's translation settings): the global pair and
// switch, provider, provider keys/models, the LLM prompt, per-novel prompts,
// LLM limits and the per-novel / per-plugin overrides. Per-novel pairs live on
// the book page, per-plugin ones in the plugin settings; this screen is the
// global level they inherit from. Only the provider block that matches the
// choice is shown.
@Composable
fun TranslationSettingsScreen(
    contentPadding: PaddingValues,
    onOpen: (route: String) -> Unit,
    library: LibraryRepository,
) {
    val s = AppSettings
    var promptTarget by remember { mutableStateOf<PromptSheetTarget?>(null) }
    var providerPickerOpen by remember { mutableStateOf(false) }
    val providerOption = TranslationProviderOption.from(s.provider)
    val isLlm = providerOption.isLlm
    // The global switch is only meaningful with a resolved pair: both sides
    // set and different (same rule as the per-novel/per-plugin editors).
    val hasGlobalPair = s.globalSource.isNotBlank() && s.globalTarget.isNotBlank()
    val sameGlobalPair = hasGlobalPair && s.globalSource == s.globalTarget
    val globalPairValid = hasGlobalPair && !sameGlobalPair
    val mangaContext = LocalContext.current
    val mangaAvailable = MangaFeature.available(mangaContext)
    val extra = LocalEiExtraColors.current

    SettingsPage(contentPadding) {
        item(key = "mode") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_mode),
                description = stringResource(R.string.st_tr_global_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_tr_global_switch),
                    subtitle = stringResource(
                        when {
                            !hasGlobalPair && s.globalSource.isBlank() -> R.string.st_tr_global_needs_source
                            !hasGlobalPair -> R.string.st_tr_global_needs_pair
                            sameGlobalPair -> R.string.st_pt_pair_same
                            else -> R.string.st_tr_global_switch_desc
                        },
                    ),
                    checked = s.translationGlobalMode && globalPairValid,
                    onChange = { s.translationGlobalMode = it },
                    enabled = globalPairValid,
                )
                EiRowDivider()
                // Same pair editor as the per-novel and per-plugin levels.
                // At the global level a blank side is simply "not set", not
                // an inherited value.
                Column(
                    modifier = Modifier.padding(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.S,
                    ),
                ) {
                    TranslationPairControls(
                        source = s.globalSource,
                        target = s.globalTarget,
                        onPairChange = { source, target ->
                            s.globalSource = source
                            s.globalTarget = target
                            // The global mode can never stay on without a valid pair.
                            if (s.globalSource.isBlank() || s.globalTarget.isBlank() || s.globalSource == s.globalTarget) {
                                s.translationGlobalMode = false
                            }
                        },
                        isGlobal = true,
                        sectionTitle = stringResource(R.string.st_tr_pair),
                    )
                }
                SettingsHint(stringResource(R.string.st_tr_scope_hint))
            }
        }
        item(key = "provider") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_provider),
                contentPadding = PaddingValues(0.dp),
            ) {
                // Compact summary: tapping opens the provider picker sheet,
                // the Edit plate opens the active provider's own page.
                SettingsValueRow(
                    title = stringResource(providerOption.label),
                    subtitle = stringResource(providerOption.description),
                    value = stringResource(R.string.st_tr_provider_change),
                    onClick = { providerPickerOpen = true },
                    trailing = if (providerOption.hasSettings) {
                        {
                            EiIconButton(
                                icon = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.st_edit),
                                style = EiIconButtonStyle.Plate,
                                tint = extra.accent,
                                modifier = Modifier.padding(end = EiSpace.S),
                                onClick = {
                                    onOpen(SettingsRoutes.providerDetail(providerOption.key))
                                },
                            )
                        }
                    } else {
                        null
                    },
                )
                EiRowDivider()
                TranslationTestRow(providerKey = providerOption.key)
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_keys_title),
                    subtitle = stringResource(R.string.st_keys_row_desc),
                    value = stringResource(
                        R.string.st_keys_value_fmt,
                        providerKeyCount(),
                        providerKeysCount(),
                    ),
                    onClick = { onOpen(SettingsRoutes.ProviderKeys) },
                )
            }
        }
        item(key = "cache") {
            TranslationCacheCard(library = library)
        }
        item(key = "display") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_display),
                description = stringResource(R.string.st_tr_display_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                // NoveLA semantics: off / translation first / original first.
                // One horizontally scrolling chip line, never a wrapping row.
                ChipRow(
                    options = listOf(
                        ChipOption("off", stringResource(R.string.st_off)),
                        ChipOption("translation", stringResource(R.string.st_tr_order_translation)),
                        ChipOption("original", stringResource(R.string.st_tr_order_original)),
                    ),
                    selectedIds = setOf(
                        when {
                            !s.parallelEnabled -> "off"
                            s.parallelOrder == "TRANSLATION_FIRST" -> "translation"
                            else -> "original"
                        },
                    ),
                    onToggle = { id ->
                        when (id) {
                            "off" -> s.parallelEnabled = false
                            "translation" -> {
                                s.parallelEnabled = true
                                s.parallelOrder = "TRANSLATION_FIRST"
                            }
                            else -> {
                                s.parallelEnabled = true
                                s.parallelOrder = "ORIGINAL_FIRST"
                            }
                        }
                    },
                    contentPadding = PaddingValues(EiSpace.L),
                )
            }
        }
        if (mangaAvailable) {
            item(key = "manga") {
                EiSectionCard(
                    title = stringResource(R.string.st_manga_title),
                    description = stringResource(R.string.st_manga_desc),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    MangaTranslationSection(showPerformance = true)
                }
            }
        }
        item(key = "novels") {
            // Per-novel overrides sit next to the global pair they inherit
            // from; the per-plugin overrides follow below.
            EiSectionCard(
                title = stringResource(R.string.st_tr_novels),
                description = stringResource(R.string.st_tr_novels_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_tr_novels_open),
                    value = stringResource(
                        R.string.st_tr_novels_enabled_fmt,
                        s.novelTranslation.values.count { it.enabled },
                    ),
                    onClick = { onOpen(SettingsRoutes.NovelTranslation) },
                )
            }
        }
        item(key = "plugins") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_plugins),
                description = stringResource(R.string.st_tr_plugins_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_tr_plugins_open),
                    value = stringResource(
                        R.string.st_tr_plugins_enabled_fmt,
                        s.pluginTranslation.values.count { it.enabled },
                    ),
                    onClick = { onOpen(SettingsRoutes.PluginTranslation) },
                )
            }
        }
        item(key = "search") {
            EiCard(contentPadding = PaddingValues(0.dp)) {
                SettingsValueRow(
                    title = stringResource(R.string.st_ts_title),
                    subtitle = stringResource(R.string.st_ts_row_desc),
                    value = "",
                    onClick = { onOpen(SettingsRoutes.TranslationSearch) },
                )
            }
        }
        if (isLlm) {
            item(key = "prompts") {
                EiSectionCard(
                    title = stringResource(R.string.st_tr_prompts),
                    description = stringResource(R.string.st_tr_prompts_desc),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    SettingsValueRow(
                        title = stringResource(R.string.st_tr_system_prompt),
                        value = if (s.activePrompt.isBlank()) {
                            stringResource(R.string.st_tr_prompt_default)
                        } else {
                            stringResource(R.string.st_tr_prompt_custom)
                        },
                        onClick = { promptTarget = PromptSheetTarget.System },
                    )
                    if (mangaAvailable) {
                        EiRowDivider()
                        SettingsValueRow(
                            title = stringResource(R.string.st_tr_manga_prompt),
                            subtitle = stringResource(R.string.st_tr_manga_prompt_desc),
                            value = if (s.mangaPrompt.isBlank()) {
                                stringResource(R.string.st_tr_prompt_default)
                            } else {
                                stringResource(R.string.st_tr_prompt_custom)
                            },
                            onClick = { promptTarget = PromptSheetTarget.Manga },
                        )
                    }
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.st_tr_novel_prompts),
                        subtitle = stringResource(R.string.st_tr_novel_prompts_desc),
                        value = stringResource(R.string.st_tr_novel_prompts_count_fmt, s.novelPrompts.size),
                        onClick = { onOpen(SettingsRoutes.NovelPrompts) },
                    )
                }
            }
        }
        item(key = "advanced") {
            val maxConcurrency = providerOption.maxChunkConcurrency
            val concurrency = s.chunkConcurrency.coerceIn(1, maxConcurrency)
            EiSectionCard(
                title = stringResource(R.string.st_tr_advanced),
                description = stringResource(R.string.st_tr_advanced_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_tr_key_rotation),
                    subtitle = stringResource(
                        if (s.keyRoundRobin) {
                            R.string.st_tr_key_rotation_on
                        } else {
                            R.string.st_tr_key_rotation_off
                        },
                    ),
                    checked = s.keyRoundRobin,
                    onChange = { s.keyRoundRobin = it },
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.st_tr_timeout),
                    subtitle = stringResource(R.string.st_tr_timeout_desc),
                    valueText = stringResource(R.string.st_tr_seconds_fmt, s.timeoutSeconds),
                    value = s.timeoutSeconds.toFloat(),
                    range = 30f..600f,
                    steps = 18,
                    onChange = { s.timeoutSeconds = it.toInt() / 30 * 30 },
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.st_tr_attempts),
                    subtitle = stringResource(R.string.st_tr_attempts_desc),
                    valueText = s.maxAttempts.toString(),
                    value = s.maxAttempts.toFloat(),
                    range = 1f..10f,
                    steps = 8,
                    onChange = { s.maxAttempts = it.toInt() },
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.st_tr_max_chars),
                    subtitle = stringResource(R.string.st_tr_max_chars_desc),
                    valueText = if (s.maxCharsPerRequest == 0) {
                        stringResource(R.string.st_tr_tokens_auto)
                    } else {
                        s.maxCharsPerRequest.toString()
                    },
                    value = s.maxCharsPerRequest.toFloat(),
                    range = 0f..50_000f,
                    steps = 49,
                    onChange = { s.maxCharsPerRequest = it.toInt() / 1_000 * 1_000 },
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.st_tr_concurrency),
                    subtitle = stringResource(R.string.st_tr_concurrency_desc),
                    valueText = concurrency.toString(),
                    value = concurrency.toFloat(),
                    range = 1f..maxConcurrency.toFloat(),
                    steps = maxConcurrency - 2,
                    onChange = { s.chunkConcurrency = it.toInt().coerceIn(1, maxConcurrency) },
                )
                if (isLlm) {
                    EiRowDivider()
                    SettingsSliderRow(
                        title = stringResource(R.string.st_tr_max_output),
                        subtitle = stringResource(R.string.st_tr_max_output_desc),
                        valueText = if (s.maxOutputTokens == 0) {
                            stringResource(R.string.st_tr_tokens_auto)
                        } else {
                            s.maxOutputTokens.toString()
                        },
                        value = s.maxOutputTokens.toFloat(),
                        range = 0f..16_000f,
                        steps = 15,
                        onChange = { s.maxOutputTokens = it.toInt() / 1_000 * 1_000 },
                    )
                }
            }
        }
    }

    when (promptTarget) {
        PromptSheetTarget.System -> PromptManagerSheet(onClose = { promptTarget = null })
        PromptSheetTarget.Manga -> PromptManagerSheet(
            onClose = { promptTarget = null },
            titleRes = R.string.st_tr_manga_prompt,
            descriptionRes = R.string.st_tr_manga_prompt_sheet_desc,
            initialText = s.mangaPrompt,
            onSaveText = { s.mangaPrompt = it },
        )
        null -> Unit
    }

    if (providerPickerOpen) {
        TranslationProviderSheet(
            activeKey = TranslationProviderOption.from(s.provider).key,
            onClose = { providerPickerOpen = false },
            onEdit = { option ->
                providerPickerOpen = false
                onOpen(SettingsRoutes.providerDetail(option.key))
            },
        )
    }
}

// Back/scrim/swipe guard for the prompt sheet: while there are unsaved edits
// every dismiss attempt is vetoed and only surfaces the inline discard panel.
// The sheet closes only via Apply or the explicit Discard button, so a second
// Back/scrim while the panel is already open is still vetoed.
internal fun promptDismissIsBlocked(dirty: Boolean): Boolean = dirty

// What a Close/Back/scrim attempt should do: dirty edits surface the inline
// discard panel and keep the sheet open; a clean sheet closes right away.
internal data class PromptDismissDecision(val blocked: Boolean, val showDiscard: Boolean)

internal fun promptDismissDecision(dirty: Boolean): PromptDismissDecision =
    if (promptDismissIsBlocked(dirty)) {
        PromptDismissDecision(blocked = true, showDiscard = true)
    } else {
        PromptDismissDecision(blocked = false, showDiscard = false)
    }

// The LLM system prompt: editor with the two placeholders, saved presets
// (tap loads, cross deletes), "save as preset" by name, and the locale switch
// for the language names put into the placeholders. Applies on Apply.
@Composable
fun PromptManagerSheet(
    onClose: () -> Unit,
    titleRes: Int = R.string.st_tr_system_prompt,
    descriptionRes: Int = R.string.st_tr_prompt_sheet_desc,
    initialText: String = AppSettings.activePrompt,
    onSaveText: (String) -> Unit = { AppSettings.activePrompt = it },
) {
    val s = AppSettings
    var textField by remember(initialText) { mutableStateOf(TextFieldValue(initialText)) }
    var englishNames by remember { mutableStateOf(s.promptEnglishLocale) }
    var presetName by remember { mutableStateOf("") }
    var pendingPresetDelete by remember { mutableStateOf<String?>(null) }
    var pendingPresetOverwrite by remember { mutableStateOf<String?>(null) }
    var pendingDiscard by remember { mutableStateOf(false) }
    val extra = LocalEiExtraColors.current
    val text = textField.text
    val clean = presetName.trim()
    val dirty = text != initialText || englishNames != s.promptEnglishLocale
    LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }
    val showDiscardWarning = dirty && pendingDiscard
    val sourceName = s.globalSource.takeIf { it.isNotBlank() }?.let { promptLanguageName(it, englishNames) }
    val targetName = s.globalTarget.takeIf { it.isNotBlank() }?.let { promptLanguageName(it, englishNames) }
    val preview = promptPreview(text, sourceName, targetName)

    fun insertPlaceholder(token: String) {
        val value = textField
        val start = if (value.selection.start >= 0) {
            value.selection.start.coerceIn(0, value.text.length)
        } else {
            value.text.length
        }
        val end = if (value.selection.end >= 0) {
            value.selection.end.coerceIn(0, value.text.length)
        } else {
            start
        }
        val from = minOf(start, end)
        val to = maxOf(start, end)
        val next = value.text.replaceRange(from, to, token)
        textField = TextFieldValue(next, TextRange(from + token.length))
    }

    fun savePreset(name: String) {
        s.promptPresets.removeAll { it.first.equals(name, ignoreCase = true) }
        s.promptPresets.add(0, name to text)
        presetName = ""
        pendingPresetOverwrite = null
    }

    AppBottomSheet(
        title = stringResource(titleRes),
        description = stringResource(descriptionRes),
        onClose = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true else onClose()
        },
        onDismissAttempt = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true
            decision.blocked
        },
        doneLabel = stringResource(R.string.st_apply),
        onDone = {
            onSaveText(text)
            s.promptEnglishLocale = englishNames
            onClose()
        },
        // Prompt reset is a header action, not a button at the bottom.
        headerAction = {
            SheetHeaderAction(
                label = stringResource(R.string.st_tr_prompt_reset),
                enabled = text.isNotEmpty(),
                onClick = { textField = TextFieldValue("") },
            )
        },
        stickyHeader = if (showDiscardWarning) {
            {
                DiscardChangesInline(
                    onDiscard = onClose,
                    onKeepEditing = { pendingDiscard = false },
                )
            }
        } else {
            null
        },
    ) {
        EiTextField(
            value = textField,
            onValueChange = { textField = it },
            label = stringResource(R.string.st_tr_prompt_label),
            placeholder = stringResource(R.string.st_tr_prompt_placeholder),
            singleLine = false,
            minLines = 4,
            maxLines = 10,
            modifier = Modifier.fillMaxWidth(),
        )
        if (dirty) {
            Text(
                text = stringResource(R.string.st_tr_prompt_unsaved),
                style = MaterialTheme.typography.labelSmall,
                color = extra.accent,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
        }
        Text(
            text = stringResource(R.string.st_tr_prompt_placeholders),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
        EiChipFlow(modifier = Modifier.padding(top = EiSpace.S)) {
            listOf("{source_language}", "{target_language}").forEach { token ->
                // Insert actions, not toggle chips: no selected state for
                // TalkBack to announce.
                EiButton(
                    style = EiButtonStyle.Secondary,
                    onClick = { insertPlaceholder(token) },
                ) {
                    Text(text = token)
                }
            }
        }
        Column(modifier = Modifier.padding(top = EiSpace.M)) {
            Text(
                text = stringResource(R.string.st_tr_prompt_preview),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            EiCard(contentPadding = PaddingValues(EiSpace.M)) {
                Text(
                    text = if (text.isBlank()) {
                        stringResource(R.string.st_tr_prompt_preview_empty)
                    } else {
                        preview
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (text.isBlank()) extra.muted else MaterialTheme.colorScheme.onSurface,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        SheetSection(
            title = stringResource(R.string.st_tr_presets),
            modifier = Modifier.padding(top = EiSpace.M),
        ) {
            if (s.promptPresets.isEmpty()) {
                Text(
                    text = stringResource(R.string.st_tr_presets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            }
            s.promptPresets.toList().forEach { (name, prompt) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EiButton(style = EiButtonStyle.Secondary, onClick = { textField = TextFieldValue(prompt) }, modifier = Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                        )
                    }
                    EiIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.st_delete),
                        style = EiIconButtonStyle.Plate,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { pendingPresetDelete = name },
                        modifier = Modifier.padding(start = EiSpace.S),
                    )
                }
                Spacer(modifier = Modifier.height(EiSpace.S))
            }
            val nameToDelete = pendingPresetDelete
            if (nameToDelete != null) {
                // Inline confirm keeps the delete on the sheet instead of
                // stacking a dialog over the bottom sheet.
                Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                    Text(
                        text = stringResource(R.string.st_tr_preset_delete_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = stringResource(R.string.st_tr_preset_delete_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        EiButton(
                            style = EiButtonStyle.Text,
                            onClick = { pendingPresetDelete = null },
                        ) { Text(stringResource(R.string.st_cancel)) }
                        EiButton(
                            style = EiButtonStyle.Destructive,
                            onClick = {
                                s.promptPresets.removeAll { it.first == nameToDelete }
                                pendingPresetDelete = null
                            },
                        ) { Text(stringResource(R.string.st_delete)) }
                    }
                }
                Spacer(modifier = Modifier.height(EiSpace.S))
            }
            EiTextField(
                value = presetName,
                onValueChange = {
                    presetName = it.take(32)
                    pendingPresetOverwrite = null
                },
                label = stringResource(R.string.st_tr_preset_name),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.S),
            )
            EiButton(style = EiButtonStyle.Secondary, leadingIcon = Icons.Filled.Add, onClick = {
                    val existingPreset = s.promptPresets.firstOrNull {
                        it.first.equals(clean, ignoreCase = true)
                    }
                    if (existingPreset != null) {
                        pendingPresetOverwrite = existingPreset.first
                    } else {
                        savePreset(clean)
                    }
                }, enabled = clean.isNotEmpty() && text.isNotBlank()) {
                Text(text = stringResource(R.string.st_tr_preset_save))
            }
            val nameToOverwrite = pendingPresetOverwrite
            if (nameToOverwrite != null) {
                Spacer(modifier = Modifier.height(EiSpace.S))
                Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                    Text(
                        text = stringResource(R.string.st_tr_preset_overwrite_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = stringResource(R.string.st_tr_preset_overwrite_message, nameToOverwrite),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        EiButton(
                            style = EiButtonStyle.Text,
                            onClick = { pendingPresetOverwrite = null },
                        ) { Text(stringResource(R.string.st_cancel)) }
                        EiButton(
                            style = EiButtonStyle.Destructive,
                            onClick = { savePreset(clean) },
                        ) { Text(stringResource(R.string.st_tr_preset_overwrite_confirm)) }
                    }
                }
            }
        }
        SettingsSwitchRow(
            title = stringResource(R.string.st_tr_english_names),
            subtitle = stringResource(R.string.st_tr_english_names_desc),
            checked = englishNames,
            onChange = { englishNames = it },
        )
    }
}

@Composable
internal fun DiscardChangesInline(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
    descriptionRes: Int = R.string.st_tr_prompt_discard_desc,
) {
    val extra = LocalEiExtraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
    ) {
        Text(
            text = stringResource(R.string.st_tr_prompt_unsaved),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(descriptionRes),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
            EiButton(
                style = EiButtonStyle.Text,
                onClick = onKeepEditing,
            ) { Text(stringResource(R.string.st_tr_prompt_keep_editing)) }
            EiButton(
                style = EiButtonStyle.Destructive,
                onClick = onDiscard,
            ) { Text(stringResource(R.string.st_tr_prompt_discard_confirm)) }
        }
    }
}

internal fun promptPreview(template: String, sourceName: String?, targetName: String?): String {
    val source = sourceName?.takeIf { it.isNotBlank() }
    val target = targetName?.takeIf { it.isNotBlank() }
    return template
        .let { if (source != null) it.replace("{source_language}", source) else it }
        .let { if (target != null) it.replace("{target_language}", target) else it }
}

internal fun promptLanguageName(code: String, englishNames: Boolean): String =
    uiLanguageName(code, if (englishNames) java.util.Locale.ENGLISH else uiLocale())
