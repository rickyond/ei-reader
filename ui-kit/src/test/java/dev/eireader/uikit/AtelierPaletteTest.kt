package dev.eireader.uikit

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AtelierPaletteTest {
    // Pure WCAG ratio: Contrast.kt's contrastRatio goes through
    // android.graphics.Color via ColorUtils and is a no-op stub in local JVM tests.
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

    private fun assertContrast(name: String, fg: Color, bg: Color, floor: Double = 4.5) {
        val value = ratio(fg, bg)
        assertTrue("$name contrast $value < $floor", value >= floor)
    }

    @Test
    fun `atelier is the first theme and follows the system light and dark palettes`() {
        assertEquals(ThemeMode.Atelier, ThemeMode.entries.first())
        assertTrue(luminance(atelierScheme(false).background) > 0.5)
        assertTrue(luminance(atelierScheme(true).background) < 0.05)
    }

    @Test
    fun `atelier and system themes follow the system dark setting`() {
        assertTrue(themeFollowsSystemDark(ThemeMode.Atelier))
        assertTrue(themeFollowsSystemDark(ThemeMode.System))
        assertFalse(themeFollowsSystemDark(ThemeMode.Paper))
        assertFalse(themeFollowsSystemDark(ThemeMode.Custom))
    }

    @Test
    fun `atelier text and accent roles hold the 4_5 body floor`() {
        for (dark in listOf(false, true)) {
            val s = atelierScheme(dark)
            val e = atelierExtra(dark)
            val tag = if (dark) "dark" else "light"
            assertContrast("$tag onBackground/background", s.onBackground, s.background)
            assertContrast("$tag onSurface/surface", s.onSurface, s.surface)
            assertContrast("$tag onSurfaceVariant/surface", s.onSurfaceVariant, s.surface)
            assertContrast("$tag onSurfaceVariant/background", s.onSurfaceVariant, s.background)
            assertContrast("$tag muted/surface", e.muted, s.surface)
            assertContrast("$tag muted/background", e.muted, s.background)
            assertContrast("$tag primary/background", s.primary, s.background)
            assertContrast("$tag primary/surface", s.primary, s.surface)
            assertContrast("$tag onPrimary/primary", s.onPrimary, s.primary)
            assertContrast("$tag onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer)
            assertContrast("$tag secondary/background", s.secondary, s.background)
            assertContrast("$tag secondary/surface", s.secondary, s.surface)
            assertContrast("$tag onSecondary/secondary", s.onSecondary, s.secondary)
            assertContrast("$tag onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer)
            assertContrast("$tag error/background", s.error, s.background)
            assertContrast("$tag error/surface", s.error, s.surface)
            assertContrast("$tag onError/error", s.onError, s.error)
            assertContrast("$tag onErrorContainer/errorContainer", s.onErrorContainer, s.errorContainer)
            assertContrast("$tag accent/surface", e.accent, s.surface)
            assertContrast("$tag onAccent/accent", e.onAccent, e.accent)
            assertContrast("$tag warm/surface", e.warm, s.surface)
        }
    }

    @Test
    fun `atelier defines every container role so material defaults never leak`() {
        val light = atelierScheme(false)
        val dark = atelierScheme(true)
        val lightLadder = listOf(
            light.surfaceContainerLowest,
            light.surfaceContainerLow,
            light.surfaceContainer,
            light.surfaceContainerHigh,
            light.surfaceContainerHighest,
        )
        val darkLadder = listOf(
            dark.surfaceContainerLowest,
            dark.surfaceContainerLow,
            dark.surfaceContainer,
            dark.surfaceContainerHigh,
            dark.surfaceContainerHighest,
        )
        lightLadder.zipWithNext { a, b -> assertTrue(luminance(a) > luminance(b)) }
        darkLadder.zipWithNext { a, b -> assertTrue(luminance(a) < luminance(b)) }
        // Light containers are warm parchment (red above blue); dark ones stay
        // near-neutral ink instead of a saturated Material purple.
        assertTrue(light.surfaceContainerHigh.red > light.surfaceContainerHigh.blue)
        val spread = maxOf(
            dark.surfaceContainerHigh.red,
            dark.surfaceContainerHigh.green,
            dark.surfaceContainerHigh.blue,
        ) - minOf(
            dark.surfaceContainerHigh.red,
            dark.surfaceContainerHigh.green,
            dark.surfaceContainerHigh.blue,
        )
        assertTrue(spread < 0.12f)
    }

    @Test
    fun `display roles use the serif family while body copy stays sans`() {
        val display = EiTypography.displaySmall.fontFamily
        assertEquals(display, EiTypography.headlineSmall.fontFamily)
        assertEquals(display, EiTypography.titleLarge.fontFamily)
        assertTrue(display != EiTypography.bodyMedium.fontFamily)
        assertEquals(20f, EiTypography.titleLarge.fontSize.value)
        assertEquals(26f, EiTypography.titleLarge.lineHeight.value)
    }
}
