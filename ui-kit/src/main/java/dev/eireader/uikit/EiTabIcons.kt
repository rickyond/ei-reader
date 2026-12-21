package dev.eireader.uikit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

// Library tab icon: books standing on a shelf (three upright spines plus one
// leaning), since material-icons-extended has no bookshelf glyph. Single
// filled path set tinted by EiTabItem like every other tab icon.
val EiTabLibrary: ImageVector by lazy {
    ImageVector.Builder(
        name = "EiTabLibrary",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            // Shelf board.
            moveTo(2f, 19.2f)
            lineTo(22f, 19.2f)
            lineTo(22f, 20.8f)
            lineTo(2f, 20.8f)
            close()
            // Upright book 1.
            moveTo(3f, 4.8f)
            lineTo(6.2f, 4.8f)
            lineTo(6.2f, 18.2f)
            lineTo(3f, 18.2f)
            close()
            // Upright book 2 (tallest).
            moveTo(7.4f, 3f)
            lineTo(10.6f, 3f)
            lineTo(10.6f, 18.2f)
            lineTo(7.4f, 18.2f)
            close()
            // Leaning book 3.
            moveTo(12.9f, 4.4f)
            lineTo(15.5f, 3.7f)
            lineTo(17.4f, 17.2f)
            lineTo(14.8f, 17.9f)
            close()
            // Upright book 4.
            moveTo(17.6f, 6f)
            lineTo(20.6f, 6f)
            lineTo(20.6f, 18.2f)
            lineTo(17.6f, 18.2f)
            close()
        }
    }.build()
}
