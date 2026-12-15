package dev.mirutime.app.features.translation.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.GlossaryTerm
import dev.mirutime.app.features.translation.data.ensureDefaultGlossary
import dev.mirutime.app.features.translation.data.glossaryStorageKey
import dev.mirutime.app.features.translation.data.normalizeHarvestedGlossary
import dev.mirutime.app.features.translation.data.updateBookGlossary

@OptIn(ExperimentalMaterial3Api::class)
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
    var editingTerm by remember { mutableStateOf<GlossaryTerm?>(null) }
    var deletingTerm by remember { mutableStateOf<GlossaryTerm?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.glossary_title))
                        if (bookTitle.isNotBlank()) {
                            Text(
                                text = bookTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (!AppSettings.glossaryEnabled) {
                // Terms stay editable, but nothing is applied while the master
                // switch is off. Say so instead of a silently inert list.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.glossary_master_off_title)) },
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.glossary_master_off_hint),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.glossary_auto_enable_title)) },
                supportingContent = {
                    Text(
                        text = stringResource(R.string.glossary_auto_enable_summary),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = AppSettings.autoEnableGlossaryTerms,
                        onCheckedChange = { AppSettings.autoEnableGlossaryTerms = it },
                    )
                },
            )
            if (terms.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = stringResource(R.string.glossary_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.glossary_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(terms.withIndex().toList(), key = { it.index }) { (_, term) ->
                        GlossaryTermItem(
                            term = term,
                            onEdit = { editingTerm = term },
                            onDelete = { deletingTerm = term },
                            onToggle = {
                                updateBookGlossary(bookUrl, sourceLanguage) { current ->
                                    val currentIndex = current.indexOf(term)
                                    if (currentIndex < 0) current else current.toMutableList().apply {
                                        set(currentIndex, term.copy(enabled = !term.enabled))
                                    }
                                }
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

    editingTerm?.let { term ->
        GlossaryTermDialog(
            term = term,
            onDismiss = { editingTerm = null },
            onSave = { source, target, note ->
                updateBookGlossary(bookUrl, sourceLanguage) { current ->
                    val index = current.indexOf(term)
                    if (index < 0) current else current.toMutableList().apply {
                        set(index, GlossaryTerm(source, target, note, term.enabled))
                    }
                }
                editingTerm = null
            },
        )
    }

    deletingTerm?.let { term ->
        AlertDialog(
            onDismissRequest = { deletingTerm = null },
            title = { Text(stringResource(R.string.glossary_delete_title)) },
            text = { Text(stringResource(R.string.glossary_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    updateBookGlossary(bookUrl, sourceLanguage) { current ->
                        val index = current.indexOf(term)
                        if (index < 0) current else current.toMutableList().apply { removeAt(index) }
                    }
                    deletingTerm = null
                }) {
                    Text(stringResource(R.string.st_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTerm = null }) {
                    Text(stringResource(R.string.st_cancel))
                }
            },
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
    ListItem(
        modifier = Modifier.combinedClickable(
            onClick = onEdit,
            onLongClick = onDelete,
        ),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = term.source,
                    fontWeight = FontWeight.Medium,
                    color = if (term.enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = " → ",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = term.target,
                    fontWeight = FontWeight.Medium,
                    color = if (term.enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        supportingContent = if (term.note.isNotBlank()) {
            { Text(term.note, style = MaterialTheme.typography.bodySmall) }
        } else null,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = term.enabled,
                    onCheckedChange = { onToggle() },
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.st_edit))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.st_delete))
                }
            }
        },
    )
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text(stringResource(R.string.glossary_source)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                TextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text(stringResource(R.string.glossary_target)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                TextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.glossary_note)) },
                    modifier = Modifier.fillMaxWidth(),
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
