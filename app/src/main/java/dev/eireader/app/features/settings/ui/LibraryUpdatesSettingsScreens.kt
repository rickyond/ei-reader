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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import dev.eireader.app.BuildConfig
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChoiceOption
import dev.eireader.uikit.ChoiceSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.app.features.library.data.LibraryUpdateScheduler
import dev.eireader.app.features.library.data.LibraryUpdateStatus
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
fun UpdatesSettingsScreen(contentPadding: PaddingValues) {
    val s = AppSettings
    val context = LocalContext.current
    val libraryStatus by LibraryUpdateScheduler.status.collectAsState()
    var intervalSheet by remember { mutableStateOf(false) }
    var checkOpen by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    val appUpdateFetch = remember(context) {
        val graph = (context.applicationContext as EiApp).pluginGraph
        AppReleaseFetch { url, headers, timeoutMs ->
            graph.fetchRemote(url, headers, timeoutMs, followRedirects = true)
        }
    }

    // Immediate reschedule on every change; the debounced settings writer also
    // syncs, but the user should not wait for it.
    LaunchedEffect(
        s.libraryAutoUpdate,
        s.libraryIntervalHours,
        s.updateWifiOnly,
        s.updateWhileCharging,
    ) {
        LibraryUpdateScheduler.sync(context, AppSettings.persistedSnapshot())
    }

    SettingsPage(contentPadding) {
        item(key = "app") {
            EiSectionCard(
                title = stringResource(R.string.st_updates_app),
                description = stringResource(R.string.st_updates_app_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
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
            }
        }
        item(key = "library") {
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
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_interval),
                    value = intervalLabel(s.libraryIntervalHours),
                    onClick = { intervalSheet = true },
                    enabled = s.libraryAutoUpdate,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_wifi_only),
                    subtitle = stringResource(R.string.st_updates_wifi_only_desc),
                    checked = s.updateWifiOnly,
                    onChange = { s.updateWifiOnly = it },
                    enabled = s.libraryAutoUpdate,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_updates_charging),
                    subtitle = stringResource(R.string.st_updates_charging_desc),
                    checked = s.updateWhileCharging,
                    onChange = { s.updateWhileCharging = it },
                    enabled = s.libraryAutoUpdate,
                )
                SettingsHint(stringResource(R.string.st_updates_hint))
                libraryStatusText(libraryStatus)?.let { SettingsHint(it) }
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
            options = listOf(0, 12, 24, 72, 168).map { ChoiceOption(it, intervalLabel(it)) },
            selected = s.libraryIntervalHours,
            onSelect = { s.libraryIntervalHours = it },
            onClose = { intervalSheet = false },
        )
    }
    if (checkOpen) {
        var attempt by remember { mutableIntStateOf(0) }
        var checking by remember { mutableStateOf(true) }
        var result by remember { mutableStateOf<AppUpdateResult?>(null) }
        val uriHandler = LocalUriHandler.current
        LaunchedEffect(attempt) {
            checking = true
            result = AppUpdateChecker(appUpdateFetch).check(BuildConfig.VERSION_NAME)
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
                    is AppUpdateResult.Available -> EiButton(
                        onClick = { uriHandler.openUri(current.url) },
                        style = EiButtonStyle.Text,
                    ) {
                        Text(stringResource(R.string.st_updates_open_release))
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

/** Stable resource for the check result; failure text is never transport text. */
@StringRes
internal fun updateResultMessageRes(result: AppUpdateResult?): Int = when (result) {
    is AppUpdateResult.Available -> R.string.st_updates_available_fmt
    is AppUpdateResult.UpToDate -> R.string.st_updates_latest_fmt
    AppUpdateResult.NoReleases -> R.string.st_updates_no_releases
    is AppUpdateResult.Error -> R.string.st_updates_error
    null -> R.string.st_updates_checking
}

@Composable
private fun libraryStatusText(status: LibraryUpdateStatus): String? {
    val res = libraryStatusRes(status) ?: return null
    return when (status) {
        is LibraryUpdateStatus.LastRun -> stringResource(res, status.checked, status.updated, status.failed)
        else -> stringResource(res)
    }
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
