package dev.eireader.app.features.dashboard.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesHistoryContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `updates screen shows run history with filter chips`() {
        val screen = source("src/main/java/dev/eireader/app/features/dashboard/ui/UpdatesScreen.kt")

        assertTrue(screen.contains("ChipRail("))
        assertTrue(screen.contains("LibraryRunFilter.entries"))
        assertTrue(screen.contains("filterRunHistory(history, runFilter)"))
        assertTrue(screen.contains("R.string.st_updates_history"))
        assertTrue(screen.contains("R.string.st_updates_run_summary_fmt"))
        assertTrue(screen.contains("runFilterLabelRes("))
    }

    @Test
    fun `status block is one talkback stop and never clipped`() {
        val screen = source("src/main/java/dev/eireader/app/features/dashboard/ui/UpdatesScreen.kt")

        assertTrue(screen.contains("statusDescription = listOf(lastText, nextText).joinToString"))
        assertTrue(screen.contains("clearAndSetSemantics { contentDescription = statusDescription }"))
        val statusBlock = screen.substringAfter("private fun UpdatesHeader(")
            .substringBefore("private fun startsNotificationCheck", missingDelimiterValue = "")
        assertFalse(statusBlock.contains("maxLines = 1"))
    }

    @Test
    fun `settings updates screen wires auto download quiet hours and wrapping status`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
            .substringAfter("fun UpdatesSettingsScreen(")

        assertTrue(page.contains("R.string.st_updates_auto_download"))
        assertTrue(page.contains("s.libraryAutoDownload"))
        assertFalse(page.contains("maxLines = 1"))
        assertTrue(page.contains("quietHourSheet"))
        assertTrue(page.contains("R.string.st_updates_quiet_hours"))
        assertTrue(page.contains("R.string.st_updates_quiet_start"))
        assertTrue(page.contains("R.string.st_updates_errors_only"))
        assertTrue(page.contains("R.string.st_updates_daily_digest"))
        assertTrue(page.contains("clearAndSetSemantics {"))
        assertTrue(page.contains("contentDescription = statusDescription"))
    }

    @Test
    fun `update notification deep links straight to the top book`() {
        val notifications = source(
            "src/main/java/dev/eireader/app/features/library/data/LibraryUpdateNotifications.kt",
        )
        assertTrue(notifications.contains("EXTRA_OPEN_BOOK"))
        assertTrue(notifications.contains("R.string.st_updates_notif_open_book"))
        assertTrue(notifications.contains("libraryUpdateTopTarget(targets)"))
        assertTrue(notifications.contains("flushDigest("))
        assertTrue(notifications.contains("scheduleDigestFlush("))
        assertTrue(notifications.contains("if (posted) markDigestPosted(context, now)"))
        assertTrue(notifications.contains("!(AppSettings.libraryErrorsOnly && failedBooks > 0)"))
        assertTrue(notifications.contains("AppSettings.libraryDailyDigest"))
        assertTrue(notifications.contains("DigestNotificationId = 7303"))
        assertTrue(notifications.contains("if (AppSettings.libraryErrorsOnly) return true"))
        assertTrue(notifications.contains("kind = UpdateNotificationKind.Challenge"))
        assertTrue(notifications.contains("!digestChapters && !AppSettings.libraryErrorsOnly"))
        assertTrue(notifications.contains("settingsStore"))
        assertTrue(notifications.contains("RouteActivity::class.java"))

        val scheduler = source(
            "src/main/java/dev/eireader/app/features/library/data/LibraryUpdateScheduler.kt",
        )
        assertTrue(scheduler.contains("ExistingWorkPolicy.REPLACE"))
        assertFalse(scheduler.contains("ExistingWorkPolicy.KEEP"))

        val worker = source(
            "src/main/java/dev/eireader/app/features/library/data/LibraryUpdateWorker.kt",
        )
        assertTrue(worker.contains("KEY_FLUSH_DIGEST"))
        assertTrue(worker.contains("if (handled) Result.success() else Result.retry()"))
        assertTrue(worker.contains("LibraryUpdateNotifications.notifyChallenge("))
        assertTrue(worker.contains("updatedBooks = summary.updated"))

        val route = source("src/main/java/dev/eireader/app/RouteActivity.kt")
        assertTrue(route.contains("class RouteActivity"))
        assertTrue(route.contains("MainActivity.EXTRA_OPEN_BOOK"))
        assertTrue(route.contains("MainActivity.EXTRA_OPEN_URL"))
        assertTrue(route.contains("AppRoutes.post("))
        assertTrue(route.contains("getSharedPreferences"))
        assertTrue(route.contains("encodeAppRoutes("))
        assertTrue(route.contains("hydrate(context)"))
        assertTrue(route.contains("fun peek(context"))
        assertTrue(route.contains("fun acknowledge(context"))
        assertTrue(route.contains("acknowledgeRouteQueue("))
        assertTrue(route.contains("request.isActionable"))
        assertTrue(route.contains(".commit()"))
        assertFalse(route.contains(".apply()"))
        assertTrue(route.contains("} finally {"))

        val manifest = source("src/main/AndroidManifest.xml")
        val routeBlock = manifest.substringAfter("android:name=\".RouteActivity\"")
            .substringBefore("/>")
        assertTrue(routeBlock.contains("android:exported=\"false\""))

        val main = source("src/main/java/dev/eireader/app/MainActivity.kt")
        assertTrue(main.contains("pendingOpenBook"))
        assertTrue(main.contains("openBookKey = pendingOpenBook.value"))
        assertTrue(main.contains("applyPendingRoute()"))
        assertTrue(main.contains("AppRoutes.peek(this)"))
        assertTrue(main.contains("AppRoutes.acknowledge(this, current)"))
        assertTrue(main.contains("withContext(Dispatchers.IO) { peekPendingRoute() }"))
        assertTrue(main.contains("withContext(Dispatchers.IO) { consumeActiveRoute(current) }"))
        assertTrue(main.contains("isCurrentRouteGeneration("))
        assertTrue(main.contains("activeRoute"))
        assertTrue(main.contains("routeGeneration"))
        assertFalse(main.contains("getStringExtra(EXTRA_OPEN_BOOK)"))
        assertFalse(main.contains("getStringExtra(EXTRA_OPEN_URL)"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("openBookKey: String? = null"))
        assertTrue(shell.contains("routeRequestId: Long = 0L"))
        assertTrue(shell.contains("LaunchedEffect(routeRequestId, openBookKey)"))
        assertTrue(shell.contains("LaunchedEffect(routeRequestId, openWebViewUrl)"))
        assertTrue(shell.contains("navController.navigate(\"book/\${Uri.encode(key)}\")"))
        assertTrue(shell.contains("onOpenBookKeyHandled()"))
        val updates = source("src/main/java/dev/eireader/app/features/dashboard/ui/UpdatesScreen.kt")
        assertTrue(updates.contains("openFromNotificationRequestId"))
        assertTrue(updates.contains("LaunchedEffect(openFromNotification, openFromNotificationRequestId)"))
    }
}
