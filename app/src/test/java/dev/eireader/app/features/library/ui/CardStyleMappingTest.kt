package dev.eireader.app.features.library.ui

import dev.eireader.app.design.components.toPreset
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.uikit.EiCardPreset
import org.junit.Assert.assertEquals
import org.junit.Test

class CardStyleMappingTest {
    @Test
    fun `old styles map to the approved presets`() {
        assertEquals(EiCardPreset.OnCover, CardStyle.CoverTitle.toPreset())
        assertEquals(EiCardPreset.Mat, CardStyle.BelowCover.toPreset())
        assertEquals(EiCardPreset.ProgressAbove, CardStyle.Stats.toPreset())
        assertEquals(EiCardPreset.List, CardStyle.Horizontal.toPreset())
    }

    @Test
    fun `new styles map to themselves`() {
        assertEquals(EiCardPreset.Mat, CardStyle.Mat.toPreset())
        assertEquals(EiCardPreset.Above, CardStyle.Above.toPreset())
        assertEquals(EiCardPreset.Mat, CardStyle.Share.toPreset())
        assertEquals(EiCardPreset.OnCover, CardStyle.OnCover.toPreset())
        assertEquals(EiCardPreset.OnCoverAbove, CardStyle.OnCoverAbove.toPreset())
        assertEquals(EiCardPreset.ProgressAbove, CardStyle.ProgressAbove.toPreset())
    }
}
