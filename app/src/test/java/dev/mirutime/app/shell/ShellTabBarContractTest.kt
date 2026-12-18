package dev.mirutime.app.shell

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
        val shell = source("src/main/java/dev/mirutime/app/shell/MiruShell.kt")
        val item = source("ui-kit/src/main/java/dev/mirutime/uikit/MiruTabItem.kt")
        val bar = shell.substringAfter("private fun MiruTabBar(")

        assertTrue(shell.contains("MiruTabItem("))
        assertTrue(shell.contains("titleRes"))
        assertFalse(shell.contains("width(44.dp).height(28.dp)"))
        assertTrue(item.contains("selectable("))
        assertTrue("the label text is the only accessible name", item.contains("contentDescription = null"))
        assertTrue(item.contains("text = label"))
        assertTrue(item.contains("labelMedium"))
        assertTrue(item.contains("secondaryContainer"))
        assertTrue(item.contains("RoundedCornerShape(MiruRadius.Plate)"))
        assertTrue("classic tabs sit on the tonal container role", bar.contains("surfaceContainerLow"))
        assertTrue("docked bar owns the navigation inset", bar.contains("navigationBars"))
        assertFalse("docked bar is not a floating plate", bar.contains("shadowElevation"))
        assertFalse("docked bar has no floating plate border", bar.contains("border ="))
    }

    @Test
    fun `header carries no palette or extras buttons`() {
        val shell = source("src/main/java/dev/mirutime/app/shell/MiruShell.kt")
        val header = source("src/main/java/dev/mirutime/app/shell/AppHeader.kt")

        assertTrue(header.contains("action?.invoke()"))
        assertFalse(header.contains("Palette"))
        assertFalse(header.contains("MoreHoriz"))
        assertFalse(header.contains("onTheme"))
        assertFalse(header.contains("onExtras"))
        assertFalse(shell.contains("themeSheetOpen"))
        assertFalse(shell.contains("extrasSheetOpen"))
        assertFalse(shell.contains("ThemePickerRails("))
    }

    @Test
    fun `theme picker lives only in settings appearance`() {
        val appearance = source("src/main/java/dev/mirutime/app/features/settings/ui/AppearanceSettingsScreen.kt")
        assertTrue(appearance.contains("ThemePickerRails("))
    }

    @Test
    fun `migration shortcut moved from the header to settings`() {
        val settings = source("src/main/java/dev/mirutime/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(settings.contains("MigrationRoutes.Screen"))
        assertTrue(settings.contains("R.string.extra_migration"))
    }

    @Test
    fun `main tabs fade above the opaque plate`() {
        val shell = source("src/main/java/dev/mirutime/app/shell/MiruShell.kt")
        assertTrue(shell.contains("Brush.verticalGradient"))
        assertTrue(shell.contains("Color.Transparent"))
    }
}
