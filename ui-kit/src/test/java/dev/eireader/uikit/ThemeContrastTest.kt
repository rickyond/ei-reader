package dev.eireader.uikit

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

    private fun composite(fg: Color, bg: Color, alpha: Float): Color {
        val a = alpha.coerceIn(0f, 1f)
        return Color(
            red = fg.red * a + bg.red * (1f - a),
            green = fg.green * a + bg.green * (1f - a),
            blue = fg.blue * a + bg.blue * (1f - a),
            alpha = 1f,
        )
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
                assertContrast("$tag onSurfaceVariant/highest", scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
                assertContrast("$tag muted/surface", extra.muted, scheme.surface)
                assertContrast("$tag muted/background", extra.muted, scheme.background)
                // Filled roles: the ink chosen for each fill must clear the floor.
                assertContrast("$tag onPrimary/primary", scheme.onPrimary, scheme.primary)
                assertContrast("$tag onPrimaryContainer/pc", scheme.onPrimaryContainer, scheme.primaryContainer)
                assertContrast("$tag onSecondary/secondary", scheme.onSecondary, scheme.secondary)
                assertContrast("$tag onSecondaryContainer/sc", scheme.onSecondaryContainer, scheme.secondaryContainer)
                assertContrast("$tag onTertiary/tertiary", scheme.onTertiary, scheme.tertiary)
                assertContrast("$tag onTertiaryContainer/tc", scheme.onTertiaryContainer, scheme.tertiaryContainer)
                assertContrast("$tag onError/error", scheme.onError, scheme.error)
                assertContrast("$tag onErrorContainer/ec", scheme.onErrorContainer, scheme.errorContainer)
                assertContrast("$tag inverseOnSurface/inverseSurface", scheme.inverseOnSurface, scheme.inverseSurface)
                assertContrast("$tag inversePrimary/inverseSurface", scheme.inversePrimary, scheme.inverseSurface)
                // Accent text roles read on the app surfaces.
                assertContrast("$tag primary/surface", scheme.primary, scheme.surface)
                assertContrast("$tag secondary/surface", scheme.secondary, scheme.surface)
                assertContrast("$tag error/surface", scheme.error, scheme.surface)
                assertContrast("$tag accent/surface", extra.accent, scheme.surface)
                assertContrast("$tag onAccent/accent", extra.onAccent, extra.accent)
                assertContrast("$tag warm/surface", extra.warm, scheme.surface)
                assertContrast("$tag plum/surface", extra.plum, scheme.surface)
                // Shared Atelier status tokens on every palette.
                assertContrast("$tag success/surface", extra.success, scheme.surface)
                assertContrast("$tag onSuccess/success", extra.onSuccess, extra.success)
                assertContrast("$tag warning/surface", extra.warning, scheme.surface)
                assertContrast("$tag onWarning/warning", extra.onWarning, extra.warning)
                assertContrast("$tag danger/surface", extra.danger, scheme.surface)
                assertContrast("$tag onDanger/danger", extra.onDanger, extra.danger)
                assertContrast("$tag onMedia/mediaOverlay", extra.onMedia, extra.mediaOverlay)
                assertContrast("$tag onMediaMuted/mediaOverlay", extra.onMediaMuted, extra.mediaOverlay)
                // Container ladder is strictly tonal in the scheme's own direction.
                val ladder = listOf(
                    scheme.surfaceContainerLowest,
                    scheme.surfaceContainerLow,
                    scheme.surfaceContainer,
                    scheme.surfaceContainerHigh,
                    scheme.surfaceContainerHighest,
                )
                val darkScheme = luminance(scheme.background) < 0.179
                ladder.zipWithNext { a, b ->
                    if (darkScheme) {
                        assertTrue("$tag ladder must rise in dark", luminance(a) < luminance(b))
                    } else {
                        assertTrue("$tag ladder must fall in light", luminance(a) > luminance(b))
                    }
                }
            }
        }
        // 23 fixed palettes + Atelier light + dark + Custom's shared Atelier
        // dark chrome (Atelier itself is the 24th non-System mode).
        assertEquals("every non-System theme must be measured", 25, checked)
    }

    @Test
    fun `media overlay and scrims keep warm ink readable over any photo`() {
        assertContrast("media ink/backdrop", EiMedia.Ink, EiMedia.Backdrop)
        assertContrast("media muted/backdrop", EiMedia.MutedInk, EiMedia.Backdrop)
        assertContrast("media ink/scrim", EiMedia.Ink, EiMedia.Scrim)
        assertContrast("media muted/scrim", EiMedia.MutedInk, EiMedia.Scrim)
        assertContrast("media ink/veil", EiMedia.Ink, EiMedia.Veil)
        // Text-carrying scrims are floored at 0.66; white is the worst photo.
        for (alpha in listOf(0.66f, 0.7f, 0.72f, 0.82f, 0.9f)) {
            val overWhite = composite(EiMedia.Scrim, Color.White, alpha)
            assertContrast("media ink/scrim@$alpha on white", EiMedia.Ink, overWhite)
        }
    }

    @Test
    fun `photo zones keep light ink readable over the post-veil ceiling`() {
        // BgPalette presses each band's p90 luma to <=100/255, so gray 100 is
        // the worst strip behind bare ink, pills, frosted plates and the veil.
        val ceiling = Color(100f / 255f, 100f / 255f, 100f / 255f)
        var checked = 0
        for (mode in ThemeMode.entries) {
            if (mode == ThemeMode.System) continue
            val cases = if (mode == ThemeMode.Atelier) listOf(false, true) else listOf(false)
            for (dark in cases) {
                val colors = classicThemeColors(mode, dark) ?: continue
                val extra = colors.extra
                val tag = if (dark) "${mode.name} dark" else mode.name
                val zones = listOf(
                    "top" to extra.photoTop,
                    "mid" to extra.photoMid,
                    "bottom" to extra.photoBottom,
                )
                for ((name, zone) in zones) {
                    assertContrast("$tag photo $name ink", zone.ink, ceiling)
                    assertContrast("$tag photo $name pillInk", zone.pillInk, ceiling)
                    val softOverCeiling = composite(zone.soft, ceiling, zone.soft.alpha)
                    assertContrast("$tag photo $name soft", softOverCeiling, ceiling)
                }
                // Top chrome veil plateau over a white photo.
                val veilOverWhite = composite(extra.veil, Color.White, TopVeilAlpha)
                assertContrast("$tag top veil ink", extra.onMedia, veilOverWhite)
                assertContrast("$tag top veil muted", extra.onMediaMuted, veilOverWhite)
                // Cover pill and title-scrim gradient end over a white photo;
                // alpha comes from the production token, not a test constant.
                val pillOverWhite = composite(extra.pillBg, Color.White, extra.pillBg.alpha)
                assertContrast("$tag pill ink", extra.onMedia, pillOverWhite)
                val scrimOverWhite = composite(extra.scrim, Color.White, extra.scrim.alpha)
                assertContrast("$tag cover scrim ink", extra.onScrim, scrimOverWhite)
                checked++
            }
        }
        assertEquals(25, checked)
    }

    @Test
    fun `custom keeps atelier chrome so photo mode shares the house ink`() {
        val custom = classicThemeColors(ThemeMode.Custom, true)!!
        val atelier = classicThemeColors(ThemeMode.Atelier, true)!!
        assertEquals(atelier.scheme, custom.scheme)
        assertEquals(atelier.extra, custom.extra)
    }

    @Test
    fun `no classic palette leaks material default roles`() {
        for (mode in ThemeMode.entries) {
            if (mode == ThemeMode.System) continue
            val dark = mode !in setOf(ThemeMode.Paper, ThemeMode.Sepia)
            val colors = classicThemeColors(mode, dark) ?: continue
            val scheme = colors.scheme
            assertEquals("${mode.name} tertiary must follow secondary", scheme.secondary, scheme.tertiary)
            assertEquals("${mode.name} surfaceTint must follow primary", scheme.primary, scheme.surfaceTint)
            assertEquals(
                "${mode.name} secondaryContainer must not be material default",
                scheme.secondaryContainer,
                scheme.tertiaryContainer,
            )
        }
    }
}
