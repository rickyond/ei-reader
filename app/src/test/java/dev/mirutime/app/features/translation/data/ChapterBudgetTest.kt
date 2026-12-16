package dev.mirutime.app.features.translation.data

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class ChapterBudgetTest {

    @Test
    fun `chapter budget never undercuts a long request timeout`() {
        // One slow chunk retried a few times outlives a fixed 300 s cap, and the
        // chapter would die before the configured timeout could fire.
        assertEquals(300.seconds, chapterBudget(30))
        assertEquals(300.seconds, chapterBudget(150))
        assertEquals(1_200.seconds, chapterBudget(600))
    }
}
