package dev.eireader.app.features.dashboard.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardRailContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
    ).first { it.isFile }.readText()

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
}
