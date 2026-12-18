package dev.mirutime.app.features.translation.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.uikit.LocalMiruExtraColors
import dev.mirutime.uikit.MiruCard
import dev.mirutime.uikit.MiruConfirmDialog
import dev.mirutime.uikit.MiruPlateHeader
import dev.mirutime.uikit.MiruRowDivider
import dev.mirutime.uikit.MiruSize
import dev.mirutime.uikit.MiruSpace
import dev.mirutime.uikit.MiruTextField
import dev.mirutime.uikit.SettingsSwitchRow
import dev.mirutime.app.features.settings.data.GlossaryTerm
import dev.mirutime.app.features.translation.data.ensureDefaultGlossary
import dev.mirutime.app.features.translation.data.exportGlossary
import dev.mirutime.app.features.translation.data.glossaryStorageKey
import dev.mirutime.app.features.translation.data.importGlossary
import dev.mirutime.app.features.translation.data.isBookGlossaryEnabled
import dev.mirutime.app.features.translation.data.normalizeHarvestedGlossary
import dev.mirutime.app.features.translation.data.readGlossaryText
import dev.mirutime.app.features.translation.data.setBookGlossaryEnabled
import dev.mirutime.app.features.translation.data.updateBookGlossary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutines = rememberCoroutineScope()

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
            MiruPlateHeader(
                title = stringResource(R.string.glossary_title),
                subtitle = bookTitle,
                navigation = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.header_back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.glossary_more),
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_export)) },
                            onClick = {
                                menuOpen = false
                                exportLauncher.launch("glossary.json")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.glossary_import)) },
                            onClick = {
                                menuOpen = false
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.glossary_add))
            }
        },
    ) { padding ->
        val extra = LocalMiruExtraColors.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!AppSettings.glossaryEnabled) {
                // Terms stay editable, but nothing is applied while the master
                // switch is off. Say so instead of a silently inert list.
                MiruCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MiruSize.ScreenPad)
                        .padding(top = MiruSpace.Xs),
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
            MiruCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MiruSize.ScreenPad)
                    .padding(top = MiruSpace.Xs),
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
                MiruRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.glossary_auto_enable_title),
                    subtitle = stringResource(R.string.glossary_auto_enable_summary),
                    checked = AppSettings.autoEnableGlossaryTerms,
                    onChange = { AppSettings.autoEnableGlossaryTerms = it },
                )
            }
            if (terms.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(MiruSpace.Xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.glossary_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = extra.muted,
                    )
                    Spacer(modifier = Modifier.height(MiruSpace.S))
                    Text(
                        text = stringResource(R.string.glossary_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.muted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = MiruSpace.Xs,
                        bottom = MiruSize.Touch + MiruSpace.Xl,
                    ),
                ) {
                    items(terms.withIndex().toList(), key = { it.index }) { (index, term) ->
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

    if (showAddDialog) {
        GlossaryTermDialog(
            term = null,
            onDismiss = { showAddDialog = false },
            onSave = { source, target, note ->
                updateBookGlossary(bookUrl, sourceLanguage) { current ->
                    current + GlossaryTerm(source, target, note, enabled = true)
                }
                showAddDialog = false
            },
        )
    }

    editingIndex?.let { index ->
        terms.getOrNull(index)?.let { term ->
            GlossaryTermDialog(
                term = term,
                onDismiss = { editingIndex = null },
                onSave = { source, target, note ->
                    updateTermAt(index) { GlossaryTerm(source, target, note, it.enabled) }
                    editingIndex = null
                },
            )
        }
    }

    deletingIndex?.let { index ->
        MiruConfirmDialog(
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlossaryTermItem(
    term: GlossaryTerm,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: () -> Unit,
) {
    val extra = LocalMiruExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onEdit,
                onLongClick = onDelete,
            )
            .defaultMinSize(minHeight = MiruSize.Row)
            .padding(start = MiruSpace.L, end = MiruSpace.Xs, top = MiruSpace.S, bottom = MiruSpace.S),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiruSpace.S),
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
        Checkbox(
            checked = term.enabled,
            onCheckedChange = { onToggle() },
        )
        IconButton(onClick = onEdit) {
            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.st_edit))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.st_delete))
        }
    }
}

@Composable
private fun GlossaryTermDialog(
    term: GlossaryTerm?,
    onDismiss: () -> Unit,
    onSave: (source: String, target: String, note: String) -> Unit,
) {
    var source by remember { mutableStateOf(term?.source.orEmpty()) }
    var target by remember { mutableStateOf(term?.target.orEmpty()) }
    var note by remember { mutableStateOf(term?.note.orEmpty()) }

    AlertDialog(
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
            Column(verticalArrangement = Arrangement.spacedBy(MiruSpace.M)) {
                MiruTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = stringResource(R.string.glossary_source),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                MiruTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = stringResource(R.string.glossary_target),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                MiruTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = stringResource(R.string.glossary_note),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(source.trim(), target.trim(), note.trim()) },
                enabled = source.trim().isNotBlank() && target.trim().isNotBlank(),
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.st_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.st_cancel))
            }
        },
    )
}
