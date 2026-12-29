package dev.eireader.app.features.settings.ui

import androidx.annotation.StringRes
import dev.eireader.app.R
import dev.eireader.app.features.settings.backup.BackupOperationKind
import dev.eireader.app.features.settings.backup.BackupRotation
import dev.eireader.app.features.settings.data.BackupManifest
import dev.eireader.app.features.settings.data.RestoreStage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AutoBackupAccess { Off, NeedsFolder, PermissionLost, Scheduled }

/**
 * Pure backup-screen mapping. Kept out of the composable so interval choices,
 * status decisions and stage labels can be unit-tested without Compose.
 */
object BackupUiModel {
    // Ordered shortest to longest. The backend floor is 60 minutes; the UI
    // never offers anything shorter.
    val intervalOptions: List<Int> = listOf(60, 360, 720, 1440, 10080)

    fun accessStatus(
        autoBackup: Boolean,
        folderSelected: Boolean,
        permissionGranted: Boolean,
    ): AutoBackupAccess = when {
        !autoBackup -> AutoBackupAccess.Off
        !folderSelected -> AutoBackupAccess.NeedsFolder
        !permissionGranted -> AutoBackupAccess.PermissionLost
        else -> AutoBackupAccess.Scheduled
    }

    @StringRes
    fun stageLabelRes(kind: BackupOperationKind, stage: RestoreStage?): Int = when (kind) {
        BackupOperationKind.Backup -> R.string.backup_stage_backing_up
        BackupOperationKind.Restore -> when (stage) {
            RestoreStage.VALIDATING, null -> R.string.backup_stage_validating
            RestoreStage.EXTRACTING -> R.string.backup_stage_extracting
            RestoreStage.DATABASE -> R.string.backup_stage_database
            RestoreStage.FILES -> R.string.backup_stage_files
            RestoreStage.SETTINGS -> R.string.backup_stage_settings
            RestoreStage.CACHE -> R.string.backup_stage_cache
        }
    }

    /**
     * Settings/API-keys paragraphs for the restore confirm sheet. An archive
     * with unknown key status (old archive, null) uses the replace wording
     * because it may contain keys; only explicit false promises "keep".
     */
    fun restoreCopyRes(settingsIncluded: Boolean, apiKeysIncluded: Boolean?): Pair<Int, Int> =
        (if (settingsIncluded) {
            R.string.st_backup_restore_body_settings_replace
        } else {
            R.string.st_backup_restore_body_settings_keep
        }) to
            (if (apiKeysIncluded == false) {
                R.string.st_backup_restore_body_keys_keep
            } else {
                R.string.st_backup_restore_body_keys_replace
            })

    @StringRes
    fun apiKeysSummaryRes(apiKeysIncluded: Boolean?): Int = when (apiKeysIncluded) {
        true -> R.string.st_backup_restore_included
        false -> R.string.st_backup_restore_not_included
        null -> R.string.st_backup_restore_not_recorded
    }

    /** Local `yyyy-MM-dd HH:mm` stamp for backup rows and restore summary. */
    fun formatBackupDate(
        timestamp: Long,
        locale: Locale,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (timestamp <= 0L) return ""
        return runCatching {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", locale)
                .format(Instant.ofEpochMilli(timestamp).atZone(zone))
        }.getOrDefault("")
    }

    /** Compact archive size in [locale] (reuses the shared byte formatter). */
    fun formatBackupSize(bytes: Long, locale: Locale): String =
        formatBytes(bytes.coerceAtLeast(0L), locale)

    @StringRes
    fun backupTypeLabelRes(displayName: String): Int =
        if (BackupRotation.isAutoBackup(displayName)) {
            R.string.st_backup_type_auto
        } else {
            R.string.st_backup_type_manual
        }

    /** Book count shown in the restore summary: whole snapshot first. */
    fun summaryBooks(manifest: BackupManifest): Int = when {
        manifest.counts.totalBooks > 0 -> manifest.counts.totalBooks
        manifest.counts.libraryBooks > 0 -> manifest.counts.libraryBooks
        else -> manifest.counts.localBooks
    }
}
