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
}
