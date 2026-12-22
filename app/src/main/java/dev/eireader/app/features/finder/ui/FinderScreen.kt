@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.eireader.app.features.finder.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.design.rememberPersistedState
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSearchDecoration
import dev.eireader.uikit.EiSearchField
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SkeletonBar
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.eiCardBorder
import dev.eireader.uikit.eiCardElevation
import dev.eireader.uikit.isLargeText
import dev.eireader.uikit.eiCardSurface
import dev.eireader.app.features.finder.data.FinderDataProvider
import dev.eireader.app.features.finder.domain.BrowseFilters
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.finder.domain.LocalSources
import dev.eireader.app.features.finder.domain.OpdsSources
import dev.eireader.app.features.finder.domain.PluginExtension
import dev.eireader.app.features.finder.domain.SourceSort
import dev.eireader.app.features.finder.domain.applyBrowse
import dev.eireader.app.features.finder.domain.applySourceQuery
import dev.eireader.app.features.finder.domain.supportsPluginTranslation
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.finder.domain.withPin
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.data.FolderImportFile
import dev.eireader.app.features.library.data.ImportProgress
import dev.eireader.app.features.library.data.ImportSummary
import dev.eireader.app.features.library.data.PickedImportFile
import dev.eireader.app.features.library.ui.FolderImportSheet
import dev.eireader.app.features.library.ui.ImportSheet
import dev.eireader.app.features.library.ui.importFailureText
import dev.eireader.app.features.library.ui.mixedImportText
import dev.eireader.app.features.opds.domain.OpdsController
import dev.eireader.app.features.opds.ui.OpdsAddCatalogSheet
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.ui.PluginTranslationSheet
import dev.eireader.core.log.EiLog
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle

// Finder. Order, top to bottom:
//   global-search entry (the screen header already names the tab, so there is
//   no second eyebrow line on the photo)
//   three quick actions: Add by URL · Import local books · OPDS catalogs
//   BROWSE card: "Sources & catalogues" + Manage extensions (separate
//     screen), four filter buttons (type, language, sort, pins — each opens
//     a bottom sheet), then the sources: icon left, name, "language · N in
//     library · type", translation shortcut on the right. Pinned always
//     first; a pinned LOCAL source (EPUB/FB2, CBZ) stays above every other
//     pinned source.
@Composable
fun FinderScreen(
    contentPadding: PaddingValues,
    provider: FinderDataProvider,
    // Adding a catalog is the only OPDS surface: saved catalogs are ordinary
    // sources in the list below, so there is no separate OPDS screen.
    opdsController: OpdsController,
    onSourceOpen: (String) -> Unit = {},
    onLocalOpen: (kind: String) -> Unit = {},
    onSearchOpen: () -> Unit = {},
    onManageExtensions: () -> Unit = {},
    onLibraryOpen: () -> Unit = {},
    // A link add commits library rows, so cached badges elsewhere are stale.
    onLibraryChanged: () -> Unit = {},
    // Bumped by the shell after a library change/restore: the source rows
    // (local and plugin counts) are a one-shot snapshot, so reload them.
    refreshKey: Int = 0,
    // Dashboard header import shortcut: open the import sheet once on arrival.
    openImport: Boolean = false,
    onOpenImportHandled: () -> Unit = {},
    // Shared in-app WebView (cookies/UA) for the health sheet; null = external.
    onOpenWebView: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf<List<CatalogSource>?>(null) }
    var filters by rememberPersistedState<BrowseFilters>(
        key = "finder.browse_filters",
        default = BrowseFilters(),
        encode = { f ->
            listOf(
                f.types.joinToString(",") { it.name },
                f.languages.joinToString(","),
                f.sort.name,
                f.descending.toString(),
            ).joinToString(";")
        },
        decode = { raw ->
            val parts = raw.split(";")
            if (parts.size < 4) return@rememberPersistedState null
            val types = if (parts[0].isEmpty()) emptySet() else parts[0].split(",").mapNotNull { name ->
                runCatching { ContentType.valueOf(name) }.getOrNull()
            }.toSet()
            val langs = if (parts[1].isEmpty()) emptySet() else parts[1].split(",").toSet()
            val sort = runCatching { SourceSort.valueOf(parts[2]) }.getOrDefault(SourceSort.Name)
            val desc = parts[3].toBooleanStrictOrNull() ?: false
            BrowseFilters(types, langs, sort, desc)
        },
    )
    var sheet by remember { mutableStateOf<BrowseSheetKind?>(null) }
    var sourceQuery by rememberSaveable { mutableStateOf("") }
    var importOpen by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importProgress by remember { mutableStateOf<ImportProgress?>(null) }
    var folderScan by remember { mutableStateOf<List<FolderImportFile>?>(null) }
    var folderScanning by remember { mutableStateOf(false) }
    var sourcesFailed by remember { mutableStateOf(false) }
    var reloadAttempt by remember { mutableStateOf(0) }
    var linkOpen by remember { mutableStateOf(false) }
    var opdsAddOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CatalogSource?>(null) }
    var translationFor by remember { mutableStateOf<CatalogSource?>(null) }
    var healthFor by remember { mutableStateOf<PluginExtension?>(null) }
    var menuFor by remember { mutableStateOf<CatalogSource?>(null) }
    var pinningSourceId by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        try {
            sources = provider.sources()
            sourcesFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            sourcesFailed = true
        }
    }
    fun togglePin(id: String) {
        val current = sources?.firstOrNull { it.id == id }
        if (current == null || pinningSourceId != null) return
        val desired = !current.pinned
        sources = sources?.withPin(id, desired)
        pinningSourceId = id
        scope.launch {
            val written = try {
                provider.togglePin(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                false
            }
            if (!written) {
                sources = sources?.withPin(id, !desired)
                Toast.makeText(
                    context,
                    resources.getString(R.string.finder_pin_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            pinningSourceId = null
        }
    }
    fun openSource(source: CatalogSource) {
        if (source.broken) {
            // A plugin that failed to load has no catalogue: its row opens
            // health instead.
            scope.launch {
                val plugin = try {
                    provider.extensions().firstOrNull { it.id == source.id }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
                if (plugin?.error != null) {
                    healthFor = plugin
                } else {
                    onManageExtensions()
                }
            }
        } else {
            AppSettings.recordSourceOpened(source.id)
            if (source.local) onLocalOpen(LocalSources.kindOf(source.id)) else onSourceOpen(source.id)
        }
    }
    LaunchedEffect(provider, refreshKey, reloadAttempt) { reload() }
    LaunchedEffect(openImport) {
        if (!openImport) return@LaunchedEffect
        importOpen = true
        onOpenImportHandled()
    }

    fun runImport(files: List<PickedImportFile>) {
        if (importing || files.isEmpty()) return
        importing = true
        importProgress = ImportProgress(0, files.size)
        scope.launch {
            val summary = try {
                provider.importLocal(files) { done, total ->
                    scope.launch { if (importing) importProgress = ImportProgress(done, total) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } finally {
                importing = false
                importProgress = null
                importOpen = false
                folderScan = null
            }
            if (summary == null) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.toast_import_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                reload()
                onLibraryChanged()
                toastImported(context, resources, summary)
            }
        }
    }

    // Same folder flow as Library's import sheet: scan the picked tree first,
    // then let the user tick files (already-imported ones are skipped).
    fun scanImportFolder(treeUri: String) {
        if (folderScanning || importing) return
        folderScanning = true
        scope.launch {
            val files = try {
                provider.scanFolder(treeUri)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } finally {
                folderScanning = false
            }
            when {
                files == null -> Toast.makeText(
                    context,
                    resources.getString(R.string.toast_import_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                files.isEmpty() -> Toast.makeText(
                    context,
                    resources.getString(R.string.import_folder_empty),
                    Toast.LENGTH_SHORT,
                ).show()
                else -> {
                    importOpen = false
                    folderScan = files
                }
            }
        }
    }

    val all = sources
    val pinnedOrder = AppSettings.pinnedSources
    val visible = remember(all, filters, sourceQuery, AppSettings.sourceOpenCounts, pinnedOrder) {
        all.orEmpty()
            .applyBrowse(filters, AppSettings.sourceOpenCounts, pinnedOrder)
            .applySourceQuery(sourceQuery)
    }
    val lastOpened = remember(all, AppSettings.lastSourceId) {
        all.orEmpty().firstOrNull { it.id == AppSettings.lastSourceId && !it.broken }
    }
    val languages = remember(all) {
        all.orEmpty()
            .filter { !it.local }
            .map { it.language }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(EiSize.Gap),
        contentPadding = PaddingValues(
            start = EiSize.ScreenPad,
            end = EiSize.ScreenPad,
            top = contentPadding.calculateTopPadding() + EiSpace.S,
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        item(key = "global-search") {
            GlobalSearchEntry(onClick = onSearchOpen)
        }
        lastOpened?.let { last ->
            item(key = "continue-source") {
                ContinueSourceCard(
                    sourceName = sourceDisplayName(last),
                    onClick = { openSource(last) },
                )
            }
        }
        item(key = "quick-actions") {
            val addUrlLabel = stringResource(R.string.finder_big_add_url)
            val importLabel = stringResource(R.string.finder_big_import)
            val opdsLabel = stringResource(R.string.opds_entry)
            if (LocalDensity.current.fontScale > 1.1f || isLargeText()) {
                Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                    BigActionButton(
                        icon = Icons.Filled.Link,
                        label = addUrlLabel,
                        onClick = { linkOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BigActionButton(
                        icon = Icons.Filled.UploadFile,
                        label = importLabel,
                        onClick = { importOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BigActionButton(
                        icon = Icons.Filled.Language,
                        label = opdsLabel,
                        onClick = { opdsAddOpen = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.Link,
                        label = addUrlLabel,
                        onClick = { linkOpen = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    QuickActionTile(
                        icon = Icons.Filled.UploadFile,
                        label = importLabel,
                        onClick = { importOpen = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Language,
                        label = opdsLabel,
                        onClick = { opdsAddOpen = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
        item(key = "browse") {
            EiSectionCard(
                title = stringResource(R.string.finder_sources_catalogues),
                description = stringResource(R.string.finder_sources_desc),
                trailing = {
                    val label = stringResource(R.string.finder_manage_extensions)
                    // The header gives trailing half the row: the full
                    // "Manage extensions" gets cut mid-word at normal text
                    // size, so the visible label is the short form; at large
                    // text the action drops to its icon plate and keeps the
                    // full label as the accessibility name.
                    if (isLargeText()) {
                        EiIconButton(
                            icon = Icons.Filled.Extension,
                            contentDescription = label,
                            onClick = onManageExtensions,
                            // Plate backing: a bare glyph in a header reads as
                            // decoration, not as the card's one action.
                            style = EiIconButtonStyle.Plate,
                        )
                    } else {
                        EiButton(
                            style = EiButtonStyle.Text,
                            onClick = onManageExtensions,
                            leadingIcon = Icons.Filled.Extension,
                        ) {
                            Text(
                                text = stringResource(R.string.finder_extensions_short),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                // Four filter buttons, each a bottom sheet. Highlighted when
                // the filter is not at its default.
                EiSearchField(
                    value = sourceQuery,
                    onValueChange = { sourceQuery = it },
                    placeholder = stringResource(R.string.finder_search_hint),
                    onClear = { sourceQuery = "" },
                    clearContentDescription = stringResource(R.string.st_clear),
                    modifier = Modifier.padding(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.S,
                    ),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.Xs,
                    ),
                ) {
                    item {
                        val label = stringResource(R.string.finder_btn_type)
                        EiFilterChip(
                            selected = filters.types.isNotEmpty(),
                            onClick = { sheet = BrowseSheetKind.Type },
                            label = if (filters.types.isNotEmpty()) {
                                stringResource(R.string.source_count_fmt, label, filters.types.size)
                            } else {
                                label
                            },
                            leadingIcon = Icons.Filled.Category,
                        )
                    }
                    item {
                        val label = stringResource(R.string.finder_btn_language)
                        EiFilterChip(
                            selected = filters.languages.isNotEmpty(),
                            onClick = { sheet = BrowseSheetKind.Language },
                            label = if (filters.languages.isNotEmpty()) {
                                stringResource(R.string.source_count_fmt, label, filters.languages.size)
                            } else {
                                label
                            },
                            leadingIcon = Icons.Filled.Language,
                        )
                    }
                    item {
                        EiFilterChip(
                            selected = filters.sortChanged,
                            onClick = { sheet = BrowseSheetKind.Sort },
                            label = stringResource(R.string.finder_btn_sort),
                            leadingIcon = Icons.AutoMirrored.Filled.Sort,
                        )
                    }
                    item {
                        EiFilterChip(
                            selected = false,
                            onClick = { sheet = BrowseSheetKind.Pins },
                            label = stringResource(R.string.finder_btn_pins),
                            leadingIcon = Icons.Filled.PushPin,
                        )
                    }
                    if (filters.hasActiveFilters || sourceQuery.isNotBlank()) {
                        item {
                            EiFilterChip(
                                selected = false,
                                onClick = {
                                    filters = BrowseFilters()
                                    sourceQuery = ""
                                },
                                label = stringResource(R.string.finder_reset_filters),
                                leadingIcon = Icons.Filled.Close,
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                when {
                    all == null && sourcesFailed -> Column(
                        modifier = Modifier.padding(EiSpace.L),
                        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                    ) {
                        Text(
                            text = stringResource(R.string.finder_error_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalEiExtraColors.current.muted,
                        )
                        EiButton(
                            onClick = {
                                sourcesFailed = false
                                reloadAttempt++
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(text = stringResource(R.string.finder_error_reload))
                        }
                    }
                    all == null -> Column(
                        modifier = Modifier.padding(EiSpace.L),
                        verticalArrangement = Arrangement.spacedBy(EiSpace.M),
                    ) {
                        repeat(3) { SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 40.dp) }
                    }
                    visible.isEmpty() -> Text(
                        text = stringResource(R.string.finder_sources_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalEiExtraColors.current.muted,
                        modifier = Modifier.padding(EiSpace.L),
                    )
                    else -> visible.forEachIndexed { index, source ->
                        if (index > 0) EiRowDivider()
                        SourceRow(
                            source = source,
                            onOpen = { openSource(source) },
                            // Every row has a long-press action sheet (pin,
                            // translation, plugin settings, OPDS forget).
                            onLongClick = { menuFor = source },
                            onTranslation = { translationFor = source },
                        )
                    }
                }
            }
        }
    }

    sheet?.let { kind ->
        BrowseFilterSheet(
            kind = kind,
            filters = filters,
            sources = all.orEmpty(),
            languages = languages,
            onApply = { filters = it },
            onTogglePin = { id -> togglePin(id) },
            onMovePin = { id, up -> AppSettings.movePinnedSource(id, up) },
            onClose = { sheet = null },
            pinningId = pinningSourceId,
            pinnedOrder = AppSettings.pinnedSources,
        )
    }
    menuFor?.let { source ->
        AppBottomSheet(
            title = stringResource(R.string.finder_source_management),
            description = "",
            onClose = { menuFor = null },
        ) {
            EiActionRow(
                icon = Icons.Filled.PushPin,
                title = stringResource(
                    if (source.pinned) R.string.finder_unpin_cd else R.string.finder_pin_cd,
                ),
                subtitle = stringResource(R.string.finder_sheet_pins_desc),
                enabled = pinningSourceId == null,
                onClick = {
                    menuFor = null
                    togglePin(source.id)
                },
            )
            val canTranslate = !source.local &&
                OpdsSources.catalogIdOf(source.id) == null &&
                supportsPluginTranslation(
                    source.type,
                    mangaSupported = MangaFeature.available(context),
                )
            if (canTranslate) {
                EiActionRow(
                    icon = Icons.Rounded.Translate,
                    title = stringResource(R.string.finder_plugin_translation),
                    subtitle = stringResource(R.string.finder_cd_plugin_translation),
                    onClick = {
                        menuFor = null
                        translationFor = source
                    },
                )
            }
            val isOpds = OpdsSources.catalogIdOf(source.id) != null
            if (!source.local && !isOpds) {
                EiActionRow(
                    icon = Icons.Filled.Settings,
                    title = stringResource(R.string.finder_action_settings),
                    subtitle = stringResource(R.string.finder_action_settings_sub),
                    onClick = {
                        menuFor = null
                        onManageExtensions()
                    },
                )
            }
            if (isOpds) {
                EiActionRow(
                    icon = Icons.Filled.Delete,
                    title = stringResource(R.string.opds_delete_title),
                    subtitle = stringResource(R.string.opds_delete_desc_fmt, source.name),
                    destructive = true,
                    onClick = {
                        menuFor = null
                        pendingDelete = source
                    },
                )
            }
        }
    }
    healthFor?.let { plugin ->
        PluginHealthSheet(
            plugin = plugin,
            provider = provider,
            onClose = { healthFor = null },
            onChanged = { scope.launch { reload() } },
            onOpenWebView = onOpenWebView,
        )
    }
    translationFor?.let { source ->
        PluginTranslationSheet(
            pluginId = source.id,
            name = source.name,
            onClose = { translationFor = null },
        )
    }
    if (opdsAddOpen) {
        OpdsAddCatalogSheet(
            controller = opdsController,
            onClose = { opdsAddOpen = false },
            // The catalog is now a source row: show it where the user landed.
            onAdded = {
                opdsAddOpen = false
                scope.launch { reload() }
            },
        )
    }
    pendingDelete?.let { source ->
        AppBottomSheet(
            title = stringResource(R.string.opds_delete_title),
            description = stringResource(R.string.opds_delete_desc_fmt, source.name),
            onClose = { pendingDelete = null },
            closeLabel = stringResource(R.string.st_cancel),
            doneLabel = stringResource(R.string.opds_delete_confirm),
            doneDanger = true,
            onDone = {
                pendingDelete = null
                scope.launch {
                    try {
                        provider.removeOpdsCatalog(source.id)
                        reload()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        EiLog.w(
                            "opds",
                            "catalog remove failed source=${EiLog.idHash(source.id)} " +
                                "error=${e.javaClass.simpleName}",
                        )
                    }
                }
            },
        ) {
            // No body: the title names the catalog and the description says
            // what happens to it; a body line would just repeat the name.
        }
    }
    if (linkOpen) {
        AddByLinkSheet(
            provider = provider,
            onClose = { linkOpen = false },
            // Added books live in the library: that is where the user lands.
            onAdded = {
                linkOpen = false
                onLibraryChanged()
                onLibraryOpen()
            },
        )
    }
    if (importOpen) {
        ImportSheet(
            busy = importing,
            progress = importProgress,
            folderBusy = folderScanning,
            onClose = { if (!importing && !folderScanning) importOpen = false },
            onImport = { file -> runImport(listOf(file)) },
            onImportUris = { files -> runImport(files) },
            onFolderPicked = { uri -> scanImportFolder(uri) },
        )
    }
    val scannedFolder = folderScan
    if (scannedFolder != null) {
        FolderImportSheet(
            files = scannedFolder,
            busy = importing,
            progress = importProgress,
            onClose = { if (!importing) folderScan = null },
            onImport = { files ->
                runImport(
                    files.map {
                        PickedImportFile(
                            uri = it.uri,
                            fileName = it.fileName,
                            format = it.format,
                        )
                    },
                )
            },
        )
    }
}

internal fun toastImported(
    context: android.content.Context,
    resources: android.content.res.Resources,
    summary: ImportSummary,
) {
    val reason = summary.failureToReport
    val count = summary.accepted
    val message = when {
        reason != null -> importFailureText(resources, reason)
        count > 0 && summary.failures > 0 -> mixedImportText(resources, count, summary.failures)
        count > 0 -> resources.getQuantityString(R.plurals.plural_local_books, count, count)
        else -> resources.getString(R.string.toast_import_failed)
    }
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

// Source row: icon, name (+ small pin glyph), "EN · 3 in library · Novels"
// (local: "N files · EPUB, FB2"), translation shortcut on the right (plugins only).
// An OPDS row also reacts to a long press (forget the saved catalog).
@Composable
private fun SourceRow(
    source: CatalogSource,
    onOpen: () -> Unit,
    onTranslation: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val translating = AppSettings.pluginTranslation[source.id]?.enabled == true
    val canTranslate = !source.local &&
        OpdsSources.catalogIdOf(source.id) == null &&
        supportsPluginTranslation(source.type, mangaSupported = MangaFeature.available(appContext))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onOpen, onLongClick = onLongClick)
            .defaultMinSize(minHeight = EiSize.Row)
            .padding(
                start = EiSpace.L,
                end = if (canTranslate && translating) EiSpace.Xs else EiSpace.L,
                top = EiSpace.S,
                bottom = EiSpace.S,
            ),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        SourceIconTile(source)
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = sourceDisplayName(source),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (source.pinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = stringResource(R.string.finder_unpin_cd),
                        tint = extra.accent,
                        modifier = Modifier
                            .padding(start = EiSpace.Xs)
                            .size(14.dp),
                    )
                }
                if (source.hasCredentials) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = stringResource(R.string.finder_opds_credentials),
                        tint = extra.muted,
                        modifier = Modifier
                            .padding(start = EiSpace.Xs)
                            .size(14.dp),
                    )
                }
                if (source.broken) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = EiSpace.Xs),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.finder_ext_status_error),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = if (source.local) {
                    stringResource(
                        if (source.id == LocalSources.Manga) {
                            R.string.finder_local_meta_manga_fmt
                        } else {
                            R.string.finder_local_meta_books_fmt
                        },
                        source.libraryCount,
                    )
                } else if (OpdsSources.catalogIdOf(source.id) != null) {
                    stringResource(
                        R.string.finder_opds_meta_fmt,
                        source.libraryCount,
                        typeLabel(source.type),
                    )
                } else {
                    stringResource(
                        R.string.finder_source_row_fmt,
                        source.language,
                        source.libraryCount,
                        typeLabel(source.type),
                    ).trimStart().removePrefix("·").trimStart()
                },
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canTranslate && translating) {
            EiIconButton(
                icon = Icons.Rounded.Translate,
                contentDescription = stringResource(R.string.finder_cd_plugin_translation),
                onClick = onTranslation,
                tint = extra.accent,
            )
        }
    }
}

// Compact Bento tile for the 3-column quick-actions strip at normal text size.
@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    val shape = MaterialTheme.shapes.medium
    Surface(
        shape = shape,
        color = eiCardSurface(),
        shadowElevation = eiCardElevation(),
        border = eiCardBorder(),
        modifier = modifier.heightIn(min = 68.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EiSpace.Xs, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = EiSpace.S, vertical = EiSpace.S),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(EiRadius.Badge))
                    .background(extra.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = extra.accent,
                    modifier = Modifier.size(EiSize.IconCompact),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// Large-text fallback row: icon + up to two lines of label on a card plate.
@Composable
private fun BigActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = eiCardSurface(),
        shadowElevation = eiCardElevation(),
        border = eiCardBorder(),
        modifier = modifier.defaultMinSize(minHeight = EiSize.ButtonPrimary),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = EiSpace.M, vertical = EiSpace.S),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = extra.accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// Entry to the global search screen: looks like a field, is a button.
@Composable
private fun ContinueSourceCard(sourceName: String, onClick: () -> Unit) {
    val extra = LocalEiExtraColors.current
    val shape = MaterialTheme.shapes.medium
    Surface(
        shape = shape,
        color = eiCardSurface(),
        shadowElevation = eiCardElevation(),
        border = eiCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = EiSpace.L, vertical = EiSpace.M),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = extra.accent,
                modifier = Modifier.size(EiSize.IconCompact),
            )
            Text(
                text = stringResource(R.string.finder_continue_source_fmt, sourceName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun GlobalSearchEntry(onClick: () -> Unit) {
    val extra = LocalEiExtraColors.current
    Box(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        EiSearchDecoration(
            innerTextField = {},
            placeholder = {
                Text(
                    text = stringResource(R.string.finder_gs_entry),
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.muted,
                    maxLines = 1,
                )
            },
            showPlaceholder = true,
        )
    }
}
