package dev.eireader.app.features.dashboard.ui

import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Contract guards for the dashboard follow-up pass: stats drill-in, header
// quick actions, collapsed empty updates, narrow-rail source labels and the
// non-duplicate insights cell.
class DashboardFollowupContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `today card opens the full stats page`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val stats = source("src/main/java/dev/eireader/app/features/dashboard/ui/StatsScreen.kt")
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")

        assertTrue(dash.contains("onStatsOpen: () -> Unit = {}"))
        assertTrue(dash.contains("onClick = onStatsOpen"))
        assertTrue(shell.contains("onStatsOpen = { navController.navigate(\"stats\") }"))
        assertTrue(shell.contains("composable(\"stats\")"))
        assertTrue(shell.contains("StatsScreen("))
        assertTrue(shell.contains("R.string.header_stats"))
        assertTrue(stats.contains("TimeStatsPanel("))
        assertTrue(stats.contains("ReadingInsights("))
        assertTrue(stats.contains("weekDayLabels("))
        assertTrue(panel.contains("internal fun weekDayLabels("))
    }

    @Test
    fun `dashboard header exposes search and import quick actions`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val finder = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")

        assertTrue(shell.contains("Icons.Filled.Search"))
        assertTrue(shell.contains("Icons.Filled.UploadFile"))
        assertTrue(shell.contains("navController.navigate(\"finder/search\")"))
        assertTrue(shell.contains("openImport = true"))
        assertTrue(shell.contains("openImport = openImport"))
        assertTrue(shell.contains("onOpenImportHandled = { openImport = false }"))
        assertTrue(finder.contains("openImport: Boolean = false"))
        assertTrue(finder.contains("onOpenImportHandled: () -> Unit = {}"))
        assertTrue(finder.contains("LaunchedEffect(openImport)"))
        val importBlock = shell.substringAfter("Icons.Filled.UploadFile").take(1200)
        assertTrue(importBlock.contains("restoreState = false"))
    }

    @Test
    fun `empty updates card collapses to its header`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val section = source("../ui-kit/src/main/java/dev/eireader/uikit/SectionHeader.kt")
        val updatesAt = dash.indexOf("item(key = \"updates\")")
        val insightsAt = dash.indexOf("item(key = \"insights\")")
        val block = dash.substring(updatesAt, insightsAt)

        assertTrue(block.contains("description = when {"))
        assertTrue(block.contains("R.string.dash_up_to_date"))
        assertTrue(block.contains("R.string.dash_updates_checked_fmt"))
        assertTrue(block.contains("R.string.dash_updates_failed"))
        assertTrue(block.indexOf("R.string.dash_up_to_date") < block.indexOf("} else {"))
        assertFalse(block.substringBefore("} else {").contains("Text("))
        assertTrue(section.contains("content: (@Composable ColumnScope.() -> Unit)? = null"))
        assertTrue(section.contains("if (content != null)"))
        // Collapsed card has no body to carry the rhythm: give the header
        // real top/bottom air instead of the zero-air strip padding.
        assertTrue(section.contains("if (content == null) EiSpace.S else EiPad.HeaderV"))
    }

    @Test
    fun `narrow card status stacks the source above progress`() {
        val card = source("../ui-kit/src/main/java/dev/eireader/uikit/BookCard.kt")
        val status = card.substringAfter("private fun StatusRow(")

        assertTrue(status.contains("BoxWithConstraints("))
        assertTrue(status.contains("NarrowStatusRowWidth"))
        assertTrue(status.contains("Column("))
        // The rail card is 140dp wide with 6dp inner padding on both sides.
        assertTrue(Regex("NarrowStatusRowWidth = \\d+\\.dp").containsMatchIn(card))
    }

    @Test
    fun `insights replace the duplicate streak with this week`() {
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        val insights = panel.substringAfter("internal fun ReadingInsights(")

        assertTrue(insights.contains("dash_insight_this_week"))
        assertTrue(insights.contains("stats.weekMs.sum()"))
        assertFalse(insights.contains("dash_insight_best_streak"))
        assertTrue(panel.contains("remember(weekMs, locale, today)"))
    }

    @Test
    fun `week day labels follow the supplied date`() {
        val monday = LocalDate.of(2026, 12, 21)
        assertEquals(
            listOf("Sun", "Mon"),
            weekDayLabels(listOf(0L, 0L), Locale.US, monday),
        )
    }
}
