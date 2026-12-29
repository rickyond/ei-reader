package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import dev.eireader.app.features.library.data.LibraryUpdateStatus
import dev.eireader.app.features.updates.data.AppUpdateResult
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryUpdatesSettingsScreensTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val updatesCard: String
        get() = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
            .substringAfter("fun UpdatesSettingsScreen(")

    @Test
    fun `updates page shows installed version and library check status`() {
        val page = updatesCard
        assertTrue(page.contains("SettingsInfoRow("))
        assertTrue(page.contains("BuildConfig.VERSION_NAME"))
        assertTrue(page.contains("R.string.updates_check_now"))
        assertTrue(page.contains("app.libraryUpdateService.checkAll"))
        assertTrue(page.contains("R.string.updates_last_run_fmt"))
        assertTrue(page.contains("R.string.updates_next_fmt"))
        assertTrue(page.contains("showWaitingForCharging("))
        assertTrue(page.contains("s.libraryLastRunFailed"))
    }

    @Test
    fun `updates page explains release notes and notification permission`() {
        val page = updatesCard
        val sheet = source("src/main/java/dev/eireader/app/features/settings/ui/AppUpdateSheet.kt")
        assertTrue(sheet.contains("R.string.st_updates_release_notes"))
        assertTrue(sheet.contains("current.body.trim()"))
        assertTrue(page.contains("R.string.st_updates_notifications"))
        assertTrue(page.contains("BackupNotifications.canPostNotifications(context)"))
        assertTrue(page.contains("openNotificationSettings(context)"))
    }

    @Test
    fun `updates page shows last run summary and opens results`() {
        val page = updatesCard
        assertTrue(page.contains("R.string.st_updates_last_summary_fmt"))
        assertTrue(page.contains("s.libraryLastChecked"))
        assertTrue(page.contains("s.libraryLastUpdated"))
        assertTrue(page.contains("s.libraryLastFailed"))
        assertTrue(page.contains("s.libraryLastSkipped"))
        assertTrue(page.contains("R.string.st_updates_view_results"))
        assertTrue(page.contains("onClick = onOpenUpdates"))
        val scheduler = source("src/main/java/dev/eireader/app/features/library/data/LibraryUpdateScheduler.kt")
        assertTrue(scheduler.contains("AppSettings.libraryLastChecked = summary.checked"))
        assertTrue(scheduler.contains("AppSettings.libraryLastUpdated = summary.updated"))
        assertTrue(scheduler.contains("AppSettings.libraryLastFailed = summary.failed"))
        assertTrue(scheduler.contains("AppSettings.libraryLastSkipped = summary.skipped"))
    }

    @Test
    fun `when to run group shares constraints with both schedulers`() {
        val page = updatesCard
        assertTrue(page.contains("R.string.st_updates_when_to_run"))
        assertTrue(page.contains("AppUpdateScheduler.sync(context, settings)"))
        val appScheduler = source("src/main/java/dev/eireader/app/features/updates/data/AppUpdateScheduler.kt")
        assertTrue(appScheduler.contains("LibraryUpdateSchedule.spec(settings)"))
        assertTrue(appScheduler.contains("setRequiresCharging(schedule.requiresCharging)"))
        assertTrue(appScheduler.contains("setRequiresBatteryNotLow(schedule.requiresBatteryNotLow)"))
    }

    @Test
    fun `app update check records last check and offers remind or skip`() {
        val page = updatesCard
        val sheet = source("src/main/java/dev/eireader/app/features/settings/ui/AppUpdateSheet.kt")
        assertTrue(page.contains("R.string.st_updates_app_last_check_fmt"))
        assertTrue(page.contains("AppUpdateSheet("))
        assertTrue(page.contains("onChecked = { now = it }"))
        assertTrue(sheet.contains("s.appUpdateLastCheckedAt = now"))
        assertTrue(sheet.contains("onChecked(now)"))
        assertTrue(sheet.contains("AppUpdateChecker(fetch).check(BuildConfig.VERSION_NAME)"))
        assertTrue(sheet.contains("R.string.st_updates_remind_later"))
        assertTrue(sheet.contains("AppUpdateScheduler.RemindLaterMs"))
        assertTrue(sheet.contains("s.appUpdateRemindAt"))
        assertTrue(sheet.contains("R.string.st_updates_skip_version"))
        assertTrue(sheet.contains("s.appUpdateSkippedVersion = current.version"))
        assertTrue(sheet.contains("R.string.st_updates_retry"))
        val worker = source("src/main/java/dev/eireader/app/features/updates/data/AppUpdateWorker.kt")
        assertTrue(worker.contains("AppUpdateScheduler.shouldNotify("))
        assertTrue(worker.contains("AppSettings.appUpdateLastCheckedAt = now"))
    }

    @Test
    fun `update scope and problem source retry are wired`() {
        val page = updatesCard
        assertTrue(page.contains("R.string.st_updates_scope"))
        assertTrue(page.contains("LibraryUpdateScope.entries"))
        assertTrue(page.contains("s.libraryUpdateScope"))
        assertTrue(page.contains("LibraryUpdateScheduler.sourceHealth"))
        assertTrue(page.contains("R.string.st_updates_problem_sources"))
        assertTrue(page.contains("val summary = app.libraryUpdateService.checkSource(sourceId)"))
        assertTrue(page.contains("LibraryUpdateScheduler.recordRun(summary)"))
        assertTrue(page.contains("checkSource(sourceId)"))
        assertTrue(page.contains("listOf(0, 6, 12, 24, 72, 168)"))
        val service = source("src/main/java/dev/eireader/app/features/library/data/LibraryUpdateService.kt")
        assertTrue(service.contains("scope.includes(it.shelfId)"))
        assertTrue(service.contains("updateScope().includes(row.shelfId)"))
        assertTrue(service.contains("libraryBookKey(row.installId, row.url)"))
        assertTrue(service.contains("suspend fun checkSource("))
        assertTrue(service.contains("LibraryUpdateScheduler.updateSourceHealth("))
        val retryBlock = page.substringAfter("fun retrySource(")
            .substringBefore("// Immediate reschedule")
        assertTrue(retryBlock.contains("AppSettings.libraryLastRunFailed = true"))
        assertTrue(retryBlock.contains("LibraryUpdateScheduler.recordFailure(t.message)"))
        assertTrue(retryBlock.contains("AppSettings.libraryLastRunAt = System.currentTimeMillis()"))
    }

    @Test
    fun `pending digest flush is re-armed on permission grant resume and startup`() {
        val page = updatesCard
        val resumeBlock = page.substringAfter("DisposableEffect(lifecycleOwner)")
            .substringBefore("LaunchedEffect(Unit)")
        assertTrue(resumeBlock.contains("LibraryUpdateNotifications.reschedulePendingDigest(context)"))
        assertTrue(page.contains("if (notificationsAllowed) LibraryUpdateNotifications.reschedulePendingDigest(context)"))
        val notifications = source(
            "src/main/java/dev/eireader/app/features/library/data/LibraryUpdateNotifications.kt",
        )
        assertTrue(notifications.contains("fun reschedulePendingDigest("))
        assertTrue(notifications.contains("shouldSchedulePendingDigest("))
        val app = source("src/main/java/dev/eireader/app/EiApp.kt")
        assertTrue(app.contains("LibraryUpdateNotifications.reschedulePendingDigest(this@EiApp)"))
    }

    @Test
    fun `auto download and quiet hours are wired on the updates page`() {
        val page = updatesCard
        assertTrue(page.contains("R.string.st_updates_auto_download"))
        assertTrue(page.contains("s.libraryAutoDownload"))
        assertTrue(page.contains("R.string.st_updates_quiet_hours"))
        assertTrue(page.contains("quietHourSheet"))
        assertTrue(page.contains("s.libraryQuietStartHour"))
        assertTrue(page.contains("s.libraryQuietEndHour"))
        assertTrue(page.contains("R.string.st_updates_errors_only"))
        assertTrue(page.contains("s.libraryErrorsOnly"))
        assertTrue(page.contains("R.string.st_updates_daily_digest"))
        assertTrue(page.contains("s.libraryDailyDigest"))
        val service = source("src/main/java/dev/eireader/app/features/library/data/LibraryUpdateService.kt")
        assertTrue(service.contains("libraryBookKey(it.installId, it.url) in muted"))
        assertTrue(service.contains("libraryBookKey(row.installId, row.url) in mutedBooks()"))
        assertTrue(service.contains("runAutoDownload("))
        val app = source("src/main/java/dev/eireader/app/EiApp.kt")
        assertTrue(app.contains("autoDownload = ::autoDownloadNewChapters"))
        assertTrue(app.contains("enqueueNow(bookUrl, indexes.toList())"))
        assertFalse(app.contains("NET_CAPABILITY_NOT_METERED"))
        assertFalse(app.contains("isCharging(this)"))
        val scheduler = source("src/main/java/dev/eireader/app/features/downloads/data/WorkManagerDownloadScheduler.kt")
        assertTrue(scheduler.contains("NetworkType.UNMETERED"))
        assertTrue(scheduler.contains("setRequiresCharging"))
    }

    @Test
    fun `charging copy matches the scheduler constraints`() {
        val schedule = source("src/main/java/dev/eireader/app/features/library/data/LibraryUpdateSchedule.kt")
        assertTrue(schedule.contains("requiresCharging = settings.updateWhileCharging"))
        assertTrue(schedule.contains("requiresBatteryNotLow = true"))
        val strings = source("src/main/res/values/strings.xml")
        val chargingDesc = strings.substringAfter("name=\"st_updates_charging_desc\">")
            .substringBefore("</string>")
        assertTrue(chargingDesc.contains("charging"))
        assertTrue(chargingDesc.contains("battery"))
    }

    @Test
    fun `update check failure uses the stable localized string`() {
        assertEquals(
            R.string.st_updates_error,
            updateResultMessageRes(AppUpdateResult.Error("failed for https://api.github.com/repos/...")),
        )
    }

    @Test
    fun `library status error never renders the transport message`() {
        assertEquals(
            R.string.st_updates_status_error,
            libraryStatusRes(LibraryUpdateStatus.Error("failed for https://api.example.com/repo")),
        )
        assertEquals(
            R.string.st_updates_status_error,
            libraryStatusRes(LibraryUpdateStatus.Error(null)),
        )
    }

    @Test
    fun `non-error results keep their formatted strings`() {
        assertEquals(
            R.string.st_updates_available_fmt,
            updateResultMessageRes(AppUpdateResult.Available("v1", "url", null)),
        )
        assertEquals(
            R.string.st_updates_latest_fmt,
            updateResultMessageRes(AppUpdateResult.UpToDate("v1")),
        )
        assertEquals(
            R.string.st_updates_no_releases,
            updateResultMessageRes(AppUpdateResult.NoReleases),
        )
    }
}
