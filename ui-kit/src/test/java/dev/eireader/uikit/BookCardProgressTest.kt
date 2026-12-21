package dev.eireader.uikit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookCardProgressTest {
    @Test
    fun `percent needs a positive total and rounds to whole percent`() {
        assertNull(cardProgressPercent(0, 0))
        assertNull(cardProgressPercent(null, null))
        assertNull(cardProgressPercent(3, null))
        assertEquals(0, cardProgressPercent(0, 1928))
        assertEquals(1, cardProgressPercent(3, 1928))
        assertEquals(50, cardProgressPercent(12, 24))
        assertEquals(100, cardProgressPercent(24, 24))
        assertEquals(100, cardProgressPercent(30, 24))
    }
}
