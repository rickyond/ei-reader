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
        fontSizeSp = fontSizeSp.coerceIn(8, 32),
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
        val Default = ReaderStyle(
            fontSizeSp = 17,
            lineHeight = 1.55f,
            marginStartDp = 20,
            marginEndDp = 20,
        )
    }
}

@Immutable
data class ReaderBackground(
    val id: String,
    val backgroundArgb: Long,
    val textArgb: Long,
)

// Backgrounds keep their ids and light/dark intent, recolored to the Atelier
// parchment/ink family so the page and the app chrome read as one house.
object ReaderPalette {
    val backgrounds = listOf(
        ReaderBackground("auto", 0xFFFAF6EE, 0xFF1F1B16),
        ReaderBackground("paper", 0xFFFFFDF7, 0xFF2B2620),
        ReaderBackground("cream", 0xFFF7F0E1, 0xFF332C22),
        ReaderBackground("sepia", 0xFFEFE3CC, 0xFF403425),
        ReaderBackground("sand", 0xFFE6DAC5, 0xFF342E25),
        ReaderBackground("gray", 0xFFE8E3D9, 0xFF27231D),
        ReaderBackground("slate", 0xFF2E2C36, 0xFFE4DED2),
        ReaderBackground("dark", 0xFF1E1D25, 0xFFECE6DA),
        ReaderBackground("black", 0xFF0E0D12, 0xFFE4DED2),
        ReaderBackground("night", 0xFF15141A, 0xFFE6DFD2),
        ReaderBackground("forest", 0xFF1B2620, 0xFFDCE7D9),
        ReaderBackground("ocean", 0xFF122630, 0xFFD6E7EA),
        ReaderBackground("rose", 0xFF2A1D23, 0xFFF0DDE0),
        ReaderBackground("lavender", 0xFF221E30, 0xFFE5DDF0),
    )

    // Ink and jewel tones from the Atelier palette: ink, cream, terracotta,
    // antique gold, sage, deep teal, ink blue and plum.
    val textColors = listOf(
        0xFF1F1B16, 0xFF3A332A, 0xFF5A5142, 0xFFFFFDF7, 0xFFF3E7CC, 0xFF9A4E3F,
        0xFFB8732A, 0xFFC99A3A, 0xFF4F6B4A, 0xFF3F6B6A, 0xFF3E5C7A, 0xFF6B4A6E,
    )

    // Highlight palette starts with Atelier gold and plum instead of orange.
    val highlightColors = listOf(
        0xFFD9B36A, 0xFFC9A6CC, 0xFFB98BC2, 0xFF9FC3A0, 0xFF7FB5A8, 0xFF8FB1D1,
        0xFFD98B6E, 0xFFE07A6A, 0xFFE8C36E, 0xFFB8A99A, 0xFF8A84A8, 0xFFE3C88E,
    )

    fun background(id: String): ReaderBackground =
        backgrounds.firstOrNull { it.id == id } ?: backgrounds.first()
}
