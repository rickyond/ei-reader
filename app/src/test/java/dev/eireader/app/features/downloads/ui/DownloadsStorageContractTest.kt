package dev.eireader.app.features.downloads.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Downloads must not keep a second cleanup list: every bucket is named and
// cleared once in Settings > Data and storage.
class DownloadsStorageContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val locales = listOf(
        "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
        "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
    )

    @Test
    fun `downloads storage row opens the single data and storage screen`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("onOpenStorage: () -> Unit = {}"))
        assertTrue(downloads.contains("R.string.dl_storage_manage"))
        assertTrue(downloads.contains("onClick = onOpenStorage"))
        assertFalse(downloads.contains("DownloadSettingsSheet"))
        assertFalse(downloads.contains("CleanupKind"))
        assertFalse(downloads.contains("dl_cleanup"))
        assertFalse(downloads.contains("dl_settings"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("onOpenStorage = { navController.navigate(SettingsRoutes.Data) }"))
    }

    @Test
    fun `data screen surfaces a failed bucket clear`() {
        val data = source("src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt")
        assertTrue(data.contains("val result = runCancellable { storage.clear(bucket) }"))
        assertTrue(data.contains("if (result.isFailure)"))
        assertTrue(data.contains("R.string.st_data_clear_failed"))
    }

    @Test
    fun `storage card reuses data labels, hides empty buckets and describes the bar`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        for (label in listOf(
            "st_data_manga",
            "st_data_manga_translations",
            "st_data_images",
            "st_data_novels",
            "st_data_video",
            "st_data_database",
        )) {
            assertTrue("missing shared label $label", downloads.contains("R.string.$label"))
        }
        for (old in listOf(
            "dl_storage_cache",
            "dl_storage_images",
            "dl_storage_texts",
            "dl_storage_database",
            "dl_storage_video",
            "dl_storage_manga_translations",
        )) {
            assertFalse("old bucket label $old still used", downloads.contains("R.string.$old"))
        }
        assertTrue(downloads.contains("slices.filter { it.bytes > 0L }"))
        assertTrue(downloads.contains("R.string.dl_storage_empty"))
        assertTrue(downloads.contains("EiStorageBar("))
        assertTrue(downloads.contains("R.string.dl_storage_bar_cd"))
        assertTrue(downloads.contains("semantics(mergeDescendants = true)"))
        // The proportional bar itself lives in :ui-kit and keeps the
        // clearAndSetSemantics summary for TalkBack.
        val bar = source("ui-kit/src/main/java/dev/eireader/uikit/EiStorageBar.kt")
        assertTrue(bar.contains("clearAndSetSemantics"))
        assertTrue(bar.contains("contentDescription"))
        assertTrue(bar.contains("weight(slice.bytes.toFloat())"))
        assertTrue(bar.contains("this.contentDescription = contentDescription"))
        assertTrue(bar.contains("EiRadius.Split"))
        assertTrue(bar.contains("EiSpace.Xxs"))
    }

    @Test
    fun `downloaded rows show per book size only when bytes are known`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("s.downloadedIndexes.sumOf { s.sizeBytes[it] ?: 0L }"))
        assertTrue(downloads.contains("sizeBytes = downloadedBytes"))
        assertTrue(downloads.contains("if (work.sizeBytes > 0L)"))
        assertTrue(downloads.contains("R.string.dl_work_chapters_size_fmt"))
        assertTrue(downloads.contains("formatBytes(work.sizeBytes, LocalEiLocale.current)"))
    }

    @Test
    fun `manage chapters sheet downloads or removes one chapter at a time`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("ManageChaptersSheet("))
        assertTrue(downloads.contains("chapterManagerRows("))
        assertTrue(downloads.contains("engine.enqueueNow(work.bookUrl, listOf(row.index))"))
        assertTrue(downloads.contains("engine.deleteChaptersNow(work.bookUrl, setOf(row.index))"))
        assertTrue(downloads.contains("R.string.dl_manage_chapters"))
        assertTrue(downloads.contains("R.string.dl_chapter_download_cd"))
        assertTrue(downloads.contains("R.string.dl_chapter_delete_cd"))
        assertTrue(downloads.contains("manageFor = work"))
    }

    @Test
    fun `download preferences are persisted switches wired to worker constraints`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("R.string.dl_prefs_title"))
        assertTrue(downloads.contains("AppSettings.downloadWifiOnly = it"))
        assertTrue(downloads.contains("AppSettings.downloadChargingOnly = it"))
        assertTrue(downloads.contains("AppSettings.libraryAutoDownload = it"))
        assertTrue(downloads.contains("app.syncDownloadConstraints()"))
        val scheduler = source("src/main/java/dev/eireader/app/features/downloads/data/WorkManagerDownloadScheduler.kt")
        assertTrue(scheduler.contains("wifiOnly: () -> Boolean"))
        assertTrue(scheduler.contains("chargingOnly: () -> Boolean"))
        assertTrue(scheduler.contains("workManager.updateWork(request)"))
        // updateWork replaces the WorkSpec, so the rebuilt request must carry
        // the book id again or DownloadWorker fails immediately.
        assertTrue(scheduler.contains(".setInputData(workDataOf(DownloadWorker.KEY_BOOK_ID to bookId))"))
        assertTrue(scheduler.contains(".setId(info.id)"))
        assertTrue(scheduler.contains("addTag(bookTag(bookId))"))
        assertTrue(scheduler.contains("it.startsWith(\"\$TAG-\")"))
        val app = source("src/main/java/dev/eireader/app/EiApp.kt")
        assertTrue(app.contains("wifiOnly = { AppSettings.downloadWifiOnly }"))
        assertTrue(app.contains("chargingOnly = { AppSettings.downloadChargingOnly }"))
        val persistence = source("src/main/java/dev/eireader/app/features/settings/data/SettingsPersistence.kt")
        assertTrue(persistence.contains("GLOBAL_APP_DOWNLOAD_WIFI_ONLY"))
        assertTrue(persistence.contains("GLOBAL_APP_DOWNLOAD_CHARGING_ONLY"))
    }

    @Test
    fun `queue rows open the book and offer bulk pause, resume, retry and confirmed cancel all`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("activeRows.bulkPauseIds()"))
        assertTrue(downloads.contains("activeRows.bulkResumeIds()"))
        assertTrue(downloads.contains("activeRows.bulkRetryIds()"))
        assertTrue(downloads.contains("R.string.dl_bulk_pause_all"))
        assertTrue(downloads.contains("R.string.dl_bulk_resume_all"))
        assertTrue(downloads.contains("R.string.dl_bulk_retry_all"))
        assertTrue(downloads.contains("R.string.dl_bulk_cancel_all"))
        assertTrue(downloads.contains("pendingCancelAll = true"))
        assertTrue(downloads.contains("R.string.dl_confirm_cancel_all_desc"))
        assertTrue(downloads.contains("engine.cancelNow(it)"))
        assertTrue(downloads.contains("onClick = { onOpenBook(row.bookUrl) }"))
    }

    @Test
    fun `downloads list exposes search, kind filter and sort controls`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("EiSearchBar("))
        assertTrue(downloads.contains("R.string.dl_search_hint"))
        assertTrue(downloads.contains("shown.filterRows(query, filter).sortRows(sort)"))
        assertTrue(downloads.contains("DownloadFilter.All to R.string.dl_filter_all"))
        assertTrue(downloads.contains("DownloadFilter.Manga to R.string.dl_filter_manga"))
        assertTrue(downloads.contains("DownloadSort.Size to R.string.dl_sort_size"))
        assertTrue(downloads.contains("R.string.dl_filter_empty"))
        assertTrue(downloads.contains("filter = DownloadFilter.All"))
    }

    @Test
    fun `empty states offer a library action and queue header summarizes status`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("onOpenLibrary: () -> Unit = {}"))
        assertTrue(downloads.contains("EiEmptyState("))
        assertTrue(downloads.contains("R.string.dl_browse_library"))
        assertTrue(downloads.contains("onAction = onOpenLibrary"))
        assertTrue(!downloads.contains("SectionMessage"))
        assertTrue(downloads.contains("activeRows.queueSummary()"))
        assertTrue(downloads.contains("R.string.dl_summary_active_fmt"))
        assertTrue(downloads.contains("R.string.dl_summary_paused_fmt"))
        assertTrue(downloads.contains("R.string.dl_summary_blocked_fmt"))
        assertTrue(downloads.contains("R.string.dl_summary_failed_fmt"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(
            shell.contains("onOpenLibrary = { navigateFrom(navController, EiDestination.Library.route) }"),
        )
    }

    @Test
    fun `storage cleanup row strings exist in all 11 locales`() {
        val keys = listOf(
            "dl_storage_manage",
            "dl_storage_manage_sub",
            "dl_storage_title",
            "dl_storage_empty",
            "dl_storage_bar_cd",
            "dl_browse_library",
            "dl_empty_done_desc",
            "dl_empty_active_desc",
            "dl_summary_active_fmt",
            "dl_summary_paused_fmt",
            "dl_summary_blocked_fmt",
            "dl_summary_failed_fmt",
            "dl_work_chapters_size_fmt",
            "dl_search_hint",
            "dl_filter_all",
            "dl_filter_text",
            "dl_filter_manga",
            "dl_sort_recent",
            "dl_sort_title",
            "dl_sort_size",
            "dl_filter_empty",
            "dl_filter_clear",
            "dl_bulk_pause_all",
            "dl_bulk_resume_all",
            "dl_bulk_retry_all",
            "dl_bulk_cancel_all",
            "dl_confirm_cancel_all_desc",
            "dl_manage_chapters",
            "dl_manage_chapters_sub",
            "dl_manage_empty",
            "dl_chapter_not_downloaded",
            "dl_chapter_download_cd",
            "dl_chapter_delete_cd",
            "dl_chapter_status_size_fmt",
            "dl_prefs_title",
            "dl_prefs_wifi_only",
            "dl_prefs_wifi_only_desc",
            "dl_prefs_charging_only",
            "dl_prefs_charging_only_desc",
        )
        for (locale in locales) {
            val xml = source("src/main/res/$locale/strings.xml")
            for (key in keys) {
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
            assertFalse("$locale still has duplicate cleanup strings", xml.contains("name=\"dl_cleanup"))
            assertFalse("$locale still has old bucket labels", xml.contains("name=\"dl_storage_cache\""))
            // The storage bar content description formats one string argument;
            // a bare %1 crashes stringResource in that locale.
            val barCd = Regex("name=\"dl_storage_bar_cd\"[^>]*>([^<]*)<").find(xml)?.groupValues?.get(1)
            assertTrue("$locale storage bar cd must use %1\$s", barCd?.contains("%1\$s") == true)
        }
    }

    @Test
    fun `removed download queue strings stay out of every locale`() {
        val orphans = listOf(
            "dl_in_progress_fmt",
            "dl_completed_fmt",
            "dl_delete_cd",
            "dl_source_summary_fmt",
            "dl_work_translations_fmt",
            "dl_action_download_translated",
            "dl_action_download_translated_sub",
            "dl_action_translate_all",
            "dl_action_translate_all_sub",
            "dl_toast_translated",
            "dl_queue_paused",
            "dl_job_chapters_fmt",
            "dl_job_with_translation",
            "dl_error_fmt",
        )
        for (locale in locales) {
            val xml = source("src/main/res/$locale/strings.xml")
            for (key in orphans) {
                assertFalse("$locale still has orphan $key", xml.contains("name=\"$key\""))
            }
        }
    }
}
