package dev.eireader.app.features.finder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.CoverInset
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiMembershipBadge
import dev.eireader.uikit.EiMembershipBookmark
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.design.components.toPreset
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiBookCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiContentKind
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.eiCardElevation
import dev.eireader.uikit.eiCardSurface
import dev.eireader.app.features.finder.data.FinderDataProvider
import dev.eireader.app.features.finder.data.LOCAL_CATALOG_SCHEME
import dev.eireader.app.features.finder.domain.CatalogBook
import dev.eireader.app.features.finder.domain.LocalCatalogFolder
import dev.eireader.app.features.finder.domain.LocalSources
import dev.eireader.app.features.library.ui.importFailureText
import dev.eireader.app.features.library.ui.mixedImportText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiIconButton

// Local catalogue taps always open directly. `local-file://` reads the SAF
// document in place; "Import all" is the only action that copies files.
internal enum class LocalCatalogTap { Open }

internal fun localCatalogTap(book: CatalogBook): LocalCatalogTap? = when {
    book.bookUrl.startsWith("$LOCAL_CATALOG_SCHEME://", ignoreCase = true) -> LocalCatalogTap.Open
    book.bookUrl.startsWith("local://", ignoreCase = true) -> LocalCatalogTap.Open
    else -> null
}

// Honest format filter values for a local source: only the formats its scan
// actually produces. Plugin genres are never offered for a local catalogue.
internal fun localCatalogFormats(sourceId: String): List<String> =
    if (LocalSources.kindOf(sourceId) == "manga") {
        listOf("CBZ", "IMAGES")
    } else {
        listOf("EPUB", "FB2", "TXT")
    }

// One scanned file as a catalogue tile. Imported entries use their real local
// cover and chapter count; unimported entries keep the neutral placeholder and
// say so quietly (plus the format badge on the cover).
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LocalCatalogCard(
    book: CatalogBook,
    importing: Boolean,
    error: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    inLibrary: Boolean = false,
    kind: EiContentKind = EiContentKind.Novel,
) {
    val extra = LocalEiExtraColors.current
    val format = book.localFormat.orEmpty()
    val importingLabel = stringResource(R.string.finder_local_importing)
    val membership = if (inLibrary) {
        EiMembershipBadge(sameSource = true, sourceCount = 1)
    } else {
        null
    }
    EiBookCard(
        preset = AppSettings.cardStyle.toPreset(),
        title = book.title,
        source = localCardMeta(book, importing),
        rating = null,
        kind = kind,
        membership = membership,
        onClick = onClick,
        onLongClick = onLongClick,
        membershipDescription = stringResource(R.string.lib_membership_same),
        contentTypeDescription = "",
        updateDescription = "",
        selectionDescription = "",
        modifier = Modifier.fillMaxWidth(),
        footer = if (error != null) {
            {
                Text(
                    text = error,
                    style = EiCardType.Meta,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        } else {
            null
        },
        cover = {
            Box(modifier = Modifier.fillMaxSize()) {
                BookCover(
                    title = book.title,
                    coverUrl = book.coverUrl,
                    badge = format.ifBlank { null },
                    badgeAlignment = Alignment.TopEnd,
                    corner = EiRadius.Cover,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(CoverInset),
                )
                if (importing) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(CoverInset)
                            .clip(RoundedCornerShape(EiRadius.Cover))
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        EiSpinner(
                            strokeWidth = 2.dp,
                            color = extra.accent,
                            modifier = Modifier
                                .size(28.dp)
                                .semantics { contentDescription = importingLabel },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun localCardMeta(book: CatalogBook, importing: Boolean): String = when {
    importing -> stringResource(R.string.finder_local_importing)
    book.notImported -> stringResource(R.string.finder_local_not_imported)
    book.chapters <= 0 -> book.localFormat.orEmpty()
    book.localFormat.equals("CBZ", ignoreCase = true) ->
        stringResource(R.string.finder_local_pages_short_fmt, book.chapters)
    else -> stringResource(R.string.finder_chapters_short_fmt, book.chapters)
}

// Empty local catalogue: no scan results and no filters. Points at the folder
// sheet instead of the plugin-style "Nothing found".
@Composable
internal fun LocalCatalogEmptyState(onManageFolders: () -> Unit) {
    EiEmptyState(
        title = stringResource(R.string.finder_local_catalog_empty),
        description = stringResource(R.string.finder_local_catalog_empty_desc),
        actionLabel = stringResource(R.string.finder_local_manage),
        onAction = onManageFolders,
    )
}

// Folder management for one local source. Historically a separate screen;
// it now lives in this sheet so the live catalogue stays one tap away.
@Composable
internal fun LocalFoldersSheet(
    kind: String,
    provider: FinderDataProvider,
    onClose: () -> Unit,
    onCatalogChanged: () -> Unit,
) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val extra = LocalEiExtraColors.current
    var folders by remember(kind) { mutableStateOf<List<LocalCatalogFolder>?>(null) }
    var loadError by remember(kind) { mutableStateOf<String?>(null) }
    var busyUri by remember(kind) { mutableStateOf<String?>(null) }
    var removingUri by remember(kind) { mutableStateOf<String?>(null) }
    var addingFolder by remember(kind) { mutableStateOf(false) }
    var scanning by remember(kind) { mutableStateOf(false) }
    var scanNote by remember(kind) { mutableStateOf<String?>(null) }
    var messages by remember(kind) { mutableStateOf<Map<String, FolderMessage>>(emptyMap()) }
    val formats = stringResource(
        if (kind == "manga") R.string.finder_local_folder_manga else R.string.finder_local_folder_books,
    )
    val metaFormat = if (kind == "manga") {
        R.string.finder_local_folder_meta_manga_fmt
    } else {
        R.string.finder_local_folder_meta_books_fmt
    }

    suspend fun reload() {
        try {
            folders = provider.localCatalogFolders(kind)
            loadError = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: e.toString()
        }
    }

    fun rescanFolders() {
        if (scanning || busyUri != null || removingUri != null) return
        scanning = true
        scanNote = null
        scope.launch {
            val before = folders?.associate { it.uri to it.fileCount }.orEmpty()
            try {
                val fresh = provider.localCatalogFolders(kind)
                folders = fresh
                loadError = null
                val added = fresh.sumOf { folder ->
                    before[folder.uri]?.let { (folder.fileCount - it).coerceAtLeast(0) } ?: 0
                }
                scanNote = if (added > 0) {
                    resources.getString(R.string.finder_local_rescan_new_fmt, added)
                } else {
                    resources.getString(R.string.finder_local_rescan_none)
                }
                if (added > 0) onCatalogChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadError = e.message ?: resources.getString(R.string.finder_local_folder_error)
            } finally {
                scanning = false
            }
        }
    }

    fun importFolder(folder: LocalCatalogFolder) {
        if (folder.fileCount == 0 || busyUri != null || removingUri != null) return
        busyUri = folder.uri
        messages = messages - folder.uri
        scope.launch {
            try {
                val summary = provider.importLocalCatalogFolder(kind, folder.uri)
                val reason = summary.failureToReport
                val message = when {
                    reason != null -> importFailureText(resources, reason)
                    summary.accepted > 0 && summary.failures > 0 ->
                        mixedImportText(resources, summary.accepted, summary.failures)
                    summary.failures > 0 -> resources.getString(
                        R.string.finder_local_import_failed_count_fmt,
                        summary.failures,
                    )
                    summary.accepted > 0 -> resources.getString(
                        R.string.finder_local_import_done_fmt,
                        summary.accepted,
                    )
                    else -> resources.getString(R.string.finder_local_folder_empty_fmt, formats)
                }
                messages = messages + (
                    folder.uri to FolderMessage(
                        text = message,
                        isError = summary.failures > 0,
                    )
                )
                onCatalogChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                messages = messages + (
                    folder.uri to FolderMessage(
                        text = e.message ?: resources.getString(R.string.finder_local_import_failed),
                        isError = true,
                    )
                )
            } finally {
                busyUri = null
            }
        }
    }

    fun removeFolder(folder: LocalCatalogFolder) {
        if (busyUri != null || removingUri != null) return
        removingUri = folder.uri
        messages = messages - folder.uri
        scope.launch {
            try {
                provider.removeLocalCatalogFolder(kind, folder.uri)
                reload()
                onCatalogChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadError = e.message ?: resources.getString(R.string.finder_local_folder_error)
            } finally {
                removingUri = null
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                addingFolder = true
                try {
                    provider.addLocalCatalogFolder(kind, uri.toString())
                    reload()
                    onCatalogChanged()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    loadError = e.message ?: resources.getString(R.string.finder_local_folder_error)
                } finally {
                    addingFolder = false
                }
            }
        }
    }

    LaunchedEffect(kind) { reload() }

    AppBottomSheet(
        title = stringResource(R.string.finder_local_folders),
        description = stringResource(R.string.finder_local_folders_sheet_desc),
        onClose = onClose,
    ) {
        if (kind == "manga") {
            Text(
                text = stringResource(R.string.finder_local_manga_hint),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(bottom = EiSpace.S),
            )
        }
        val list = folders
        when {
            loadError != null -> Text(
                text = loadError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = EiSpace.M),
            )
            list == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = EiSpace.L),
                contentAlignment = Alignment.Center,
            ) {
                EiSpinner(
                    strokeWidth = 2.dp,
                    color = extra.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
            list.isEmpty() -> Text(
                text = stringResource(R.string.finder_local_no_folders),
                style = MaterialTheme.typography.bodyMedium,
                color = extra.muted,
                modifier = Modifier.padding(vertical = EiSpace.M),
            )
            else -> list.forEachIndexed { index, folder ->
                FolderRow(
                    folder = folder,
                    formats = formats,
                    metaFormat = metaFormat,
                    busy = busyUri == folder.uri,
                    removing = removingUri == folder.uri,
                    actionsEnabled = busyUri == null && removingUri == null,
                    message = messages[folder.uri],
                    onImport = { importFolder(folder) },
                    onRemove = { removeFolder(folder) },
                )
                if (index != list.lastIndex) EiRowDivider()
            }
        }
        Spacer(modifier = Modifier.height(EiSpace.S))
        EiRowDivider()
        EiActionRow(
            icon = Icons.Filled.Refresh,
            title = stringResource(R.string.finder_local_rescan),
            subtitle = scanNote ?: formats,
            onClick = { rescanFolders() },
            enabled = folders != null && busyUri == null && removingUri == null && !scanning,
            trailing = if (scanning) {
                {
                    EiSpinner(
                        strokeWidth = 2.dp,
                        color = extra.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                null
            },
        )
        EiActionRow(
            icon = Icons.Filled.FolderOpen,
            title = stringResource(R.string.finder_local_add_folder),
            subtitle = if (addingFolder) {
                stringResource(R.string.loading_adding_folder)
            } else {
                formats
            },
            onClick = { if (!addingFolder) picker.launch(null) },
            enabled = folders != null && busyUri == null && removingUri == null && !addingFolder,
            trailing = if (addingFolder) {
                {
                    val addingLabel = stringResource(R.string.loading_adding_folder)
                    EiSpinner(
                        strokeWidth = 2.dp,
                        color = extra.accent,
                        modifier = Modifier
                            .size(18.dp)
                            .semantics { contentDescription = addingLabel },
                    )
                }
            } else {
                null
            },
        )
    }
}

private data class FolderMessage(val text: String, val isError: Boolean)

@Composable
private fun FolderRow(
    folder: LocalCatalogFolder,
    formats: String,
    metaFormat: Int,
    busy: Boolean,
    removing: Boolean,
    actionsEnabled: Boolean,
    message: FolderMessage?,
    onImport: () -> Unit,
    onRemove: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val importingLabel = stringResource(R.string.finder_local_importing)
    Column(modifier = Modifier.fillMaxWidth()) {
        EiActionRow(
            icon = Icons.Filled.Folder,
            title = folder.name,
            subtitle = if (folder.fileCount == 0) {
                stringResource(R.string.finder_local_folder_empty_fmt, formats)
            } else {
                stringResource(metaFormat, folder.fileCount)
            },
            onClick = onImport,
            enabled = folder.fileCount > 0 && actionsEnabled,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = onImport,
                        enabled = folder.fileCount > 0 && actionsEnabled,
                        ink = extra.accent,
                        contentPadding = PaddingValues(horizontal = EiSpace.S, vertical = EiSpace.S),
                    ) {
                        if (busy) {
                            EiSpinner(
                                strokeWidth = 2.dp,
                                color = extra.accent,
                                modifier = Modifier
                                    .size(16.dp)
                                    .semantics { contentDescription = importingLabel },
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.finder_local_import_all),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                    EiIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.finder_local_folder_remove_cd),
                        onClick = onRemove,
                        enabled = actionsEnabled,
                        busy = removing,
                        tint = extra.muted,
                        iconSize = 18.dp,
                    )
                }
            },
        )
        message?.let { row ->
            Text(
                text = row.text,
                style = MaterialTheme.typography.bodySmall,
                color = if (row.isError) MaterialTheme.colorScheme.error else extra.muted,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(
                    start = EiSpace.L,
                    end = EiSpace.L,
                    bottom = EiSpace.S,
                ),
            )
        }
    }
}
