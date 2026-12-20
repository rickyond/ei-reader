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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.ThemeMode
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.app.features.migration.ui.MigrationRoutes
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.StorageBucket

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
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "dev"
    }
    val storage = remember(context) {
        (context.applicationContext as dev.eireader.app.EiApp).storageUsageService
    }
    var storageTotal by remember { mutableStateOf(0L) }
    // "…" until storage.refresh() returns: a 0 B summary would be a lie.
    var storageLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(storage) {
        storageTotal = runCatching { storage.refresh().totalBytes }.getOrDefault(0L)
        storageLoaded = true
    }
    val storageSummary = if (storageLoaded) {
        formatBytes(storageTotal, locale)
    } else {
        stringResource(R.string.loading_value)
    }

    SettingsPage(contentPadding) {
        item(key = "app") {
            EiSectionCard(
                title = stringResource(R.string.st_group_app),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Palette,
                    title = stringResource(R.string.st_appearance),
                    subtitle = listOfNotNull(
                        appLanguageLabel(settings.appLanguage),
                        themeMode?.let { stringResource(it.titleRes) },
                    ).joinToString(" · "),
                    onClick = { onOpen(SettingsRoutes.Appearance) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.LibraryBooks,
                    title = stringResource(R.string.st_library),
                    subtitle = stringResource(R.string.st_library_summary_fmt, settings.gridColumns) +
                        " · " + stringResource(
                        if (settings.listLayout == "grid") R.string.st_layout_grid else R.string.st_layout_list,
                    ),
                    onClick = { onOpen(SettingsRoutes.Library) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.SwapHoriz,
                    title = stringResource(R.string.extra_migration),
                    subtitle = stringResource(R.string.extra_migration_desc),
                    onClick = { onOpen(MigrationRoutes.Screen) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.SystemUpdate,
                    title = stringResource(R.string.st_updates),
                    subtitle = if (settings.libraryAutoUpdate) {
                        stringResource(R.string.st_updates_summary_fmt, intervalLabel(settings.libraryIntervalHours))
                    } else {
                        stringResource(R.string.st_updates_summary_off)
                    },
                    onClick = { onOpen(SettingsRoutes.Updates) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Download,
                    title = stringResource(R.string.st_downloads),
                    subtitle = stringResource(R.string.st_downloads_summary),
                    onClick = { onOpen(SettingsRoutes.Downloads) },
                )
            }
        }
        item(key = "reading") {
            EiSectionCard(
                title = stringResource(R.string.st_group_reading),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.MenuBook,
                    tone = readingTone,
                    title = stringResource(R.string.st_reader),
                    subtitle = stringResource(
                        R.string.st_reader_summary_fmt,
                        readerStyle.fontSizeSp,
                        (readerStyle.lineHeight * 100).toInt(),
                    ),
                    onClick = { onOpen(SettingsRoutes.Reader) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Translate,
                    tone = readingTone,
                    title = stringResource(R.string.st_translation),
                    subtitle = providerLabel(settings.provider) + " · " + stringResource(
                        if (perNovel) R.string.st_mode_per_novel else R.string.st_mode_global,
                    ),
                    onClick = { onOpen(SettingsRoutes.Translation) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.FindReplace,
                    tone = readingTone,
                    title = stringResource(R.string.st_regex),
                    subtitle = stringResource(
                        R.string.st_regex_summary_fmt,
                        settings.globalRegexRules.count { it.enabled },
                        settings.globalRegexRules.size,
                    ),
                    onClick = { onOpen(SettingsRoutes.Regex) },
                )
                EiRowDivider()
                // Master glossary switch. Off also stops auto-detection and
                // auto-activation, so the reader translates without term hints.
                SettingsSwitchRow(
                    title = stringResource(R.string.st_glossary),
                    subtitle = stringResource(
                        if (settings.glossaryEnabled) {
                            R.string.st_glossary_summary_on
                        } else {
                            R.string.st_glossary_summary_off
                        },
                    ),
                    checked = settings.glossaryEnabled,
                    onChange = { AppSettings.glossaryEnabled = it },
                    icon = Icons.Filled.Bookmarks,
                    tone = readingTone,
                )
            }
        }
        item(key = "system") {
            EiSectionCard(
                title = stringResource(R.string.st_group_system),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Public,
                    title = stringResource(R.string.st_network),
                    subtitle = stringResource(
                        if (settings.cloudflareBypass) R.string.st_network_summary_on else R.string.st_network_summary_off,
                    ),
                    onClick = { onOpen(SettingsRoutes.Network) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Storage,
                    title = stringResource(R.string.st_data),
                    subtitle = stringResource(R.string.st_data_summary_fmt, storageSummary),
                    onClick = { onOpen(SettingsRoutes.Data) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Backup,
                    title = stringResource(R.string.st_backup),
                    subtitle = stringResource(
                        if (settings.autoBackup) R.string.st_backup_summary_on else R.string.st_backup_summary_off,
                    ),
                    onClick = { onOpen(SettingsRoutes.Backup) },
                )
                EiRowDivider()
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
