package dev.eireader.app.shell

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Source wiring checks for the Pass 2 shell rules: destructive actions confirm
// first, the header stays action-only, and every added string exists in all
// 11 locales.
class ShellConfirmContractTest {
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
    fun `cancelling a queued download confirms first`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("var pendingCancel by remember"))
        assertTrue(downloads.contains("onCancel = { pendingCancel = row }"))
        assertTrue(downloads.contains("pendingCancel?.let"))
        assertTrue(downloads.contains("R.string.dl_confirm_cancel_desc"))
        assertTrue(downloads.contains("engine.cancel(work.bookId)"))
        assertFalse(
            "the cancel icon must not call the engine directly",
            downloads.contains("onCancel = { engine.cancel(row.bookId); refresh() }"),
        )
    }

    @Test
    fun `deleting one translation memory row confirms first`() {
        val memory = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationMemoryScreen.kt")
        assertTrue(memory.contains("var pendingDelete by remember"))
        assertTrue(memory.contains("pendingDelete = record"))
        assertTrue(memory.contains("R.string.st_tm_delete_title"))
        assertTrue(memory.contains("R.string.st_tm_clear_title"))
        assertFalse(memory.contains("AlertDialog("))
    }

    @Test
    fun `deleting a prompt preset confirms first`() {
        val prompt = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationSettingsScreen.kt")
        assertTrue(prompt.contains("var pendingPresetDelete by remember"))
        assertTrue(prompt.contains("pendingPresetDelete = name"))
        assertTrue(prompt.contains("R.string.st_tr_preset_delete_title"))
        assertFalse(
            "the preset cross must not remove the preset immediately",
            prompt.contains("IconButton(onClick = { s.promptPresets.removeAll"),
        )
    }

    @Test
    fun `pass 2 strings exist in all 11 locales`() {
        val keys = listOf(
            "dl_confirm_cancel_desc",
            "st_tm_delete_title",
            "st_tm_delete_message",
            "st_tr_preset_delete_title",
            "st_tr_preset_delete_message",
        )
        for (locale in locales) {
            val xml = source("src/main/res/$locale/strings.xml")
            for (key in keys) {
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
        }
    }
}
