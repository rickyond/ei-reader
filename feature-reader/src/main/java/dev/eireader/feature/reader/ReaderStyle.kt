package dev.eireader.feature.reader

import androidx.compose.runtime.Immutable

@Immutable
data class ReaderStyle(
    val fontFamily: String = "alegreya",   // alegreya | serif | sans-serif | monospace | sys:<family>
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val fontSizeSp: Int = 14,
    val lineHeight: Float = 1.35f,
    val paragraphSpacingDp: Int = 16,
    val marginStartDp: Int = 16,
    val marginEndDp: Int = 16,
    val marginTopDp: Int = 0,
    val marginBottomDp: Int = 0,
    val letterSpacingEm: Float = 0f,
    val justify: Boolean = false,
    val hyphenation: Boolean = false,
    val paragraphIndent: Boolean = false,
    val firstLetterBold: Boolean = false,
    val splitSentences: Boolean = false,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val shadow: Boolean = false,
    val textColor: Long? = null,        // null = auto
    val backgroundId: String = "auto",
    val backgroundImagePath: String? = null,
    val backgroundImageName: String? = null,
    val keepScreenOn: Boolean = false,
    val fullscreen: Boolean = true,
    val selectableText: Boolean = true,
    val doubleTapMenu: Boolean = false,
    val autoScrollSpeed: Int = 40,
    val manualHighlight: Boolean = false,
    val ttsHighlight: Boolean = false,
    val highlightColor: Long = 0xFFD9B36A,
    val paragraphHighlightColor: Long = 0xFFC9A6CC,
) {
    fun sanitized(): ReaderStyle = copy(
        customFontPath = customFontPath?.takeIf { it.isNotBlank() },
        customFontName = customFontName?.takeIf { it.isNotBlank() },
        backgroundImagePath = backgroundImagePath?.takeIf { it.isNotBlank() },
        backgroundImageName = backgroundImageName?.takeIf { it.isNotBlank() },
        fontSizeSp = fontSizeSp.coerceIn(MinFontSizeSp, MaxFontSizeSp),
        lineHeight = lineHeight.coerceIn(1.0f, 2.5f),
        paragraphSpacingDp = paragraphSpacingDp.coerceIn(0, 40),
        marginStartDp = marginStartDp.coerceIn(0, 100),
        marginEndDp = marginEndDp.coerceIn(0, 100),
        marginTopDp = marginTopDp.coerceIn(0, 100),
        marginBottomDp = marginBottomDp.coerceIn(0, 100),
        letterSpacingEm = letterSpacingEm.coerceIn(0f, 0.3f),
        autoScrollSpeed = autoScrollSpeed.coerceIn(
            Autoscroll.MinSpeed,
            Autoscroll.MaxSpeed,
        ),
    )

    fun effectiveTextColor(): Long = textColor ?: ReaderPalette.background(backgroundId).textArgb

    fun letterSpacingSp(): Float = fontSizeSp * letterSpacingEm

    companion object {
        const val MinFontSizeSp = 8
        const val MaxFontSizeSp = 32
        val Default = ReaderStyle(
            fontSizeSp = 17,
            lineHeight = 1.55f,
            marginStartDp = 20,
            marginEndDp = 20,
        )
    }
}

// Palette-tinted scrim laid over a custom background image in the reader and
// its live preview so the chosen text/background pair stays readable.
const val ReaderBackgroundScrimAlpha = 0.64f

@Immutable
data class ReaderBackground(
    val id: String,
    val backgroundArgb: Long,
    val textArgb: Long,
    val labelRes: Int,
)

@Immutable
data class ReaderTextColor(
    val argb: Long,
    val labelRes: Int,
)

// Backgrounds keep their ids and light/dark intent, recolored to the Atelier
// parchment/ink family so the page and the app chrome read as one house. Each
// entry pairs its colors with the localized name announced by its swatch.
object ReaderPalette {
    val backgrounds = listOf(
        ReaderBackground("auto", 0xFFFAF6EE, 0xFF1F1B16, R.string.rd_bg_auto),
        ReaderBackground("paper", 0xFFFFFDF7, 0xFF2B2620, R.string.rd_bg_paper),
        ReaderBackground("cream", 0xFFF7F0E1, 0xFF332C22, R.string.rd_bg_cream),
        ReaderBackground("sepia", 0xFFEFE3CC, 0xFF403425, R.string.rd_bg_sepia),
        ReaderBackground("sand", 0xFFE6DAC5, 0xFF342E25, R.string.rd_bg_sand),
        ReaderBackground("gray", 0xFFE8E3D9, 0xFF27231D, R.string.rd_bg_gray),
        ReaderBackground("slate", 0xFF2E2C36, 0xFFE4DED2, R.string.rd_bg_slate),
        ReaderBackground("dark", 0xFF1E1D25, 0xFFECE6DA, R.string.rd_bg_dark),
        ReaderBackground("black", 0xFF0E0D12, 0xFFE4DED2, R.string.rd_bg_black),
        ReaderBackground("night", 0xFF15141A, 0xFFE6DFD2, R.string.rd_bg_night),
        ReaderBackground("forest", 0xFF1B2620, 0xFFDCE7D9, R.string.rd_bg_forest),
        ReaderBackground("ocean", 0xFF122630, 0xFFD6E7EA, R.string.rd_bg_ocean),
        ReaderBackground("rose", 0xFF2A1D23, 0xFFF0DDE0, R.string.rd_bg_rose),
        ReaderBackground("lavender", 0xFF221E30, 0xFFE5DDF0, R.string.rd_bg_lavender),
    )

    // Ink and jewel tones from the Atelier palette: ink, cream, terracotta,
    // antique gold, sage, deep teal, ink blue and plum.
    val textColors = listOf(
        ReaderTextColor(0xFF1F1B16, R.string.rd_color_ink),
        ReaderTextColor(0xFF3A332A, R.string.rd_color_espresso),
        ReaderTextColor(0xFF5A5142, R.string.rd_color_stone),
        ReaderTextColor(0xFFFFFDF7, R.string.rd_color_white),
        ReaderTextColor(0xFFF3E7CC, R.string.rd_color_parchment),
        ReaderTextColor(0xFF9A4E3F, R.string.rd_color_terracotta),
        ReaderTextColor(0xFFB8732A, R.string.rd_color_copper),
        ReaderTextColor(0xFFC99A3A, R.string.rd_color_gold),
        ReaderTextColor(0xFF4F6B4A, R.string.rd_color_sage),
        ReaderTextColor(0xFF3F6B6A, R.string.rd_color_teal),
        ReaderTextColor(0xFF3E5C7A, R.string.rd_color_blue),
        ReaderTextColor(0xFF6B4A6E, R.string.rd_color_plum),
    )

    // Highlight palette starts with Atelier gold and plum instead of orange.
    val highlightColors = listOf(
        0xFFD9B36A, 0xFFC9A6CC, 0xFFB98BC2, 0xFF9FC3A0, 0xFF7FB5A8, 0xFF8FB1D1,
        0xFFD98B6E, 0xFFE07A6A, 0xFFE8C36E, 0xFFB8A99A, 0xFF8A84A8, 0xFFE3C88E,
    )

    fun background(id: String): ReaderBackground =
        backgrounds.firstOrNull { it.id == id } ?: backgrounds.first()
}

// One-tap visual styles. Presets only touch typography, layout and colors;
// reading switches (keep screen on, fullscreen, taps, autoscroll) stay as the
// user set them, matching the scoped Reset action.
data class ReaderStylePreset(
    val id: String,
    val labelRes: Int,
    val apply: (ReaderStyle) -> ReaderStyle,
)

object ReaderStylePresets {
    private fun visual(
        base: ReaderStyle,
        fontFamily: String,
        fontSizeSp: Int,
        lineHeight: Float,
        paragraphSpacingDp: Int,
        marginStartDp: Int,
        marginEndDp: Int,
        marginTopDp: Int = 0,
        marginBottomDp: Int = 0,
        justify: Boolean = false,
        hyphenation: Boolean = false,
        backgroundId: String = ReaderStyle.Default.backgroundId,
    ): ReaderStyle = base.copy(
        fontFamily = fontFamily,
        customFontPath = null,
        customFontName = null,
        fontSizeSp = fontSizeSp,
        lineHeight = lineHeight,
        paragraphSpacingDp = paragraphSpacingDp,
        marginStartDp = marginStartDp,
        marginEndDp = marginEndDp,
        marginTopDp = marginTopDp,
        marginBottomDp = marginBottomDp,
        letterSpacingEm = 0f,
        justify = justify,
        hyphenation = hyphenation,
        paragraphIndent = false,
        firstLetterBold = false,
        splitSentences = false,
        bold = false,
        italic = false,
        underline = false,
        shadow = false,
        textColor = null,
        backgroundId = backgroundId,
        backgroundImagePath = null,
        backgroundImageName = null,
    )

    val all: List<ReaderStylePreset> = listOf(
        ReaderStylePreset("default", R.string.rd_preset_default) { style ->
            visual(style, "alegreya", 17, 1.55f, 16, 20, 20)
        },
        ReaderStylePreset("compact", R.string.rd_preset_compact) { style ->
            visual(
                style,
                "sans-serif",
                15,
                1.35f,
                10,
                12,
                12,
                justify = true,
                hyphenation = true,
            )
        },
        ReaderStylePreset("cozy", R.string.rd_preset_cozy) { style ->
            visual(style, "alegreya", 18, 1.65f, 18, 24, 24, 8, 8, backgroundId = "cream")
        },
        ReaderStylePreset("large", R.string.rd_preset_large) { style ->
            visual(style, "sans-serif", 22, 1.7f, 20, 16, 16, 4, 4, backgroundId = "paper")
        },
        ReaderStylePreset("night", R.string.rd_preset_night) { style ->
            visual(style, "alegreya", 17, 1.6f, 16, 20, 20, backgroundId = "night")
        },
    )

    fun matches(style: ReaderStyle, preset: ReaderStylePreset): Boolean =
        preset.apply(style) == style
}
