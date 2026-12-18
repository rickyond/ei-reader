package dev.mirutime.app.features.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Pass 3 screen polish: reading-first dashboard, docked-bar clearance, and the
// glossary editor/panel on the shared house components. Source guards only;
// pixels and touch remain runtime checks.
class ScreenPolishContractTest {

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).firstOrNull { it.isFile }?.readText()
        ?: error("source not found: $relative")

    @Test
    fun `dashboard puts continue reading first and relies on the docked bar`() {
        val text = source("src/main/java/dev/mirutime/app/features/dashboard/ui/DashboardScreen.kt")
        val continueAt = text.indexOf("item(key = \"continue\")")
        val todayAt = text.indexOf("item(key = \"today\")")
        assertTrue("continue item missing", continueAt >= 0)
        assertTrue("today item missing", todayAt >= 0)
        assertTrue("continue hero must precede today stats", continueAt < todayAt)
        assertTrue(text.contains("R.string.lib_section_continue"))
        assertFalse("floating tab clearance is stale", text.contains("BottomFloatClearance"))
    }

    @Test
    fun `finder relies on the docked bar for bottom clearance`() {
        val text = source("src/main/java/dev/mirutime/app/features/finder/ui/FinderScreen.kt")
        assertFalse(text.contains("BottomFloatClearance"))
    }

    @Test
    fun `glossary editor uses the flat header and shared rows`() {
        val text = source("src/main/java/dev/mirutime/app/features/translation/ui/GlossaryEditorScreen.kt")
        assertTrue(text.contains("MiruPlateHeader("))
        assertTrue(text.contains("R.string.header_back"))
        assertTrue(text.contains("SettingsSwitchRow("))
        assertTrue(text.contains("MiruConfirmDialog("))
        assertTrue(text.contains("MiruTextField("))
        assertFalse(text.contains("TopAppBar("))
        assertFalse(text.contains("ListItem("))
        assertFalse("stray 24dp padding", text.contains(".padding(24.dp)"))
        assertFalse(
            "raw TextField",
            Regex("(?<![A-Za-z])TextField\\(").containsMatchIn(text),
        )
    }

    @Test
    fun `glossary section in the reader panel uses the shared action row`() {
        val text = source("src/main/java/dev/mirutime/app/features/reader/ui/AppReaderTranslationPanel.kt")
        assertTrue(text.contains("MiruActionRow("))
        assertFalse(text.contains("ListItem("))
    }

    @Test
    fun `tts saved-empty copy uses the muted token`() {
        val text = source("../feature-tts/src/main/java/dev/mirutime/feature/tts/ui/TtsSettingsPanel.kt")
        val at = text.indexOf("R.string.rd_tts_saved_empty")
        assertTrue("saved-empty copy missing", at >= 0)
        val window = text.substring(at, (at + 240).coerceAtMost(text.length))
        assertTrue(window.contains("LocalMiruExtraColors.current.muted"))
        assertFalse(window.contains("onSurfaceVariant"))
    }
}
