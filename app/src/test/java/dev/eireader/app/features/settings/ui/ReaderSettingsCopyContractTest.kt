package dev.eireader.app.features.settings.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Reader page cleanup: the visible sections are typography, layout, colors
// and reading; legacy strings from the old design must not come back and the
// value labels must be localized format strings.
class ReaderSettingsCopyContractTest {
    private val root: File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile }
            ?: error("Cannot find repository root from ${System.getProperty("user.dir")}")

    private fun text(relative: String): String = File(root, relative).readText()

    private fun block(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("missing $startMarker", start >= 0)
        val end = source.indexOf(endMarker, start + startMarker.length)
        assertTrue("missing $endMarker after $startMarker", end > start)
        return source.substring(start, end)
    }

    private val locales = listOf(
        "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
        "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
    )

    private val orphanKeys = listOf(
        "st_reader_typography",
        "st_reader_font_serif",
        "st_reader_font_sans",
        "st_reader_font_system",
        "st_reader_line_height",
        "st_reader_paragraph_spacing",
        "st_reader_layout",
        "st_reader_margins",
        "st_reader_align",
        "st_reader_align_left",
        "st_reader_align_justify",
        "st_reader_theme",
        "st_reader_theme_section",
        "st_reader_theme_system",
        "st_reader_theme_light",
        "st_reader_theme_sepia",
        "st_reader_theme_dark",
    )

    @Test
    fun `orphan reader settings strings stay out of every locale`() {
        for (locale in locales) {
            val xml = text("app/src/main/res/$locale/strings.xml")
            for (key in orphanKeys) {
                assertFalse("$locale still has orphan $key", xml.contains("name=\"$key\""))
            }
            assertTrue("$locale missing header", xml.contains("name=\"st_reader_header_desc\""))
        }
        val en = text("app/src/main/res/values/strings.xml")
        assertFalse(en.contains("Typography, layout and theme"))
        assertTrue(en.contains("Typography, layout, colors and reading"))
    }

    @Test
    fun `reset confirmation names the real scope`() {
        val en = text("feature-reader/src/main/res/values/strings.xml")
        assertFalse(en.contains("All reader settings will return to their defaults."))
        assertTrue(en.contains("Manga settings and reading mode are unchanged."))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            assertTrue("$locale missing reset desc", xml.contains("name=\"rd_reset_confirm_desc\""))
        }
    }

    @Test
    fun `reader style preview renders the live sample in both hosts`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val style = text("feature-reader/src/main/java/dev/eireader/feature/reader/ReaderStyle.kt")
        val screen = text("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreen.kt")
        assertTrue(controls.contains("fun ReaderStylePreview("))
        assertTrue(controls.contains("ReaderStylePreview(style"))
        assertTrue(controls.contains("toTextStyle()"))
        assertTrue(controls.contains("paragraphText("))
        assertTrue(controls.contains("R.string.rd_preview_sample"))
        assertTrue(controls.contains("R.string.rd_preview"))
        // Preview and reader share the same palette scrim over custom art so
        // the sample never looks more readable than the real page.
        assertTrue(style.contains("const val ReaderBackgroundScrimAlpha = 0.64f"))
        val scrim = "background(pageBackground.copy(alpha = ReaderBackgroundScrimAlpha))"
        assertTrue(controls.contains(scrim))
        assertTrue(screen.contains(scrim))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            val sample = Regex("name=\"rd_preview_sample\"[^>]*>([^<]*)<")
                .find(xml)?.groupValues?.get(1)
            assertTrue("$locale preview sample needs two paragraphs", sample?.contains("\\n\\n") == true)
            assertTrue("$locale missing preview title", xml.contains("name=\"rd_preview\""))
        }
    }

    @Test
    fun `font picker imports custom fonts and keeps empty custom row hidden`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val font = text("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderText.kt")
        val picker = text("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        // Import lives inside the font sheet; the Typography row only appears
        // once a custom font is active, so no "Not selected" row remains.
        assertTrue(controls.contains("R.string.rd_font_import"))
        assertTrue(controls.contains("onImport"))
        assertTrue(controls.contains("readerFontSampleStyle"))
        assertTrue(controls.contains("if (style.customFontPath != null)"))
        // The font sheet names the import action, not the "not selected"
        // placeholder used by the background row.
        val fontSheet = block(
            controls,
            "internal fun ReaderFontChoiceSheet(",
            "private fun RemoveAssetButton(",
        )
        assertFalse(fontSheet.contains("R.string.rd_custom_asset_none"))
        assertTrue(fontSheet.contains("?: stringResource(R.string.rd_font_import)"))
        val backgroundRow = block(
            controls,
            "title = stringResource(R.string.rd_custom_background)",
            "// Inside a sheet Reset lives in the header",
        )
        assertTrue(backgroundRow.contains("?: stringResource(R.string.rd_custom_asset_none)"))
        assertTrue(font.contains("fun readerFontSampleStyle("))
        assertTrue(picker.contains("titleStyle: TextStyle? = null"))
        // Advanced typography and margins fold away by default.
        assertTrue(controls.contains("R.string.rd_advanced"))
        assertTrue(controls.contains("R.string.rd_margins"))
        assertTrue(controls.contains("AnimatedVisibility(visible = expanded)"))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            for (key in listOf("rd_advanced", "rd_margins", "rd_font_import", "rd_font_sample")) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(xml)?.groupValues?.get(1)
                assertTrue("$locale $key is empty", !value.isNullOrBlank())
            }
        }
    }

    @Test
    fun `font size uses a stepper and slider values reset on tap`() {
        val rows = text("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val manga = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderMangaSettings.kt",
        )
        val style = text("feature-reader/src/main/java/dev/eireader/feature/reader/ReaderStyle.kt")
        val stepper = rows.substringAfter("fun SettingsStepperRow(")
        assertTrue(stepper.contains("onDecrement"))
        assertTrue(stepper.contains("onIncrement"))
        assertTrue(stepper.contains("onClickLabel = resetDescription"))
        assertTrue(stepper.contains("heightIn(min = EiSize.Touch)"))
        assertTrue(rows.contains("fun SettingsStepperRow("))
        assertTrue(rows.contains("onReset: (() -> Unit)? = null"))
        val sliderRow = rows.substringAfter("fun SettingsSliderRow(")
            .substringBefore("fun SettingsStepperRow(")
        assertTrue(sliderRow.contains("heightIn(min = EiSize.Touch)"))
        assertTrue(sliderRow.contains("widthIn(min = EiSize.Touch)"))
        // Font size is a - / value / + stepper; value tap resets to default.
        assertTrue(
            Regex(
                "SettingsStepperRow\\(\\s*title = stringResource\\(R\\.string\\.rd_font_size\\)",
            ).containsMatchIn(controls),
        )
        val fontSize = controls.substringAfter("title = stringResource(R.string.rd_font_size)")
            .substringBefore("EiRowDivider()")
        assertFalse("font size still uses a slider", fontSize.contains("SettingsSliderRow("))
        assertTrue(fontSize.contains("ReaderStyle.MinFontSizeSp"))
        assertTrue(fontSize.contains("ReaderStyle.MaxFontSizeSp"))
        assertTrue(fontSize.contains("ReaderStyle.Default.fontSizeSp"))
        assertTrue(style.contains("const val MinFontSizeSp = 8"))
        assertTrue(style.contains("const val MaxFontSizeSp = 32"))
        // Sliders carry tap-to-reset with a spoken action label.
        assertTrue(
            Regex("onReset = \\{").findAll(controls).count() >= 9,
        )
        assertTrue(controls.contains("onReset = { onChange(Autoscroll.DefaultSpeed) }"))
        assertTrue(manga.contains("onReset = { update(style.copy(brightness = 1f)) }"))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            for (key in listOf(
                "rd_decrease", "rd_increase", "rd_reset_default",
                "rd_expanded", "rd_collapsed",
            )) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(xml)?.groupValues?.get(1)
                assertTrue("$locale $key is empty", !value.isNullOrBlank())
            }
        }
    }

    @Test
    fun `daily goal editor stays on dashboard and stats not reader settings`() {
        val reader = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/ReaderSettingsScreen.kt",
        )
        val home = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt",
        )
        val panel = text(
            "app/src/main/java/dev/eireader/app/features/dashboard/ui/TimeStatsPanel.kt",
        )
        val dash = text(
            "app/src/main/java/dev/eireader/app/features/dashboard/ui/DashboardScreen.kt",
        )
        val stats = text(
            "app/src/main/java/dev/eireader/app/features/dashboard/ui/StatsScreen.kt",
        )
        assertFalse(reader.contains("reader-goal"))
        assertFalse(reader.contains("dailyGoalMinutes"))
        assertFalse(reader.contains("st_goal_title"))
        assertFalse(reader.contains("dash_goal_title"))
        assertFalse(reader.contains("SettingsSliderRow"))
        val readerHit = home.substringAfter("val showReader = hit(").substringBefore("val showTranslation")
        assertFalse(readerHit.contains("st_goal_title"))
        assertFalse(readerHit.contains("st_goal_desc"))
        // Editor remains reachable from the goal row on both stats hosts.
        assertTrue(panel.contains("internal fun GoalEditSheet("))
        assertTrue(panel.contains("AppSettings.dailyGoalMinutes ="))
        assertTrue(dash.contains("GoalEditSheet("))
        assertTrue(stats.contains("GoalEditSheet("))
    }

    @Test
    fun `settings home search reaches reader child controls`() {
        val screen = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt",
        )
        val readerHit = screen.substringAfter("val showReader = hit(").substringBefore("val showTranslation")
        for (key in listOf(
            "rd_typography", "rd_layout", "rd_colors", "rd_reading", "rd_preview",
            "rd_text_color", "rd_background", "rd_advanced", "rd_margins",
            "rd_keep_screen_on", "rd_fullscreen", "rd_autoscroll", "rd_mode",
            "rd_mode_feed", "rd_mode_paged", "rd_manga_settings", "rd_manga_mode",
            "rd_manga_paged", "rd_manga_webtoon", "rd_manga_image", "rd_manga_brightness",
            "st_reader_search_keywords",
        )) {
            assertTrue("showReader missing $key", readerHit.contains("R.string.$key"))
        }
        assertFalse(readerHit.contains("st_goal_title"))
        assertFalse(readerHit.contains("st_goal_desc"))
        val translationHit = screen.substringAfter("val showTranslation = hit(")
            .substringBefore("val showRegex")
        assertTrue(translationHit.contains("R.string.st_manga_title"))
        // Keyword blob is default-locale only, like Appearance's.
        val en = text("app/src/main/res/values/strings.xml")
        val keywords = Regex(
            "name=\"st_reader_search_keywords\"[^>]*>([^<]*)<",
        ).find(en)?.groupValues?.get(1).orEmpty()
        assertTrue(keywords.isNotBlank())
        for (word in listOf("hyphenation", "webtoon", "autoscroll", "margin", "huruf")) {
            assertTrue(
                "reader keywords missing $word",
                settingsSearchMatches(word, java.util.Locale.ENGLISH, keywords),
            )
        }
        for (locale in locales.drop(1)) {
            val xml = text("app/src/main/res/$locale/strings.xml")
            assertFalse(
                "$locale should not duplicate translatable=false keywords",
                xml.contains("name=\"st_reader_search_keywords\""),
            )
        }
    }

    @Test
    fun `settings reader exposes mode chips and full manga controls`() {
        val screen = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/ReaderSettingsScreen.kt",
        )
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val manga = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderMangaSettings.kt",
        )
        // Reading mode (Feed/Pages) chips live on the Settings page too.
        assertTrue(screen.contains("R.string.rd_mode"))
        assertTrue(screen.contains("R.string.rd_mode_feed"))
        assertTrue(screen.contains("R.string.rd_mode_paged"))
        assertTrue(screen.contains("readerGraph.config.setMode(ReaderMode.Feed)"))
        assertTrue(screen.contains("readerGraph.config.setMode(ReaderMode.Paged)"))
        // Settings shows every manga group, not just the autoscroll speed.
        assertTrue(controls.contains("MangaReaderSettingsControls("))
        assertTrue(controls.contains("hostedInSheet = false"))
        assertTrue(controls.contains("AutoScrollSpeedRow("))
        assertTrue(manga.contains("hostedInSheet: Boolean = true"))
        assertTrue(manga.contains("fun MangaSection("))
        assertTrue(manga.contains("SheetSection(title = title, summary = summary, content = content)"))
        assertTrue(manga.contains("EiSectionCard("))
        assertTrue(manga.contains("MangaSection("))
        // Settings cards must keep the standard gap; only sheet sections are
        // flush because SheetSection carries its own vertical rhythm.
        assertTrue(
            manga.contains(
                "verticalArrangement = Arrangement.spacedBy(if (hostedInSheet) 0.dp else EiSize.Gap)",
            ),
        )
        assertFalse(manga.contains("verticalArrangement = Arrangement.spacedBy(0.dp)"))
    }

    @Test
    fun `style presets and scoped resets stay honest`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val sheet = text("ui-kit/src/main/java/dev/eireader/uikit/AppBottomSheet.kt")
        val card = text("ui-kit/src/main/java/dev/eireader/uikit/SectionHeader.kt")
        val presets = text("feature-reader/src/main/java/dev/eireader/feature/reader/ReaderStyle.kt")
        // Presets sit in the Preview card and only touch visual style.
        assertTrue(controls.contains("ReaderPresetRow("))
        assertTrue(controls.contains("ReaderStylePresets.matches(style, preset)"))
        assertTrue(presets.contains("data class ReaderStylePreset("))
        assertTrue(presets.contains("object ReaderStylePresets"))
        // Every style card has a scoped Reset header action; global reset
        // stays behind the confirm sheet.
        assertTrue(controls.contains("actionLabel = if (onReset != null) resetLabel else null"))
        assertTrue(controls.contains("R.string.rd_reset_confirm_title"))
        // Scoped card resets route through applyStyle; whitespace-insensitive so
        // reformatting the lambda is not mistaken for a behavior change.
        val scopedReset = Regex("""onReset\s*=\s*\{\s*applyStyle\(""")
        assertEquals(3, scopedReset.findAll(controls).count())
        assertTrue(sheet.contains("actionLabel: String? = null"))
        assertTrue(card.contains("actionLabel: String? = null"))
        // Dropping a custom font/background through a preset, reset, built-in
        // pick or remove button routes through applyStyle, the only deletion
        // path in the controls (and only when the host is not deferring).
        val applyStyle = controls.substringAfter("val applyStyle: (ReaderStyle) -> Unit")
            .substringBefore("val context")
        assertTrue(applyStyle.contains("if (!deferAssetDeletion)"))
        assertTrue(applyStyle.contains("assets.deleteFont(style.customFontPath)"))
        assertTrue(applyStyle.contains("assets.deleteBackground(style.backgroundImagePath)"))
        assertEquals(2, Regex("assets\\.delete(Font|Background)\\(").findAll(controls).count())
        val backgroundSection = controls.substringAfter("BackgroundSection(")
            .substringBefore("R.string.rd_custom_background")
        assertTrue(backgroundSection.contains("applyStyle("))
        val fontSheet = controls.substringAfter("ReaderFontChoiceSheet(")
            .substringBefore("onImport =")
        assertTrue(fontSheet.contains("applyStyle("))
        assertFalse(fontSheet.contains("update("))
        assertTrue(controls.contains("customFontName = style.customFontName?.takeIf { it.isNotBlank() }"))
        assertFalse(controls.contains("customFontName ?: style.customFontPath"))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            for (key in listOf(
                "rd_preset_default", "rd_preset_compact", "rd_preset_cozy",
                "rd_preset_large", "rd_preset_night",
            )) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(xml)?.groupValues?.get(1)
                assertTrue("$locale $key is empty", !value.isNullOrBlank())
            }
        }
    }

    @Test
    fun `settings reader edits debounce before persisting`() {
        val screen = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/ReaderSettingsScreen.kt",
        )
        assertTrue(screen.contains("rememberDebouncedDraft"))
        assertTrue(screen.contains("LaunchedEffect(draft)"))
        assertTrue(screen.contains("delay(StyleCommitDelayMs)"))
        assertTrue(screen.contains("DisposableEffect(Unit)"))
        assertFalse("draft must not reset on every config emission", screen.contains("remember(current)"))
        assertTrue(screen.contains("onStyleChange = updateStyle"))
        assertTrue(screen.contains("onMangaStyleChange = updateMangaStyle"))
        assertFalse("style slider still writes per tick", screen.contains("onStyleChange = readerGraph.config::setStyle"))
        assertFalse("manga slider still writes per tick", screen.contains("onMangaStyleChange = readerGraph.config::setMangaStyle"))
    }

    @Test
    fun `style assets wait for commit or cancel before deletion`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val sheet = text("feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderPanels.kt")
        val screen = text("feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreen.kt")
        val settings = text(
            "app/src/main/java/dev/eireader/app/features/settings/ui/ReaderSettingsScreen.kt",
        )
        val assets = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleAssets.kt",
        )
        // Imports report created paths upward; settings and sheet defer deletion.
        assertTrue(controls.contains("importReaderAsset("))
        assertTrue(controls.contains("onImported = { onFontImported?.invoke(it) }"))
        assertTrue(controls.contains("onImported = { onBackgroundImported?.invoke(it) }"))
        // Settings host persists via the debounced handler, then releases old
        // and superseded draft files in one place. Reverting or leaving without
        // a pending edit hands the persisted style to onDiscard instead.
        assertTrue(controls.contains("deferAssetDeletion: Boolean = false"))
        assertTrue(settings.contains("deferAssetDeletion = true"))
        assertTrue(settings.contains("onFontImported = styleAssets::trackFont"))
        assertTrue(settings.contains("onBackgroundImported = styleAssets::trackBackground"))
        assertTrue(settings.contains("releaseReplacedStyleAssets(previous, next, readerGraph.assets)"))
        assertTrue(settings.contains("styleAssets.releaseUnreferenced(next, readerGraph.assets)"))
        assertTrue(settings.contains("onDiscard: (T) -> Unit = {}"))
        assertTrue(
            settings.contains(
                "onDiscard = { styleAssets.releaseUnreferenced(it, readerGraph.assets) }",
            ),
        )
        assertTrue(settings.contains("if (edited) commit(draft) else discard(draft)"))
        assertTrue(settings.contains("internal class DebouncedDraft<T>"))
        assertTrue(settings.contains("if (draft == synced)"))
        assertTrue(
            "reverting inside the debounce window must release imported files",
            settings.substringAfter("if (draft == synced)").substringBefore("delay(")
                .contains("discard(draft)"),
        )
        assertFalse(
            "settings must not delete assets before the commit",
            Regex("assets\\.delete(Font|Background)\\(").containsMatchIn(settings),
        )
        // Reader sheet preview keeps every imported file until Save/Cancel so a
        // replaced or cancelled import cannot leak; the sheet must defer
        // deletion rather than using the controls' default.
        assertTrue(sheet.contains("deferAssetDeletion = true"))
        assertTrue(sheet.contains("importReaderAsset("))
        assertTrue(sheet.contains("assets.importFont(uri, previousPath = null)"))
        assertTrue(sheet.contains("onImported = onFontImported"))
        assertTrue(sheet.contains("onBackgroundImported = onBackgroundImported"))
        assertTrue(sheet.contains("customFontName = style.customFontName?.takeIf { it.isNotBlank() }"))
        assertFalse(sheet.contains("customFontName ?: style.customFontPath"))
        assertTrue(screen.contains("val styleAssets = remember { ReaderStyleAssetTracker() }"))
        assertTrue(screen.contains("styleAssets.discardAll(graph.assets)"))
        assertTrue(screen.contains("releaseReplacedStyleAssets(previous, previewed, graph.assets)"))
        assertTrue(screen.contains("styleAssets.releaseUnreferenced(previewed, graph.assets)"))
        assertTrue(screen.contains("styleAssets.trackFont(path)"))
        assertTrue(screen.contains("styleAssets.trackBackground(path)"))
        // Tracker contract itself.
        assertTrue(assets.contains("class ReaderStyleAssetTracker"))
        assertTrue(assets.contains("fun releaseUnreferenced(style: ReaderStyle, assets: ReaderAssetPort)"))
        assertTrue(assets.contains("fun discardAll(assets: ReaderAssetPort)"))
        assertTrue(assets.contains("fun releaseReplacedStyleAssets("))
        assertTrue(assets.contains("suspend fun <T : Any> importReaderAsset("))
    }

    @Test
    fun `color swatches expose localized names selected state and slider values`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        val rows = text("ui-kit/src/main/java/dev/eireader/uikit/SettingsRows.kt")
        val slider = text("ui-kit/src/main/java/dev/eireader/uikit/EiSlider.kt")
        val tts = text("feature-tts/src/main/java/dev/eireader/feature/tts/ui/TtsSettingsPanel.kt")
        val swatch = rows.substringAfter("fun EiSwatchDot(")
        val swatchBox = swatch.substringBefore("if (letterColor != null)")
        assertTrue(swatch.contains("contentDescription: String"))
        assertTrue(swatchBox.contains("clickable(role = Role.RadioButton, onClick = onClick)"))
        assertTrue(swatchBox.contains(".semantics {"))
        assertTrue(swatchBox.contains("this.selected = selected"))
        assertTrue(swatchBox.contains("this.contentDescription = contentDescription"))
        assertTrue(swatch.substringAfter("if (letterColor != null)").contains("clearAndSetSemantics"))
        assertTrue(rows.substringAfter("fun SettingsValueRow(").contains("stateDescription: String? = null"))
        assertTrue(rows.substringAfter("fun SettingsValueRow(").contains("this.stateDescription = stateDescription"))
        val expandable = controls.substringAfter("private fun ReaderStyleExpandable(")
            .substringBefore("@OptIn")
        assertTrue(expandable.contains("stateDescription = stringResource("))
        assertTrue(expandable.contains("R.string.rd_expanded"))
        assertTrue(expandable.contains("R.string.rd_collapsed"))
        assertTrue(controls.contains("contentDescription = autoLabel"))
        assertTrue(controls.contains("contentDescription = stringResource(entry.labelRes)"))
        assertTrue(controls.contains("contentDescription = stringResource(background.labelRes)"))
        assertFalse("text swatches must not fall back to the Auto label", controls.contains("labels.getOrElse"))
        assertFalse("background swatches must map labels per palette entry", controls.contains("backgroundLabelRes"))
        // Every text-color swatch shows the same "A" specimen as the background
        // row, tinted with a contrasting ink so light/dark chips stay legible.
        val textColors = controls.substringAfter("private fun TextColorSection(")
            .substringBefore("@OptIn")
        assertTrue(textColors.contains("letterColor = contrastInkFor(fill)"))
        assertFalse(textColors.contains("letterColor = null"))
        assertTrue(controls.contains("import dev.eireader.uikit.contrastInkFor"))
        val palette = text("feature-reader/src/main/java/dev/eireader/feature/reader/ReaderStyle.kt")
        assertTrue(palette.contains("data class ReaderTextColor("))
        assertTrue(palette.contains("val labelRes: Int"))
        assertTrue(slider.contains("stateDescription: String? = null"))
        assertTrue(slider.contains("this.stateDescription = stateDescription"))
        val sliderRow = rows.substringAfter("fun SettingsSliderRow(").substringBefore("fun EiSwatchDot(")
        assertTrue(sliderRow.contains("stateDescription = valueText"))
        assertTrue(tts.contains("TtsHighlightColorLabels"))
        assertTrue(
            Regex("contentDescription = stringResource\\(").findAll(tts).count() >= 2,
        )
        assertEquals(2, Regex("EiSwatchDot\\(").findAll(tts).count())
        val colorKeys = listOf(
            "auto", "ink", "espresso", "stone", "white", "parchment", "terracotta",
            "copper", "gold", "sage", "teal", "blue", "plum",
        ).map { "rd_color_$it" }
        val bgKeys = listOf(
            "auto", "paper", "cream", "sepia", "sand", "gray", "slate", "dark", "black",
            "night", "forest", "ocean", "rose", "lavender",
        ).map { "rd_bg_$it" }
        val ttsKeys = listOf(
            "gold", "plum", "orchid", "sage", "teal", "sky", "coral", "salmon", "honey",
            "taupe", "violet", "sand",
        ).map { "tts_hl_$it" }
        for (locale in locales) {
            val readerXml = text("feature-reader/src/main/res/$locale/strings.xml")
            for (key in colorKeys + bgKeys) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(readerXml)?.groupValues?.get(1)
                assertTrue("$locale $key is empty", !value.isNullOrBlank())
            }
            val ttsXml = text("feature-tts/src/main/res/$locale/strings.xml")
            for (key in ttsKeys) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(ttsXml)?.groupValues?.get(1)
                assertTrue("$locale $key is empty", !value.isNullOrBlank())
            }
        }
    }

    @Test
    fun `reader style value units use localized format strings`() {
        val controls = text(
            "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderStyleControls.kt",
        )
        for (key in listOf(
            "rd_unit_sp_fmt",
            "rd_unit_dp_fmt",
            "rd_unit_em_fmt",
            "rd_unit_line_height_fmt",
        )) {
            assertTrue("controls missing R.string.$key", controls.contains("R.string.$key"))
        }
        assertFalse(controls.contains(" + \" sp\""))
        assertFalse(controls.contains(" + \" dp\""))
        assertFalse(controls.contains("\"%.2f×\""))
        assertFalse(controls.contains("\"%.2f em\""))
        assertFalse(controls.contains("} dp\""))
        for (locale in locales) {
            val xml = text("feature-reader/src/main/res/$locale/strings.xml")
            for (key in listOf(
                "rd_unit_sp_fmt",
                "rd_unit_dp_fmt",
                "rd_unit_em_fmt",
                "rd_unit_line_height_fmt",
            )) {
                val value = Regex("name=\"$key\"[^>]*>([^<]*)<")
                    .find(xml)?.groupValues?.get(1)
                assertTrue("$locale $key must format an argument", value?.contains("%1\$s") == true)
            }
        }
    }
}
