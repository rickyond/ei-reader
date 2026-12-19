package dev.eireader.uikit

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Source wiring checks for the shared sheet shell and its collapsible section.
class SheetStandardTest {
    private fun source(name: String): String = sequenceOf(
        File("src/main/java/dev/eireader/uikit/$name.kt"),
        File("ui-kit/src/main/java/dev/eireader/uikit/$name.kt"),
    ).first { it.isFile }.readText()

    @Test
    fun `sections start collapsed`() {
        val section = source("AppBottomSheet").substringAfter("fun SheetSection(")
        assertTrue(section.contains("initiallyExpanded: Boolean = false"))
    }

    @Test
    fun `expanding a section scrolls it into view`() {
        val section = source("AppBottomSheet").substringAfter("fun SheetSection(")
        assertTrue(section.contains("BringIntoViewRequester"))
        assertTrue(section.contains("bringIntoViewRequester(requester)"))
        assertTrue(section.contains("requester.bringIntoView()"))
        assertTrue(section.contains("if (wasExpanded) return@LaunchedEffect"))
        assertTrue(section.contains("AnimatedVisibility"))
    }

    @Test
    fun `sheet header uses a compact handle and a compact title`() {
        val sheet = source("AppBottomSheet")
        assertFalse(sheet.contains("BottomSheetDefaults.DragHandle()"))
        assertTrue(sheet.contains("EiSize.SheetHandleBox"))
        assertFalse(sheet.contains("typography.titleLarge"))
    }

    @Test
    fun `sheet is docked with a top-only 24dp radius and tonal container`() {
        val sheet = source("AppBottomSheet")
        assertTrue(
            sheet.contains("RoundedCornerShape(topStart = EiRadius.Sheet, topEnd = EiRadius.Sheet)"),
        )
        assertTrue(sheet.contains("surfaceContainerLow"))
        assertFalse("no floating side/bottom margin", sheet.contains("padding(start = EiSpace.S, end = EiSpace.S, bottom = EiSpace.S)"))
    }

    @Test
    fun `sheet is opaque over photo backgrounds so reader text cannot ghost through`() {
        val sheet = source("AppBottomSheet")
        assertTrue(sheet.contains("val sheetColor = MaterialTheme.colorScheme.surfaceContainerLow"))
        assertTrue(sheet.contains("containerColor = sheetColor"))
        assertTrue(sheet.contains("fadeScrollEdges(scroll, sheetColor)"))
        assertFalse(sheet.contains("containerColor = if (LocalEiOnImage.current)"))
        assertFalse(sheet.contains("fadeScrollEdges(scroll, eiCardSurface())"))
    }

    @Test
    fun `sheet footer uses the compact footer role`() {
        val sheet = source("AppBottomSheet")
        assertTrue(sheet.contains("padding(top = EiPad.FooterV)"))
        assertTrue(sheet.contains("padding(bottom = EiPad.FooterV)"))
    }

    @Test
    fun `reset is a header action shared by every sheet`() {
        val action = source("SheetHeaderAction")
        assertTrue(action.contains("fun SheetHeaderAction("))
        assertTrue(action.contains("minimumInteractiveComponentSize()"))
        assertTrue(action.contains("EiSize.Control"))
    }
}
