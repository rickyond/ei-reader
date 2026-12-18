package dev.eireader.feature.reader.ui

import dev.eireader.feature.reader.ReaderStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderHeadingStyleTest {
    @Test
    fun `heading keeps the 25sp pair at the default body size`() {
        val heading = ReaderStyle.Default.headingTextStyle()
        assertEquals(25f, heading.fontSize.value, 0.01f)
        assertEquals(32f, heading.lineHeight.value, 0.01f)
    }

    @Test
    fun `heading scales with the configured body size`() {
        val large = ReaderStyle(fontSizeSp = 34).headingTextStyle()
        assertEquals(50f, large.fontSize.value, 0.01f)
        assertEquals(64f, large.lineHeight.value, 0.01f)
    }
}
