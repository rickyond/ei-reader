package dev.eireader.uikit

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EiStorageBarTest {
    @Test
    fun `visible slices keep only positive byte amounts`() {
        val slices = listOf(
            EiStorageSlice("Manga", 0L, Color.Red),
            EiStorageSlice("Images", 512L, Color.Green),
            EiStorageSlice("Videos", -1L, Color.Blue),
            EiStorageSlice("Database", 1024L, Color.Gray),
        )
        val visible = visibleStorageSlices(slices)
        assertEquals(listOf("Images", "Database"), visible.map { it.label })
        assertTrue(visible.all { it.bytes > 0L })
    }

    @Test
    fun `empty and zero-only input produce no slices`() {
        assertTrue(visibleStorageSlices(emptyList()).isEmpty())
        assertTrue(
            visibleStorageSlices(listOf(EiStorageSlice("Images", 0L, Color.Green))).isEmpty(),
        )
    }
}
