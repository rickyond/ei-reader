package dev.eireader.uikit

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactTokensTest {

    @Test
    fun `compact scale is smaller than the comfortable ladder`() {
        assertEquals(32.dp, EiSize.RowCompact)
        assertEquals(28.dp, EiSize.ControlCompact)
        assertEquals(32.dp, EiSize.ControlCompactLarge)
        assertEquals(24.dp, EiSize.ChipCompact)

        assertTrue(EiSize.RowCompact < EiSize.Row)
        assertTrue(EiSize.RowCompact < EiSize.RowDense)
        assertTrue(EiSize.ControlCompact < EiSize.Control)
        assertTrue(EiSize.ControlCompactLarge < EiSize.Button)
        assertTrue(EiSize.TileCompact < EiSize.Tile)
    }

    @Test
    fun `compact touch target adds eight dp with floor and cap`() {
        assertEquals(32.dp, compactTouchTarget(0.dp))
        assertEquals(32.dp, compactTouchTarget(20.dp))
        assertEquals(32.dp, compactTouchTarget(24.dp))
        assertEquals(36.dp, compactTouchTarget(28.dp))
        assertEquals(40.dp, compactTouchTarget(32.dp))
        assertEquals(48.dp, compactTouchTarget(40.dp))
        assertEquals(48.dp, compactTouchTarget(44.dp))
        assertEquals(48.dp, compactTouchTarget(48.dp))
        assertEquals(56.dp, compactTouchTarget(56.dp))
    }

    @Test
    fun `touch target is monotonic and keeps large surfaces intact`() {
        var previous = compactTouchTarget(0.dp)
        for (size in 0..80) {
            val current = compactTouchTarget(size.dp)
            assertTrue(
                "touch target must not shrink as the surface grows",
                current >= previous,
            )
            previous = current
        }
        listOf(48, 56, 80).forEach { size ->
            assertEquals(size.dp, compactTouchTarget(size.dp))
        }
    }
}
