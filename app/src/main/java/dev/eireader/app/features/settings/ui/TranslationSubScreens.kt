@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarBorder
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiPairButton
import dev.eireader.uikit.EiPickerHeader
import dev.eireader.uikit.EiPickerRow
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiConfirmDialog
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.uikit.SheetHeaderAction
import dev.eireader.uikit.SheetSection
import dev.eireader.uikit.SkeletonBar
import dev.eireader.app.features.finder.data.FinderDataProvider
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.library.data.LibraryDataProvider
import dev.eireader.app.features.library.domain.LibraryBook
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.NovelPrompt
import dev.eireader.app.features.settings.data.NovelTranslation
import dev.eireader.app.features.settings.data.PluginTranslation
import dev.eireader.app.features.settings.data.SettingsLanguages
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.data.TranslationPair
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle

internal enum class OverrideFilter { All, On, Off }

internal fun overrideVisible(title: String, enabled: Boolean, query: String, filter: OverrideFilter): Boolean {
    if (filter == OverrideFilter.On && !enabled) return false
    if (filter == OverrideFilter.Off && enabled) return false
    val q = query.trim()
    return q.isEmpty() || title.contains(q, ignoreCase = true)
}

@Composable
private fun OverrideFilterChips(filter: OverrideFilter, onFilterChange: (OverrideFilter) -> Unit) {
    EiChipFlow(modifier = Modifier.padding(top = EiSpace.S)) {
        OverrideFilter.entries.forEach { option ->
            EiFilterChip(
                selected = filter == option,
                onClick = { onFilterChange(option) },
                label = stringResource(
                    when (option) {
                        OverrideFilter.All -> R.string.st_tr_override_filter_all
                        OverrideFilter.On -> R.string.st_on
                        OverrideFilter.Off -> R.string.st_off
                    },
                ),
            )
        }
    }
}

@Composable
private fun overrideSummary(config: TranslationConfig, alwaysScope: Boolean): String {
    val s = AppSettings
    val notSet = stringResource(R.string.st_tr_not_set)
    val source = config.source.ifBlank { s.globalSource }
        .takeIf { it.isNotBlank() }
        ?.let { uiLanguageName(it) }
        ?: notSet
    val target = config.target.ifBlank { s.globalTarget }
        .takeIf { it.isNotBlank() }
        ?.let { uiLanguageName(it) }
        ?: notSet
    return buildList {
        add(stringResource(R.string.st_pt_pair_fmt, source, target))
        if (config.provider.isNotBlank()) add(providerLabel(config.provider))
        if (alwaysScope || config.full) {
            add(stringResource(if (config.full) R.string.st_pt_scope_full else R.string.st_pt_scope_standard))
        }
    }.joinToString(" · ")
}

// Novel-specific prompts (TRANSLATION_NOVEL_PROMPTS): a searchable list of
// every novel that has its own LLM prompt. Prompts are CREATED from the book's
// translator tool; here they are reviewed, edited and deleted. `append` adds
// to the global prompt, otherwise it replaces it for that novel.
@Composable
fun NovelPromptsScreen(contentPadding: PaddingValues) {
    val s = AppSettings
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<NovelPrompt?>(null) }
    val shown = s.novelPrompts.filter {
        query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) ||
            it.prompt.contains(query.trim(), ignoreCase = true)
    }

    SettingsPage(contentPadding) {
        item(key = "search") {
            EiCard(contentPadding = PaddingValues(EiSpace.S)) {
                EiSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.st_np_search),
                    onClear = { query = "" },
                    modifier = Modifier.fillMaxWidth(),
                    plate = false,
                )
            }
        }
        item(key = "list") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_novel_prompts),
                description = stringResource(R.string.st_np_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                if (s.novelPrompts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.st_np_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalEiExtraColors.current.muted,
                        modifier = Modifier.padding(EiSpace.L),
                    )
                } else if (shown.isEmpty()) {
                    EiEmptyState(
                        title = stringResource(R.string.st_tr_overrides_no_results_title),
                        description = stringResource(R.string.st_tr_overrides_no_results_desc),
                        actionLabel = stringResource(R.string.st_ts_clear_search),
                        onAction = { query = "" },
                        modifier = Modifier.padding(EiSpace.L),
                    )
                }
                shown.forEachIndexed { index, item ->
                    if (index > 0) EiRowDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { editing = item }
                            .defaultMinSize(minHeight = EiSize.Row)
                            .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    if (item.append) R.string.st_np_mode_append else R.string.st_np_mode_replace,
                                ).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalEiExtraColors.current.accent,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = LocalEiExtraColors.current.muted,
                                modifier = Modifier
                                    .padding(start = EiSpace.S)
                                    .size(EiSize.Indicator),
                            )
                        }
                        Text(
                            text = item.prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    editing?.let { item ->
        NovelPromptSheet(item = item, onClose = { editing = null })
    }
}

// Dirty detection for the novel prompt editor: either the prompt text or the
// append/replace mode changed from the saved entry.
internal fun novelPromptDirty(prompt: String, append: Boolean, item: NovelPrompt): Boolean =
    prompt != item.prompt || append != item.append

// One novel prompt editor. Unsaved edits are guarded like the global prompt
// sheet: Back/scrim/Close keep the sheet open and raise the inline discard
// panel until Apply, Discard or Delete closes it explicitly.
@Composable
private fun NovelPromptSheet(item: NovelPrompt, onClose: () -> Unit) {
    val s = AppSettings
    var text by remember(item.bookUrl) { mutableStateOf(item.prompt) }
    var append by remember(item.bookUrl) { mutableStateOf(item.append) }
    var pendingDiscard by remember(item.bookUrl) { mutableStateOf(false) }
    var pendingDelete by remember(item.bookUrl) { mutableStateOf(false) }
    val dirty = novelPromptDirty(text, append, item)
    // A saved/no-longer-dirty editor must not surface a stale discard panel
    // the next time it becomes dirty again.
    LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }
    AppBottomSheet(
        title = item.title,
        description = stringResource(R.string.st_np_sheet_desc),
        onClose = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true else onClose()
        },
        onDismissAttempt = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true
            decision.blocked
        },
        doneLabel = stringResource(R.string.st_save),
        onDone = {
            val index = s.novelPrompts.indexOfFirst { it.bookUrl == item.bookUrl }
            if (index >= 0) s.novelPrompts[index] = item.copy(prompt = text, append = append)
            onClose()
        },
        stickyHeader = if (dirty && pendingDiscard) {
            {
                DiscardChangesInline(
                    descriptionRes = R.string.st_np_discard_desc,
                    onDiscard = onClose,
                    onKeepEditing = { pendingDiscard = false },
                )
            }
        } else {
            null
        },
    ) {
        EiTextField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(R.string.st_tr_prompt_label),
            singleLine = false,
            minLines = 4,
            maxLines = 10,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            modifier = Modifier.padding(top = EiSpace.M),
        ) {
            EiFilterChip(
                selected = append,
                onClick = { append = true },
                label = stringResource(R.string.st_np_mode_append),
            )
            EiFilterChip(
                selected = !append,
                onClick = { append = false },
                label = stringResource(R.string.st_np_mode_replace),
            )
        }
        Text(
            text = stringResource(R.string.st_np_mode_desc),
            style = MaterialTheme.typography.bodySmall,
            color = LocalEiExtraColors.current.muted,
            modifier = Modifier.padding(top = EiSpace.S),
        )
        if (!pendingDelete) {
            EiButton(style = EiButtonStyle.Destructive, onClick = { pendingDelete = true }) {
                Text(text = stringResource(R.string.st_delete))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                Text(
                    text = stringResource(R.string.st_np_delete_confirm_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(R.string.st_np_delete_confirm_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = { pendingDelete = false },
                    ) { Text(stringResource(R.string.st_cancel)) }
                    EiButton(
                        style = EiButtonStyle.Destructive,
                        onClick = {
                            s.novelPrompts.removeAll { it.bookUrl == item.bookUrl }
                            onClose()
                        },
                    ) { Text(stringResource(R.string.st_delete)) }
                }
            }
        }
    }
}

// First paint for the plugin/novel lists: skeleton rows in the real slots,
// never a lone "Loading…" line. Rows use the same card+divider language.
@Composable
private fun TranslationListSkeleton() {
    Column(
        modifier = Modifier.padding(horizontal = EiSpace.L, vertical = EiSpace.M),
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        repeat(3) {
            SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 44.dp)
        }
    }
}

// Per-plugin translation (TRANSLATION_PLUGIN_* maps):
// each installed plugin can switch translation on, own a language pair and
// provider, translate only chapters (STANDARD) or also title + description
// (FULL), carry its own LLM prompt and hide translated titles in lists.
// The three levels combine: per-novel || per-plugin || global.
@Composable
fun PluginTranslationScreen(
    contentPadding: PaddingValues,
    provider: FinderDataProvider,
) {
    val s = AppSettings
    var sources by remember { mutableStateOf<List<CatalogSource>?>(null) }
    var editing by remember { mutableStateOf<CatalogSource?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(OverrideFilter.All) }
    var confirmResetAll by remember { mutableStateOf(false) }
    LaunchedEffect(provider) {
        sources = provider.sources().filter { !it.local && !it.broken }
    }
    val hasOverrides = s.pluginTranslation.isNotEmpty()
    val resetLabel = if (hasOverrides) stringResource(R.string.st_tr_overrides_reset) else null

    SettingsPage(contentPadding) {
        item(key = "controls") {
            EiCard(contentPadding = PaddingValues(EiSpace.S)) {
                EiSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.st_tr_override_search_plugin),
                    onClear = { query = "" },
                    modifier = Modifier.fillMaxWidth(),
                    plate = false,
                )
                OverrideFilterChips(filter = filter, onFilterChange = { filter = it })
            }
        }
        item(key = "list") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_plugins),
                description = stringResource(R.string.st_pt_desc),
                actionLabel = resetLabel,
                onAction = if (hasOverrides) {
                    { confirmResetAll = true }
                } else {
                    null
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                val list = sources
                if (list == null) {
                    TranslationListSkeleton()
                } else if (list.isEmpty()) {
                    EiEmptyState(
                        title = stringResource(R.string.st_tr_overrides_empty_plugin),
                        modifier = Modifier.padding(EiSpace.L),
                    )
                } else {
                    val shown = list
                        .filter {
                            val config = s.pluginTranslation[it.id] ?: PluginTranslation()
                            overrideVisible(it.name, config.enabled, query, filter)
                        }
                        .sortedWith(
                            compareByDescending<CatalogSource> {
                                (s.pluginTranslation[it.id] ?: PluginTranslation()).enabled
                            }.thenBy { it.name.lowercase() },
                        )
                    if (shown.isEmpty()) {
                        EiEmptyState(
                            title = stringResource(R.string.st_tr_overrides_no_results_title),
                            description = stringResource(R.string.st_tr_overrides_no_results_desc),
                            actionLabel = stringResource(R.string.st_tr_overrides_clear_filters),
                            onAction = {
                                query = ""
                                filter = OverrideFilter.All
                            },
                            modifier = Modifier.padding(EiSpace.L),
                        )
                    } else {
                        shown.forEachIndexed { index, source ->
                            if (index > 0) EiRowDivider()
                            val config = s.pluginTranslation[source.id] ?: PluginTranslation()
                            SettingsValueRow(
                                title = source.name,
                                subtitle = if (config.enabled) {
                                    overrideSummary(config, alwaysScope = true)
                                } else {
                                    stringResource(R.string.st_pt_off)
                                },
                                value = stringResource(if (config.enabled) R.string.st_on else R.string.st_off),
                                onClick = { editing = source },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmResetAll) {
        EiConfirmDialog(
            title = stringResource(R.string.st_tr_overrides_reset_title),
            message = stringResource(R.string.st_tr_overrides_reset_desc),
            confirmLabel = stringResource(R.string.st_reset),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = {
                s.pluginTranslation.clear()
                confirmResetAll = false
            },
            onDismiss = { confirmResetAll = false },
        )
    }

    editing?.let { source ->
        PluginTranslationSheet(
            pluginId = source.id,
            name = source.name,
            onClose = { editing = null },
        )
    }
}

// Per-novel translation (TRANSLATION_BOOK_ENABLED_MAP /
// TRANSLATION_BOOK_LANG_PAIR): every book in the library can switch translation
// on and own a language pair; an empty side inherits the global value, switching
// the novel off resets it to inheritance. Rows mirror the per-plugin screen.
@Composable
fun NovelTranslationScreen(
    contentPadding: PaddingValues,
    provider: LibraryDataProvider,
) {
    val s = AppSettings
    var books by remember { mutableStateOf<List<LibraryBook>?>(null) }
    var editing by remember { mutableStateOf<LibraryBook?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(OverrideFilter.All) }
    var confirmResetAll by remember { mutableStateOf(false) }
    LaunchedEffect(provider) {
        books = provider.books()
    }
    val hasOverrides = s.novelTranslation.isNotEmpty()
    val resetLabel = if (hasOverrides) stringResource(R.string.st_tr_overrides_reset) else null

    SettingsPage(contentPadding) {
        item(key = "controls") {
            EiCard(contentPadding = PaddingValues(EiSpace.S)) {
                EiSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.st_tr_override_search_novel),
                    onClear = { query = "" },
                    modifier = Modifier.fillMaxWidth(),
                    plate = false,
                )
                OverrideFilterChips(filter = filter, onFilterChange = { filter = it })
            }
        }
        item(key = "list") {
            EiSectionCard(
                title = stringResource(R.string.st_tr_novels),
                description = stringResource(R.string.st_tr_novels_desc),
                actionLabel = resetLabel,
                onAction = if (hasOverrides) {
                    { confirmResetAll = true }
                } else {
                    null
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                val list = books
                if (list == null) {
                    TranslationListSkeleton()
                } else if (list.isEmpty()) {
                    EiEmptyState(
                        title = stringResource(R.string.st_tr_overrides_empty_novel),
                        modifier = Modifier.padding(EiSpace.L),
                    )
                } else {
                    val shown = list
                        .filter { book ->
                            val config = s.novelTranslation[book.bookUrl]
                                ?: s.novelTranslation[book.bookKey]
                                ?: NovelTranslation()
                            overrideVisible(book.title, config.enabled, query, filter)
                        }
                        .sortedWith(
                            compareByDescending<LibraryBook> { book ->
                                (s.novelTranslation[book.bookUrl]
                                    ?: s.novelTranslation[book.bookKey]
                                    ?: NovelTranslation()).enabled
                            }.thenBy { it.title.lowercase() },
                        )
                    if (shown.isEmpty()) {
                        EiEmptyState(
                            title = stringResource(R.string.st_tr_overrides_no_results_title),
                            description = stringResource(R.string.st_tr_overrides_no_results_desc),
                            actionLabel = stringResource(R.string.st_tr_overrides_clear_filters),
                            onAction = {
                                query = ""
                                filter = OverrideFilter.All
                            },
                            modifier = Modifier.padding(EiSpace.L),
                        )
                    } else {
                        shown.forEachIndexed { index, book ->
                            if (index > 0) EiRowDivider()
                            // Key is the book's URL (AppSettings contract); keep
                            // reading the opaque library key as a legacy fallback.
                            val config = s.novelTranslation[book.bookUrl]
                                ?: s.novelTranslation[book.bookKey]
                                ?: NovelTranslation()
                            SettingsValueRow(
                                title = book.title,
                                // Enabled rows preview the effective pair: an
                                // empty side shows the global value it inherits.
                                subtitle = if (config.enabled) {
                                    overrideSummary(config, alwaysScope = false)
                                } else {
                                    stringResource(R.string.st_pt_off)
                                },
                                value = stringResource(if (config.enabled) R.string.st_on else R.string.st_off),
                                onClick = { editing = book },
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmResetAll) {
        EiConfirmDialog(
            title = stringResource(R.string.st_tr_overrides_reset_title),
            message = stringResource(R.string.st_tr_overrides_reset_desc),
            confirmLabel = stringResource(R.string.st_reset),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = {
                s.novelTranslation.clear()
                confirmResetAll = false
            },
            onDismiss = { confirmResetAll = false },
        )
    }

    editing?.let { book ->
        NovelTranslationSheet(
            bookUrl = book.bookUrl,
            legacyKey = book.bookKey,
            name = book.title,
            onClose = { editing = null },
        )
    }
}

private enum class PluginPick { Source, Target }

// Full per-plugin translation editor. The editor
// itself is shared with the per-novel sheet and the book page.
@Composable
fun PluginTranslationSheet(pluginId: String, name: String, onClose: () -> Unit) {
    val s = AppSettings
    val existing = s.pluginTranslation[pluginId]
    var config by rememberSaveable(pluginId, stateSaver = TranslationConfigSaver) {
        mutableStateOf(existing ?: TranslationConfig())
    }
    var editingProviderKey by rememberSaveable(pluginId) { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable(pluginId) { mutableStateOf(false) }
    var pendingDiscard by rememberSaveable(pluginId) { mutableStateOf(false) }
    val dirty = config != (existing ?: TranslationConfig())
    LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }
    val providerToEditKey = editingProviderKey
    if (providerToEditKey != null) {
        TranslationProviderPage(
            providerKey = providerToEditKey,
            onBack = { editingProviderKey = null },
        )
        return
    }

    AppBottomSheet(
        title = name,
        description = stringResource(R.string.st_pt_sheet_desc),
        onClose = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true else onClose()
        },
        onDismissAttempt = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true
            decision.blocked
        },
        doneLabel = stringResource(R.string.st_save),
        // A resolved pair is required and source must differ from target; the
        // helper under the pair says which side is missing or why it clashes.
        // A clean sheet must not write an override either.
        doneEnabled = overrideTranslationSaveEnabled(existing, config),
        onDone = {
            s.pluginTranslation[pluginId] = config
            onClose()
        },
        headerAction = {
            SheetHeaderAction(
                label = stringResource(R.string.st_reset),
                enabled = existing != null,
                onClick = { confirmReset = true },
            )
        },
        stickyHeader = when {
            confirmReset -> {
                {
                    ResetOverrideInline(
                        onCancel = { confirmReset = false },
                        onConfirm = {
                            s.pluginTranslation.remove(pluginId)
                            onClose()
                        },
                    )
                }
            }
            dirty && pendingDiscard -> {
                {
                    DiscardChangesInline(
                        descriptionRes = R.string.st_tr_override_discard_desc,
                        onDiscard = onClose,
                        onKeepEditing = { pendingDiscard = false },
                    )
                }
            }
            else -> null
        },
    ) {
        TranslationConfigContent(
            config = config,
            afterPair = {
                SheetSection(
                    title = stringResource(R.string.st_manga_title),
                    initiallyExpanded = false,
                ) {
                    MangaTranslationSection(showPerformance = true)
                }
            },
            onEditProvider = { editingProviderKey = it.key },
        ) { config = it }
    }
}

// Full per-novel translation sheet: the same editor
// as the per-plugin sheet, saved into the per-novel map under the book URL.
// `legacyKey` is the opaque library key older builds stored; it is migrated
// to the URL key on save.
@Composable
private fun NovelTranslationSheet(
    bookUrl: String,
    legacyKey: String,
    name: String,
    onClose: () -> Unit,
) {
    val s = AppSettings
    val existing = s.novelTranslation[bookUrl]
        ?: s.novelTranslation[dev.eireader.data.library.bookKeyUrl(bookUrl)]
        ?: (if (legacyKey != bookUrl) s.novelTranslation[legacyKey] else null)
    var config by rememberSaveable(bookUrl, legacyKey, stateSaver = TranslationConfigSaver) {
        mutableStateOf(existing ?: TranslationConfig())
    }
    var editingProviderKey by rememberSaveable(bookUrl, legacyKey) { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable(bookUrl, legacyKey) { mutableStateOf(false) }
    var pendingDiscard by rememberSaveable(bookUrl, legacyKey) { mutableStateOf(false) }
    val dirty = config != (existing ?: TranslationConfig())
    LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }
    val providerToEditKey = editingProviderKey
    if (providerToEditKey != null) {
        TranslationProviderPage(
            providerKey = providerToEditKey,
            onBack = { editingProviderKey = null },
        )
        return
    }

    AppBottomSheet(
        title = name,
        description = stringResource(R.string.st_tr_novel_sheet_desc),
        onClose = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true else onClose()
        },
        onDismissAttempt = {
            val decision = promptDismissDecision(dirty)
            if (decision.showDiscard) pendingDiscard = true
            decision.blocked
        },
        doneLabel = stringResource(R.string.st_save),
        doneEnabled = overrideTranslationSaveEnabled(existing, config),
        onDone = {
            s.novelTranslation[bookUrl] = config
            if (legacyKey != bookUrl) s.novelTranslation.remove(legacyKey)
            onClose()
        },
        headerAction = {
            SheetHeaderAction(
                label = stringResource(R.string.st_reset),
                enabled = existing != null,
                onClick = { confirmReset = true },
            )
        },
        stickyHeader = when {
            confirmReset -> {
                {
                    ResetOverrideInline(
                        onCancel = { confirmReset = false },
                        onConfirm = {
                            s.novelTranslation.remove(bookUrl)
                            s.novelTranslation.remove(dev.eireader.data.library.bookKeyUrl(bookUrl))
                            if (legacyKey != bookUrl) s.novelTranslation.remove(legacyKey)
                            onClose()
                        },
                    )
                }
            }
            dirty && pendingDiscard -> {
                {
                    DiscardChangesInline(
                        descriptionRes = R.string.st_tr_override_discard_desc,
                        onDiscard = onClose,
                        onKeepEditing = { pendingDiscard = false },
                    )
                }
            }
            else -> null
        },
    ) {
        TranslationConfigContent(
            config = config,
            onEditProvider = { editingProviderKey = it.key },
        ) { config = it }
    }
}

@Composable
internal fun ResetOverrideInline(onCancel: () -> Unit, onConfirm: () -> Unit) {
    val extra = LocalEiExtraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
    ) {
        Text(
            text = stringResource(R.string.st_tr_override_reset_item_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.st_tr_override_reset_item_desc),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
            EiButton(style = EiButtonStyle.Text, onClick = onCancel) {
                Text(text = stringResource(R.string.st_cancel))
            }
            EiButton(style = EiButtonStyle.Destructive, onClick = onConfirm) {
                Text(text = stringResource(R.string.st_reset))
            }
        }
    }
}

// Source → target pair controls shared by the per-plugin and per-novel
// editors: the two buttons, the same-pair error, the "not resolved yet"
// helper and the swap. Everything works on the effective pair - an inherited
// side resolves to the global value and names it in the button ("Global —
// English") - so the labels, the guard and the swap always describe the pair
// that would actually be used. Picking stacks the language picker on top of
// the current sheet.
@Composable
internal fun TranslationPairControls(
    source: String,
    target: String,
    onPairChange: (source: String, target: String) -> Unit,
    // Global level: there is nothing to inherit, so a blank side reads "Not
    // set" instead of naming the effective global value.
    isGlobal: Boolean = false,
    // Section header override; the per-novel / per-plugin editors keep the
    // shared "Language pair" wording.
    sectionTitle: String? = null,
    // Manga can only read scripts it has an OCR model for; the source picker honours that.
    sourceFilter: Set<String>? = null,
    // Per-book sheets can sample the book's text: the caller fills `source`
    // from the guess. Null hides the action (global/plugin levels have no book).
    onDetectSource: (() -> Unit)? = null,
    detectingSource: Boolean = false,
) {
    val s = AppSettings
    val extra = LocalEiExtraColors.current
    var pick by remember { mutableStateOf<PluginPick?>(null) }
    val effectiveSource = if (isGlobal) source else source.ifBlank { s.globalSource }
    val effectiveTarget = if (isGlobal) target else target.ifBlank { s.globalTarget }
    val pairResolved = effectiveSource.isNotBlank() && effectiveTarget.isNotBlank()
    val samePair = pairResolved && effectiveSource == effectiveTarget
    val effectiveSourceLabel = if (effectiveSource.isBlank()) {
        stringResource(R.string.st_tr_not_set)
    } else {
        uiLanguageName(effectiveSource)
    }
    val effectiveTargetLabel = if (effectiveTarget.isBlank()) {
        stringResource(R.string.st_tr_not_set)
    } else {
        uiLanguageName(effectiveTarget)
    }

    SheetSection(title = sectionTitle ?: stringResource(R.string.st_pt_pair), initiallyExpanded = true) {
        // One card with two equal halves: the caption lives inside its own
        // half, so the two language windows always line up.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            modifier = Modifier.fillMaxWidth(),
        ) {
            PairButton(
                caption = stringResource(R.string.st_tr_source),
                // An inherited side names the effective global value
                // outright instead of an abstract "from global"; the
                // global level itself just says "Not set".
                label = when {
                    source.isNotBlank() -> uiLanguageName(source)
                    isGlobal -> stringResource(R.string.st_tr_not_set)
                    else -> stringResource(R.string.st_pt_inherit_fmt, effectiveSourceLabel)
                },
                onClick = { pick = PluginPick.Source },
                modifier = Modifier.weight(1f),
            )
            EiIconButton(
                icon = Icons.Filled.SwapHoriz,
                contentDescription = stringResource(R.string.st_pt_swap),
                enabled = pairResolved,
                tint = extra.accent,
                onClick = {
                    // Swap works on the effective pair: an inherited side is
                    // pinned to the swapped value so a half-blank pair never
                    // turns into a blank pair.
                    if (pairResolved) {
                        onPairChange(effectiveTarget, effectiveSource)
                        s.recordTranslationPair(effectiveTarget, effectiveSource)
                    }
                },
            )
            PairButton(
                caption = stringResource(R.string.st_tr_target),
                label = when {
                    target.isNotBlank() -> uiLanguageName(target)
                    isGlobal -> stringResource(R.string.st_tr_not_set)
                    else -> stringResource(R.string.st_pt_inherit_fmt, effectiveTargetLabel)
                },
                onClick = { pick = PluginPick.Target },
                modifier = Modifier.weight(1f),
            )
        }
        if (samePair) {
            Text(
                text = stringResource(R.string.st_pt_pair_same),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (!pairResolved && !isGlobal) {
            // Effective pair, recomputed on every pick: once both sides
            // resolve the helper disappears instead of showing stale globals.
            Text(
                text = stringResource(
                    R.string.st_pt_global_pair_fmt,
                    effectiveSourceLabel,
                    effectiveTargetLabel,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(top = EiSpace.S),
            )
        }
        if (onDetectSource != null) {
            EiButton(style = EiButtonStyle.Secondary, onClick = onDetectSource, enabled = !detectingSource) {
                Text(
                    text = stringResource(
                        if (detectingSource) R.string.st_tr_detecting else R.string.st_tr_detect_source,
                    ),
                )
            }
        }
    }

    pick?.let { which ->
        val pickingTarget = which == PluginPick.Target
        LanguagePickerSheet(
            title = stringResource(if (pickingTarget) R.string.st_tr_target else R.string.st_tr_source),
            allowed = if (pickingTarget) null else sourceFilter,
            // The list tints the language in effect for this side - explicit
            // or inherited from the global one - so an inherited side still
            // shows where it currently points.
            selected = if (pickingTarget) effectiveTarget else effectiveSource,
            // Tapping an explicit selection clears it back to global; tapping
            // the inherited value pins it as the explicit language. The global
            // level has nothing to inherit from, so there a tap only re-picks.
            onPick = { code ->
                val explicit = if (pickingTarget) target else source
                val next = if (!isGlobal && code == explicit) "" else code
                val nextSource = if (pickingTarget) source else next
                val nextTarget = if (pickingTarget) next else target
                onPairChange(nextSource, nextTarget)
                // A completed pair joins the recents (newest first).
                s.recordTranslationPair(nextSource, nextTarget)
                pick = null
            },
            // A recent pair applies both languages at once and joins the
            // recents again, so the newest pair stays first.
            onApplyPair = { pair ->
                onPairChange(pair.source, pair.target)
                s.recordTranslationPair(pair.source, pair.target)
                pick = null
            },
            onClose = { pick = null },
        )
    }
}

// One half of the source → target pair. Both halves share the same box and
// text style: an inherited side is named by its label ("Global — English"),
// not by a different border, so the two windows always read as one control.
@Composable
private fun PairButton(
    caption: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EiPairButton(
        caption = caption,
        label = label,
        onClick = onClick,
        modifier = modifier,
    )
}

// Language picker of the per-plugin and per-novel pairs: search, recent pairs
// (apply both languages or delete), favorite languages (star) and the full
// list. Uses the same AppBottomSheet shell and Close pattern as every other
// sheet, so it stacks over the editor and returns to it. The row tinted +
// accent-labelled is the language currently in effect for the picked side
// (explicit or inherited); tapping the explicit one clears it back to the
// global value. The plain language list still changes only the picked side.
@Composable
private fun LanguagePickerSheet(
    title: String,
    selected: String,
    // Null = every language the translator offers; a set narrows the list (manga sources).
    allowed: Set<String>? = null,
    onPick: (String) -> Unit,
    onApplyPair: (TranslationPair) -> Unit,
    onClose: () -> Unit,
) {
    val s = AppSettings
    val extra = LocalEiExtraColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val matches = { code: String ->
        q.isEmpty() || uiLanguageName(code).contains(q, ignoreCase = true) ||
            code.contains(q, ignoreCase = true)
    }
    val languages = SettingsLanguages.translation
        .filter { allowed == null || it in allowed }
        .filter(matches)
    val favorites = s.translationFavorites.toList()
    val favoriteLanguages = languages.filter { it in favorites }
    // Recents are global; a filtered picker (manga) keeps only pairs whose source it can read.
    val recentPairs = s.translationRecentPairs.toList()
        .filter { allowed == null || it.source in allowed }

    AppBottomSheet(
        title = title,
        description = "",
        onClose = onClose,
        contentScrollable = false,
    ) {
        EiSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.st_pt_lang_search),
            onClear = { query = "" },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(EiSpace.S))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            item(key = "recents_header") {
                EiPickerHeader(
                    stringResource(R.string.st_pt_recents),
                    modifier = Modifier.padding(top = EiSpace.S, bottom = EiSpace.Xxs),
                )
            }
            if (recentPairs.isEmpty()) {
                item(key = "recents_empty") {
                    Text(
                        text = stringResource(R.string.st_pt_recents_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        modifier = Modifier.padding(vertical = EiSpace.Xs),
                    )
                }
            }
            items(
                count = recentPairs.size,
                key = { index ->
                    "recent_${index}_${recentPairs[index].source}_${recentPairs[index].target}"
                },
            ) { index ->
                val pair = recentPairs[index]
                RecentPairRow(
                    from = uiLanguageName(pair.source),
                    to = uiLanguageName(pair.target),
                    onApply = { onApplyPair(pair) },
                    onRemove = { s.removeTranslationPair(pair) },
                )
                Spacer(Modifier.height(EiSpace.Xs))
            }
            item(key = "recents_divider") {
                Column(Modifier.padding(vertical = EiSpace.Xs)) { EiRowDivider() }
            }
            if (favoriteLanguages.isNotEmpty()) {
                item(key = "favorites_header") {
                    EiPickerHeader(
                        stringResource(R.string.st_pt_favorites),
                        modifier = Modifier.padding(top = EiSpace.S, bottom = EiSpace.Xxs),
                    )
                }
                items(
                    count = favoriteLanguages.size,
                    key = { index -> "fav_${favoriteLanguages[index]}" },
                ) { index ->
                    val code = favoriteLanguages[index]
                    LanguageRow(
                        code = code,
                        selected = code == selected,
                        favorite = true,
                        onClick = { onPick(code) },
                        onToggleFavorite = { s.toggleTranslationFavorite(code) },
                    )
                }
                item(key = "favorites_divider") {
                    Column(Modifier.padding(vertical = EiSpace.Xs)) { EiRowDivider() }
                }
            }
            item(key = "all_header") {
                EiPickerHeader(
                    stringResource(R.string.st_pt_all_languages),
                    modifier = Modifier.padding(top = EiSpace.S, bottom = EiSpace.Xxs),
                )
            }
            val others = languages.filter { it !in favorites }
            items(
                count = others.size,
                key = { index -> "lang_${others[index]}" },
            ) { index ->
                val code = others[index]
                LanguageRow(
                    code = code,
                    selected = code == selected,
                    favorite = false,
                    onClick = { onPick(code) },
                    onToggleFavorite = { s.toggleTranslationFavorite(code) },
                )
            }
            if (languages.isEmpty()) {
                item(key = "no_results") {
                    Text(
                        text = stringResource(R.string.st_pt_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.muted,
                        modifier = Modifier.padding(vertical = EiSpace.M),
                    )
                }
            }
        }
    }
}

// A recent pair is a tonal card that applies the pair on tap; the delete plate
// removes it. One apply affordance only (the whole card), so TalkBack hears
// "Apply: from → to" once and delete as its own button.
@Composable
private fun RecentPairRow(
    from: String,
    to: String,
    onApply: () -> Unit,
    onRemove: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val pairLabel = stringResource(R.string.st_pt_pair_fmt, from, to)
    val applyDescription = stringResource(R.string.st_pt_pair_apply_cd, pairLabel)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EiSize.Row)
            .clip(RoundedCornerShape(EiRadius.Chip))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                role = Role.Button,
                onClickLabel = applyDescription,
                onClick = onApply,
            )
            .padding(start = EiSpace.M, end = EiSpace.Xs),
    ) {
        Icon(
            imageVector = Icons.Filled.SwapHoriz,
            contentDescription = null,
            tint = extra.accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(EiSpace.S))
        Text(
            text = pairLabel,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        EiIconButton(
            icon = Icons.Outlined.Delete,
            contentDescription = stringResource(R.string.st_delete),
            onClick = onRemove,
            style = EiIconButtonStyle.Plate,
            tint = MaterialTheme.colorScheme.error,
            iconSize = EiSize.IconSlot,
        )
    }
}

@Composable
private fun LanguageRow(
    code: String,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    EiPickerRow(
        title = stringResource(R.string.st_pt_language_code_fmt, uiLanguageName(code), code),
        selected = selected,
        onClick = onClick,
        trailing = {
            EiIconButton(
                icon = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = stringResource(
                    if (favorite) R.string.st_pt_fav_remove else R.string.st_pt_fav_add,
                ),
                onClick = onToggleFavorite,
                style = EiIconButtonStyle.Plate,
                tint = if (favorite) extra.accent else extra.muted,
            )
        },
    )
}
