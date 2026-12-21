package dev.eireader.app.features.dashboard.ui

import dev.eireader.app.features.dashboard.domain.DashboardBook
import dev.eireader.app.features.dashboard.domain.HistoryEntry
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardRailContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
    ).first { it.isFile }.readText()

    private fun book(url: String) = DashboardBook(
        bookUrl = url,
        title = url,
        source = "src",
        author = "a",
        rating = 0f,
        totalChapters = 10,
        readChapters = 2,
        updatedLabel = "",
        hasNewChapters = false,
    )

    @Test
    fun `history and updates are the same card rail with +N`() {
        val text = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")

        assertTrue(text.contains("HistoryRail("))
        assertTrue(text.contains("UpdatesRail("))
        assertTrue(text.contains("UpNextRail("))
        assertTrue(text.contains("provider.nextUp()"))
        assertTrue(text.contains("item(key = \"next_up\")"))
        assertTrue(text.contains("R.string.dash_up_next"))
        val nextUpAt = text.indexOf("item(key = \"next_up\")")
        val historyAt = text.indexOf("item(key = \"history\")")
        assertTrue("up next must precede history", nextUpAt in 0 until historyAt)
        assertTrue(text.contains("newChapters = update.newChapters"))
        assertTrue(text.contains("EiSpace.CardGap"))
        assertFalse(text.contains("UpdatesPanel("))
    }

    @Test
    fun `up next and history never repeat the hero or each other`() {
        val hero = book("hero")
        val inHistory = book("history")
        val fresh = book("fresh")
        val upNext = filterUpNext(
            books = listOf(hero, inHistory, fresh),
            continueKey = hero.bookKey,
            historyKeys = setOf(hero.bookKey, inHistory.bookKey),
        )
        assertEquals(listOf(fresh.bookKey), upNext.map { it.bookKey })

        val history = listOf(
            HistoryEntry(book = hero, chapter = 1, readLabel = ""),
            HistoryEntry(book = inHistory, chapter = 2, readLabel = ""),
        )
        assertEquals(
            listOf(inHistory.bookKey),
            historyWithoutHero(history, hero.bookKey).map { it.book.bookKey },
        )
    }

    @Test
    fun `history estimate skips unopened books and short samples`() {
        val unopened = book("new").copy(readChapters = 0)
        val started = book("started").copy(readChapters = 1)
        val finished = book("done").copy(readChapters = 10)
        assertNull(historyLeftMs(unopened, 120_000L))
        assertNull(historyLeftMs(started, 59_000L))
        assertNull(historyLeftMs(started, null))
        assertNull(historyLeftMs(finished, 120_000L))
        // 9 chapters left x 2 min.
        assertEquals(18 * 60_000L, historyLeftMs(started, 120_000L))
    }

    @Test
    fun `history estimate hides implausibly long remaining time`() {
        val epic = book("epic").copy(totalChapters = 2059, readChapters = 2)
        // ~1269 h left on a 2059-chapter novel: not useful on a card.
        assertNull(historyLeftMs(epic, 37 * 60_000L))

        val normal = book("normal").copy(totalChapters = 30, readChapters = 5)
        assertEquals(25 * 37 * 60_000L, historyLeftMs(normal, 37 * 60_000L))
    }

    @Test
    fun `history rail top aligns cards with a footer`() {
        val text = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")
        val rail = text.substringAfter("private fun HistoryRail(")

        // The time-left footer only exists on started books; centering would
        // lift the taller card and misalign every cover in the rail.
        assertTrue(rail.contains("verticalAlignment = Alignment.Top"))
    }

    @Test
    fun `midnight rollover delay targets the next local day`() {
        val zone = ZoneId.of("UTC")
        val late = ZonedDateTime.of(2026, 12, 21, 23, 59, 30, 0, zone)
        assertEquals(30_000L, msUntilNextLocalMidnight(late))
        val midnight = ZonedDateTime.of(2026, 12, 21, 0, 0, 0, 0, zone)
        assertEquals(24L * 60 * 60 * 1000, msUntilNextLocalMidnight(midnight))
    }

    @Test
    fun `week chart bars expose day values to accessibility`() {
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        val chart = panel.substringAfter("private fun WeekChart(")

        assertTrue(chart.contains("clearAndSetSemantics"))
        assertTrue(chart.contains("contentDescription ="))
    }

    @Test
    fun `week labels follow a reloaded week`() {
        val panel = source("src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt")
        val dash = source("src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt")

        // Reload at midnight produces a fresh list with the same size, so the
        // label cache must key on the list itself, not its size, and the local
        // date must flip at midnight even when the reloaded values are equal.
        assertTrue(panel.contains("remember(weekMs, locale, today)"))
        assertTrue(panel.contains("rememberLocalDate()"))
        assertTrue(dash.contains("msUntilNextLocalMidnight("))
    }

    @Test
    fun `big durations round to approx hours`() {
        assertNull(approxHours(599 * 60_000L))
        assertEquals(10, approxHours(600 * 60_000L))
        // 73 h 48 min -> 74 h.
        assertEquals(74, approxHours((73 * 60L + 48L) * 60_000L))
        // 70 h 10 min -> 70 h.
        assertEquals(70, approxHours((70 * 60L + 10L) * 60_000L))
    }
}
