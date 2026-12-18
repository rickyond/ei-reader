package dev.eireader.uikit

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTokensTest {
    @Test
    fun `card geometry is the approved compact set`() {
        assertEquals(12.dp, EiRadius.Card)
        assertEquals(8.dp, EiRadius.Control)
        assertEquals(8.dp, EiRadius.Cover)
        assertEquals(8.dp, EiRadius.Chip)
        assertEquals(24.dp, EiRadius.Sheet)
        assertEquals(16.dp, EiRadius.Large)
        assertEquals(16.dp, EiRadius.Plate)
        assertEquals(4.dp, EiRadius.Split)
        assertEquals(3.dp, CoverInset)
        assertEquals(3.dp, EiSpace.CardGap)
        // Resume cover is taller than the list row thumb, so the cover sets
        // the card height (76 * 1.45 ≈ 110dp).
        assertEquals(76.dp, EiSize.ContinueCover)
        assertTrue(EiSize.ContinueCover > 64.dp)
        assertTrue(EiSize.ContinueCover < EiSize.DetailCoverWidth)
    }

    @Test
    fun `card type is smaller than the body scale`() {
        assertEquals(13.5f, EiCardType.Title.fontSize.value)
        assertEquals(18f, EiCardType.Title.lineHeight.value)
        assertEquals(11f, EiCardType.Meta.fontSize.value)
        assertEquals(11f, EiCardType.Rating.fontSize.value)
        assertEquals(11f, EiCardType.Num.fontSize.value)
    }
}
