package dev.eireader.app.shell

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The Library tab uses a custom books-on-a-shelf icon instead of the open
// book glyph from material-icons-extended.
class TabIconContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `library tab uses the custom shelf icon`() {
        val shell = source("app/src/main/java/dev/eireader/app/shell/EiShell.kt")
        val tabs = shell.substringAfter("private val Tabs = listOf(").substringBefore(")\n")

        assertTrue(tabs.contains("EiDestination.Library, EiTabLibrary"))
        assertFalse(tabs.contains("MenuBook"))
        val icon = source("ui-kit/src/main/java/dev/eireader/uikit/EiTabIcons.kt")
        assertTrue(icon.contains("val EiTabLibrary: ImageVector"))
        assertTrue(icon.contains("Shelf board"))
        assertTrue(icon.contains("Leaning book"))
    }
}
