package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.core.relativeTimeLabel
import dev.eireader.feature.reader.R as ReaderR
import dev.eireader.app.design.components.cardStyleLabel
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.R as UiKitR
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSearchField
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.ThemeMode
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.app.features.migration.ui.MigrationRoutes
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.StorageBucket
import dev.eireader.app.features.translation.data.setMasterGlossaryEnabled
import java.util.Locale

// Settings home: NOT a wall of switches. Every section is its own screen;
// this page lists them in three groups, each row showing a live one-line
// summary of what is set inside. The one exception is the Glossary master
// switch, which stays here so it is one tap away from the Reading card.
@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onOpen: (route: String) -> Unit,
    readerStyle: ReaderStyle = ReaderStyle.Default,
    themeMode: ThemeMode? = null,
) {
    val settings = AppSettings
    val perNovel = !settings.translationGlobalMode
    val readingTone = MaterialTheme.colorScheme.secondary
    val locale = LocalEiLocale.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "dev"
    }
    val storage = remember(context) {
        (context.applicationContext as dev.eireader.app.EiApp).storageUsageService
    }
    var storageTotal by remember { mutableStateOf<Long?>(null) }
    var storageFailed by remember { mutableStateOf(false) }
    LaunchedEffect(storage) {
        try {
            storageTotal = storage.refresh().totalBytes
            storageFailed = false
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            storageTotal = null
            storageFailed = true
        }
    }
    val storageSummary = storageSummaryText(
        totalBytes = storageTotal,
        failed = storageFailed,
        format = { formatBytes(it, locale) },
        unavailable = stringResource(R.string.st_data_unavailable),
        loading = stringResource(R.string.loading_value),
    )

    var query by remember { mutableStateOf("") }
    // Every query word must match the row's title, the page's header
    // description, its live summary and a few child keywords, so "theme"
    // finds Appearance and "api key" finds Translation.
    fun hit(q: String, vararg parts: String): Boolean = settingsSearchMatches(q, locale, *parts)
    fun str(id: Int): String = resources.getString(id)
    val q = query.trim()
    val appearanceSummary = listOfNotNull(
        appLanguageLabel(settings.appLanguage),
        settings.textScale.takeIf { it != 100 }?.let {
            stringResource(R.string.st_scale_a11y_fmt, it)
        },
        settings.uiScale.takeIf { it != 100 }?.let {
            stringResource(R.string.st_ui_scale_a11y_fmt, it)
        },
        themeMode?.let { stringResource(it.titleRes) },
    ).joinToString(" · ")
    val librarySortLabel = stringResource(librarySortLabelRes(settings.librarySort))
    val librarySummary = (if (settings.listLayout == "grid") {
        stringResource(R.string.st_library_summary_fmt, settings.gridColumns) +
            " · " + stringResource(R.string.st_layout_grid) +
            " · " + cardStyleLabel(settings.cardStyle)
    } else {
        stringResource(R.string.st_layout_list)
    }) + " · " + librarySortLabel
    val updatesSummary = if (settings.libraryAutoUpdate) {
        stringResource(R.string.st_updates_summary_fmt, intervalLabel(settings.libraryIntervalHours))
    } else {
        stringResource(R.string.st_updates_summary_off)
    }
    val readerSummary = stringResource(
        R.string.st_reader_summary_fmt,
        readerStyle.fontSizeSp,
        (readerStyle.lineHeight * 100).toInt(),
    )
    val regexSummary = stringResource(
        R.string.st_regex_summary_fmt,
        settings.globalRegexRules.count { it.enabled },
        settings.globalRegexRules.size,
    )
    val enabledOverrides = settings.novelTranslation.values.count { it.enabled } +
        settings.pluginTranslation.values.count { it.enabled }
    val translationPair = stringResource(
        R.string.st_pt_pair_fmt,
        settings.globalSource.takeIf { it.isNotBlank() }?.let { uiLanguageName(it) }
            ?: stringResource(R.string.st_tr_not_set),
        settings.globalTarget.takeIf { it.isNotBlank() }?.let { uiLanguageName(it) }
            ?: stringResource(R.string.st_tr_not_set),
    )
    val translationSummary = listOfNotNull(
        providerLabel(settings.provider),
        stringResource(if (perNovel) R.string.st_mode_per_novel else R.string.st_mode_global),
        translationPair,
        enabledOverrides.takeIf { it > 0 }?.let {
            stringResource(R.string.st_tr_overrides_count_fmt, it)
        },
    ).joinToString(" · ")
    val glossarySummary = stringResource(
        if (settings.glossaryEnabled) R.string.st_glossary_summary_on else R.string.st_glossary_summary_off,
    )
    val termsSummary = glossarySummary + " · " + regexSummary
    val networkDelay = stringResource(
        R.string.st_network_delay_summary_fmt,
        downloadDelaySeconds(settings.downloadDelayMs, locale),
    )
    val networkSummary = formatNetworkSummary(
        cloudflareOn = settings.cloudflareBypass,
        delayText = networkDelay,
        cloudflareOnLabel = stringResource(R.string.st_network_summary_on),
        cloudflareOffLabel = stringResource(R.string.st_network_summary_off),
        format = stringResource(R.string.st_network_summary_fmt),
    )
    val lastBackupAt = maxOf(settings.backupLastTimestamp, settings.autoBackupLastTimestamp)
    val backupSummary = stringResource(
        if (settings.autoBackup) R.string.st_backup_summary_on else R.string.st_backup_summary_off,
    ).let { status ->
        val last = lastBackupAt.takeIf { it > 0L }?.let {
            stringResource(
                R.string.st_backup_summary_last_fmt,
                relativeTimeLabel(it, System.currentTimeMillis(), locale),
            )
        }
        if (last != null) {
            stringResource(R.string.st_backup_list_meta_fmt, status, last)
        } else {
            status
        }
    }

    val showAppearance = hit(
        q,
        str(R.string.st_appearance),
        str(R.string.st_appearance_header_desc),
        str(R.string.st_language_app),
        str(R.string.st_scale),
        str(R.string.st_theme),
        str(R.string.st_appearance_search_keywords),
        stringResource(UiKitR.string.theme_system),
        stringResource(UiKitR.string.theme_night),
        stringResource(UiKitR.string.theme_custom_bg),
        stringResource(UiKitR.string.theme_rail_presets),
        stringResource(UiKitR.string.theme_rail_background),
        appearanceSummary,
    )
    val showLibrary = hit(
        q,
        str(R.string.st_library),
        str(R.string.st_library_header_desc),
        str(R.string.st_library_layout),
        str(R.string.st_layout_grid),
        str(R.string.st_layout_list),
        str(R.string.st_library_columns),
        str(R.string.st_library_chapters),
        str(R.string.st_library_chapter_order),
        str(R.string.st_order_newest),
        str(R.string.st_order_oldest),
        str(R.string.lib_sort_title),
        str(R.string.lib_sort_desc),
        str(R.string.st_library_sort_direction),
        str(R.string.st_sort_ascending),
        str(R.string.st_sort_descending),
        librarySortLabel,
        str(R.string.card_style_title),
        str(R.string.st_library_preset),
        str(R.string.st_library_badges),
        str(R.string.st_library_default_shelf),
        str(R.string.lib_section_continue),
        str(R.string.lib_continue_card_show),
        librarySummary,
    )
    val showMigration = hit(q, str(R.string.extra_migration), str(R.string.extra_migration_desc))
    val showUpdates = hit(
        q,
        str(R.string.st_updates),
        str(R.string.st_updates_header_desc),
        str(R.string.st_updates_interval),
        str(R.string.st_updates_wifi_only),
        str(R.string.st_updates_charging),
        updatesSummary,
    )
    val showDownloads = hit(
        q,
        str(R.string.st_downloads),
        str(R.string.st_downloads_header_desc),
        str(R.string.st_downloads_summary),
    )
    val showReader = hit(
        q,
        str(R.string.st_reader),
        str(R.string.st_reader_header_desc),
        str(R.string.st_reader_font),
        str(R.string.st_reader_font_size),
        // Child pages: typography, layout, colors, reading and mode live
        // under Settings > Reader. Daily goal lives on Dashboard/Stats.
        str(ReaderR.string.rd_typography),
        str(ReaderR.string.rd_layout),
        str(ReaderR.string.rd_colors),
        str(ReaderR.string.rd_reading),
        str(ReaderR.string.rd_preview),
        str(ReaderR.string.rd_text_color),
        str(ReaderR.string.rd_background),
        str(ReaderR.string.rd_advanced),
        str(ReaderR.string.rd_margins),
        str(ReaderR.string.rd_keep_screen_on),
        str(ReaderR.string.rd_fullscreen),
        str(ReaderR.string.rd_autoscroll),
        str(ReaderR.string.rd_mode),
        str(ReaderR.string.rd_mode_feed),
        str(ReaderR.string.rd_mode_paged),
        str(ReaderR.string.rd_manga_settings),
        str(ReaderR.string.rd_manga_mode),
        str(ReaderR.string.rd_manga_paged),
        str(ReaderR.string.rd_manga_webtoon),
        str(ReaderR.string.rd_manga_image),
        str(ReaderR.string.rd_manga_brightness),
        str(R.string.st_reader_search_keywords),
        readerSummary,
    )
    val showTranslation = hit(
        q,
        str(R.string.st_translation),
        str(R.string.st_translation_header_desc),
        str(R.string.st_tr_mode),
        str(R.string.st_tr_pair),
        str(R.string.st_tr_provider),
        str(R.string.st_tr_display),
        str(R.string.st_tr_prompts),
        str(R.string.st_tr_novels),
        str(R.string.st_tr_plugins),
        str(R.string.st_tr_advanced),
        str(R.string.st_tr_timeout),
        str(R.string.st_tr_attempts),
        str(R.string.st_tr_concurrency),
        str(R.string.st_ts_title),
        str(R.string.st_tr_novel_prompts),
        str(R.string.st_keys_title),
        str(R.string.st_manga_title),
        str(R.string.st_manga_desc),
        str(R.string.st_translation_search_keywords),
        translationSummary,
    )
    val showRegex = hit(
        q,
        str(R.string.st_terms),
        str(R.string.st_terms_header_desc),
        str(R.string.st_regex),
        str(R.string.st_regex_header_desc),
        str(R.string.st_glossary),
        str(R.string.glossary_title),
        str(R.string.glossary_auto_enable_title),
        str(R.string.glossary_auto_enable_summary),
        regexSummary,
        glossarySummary,
        termsSummary,
    )
    val showGlossary = hit(q, str(R.string.st_glossary), glossarySummary)
    val showNetwork = hit(q, *(networkSearchFields { str(it) } + networkSummary).toTypedArray())
    val showData = hit(
        q,
        *(dataSearchFields({ str(it) }, MangaFeature.compiledIn()) + storageSummary).toTypedArray(),
    )
    val showBackup = hit(
        q,
        *(backupSearchFields { str(it) } + backupSummary).toTypedArray(),
    )
    val showAbout = hit(
        q,
        *(aboutSearchFields { str(it) } + versionName).toTypedArray(),
    )
    val showAppGroup = showAppearance || showLibrary || showMigration || showUpdates || showDownloads
    val showReadingGroup = showReader || showTranslation || showRegex || showGlossary
    val showSystemGroup = showNetwork || showData || showBackup || showAbout
    val nothingShown = !showAppGroup && !showReadingGroup && !showSystemGroup

    SettingsPage(contentPadding) {
        item(key = "search") {
            EiSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.st_search),
                onClear = { query = "" },
                clearContentDescription = stringResource(R.string.st_search_clear),
            )
        }
        if (nothingShown) {
            item(key = "empty") {
                EiEmptyState(
                    title = stringResource(R.string.st_search_empty_title),
                    description = stringResource(R.string.st_search_empty_desc),
                )
            }
        }
        if (showAppGroup) {
            item(key = "app") {
                EiSectionCard(
                    title = stringResource(R.string.st_group_app),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    var first = true
                    if (showAppearance) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Palette,
                            title = stringResource(R.string.st_appearance),
                            subtitle = appearanceSummary,
                            onClick = { onOpen(SettingsRoutes.Appearance) },
                        )
                    }
                    if (showLibrary) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.LibraryBooks,
                            title = stringResource(R.string.st_library),
                            subtitle = librarySummary,
                            onClick = { onOpen(SettingsRoutes.Library) },
                        )
                    }
                    if (showMigration) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.SwapHoriz,
                            title = stringResource(R.string.extra_migration),
                            subtitle = stringResource(R.string.extra_migration_desc),
                            onClick = { onOpen(MigrationRoutes.Screen) },
                        )
                    }
                    if (showUpdates) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.SystemUpdate,
                            title = stringResource(R.string.st_updates),
                            subtitle = updatesSummary,
                            onClick = { onOpen(SettingsRoutes.Updates) },
                        )
                    }
                    if (showDownloads) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Download,
                            title = stringResource(R.string.st_downloads),
                            subtitle = stringResource(R.string.st_downloads_summary),
                            onClick = { onOpen(SettingsRoutes.Downloads) },
                        )
                    }
                }
            }
        }
        if (showReadingGroup) {
            item(key = "reading") {
                EiSectionCard(
                    title = stringResource(R.string.st_group_reading),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    var first = true
                    if (showReader) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.MenuBook,
                            tone = readingTone,
                            title = stringResource(R.string.st_reader),
                            subtitle = readerSummary,
                            onClick = { onOpen(SettingsRoutes.Reader) },
                        )
                    }
                    if (showTranslation) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Translate,
                            tone = readingTone,
                            title = stringResource(R.string.st_translation),
                            subtitle = translationSummary,
                            onClick = { onOpen(SettingsRoutes.Translation) },
                        )
                    }
                    if (showRegex) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.FindReplace,
                            tone = readingTone,
                            title = stringResource(R.string.st_terms),
                            subtitle = termsSummary,
                            onClick = { onOpen(SettingsRoutes.Terminology) },
                        )
                    }
                    if (showGlossary) {
                        if (!first) EiRowDivider()
                        first = false
                        // Master glossary switch. Off stops terms reaching the
                        // prompt; harvesting follows autoEnableGlossaryTerms.
                        SettingsSwitchRow(
                            title = stringResource(R.string.st_glossary),
                            subtitle = glossarySummary,
                            checked = settings.glossaryEnabled,
                            onChange = { setMasterGlossaryEnabled(it) },
                            icon = Icons.Filled.Bookmarks,
                            tone = readingTone,
                        )
                    }
                }
            }
        }
        if (showSystemGroup) {
            item(key = "system") {
                EiSectionCard(
                    title = stringResource(R.string.st_group_system),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    var first = true
                    if (showNetwork) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Public,
                            title = stringResource(R.string.st_network),
                            subtitle = networkSummary,
                            onClick = { onOpen(SettingsRoutes.Network) },
                        )
                    }
                    if (showData) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Storage,
                            title = stringResource(R.string.st_data),
                            subtitle = stringResource(R.string.st_data_summary_fmt, storageSummary),
                            onClick = { onOpen(SettingsRoutes.Data) },
                        )
                    }
                    if (showBackup) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Backup,
                            title = stringResource(R.string.st_backup),
                            subtitle = backupSummary,
                            onClick = { onOpen(SettingsRoutes.Backup) },
                        )
                    }
                    if (showAbout) {
                        if (!first) EiRowDivider()
                        first = false
                        EiActionRow(
                            icon = Icons.Filled.Info,
                            title = stringResource(R.string.st_about),
                            subtitle = versionName,
                            onClick = { onOpen(SettingsRoutes.About) },
                        )
                    }
                }
            }
        }
    }
}
