package dev.eireader.app.features.downloads.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChipRail
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.design.rememberPersistedEnum
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SkeletonBar
import dev.eireader.app.features.downloads.data.ChapterManagerRow
import dev.eireader.app.features.downloads.data.DownloadBookUi
import dev.eireader.app.features.downloads.data.DownloadFilter
import dev.eireader.app.features.downloads.data.DownloadSort
import dev.eireader.app.features.downloads.data.DownloadState
import dev.eireader.app.features.downloads.data.DownloadUiMapper
import dev.eireader.app.features.downloads.data.chapterManagerRows
import dev.eireader.app.features.downloads.data.downloadedTabRows
import dev.eireader.app.features.downloads.data.bulkPauseIds
import dev.eireader.app.features.downloads.data.bulkResumeIds
import dev.eireader.app.features.downloads.data.bulkRetryIds
import dev.eireader.app.features.downloads.data.filterRows
import dev.eireader.app.features.downloads.data.queueSummary
import dev.eireader.app.features.downloads.data.queueTabRows
import dev.eireader.app.features.downloads.data.sortRows
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.StorageBucket
import dev.eireader.app.features.settings.data.StorageUsage
import dev.eireader.app.features.settings.ui.formatBytes
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiLinearProgress
import dev.eireader.uikit.EiIconButton

// Download manager: app storage summary,
// then Downloaded / Queue tabs over the real Room queue. Storage sizes and
// cleanup use StorageUsageService.
private enum class DlTab { Downloaded, Queue }

// Cleanup lives on Settings > Data and storage; this screen only links there,
// so every bucket is named and cleared in exactly one place.
private data class StorageSlice(val labelRes: Int, val bytes: Long, val color: Color)

// Latest translation status per chapter collapsed to per-book counts.
private data class TranslationQueueSummary(val pending: Int = 0, val failed: Int = 0) {
    val total: Int get() = pending + failed
}

@Composable
fun DownloadsScreen(
    contentPadding: PaddingValues,
    onOpenBook: (String) -> Unit = {},
    // bookId + source URL: the CF/login source action must re-arm the parked
    // book, so the shell routes it through CfSolveActivity (same solver as the
    // notification action) instead of a bare in-app WebView.
    onOpenSource: (Long, String) -> Unit = { _, _ -> },
    onOpenStorage: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalEiLocale.current
    val app = context.applicationContext as EiApp
    val engine = app.downloadEngine
    val repository = app.libraryRepository
    val storage = app.storageUsageService
    val scope = rememberCoroutineScope()
    var usage by remember { mutableStateOf(StorageUsage.Empty) }
    // First Room/storage load owns the skeleton; "empty" and "0 B" are only
    // claimed after real data has landed.
    var rowsLoaded by remember { mutableStateOf(false) }
    var usageLoaded by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<DownloadBookUi>>(emptyList()) }
    var tab by rememberPersistedEnum("downloads.tab", DlTab.Downloaded)
    var filter by rememberPersistedEnum("downloads.filter", DownloadFilter.All)
    var sort by rememberPersistedEnum("downloads.sort", DownloadSort.Recent)
    var query by rememberSaveable { mutableStateOf("") }
    var actionsFor by remember { mutableStateOf<DownloadBookUi?>(null) }
    var pendingDelete by remember { mutableStateOf<DownloadBookUi?>(null) }
    var pendingCancel by remember { mutableStateOf<DownloadBookUi?>(null) }
    var pendingCancelAll by remember { mutableStateOf(false) }
    var manageFor by remember { mutableStateOf<DownloadBookUi?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    // Resource id of the action currently running (delete/cleanup/enqueue);
    // shows an indeterminate banner and ignores duplicate taps.
    var busyLabel by remember { mutableStateOf<Int?>(null) }
    var translationSummaries by remember { mutableStateOf<Map<Long, TranslationQueueSummary>>(emptyMap()) }

    LaunchedEffect(AppSettings.downloadWifiOnly, AppSettings.downloadChargingOnly) {
        app.syncDownloadConstraints()
    }

    LaunchedEffect(engine, repository, refreshTick) {
        engine.observeAll().collect { tasks ->
            rows = tasks.groupBy { it.bookId }.mapNotNull { (bookId, bookTasks) ->
                val book = runCatching { repository.book(bookId) }.getOrNull()
                    ?: return@mapNotNull null
                val snapshot = runCatching { repository.chapterStatusSnapshot(bookId) }
                    .getOrNull()
                val downloadedBytes = snapshot?.let { s ->
                    s.downloadedIndexes.sumOf { s.sizeBytes[it] ?: 0L }
                } ?: 0L
                DownloadUiMapper.map(
                    book = book,
                    tasks = bookTasks,
                    downloadedChapters = snapshot?.downloadedIndexes?.size ?: 0,
                    chapterCount = snapshot?.chapterCount ?: book.totalChapters,
                    sizeBytes = downloadedBytes,
                )
            }.sortedByDescending { it.bookId }
            rowsLoaded = true
            val refreshed = runCatching { storage.refresh() }.getOrNull()
            if (refreshed != null) {
                usage = refreshed
                usageLoaded = true
            }
        }
    }

    LaunchedEffect(repository) {
        repository.chapterTranslationQueuePendingRowsFlow().collect { rows ->
            translationSummaries = rows
                .groupBy { it.chapterId }
                .mapValues { (_, chapterRows) -> chapterRows.first() }
                .values
                .groupBy { it.bookId }
                .mapValues { (_, chapterRows) ->
                    TranslationQueueSummary(
                        pending = chapterRows.count {
                            it.status.equals("PENDING", ignoreCase = true)
                        },
                        failed = chapterRows.count {
                            it.status.equals("FAILED", ignoreCase = true)
                        },
                    )
                }
        }
    }

    fun toast(res: Int, vararg args: Any) {
        Toast.makeText(context, resources.getString(res, *args), Toast.LENGTH_SHORT).show()
    }

    fun refresh() {
        refreshTick++
    }

    fun runBusy(labelRes: Int, block: suspend () -> Unit) {
        if (busyLabel != null) return
        busyLabel = labelRes
        scope.launch {
            try {
                block()
            } finally {
                busyLabel = null
            }
        }
    }

    val activeRows = remember(rows) { rows.queueTabRows() }
    val historyRows = remember(rows) { rows.downloadedTabRows() }
    val shown = if (tab == DlTab.Downloaded) historyRows else activeRows
    val visibleRows = remember(shown, query, filter, sort) {
        shown.filterRows(query, filter).sortRows(sort)
    }

    val extra = LocalEiExtraColors.current
    val mangaCompiled = dev.eireader.app.features.manga.MangaFeature.compiledIn()
    val slices = listOfNotNull(
        // Reuse the Settings > Data labels so a bucket has one name everywhere.
        StorageSlice(
            R.string.st_data_manga,
            usage.bytesFor(StorageBucket.MangaCache),
            extra.accent,
        ),
        if (mangaCompiled) {
            StorageSlice(
                R.string.st_data_manga_translations,
                usage.bytesFor(StorageBucket.MangaTranslations),
                MaterialTheme.colorScheme.outline,
            )
        } else {
            null
        },
        StorageSlice(
            R.string.st_data_images,
            usage.bytesFor(StorageBucket.Images),
            MaterialTheme.colorScheme.tertiary,
        ),
        StorageSlice(
            R.string.st_data_novels,
            usage.bytesFor(StorageBucket.NovelCache),
            MaterialTheme.colorScheme.primary,
        ),
        StorageSlice(
            R.string.st_data_video,
            usage.bytesFor(StorageBucket.OfflineVideo),
            MaterialTheme.colorScheme.secondary,
        ),
        // Database closes the legend so the total matches Settings > Data.
        StorageSlice(
            R.string.st_data_database,
            usage.bytesFor(StorageBucket.Database),
            extra.muted,
        ),
    )
    val nonEmptySlices = remember(usage, slices) { slices.filter { it.bytes > 0L } }
    val totalBytes = slices.sumOf { it.bytes }
    // Counts and sizes stay "…" until the first real emission, so the screen
    // never claims "0" / "0 B" before Room and storage answer.
    val downloadedLabel = if (rowsLoaded) {
        "${stringResource(R.string.dl_tab_downloaded)} (${historyRows.size})"
    } else {
        stringResource(R.string.dl_tab_downloaded)
    }
    val queueLabel = if (rowsLoaded) {
        "${stringResource(R.string.dl_tab_queue)} (${activeRows.size})"
    } else {
        stringResource(R.string.dl_tab_queue)
    }
    val storageValue = if (usageLoaded) {
        formatBytes(totalBytes, locale)
    } else {
        stringResource(R.string.loading_value)
    }
    val queueSummary = remember(activeRows) { activeRows.queueSummary() }
    val summaryText = listOfNotNull(
        queueSummary.active.takeIf { it > 0 }?.let {
            stringResource(R.string.dl_summary_active_fmt, it)
        },
        queueSummary.paused.takeIf { it > 0 }?.let {
            stringResource(R.string.dl_summary_paused_fmt, it)
        },
        queueSummary.blocked.takeIf { it > 0 }?.let {
            stringResource(R.string.dl_summary_blocked_fmt, it)
        },
        queueSummary.failed.takeIf { it > 0 }?.let {
            stringResource(R.string.dl_summary_failed_fmt, it)
        },
    ).joinToString(" · ")

    SettingsPage(contentPadding) {
        busyLabel?.let { label ->
            item(key = "busy") {
                EiCard(
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.S,
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        EiSpinner(
                            strokeWidth = 2.dp,
                            color = LocalEiExtraColors.current.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(EiSpace.S))
                        Text(
                            text = stringResource(label),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalEiExtraColors.current.muted,
                        )
                    }
                }
            }
        }
        item(key = "storage") {
            EiSectionCard(
                title = stringResource(R.string.dl_storage_title),
                description = stringResource(R.string.dl_storage_used_fmt, storageValue),
                contentPadding = PaddingValues(0.dp),
            ) {
                Column(modifier = Modifier.padding(EiSpace.L)) {
                    if (!usageLoaded) {
                        SkeletonBar(
                            modifier = Modifier.fillMaxWidth(),
                            height = 8.dp,
                        )
                    } else {
                        val barParts = nonEmptySlices.map { slice ->
                            "${stringResource(slice.labelRes)} ${formatBytes(slice.bytes, locale)}"
                        }
                        val barDescription = stringResource(
                            R.string.dl_storage_bar_cd,
                            barParts.joinToString(", "),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(EiRadius.Split))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                                .clearAndSetSemantics {
                                    contentDescription = barDescription
                                },
                        ) {
                            nonEmptySlices.forEach { slice ->
                                Box(
                                    modifier = Modifier
                                        .weight(slice.bytes.toFloat())
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(EiRadius.Split))
                                        .background(slice.color),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(EiSpace.M))
                    when {
                        !usageLoaded -> slices.forEach { StorageLegendRow(it, loading = true) }
                        nonEmptySlices.isEmpty() -> SettingsHint(
                            stringResource(R.string.dl_storage_empty),
                        )
                        else -> nonEmptySlices.forEach { StorageLegendRow(it) }
                    }
                }
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Settings,
                    title = stringResource(R.string.dl_storage_manage),
                    subtitle = stringResource(R.string.dl_storage_manage_sub),
                    onClick = onOpenStorage,
                )
            }
        }
        item(key = "preferences") {
            EiSectionCard(
                title = stringResource(R.string.dl_prefs_title),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.dl_prefs_wifi_only),
                    subtitle = stringResource(R.string.dl_prefs_wifi_only_desc),
                    checked = AppSettings.downloadWifiOnly,
                    onChange = { AppSettings.downloadWifiOnly = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.dl_prefs_charging_only),
                    subtitle = stringResource(R.string.dl_prefs_charging_only_desc),
                    checked = AppSettings.downloadChargingOnly,
                    onChange = { AppSettings.downloadChargingOnly = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_auto_download),
                    subtitle = stringResource(R.string.st_updates_auto_download_desc),
                    checked = AppSettings.libraryAutoDownload,
                    onChange = { AppSettings.libraryAutoDownload = it },
                )
            }
        }
        item(key = "downloads-list") {
            val focusManager = LocalFocusManager.current
            EiCard(contentPadding = PaddingValues(0.dp)) {
                Column(
                    modifier = Modifier.padding(
                        start = EiSpace.L,
                        end = EiSpace.L,
                        top = EiSpace.S,
                    ),
                ) {
                    EiSearchBar(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.dl_search_hint),
                        onClear = { query = "" },
                        onSearch = { focusManager.clearFocus() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ChipRail(
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.L,
                        vertical = EiSpace.S,
                    ),
                ) {
                    item(key = DlTab.Downloaded.name) {
                        EiFilterChip(
                            selected = tab == DlTab.Downloaded,
                            onClick = { tab = DlTab.Downloaded },
                            label = downloadedLabel,
                        )
                    }
                    item(key = DlTab.Queue.name) {
                        EiFilterChip(
                            selected = tab == DlTab.Queue,
                            onClick = { tab = DlTab.Queue },
                            label = queueLabel,
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                if (rowsLoaded && summaryText.isNotEmpty()) {
                    SettingsHint(
                        text = summaryText,
                        modifier = Modifier.padding(
                            horizontal = EiSpace.L,
                            vertical = EiSpace.S,
                        ),
                    )
                }
                if (rowsLoaded && tab == DlTab.Queue && shown.isNotEmpty()) {
                    val pauseIds = remember(activeRows) { activeRows.bulkPauseIds() }
                    val resumeIds = remember(activeRows) { activeRows.bulkResumeIds() }
                    val retryIds = remember(activeRows) { activeRows.bulkRetryIds() }
                    ChipRail(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.L,
                            vertical = EiSpace.Xxs,
                        ),
                    ) {
                        item(key = "bulk-pause") {
                            EiCompactButton(
                                label = stringResource(R.string.dl_bulk_pause_all),
                                icon = Icons.Filled.Pause,
                                enabled = pauseIds.isNotEmpty(),
                                onClick = {
                                    runBusy(R.string.loading_queueing) {
                                        pauseIds.forEach { runCatching { engine.pauseNow(it) } }
                                        refresh()
                                    }
                                },
                            )
                        }
                        item(key = "bulk-resume") {
                            EiCompactButton(
                                label = stringResource(R.string.dl_bulk_resume_all),
                                icon = Icons.Filled.PlayArrow,
                                enabled = resumeIds.isNotEmpty(),
                                onClick = {
                                    runBusy(R.string.loading_queueing) {
                                        resumeIds.forEach { runCatching { engine.resumeNow(it) } }
                                        refresh()
                                    }
                                },
                            )
                        }
                        item(key = "bulk-retry") {
                            EiCompactButton(
                                label = stringResource(R.string.dl_bulk_retry_all),
                                icon = Icons.Filled.Refresh,
                                enabled = retryIds.isNotEmpty(),
                                onClick = {
                                    runBusy(R.string.loading_queueing) {
                                        retryIds.forEach { runCatching { engine.retryNow(it) } }
                                        refresh()
                                    }
                                },
                            )
                        }
                        item(key = "bulk-cancel") {
                            EiCompactButton(
                                label = stringResource(R.string.dl_bulk_cancel_all),
                                icon = Icons.Filled.Close,
                                ink = MaterialTheme.colorScheme.error,
                                onClick = { pendingCancelAll = true },
                            )
                        }
                    }
                }
                if (rowsLoaded && shown.isNotEmpty()) {
                    ChipRail(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.L,
                            vertical = EiSpace.Xxs,
                        ),
                    ) {
                        listOf(
                            DownloadFilter.All to R.string.dl_filter_all,
                            DownloadFilter.Text to R.string.dl_filter_text,
                            DownloadFilter.Manga to R.string.dl_filter_manga,
                        ).forEach { (option, labelRes) ->
                            item(key = "filter-${option.name}") {
                                EiFilterChip(
                                    selected = filter == option,
                                    onClick = { filter = option },
                                    label = stringResource(labelRes),
                                )
                            }
                        }
                        item(key = "filter-gap") {
                            Spacer(modifier = Modifier.width(EiSpace.S))
                        }
                        listOf(
                            DownloadSort.Recent to R.string.dl_sort_recent,
                            DownloadSort.Title to R.string.dl_sort_title,
                            DownloadSort.Size to R.string.dl_sort_size,
                        ).forEach { (option, labelRes) ->
                            item(key = "sort-${option.name}") {
                                EiFilterChip(
                                    selected = sort == option,
                                    onClick = { sort = option },
                                    label = stringResource(labelRes),
                                )
                            }
                        }
                    }
                    if (summaryText.isEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
                when {
                    !rowsLoaded -> DownloadsSkeleton()
                    shown.isEmpty() -> {
                        val isDone = tab == DlTab.Downloaded
                        EiEmptyState(
                            title = stringResource(
                                if (isDone) R.string.dl_empty_done else R.string.dl_empty_active,
                            ),
                            description = stringResource(
                                if (isDone) {
                                    R.string.dl_empty_done_desc
                                } else {
                                    R.string.dl_empty_active_desc
                                },
                            ),
                            actionLabel = stringResource(R.string.dl_browse_library),
                            onAction = onOpenLibrary,
                            modifier = Modifier.padding(EiSpace.L),
                        )
                    }
                    visibleRows.isEmpty() -> EiEmptyState(
                        title = stringResource(R.string.dl_filter_empty),
                        actionLabel = stringResource(R.string.dl_filter_clear),
                        onAction = {
                            query = ""
                            filter = DownloadFilter.All
                        },
                        modifier = Modifier.padding(EiSpace.L),
                    )
                    tab == DlTab.Downloaded -> {
                        visibleRows.forEachIndexed { index, row ->
                            if (index > 0) EiRowDivider()
                            androidx.compose.runtime.key(row.bookId) {
                                WorkRow(
                                    work = row,
                                    translation = translationSummaries[row.bookId]
                                        ?: TranslationQueueSummary(),
                                    onClick = { onOpenBook(row.bookUrl) },
                                    onMore = { actionsFor = row },
                                )
                            }
                        }
                    }
                    else -> {
                        visibleRows.forEachIndexed { index, row ->
                            if (index > 0) EiRowDivider()
                            androidx.compose.runtime.key(row.bookId) {
                                QueueRow(
                                    work = row,
                                    translation = translationSummaries[row.bookId]
                                        ?: TranslationQueueSummary(),
                                    onClick = { onOpenBook(row.bookUrl) },
                                    onPause = { engine.pause(row.bookId); refresh() },
                                    onResume = { engine.resume(row.bookId); refresh() },
                                    onRetry = { engine.retry(row.bookId); refresh() },
                                    onCancel = { pendingCancel = row },
                                    onOpenSource = { onOpenSource(row.bookId, row.bookUrl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    actionsFor?.let { work ->
        DownloadActionsSheet(
            work = work,
            onDelete = {
                actionsFor = null
                pendingDelete = work
            },
            onDownloadAll = {
                actionsFor = null
                runBusy(R.string.loading_queueing) {
                    val result = engine.enqueueNow(work.bookUrl, null)
                    toast(
                        if (result.queued > 0) R.string.dl_toast_queued else R.string.book_dl_nothing_new,
                        result.queued,
                    )
                    refresh()
                }
            },
            onMoreChapters = {
                actionsFor = null
                runBusy(R.string.loading_queueing) {
                    val result = engine.enqueueNext100Now(work.bookUrl)
                    toast(
                        if (result.queued > 0) {
                            R.string.dl_toast_more_chapters
                        } else {
                            R.string.book_dl_nothing_new
                        },
                        result.queued,
                    )
                    refresh()
                }
            },
            onDownloadAndTranslate = {
                actionsFor = null
                runBusy(R.string.loading_queueing) {
                    val result = engine.enqueueNow(work.bookUrl, null, translateAfter = true)
                    when {
                        !result.translationConfigured ->
                            toast(R.string.book_translate_not_configured)
                        result.queued > 0 -> toast(R.string.dl_toast_queued, result.queued)
                        result.translationsQueued > 0 -> toast(
                            R.string.book_dl_translate_queued_fmt,
                            result.translationsQueued,
                        )
                        result.translationsAlreadyQueued > 0 -> toast(
                            R.string.book_dl_translate_pending_fmt,
                            result.translationsAlreadyQueued,
                        )
                        else -> toast(R.string.book_dl_nothing_new)
                    }
                    refresh()
                }
            },
            onRetry = {
                actionsFor = null
                runBusy(R.string.loading_queueing) {
                    engine.retry(work.bookId)
                    refresh()
                }
            },
            onOpenSource = {
                actionsFor = null
                if (work.bookUrl.isNotBlank()) onOpenSource(work.bookId, work.bookUrl)
            },
            onManageChapters = {
                actionsFor = null
                manageFor = work
            },
            onClose = { actionsFor = null },
        )
    }

    // Destructive actions confirm first, in the same sheet standard as
    // Settings -> Data and storage.
    pendingDelete?.let { work ->
        AppBottomSheet(
            title = work.title,
            description = stringResource(R.string.dl_confirm_delete_desc),
            onClose = { pendingDelete = null },
            doneLabel = stringResource(R.string.dl_action_delete),
            doneDanger = true,
            onDone = {
                pendingDelete = null
                runBusy(R.string.loading_deleting) {
                    engine.deleteNow(work.bookId)
                    toast(R.string.dl_toast_deleted)
                    refresh()
                }
            },
        ) {
            // No extra content: title + description carry the warning.
        }
    }

    pendingCancel?.let { work ->
        AppBottomSheet(
            title = work.title,
            description = stringResource(R.string.dl_confirm_cancel_desc),
            onClose = { pendingCancel = null },
            closeLabel = stringResource(R.string.st_cancel),
            doneLabel = stringResource(R.string.dl_action_stop),
            doneDanger = true,
            onDone = {
                pendingCancel = null
                engine.cancel(work.bookId)
                refresh()
            },
        ) {
            // No extra content: title + description carry the warning.
        }
    }

    if (pendingCancelAll) {
        AppBottomSheet(
            title = stringResource(R.string.dl_bulk_cancel_all),
            description = stringResource(R.string.dl_confirm_cancel_all_desc),
            onClose = { pendingCancelAll = false },
            closeLabel = stringResource(R.string.st_cancel),
            doneLabel = stringResource(R.string.dl_action_stop),
            doneDanger = true,
            onDone = {
                pendingCancelAll = false
                val ids = activeRows.map { it.bookId }
                runBusy(R.string.loading_queueing) {
                    ids.forEach { runCatching { engine.cancelNow(it) } }
                    refresh()
                }
            },
        ) {
            // No extra content: title + description carry the warning.
        }
    }

    manageFor?.let { work ->
        ManageChaptersSheet(
            work = work,
            onClose = {
                manageFor = null
                refresh()
            },
        )
    }

}

@Composable
private fun StorageLegendRow(slice: StorageSlice, loading: Boolean = false) {
    val extra = LocalEiExtraColors.current
    val locale = LocalEiLocale.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .defaultMinSize(minHeight = 26.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(slice.color),
        )
        Spacer(modifier = Modifier.width(EiSpace.S))
        Text(
            text = stringResource(slice.labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (loading) {
            SkeletonBar(modifier = Modifier.width(40.dp), height = 10.dp)
        } else {
            Text(
                text = formatBytes(slice.bytes, locale),
                style = MaterialTheme.typography.labelSmall,
                color = extra.muted,
            )
        }
    }
}

@Composable
private fun WorkRow(
    work: DownloadBookUi,
    translation: TranslationQueueSummary,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 88.dp)
            .padding(start = EiSpace.L, end = EiSpace.Xs, top = EiSpace.S, bottom = EiSpace.S),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        BookCover(
            title = work.title,
            corner = EiRadius.Cover,
            coverUrl = work.coverUrl,
            modifier = Modifier
                .width(40.dp)
                .aspectRatio(1f / 1.45f),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = work.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (work.sizeBytes > 0L) {
                    stringResource(
                        R.string.dl_work_chapters_size_fmt,
                        work.downloaded,
                        work.chapterCount,
                        formatBytes(work.sizeBytes, LocalEiLocale.current),
                    )
                } else {
                    stringResource(
                        R.string.dl_work_chapters_fmt,
                        work.downloaded,
                        work.chapterCount,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TranslationQueueLine(translation)
        }
        EiIconButton(
            icon = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.dl_more_cd),
            onClick = onMore,
            tint = extra.muted,
        )
    }
}

@Composable
private fun QueueRow(
    work: DownloadBookUi,
    translation: TranslationQueueSummary,
    onClick: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val status = when (work.state) {
        DownloadState.QUEUED -> stringResource(R.string.dl_status_queued)
        DownloadState.RUNNING -> stringResource(
            R.string.dl_status_downloading_fmt,
            (work.progress * 100).roundToInt(),
        )
        DownloadState.PAUSED -> stringResource(R.string.dl_status_paused)
        DownloadState.FAILED -> stringResource(
            R.string.dl_status_failed_fmt,
            work.error ?: stringResource(R.string.dl_status_cancelled),
        )
        DownloadState.NEEDS_SOURCE_ACTION -> stringResource(
            R.string.dl_status_source_action_fmt,
            work.error ?: stringResource(R.string.dl_status_source_action),
        )
        DownloadState.WAITING_NETWORK -> stringResource(
            R.string.dl_status_waiting_network_fmt,
            work.error ?: stringResource(R.string.dl_status_waiting_network),
        )
        DownloadState.COMPLETED -> stringResource(R.string.dl_status_completed)
        DownloadState.CANCELLED -> stringResource(R.string.dl_status_cancelled)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 88.dp)
            .padding(start = EiSpace.L, end = EiSpace.Xs, top = EiSpace.S, bottom = EiSpace.S),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
    ) {
        BookCover(
            title = work.title,
            corner = EiRadius.Cover,
            coverUrl = work.coverUrl,
            modifier = Modifier
                .width(40.dp)
                .aspectRatio(1f / 1.45f),
        )
        Spacer(modifier = Modifier.width(EiSpace.Xs))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = work.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.dl_book_progress_fmt,
                    work.completedTasks,
                    work.taskCount,
                    (work.progress * 100).roundToInt(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            EiLinearProgress(
                progress = { work.progress },
                color = if (work.state == DownloadState.PAUSED) extra.muted else extra.accent,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(EiSpace.Xxs))
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = if (work.isFailed || work.isNeedsSourceAction) {
                    MaterialTheme.colorScheme.error
                } else {
                    extra.muted
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TranslationQueueLine(translation)
        }
        if (work.isFailed || work.isNeedsSourceAction || work.isWaitingNetwork) {
            if (work.isNeedsSourceAction && work.bookUrl.isNotBlank()) {
                EiIconButton(
                    icon = Icons.Filled.Public,
                    contentDescription = stringResource(R.string.dl_action_open_source),
                    onClick = onOpenSource,
                    tint = extra.accent,
                    iconSize = 20.dp,
                )
            }
            EiIconButton(
                icon = Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.dl_action_retry),
                onClick = onRetry,
                tint = extra.accent,
                iconSize = 20.dp,
            )
            if (work.isWaitingNetwork) {
                EiIconButton(
                    icon = Icons.Filled.Pause,
                    contentDescription = stringResource(R.string.dl_queue_pause_cd),
                    onClick = onPause,
                    tint = extra.accent,
                    iconSize = 20.dp,
                )
            }
        } else {
            EiIconButton(
                icon = if (work.state == DownloadState.PAUSED) {
                        Icons.Filled.PlayArrow
                    } else {
                        Icons.Filled.Pause
                    },
                contentDescription = stringResource(
                        if (work.state == DownloadState.PAUSED) {
                            R.string.dl_queue_resume_cd
                        } else {
                            R.string.dl_queue_pause_cd
                        },
                    ),
                onClick = if (work.state == DownloadState.PAUSED) onResume else onPause,
                tint = extra.accent,
                iconSize = 20.dp,
            )
        }
        EiIconButton(
            icon = Icons.Filled.Close,
            contentDescription = stringResource(R.string.dl_cancel_cd),
            onClick = onCancel,
            tint = extra.muted,
            iconSize = 18.dp,
        )
    }
}

@Composable
private fun TranslationQueueLine(summary: TranslationQueueSummary) {
    if (summary.total == 0) return
    val extra = LocalEiExtraColors.current
    Text(
        text = when {
            summary.failed > 0 && summary.pending > 0 ->
                stringResource(
                    R.string.dl_translation_queue_fmt,
                    summary.pending,
                    summary.failed,
                )
            summary.failed > 0 -> stringResource(R.string.dl_translation_failed_fmt, summary.failed)
            else -> stringResource(R.string.dl_translation_pending_fmt, summary.pending)
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (summary.failed > 0) MaterialTheme.colorScheme.error else extra.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DownloadActionsSheet(
    work: DownloadBookUi,
    onDelete: () -> Unit,
    onDownloadAll: () -> Unit,
    onMoreChapters: () -> Unit,
    onDownloadAndTranslate: () -> Unit,
    onRetry: () -> Unit,
    onOpenSource: () -> Unit,
    onManageChapters: () -> Unit,
    onClose: () -> Unit,
) {
    AppBottomSheet(
        title = work.title,
        description = stringResource(
            R.string.dl_work_chapters_fmt,
            work.downloaded,
            work.chapterCount,
        ),
        onClose = onClose,
    ) {
        if (work.isFailed || work.isNeedsSourceAction || work.isWaitingNetwork) {
            if (work.isNeedsSourceAction && work.bookUrl.isNotBlank()) {
                EiActionRow(
                    icon = Icons.Filled.Public,
                    title = stringResource(R.string.dl_action_open_source),
                    subtitle = work.error.orEmpty(),
                    onClick = onOpenSource,
                )
                EiRowDivider()
            }
            EiActionRow(
                icon = Icons.Filled.Refresh,
                title = stringResource(R.string.dl_action_retry),
                subtitle = work.error.orEmpty(),
                onClick = onRetry,
            )
            EiRowDivider()
        }
        if (work.downloaded < work.chapterCount) {
            EiActionRow(
                icon = Icons.Filled.Download,
                title = stringResource(R.string.dl_action_download_all),
                subtitle = stringResource(R.string.dl_action_download_all_sub),
                onClick = onDownloadAll,
            )
            EiRowDivider()
            EiActionRow(
                icon = Icons.Filled.Add,
                title = stringResource(R.string.dl_action_more_chapters),
                subtitle = stringResource(R.string.dl_action_more_chapters_sub),
                onClick = onMoreChapters,
            )
            EiRowDivider()
            EiActionRow(
                icon = Icons.Filled.Translate,
                title = stringResource(R.string.book_dl_and_translate),
                subtitle = stringResource(R.string.book_dl_and_translate_desc),
                onClick = onDownloadAndTranslate,
            )
            EiRowDivider()
        }
        EiActionRow(
            icon = Icons.Filled.LibraryBooks,
            title = stringResource(R.string.dl_manage_chapters),
            subtitle = stringResource(R.string.dl_manage_chapters_sub),
            onClick = onManageChapters,
        )
        EiRowDivider()
        EiActionRow(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.dl_action_delete),
            subtitle = stringResource(R.string.dl_action_delete_sub),
            destructive = true,
            onClick = onDelete,
        )
    }
}

@Composable
private fun ManageChaptersSheet(
    work: DownloadBookUi,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val app = context.applicationContext as EiApp
    val repository = app.libraryRepository
    val engine = app.downloadEngine
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<ChapterManagerRow>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(work.bookId, reloadTick) {
        rows = runCatching {
            chapterManagerRows(
                repository.chapters(work.bookId),
                repository.chapterStatusSnapshot(work.bookId),
            )
        }.getOrDefault(emptyList())
    }

    fun download(row: ChapterManagerRow) {
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching { engine.enqueueNow(work.bookUrl, listOf(row.index)) }
            busy = false
            val queued = result.getOrNull()?.queued ?: 0
            Toast.makeText(
                context,
                resources.getString(
                    if (queued > 0) R.string.dl_toast_queued else R.string.book_dl_nothing_new,
                    queued,
                ),
                Toast.LENGTH_SHORT,
            ).show()
            reloadTick++
        }
    }

    fun delete(row: ChapterManagerRow) {
        if (busy) return
        busy = true
        scope.launch {
            val result = runCatching { engine.deleteChaptersNow(work.bookUrl, setOf(row.index)) }
            busy = false
            if ((result.getOrNull()?.deleted ?: 0) > 0 || result.isFailure) {
                Toast.makeText(context, resources.getString(R.string.dl_toast_deleted), Toast.LENGTH_SHORT)
                    .show()
            }
            reloadTick++
        }
    }

    AppBottomSheet(
        title = stringResource(R.string.dl_manage_chapters),
        description = work.title,
        onClose = onClose,
        contentScrollable = false,
    ) {
        val loaded = rows
        when {
            loaded == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(EiSpace.Xl),
                contentAlignment = Alignment.Center,
            ) {
                EiSpinner(
                    strokeWidth = 2.dp,
                    color = LocalEiExtraColors.current.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            loaded.isEmpty() -> SettingsHint(
                text = stringResource(R.string.dl_manage_empty),
                modifier = Modifier.padding(EiSpace.L),
            )
            else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(loaded, key = { it.index }) { row ->
                    ChapterManagerRowItem(
                        row = row,
                        busy = busy,
                        onDownload = { download(row) },
                        onDelete = { delete(row) },
                    )
                    EiRowDivider()
                }
            }
        }
    }
}

@Composable
private fun ChapterManagerRowItem(
    row: ChapterManagerRow,
    busy: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val locale = LocalEiLocale.current
    val status = when (row.state) {
        null -> stringResource(R.string.dl_chapter_not_downloaded)
        DownloadState.QUEUED -> stringResource(R.string.dl_status_queued)
        DownloadState.RUNNING -> stringResource(
            R.string.dl_status_downloading_fmt,
            (row.progress * 100).roundToInt(),
        )
        DownloadState.PAUSED -> stringResource(R.string.dl_status_paused)
        DownloadState.FAILED -> stringResource(R.string.dl_notification_failed)
        DownloadState.NEEDS_SOURCE_ACTION -> stringResource(R.string.dl_status_source_action)
        DownloadState.WAITING_NETWORK -> stringResource(R.string.dl_status_waiting_network)
        DownloadState.COMPLETED -> stringResource(R.string.dl_status_completed)
        DownloadState.CANCELLED -> stringResource(R.string.dl_status_cancelled)
    }
    val subtitle = if (row.sizeBytes > 0L) {
        stringResource(
            R.string.dl_chapter_status_size_fmt,
            status,
            formatBytes(row.sizeBytes, locale),
        )
    } else {
        status
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(start = EiSpace.L, end = EiSpace.Xs, top = EiSpace.S, bottom = EiSpace.S),
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (row.hasOutputOrWork) {
            EiIconButton(
                icon = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.dl_chapter_delete_cd),
                onClick = onDelete,
                enabled = !busy,
                tint = extra.muted,
                iconSize = 18.dp,
            )
        } else {
            EiIconButton(
                icon = Icons.Filled.Download,
                contentDescription = stringResource(R.string.dl_chapter_download_cd),
                onClick = onDownload,
                enabled = !busy,
                tint = extra.accent,
                iconSize = 20.dp,
            )
        }
    }
}

// First Room load: three row skeletons in the real list geometry, so the
// "nothing downloaded" message never flashes before data arrives.
@Composable
private fun DownloadsSkeleton() {
    Column {
        repeat(3) { index ->
            if (index > 0) EiRowDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 88.dp)
                    .padding(start = EiSpace.L, end = EiSpace.L, top = EiSpace.S, bottom = EiSpace.S),
                horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            ) {
                SkeletonBar(modifier = Modifier.width(40.dp), height = 58.dp)
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBar(modifier = Modifier.fillMaxWidth(0.65f), height = 12.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    SkeletonBar(modifier = Modifier.fillMaxWidth(0.4f), height = 10.dp)
                }
            }
        }
    }
}

