package dev.eireader.app.features.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dev.eireader.app.R
import dev.eireader.app.features.library.data.FolderImportFile
import dev.eireader.app.features.library.data.ImportProgress
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiCheckbox
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors

internal fun filterFolderImportFiles(
    files: List<FolderImportFile>,
    query: String,
): List<FolderImportFile> {
    val needle = query.trim()
    if (needle.isEmpty()) return files
    return files.filter { it.fileName.contains(needle, ignoreCase = true) }
}

// Files already linked to a library row stay out of the selection; everything
// else starts checked so a folder can be added in one tap.
internal fun defaultFolderSelection(files: List<FolderImportFile>): Set<String> =
    files.asSequence()
        .filterNot { it.alreadyInLibrary }
        .map { it.uri }
        .toSet()

// Folder import: the picked folder is scanned first and nothing is copied
// until the user confirms. Existing books are shown disabled ("In library")
// and the search field narrows long folders by file name.
@Composable
fun FolderImportSheet(
    files: List<FolderImportFile>,
    busy: Boolean,
    onClose: () -> Unit,
    onImport: (List<FolderImportFile>) -> Unit,
    progress: ImportProgress? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember(files) { mutableStateOf(defaultFolderSelection(files)) }
    val extra = LocalEiExtraColors.current
    val visible = remember(files, query) { filterFolderImportFiles(files, query) }
    val chosen = files.filter { it.uri in selected && !it.alreadyInLibrary }

    AppBottomSheet(
        title = stringResource(R.string.import_folder_title),
        description = stringResource(R.string.import_folder_desc),
        onClose = { if (!busy) onClose() },
        onDismissAttempt = { busy },
        closeEnabled = !busy,
        closeLabel = stringResource(R.string.lib_cancel),
        doneLabel = stringResource(R.string.import_folder_add_fmt, chosen.size),
        doneEnabled = !busy && chosen.isNotEmpty(),
        doneBusy = busy,
        onDone = { if (!busy && chosen.isNotEmpty()) onImport(chosen) },
        stickyHeader = progress?.takeIf { busy && it.total > 1 }?.let { shown ->
            { ImportProgressBlock(shown) }
        },
    ) {
        EiSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.import_folder_search),
            onClear = { query = "" },
        )
        if (visible.isEmpty()) {
            Text(
                text = stringResource(R.string.import_folder_no_match),
                style = MaterialTheme.typography.bodyMedium,
                color = extra.muted,
                modifier = Modifier.padding(vertical = EiSpace.M),
            )
        } else {
            visible.forEach { file ->
                val selectable = !busy && !file.alreadyInLibrary
                FolderImportRow(
                    file = file,
                    checked = file.uri in selected,
                    selectable = selectable,
                    onToggle = {
                        selected = if (file.uri in selected) {
                            selected - file.uri
                        } else {
                            selected + file.uri
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FolderImportRow(
    file: FolderImportFile,
    checked: Boolean,
    selectable: Boolean,
    onToggle: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = selectable, onClick = onToggle)
            .padding(vertical = EiSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        EiCheckbox(
            checked = checked,
            onCheckedChange = if (selectable) { _ -> onToggle() } else null,
            enabled = selectable,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.fileName,
                style = MaterialTheme.typography.bodyMedium,
                color = if (file.alreadyInLibrary) {
                    extra.muted
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (file.alreadyInLibrary) {
                    stringResource(R.string.import_folder_in_library)
                } else {
                    file.format
                },
                style = MaterialTheme.typography.labelSmall,
                color = extra.muted,
            )
        }
    }
}
