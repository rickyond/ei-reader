package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import dev.eireader.app.features.settings.data.BackupInspectError
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > Backup contract: busy locking, tri-state copy and locale parity. */
class BackupSettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private fun backupScreen(): String = source(
        "src/main/java/dev/eireader/app/features/settings/ui/BackupSettingsScreen.kt",
    )

    private val locales = listOf(
        "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
        "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
    )

    private fun xml(folder: String): String = source("src/main/res/$folder/strings.xml")

    @Test
    fun `api keys switch is disabled when settings are excluded or while busy`() {
        val screen = backupScreen()
        assertTrue(
            screen.contains("enabled = settings.backupIncludeSettings && !anyBusy"),
        )
        assertTrue(screen.contains("checked = settings.backupIncludeApiKeys"))
    }

    @Test
    fun `every main control and sheet is locked while an operation is busy`() {
        val screen = backupScreen()
        assertTrue(
            Regex("""val anyBusy = operation\.running \|\| pendingOperation != null \|\| restoreInspecting \|\|\s*deleting \|\| runNowQueued""")
                .containsMatchIn(screen),
        )
        val manual = screen.substringAfter("item(key = \"manual\")").substringBefore("item(key = \"auto\")")
        assertEquals(3, Regex("""enabled = !anyBusy,""").findAll(manual).count())
        assertTrue(Regex("""enabled = !anyBusy,\s*onClick = \{""").containsMatchIn(manual))
        assertTrue(screen.contains("if (!anyBusy) intervalSheet = true"))
        assertTrue(screen.contains("if (intervalSheet && !anyBusy) {"))
        assertTrue(screen.contains("onSelect = { if (!anyBusy) settings.backupIntervalMinutes = it }"))
        assertTrue(screen.contains("SettingsSliderRow("))
        assertTrue(
            Regex("""enabled = !anyBusy,\s*onChange = \{ settings\.backupMaxCount""").containsMatchIn(screen),
        )
        assertTrue(screen.contains("enabled = folderReady && !anyBusy"))
    }

    @Test
    fun `run now backs up to the folder immediately even with auto backup off`() {
        val screen = backupScreen()
        val runNow = screen.substringAfter("title = stringResource(R.string.st_backup_run_now)")
            .substringBefore("when {")
        assertTrue(runNow.contains("force = true"))
        assertTrue(!runNow.contains("autoAccess"))
        assertTrue(!screen.contains("st_backup_run_now_off"))
    }

    @Test
    fun `folder backup list refreshes and offers share and confirmed delete`() {
        val screen = backupScreen()
        assertTrue(screen.contains("LaunchedEffect(folderReady, folderUri, refreshKey, operation.finishedAt)"))
        assertTrue(screen.contains("BackupRotation.visibleBackups(SafBackupTree.listBackups(context, tree))"))
        assertTrue(screen.contains("backupsLoaded = false"))
        assertTrue(screen.contains("backups = emptyList()"))
        assertTrue(screen.contains("backupsFolder = null"))
        assertTrue(screen.contains("val backupsCurrent = folderReady && backupsLoaded && backupsFolder == folderUri"))
        assertTrue(screen.contains("if (backupsCurrent && backups.isNotEmpty())"))
        assertTrue(screen.contains("} else if (backupsCurrent)"))
        assertTrue(screen.contains("Icons.Filled.Delete"))
        assertTrue(screen.contains("Icons.Filled.Share"))
        assertTrue(screen.contains("EiConfirmDialog("))
        assertTrue(screen.contains("SafBackupTree.delete(context, tree, deleteTarget)"))
        assertTrue(screen.contains("EiEmptyState("))
        assertTrue(screen.contains("Intent.ACTION_SEND"))
        assertTrue(screen.contains("EXTRA_STREAM"))
        assertTrue(screen.contains("FLAG_GRANT_READ_URI_PERMISSION"))
    }

    @Test
    fun `folder backup row tap restores through the same synchronous handler`() {
        val screen = backupScreen()
        assertTrue(
            Regex(
                """\.clickable\(enabled = !anyBusy, role = Role\.Button\)\s*\{\s*listTree\?\.let \{ tree ->\s*handleRestorePicked\(SafBackupTree\.documentUri\(tree, file\)\)\s*\}\s*\}\s*\.defaultMinSize\(minHeight = EiSize\.Touch\)""",
            ).containsMatchIn(screen),
        )
        val handler = screen.substringAfter("fun handleRestorePicked(uri: Uri?)")
        assertTrue(handler.contains("restoreInspecting = true"))
        assertTrue(handler.contains("restoreUri = uri"))
    }

    @Test
    fun `run now stays locked while queued until the worker starts or times out`() {
        val screen = backupScreen()
        assertTrue(
            Regex("""AutoBackupStatus\.Scheduled -> \{\s*runNowQueued = true""")
                .containsMatchIn(screen),
        )
        assertTrue(screen.contains("LaunchedEffect(runNowQueued)"))
        assertTrue(screen.contains("delay(RunNowQueuedTimeoutMillis)"))
        assertTrue(screen.contains("if (operation.running) runNowQueued = false"))
        assertTrue(screen.contains("enabled = folderReady && !anyBusy"))
    }

    @Test
    fun `worker backup uses the folder run row spinner not the manual row`() {
        val screen = backupScreen()
        assertTrue(
            Regex("""val backupBusy = operation\.running &&\s*operation\.kind == BackupOperationKind\.Backup &&\s*operation\.cancellable""")
                .containsMatchIn(screen),
        )
        assertTrue(
            Regex("""val folderRunBusy = operation\.running &&\s*operation\.kind == BackupOperationKind\.Backup &&\s*!operation\.cancellable""")
                .containsMatchIn(screen),
        )
        val manual = screen.substringAfter("item(key = \"manual\")")
            .substringBefore("item(key = \"auto\")")
        assertTrue(manual.contains("subtitle = if (backupBusy)"))
        assertTrue(manual.contains("trailing = if (backupBusy)"))
        val runNow = screen.substringAfter("title = stringResource(R.string.st_backup_run_now)")
            .substringBefore("when {")
        assertTrue(runNow.contains("folderRunBusy || runNowQueued"))
    }

    @Test
    fun `cancel button only appears for cancellable service operations`() {
        val screen = backupScreen()
        val status = screen.substringAfter("private fun OperationStatusBlock(")
            .substringBefore("private fun backupIntervalLabel")
        assertTrue(status.contains("if (state.running && state.cancellable && onCancel != null)"))
        assertTrue(status.contains("liveRegion = LiveRegionMode.Polite"))
        assertTrue(status.contains("stateDescription = text"))
    }

    @Test
    fun `restore done and delete confirm are guarded while busy`() {
        val screen = backupScreen()
        assertTrue(
            Regex("""onDone = restoreDone@\{\s*if \(anyBusy\) return@restoreDone""")
                .containsMatchIn(screen),
        )
        assertTrue(
            Regex("""onConfirm = deleteConfirm@\{\s*if \(anyBusy\) return@deleteConfirm""")
                .containsMatchIn(screen),
        )
        assertTrue(screen.contains("onDismiss = { if (!deleting) pendingDelete = null }"))
    }

    @Test
    fun `home backup summary adds the last backup time only when recorded`() {
        val settingsScreen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(
            settingsScreen.contains(
                "maxOf(settings.backupLastTimestamp, settings.autoBackupLastTimestamp)",
            ),
        )
        assertTrue(settingsScreen.contains("lastBackupAt.takeIf { it > 0L }"))
        assertTrue(settingsScreen.contains("R.string.st_backup_summary_last_fmt"))
        assertTrue(settingsScreen.contains("backupSearchFields { str(it) } + backupSummary"))
    }

    @Test
    fun `backup search fields cover every backup key and delete share cancel queries`() {
        val ids = backupSearchFields { it.toString() }.toSet()
        val keys = Regex("""<string\s+name="(st_backup[^"]*)""")
            .findAll(xml("values"))
            .map { it.groupValues[1] }
            .toSet()
        assertTrue(keys.isNotEmpty())
        for (name in keys) {
            val id = R.string::class.java.getField(name).getInt(null)
            assertTrue("backupSearchFields missing $name", id.toString() in ids)
        }
        val values = stringsMap()
        val fields = backupSearchFields { id -> values[id] ?: "" }
        for (query in listOf("delete backup", "share", "cancel", "empty")) {
            assertTrue(
                "query '$query' must match Backup",
                settingsSearchMatches(query, Locale.US, *fields.toTypedArray()),
            )
        }
        assertFalse(settingsSearchMatches("zebra quasar", Locale.US, *fields.toTypedArray()))
    }

    private fun stringsMap(): Map<Int, String> = buildMap {
        Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml("values"))
            .forEach { match ->
                val id = runCatching {
                    R.string::class.java.getField(match.groupValues[1]).getInt(null)
                }.getOrNull() ?: return@forEach
                put(id, match.groupValues[2])
            }
    }

    @Test
    fun `access lost hint only shows while auto backup is enabled`() {
        val screen = backupScreen()
        assertTrue(screen.contains("accessLost && settings.autoBackup -> SettingsHint"))
    }

    @Test
    fun `every inspect error reason maps to a user facing resource`() {
        assertEquals(R.string.st_backup_error_invalid_archive, backupInspectErrorRes(BackupInspectError.Empty))
        assertEquals(R.string.st_backup_error_invalid_archive, backupInspectErrorRes(BackupInspectError.Corrupt))
        assertEquals(R.string.st_backup_inspect_not_backup, backupInspectErrorRes(BackupInspectError.NotBackup))
        assertEquals(
            R.string.st_backup_error_unsupported_format,
            backupInspectErrorRes(BackupInspectError.UnsupportedFormat),
        )
        assertEquals(R.string.st_backup_error_too_large, backupInspectErrorRes(BackupInspectError.TooLarge))
    }

    @Test
    fun `restore inspection marks busy synchronously in the picker callback`() {
        val screen = backupScreen()
        val handler = screen.substringAfter("fun handleRestorePicked(uri: Uri?)")
            .substringBefore("val openBackup =")
        assertTrue(
            handler.indexOf("restoreInspecting = true") <
                handler.indexOf("restoreUri = uri"),
        )
        assertTrue(handler.contains("takePersistableUriPermission("))
        assertTrue(handler.contains("runCatching"))
        assertTrue(screen.contains("ActivityResultContracts.StartActivityForResult()"))
        assertTrue(screen.contains("openBackup.launch(restorePickerIntent(folderUri))"))
        assertTrue(screen.contains("openBackupFallback.launch(arrayOf(\"*/*\"))"))
        val intent = screen.substringAfter("internal fun restorePickerIntent(treeUri: String?)")
            .substringBefore("private suspend fun inspectBackupUri")
        assertTrue(intent.contains("Intent.ACTION_OPEN_DOCUMENT"))
        assertTrue(intent.contains("Intent.CATEGORY_OPENABLE"))
        assertTrue(intent.contains("type = \"*/*\""))
        assertTrue(intent.contains("DocumentsContract.EXTRA_INITIAL_URI"))
        assertTrue(intent.contains("DocumentsContract.buildDocumentUriUsingTree("))
        assertTrue(screen.contains("BackupOperationMonitor.clear()"))
    }

    @Test
    fun `restore sheet uses pure tri-state copy helpers`() {
        val screen = backupScreen()
        assertTrue(screen.contains("BackupUiModel.restoreCopyRes("))
        assertTrue(screen.contains("pendingRestoreManifest.apiKeysIncluded"))
        assertTrue(screen.contains("BackupUiModel.summaryBooks(manifest)"))
        assertTrue(screen.contains("BackupUiModel.apiKeysSummaryRes(manifest.apiKeysIncluded)"))
        assertFalse(screen.contains("st_backup_restore_confirm_body"))
        assertEquals(1, Regex("""R\.string\.st_backup_restore_summary_fmt""").findAll(screen).count())
    }

    @Test
    fun `notification status reads notificationsEnabled not the runtime check`() {
        val screen = backupScreen()
        assertTrue(screen.contains("notificationsAllowed = BackupNotifications.notificationsEnabled(context)"))
        assertTrue(
            Regex("""if \(notificationsAllowed\) \{\s*R\.string\.st_backup_notifications_on""")
                .containsMatchIn(screen),
        )
        val statusSection = screen.substringAfter("title = stringResource(R.string.st_backup_notifications)")
            .substringBefore("val runtimeGranted")
        assertFalse(statusSection.contains("canPostNotifications"))
    }

    @Test
    fun `copy keys exist in all locales and removed key stays removed`() {
        val keys = listOf(
            "st_backup_restore_body_settings_replace",
            "st_backup_restore_body_settings_keep",
            "st_backup_restore_body_keys_replace",
            "st_backup_restore_body_keys_keep",
            "st_backup_restore_not_recorded",
            "st_backup_summary_last_fmt",
            "st_backup_type_manual",
            "st_backup_type_auto",
            "st_backup_list_title",
            "st_backup_list_desc",
            "st_backup_list_meta_fmt",
            "st_backup_list_empty_title",
            "st_backup_list_empty_desc",
            "st_backup_share_cd",
            "st_backup_share_failed",
            "st_backup_delete_cd",
            "st_backup_delete_confirm_title",
            "st_backup_delete_confirm_desc",
            "st_backup_deleted",
            "st_backup_delete_failed",
            "st_backup_cancel_failed",
            "st_backup_contents_hint",
        )
        for (folder in locales) {
            val xml = xml(folder)
            for (key in keys) {
                assertTrue(
                    "$folder missing $key",
                    Regex("""<string\s+name="${Regex.escape(key)}"""").containsMatchIn(xml),
                )
            }
            assertFalse(
                "$folder still has st_backup_restore_confirm_body",
                xml.contains("name=\"st_backup_restore_confirm_body\""),
            )
            assertFalse(
                "$folder still has st_backup_run_now_off",
                xml.contains("name=\"st_backup_run_now_off\""),
            )
        }
        assertTrue(xml("values").contains("name=\"st_backup_search_keywords\""))
        val english = Regex(
            """<string\s+name="st_backup_restore_body_keys_replace"[^>]*>(.*?)</string>""",
        ).find(xml("values"))!!.groupValues[1]
        assertTrue(english.contains("replace matching keys"))
        assertTrue(english.contains("does not contain stay"))
    }
}
