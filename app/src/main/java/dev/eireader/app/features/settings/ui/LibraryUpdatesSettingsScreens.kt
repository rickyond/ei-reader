package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eireader.app.BuildConfig
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.app.features.settings.backup.BackupNotifications
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChoiceOption
import dev.eireader.uikit.ChoiceSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsInfoRow
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.uikit.EiLinearProgress
import dev.eireader.app.features.library.data.LibraryUpdateNotifications
import dev.eireader.app.features.library.data.LibraryUpdateScheduler
import dev.eireader.app.features.library.data.LibraryUpdateStatus
import dev.eireader.app.features.library.data.UpdateProgress
import dev.eireader.app.features.library.domain.LibraryUpdateScope
import dev.eireader.app.features.updates.data.AppUpdateScheduler
import dev.eireader.app.features.dashboard.ui.formatRemaining
import dev.eireader.app.features.dashboard.ui.isCharging
import dev.eireader.app.features.dashboard.ui.showWaitingForCharging
import dev.eireader.app.features.settings.ui.uiLocale
import dev.eireader.app.core.relativeTimeLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.eireader.app.design.components.CardStylePicker
import dev.eireader.app.design.components.cardStyleLabel
import dev.eireader.app.design.components.toPreset
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.LibraryDefaultShelf
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.SortDirection
import dev.eireader.app.features.library.domain.defaultDirection
import dev.eireader.uikit.EiBookCard
import dev.eireader.uikit.EiContentKind
import dev.eireader.uikit.EiSpace
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.updates.data.AppReleaseFetch
import dev.eireader.app.features.updates.data.AppUpdateChecker
import dev.eireader.app.features.updates.data.AppUpdateResult
import dev.eireader.uikit.EiSpinner

// Library: how the library and catalogues lay out their books. These keys are
// shared by the library and the catalogue grids (BOOKS_GRID_COLUMNS applies to
// both). Values are stored; the screens read them once the data layer lands.
@Composable
fun LibrarySettingsScreen(contentPadding: PaddingValues) {
    var layoutSheet by remember { mutableStateOf(false) }
    var presetSheet by remember { mutableStateOf(false) }
    var cardStyleSheet by remember { mutableStateOf(false) }
    var sortSheet by remember { mutableStateOf(false) }
    var directionSheet by remember { mutableStateOf(false) }
    var shelfSheet by remember { mutableStateOf(false) }
    var orderSheet by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    val s = AppSettings

    SettingsPage(contentPadding) {
        item(key = "grid") {
            EiSectionCard(
                title = stringResource(R.string.st_library_grid),
                description = stringResource(R.string.st_library_grid_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_library_preset),
                    subtitle = stringResource(R.string.st_library_preset_desc),
                    value = stringResource(libraryPresetLabelRes(s.listLayout, s.gridColumns, s.cardStyle)),
                    onClick = { presetSheet = true },
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_library_layout),
                    value = stringResource(
                        if (s.listLayout == "grid") R.string.st_layout_grid else R.string.st_layout_list,
                    ),
                    onClick = { layoutSheet = true },
                )
                EiRowDivider()
                if (s.listLayout == "grid") {
                    SettingsSliderRow(
                        title = stringResource(R.string.st_library_columns),
                        subtitle = stringResource(R.string.st_library_columns_desc),
                        valueText = s.gridColumns.toString(),
                        value = s.gridColumns.toFloat(),
                        range = 2f..6f,
                        steps = 3,
                        onChange = { s.gridColumns = it.toInt() },
                    )
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.card_style_title),
                        subtitle = stringResource(R.string.card_style_desc),
                        value = cardStyleLabel(s.cardStyle),
                        onClick = { cardStyleSheet = true },
                    )
                    EiRowDivider()
                    LibraryLayoutPreview(
                        columns = s.gridColumns,
                        cardStyle = s.cardStyle,
                        modifier = Modifier.padding(EiSpace.L),
                    )
                } else {
                    SettingsHint(stringResource(R.string.lib_list_note))
                }
            }
        }
        item(key = "continue") {
            EiSectionCard(
                title = stringResource(R.string.lib_section_continue),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.lib_continue_card_show),
                    subtitle = stringResource(R.string.lib_continue_card_hint),
                    checked = s.libraryShowContinue,
                    onChange = { s.libraryShowContinue = it },
                )
            }
        }
        item(key = "badges") {
            EiSectionCard(
                title = stringResource(R.string.st_library_badges),
                description = stringResource(R.string.st_library_badges_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_library_show_progress),
                    checked = s.libraryCardProgress,
                    onChange = { s.libraryCardProgress = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_library_show_source),
                    checked = s.libraryCardSource,
                    onChange = { s.libraryCardSource = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_library_show_downloaded),
                    checked = s.libraryCardDownloaded,
                    onChange = { s.libraryCardDownloaded = it },
                )
            }
        }
        item(key = "sort") {
            EiSectionCard(
                title = stringResource(R.string.lib_sort_title),
                description = stringResource(R.string.lib_sort_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.lib_section_sort),
                    value = stringResource(librarySortLabelRes(s.librarySort)),
                    onClick = { sortSheet = true },
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_library_sort_direction),
                    value = stringResource(
                        if (s.librarySortDir == SortDirection.Asc) {
                            R.string.st_sort_ascending
                        } else {
                            R.string.st_sort_descending
                        },
                    ),
                    onClick = { directionSheet = true },
                )
            }
        }
        item(key = "chapters") {
            EiSectionCard(
                title = stringResource(R.string.st_library_chapters),
                description = stringResource(R.string.st_library_chapters_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_library_chapter_order),
                    value = stringResource(
                        if (s.newestFirst) R.string.st_order_newest else R.string.st_order_oldest,
                    ),
                    onClick = { orderSheet = true },
                )
            }
        }
        item(key = "shelf") {
            EiSectionCard(
                title = stringResource(R.string.st_library_default_shelf),
                description = stringResource(R.string.st_library_default_shelf_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_library_open_shelf),
                    value = stringResource(libraryDefaultShelfLabelRes(s.libraryDefaultShelf)),
                    onClick = { shelfSheet = true },
                )
            }
        }
        item(key = "reset") {
            EiSectionCard(
                title = stringResource(R.string.st_reset),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_reset_defaults),
                    value = "",
                    onClick = { resetConfirm = true },
                )
            }
        }
    }

    if (presetSheet) {
        val current = LibraryPreset.entries.firstOrNull {
            s.listLayout == "grid" && it.columns == s.gridColumns && it.style == s.cardStyle
        }
        ChoiceSheet(
            title = stringResource(R.string.st_library_preset),
            description = stringResource(R.string.st_library_preset_desc),
            options = LibraryPreset.entries.map {
                ChoiceOption<LibraryPreset?>(it, stringResource(it.labelRes))
            },
            selected = current,
            onSelect = { preset ->
                if (preset != null) {
                    s.listLayout = "grid"
                    s.gridColumns = preset.columns
                    s.cardStyle = preset.style
                }
            },
            onClose = { presetSheet = false },
        )
    }
    if (shelfSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_library_open_shelf),
            description = stringResource(R.string.st_library_default_shelf_desc),
            options = LibraryDefaultShelf.entries.map {
                ChoiceOption(it, stringResource(libraryDefaultShelfLabelRes(it)))
            },
            selected = s.libraryDefaultShelf,
            onSelect = { s.libraryDefaultShelf = it },
            onClose = { shelfSheet = false },
        )
    }
    if (layoutSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_library_layout),
            description = stringResource(R.string.st_library_layout_desc),
            options = listOf(
                ChoiceOption("grid", stringResource(R.string.st_layout_grid)),
                ChoiceOption("list", stringResource(R.string.st_layout_list)),
            ),
            selected = s.listLayout,
            onSelect = { s.listLayout = it },
            onClose = { layoutSheet = false },
        )
    }
    if (cardStyleSheet) {
        AppBottomSheet(
            title = stringResource(R.string.card_style_title),
            description = stringResource(R.string.card_style_desc),
            onClose = { cardStyleSheet = false },
        ) {
            CardStylePicker(
                current = s.cardStyle,
                onSelect = { s.cardStyle = it },
            )
        }
    }
    if (orderSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_library_chapter_order),
            description = stringResource(R.string.st_library_chapter_order_desc),
            options = listOf(
                ChoiceOption(true, stringResource(R.string.st_order_newest)),
                ChoiceOption(false, stringResource(R.string.st_order_oldest)),
            ),
            selected = s.newestFirst,
            onSelect = { s.newestFirst = it },
            onClose = { orderSheet = false },
        )
    }
    if (resetConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_reset_library_title),
            description = stringResource(R.string.st_reset_library_desc),
            onClose = { resetConfirm = false },
            doneLabel = stringResource(R.string.st_reset_defaults),
            doneDanger = true,
            closeLabel = stringResource(R.string.st_cancel),
            onDone = {
                resetConfirm = false
                AppSettings.resetLibraryDefaults()
            },
            content = {},
        )
    }
    if (sortSheet) {
        ChoiceSheet(
            title = stringResource(R.string.lib_sort_title),
            description = stringResource(R.string.lib_sort_desc),
            options = LibrarySort.entries.map {
                ChoiceOption(it, stringResource(librarySortLabelRes(it)))
            },
            selected = s.librarySort,
            onSelect = {
                s.librarySort = it
                s.librarySortDir = it.defaultDirection()
            },
            onClose = { sortSheet = false },
        )
    }
    if (directionSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_library_sort_direction),
            description = stringResource(R.string.st_library_sort_direction_desc),
            options = listOf(
                ChoiceOption(SortDirection.Asc, stringResource(R.string.st_sort_ascending)),
                ChoiceOption(SortDirection.Desc, stringResource(R.string.st_sort_descending)),
            ),
            selected = s.librarySortDir,
            onSelect = { s.librarySortDir = it },
            onClose = { directionSheet = false },
        )
    }
}

@StringRes
internal fun librarySortLabelRes(sort: LibrarySort): Int = when (sort) {
    LibrarySort.LastRead -> R.string.lib_sort_last_read
    LibrarySort.Title -> R.string.lib_sort_name
    LibrarySort.Unread -> R.string.lib_sort_unread
    LibrarySort.LastUpdate -> R.string.lib_sort_updated
    LibrarySort.Added -> R.string.lib_sort_added
}

private enum class LibraryPreset(
    val columns: Int,
    val style: CardStyle,
    @StringRes val labelRes: Int,
) {
    Compact(4, CardStyle.OnCover, R.string.st_library_preset_compact),
    Comfortable(3, CardStyle.Mat, R.string.st_library_preset_comfortable),
    Large(2, CardStyle.Above, R.string.st_library_preset_large),
}

@StringRes
internal fun libraryPresetLabelRes(layout: String, columns: Int, style: CardStyle): Int {
    val match = if (layout == "grid") {
        LibraryPreset.entries.firstOrNull { it.columns == columns && it.style == style }
    } else {
        null
    }
    return match?.labelRes ?: R.string.st_library_preset_custom
}

@StringRes
internal fun libraryDefaultShelfLabelRes(shelf: LibraryDefaultShelf): Int = when (shelf) {
    LibraryDefaultShelf.All -> R.string.lib_all
    LibraryDefaultShelf.Reading -> R.string.shelf_system_reading
    LibraryDefaultShelf.Unread -> R.string.lib_smart_unread
    LibraryDefaultShelf.Updates -> R.string.lib_smart_updates
}

// Live sample of the chosen grid; decorative, the rows above already state
// the values, so it is hidden from accessibility.
@Composable
private fun LibraryLayoutPreview(
    columns: Int,
    cardStyle: CardStyle,
    modifier: Modifier = Modifier,
) {
    val count = columns.coerceIn(2, 6)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
    ) {
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
            ) {
                repeat(count) {
                    EiBookCard(
                        preset = cardStyle.toPreset(),
                        title = stringResource(R.string.card_preview_title),
                        source = stringResource(R.string.card_preview_source),
                        kind = EiContentKind.Novel,
                        onClick = {},
                        contentTypeDescription = "",
                        updateDescription = "",
                        selectionDescription = "",
                        modifier = Modifier.weight(1f),
                        cover = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                                MaterialTheme.colorScheme.surfaceVariant,
                                            ),
                                        ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.card_preview_title)
                                        .firstOrNull()?.uppercase() ?: "A",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
// Updates: the app's own update check and the periodic library update.
// Intervals are our menu (on launch / 12 h / 24 h / 72 h / week): nothing
// faster than 12 h, Doze would smear it anyway.
fun UpdatesSettingsScreen(
    contentPadding: PaddingValues,
    onOpenUpdates: () -> Unit = {},
) {
    val s = AppSettings
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as EiApp }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val libraryStatus by LibraryUpdateScheduler.status.collectAsState()
    val sourceHealth by LibraryUpdateScheduler.sourceHealth.collectAsState()
    val installedPlugins by app.pluginGraph.installed.collectAsState()
    var intervalSheet by remember { mutableStateOf(false) }
    var scopeSheet by remember { mutableStateOf(false) }
    // 0 = quiet start, 1 = quiet end, null = sheet closed.
    var quietHourSheet by remember { mutableStateOf<Int?>(null) }
    var checkOpen by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var retryingSource by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<UpdateProgress?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notificationsAllowed by remember {
        mutableStateOf(BackupNotifications.canPostNotifications(context))
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted || BackupNotifications.canPostNotifications(context)
        if (notificationsAllowed) LibraryUpdateNotifications.reschedulePendingDigest(context)
    }
    val appUpdateFetch = remember(context) {
        AppReleaseFetch { url, headers, timeoutMs ->
            app.pluginGraph.fetchRemote(url, headers, timeoutMs, followRedirects = true)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = BackupNotifications.canPostNotifications(context)
                if (notificationsAllowed) LibraryUpdateNotifications.reschedulePendingDigest(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            now = System.currentTimeMillis()
        }
    }

    fun runLibraryCheck() {
        if (refreshing) return
        refreshing = true
        progress = null
        scope.launch {
            try {
                val summary = app.libraryUpdateService.checkAll { p -> progress = p }
                AppSettings.libraryLastRunFailed = summary.failed > 0
                LibraryUpdateScheduler.recordRun(summary)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppSettings.libraryLastRunFailed = true
            } finally {
                AppSettings.libraryLastRunAt = System.currentTimeMillis()
                now = AppSettings.libraryLastRunAt
                refreshing = false
                progress = null
            }
        }
    }

    fun retrySource(sourceId: String) {
        if (retryingSource != null) return
        retryingSource = sourceId
        scope.launch {
            try {
                val summary = app.libraryUpdateService.checkSource(sourceId)
                AppSettings.libraryLastRunFailed = summary.failed > 0
                LibraryUpdateScheduler.recordRun(summary)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                AppSettings.libraryLastRunFailed = true
                LibraryUpdateScheduler.recordFailure(t.message)
                AppSettings.libraryLastRunAt = System.currentTimeMillis()
                now = AppSettings.libraryLastRunAt
            } finally {
                retryingSource = null
                now = System.currentTimeMillis()
            }
        }
    }

    // Immediate reschedule on every change; the debounced settings writer also
    // syncs, but the user should not wait for it.
    LaunchedEffect(
        s.appUpdateCheck,
        s.libraryAutoUpdate,
        s.libraryIntervalHours,
        s.updateWifiOnly,
        s.updateWhileCharging,
    ) {
        val settings = AppSettings.persistedSnapshot()
        LibraryUpdateScheduler.sync(context, settings)
        AppUpdateScheduler.sync(context, settings)
    }

    SettingsPage(contentPadding) {
        item(key = "app") {
            EiSectionCard(
                title = stringResource(R.string.st_updates_app),
                description = stringResource(R.string.st_updates_app_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsInfoRow(
                    title = stringResource(R.string.st_about_version),
                    value = BuildConfig.VERSION_NAME,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_app_auto),
                    subtitle = stringResource(R.string.st_updates_app_auto_desc),
                    checked = s.appUpdateCheck,
                    onChange = { s.appUpdateCheck = it },
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_check_now),
                    value = "",
                    onClick = { checkOpen = true },
                )
                SettingsHint(
                    relativeRunLabel(s.appUpdateLastCheckedAt, now)?.let {
                        stringResource(R.string.st_updates_app_last_check_fmt, it)
                    } ?: stringResource(R.string.st_updates_app_never_checked),
                )
            }
        }
        item(key = "library") {
            val lastRunAt = s.libraryLastRunAt
            val intervalMs = s.libraryIntervalHours * 3_600_000L
            val nextAt = if (s.libraryAutoUpdate && s.libraryIntervalHours > 0) {
                (if (lastRunAt > 0L) lastRunAt else now) + intervalMs
            } else {
                0L
            }
            val relativeLast = relativeRunLabel(lastRunAt, now)
            val relativeLastText = relativeLast?.let {
                stringResource(R.string.updates_last_run_fmt, it)
            } ?: stringResource(R.string.updates_never_run)
            val summaryText = if (lastRunAt > 0L) {
                stringResource(
                    R.string.st_updates_last_summary_fmt,
                    s.libraryLastChecked,
                    s.libraryLastUpdated,
                    s.libraryLastFailed,
                    s.libraryLastSkipped,
                )
            } else {
                null
            }
            val statusErrorText = if (libraryStatus is LibraryUpdateStatus.Error) {
                stringResource(R.string.st_updates_status_error)
            } else {
                null
            }
            val runErrorText = if (s.libraryLastRunFailed) {
                stringResource(R.string.updates_error_desc)
            } else {
                null
            }
            val nextText = when {
                !s.libraryAutoUpdate -> stringResource(R.string.updates_auto_off)
                s.libraryIntervalHours <= 0 || nextAt <= 0L -> stringResource(R.string.updates_next_launch)
                showWaitingForCharging(
                    autoUpdate = s.libraryAutoUpdate,
                    intervalHours = s.libraryIntervalHours,
                    nextAt = nextAt,
                    now = now,
                    requiresCharging = s.updateWhileCharging,
                    charging = isCharging(context),
                ) -> stringResource(R.string.updates_next_charging)
                nextAt <= now -> stringResource(R.string.updates_next_soon)
                else -> stringResource(R.string.updates_next_fmt, formatRemaining(nextAt - now))
            }
            val statusDescription = listOfNotNull(
                relativeLastText,
                summaryText,
                nextText,
                statusErrorText,
                runErrorText,
            ).joinToString(". ")
            EiSectionCard(
                title = stringResource(R.string.st_updates_library),
                description = stringResource(R.string.st_updates_library_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_library_auto),
                    checked = s.libraryAutoUpdate,
                    onChange = { s.libraryAutoUpdate = it },
                )
                EiRowDivider()
                Column(
                    modifier = Modifier.padding(horizontal = EiSpace.L, vertical = EiSpace.S),
                    verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                ) {
                    EiButton(
                        onClick = ::runLibraryCheck,
                        style = EiButtonStyle.Primary,
                        busy = refreshing,
                        busyDescription = stringResource(R.string.st_updates_checking),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.updates_check_now))
                    }
                    if (refreshing) {
                        val current = progress
                        EiLinearProgress(
                            progress = {
                                if (current != null && current.total > 0) {
                                    current.done.toFloat() / current.total.toFloat()
                                } else {
                                    0f
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (current != null && current.title.isNotBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.updates_progress_fmt,
                                    current.done,
                                    current.total,
                                    current.title,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                            )
                        }
                    }
                }
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_interval),
                    value = intervalLabel(s.libraryIntervalHours),
                    onClick = { intervalSheet = true },
                    enabled = s.libraryAutoUpdate,
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_scope),
                    subtitle = stringResource(R.string.st_updates_scope_desc),
                    value = updateScopeLabel(s.libraryUpdateScope),
                    onClick = { scopeSheet = true },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_auto_download),
                    subtitle = stringResource(R.string.st_updates_auto_download_desc),
                    checked = s.libraryAutoDownload,
                    onChange = { s.libraryAutoDownload = it },
                    enabled = s.libraryAutoUpdate,
                )
                SettingsHint(stringResource(R.string.st_updates_hint))
                Column(
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = statusDescription
                    },
                ) {
                    SettingsHint(relativeLastText)
                    summaryText?.let { SettingsHint(it) }
                    SettingsHint(nextText)
                    statusErrorText?.let { SettingsHint(it) }
                    runErrorText?.let { SettingsHint(it) }
                }
                if (lastRunAt > 0L) {
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.st_updates_view_results),
                        value = "",
                        onClick = onOpenUpdates,
                    )
                }
            }
        }
        item(key = "when_to_run") {
            val enabled = s.appUpdateCheck || s.libraryAutoUpdate
            EiSectionCard(
                title = stringResource(R.string.st_updates_when_to_run),
                description = stringResource(R.string.st_updates_when_to_run_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_wifi_only),
                    subtitle = stringResource(R.string.st_updates_wifi_only_desc),
                    checked = s.updateWifiOnly,
                    onChange = { s.updateWifiOnly = it },
                    enabled = enabled,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_charging),
                    subtitle = stringResource(R.string.st_updates_charging_desc),
                    checked = s.updateWhileCharging,
                    onChange = { s.updateWhileCharging = it },
                    enabled = enabled,
                )
            }
        }
        val problems = sourceHealth.entries
            .filter { it.value.failures > 0 }
            .sortedByDescending { it.value.failures }
        if (problems.isNotEmpty()) {
            item(key = "problem_sources") {
                EiSectionCard(
                    title = stringResource(R.string.st_updates_problem_sources),
                    description = stringResource(R.string.st_updates_problem_sources_desc),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    problems.forEachIndexed { index, (sourceId, info) ->
                        if (index > 0) EiRowDivider()
                        val remaining = info.cooldownUntil - now
                        SettingsValueRow(
                            title = installedPlugins.firstOrNull { it.id == sourceId }?.name
                                ?: sourceId,
                            subtitle = if (remaining > 0L) {
                                stringResource(
                                    R.string.st_updates_source_cooldown_fmt,
                                    info.failures,
                                    formatRemaining(remaining),
                                )
                            } else {
                                stringResource(
                                    R.string.st_updates_source_failures_fmt,
                                    info.failures,
                                )
                            },
                            value = if (retryingSource == sourceId) {
                                stringResource(R.string.st_updates_checking)
                            } else {
                                stringResource(R.string.st_updates_retry)
                            },
                            enabled = retryingSource == null,
                            onClick = { retrySource(sourceId) },
                        )
                    }
                }
            }
        }
        item(key = "notifications") {
            val extra = LocalEiExtraColors.current
            EiSectionCard(
                title = stringResource(R.string.st_updates_notifications),
                description = stringResource(R.string.st_updates_notifications_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_notifications_row),
                    value = stringResource(
                        if (notificationsAllowed) {
                            R.string.st_backup_notifications_on
                        } else {
                            R.string.st_backup_notifications_off
                        },
                    ),
                    valueColor = if (notificationsAllowed) extra.accent else extra.muted,
                    onClick = {
                        if (notificationsAllowed) {
                            openNotificationSettings(context)
                        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openNotificationSettings(context)
                        }
                    },
                )
            }
        }
        item(key = "quiet_hours") {
            EiSectionCard(
                title = stringResource(R.string.st_updates_quiet_hours),
                description = stringResource(R.string.st_updates_quiet_hours_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_quiet_hours_enable),
                    checked = s.libraryQuietHours,
                    onChange = { s.libraryQuietHours = it },
                )
                if (s.libraryQuietHours) {
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.st_updates_quiet_start),
                        value = hourLabel(s.libraryQuietStartHour),
                        onClick = { quietHourSheet = 0 },
                    )
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.st_updates_quiet_end),
                        value = hourLabel(s.libraryQuietEndHour),
                        onClick = { quietHourSheet = 1 },
                    )
                }
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_errors_only),
                    subtitle = stringResource(R.string.st_updates_errors_only_desc),
                    checked = s.libraryErrorsOnly,
                    onChange = { s.libraryErrorsOnly = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_daily_digest),
                    subtitle = stringResource(R.string.st_updates_daily_digest_desc),
                    checked = s.libraryDailyDigest,
                    onChange = { s.libraryDailyDigest = it },
                )
            }
        }
        item(key = "reset") {
            EiSectionCard(
                title = stringResource(R.string.st_reset),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_reset_defaults),
                    value = "",
                    onClick = { resetConfirm = true },
                )
            }
        }
    }

    if (resetConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_reset_confirm_title),
            description = stringResource(R.string.st_reset_confirm_desc),
            onClose = { resetConfirm = false },
            doneLabel = stringResource(R.string.st_reset_defaults),
            doneDanger = true,
            closeLabel = stringResource(R.string.st_cancel),
            onDone = {
                resetConfirm = false
                AppSettings.resetUpdatesDefaults()
            },
            content = {},
        )
    }

    if (intervalSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_updates_interval),
            description = stringResource(R.string.st_updates_interval_desc),
            options = listOf(0, 6, 12, 24, 72, 168).map { ChoiceOption(it, intervalLabel(it)) },
            selected = s.libraryIntervalHours,
            onSelect = { s.libraryIntervalHours = it },
            onClose = { intervalSheet = false },
        )
    }
    if (scopeSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_updates_scope),
            description = stringResource(R.string.st_updates_scope_desc),
            options = LibraryUpdateScope.entries.map {
                ChoiceOption(it, updateScopeLabel(it))
            },
            selected = s.libraryUpdateScope,
            onSelect = { s.libraryUpdateScope = it },
            onClose = { scopeSheet = false },
        )
    }
    quietHourSheet?.let { target ->
        val isStart = target == 0
        ChoiceSheet(
            title = stringResource(
                if (isStart) R.string.st_updates_quiet_start else R.string.st_updates_quiet_end,
            ),
            description = stringResource(R.string.st_updates_quiet_hours_desc),
            options = (0..23).map { ChoiceOption(it, hourLabel(it)) },
            selected = if (isStart) s.libraryQuietStartHour else s.libraryQuietEndHour,
            onSelect = {
                if (isStart) s.libraryQuietStartHour = it else s.libraryQuietEndHour = it
            },
            onClose = { quietHourSheet = null },
        )
    }
    if (checkOpen) {
        var attempt by remember { mutableIntStateOf(0) }
        var checking by remember { mutableStateOf(true) }
        var result by remember { mutableStateOf<AppUpdateResult?>(null) }
        val uriHandler = LocalUriHandler.current
        LaunchedEffect(attempt) {
            checking = true
            val checked = AppUpdateChecker(appUpdateFetch).check(BuildConfig.VERSION_NAME)
            s.appUpdateLastCheckedAt = System.currentTimeMillis()
            now = s.appUpdateLastCheckedAt
            result = checked
            checking = false
        }
        AppBottomSheet(
            title = stringResource(R.string.st_updates_check_now),
            description = stringResource(R.string.st_updates_check_desc),
            onClose = { checkOpen = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val message = if (checking) {
                    stringResource(R.string.st_updates_checking)
                } else {
                    when (val current = result) {
                        is AppUpdateResult.Available -> stringResource(
                            R.string.st_updates_available_fmt,
                            current.version,
                            BuildConfig.VERSION_NAME,
                        )
                        is AppUpdateResult.UpToDate -> stringResource(
                            R.string.st_updates_latest_fmt,
                            BuildConfig.VERSION_NAME,
                        )
                        AppUpdateResult.NoReleases -> stringResource(R.string.st_updates_no_releases)
                        // The raw transport message carries the full API URL:
                        // never render it. The detail goes to EiLog instead.
                        is AppUpdateResult.Error -> stringResource(
                            updateResultMessageRes(current),
                        )
                        null -> stringResource(R.string.st_updates_checking)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Real indeterminate spinner next to the status text; the
                    // check is a network round-trip, not instant.
                    if (checking) {
                        EiSpinner(
                            strokeWidth = 2.dp,
                            color = LocalEiExtraColors.current.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (checking) {
                            LocalEiExtraColors.current.muted
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                when (val current = result) {
                    is AppUpdateResult.Available -> if (!current.body.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.st_updates_release_notes),
                            style = MaterialTheme.typography.labelLarge,
                            color = LocalEiExtraColors.current.muted,
                            modifier = Modifier.padding(top = EiSpace.S),
                        )
                        Text(
                            text = current.body.trim(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    else -> Unit
                }
                when (val current = result) {
                    is AppUpdateResult.Available -> {
                        EiButton(
                            onClick = { uriHandler.openUri(current.url) },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_open_release))
                        }
                        EiButton(
                            onClick = {
                                s.appUpdateRemindAt =
                                    System.currentTimeMillis() + AppUpdateScheduler.RemindLaterMs
                                checkOpen = false
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_remind_later))
                        }
                        EiButton(
                            onClick = {
                                s.appUpdateSkippedVersion = current.version
                                checkOpen = false
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_skip_version))
                        }
                    }
                    is AppUpdateResult.Error -> EiButton(
                        onClick = { attempt++ },
                        style = EiButtonStyle.Text,
                    ) {
                        Text(stringResource(R.string.st_updates_retry))
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun hourLabel(hour: Int): String = stringResource(R.string.st_updates_hour_fmt, hour)

@Composable
private fun relativeRunLabel(at: Long, now: Long): String? {
    if (at <= 0L) return null
    return if (now - at < 60_000L) {
        stringResource(R.string.updates_last_run_just_now)
    } else {
        relativeTimeLabel(at, now, uiLocale())
    }
}

@Composable
private fun updateScopeLabel(scope: LibraryUpdateScope): String = stringResource(
    when (scope) {
        LibraryUpdateScope.All -> R.string.st_updates_scope_all
        LibraryUpdateScope.Reading -> R.string.st_updates_scope_reading
    },
)

/** Stable resource for the check result; failure text is never transport text. */
@StringRes
internal fun updateResultMessageRes(result: AppUpdateResult?): Int = when (result) {
    is AppUpdateResult.Available -> R.string.st_updates_available_fmt
    is AppUpdateResult.UpToDate -> R.string.st_updates_latest_fmt
    AppUpdateResult.NoReleases -> R.string.st_updates_no_releases
    is AppUpdateResult.Error -> R.string.st_updates_error
    null -> R.string.st_updates_checking
}

/** Stable resource per status; transport text is never rendered. */
@StringRes
internal fun libraryStatusRes(status: LibraryUpdateStatus): Int? = when (status) {
    LibraryUpdateStatus.Idle -> null
    LibraryUpdateStatus.Disabled -> R.string.st_updates_status_off
    LibraryUpdateStatus.Scheduled -> R.string.st_updates_status_scheduled
    is LibraryUpdateStatus.LastRun -> R.string.st_updates_status_last_fmt
    is LibraryUpdateStatus.Error -> R.string.st_updates_status_error
}
