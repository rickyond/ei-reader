package dev.eireader.uikit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookCardPresetTest {
    @Test
    fun `six grid presets plus list`() {
        assertEquals(
            listOf("Mat", "Above", "Share", "ShareOnCover", "OnCover", "OnCoverAbove", "ProgressAbove", "List"),
            EiCardPreset.entries.map { it.name },
        )
    }

    @Test
    fun `layout spec matches the approved placements`() {
        assertTrue(layoutSpec(EiCardPreset.OnCover).titleOnCover)
        assertTrue(layoutSpec(EiCardPreset.ProgressAbove).progressFullWidth)
        assertTrue(layoutSpec(EiCardPreset.Above).statusAbove)
        assertTrue(layoutSpec(EiCardPreset.Mat).surface)
        assertTrue(layoutSpec(EiCardPreset.Above).surface)
        assertTrue(layoutSpec(EiCardPreset.OnCover).surface)
        assertTrue(layoutSpec(EiCardPreset.OnCoverAbove).surface)
        assertTrue(layoutSpec(EiCardPreset.ProgressAbove).surface)
        assertFalse(layoutSpec(EiCardPreset.Share).surface)
        assertTrue(layoutSpec(EiCardPreset.ShareOnCover).titleOnCover)
        assertFalse(layoutSpec(EiCardPreset.ShareOnCover).surface)
        assertFalse(layoutSpec(EiCardPreset.Mat).titleOnCover)
    }
}
