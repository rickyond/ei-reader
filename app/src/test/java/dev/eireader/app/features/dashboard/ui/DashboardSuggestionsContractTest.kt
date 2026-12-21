package dev.eireader.app.features.dashboard.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

// Contract guards for the dashboard suggestions pass: inline goal edit,
// empty-updates status, stats range toggle, 30-day heatmap and pull refresh.
class DashboardSuggestionsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `daily goal row opens the edit sheet`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val stats = source("src/main/java/dev/eireader/app/features/dashboard/ui/StatsScreen.kt")
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")

        assertTrue(panel.contains("onGoalEdit: (() -> Unit)? = null"))
        assertTrue(panel.contains("internal fun GoalEditSheet("))
        assertTrue(panel.contains("AppBottomSheet("))
        assertTrue(panel.contains("SettingsSliderRow("))
        assertTrue(dash.contains("GoalEditSheet("))
        assertTrue(stats.contains("GoalEditSheet("))
    }

    @Test
    fun `empty updates card shows last check status and failures`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")

        assertTrue(dash.contains("LibraryUpdateScheduler.status.collectAsState()"))
        assertTrue(dash.contains("dash_updates_checked_fmt"))
        assertTrue(dash.contains("dash_updates_failed"))
        assertTrue(dash.contains("AppSettings.libraryLastRunFailed"))
        assertTrue(dash.contains("updatesEmptyIsFailed("))
        assertTrue(!updatesEmptyIsFailed(dev.eireader.app.features.library.data.LibraryUpdateStatus.Error("boom")))
        assertTrue(
            updatesEmptyIsFailed(
                dev.eireader.app.features.library.data.LibraryUpdateStatus.LastRun(
                    checked = 3,
                    updated = 0,
                    failed = 1,
                ),
            ),
        )
        assertTrue(
            !updatesEmptyIsFailed(
                dev.eireader.app.features.library.data.LibraryUpdateStatus.LastRun(
                    checked = 3,
                    updated = 0,
                    failed = 0,
                ),
            ),
        )
    }

    @Test
    fun `stats screen switches between 7 days, 30 days and all time`() {
        val stats = source("src/main/java/dev/eireader/app/features/dashboard/ui/StatsScreen.kt")
        val provider = source("src/main/java/dev/eireader/app/features/dashboard/data/RoomDashboardDataProvider.kt")

        assertTrue(stats.contains("StatsRange.WEEK"))
        assertTrue(stats.contains("StatsRange.MONTH"))
        assertTrue(stats.contains("StatsRange.ALL"))
        assertTrue(stats.contains("EiFilterChip("))
        assertTrue(stats.contains("provider.readingRange("))
        assertTrue(stats.contains("R.string.dash_range_week"))
        assertTrue(stats.contains("R.string.dash_range_month"))
        assertTrue(stats.contains("R.string.dash_range_all"))
        assertTrue(provider.contains("override suspend fun readingRange("))
    }

    @Test
    fun `stats screen shows a tappable 30-day heatmap`() {
        val stats = source("src/main/java/dev/eireader/app/features/dashboard/ui/StatsScreen.kt")
        val provider = source("src/main/java/dev/eireader/app/features/dashboard/data/RoomDashboardDataProvider.kt")
        val model = source("src/main/java/dev/eireader/app/features/dashboard/domain/DashboardModels.kt")

        assertTrue(model.contains("val monthMs: List<Long> = emptyList()"))
        assertTrue(provider.contains("monthMs = (0..29).map"))
        assertTrue(stats.contains("item(key = \"heatmap\")"))
        assertTrue(stats.contains("dash_heatmap_title"))
        assertTrue(stats.contains("dash_heatmap_cell_cd"))
        assertTrue(stats.contains("heatmapLevel("))
        assertTrue(stats.contains("selectedDay"))
        assertTrue(stats.contains("role = Role.Button"))
        assertTrue(stats.contains("selected = index == selectedIndex"))
        assertTrue(stats.contains("rangeRetryTick++"))
        assertTrue(stats.contains("RangeBreakdownRow("))
        assertTrue(heatmapLevel(0L, 20 * 60_000L) == 0)
        assertTrue(heatmapLevel(19 * 60_000L, 20 * 60_000L) == 3)
        assertTrue(heatmapLevel(20 * 60_000L, 20 * 60_000L) == 4)
    }

    @Test
    fun `dashboard supports pull to refresh with last updated label`() {
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val kit = File("../ui-kit/src/main/java/dev/eireader/uikit/EiPullToRefresh.kt").takeIf { it.isFile }
            ?: File("ui-kit/src/main/java/dev/eireader/uikit/EiPullToRefresh.kt")

        assertTrue(kit.isFile)
        assertTrue(kit.readText().contains("PullToRefreshBox("))
        assertTrue(kit.readText().contains("fun EiPullToRefreshBox("))
        assertTrue(dash.contains("EiPullToRefreshBox("))
        assertTrue(dash.contains("isRefreshing = refreshing"))
        assertTrue(dash.contains("lastLoadedAt"))
        assertTrue(dash.contains("refreshFailed = true"))
        assertTrue(dash.contains("R.string.dash_updated_fmt"))
    }
}
