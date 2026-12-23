package dev.eireader.app.features.settings.ui

import java.io.File
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Appearance page: single language recreate, theme rail order/hint, preset apply cancel. */
class AppearanceSettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `appearance language change lets MainActivity recreate once`() {
        val appearance = source("src/main/java/dev/eireader/app/features/settings/ui/AppearanceSettingsScreen.kt")
        val activity = source("src/main/java/dev/eireader/app/MainActivity.kt")
        assertFalse(appearance.contains("recreate()"))
        assertTrue(appearance.contains("AppSettings.appLanguage = code"))
        assertTrue(activity.contains("AppLanguage.needsRecreate(current, appLanguage)"))
    }

    @Test
    fun `theme rail starts with System and shows the active theme hint`() {
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        assertTrue(rails.contains("listOf(ThemeMode.System) +"))
        assertTrue(rails.contains("selected.hint()"))
    }

    @Test
    fun `choosing another theme cancels a pending preset apply`() {
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        val selector = rails.substringAfter("fun selectTheme(mode: ThemeMode)")
            .substringBefore("Column(modifier = modifier.fillMaxWidth())")
        assertTrue(selector.contains("controller.cancelPendingPreset()"))
        assertTrue(selector.contains("onSelect(mode)"))
        val controller = rails.substringAfter("class ThemePickerController")
            .substringBefore("fun cancelPendingPreset()")
        assertTrue(controller.contains("presetJob: Job?"))
        val cancel = rails.substringAfter("fun cancelPendingPreset()")
            .substringBefore("@Composable\nfun rememberThemePickerController")
        assertTrue(cancel.contains("presetJob?.cancel()"))
        assertTrue(cancel.contains("onPresetCancelled?.invoke()"))
        assertTrue(rails.contains("onClick = { selectTheme(mode) }"))
        assertTrue(rails.contains("controller.presetJob = scope.launch"))
    }

    @Test
    fun `theme and background live in separate cards with theme filters`() {
        val appearance = source("src/main/java/dev/eireader/app/features/settings/ui/AppearanceSettingsScreen.kt")
        assertTrue(appearance.contains("item(key = \"theme\")"))
        assertTrue(appearance.contains("item(key = \"background\")"))
        assertTrue(appearance.contains("ThemePickerRail("))
        assertTrue(appearance.contains("BackgroundPickerRails("))
        assertTrue(appearance.contains("rememberThemePickerController()"))
        assertFalse(appearance.contains("ThemePickerRails("))
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        assertTrue(rails.contains("ChipRow("))
        assertTrue(rails.contains("ThemeFilter.System"))
        assertTrue(rails.contains("ThemeMode.Paper, ThemeMode.Sepia"))
        assertTrue(rails.contains("ThemeMode.System, ThemeMode.Atelier"))
    }

    @Test
    fun `refresh all shows progress and can be cancelled`() {
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        assertTrue(rails.contains("fun cancelRefresh()"))
        assertTrue(rails.contains("refreshJob?.cancel()"))
        assertTrue(rails.contains("refreshToken == token"))
        assertTrue(rails.contains("theme_presets_progress_fmt"))
        assertTrue(rails.contains("theme_presets_cancel"))
        val presets = source("src/main/java/dev/eireader/app/design/BackgroundPresets.kt")
        assertTrue(presets.contains("onProgress: (done: Int, total: Int) -> Unit"))
        assertTrue(presets.contains("onProgress(downloaded + skipped + failed, presets.size)"))
        assertTrue(presets.contains("ensureActive()"))
    }

    @Test
    fun `saved backgrounds show their remembered source name`() {
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        assertTrue(rails.contains("bgLabelRevision.collectAsState()"))
        assertTrue(rails.contains("withContext(Dispatchers.IO) { loadBgNames(context) }"))
        assertTrue(rails.contains("bgNames[source]?.takeIf { it.isNotBlank() }"))
        val storage = source("src/main/java/dev/eireader/app/design/ThemeStorage.kt")
        assertTrue(storage.contains("backgroundLabelFromSource"))
        assertTrue(storage.contains("storeBgName(context, target.absolutePath, label)"))
        assertTrue(storage.contains("fun loadBgNames(context: Context)"))
        assertTrue(storage.contains("forgetBgName(context, source)"))
        assertTrue(storage.contains("THEME_KEY_BG_NAMES"))
        assertTrue(storage.contains("synchronized(bgNamesLock)"))
    }

    @Test
    fun `appearance and preset copy match the whole-app scope`() {
        val appStrings = source("src/main/res/values/strings.xml")
        val kitStrings = source("ui-kit/src/main/res/values/strings.xml")
        assertTrue(appStrings.contains("Theme, colors and backgrounds for the app"))
        assertTrue(kitStrings.contains("name=\"theme_presets_refresh\">Refresh all<"))
    }

    @Test
    fun `theme and background tiles expose selection and keep a 48dp delete target`() {
        val rails = source("src/main/java/dev/eireader/app/design/components/ThemePicker.kt")
        assertTrue(rails.contains("Modifier.selectableGroup()"))
        assertFalse(rails.contains(".clickable(onClick = onClick)"))
        val themeTile = rails.substringAfter("private fun ThemeTile(")
            .substringBefore("// Two abstract mini cards")
        assertTrue(themeTile.contains("selectable(selected = selected, role = Role.RadioButton"))
        val backgroundTile = rails.substringAfter("private fun BackgroundTile(")
            .substringBefore("// Ready-made background tile")
        assertTrue(backgroundTile.contains("size(EiSize.Touch)"))
        assertFalse(backgroundTile.contains("size(40.dp)"))
        assertTrue(backgroundTile.contains("selectable(selected = selected"))
        val presetTile = rails.substringAfter("private fun PresetTile(")
        assertTrue(presetTile.contains("selectable(selected = selected"))
    }

    @Test
    fun `scale sliders expose 5 percent steps and a reset to 100`() {
        val slider = source("ui-kit/src/main/java/dev/eireader/uikit/EiSlider.kt")
        val rangeInfo = slider.substringAfter("progressBarRangeInfo = ProgressBarRangeInfo(")
            .substringBefore("setProgress")
        assertTrue(rangeInfo.contains("steps = steps"))
        val appearance = source("src/main/java/dev/eireader/app/features/settings/ui/AppearanceSettingsScreen.kt")
        assertTrue(appearance.contains("steps = 19"))
        assertTrue(appearance.contains("R.string.st_scale_reset"))
        assertTrue(appearance.contains("AppSettings.textScale = 100"))
        assertTrue(appearance.contains("AppSettings.uiScale = 100"))
    }

    @Test
    fun `appearance reset restores language scales and theme without touching the library`() {
        val appearance = source("src/main/java/dev/eireader/app/features/settings/ui/AppearanceSettingsScreen.kt")
        assertTrue(appearance.contains("item(key = \"reset\")"))
        val reset = appearance.substringAfter("if (resetConfirm)")
        assertTrue(reset.contains("AppSettings.appLanguage = AppLanguage.System"))
        assertTrue(reset.contains("pickerController.cancelPendingPreset()"))
        assertTrue(reset.contains("AppSettings.textScale = 100"))
        assertTrue(reset.contains("AppSettings.uiScale = 100"))
        assertTrue(reset.contains("onCustomBg(null)"))
        assertTrue(reset.contains("onThemeMode(ThemeMode.Atelier)"))
        assertFalse(reset.contains("onRemoveBg"))
    }

    @Test
    fun `settings home summary shows non default scale values`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        val summary = screen.substringAfter("val appearanceSummary = listOfNotNull(")
            .substringBefore("val librarySummary")
        assertTrue(summary.contains("R.string.st_scale_a11y_fmt"))
        assertTrue(summary.contains("R.string.st_ui_scale_a11y_fmt"))
        assertTrue(summary.contains("settings.textScale.takeIf { it != 100 }"))
        assertTrue(summary.contains("settings.uiScale.takeIf { it != 100 }"))
    }

    @Test
    fun `appearance search matches background dark gelap and system keywords`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        val appStrings = source("src/main/res/values/strings.xml")
        assertTrue(screen.contains("R.string.st_appearance_search_keywords"))
        val line = appStrings.lines().first { it.contains("name=\"st_appearance_search_keywords\"") }
        assertTrue(line.contains("translatable=\"false\""))
        val keywords = line.substringAfter(">").substringBefore("</string>")
        listOf("background", "dark", "gelap", "system", "wallpaper").forEach { word ->
            assertTrue(settingsSearchMatches(word, Locale.ENGLISH, keywords))
        }
    }
}
