package dev.eireader.app.design.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Books without cover art get a generated typographic cover whose hue is
// derived from the title, so the same book keeps the same colours across
// screens and restarts.
class GeneratedBookCoverTest {

    @Test
    fun `hue is deterministic and inside the colour wheel`() {
        val hue = generatedCoverHue("The Mirror Legacy")
        assertEquals(hue, generatedCoverHue("The Mirror Legacy"), 0f)
        assertTrue(hue >= 0f && hue < 360f)
    }

    @Test
    fun `blank titles fall back to the default hue`() {
        assertEquals(generatedCoverDefaultHue, generatedCoverHue(""), 0f)
        assertEquals(generatedCoverDefaultHue, generatedCoverHue("   "), 0f)
    }

    @Test
    fun `different titles spread across the wheel`() {
        assertNotEquals(
            generatedCoverHue("The Mirror Legacy"),
            generatedCoverHue("Return of the Mount Hua Sect"),
        )
    }
}
