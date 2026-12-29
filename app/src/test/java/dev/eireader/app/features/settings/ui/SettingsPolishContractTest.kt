package dev.eireader.app.features.settings.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings home alignment, live summaries and storage total contracts. */
class SettingsPolishContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `settings home aligns glossary switch and shows live summaries`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(screen.contains("icon = Icons.Filled.Bookmarks"))
        assertTrue(screen.contains("tone = readingTone"))
        assertTrue(screen.contains("themeMode: ThemeMode? = null"))
        assertTrue(screen.contains("themeMode?.let { stringResource(it.titleRes) }"))
        assertTrue(screen.contains("subtitle = versionName"))
        assertTrue(!screen.contains("st_group_app_desc"))

        val rowIdx = screen.indexOf("val enabledOverrides")
        assertTrue(rowIdx > 0)
        val summaryBlock = screen.substring(rowIdx, screen.indexOf("val glossarySummary", rowIdx))
        assertTrue(summaryBlock.contains("R.string.st_pt_pair_fmt"))
        assertTrue(summaryBlock.contains("settings.globalSource"))
        assertTrue(summaryBlock.contains("settings.globalTarget"))
        assertTrue(summaryBlock.contains("R.string.st_tr_not_set"))
        assertTrue(summaryBlock.contains("novelTranslation.values.count { it.enabled }"))
        assertTrue(summaryBlock.contains("pluginTranslation.values.count { it.enabled }"))
        assertTrue(summaryBlock.contains("R.string.st_tr_overrides_count_fmt"))
        assertTrue(screen.contains("R.string.st_translation_search_keywords"))
        val hit = screen.substring(screen.indexOf("val showTranslation"), screen.indexOf("val showRegex"))
        assertTrue(hit.contains("R.string.st_tr_pair"))
        assertTrue(hit.contains("R.string.st_tr_timeout"))
        assertTrue(hit.contains("R.string.st_tr_concurrency"))
        assertTrue(hit.contains("R.string.st_ts_title"))
        assertTrue(hit.contains("R.string.st_translation_search_keywords"))

        val rows = source("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        assertTrue(rows.contains("icon: ImageVector? = null"))
        assertTrue(rows.contains("tone: Color? = null"))
    }

    @Test
    fun `settings home opens the terms hub with glossary and replacement`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(screen.contains("onOpen(SettingsRoutes.Terminology)"))
        assertTrue(screen.contains("R.string.st_terms"))
        assertTrue(screen.contains("title = stringResource(R.string.st_glossary)"))
        val hit = screen.substring(screen.indexOf("val showRegex"), screen.indexOf("val showGlossary"))
        assertTrue(hit.contains("R.string.st_terms"))
        assertTrue(hit.contains("R.string.st_glossary"))
        assertTrue(hit.contains("R.string.st_regex"))
        assertTrue(hit.contains("R.string.glossary_auto_enable_title"))
        assertTrue(screen.contains("R.string.st_glossary"))

        val common = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsCommon.kt")
        assertTrue(common.contains("const val Terminology = \"settings/terms\""))
        assertTrue(common.contains("\"terminology\" -> R.string.st_terms to R.string.st_terms_header_desc"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("composable(SettingsRoutes.Terminology)"))
        assertTrue(shell.contains("TerminologySettingsScreen("))
    }

    @Test
    fun `downloads storage legend matches settings data total`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("R.string.st_data_database"))
        assertTrue(downloads.contains("usage.bytesFor(StorageBucket.Database)"))
    }
}
