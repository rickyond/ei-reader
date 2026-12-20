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

        val rows = source("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        assertTrue(rows.contains("icon: ImageVector? = null"))
        assertTrue(rows.contains("tone: Color? = null"))
    }

    @Test
    fun `downloads storage legend matches settings data total`() {
        val downloads = source("src/main/java/dev/eireader/app/features/downloads/ui/DownloadsScreen.kt")
        assertTrue(downloads.contains("R.string.dl_storage_database"))
        assertTrue(downloads.contains("usage.bytesFor(StorageBucket.Database)"))
    }
}
