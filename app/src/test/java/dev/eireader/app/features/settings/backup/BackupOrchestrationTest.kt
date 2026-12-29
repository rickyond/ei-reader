package dev.eireader.app.features.settings.backup

import dev.eireader.app.R
import dev.eireader.app.features.settings.data.PersistedSettings
import dev.eireader.app.features.settings.data.RestoreProgress
import dev.eireader.app.features.settings.data.RestoreStage
import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import java.io.FileNotFoundException
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupOrchestrationTest {
    @Test
    fun `backup names are app scoped and timestamped`() {
        val millis = LocalDateTime.of(2026, 10, 23, 19, 45, 7)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val manual = BackupRotation.fileName(millis, auto = false)
        val auto = BackupRotation.fileName(millis, auto = true)

        assertEquals("eireader-backup-20261023-194507.zip", manual)
        assertEquals("eireader-auto-20261023-194507.zip", auto)
        assertTrue(BackupRotation.isAppBackup(manual))
        assertTrue(BackupRotation.isAppBackup(auto))
        assertFalse(BackupRotation.isAutoBackup(manual))
        assertTrue(BackupRotation.isAutoBackup(auto))
        assertFalse(BackupRotation.isAppBackup("holiday.zip"))
        assertFalse(BackupRotation.isAppBackup("eireader-backup-20261023-194507.zip.bak"))
    }

    @Test
    fun `rotation only deletes old auto backups and never manual files`() {
        val files = listOf(
            BackupFileInfo("1", "eireader-backup-20251231-000000.zip", 50),
            BackupFileInfo("2", "eireader-backup-20260101-000000.zip", 100),
            BackupFileInfo("3", "eireader-auto-20260102-000000.zip", 200),
            BackupFileInfo("4", "eireader-backup-20260102-120000.zip", 250),
            BackupFileInfo("5", "eireader-auto-20260103-000000.zip", 300),
            BackupFileInfo("6", "eireader-auto-20260104-000000.zip", 400),
            BackupFileInfo("7", "mirutime-auto-20260105-000000.zip", 500),
            BackupFileInfo("8", "holiday.zip", 1),
        )

        // 4 auto backups, keep 2: two oldest auto files go; every manual file
        // and the non-app file stay even though they are older.
        val stale = BackupRotation.selectForDeletion(files, maxCount = 2)
        assertEquals(
            listOf(
                "eireader-auto-20260102-000000.zip",
                "eireader-auto-20260103-000000.zip",
            ),
            stale.map { it.displayName },
        )
        // Over the limit for manual files alone: still nothing selected.
        val manualOnly = files.filter { it.displayName.contains("-backup-") }
        assertTrue(BackupRotation.selectForDeletion(manualOnly, maxCount = 1).isEmpty())
        assertTrue(BackupRotation.selectForDeletion(files, maxCount = 4).isEmpty())
    }

    @Test
    fun `schedule enforces the 60 minute floor and a bounded flex`() {
        val short = BackupSchedule.spec(PersistedSettings(backupIntervalMinutes = 5))
        assertEquals(60L, short.intervalMinutes)
        assertEquals(15L, short.flexMinutes)
        assertTrue(short.requiresBatteryNotLow)
        assertFalse(short.requiresNetwork)

        val daily = BackupSchedule.spec(PersistedSettings(backupIntervalMinutes = 1440))
        assertEquals(1440L, daily.intervalMinutes)
        assertEquals(15L, daily.flexMinutes)
    }

    @Test
    fun `periodic WorkManager request carries constraints interval and flex`() {
        val request = AutoBackupScheduler.buildPeriodicRequest(
            BackupSchedule.spec(PersistedSettings(backupIntervalMinutes = 60)),
        )

        val spec = request.workSpec
        assertEquals(60L * 60_000L, spec.intervalDuration)
        assertEquals(15L * 60_000L, spec.flexDuration)
        assertTrue(spec.constraints.requiresBatteryNotLow())
        assertFalse(spec.constraints.requiresCharging())
        assertEquals(NetworkType.NOT_REQUIRED, spec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
        assertEquals(BackupSchedule.BackoffMinutes * 60_000L, spec.backoffDelayDuration)
    }

    @Test
    fun `policy disables auto backup when the SAF grant is missing`() {
        assertEquals(
            AutoBackupAction.Cancel,
            AutoBackupPolicy.decide(
                autoBackup = false,
                isTreeUri = true,
                permissionGranted = true,
            ),
        )
        assertEquals(
            AutoBackupAction.DisablePermissionLost,
            AutoBackupPolicy.decide(
                autoBackup = true,
                isTreeUri = false,
                permissionGranted = true,
            ),
        )
        assertEquals(
            AutoBackupAction.DisablePermissionLost,
            AutoBackupPolicy.decide(
                autoBackup = true,
                isTreeUri = true,
                permissionGranted = false,
            ),
        )
        assertEquals(
            AutoBackupAction.Schedule,
            AutoBackupPolicy.decide(
                autoBackup = true,
                isTreeUri = true,
                permissionGranted = true,
            ),
        )
    }

    @Test
    fun `visible backups hide parts and non-app files newest first`() {
        val files = listOf(
            BackupFileInfo("1", "eireader-backup-20251231-000000.zip", 100, sizeBytes = 10),
            BackupFileInfo("2", "eireader-auto-20260102-000000.zip", 300, sizeBytes = 30),
            BackupFileInfo("3", "eireader-auto-20260103-000000.zip.part", 400),
            BackupFileInfo("4", "holiday.zip", 500),
            BackupFileInfo("5", "eireader-backup-20260102-120000.zip", 300, sizeBytes = 20),
            BackupFileInfo("6", "mirutime-auto-20260101-000000.zip", 200),
        )

        val visible = BackupRotation.visibleBackups(files)

        assertEquals(
            listOf(
                "eireader-backup-20260102-120000.zip",
                "eireader-auto-20260102-000000.zip",
                "mirutime-auto-20260101-000000.zip",
                "eireader-backup-20251231-000000.zip",
            ),
            visible.map { it.displayName },
        )
        assertEquals(20L, visible.first().sizeBytes)
    }

    @Test
    fun `visible backups fall back to name order when timestamps are unknown`() {
        val files = listOf(
            BackupFileInfo("1", "eireader-auto-20260101-000000.zip", 0L),
            BackupFileInfo("2", "eireader-auto-20260103-000000.zip", 0L),
            BackupFileInfo("3", "eireader-backup-20260102-000000.zip", 0L),
        )

        assertEquals(
            listOf(
                "eireader-backup-20260102-000000.zip",
                "eireader-auto-20260103-000000.zip",
                "eireader-auto-20260101-000000.zip",
            ),
            BackupRotation.visibleBackups(files).map { it.displayName },
        )
    }

    @Test
    fun `forced one-time backup runs while auto is off and never flips the auto switch`() {
        // Auto off + valid tree + grant: the forced run is allowed (not Cancel).
        assertEquals(
            AutoBackupAction.Schedule,
            AutoBackupPolicy.decide(
                autoBackup = false,
                isTreeUri = true,
                permissionGranted = true,
                force = true,
            ),
        )
        // Auto off + lost grant: stop after cleanup, never call disablePermissionLost.
        assertEquals(
            AutoBackupAction.DisablePermissionLost,
            AutoBackupPolicy.decide(
                autoBackup = false,
                isTreeUri = true,
                permissionGranted = false,
                force = true,
            ),
        )
        assertFalse(AutoBackupPolicy.shouldDisableAutoBackupOnLost(force = true, autoBackup = false))
        // Periodic / legacy non-forced run with auto off is still cancelled.
        assertEquals(
            AutoBackupAction.Cancel,
            AutoBackupPolicy.decide(
                autoBackup = false,
                isTreeUri = true,
                permissionGranted = true,
                force = false,
            ),
        )
        // Forced run with auto on + lost grant keeps the old disable behavior.
        assertEquals(
            AutoBackupAction.DisablePermissionLost,
            AutoBackupPolicy.decide(
                autoBackup = true,
                isTreeUri = true,
                permissionGranted = false,
                force = true,
            ),
        )
        assertTrue(AutoBackupPolicy.shouldDisableAutoBackupOnLost(force = true, autoBackup = true))
        assertTrue(AutoBackupPolicy.shouldDisableAutoBackupOnLost(force = false, autoBackup = true))
    }

    @Test
    fun `run now uses the shared policy with persisted auto backup and force`() {
        val scheduler = source("src/main/java/dev/eireader/app/features/settings/backup/AutoBackupScheduler.kt")
        val runNow = scheduler.substringAfter("fun runNow(")
            .substringBefore("fun disablePermissionLost(")
        assertTrue(runNow.contains("autoBackup = settings.autoBackup,"))
        assertTrue(runNow.contains("force = force,"))
        assertFalse(runNow.contains("autoBackup = true"))
        val lost = runNow.substringAfter("if (action == AutoBackupAction.DisablePermissionLost)")
            .substringBefore("if (action == AutoBackupAction.Cancel)")
        assertTrue(lost.contains("SafBackupTree.cleanupParts"))
        assertTrue(
            Regex("""if \(AutoBackupPolicy\.shouldDisableAutoBackupOnLost\(force, settings\.autoBackup\)\)\s*\{\s*disablePermissionLost\(context\)""")
                .containsMatchIn(lost),
        )
    }

    @Test
    fun `run now input data only carries the force flag for forced runs`() {
        assertTrue(
            AutoBackupScheduler.runNowRequestData(force = true)
                .getBoolean(AutoBackupWorker.InputForce, false),
        )
        assertFalse(
            AutoBackupScheduler.runNowRequestData(force = false)
                .getBoolean(AutoBackupWorker.InputForce, false),
        )
        assertEquals(androidx.work.Data.EMPTY, AutoBackupScheduler.runNowRequestData(force = false))
    }

    @Test
    fun `forced worker run retries when a manual operation owns the monitor`() {
        val worker = source("src/main/java/dev/eireader/app/features/settings/backup/AutoBackupWorker.kt")
        assertTrue(worker.contains("runScheduledBackup(app, treeUri, settings, force)"))
        val notOwned = worker.substringAfter("if (!ownsMonitor)")
            .substringBefore("val part =")
        assertTrue(notOwned.contains("if (!force) return Result.success()"))
        val contention = notOwned.substringAfter("AutoBackupRetryPolicy.decide(runAttemptCount)")
        assertTrue(contention.contains("AutoBackupAttemptDecision.Retry -> Result.retry()"))
        assertTrue(contention.contains("AutoBackupAttemptDecision.GiveUp ->"))
        assertTrue(contention.contains("Result.failure()"))
        assertTrue(contention.contains("BackupNotifications.notifyResult("))
        assertFalse(notOwned.contains("BackupOperationMonitor.finish"))
    }

    @Test
    fun `monitor contention retries are bounded by the same attempt policy`() {
        assertTrue(AutoBackupRetryPolicy.MaxAttempts > 1)
        assertEquals(
            AutoBackupAttemptDecision.Retry,
            AutoBackupRetryPolicy.decide(AutoBackupRetryPolicy.MaxAttempts - 2),
        )
        assertEquals(
            AutoBackupAttemptDecision.GiveUp,
            AutoBackupRetryPolicy.decide(AutoBackupRetryPolicy.MaxAttempts - 1),
        )
        val worker = source("src/main/java/dev/eireader/app/features/settings/backup/AutoBackupWorker.kt")
        val notOwned = worker.substringAfter("if (!ownsMonitor)")
            .substringBefore("val part =")
        assertTrue(notOwned.contains("AutoBackupRetryPolicy.decide(runAttemptCount)"))
    }

    @Test
    fun `deleting an already missing backup document counts as success`() {
        assertTrue(SafBackupTree.deleteFailureIsSuccess(FileNotFoundException("gone")))
        assertFalse(SafBackupTree.deleteFailureIsSuccess(SecurityException("denied")))
        assertFalse(SafBackupTree.deleteFailureIsSuccess(IllegalStateException("provider")))
        val tree = source("src/main/java/dev/eireader/app/features/settings/backup/SafBackupTree.kt")
        assertTrue(tree.contains("deleteFailureIsSuccess(e)"))
    }

    @Test
    fun `notification content maps restore stages to monotonic percentages`() {
        val validating = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.VALIDATING, 1, 1),
        )
        val extracting = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.EXTRACTING, 1, 2),
        )
        val database = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.DATABASE, 1, 1),
        )
        val files = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.FILES, 1, 1),
        )
        val settings = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.SETTINGS, 1, 1),
        )
        val cache = BackupNotificationContentFactory.restore(
            RestoreProgress(RestoreStage.CACHE, 1, 1),
        )

        assertEquals(5, validating.percent)
        assertEquals(20, extracting.percent)
        assertEquals(70, database.percent)
        assertEquals(90, files.percent)
        assertEquals(97, settings.percent)
        assertEquals(100, cache.percent)
        assertEquals(R.string.backup_stage_database, database.textRes)
        assertTrue(validating.percent <= extracting.percent)
        assertTrue(extracting.percent <= database.percent)
        assertTrue(database.percent <= files.percent)
        assertTrue(files.percent <= settings.percent)
        assertTrue(settings.percent <= cache.percent)
        assertEquals(100, BackupNotificationContentFactory.backup(150).percent)
        assertEquals(0, BackupNotificationContentFactory.backup(-1).percent)
    }

    @Test
    fun `failed backup cleanup deletes tree and picker outputs only on failure`() {
        assertEquals(
            emptyList<String>(),
            BackupOutputCleanup.targets(
                success = true,
                treeDocument = "tree-doc",
                pickerDocument = "picker-doc",
            ),
        )
        assertEquals(
            listOf("picker-doc"),
            BackupOutputCleanup.targets(
                success = false,
                treeDocument = null,
                pickerDocument = "picker-doc",
            ),
        )
        assertEquals(
            listOf("tree-doc", "picker-doc"),
            BackupOutputCleanup.targets(
                success = false,
                treeDocument = "tree-doc",
                pickerDocument = "picker-doc",
            ),
        )
        assertEquals(
            emptyList<String>(),
            BackupOutputCleanup.targets(
                success = true,
                treeDocument = "tree-doc",
                pickerDocument = "picker-doc",
            ),
        )
        assertEquals(
            listOf("tree-doc"),
            BackupOutputCleanup.targets(
                success = false,
                treeDocument = "tree-doc",
                pickerDocument = null,
            ),
        )
    }

    @Test
    fun `known backup errors map to localized resources`() {
        assertEquals(
            R.string.backup_notification_busy,
            BackupErrorMessages.resourceFor("Another backup or restore is already running"),
        )
        assertEquals(
            R.string.st_backup_error_no_space,
            BackupErrorMessages.resourceFor("Not enough free space for backup archive"),
        )
        assertEquals(
            R.string.st_backup_error_too_large,
            BackupErrorMessages.resourceFor("Entry is too large: files/book.epub"),
        )
        assertEquals(
            R.string.st_backup_error_unsupported_format,
            BackupErrorMessages.resourceFor("Unsupported backup format 99"),
        )
        assertEquals(
            R.string.st_backup_error_create_failed,
            BackupErrorMessages.resourceFor("Cannot create a backup document in the selected folder"),
        )
        assertEquals(
            R.string.st_backup_error_finalize_failed,
            BackupErrorMessages.resourceFor("Cannot finalize the backup document"),
        )
        assertEquals(
            R.string.st_backup_error_open_failed,
            BackupErrorMessages.resourceFor("Cannot open backup destination"),
        )
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.resourceFor("Backup archive is empty"),
        )
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.resourceFor("manifest.json is not a valid EIReader backup manifest"),
        )
        assertEquals(
            R.string.st_backup_error_too_large,
            BackupErrorMessages.resourceFor("Too many reader assets for backup"),
        )
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.resourceFor("Backup path escapes its destination: ../secret"),
        )
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.resourceFor("Backup checksum does not match the manifest: files/book.epub"),
        )
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.resourceFor("Restore validation failed"),
        )
        assertNull(BackupErrorMessages.resourceFor("unmapped internal error"))
        assertNull(BackupErrorMessages.resourceFor(null))
    }

    @Test
    fun `unknown internal errors fall back to the generic title not raw text`() {
        val leak = "Backup path escapes its destination: /data/user/0/secret/file"
        assertEquals(
            R.string.st_backup_error_invalid_archive,
            BackupErrorMessages.localizedResFor(leak, R.string.st_backup_failed),
        )
        assertEquals(
            R.string.st_backup_failed,
            BackupErrorMessages.localizedResFor("unmapped internal error /secret/path", R.string.st_backup_failed),
        )
        assertEquals(
            R.string.st_backup_restore_failed_title,
            BackupErrorMessages.localizedResFor(null, R.string.st_backup_restore_failed_title),
        )
        assertEquals(
            R.string.backup_notification_busy,
            BackupErrorMessages.localizedResFor("Another backup or restore is already running", R.string.st_backup_failed),
        )
    }

    @Test
    fun `worker notifications use their own id separate from the manual service`() {
        assertTrue(BackupNotifications.WorkerProgressId != BackupNotifications.ForegroundId)
        val worker = source("src/main/java/dev/eireader/app/features/settings/backup/AutoBackupWorker.kt")
        assertTrue(worker.contains("BackupNotifications.workerForegroundInfo("))
        assertFalse(worker.contains("BackupNotifications.foregroundInfo("))
        assertFalse(worker.contains("ForegroundInfo(ForegroundId"))
        val notifications = source("src/main/java/dev/eireader/app/features/settings/backup/BackupNotifications.kt")
        assertTrue(Regex("""ForegroundInfo\(\s*notificationId,""").containsMatchIn(notifications))
        assertTrue(notifications.contains("foregroundInfo(WorkerProgressId, context, content, cancelable = false)"))
    }

    @Test
    fun `worker claims and finishes only its own monitor after foreground setup`() {
        val worker = source("src/main/java/dev/eireader/app/features/settings/backup/AutoBackupWorker.kt")
        assertTrue(
            worker.indexOf("setForegroundProgress(initial)") <
                worker.indexOf("BackupOperationMonitor.beginIfIdle("),
        )
        assertTrue(
            Regex(
                """beginIfIdle\(\s*BackupOperationKind\.Backup,\s*WorkerMonitorOwner,\s*cancellable = false,?\s*\)""",
            ).containsMatchIn(worker),
        )
        assertTrue(worker.contains("if (!ownsMonitor)"))
        val cancelCatch = worker.substringAfter("catch (e: CancellationException)")
            .substringBefore("catch (e: Exception)")
        assertTrue(cancelCatch.contains("owner = WorkerMonitorOwner"))
        assertTrue(cancelCatch.contains("throw e"))
        val finallyBlock = worker.substringAfter("} finally {")
            .substringBefore("private fun failureResult")
        assertTrue(
            Regex(
                """if \(ownsMonitor\) \{\s*BackupOperationMonitor\.finish\(\s*kind = BackupOperationKind\.Backup,\s*success = false,\s*message = app\.getString\(R\.string\.backup_notification_failed_title\),\s*owner = WorkerMonitorOwner,\s*\)""",
            ).containsMatchIn(finallyBlock),
        )
        assertTrue(finallyBlock.contains("if (!foreground) BackupNotifications.clearProgress(app)"))
    }

    @Test
    fun `service only touches the monitor it owns and rejects a worker-owned start`() {
        val service = source("src/main/java/dev/eireader/app/features/settings/backup/BackupOperationService.kt")
        val start = service.substringAfter("BackupOperationRequest.ActionBackup,")
            .substringBefore("override fun onDestroy()")
        assertTrue(
            Regex(
                """beginIfIdle\(\s*request\.kind\.monitorKind\(\),\s*MonitorOwner,\s*cancellable = true,?\s*\)""",
            ).containsMatchIn(start),
        )
        val reject = start.substringAfter("if (!BackupOperationMonitor.beginIfIdle")
        assertTrue(reject.contains("running.set(false)"))
        assertTrue(reject.contains("BackupNotifications.notifyBusy("))
        assertTrue(reject.contains("stopSelf()"))
        val cancel = service.substringAfter("BackupOperationRequest.ActionCancel ->")
            .substringBefore("BackupOperationRequest.ActionBackup,")
        assertTrue(cancel.contains("if (monitorOwned.get() && current.running)"))
        assertTrue(cancel.contains("owner = MonitorOwner"))
        val destroy = service.substringAfter("override fun onDestroy()")
            .substringBefore("private fun startForegroundNotification")
        assertTrue(destroy.contains("if (monitorOwned.getAndSet(false))"))
        assertTrue(destroy.contains("owner = MonitorOwner"))
        val executeFinally = service.substringAfter("} finally {")
            .substringBefore("private suspend fun runBackup")
        assertTrue(executeFinally.contains("if (monitorOwned.compareAndSet(true, false))"))
        assertTrue(executeFinally.contains("owner = MonitorOwner"))
    }

    private fun source(relative: String): String = sequenceOf(
        java.io.File(relative),
        java.io.File("app/$relative"),
        java.io.File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `notification status requires runtime app and channel permission`() {
        assertFalse(notificationDeliveryAllowed(false, true, false))
        assertFalse(notificationDeliveryAllowed(true, false, false))
        assertFalse(notificationDeliveryAllowed(true, true, true))
        assertTrue(notificationDeliveryAllowed(true, true, false))
    }
}
