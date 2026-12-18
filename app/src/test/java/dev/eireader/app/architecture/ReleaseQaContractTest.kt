package dev.eireader.app.architecture

import androidx.compose.ui.unit.dp
import dev.eireader.uikit.EiSize
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Pass 4 release guards: touch targets, single-label navigation semantics and
// the wrapping large-text header. Source/token checks only; pixels and
// TalkBack remain runtime checks.
class ReleaseQaContractTest {

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).firstOrNull { it.isFile }?.readText()
        ?: error("source not found: $relative")

    @Test
    fun `tab items keep the 64dp target and announce their label once`() {
        val item = source("ui-kit/src/main/java/dev/eireader/uikit/EiTabItem.kt")
        assertTrue(item.contains("heightIn(min = 64.dp)"))
        assertTrue(item.contains("selectable("))
        assertTrue(item.contains("Role.Tab"))
        assertTrue(item.contains("contentDescription = null"))
        assertTrue(item.contains("text = label"))
        assertTrue(item.contains("maxLines = 1"))
        assertTrue(item.contains("TextOverflow.Ellipsis"))
    }

    @Test
    fun `switch rows and glossary terms keep a 48dp target`() {
        val rows = source("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        val glossary = source("src/main/java/dev/eireader/app/features/translation/ui/GlossaryEditorScreen.kt")
        assertTrue(rows.contains("toggleable("))
        assertTrue(rows.contains("role = Role.Switch"))
        assertTrue(rows.contains("defaultMinSize(minHeight = EiSize.Row)"))
        assertTrue(glossary.contains("defaultMinSize(minHeight = EiSize.Row)"))
        assertEquals(48.dp, EiSize.Touch)
        assertEquals(48.dp, EiSize.Row)
    }

    @Test
    fun `header switches to a wrapping row at large text`() {
        val header = source("ui-kit/src/main/java/dev/eireader/uikit/EiPlateHeader.kt")
        assertTrue(header.contains("isLargeText()"))
        assertTrue(header.contains("defaultMinSize(minHeight = 64.dp)"))
        assertTrue(header.contains("if (largeText) largeBar() else bar()"))
    }
}
