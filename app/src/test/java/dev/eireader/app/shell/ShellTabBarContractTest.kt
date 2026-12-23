package dev.eireader.app.shell

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellTabBarContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `tab bar uses labelled tonal M3 items`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val item = source("ui-kit/src/main/java/dev/eireader/uikit/EiTabItem.kt")
        val bar = shell.substringAfter("private fun EiTabBar(")

        assertTrue(shell.contains("EiTabItem("))
        assertTrue(shell.contains("titleRes"))
        assertFalse(shell.contains("width(44.dp).height(28.dp)"))
        assertTrue(item.contains("selectable("))
        assertTrue("the label text is the only accessible name", item.contains("contentDescription = null"))
        assertTrue(item.contains("text = label"))
        assertTrue(item.contains("labelMedium"))
        assertTrue(item.contains("secondaryContainer"))
        assertTrue(item.contains("RoundedCornerShape(EiRadius.Plate)"))
        assertTrue("classic tabs sit on the tonal container role", bar.contains("surfaceContainerLow"))
        assertTrue("docked bar owns the navigation inset", bar.contains("navigationBars"))
        assertFalse("docked bar is not a floating plate", bar.contains("shadowElevation"))
        assertFalse("docked bar has no floating plate border", bar.contains("border ="))
    }

    @Test
    fun `tab bar plate paints behind the navigation inset`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val bar = shell.substringAfter("private fun EiTabBar(")
        val surface = bar.substringAfter("Surface(").substringBefore(") {")
        val content = bar.substringAfter(") {")

        assertFalse("nav inset must not shrink the painted plate", surface.contains("navigationBars"))
        assertTrue(
            "nav inset pads the content inside the painted plate",
            content.contains("windowInsetsPadding(WindowInsets.navigationBars)"),
        )
    }

    @Test
    fun `header carries no palette or extras buttons`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val header = source("src/main/java/dev/eireader/app/shell/AppHeader.kt")

        assertTrue(header.contains("action?.invoke()"))
        assertFalse(header.contains("Palette"))
        assertFalse(header.contains("MoreHoriz"))
        assertFalse(header.contains("onTheme"))
        assertFalse(header.contains("onExtras"))
        assertFalse(shell.contains("themeSheetOpen"))
        assertFalse(shell.contains("extrasSheetOpen"))
        assertFalse(shell.contains("ThemePickerRail("))
        assertFalse(shell.contains("BackgroundPickerRails("))
    }

    @Test
    fun `theme picker lives only in settings appearance`() {
        val appearance = source("src/main/java/dev/eireader/app/features/settings/ui/AppearanceSettingsScreen.kt")
        assertTrue(appearance.contains("ThemePickerRail("))
        assertTrue(appearance.contains("BackgroundPickerRails("))
    }

    @Test
    fun `migration shortcut moved from the header to settings`() {
        val settings = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(settings.contains("MigrationRoutes.Screen"))
        assertTrue(settings.contains("R.string.extra_migration"))
    }

    @Test
    fun `main tabs fade above the opaque plate`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("Brush.verticalGradient"))
        assertTrue(shell.contains("Color.Transparent"))
    }
}
