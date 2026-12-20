package dev.eireader.app.features.dashboard.ui

import dev.eireader.app.features.dashboard.domain.DashboardBook
import dev.eireader.app.features.dashboard.domain.HistoryEntry
import java.io.File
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
    fun `big durations round to approx hours`() {
        assertNull(approxHours(599 * 60_000L))
        assertEquals(10, approxHours(600 * 60_000L))
        // 73 h 48 min -> 74 h.
        assertEquals(74, approxHours((73 * 60L + 48L) * 60_000L))
        // 70 h 10 min -> 70 h.
        assertEquals(70, approxHours((70 * 60L + 10L) * 60_000L))
    }
}
