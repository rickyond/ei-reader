package dev.mirutime.uikit

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Pass 4 QA: every classic theme (not just Atelier) must hold the WCAG body
// floor on the surfaces/text roles the screens actually read. System dynamic
// colour is provided by the OS and has no static palette to measure.
class ThemeContrastTest {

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

    private fun assertContrast(name: String, fg: Color, bg: Color) {
        val value = ratio(fg, bg)
        assertTrue("$name contrast $value < 4.5", value >= 4.5)
    }

    @Test
    fun `every classic theme keeps body copy readable`() {
        var checked = 0
        for (mode in ThemeMode.entries) {
            if (mode == ThemeMode.System) continue
            val cases = if (mode == ThemeMode.Atelier) listOf(false, true) else listOf(false)
            for (dark in cases) {
                val colors = classicThemeColors(mode, dark) ?: continue
                checked++
                val scheme = colors.scheme
                val extra = colors.extra
                val tag = if (dark) "${mode.name} dark" else mode.name
                assertContrast("$tag onBackground/background", scheme.onBackground, scheme.background)
                assertContrast("$tag onSurface/surface", scheme.onSurface, scheme.surface)
                assertContrast("$tag onSurfaceVariant/surface", scheme.onSurfaceVariant, scheme.surface)
                assertContrast("$tag onSurfaceVariant/background", scheme.onSurfaceVariant, scheme.background)
                assertContrast("$tag muted/surface", extra.muted, scheme.surface)
                assertContrast("$tag muted/background", extra.muted, scheme.background)
            }
        }
        // 24 non-System themes plus Atelier's separate dark check.
        assertEquals("every non-System theme must be measured", 25, checked)
    }
}
