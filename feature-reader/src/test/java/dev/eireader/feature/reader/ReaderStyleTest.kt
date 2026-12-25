package dev.eireader.feature.reader

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStyleTest {
    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val v = value.toDouble()
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `defaults match the approved reader tokens`() {
        val s = ReaderStyle.Default
        assertEquals("alegreya", s.fontFamily)
        assertEquals(17, s.fontSizeSp)
        assertEquals(1.55f, s.lineHeight, 0.001f)
        assertEquals(16, s.paragraphSpacingDp)
        assertEquals(20, s.marginStartDp)
        assertEquals(20, s.marginEndDp)
        assertEquals(0, s.marginTopDp)
        assertEquals(0, s.marginBottomDp)
        assertEquals(0f, s.letterSpacingEm, 0.001f)
        assertFalse(s.justify)
        assertFalse(s.splitSentences)
        assertEquals(40, s.autoScrollSpeed)
        assertTrue(s.fullscreen)
        assertTrue(s.selectableText)
    }

    @Test
    fun `sanitize clamps every numeric range`() {
        val s = ReaderStyle(
            fontSizeSp = 99,
            lineHeight = 9f,
            paragraphSpacingDp = -5,
            marginStartDp = 500,
            letterSpacingEm = 2f,
            autoScrollSpeed = 1,
        ).sanitized()
        assertEquals(32, s.fontSizeSp)
        assertEquals(2.5f, s.lineHeight, 0.001f)
        assertEquals(0, s.paragraphSpacingDp)
        assertEquals(100, s.marginStartDp)
        assertEquals(0.3f, s.letterSpacingEm, 0.001f)
        assertEquals(5, s.autoScrollSpeed)
    }

    @Test
    fun `auto text color follows the background`() {
        val dark = ReaderStyle(backgroundId = "night", textColor = null)
        assertEquals(ReaderPalette.background("night").textArgb, dark.effectiveTextColor())
        val custom = dark.copy(textColor = 0xFF00FF00)
        assertEquals(0xFF00FF00, custom.effectiveTextColor())
    }

    @Test
    fun `letter spacing converts em to sp`() {
        assertEquals(4.2f, ReaderStyle(fontSizeSp = 14, letterSpacingEm = 0.3f).letterSpacingSp(), 0.01f)
    }

    @Test
    fun `palette has unique ids, labels and 14 backgrounds`() {
        assertEquals(14, ReaderPalette.backgrounds.size)
        assertEquals(ReaderPalette.backgrounds.size, ReaderPalette.backgrounds.map { it.id }.distinct().size)
        assertEquals(
            ReaderPalette.backgrounds.size,
            ReaderPalette.backgrounds.map { it.labelRes }.distinct().size,
        )
        assertEquals(12, ReaderPalette.textColors.size)
        assertEquals(
            ReaderPalette.textColors.size,
            ReaderPalette.textColors.map { it.labelRes }.distinct().size,
        )
        assertEquals(12, ReaderPalette.highlightColors.size)
    }

    @Test
    fun `unknown background falls back to auto`() {
        assertEquals(ReaderPalette.background("auto"), ReaderPalette.background("nope"))
    }

    @Test
    fun `default highlights use atelier gold and plum`() {
        assertEquals(ReaderPalette.highlightColors.first(), ReaderStyle.Default.highlightColor)
        assertEquals(0xFFD9B36A, ReaderStyle.Default.highlightColor)
        assertEquals(0xFFC9A6CC, ReaderStyle.Default.paragraphHighlightColor)
        assertFalse(ReaderPalette.highlightColors.contains(0xFFFF6D00))
    }

    @Test
    fun `font size sanitizes to the stepper bounds`() {
        assertEquals(ReaderStyle.MinFontSizeSp, ReaderStyle(fontSizeSp = 0).sanitized().fontSizeSp)
        assertEquals(ReaderStyle.MaxFontSizeSp, ReaderStyle(fontSizeSp = 99).sanitized().fontSizeSp)
    }

    @Test
    fun `style presets keep reading switches and report matches`() {
        val base = ReaderStyle(
            keepScreenOn = false,
            fullscreen = true,
            selectableText = false,
            doubleTapMenu = false,
            customFontPath = "/tmp/font.ttf",
            customFontName = "Font",
            backgroundImagePath = "/tmp/bg.jpg",
            backgroundImageName = "bg.jpg",
        )
        assertEquals(5, ReaderStylePresets.all.size)
        assertEquals(5, ReaderStylePresets.all.map { it.id }.distinct().size)
        for (preset in ReaderStylePresets.all) {
            val applied = preset.apply(base).sanitized()
            assertFalse(preset.id, applied.keepScreenOn)
            assertTrue(preset.id, applied.fullscreen)
            assertFalse(preset.id, applied.selectableText)
            assertFalse(preset.id, applied.doubleTapMenu)
            assertTrue(preset.id, applied.customFontPath == null)
            assertTrue(preset.id, applied.backgroundImagePath == null)
            assertTrue(preset.id, ReaderStylePresets.matches(applied, preset))
        }
        assertFalse(ReaderStylePresets.matches(ReaderStyle.Default, ReaderStylePresets.all[4]))
    }

    @Test
    fun `every reading palette keeps its ink readable at the body floor`() {
        for (bg in ReaderPalette.backgrounds) {
            val fill = Color(bg.backgroundArgb)
            val ink = Color(bg.textArgb)
            val contrast = ratio(ink, fill)
            assertTrue("${bg.id} contrast $contrast < 4.5", contrast >= 4.5)
        }
    }
}
