package dev.eireader.feature.reader.api

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderFloatingChapterOrdinalTest {
    @Test
    fun `floating player uses the 1-based list ordinal like the chrome`() {
        assertEquals(1, floatingChapterOrdinal(chapterPosition = 0, chapterCount = 12))
        assertEquals(5, floatingChapterOrdinal(chapterPosition = 4, chapterCount = 12))
        assertEquals(12, floatingChapterOrdinal(chapterPosition = 11, chapterCount = 12))
    }

    @Test
    fun `unknown position or empty chapter list renders no chapter number`() {
        assertEquals(0, floatingChapterOrdinal(chapterPosition = -1, chapterCount = 12))
        assertEquals(0, floatingChapterOrdinal(chapterPosition = 0, chapterCount = 0))
    }
}
