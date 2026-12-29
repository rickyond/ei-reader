package dev.eireader.uikit

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Atelier settings pass: display-serif section headings, one 16dp inset axis
// across header/rows/dividers and no empty value slot on navigation rows.
// Source checks only; pixels and touch remain runtime checks.
class SettingsDesignContractTest {
    private fun source(name: String): String = sequenceOf(
        File("src/main/java/dev/eireader/uikit/$name.kt"),
        File("ui-kit/src/main/java/dev/eireader/uikit/$name.kt"),
    ).first { it.isFile }.readText()

    @Test
    fun `section headings use the display serif and wrap instead of clipping`() {
        val header = source("SectionHeader").substringAfter("private fun HeaderRow(")
        assertTrue(header.contains("EiSectionType.Title"))
        assertTrue(header.contains("maxLines = if (compact) 1 else 2"))
        assertTrue(source("EiType").contains("object EiSectionType"))
    }

    @Test
    fun `settings header, rows and dividers share the 16dp edge`() {
        val section = source("SectionHeader").substringAfter("fun EiSectionCard(")
        assertTrue(section.contains("start = if (compact) EiPad.HeaderH else EiSpace.L"))
        val rows = source("SettingsRows")
        assertTrue(rows.contains("horizontalPadding: Dp = EiSpace.L"))
        val divider = source("EiRows").substringAfter("fun EiRowDivider(")
        assertTrue(divider.contains("padding(horizontal = EiSpace.L)"))
        assertFalse(divider.contains("EiSpace.L.plus"))
    }

    @Test
    fun `blank values leave no dead slot before the arrow`() {
        val value = source("SettingsRows")
            .substringAfter("fun SettingsValueRow(")
            .substringBefore("// Read-only status row")
        assertTrue(value.contains("if (value.isNotBlank())"))
        assertTrue(source("SettingsRows").contains("spacedBy(EiSize.SectionGap)"))
    }

    @Test
    fun `section cards pin readable ink on custom card surfaces`() {
        val section = source("SectionHeader")
        val header = section.substringAfter("fun SectionHeader(")
            .substringBefore("fun EiSectionCard(")
        val card = section.substringAfter("fun EiSectionCard(")
            .substringBefore("private fun HeaderRow(")
        val pin = Regex("""contentColor\s*=\s*MaterialTheme\.colorScheme\.onSurface""")
        assertTrue("SectionHeader surface must pin onSurface ink", pin.containsMatchIn(header))
        assertTrue("EiSectionCard surface must pin onSurface ink", pin.containsMatchIn(card))
    }

    @Test
    fun `slider disabled state removes setProgress semantics and forwards enabled`() {
        val slider = source("EiSlider")
        assertTrue(slider.contains("if (!enabled) disabled()"))
        val guarded = Regex("""if \(enabled\)\s*\{\s*setProgress""").containsMatchIn(slider)
        assertTrue("disabled slider must not register setProgress", guarded)
        val rows = source("SettingsRows").substringAfter("fun SettingsSliderRow(")
        assertTrue(rows.contains("enabled = enabled,"))
        assertTrue(
            Regex("""clickable\(\s*enabled = enabled,""").containsMatchIn(rows),
        )
        val sliderCall = rows.substringAfter("EiSlider(")
        assertTrue(Regex("""enabled = enabled,\s*contentDescription = title,""").containsMatchIn(sliderCall))
    }

    @Test
    fun `stepper and header actions keep a 48dp touch target`() {
        val stepper = source("SettingsRows")
            .substringAfter("fun SettingsStepperRow(")
            .substringBefore("fun EiLabeledSliderRow(")
        assertFalse(
            "stepper buttons must not shrink to a compact hit box",
            stepper.contains("compact = true"),
        )
        val action = source("SectionHeader")
            .substringAfter("if (actionLabel != null && onAction != null)")
            .substringBefore("trailing?.let")
        assertTrue(
            "header action must keep a 48dp touch target",
            action.contains("heightIn(min = EiSize.Touch)"),
        )
        assertFalse(
            "header action must not use the 32dp strip as its hit box",
            action.contains("EiSize.RowCompact"),
        )
    }
}
