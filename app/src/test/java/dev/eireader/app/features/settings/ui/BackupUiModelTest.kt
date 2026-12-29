package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import dev.eireader.app.features.settings.backup.BackupOperationKind
import dev.eireader.app.features.settings.data.BackupCounts
import dev.eireader.app.features.settings.data.BackupEntry
import dev.eireader.app.features.settings.data.BackupManifest
import dev.eireader.app.features.settings.data.RestoreStage
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupUiModelTest {
    @Test
    fun `interval choices never go below the backend floor`() {
        assertTrue(BackupUiModel.intervalOptions.all { it >= 60 })
        assertEquals(BackupUiModel.intervalOptions.sorted(), BackupUiModel.intervalOptions)
        assertTrue(60 in BackupUiModel.intervalOptions)
        assertTrue(1440 in BackupUiModel.intervalOptions)
    }

    @Test
    fun `auto backup access follows folder and permission state`() {
        assertEquals(
            AutoBackupAccess.Off,
            BackupUiModel.accessStatus(false, folderSelected = true, permissionGranted = true),
        )
        assertEquals(
            AutoBackupAccess.NeedsFolder,
            BackupUiModel.accessStatus(true, folderSelected = false, permissionGranted = true),
        )
        assertEquals(
            AutoBackupAccess.PermissionLost,
            BackupUiModel.accessStatus(true, folderSelected = true, permissionGranted = false),
        )
        assertEquals(
            AutoBackupAccess.Scheduled,
            BackupUiModel.accessStatus(true, folderSelected = true, permissionGranted = true),
        )
    }

    @Test
    fun `restore copy sentences follow tri-state api key metadata`() {
        assertEquals(
            R.string.st_backup_restore_body_settings_replace to R.string.st_backup_restore_body_keys_replace,
            BackupUiModel.restoreCopyRes(settingsIncluded = true, apiKeysIncluded = true),
        )
        assertEquals(
            R.string.st_backup_restore_body_settings_replace to R.string.st_backup_restore_body_keys_keep,
            BackupUiModel.restoreCopyRes(settingsIncluded = true, apiKeysIncluded = false),
        )
        // Old archives did not record the flag; they may hold keys, so the
        // accurate replace-matching wording is shown rather than promising keep.
        assertEquals(
            R.string.st_backup_restore_body_settings_replace to R.string.st_backup_restore_body_keys_replace,
            BackupUiModel.restoreCopyRes(settingsIncluded = true, apiKeysIncluded = null),
        )
        assertEquals(
            R.string.st_backup_restore_body_settings_keep to R.string.st_backup_restore_body_keys_keep,
            BackupUiModel.restoreCopyRes(settingsIncluded = false, apiKeysIncluded = false),
        )
        assertEquals(
            R.string.st_backup_restore_body_settings_keep to R.string.st_backup_restore_body_keys_replace,
            BackupUiModel.restoreCopyRes(settingsIncluded = false, apiKeysIncluded = null),
        )
    }

    @Test
    fun `api key summary distinguishes included excluded and unrecorded`() {
        assertEquals(R.string.st_backup_restore_included, BackupUiModel.apiKeysSummaryRes(true))
        assertEquals(R.string.st_backup_restore_not_included, BackupUiModel.apiKeysSummaryRes(false))
        assertEquals(R.string.st_backup_restore_not_recorded, BackupUiModel.apiKeysSummaryRes(null))
    }

    @Test
    fun `restore summary prefers the whole snapshot book count`() {
        fun manifest(local: Int, library: Int, total: Int) = BackupManifest(
            appVersion = "test",
            createdAt = 0L,
            settingsIncluded = true,
            database = BackupEntry("database/eireader.db", 0, "0".repeat(64)),
            counts = BackupCounts(
                localBooks = local,
                libraryBooks = library,
                totalBooks = total,
                localFiles = 0,
                pluginFiles = 0,
                readerFiles = 0,
                pluginKvEntries = 0,
                localSourceFolders = 0,
            ),
        )
        assertEquals(9, BackupUiModel.summaryBooks(manifest(local = 3, library = 5, total = 9)))
        assertEquals(5, BackupUiModel.summaryBooks(manifest(local = 3, library = 5, total = 0)))
        assertEquals(3, BackupUiModel.summaryBooks(manifest(local = 3, library = 0, total = 0)))
    }

    @Test
    fun `backup size uses compact units in the active locale`() {
        val twoHalfMb = (2.5 * 1024 * 1024).toLong()
        assertEquals("0 B", BackupUiModel.formatBackupSize(0, Locale.US))
        assertEquals("512 B", BackupUiModel.formatBackupSize(512, Locale.US))
        assertEquals("1 KB", BackupUiModel.formatBackupSize(1024, Locale.US))
        assertEquals("520 KB", BackupUiModel.formatBackupSize(520L * 1024, Locale.US))
        assertEquals("2.5 MB", BackupUiModel.formatBackupSize(twoHalfMb, Locale.US))
        assertEquals("2,5 MB", BackupUiModel.formatBackupSize(twoHalfMb, Locale.GERMAN))
        assertEquals("2,5 MB", BackupUiModel.formatBackupSize(twoHalfMb, Locale.forLanguageTag("in")))
        val ar = Locale.forLanguageTag("ar")
        assertEquals(
            String.format(ar, "%.1f MB", twoHalfMb / (1024.0 * 1024.0)),
            BackupUiModel.formatBackupSize(twoHalfMb, ar),
        )
        assertEquals("0 B", BackupUiModel.formatBackupSize(-1, Locale.US))
    }

    @Test
    fun `backup date uses the explicit zone at minute precision`() {
        val millis = Instant.parse("2026-01-02T03:04:05Z").toEpochMilli()
        assertEquals("", BackupUiModel.formatBackupDate(0L, Locale.US, ZoneId.of("UTC")))
        assertEquals(
            "2026-01-02 03:04",
            BackupUiModel.formatBackupDate(millis, Locale.US, ZoneId.of("UTC")),
        )
        assertEquals(
            "2026-01-02 10:04",
            BackupUiModel.formatBackupDate(millis, Locale.US, ZoneId.of("Asia/Jakarta")),
        )
        assertEquals(
            "2026-01-01 22:04",
            BackupUiModel.formatBackupDate(millis, Locale.US, ZoneId.of("America/New_York")),
        )
    }

    @Test
    fun `backup type label distinguishes auto from manual archives`() {
        assertEquals(
            R.string.st_backup_type_auto,
            BackupUiModel.backupTypeLabelRes("eireader-auto-20260101-120000.zip"),
        )
        assertEquals(
            R.string.st_backup_type_manual,
            BackupUiModel.backupTypeLabelRes("eireader-backup-20260101-120000.zip"),
        )
    }

    @Test
    fun `stage labels cover every restore stage and the backup lane`() {
        assertEquals(
            R.string.backup_stage_backing_up,
            BackupUiModel.stageLabelRes(BackupOperationKind.Backup, RestoreStage.FILES),
        )
        assertEquals(
            R.string.backup_stage_validating,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, null),
        )
        assertEquals(
            R.string.backup_stage_extracting,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, RestoreStage.EXTRACTING),
        )
        assertEquals(
            R.string.backup_stage_database,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, RestoreStage.DATABASE),
        )
        assertEquals(
            R.string.backup_stage_files,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, RestoreStage.FILES),
        )
        assertEquals(
            R.string.backup_stage_settings,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, RestoreStage.SETTINGS),
        )
        assertEquals(
            R.string.backup_stage_cache,
            BackupUiModel.stageLabelRes(BackupOperationKind.Restore, RestoreStage.CACHE),
        )
    }
}
