package dev.eireader.app.features.ui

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
        val text = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val continueAt = text.indexOf("item(key = \"continue\")")
        val todayAt = text.indexOf("item(key = \"today\")")
        assertTrue("continue item missing", continueAt >= 0)
        assertTrue("today item missing", todayAt >= 0)
        assertTrue("continue hero must precede today stats", continueAt < todayAt)
        assertTrue(text.contains("R.string.lib_section_continue"))
        val continueBlock = text.substring(continueAt, todayAt)
        assertFalse("continue reading has no separate header plate", continueBlock.contains("SectionHeader("))
        assertTrue(text.contains("eyebrow = stringResource(R.string.lib_section_continue)"))
        assertFalse("floating tab clearance is stale", text.contains("BottomFloatClearance"))
        assertTrue(
            "the dashboard list must leave a gap below the header plate",
            Regex("top = contentPadding\\.calculateTopPadding\\(\\) \\+ EiSpace\\.S").findAll(text).count() == 3,
        )
    }

    @Test
    fun `dashboard momentum surfaces goal streak estimate and listen`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        val card = source("../ui-kit/src/main/java/dev/eireader/uikit/EiContinueCard.kt")
        assertTrue(panel.contains("GoalStreakRow("))
        assertTrue(panel.contains("stats.streakDays"))
        assertTrue(panel.contains("IntrinsicSize.Max"))
        assertTrue(panel.contains("verticalAlignment = Alignment.Top"))
        assertTrue(panel.contains("dash_goal_progress_fmt"))
        assertTrue(dash.contains("dailyGoalMinutes = AppSettings.dailyGoalMinutes"))
        assertTrue(dash.contains("onListenBook"))
        assertTrue(dash.contains("formatTimeLeftLocalized("))
        assertTrue(panel.contains("dash_time_left_fmt"))
        assertTrue(panel.contains("dash_time_left_approx_fmt"))
        assertTrue(dash.contains("R.string.dash_read"))
        assertTrue(dash.contains("primaryActionLabel = stringResource(R.string.dash_read)"))
        assertTrue(dash.contains("R.string.dash_listen"))
        assertTrue(card.contains("EiCompactButton("))
        assertTrue(card.contains("primaryActionLabel"))
        assertTrue(card.contains("primaryActionIcon"))
        assertTrue(card.contains("actionIcon"))
        assertTrue(card.contains("icon = primaryActionIcon"))
        assertTrue(card.contains("icon = actionIcon"))
        assertTrue(dash.contains("primaryActionIcon = Icons.AutoMirrored.Filled.MenuBook"))
        assertTrue(dash.contains("actionIcon = Icons.Filled.Headphones"))
        assertTrue(card.contains("ContinueBody("))
        assertFalse(card.contains("ArrowForward"))
    }

    @Test
    fun `dashboard dedups rails, compacts empty updates and onboards an empty library`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        assertTrue(dash.contains("filterUpNext("))
        assertTrue(dash.contains("historyWithoutHero("))
        assertTrue(dash.contains("historyLeftMs("))
        assertTrue(dash.contains("history.isNotEmpty()"))
        assertTrue(dash.contains("R.string.dash_empty_title"))
        assertTrue(dash.contains("provider.libraryBookCount()"))
        assertTrue(dash.contains("val libraryEmpty = display.libraryCount == 0"))
        assertTrue(dash.contains("onBrowseSources"))
        assertFalse(dash.contains("UpdatesEmptyCopy"))
        // Show all updates sits in the Updates header; the insights card is
        // the last block on the dashboard.
        val updatesAt = dash.indexOf("item(key = \"updates\")")
        val insightsAt = dash.indexOf("item(key = \"insights\")")
        val footerAt = dash.indexOf("item(key = \"updates_footer\")")
        val updatesBlock = dash.substring(updatesAt, insightsAt)
        assertTrue(updatesBlock.contains("R.string.dash_up_to_date"))
        assertTrue(updatesBlock.contains("EiSectionCard("))
        assertTrue(updatesBlock.contains("actionLabel = showAll"))
        assertTrue(updatesBlock.contains("onAction = onUpdatesOpen"))
        assertTrue(updatesBlock.contains("R.string.dash_updates_history"))
        assertTrue("footer item must be gone", footerAt == -1)
        assertTrue(dash.indexOf("item(key = \"insights\")") > updatesAt)
        assertTrue(panel.contains("approxHours("))
        assertTrue(panel.contains("dash_duration_approx_fmt"))
    }

    @Test
    fun `dashboard insights and reader shortcuts are wired`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        val card = source("../ui-kit/src/main/java/dev/eireader/uikit/EiContinueCard.kt")
        assertTrue(panel.contains("ReadingInsights("))
        assertTrue(panel.contains("dash_insight_books_finished"))
        assertTrue(panel.contains("dash_insight_peak_hour"))
        assertTrue(dash.contains("item(key = \"insights\")"))
        assertTrue(dash.contains("ReadingInsights(stats = display.stats!!)"))
        val updatesAt = dash.indexOf("item(key = \"updates\")")
        val insightsAt = dash.indexOf("item(key = \"insights\")")
        assertTrue("insights sit below updates", updatesAt in 0 until insightsAt)
        assertTrue(dash.contains("avgChapterMs = display.stats?.avgChapterMs"))
        assertTrue(dash.contains("footer = leftMs?.let"))
        assertFalse(card.contains("onLongClick"))
    }

    @Test
    fun `finder relies on the docked bar for bottom clearance`() {
        val text = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")
        assertFalse(text.contains("BottomFloatClearance"))
    }

    @Test
    fun `glossary editor uses the flat header and shared rows`() {
        val text = source("src/main/java/dev/eireader/app/features/translation/ui/GlossaryEditorScreen.kt")
        assertTrue(text.contains("EiPlateHeader("))
        assertTrue(text.contains("R.string.header_back"))
        assertTrue(text.contains("SettingsSwitchRow("))
        assertTrue(text.contains("EiConfirmDialog("))
        assertTrue(text.contains("EiTextField("))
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
        val text = source("src/main/java/dev/eireader/app/features/reader/ui/AppReaderTranslationPanel.kt")
        assertTrue(text.contains("EiActionRow("))
        assertFalse(text.contains("ListItem("))
    }

    @Test
    fun `reader translation panel keeps provider list collapsed by default`() {
        val text = source("src/main/java/dev/eireader/app/features/reader/ui/AppReaderTranslationPanel.kt")
        assertTrue(text.contains("providerInitiallyExpanded = false"))
        val content = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationConfigContent.kt")
        assertTrue(content.contains("providerInitiallyExpanded: Boolean = false"))
        assertTrue(content.contains("initiallyExpanded = providerInitiallyExpanded"))
        // Endpoint management lives behind the provider Edit plate, same as
        // Settings; the sheet opens a page instead of stacking modals.
        assertFalse(content.contains("CompatibleProfilesSection()"))
        assertTrue(content.contains("onEditProvider(option)"))
        assertTrue(text.contains("TranslationProviderPage("))
        assertTrue(content.contains("activeCompatibleProfile(s.compatibleProfiles, s.compatibleProfileId)"))
    }

    @Test
    fun `tts saved-empty copy uses the muted token`() {
        val text = source("../feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsVoicePicker.kt")
        val at = text.indexOf("R.string.rd_tts_saved_empty")
        assertTrue("saved-empty copy missing", at >= 0)
        val window = text.substring(at, (at + 240).coerceAtMost(text.length))
        assertTrue(window.contains("LocalEiExtraColors.current.muted"))
        assertFalse(window.contains("onSurfaceVariant"))
    }

    @Test
    fun `main tabs leave the same visual gap below the header`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val finder = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")
        val settings = source("../ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        val library = source("src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt")
        assertTrue(dash.contains("contentPadding.calculateTopPadding() + EiSpace.S"))
        assertTrue(finder.contains("contentPadding.calculateTopPadding() + EiSpace.S"))
        assertTrue(settings.contains("contentPadding.calculateTopPadding() + EiSpace.S"))
        // BasicTextField's 48dp touch box centers the 40dp plate 4dp down, so
        // the library keeps Xs to land on the same 8dp visible gap.
        assertTrue(library.contains("contentPadding.calculateTopPadding() + EiSpace.Xs"))
    }
}
