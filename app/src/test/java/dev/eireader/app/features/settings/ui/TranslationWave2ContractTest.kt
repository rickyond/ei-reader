package dev.eireader.app.features.settings.ui

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 2 UI polish contracts: override manager, prompt sheet and translation search. */
class TranslationWave2ContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val subScreens = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSubScreens.kt"
    private val settings = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSettingsScreen.kt"
    private val search = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSearchScreen.kt"

    @Test
    fun `override filter matches title and state`() {
        assertTrue(overrideVisible("The Dragon", true, "drag", OverrideFilter.All))
        assertTrue(overrideVisible("The Dragon", false, "  DRAGON ", OverrideFilter.All))
        assertFalse(overrideVisible("The Dragon", true, "missing", OverrideFilter.All))
        assertFalse(overrideVisible("The Dragon", false, "", OverrideFilter.On))
        assertTrue(overrideVisible("The Dragon", true, "", OverrideFilter.On))
        assertFalse(overrideVisible("The Dragon", true, "", OverrideFilter.Off))
        assertTrue(overrideVisible("The Dragon", false, "", OverrideFilter.Off))
    }

    @Test
    fun `override screens have search filter empty states and scoped reset`() {
        val text = source(subScreens)
        assertTrue(text.contains("R.string.st_tr_override_search_novel"))
        assertTrue(text.contains("R.string.st_tr_override_search_plugin"))
        assertTrue(text.contains("overrideVisible("))
        assertTrue(text.contains("EiChipFlow("))
        assertTrue(text.contains("EiFilterChip("))
        assertTrue(text.contains("R.string.st_tr_override_filter_all"))
        assertTrue(text.contains("R.string.st_tr_overrides_empty_novel"))
        assertTrue(text.contains("R.string.st_tr_overrides_empty_plugin"))
        assertTrue(text.contains("R.string.st_tr_overrides_no_results_title"))
        assertTrue(text.contains("R.string.st_tr_overrides_clear_filters"))
        assertTrue(text.contains("EiEmptyState("))
        assertTrue(text.contains("TranslationListSkeleton()"))
        assertTrue(text.contains("EiConfirmDialog("))
        assertTrue(text.contains("s.novelTranslation.clear()"))
        assertTrue(text.contains("s.pluginTranslation.clear()"))
        assertTrue(text.contains("s.pluginTranslation.remove(pluginId)"))
        assertTrue(text.contains("s.novelTranslation.remove(dev.eireader.data.library.bookKeyUrl(bookUrl))"))
        assertTrue(text.contains("R.string.st_tr_overrides_reset_title"))
        assertTrue(text.contains("R.string.st_tr_overrides_reset_desc"))
        assertFalse(text.contains("config.source.ifBlank { \"·\" }"))
    }

    @Test
    fun `prompt sheet has placeholder chips preview dirty guard and inline overwrite`() {
        val text = source(settings)
        assertTrue(text.contains("TextFieldValue"))
        assertTrue(text.contains("insertPlaceholder"))
        assertTrue(text.contains("EiChipFlow("))
        assertFalse(text.contains("EiFilterChip("))
        assertTrue(text.contains("\"{source_language}\""))
        assertTrue(text.contains("\"{target_language}\""))
        assertTrue(text.contains("promptPreview("))
        assertTrue(text.contains("promptLanguageName("))
        assertTrue(text.contains("R.string.st_tr_prompt_preview"))
        assertTrue(text.contains("R.string.st_tr_prompt_preview_empty"))
        assertTrue(text.contains("maxLines = 6"))
        assertTrue(text.contains("TextOverflow.Ellipsis"))
        assertTrue(text.contains("R.string.st_tr_prompt_unsaved"))
        assertTrue(text.contains("R.string.st_tr_prompt_discard_confirm"))
        assertTrue(text.contains("R.string.st_tr_prompt_keep_editing"))
        assertTrue(text.contains("onDismissAttempt ="))
        assertTrue(text.contains("pendingPresetOverwrite"))
        assertTrue(text.contains("R.string.st_tr_preset_overwrite_title"))
        assertTrue(text.contains("R.string.st_tr_preset_overwrite_message"))
        assertTrue(text.contains("R.string.st_tr_preset_overwrite_confirm"))
        assertTrue(text.contains("s.promptPresets.removeAll { it.first.equals(name, ignoreCase = true) }"))
        assertTrue(text.contains("it.first.equals(clean, ignoreCase = true)"))
        assertTrue(text.contains("R.string.st_tr_preset_delete_title"))
        assertTrue(text.contains("onSaveText(text)"))
        assertTrue(text.contains("s.promptEnglishLocale = englishNames"))
        assertFalse(text.contains("EiConfirmDialog("))
    }

    @Test
    fun `prompt preview resolves placeholders and keeps blanks`() {
        assertEquals(
            "Translate from Chinese to Russian.",
            promptPreview("Translate from {source_language} to {target_language}.", "Chinese", "Russian"),
        )
        assertEquals(
            "from {source_language} to Japanese",
            promptPreview("from {source_language} to {target_language}", null, "Japanese"),
        )
        assertEquals(
            "from Korean to {target_language}",
            promptPreview("from {source_language} to {target_language}", "Korean", " "),
        )
        assertEquals("Chinese", promptLanguageName("zh", true))
        assertEquals("Indonesian", promptLanguageName("in", true))
    }

    @Test
    fun `language name overload respects the given locale`() {
        assertEquals("Indonesian", uiLanguageName("in", java.util.Locale.ENGLISH))
        assertEquals("German", uiLanguageName("de", java.util.Locale.ENGLISH))
    }

    @Test
    fun `translation search has min row target highlight reset and result limit`() {
        val text = source(search)
        assertTrue(text.contains("defaultMinSize(minHeight = EiSize.Row)"))
        assertTrue(text.contains("clickable(role = Role.Button)"))
        assertTrue(text.contains("highlightMatches("))
        assertTrue(text.contains("SpanStyle("))
        assertTrue(text.contains("FontWeight.SemiBold"))
        assertTrue(text.contains("AnnotatedString"))
        assertTrue(text.contains("EiEmptyState("))
        assertTrue(text.contains("R.string.st_ts_no_match"))
        assertTrue(text.contains("R.string.st_ts_clear_search"))
        assertTrue(text.contains("R.string.st_ts_show_more"))
        assertTrue(text.contains("TranslationSearchPageSize = 30"))
        assertTrue(text.contains("hits.take(visibleCount)"))
        assertTrue(text.contains("delay(350)"))
        assertTrue(text.contains("withContext(Dispatchers.IO)"))
        // New query clears stale hits before the debounce; failed scans resolve
        // as no results and always clear loading.
        val effect = text.substring(text.indexOf("LaunchedEffect(trimmed)"), text.indexOf("SettingsPage("))
        val hitReset = effect.indexOf("hits = emptyList()")
        assertTrue(hitReset in 0 until effect.indexOf("delay(350)"))
        assertTrue(effect.contains("searched = false"))
        assertTrue(effect.contains("try {"))
        assertTrue(effect.contains("catch (e: CancellationException)"))
        assertTrue(effect.contains("catch (_: Throwable)"))
        assertTrue(effect.contains("finally {"))
        assertTrue(effect.contains("loading = false"))
    }

    @Test
    fun `highlight marks every case insensitive match`() {
        val styled = highlightMatches(
            "The dragon and DRAGON",
            "dragon",
            SpanStyle(fontWeight = FontWeight.Bold),
        )
        assertEquals("The dragon and DRAGON", styled.text)
        assertEquals(2, styled.spanStyles.size)
        assertEquals(4, styled.spanStyles[0].start)
        assertEquals(10, styled.spanStyles[0].end)
        assertEquals(15, styled.spanStyles[1].start)
        assertEquals(21, styled.spanStyles[1].end)
        assertTrue(highlightMatches("abc", "", SpanStyle()).spanStyles.isEmpty())
    }
}
