package dev.eireader.app.features.translation.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.translation.data.GlossaryBulkAction
import dev.eireader.app.features.translation.data.GlossaryCheckResult
import dev.eireader.app.features.translation.data.GlossaryFilter
import dev.eireader.app.features.translation.data.GlossaryRuleOutcome
import dev.eireader.app.features.translation.data.applyGlossaryBulk
import dev.eireader.app.features.translation.data.ensureDefaultGlossary
import dev.eireader.app.features.translation.data.exportGlossary
import dev.eireader.app.features.translation.data.glossaryRuleForTerm
import dev.eireader.app.features.translation.data.glossarySourceConflict
import dev.eireader.app.features.translation.data.glossaryStorageKey
import dev.eireader.app.features.translation.data.glossaryTermVisible
import dev.eireader.app.features.translation.data.importGlossary
import dev.eireader.app.features.translation.data.isBookGlossaryEnabled
import dev.eireader.app.features.translation.data.normalizeHarvestedGlossary
import dev.eireader.app.features.translation.data.readGlossaryText
import dev.eireader.app.features.translation.data.setBookGlossaryEnabled
import dev.eireader.app.features.translation.data.updateBookGlossary
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCheckbox
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiConfirmDialog
import dev.eireader.uikit.EiDialog
import dev.eireader.uikit.EiDropdownMenu
import dev.eireader.uikit.EiDropdownMenuItem
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiFloatingActionButton
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiPlateHeader
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsSwitchRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Shell route for the per-book glossary editor. It lives outside the Settings
// tree because the screen ships its own flat header; arguments are encoded.
object GlossaryEditorRoute {
    const val Pattern = "glossary?novel={novel}&title={title}&source={source}"

    fun build(novel: String, title: String, source: String?): String =
        "glossary?novel=${Uri.encode(novel)}" +
            "&title=${Uri.encode(title)}" +
            "&source=${Uri.encode(source.orEmpty())}"
}

@Composable
fun GlossaryEditorScreen(
    bookUrl: String,
    bookTitle: String,
    sourceLanguage: String?,
    onBack: () -> Unit,
) {
    val storageKey = glossaryStorageKey(bookUrl)
    LaunchedEffect(bookUrl, sourceLanguage) {
        ensureDefaultGlossary(bookUrl, sourceLanguage)
        normalizeHarvestedGlossary(bookUrl, sourceLanguage)
    }
    val terms by remember(bookUrl, storageKey) {
        derivedStateOf { AppSettings.novelGlossaries[storageKey].orEmpty() }
    }
    var showAddDialog by remember { mutableStateOf(false) }
    // Rows are addressed by position, not by value: two identical terms are
    // legal (one harvested, one typed), and indexOf() would always hit the
    // first one, so editing the second silently rewrote the first.
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var deletingIndex by remember { mutableStateOf<Int?>(null) }
    var pendingBulkDelete by remember { mutableStateOf<GlossaryBulkAction?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(GlossaryFilter.All) }
    var compliance by remember(bookUrl) { mutableStateOf<GlossaryCheckResult?>(null) }
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as? EiApp }
    val resources = LocalResources.current
    val coroutines = rememberCoroutineScope()

    val trimmedQuery = query.trim()
    val shown = remember(terms, trimmedQuery, filter) {
        terms.withIndex().filter { (_, term) -> glossaryTermVisible(term, trimmedQuery, filter) }
    }
    val filterActive = trimmedQuery.isNotEmpty() || filter != GlossaryFilter.All
    val disabledCount = terms.count { !it.enabled }
    val hasEnabled = terms.any { it.enabled }
    val hasDisabled = disabledCount > 0

    LaunchedEffect(bookUrl, terms) {
        compliance = try {
            app?.glossaryCheck(bookUrl)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun updateTermAt(index: Int, transform: (GlossaryTerm) -> GlossaryTerm) =
        updateBookGlossary(bookUrl, sourceLanguage) { current ->
            val term = current.getOrNull(index) ?: return@updateBookGlossary current
            current.toMutableList().apply { set(index, transform(term)) }
        }

    fun removeTermAt(index: Int) =
        updateBookGlossary(bookUrl, sourceLanguage) { current ->
            if (index !in current.indices) current else current.toMutableList().apply { removeAt(index) }
        }

    fun applyBulk(action: GlossaryBulkAction) =
        updateBookGlossary(bookUrl, sourceLanguage) { applyGlossaryBulk(it, action) }

    // Cross-link to Term replacement: one literal whole-word rule per term,
    // updated in place when the same pattern already exists in this book.
    fun createRule(term: GlossaryTerm) {
        val result = glossaryRuleForTerm(
            rules = AppSettings.novelRegexRules[bookUrl].orEmpty(),
            term = term,
            newId = AppSettings::newRuleId,
            applyTo = AppSettings.regexApplyTo(bookUrl),
        )
        if (result.outcome != GlossaryRuleOutcome.Unchanged) {
            AppSettings.replaceNovelRules(bookUrl, result.rules)
        }
        toast(
            resources.getString(
                when (result.outcome) {
                    GlossaryRuleOutcome.Added -> R.string.glossary_rule_added
                    GlossaryRuleOutcome.Updated -> R.string.glossary_rule_updated
                    GlossaryRuleOutcome.Unchanged -> R.string.glossary_rule_unchanged
                },
            ),
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Read the store, not this composition: the list may not be persisted yet.
        val exportTerms = AppSettings.novelGlossaries[storageKey].orEmpty()
        coroutines.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(exportGlossary(exportTerms).toByteArray())
                    } ?: error("No output stream")
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
            }
            toast(
                resources.getString(
                    if (ok) R.string.glossary_exported else R.string.glossary_export_failed,
                ),
            )
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val existingSources = AppSettings.novelGlossaries[storageKey]
            .orEmpty()
            .mapTo(HashSet()) { it.source.trim().lowercase() }
        coroutines.launch {
            val imported = withContext(Dispatchers.IO) {
                try {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.use(::readGlossaryText)
                        ?: error("No input stream")
                    importGlossary(text, existingSources)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
            }
            imported.fold(
                onSuccess = { result ->
                    // Additive merge; existing terms win, so importing twice is safe.
                    updateBookGlossary(bookUrl, sourceLanguage) { it + result.added }
                    if (filterActive) {
                        query = ""
                        filter = GlossaryFilter.All
                    }
                    toast(
                        resources.getString(
                            R.string.glossary_imported_fmt,
                            result.added.size,
                            result.duplicates + result.invalid,
                        ),
                    )
                },
                onFailure = { toast(resources.getString(R.string.glossary_import_failed)) },
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            EiPlateHeader(
                title = stringResource(R.string.glossary_title),
                subtitle = bookTitle,
                navigation = {
                    EiIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.header_back),
                        onClick = onBack,
                    )
                },
                actions = {
                    EiIconButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.glossary_more),
                        onClick = { menuOpen = true },
                    )
                    EiDropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_export)) },
                            onClick = {
                                menuOpen = false
                                exportLauncher.launch("glossary.json")
                            },
                        )
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_import)) },
                            onClick = {
                                menuOpen = false
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                        )
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_enable_all)) },
                            enabled = hasDisabled,
                            onClick = {
                                menuOpen = false
                                applyBulk(GlossaryBulkAction.EnableAll)
                            },
                        )
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_disable_all)) },
                            enabled = hasEnabled,
                            onClick = {
                                menuOpen = false
                                applyBulk(GlossaryBulkAction.DisableAll)
                            },
                        )
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_delete_disabled)) },
                            enabled = hasDisabled,
                            onClick = {
                                menuOpen = false
                                pendingBulkDelete = GlossaryBulkAction.DeleteDisabled
                            },
                        )
                        EiDropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_delete_all)) },
                            enabled = terms.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                pendingBulkDelete = GlossaryBulkAction.DeleteAll
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            EiFloatingActionButton(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.glossary_add),
                onClick = { showAddDialog = true },
            )
        },
    ) { padding ->
        val extra = LocalEiExtraColors.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!AppSettings.glossaryEnabled) {
                // Terms stay editable, but nothing is applied while the master
                // switch is off. Say so instead of a silently inert list.
                EiCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EiSize.ScreenPad)
                        .padding(top = EiSpace.Xs),
                ) {
                    Text(
                        text = stringResource(R.string.glossary_master_off_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.glossary_master_off_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                }
            }
            val bookEnabled = isBookGlossaryEnabled(bookUrl)
            EiCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSize.ScreenPad)
                    .padding(top = EiSpace.Xs),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.glossary_book_switch),
                    subtitle = stringResource(R.string.glossary_book_switch_desc),
                    checked = bookEnabled,
                    onChange = { on ->
                        setBookGlossaryEnabled(bookUrl, on)
                        // Enabling seeds the defaults again if this book never
                        // had its own list; stored terms come back untouched.
                        if (on) ensureDefaultGlossary(bookUrl, sourceLanguage)
                    },
                )
            }
            compliance?.takeIf { it.translatedChapters > 0 && it.stale.isNotEmpty() }?.let { result ->
                EiCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EiSize.ScreenPad)
                        .padding(top = EiSpace.Xs),
                ) {
                    Text(
                        text = stringResource(R.string.glossary_stale_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.glossary_stale_message_fmt,
                            result.stale.size,
                            result.translatedChapters,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        modifier = Modifier.padding(top = EiSpace.Xxs),
                    )
                    Text(
                        text = stringResource(R.string.glossary_stale_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        modifier = Modifier.padding(top = EiSpace.Xxs),
                    )
                }
            }
            if (terms.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = EiSize.ScreenPad)
                        .padding(top = EiSpace.S),
                    verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                ) {
                    EiSearchBar(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.glossary_search),
                        onClear = { query = "" },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EiChipFlow(modifier = Modifier.fillMaxWidth()) {
                        GlossaryFilter.entries.forEach { option ->
                            EiFilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = stringResource(
                                    when (option) {
                                        GlossaryFilter.All -> R.string.glossary_filter_all
                                        GlossaryFilter.Enabled -> R.string.glossary_filter_enabled
                                        GlossaryFilter.Disabled -> R.string.glossary_filter_disabled
                                        GlossaryFilter.Auto -> R.string.glossary_filter_auto
                                    },
                                ),
                            )
                        }
                    }
                    Text(
                        text = if (filterActive) {
                            stringResource(R.string.glossary_count_fmt, terms.size, shown.size)
                        } else {
                            stringResource(R.string.glossary_terms_count_fmt, terms.size)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = extra.muted,
                    )
                }
            }
            when {
                terms.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(EiSpace.Xl),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        EiEmptyState(
                            title = stringResource(R.string.glossary_empty),
                            description = stringResource(R.string.glossary_empty_hint),
                            actionLabel = stringResource(R.string.glossary_add),
                            onAction = { showAddDialog = true },
                        )
                    }
                }
                shown.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSize.ScreenPad, vertical = EiSpace.S),
                    ) {
                        EiEmptyState(
                            title = stringResource(R.string.glossary_no_match_title),
                            description = stringResource(R.string.glossary_no_match_desc),
                            actionLabel = stringResource(R.string.glossary_clear_filters),
                            onAction = {
                                query = ""
                                filter = GlossaryFilter.All
                            },
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = EiSpace.Xs,
                            bottom = EiSize.Touch + EiSpace.Xl,
                        ),
                    ) {
                        items(shown, key = { it.index }) { (index, term) ->
                            GlossaryTermItem(
                                term = term,
                                onEdit = { editingIndex = index },
                                onDelete = { deletingIndex = index },
                                onToggle = {
                                    updateTermAt(index) { it.copy(enabled = !it.enabled) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        GlossaryTermDialog(
            term = null,
            terms = terms,
            editingIndex = null,
            onDismiss = { showAddDialog = false },
            onSave = { source, target, note ->
                updateBookGlossary(bookUrl, sourceLanguage) { current ->
                    current + GlossaryTerm(source, target, note, enabled = true)
                }
                query = ""
                filter = GlossaryFilter.All
                showAddDialog = false
            },
        )
    }

    editingIndex?.let { index ->
        terms.getOrNull(index)?.let { term ->
            GlossaryTermDialog(
                term = term,
                terms = terms,
                editingIndex = index,
                onDismiss = { editingIndex = null },
                onSave = { source, target, note ->
                    updateTermAt(index) { GlossaryTerm(source, target, note, it.enabled) }
                    editingIndex = null
                },
                onCreateRule = { source, target, note ->
                    val edited = GlossaryTerm(source, target, note, term.enabled)
                    updateTermAt(index) { edited }
                    editingIndex = null
                    createRule(edited)
                },
            )
        }
    }

    deletingIndex?.let { index ->
        EiConfirmDialog(
            title = stringResource(R.string.glossary_delete_title),
            message = stringResource(R.string.glossary_delete_message),
            confirmLabel = stringResource(R.string.st_delete),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = {
                removeTermAt(index)
                deletingIndex = null
            },
            onDismiss = { deletingIndex = null },
        )
    }

    pendingBulkDelete?.let { action ->
        val deletingDisabled = action == GlossaryBulkAction.DeleteDisabled
        EiConfirmDialog(
            title = stringResource(
                if (deletingDisabled) R.string.glossary_delete_disabled_title
                else R.string.glossary_delete_all_title,
            ),
            message = stringResource(
                if (deletingDisabled) R.string.glossary_delete_disabled_message_fmt
                else R.string.glossary_delete_all_message_fmt,
                if (deletingDisabled) disabledCount else terms.size,
            ),
            confirmLabel = stringResource(R.string.st_delete),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = {
                applyBulk(action)
                pendingBulkDelete = null
            },
            onDismiss = { pendingBulkDelete = null },
        )
    }
}

@Composable
private fun GlossaryTermItem(
    term: GlossaryTerm,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.st_edit),
                onClick = onEdit,
            )
            .defaultMinSize(minHeight = EiSize.Row)
            .padding(start = EiSpace.L, end = EiSpace.Xs, top = EiSpace.S, bottom = EiSpace.S),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // One annotated string instead of three side-by-side Texts: at
            // large text the pair wraps like a sentence instead of clipping.
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Medium,
                            color = if (term.enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                extra.muted
                            },
                        ),
                    ) { append(term.source) }
                    withStyle(SpanStyle(color = extra.muted)) { append(" \u2192 ") }
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Medium,
                            color = if (term.enabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                extra.muted
                            },
                        ),
                    ) { append(term.target) }
                },
            )
            if (term.note.isNotBlank()) {
                Text(
                    text = term.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            }
        }
        EiCheckbox(checked = term.enabled, onCheckedChange = { onToggle() })
        EiIconButton(
            icon = Icons.Default.Delete,
            contentDescription = stringResource(R.string.st_delete),
            onClick = onDelete,
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun GlossaryTermDialog(
    term: GlossaryTerm?,
    terms: List<GlossaryTerm>,
    editingIndex: Int?,
    onDismiss: () -> Unit,
    onSave: (source: String, target: String, note: String) -> Unit,
    onCreateRule: ((source: String, target: String, note: String) -> Unit)? = null,
) {
    var source by remember { mutableStateOf(term?.source.orEmpty()) }
    var target by remember { mutableStateOf(term?.target.orEmpty()) }
    var note by remember { mutableStateOf(term?.note.orEmpty()) }
    val duplicate = glossarySourceConflict(terms, source, editingIndex)
    val valid = source.trim().isNotBlank() && target.trim().isNotBlank() && !duplicate

    EiDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (term == null) R.string.glossary_add_title
                    else R.string.glossary_edit_title,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.M)) {
                EiTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = stringResource(R.string.glossary_source),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = duplicate,
                    supportingText = if (duplicate) {
                        stringResource(R.string.glossary_duplicate_source)
                    } else {
                        null
                    },
                )
                EiTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = stringResource(R.string.glossary_target),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                EiTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = stringResource(R.string.glossary_note),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 3,
                )
                if (onCreateRule != null) {
                    EiButton(
                        onClick = { onCreateRule(source.trim(), target.trim(), note.trim()) },
                        style = EiButtonStyle.Text,
                        enabled = valid,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.glossary_create_rule))
                    }
                }
            }
        },
        confirmButton = {
            EiButton(
                onClick = { onSave(source.trim(), target.trim(), note.trim()) },
                style = EiButtonStyle.Text,
                enabled = valid,
                leadingIcon = Icons.Default.Check,
            ) {
                Text(stringResource(R.string.st_save))
            }
        },
        dismissButton = {
            EiButton(
                onClick = onDismiss,
                style = EiButtonStyle.Text,
                leadingIcon = Icons.Default.Close,
            ) {
                Text(stringResource(R.string.st_cancel))
            }
        },
    )
}
