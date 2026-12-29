package dev.eireader.app.features.reader.ui

import androidx.compose.runtime.saveable.SaverScope
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.ui.TranslationConfigSaver
import dev.eireader.app.features.settings.ui.translationConfigFromSaveableRow
import dev.eireader.app.features.settings.ui.translationConfigSaveableRow
import dev.eireader.data.library.bookKeyUrl
import dev.eireader.data.library.libraryBookKey
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reader translation panel contracts and pure helpers. */
class ReaderTranslationPanelContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val panel = "src/main/java/dev/eireader/app/features/reader/ui/AppReaderTranslationPanel.kt"
    private val locales = listOf(
        "values", "values-ru", "values-es", "values-pt", "values-in", "values-vi",
        "values-fr", "values-de", "values-it", "values-tr", "values-ar",
    )

    @Test
    fun `effective status and switch off hint distinguish book plugin global and off`() {
        assertEquals(
            ReaderTranslationLevel.Book,
            readerTranslationLevel(bookEnabled = true, pluginEnabled = true, globalEnabled = true),
        )
        assertEquals(
            ReaderTranslationLevel.Plugin,
            readerTranslationLevel(bookEnabled = false, pluginEnabled = true, globalEnabled = true),
        )
        assertEquals(
            ReaderTranslationLevel.Global,
            readerTranslationLevel(bookEnabled = false, pluginEnabled = false, globalEnabled = true),
        )
        assertEquals(
            ReaderTranslationLevel.Off,
            readerTranslationLevel(bookEnabled = false, pluginEnabled = false, globalEnabled = false),
        )
        assertTrue(readerTranslationOffHint(ReaderTranslationLevel.Plugin))
        assertTrue(readerTranslationOffHint(ReaderTranslationLevel.Global))
        assertFalse(readerTranslationOffHint(ReaderTranslationLevel.Book))
        assertFalse(readerTranslationOffHint(ReaderTranslationLevel.Off))
    }

    @Test
    fun `key warning only fires when enabled and effective provider misses a key`() {
        assertFalse(readerTranslationKeyWarning(effectiveEnabled = false, providerMissingKey = true))
        assertFalse(readerTranslationKeyWarning(effectiveEnabled = true, providerMissingKey = false))
        assertTrue(readerTranslationKeyWarning(effectiveEnabled = true, providerMissingKey = true))
    }

    @Test
    fun `effective translation cascade covers plugin fallback blank provider and off`() {
        val pluginOn = TranslationConfig(enabled = true, provider = "DEEPL")
        val novelOff = TranslationConfig(enabled = false, provider = "OPENAI")

        val pluginOnly = readerEffectiveTranslation(
            novel = novelOff,
            plugin = pluginOn,
            globalEnabled = false,
            globalProvider = "GOOGLE_PA",
        )
        assertTrue(pluginOnly.effectiveEnabled)
        assertEquals(ReaderTranslationLevel.Plugin, pluginOnly.level)
        assertEquals("DEEPL", pluginOnly.providerKey)
        assertTrue(readerTranslationKeyWarning(pluginOnly.effectiveEnabled, providerMissingKey = true))

        val blankNovel = readerEffectiveTranslation(
            novel = TranslationConfig(enabled = true, provider = "  "),
            plugin = pluginOn,
            globalEnabled = true,
            globalProvider = "GOOGLE_PA",
        )
        assertTrue(blankNovel.effectiveEnabled)
        assertEquals(ReaderTranslationLevel.Book, blankNovel.level)
        assertEquals("DEEPL", blankNovel.providerKey)

        val novelWins = readerEffectiveTranslation(
            novel = TranslationConfig(enabled = true, provider = "GEMINI"),
            plugin = pluginOn,
            globalEnabled = true,
            globalProvider = "GOOGLE_PA",
        )
        assertEquals("GEMINI", novelWins.providerKey)

        val off = readerEffectiveTranslation(
            novel = novelOff,
            plugin = TranslationConfig(enabled = false, provider = "DEEPL"),
            globalEnabled = false,
            globalProvider = "GOOGLE_PA",
        )
        assertFalse(off.effectiveEnabled)
        assertEquals(ReaderTranslationLevel.Off, off.level)
        assertEquals("GOOGLE_PA", off.providerKey)
        assertFalse(readerTranslationKeyWarning(off.effectiveEnabled, providerMissingKey = true))
    }

    @Test
    fun `translation draft saver round trips every field`() {
        val draft = TranslationConfig(
            enabled = true,
            source = "en",
            target = "ru",
            provider = "GEMINI",
            full = true,
            prompt = "keep names",
            hideLibrary = true,
            hideHistory = true,
            hideCatalog = true,
            hideSearch = true,
            chapterTitles = false,
        )
        assertEquals(draft, translationConfigFromSaveableRow(translationConfigSaveableRow(draft)))
        val saved = with(TranslationConfigSaver) {
            SaverScope { true }.save(draft)
        }
        assertNotNull(saved)
        val restored = TranslationConfigSaver.restore(saved!!)
        assertEquals(draft, restored)
    }

    @Test
    fun `save gate needs dirty config and a valid pair`() {
        val previousSource = AppSettings.globalSource
        val previousTarget = AppSettings.globalTarget
        AppSettings.globalSource = "en"
        AppSettings.globalTarget = "id"
        try {
            assertFalse(readerTranslationSaveEnabled(TranslationConfig(enabled = false), dirty = false))
            assertTrue(readerTranslationSaveEnabled(TranslationConfig(enabled = false), dirty = true))
            assertFalse(
                readerTranslationSaveEnabled(
                    TranslationConfig(enabled = true, source = "en", target = "en"),
                    dirty = true,
                ),
            )
            assertFalse(
                readerTranslationSaveEnabled(
                    // Inherited target resolves to "id", colliding with source.
                    TranslationConfig(enabled = true, source = "id", target = ""),
                    dirty = true,
                ),
            )
            assertTrue(
                readerTranslationSaveEnabled(
                    TranslationConfig(enabled = true, source = "en", target = "ru"),
                    dirty = true,
                ),
            )
        } finally {
            AppSettings.globalSource = previousSource
            AppSettings.globalTarget = previousTarget
        }
    }

    @Test
    fun `save and reset cover book url and legacy library keys`() {
        val url = "https://example.com/book"
        val libraryKey = libraryBookKey("src", url)
        val decoded = bookKeyUrl(libraryKey)
        assertEquals(url, decoded)
        val keys = readerTranslationKeys(libraryKey)
        assertEquals(url, keys.primary)
        assertTrue(keys.storedKeys.contains(libraryKey))
        assertTrue(keys.storedKeys.contains(url))

        val saved = TranslationConfig(enabled = true, source = "en", target = "ru", provider = "GEMINI")
        val stored = mutableMapOf(libraryKey to TranslationConfig(enabled = true, provider = "OPENAI"))
        assertEquals("OPENAI", existingReaderTranslation(stored, libraryKey)?.provider)
        saveReaderTranslation(stored, libraryKey, saved)
        assertFalse(stored.containsKey(libraryKey))
        assertEquals(saved, stored[url])
        assertEquals(saved, existingReaderTranslation(stored, libraryKey))

        stored[libraryKey] = TranslationConfig(enabled = true, provider = "OPENAI")
        stored[url] = saved
        resetReaderTranslation(stored, libraryKey)
        assertTrue(stored.isEmpty())

        val rawStored = mutableMapOf(url to saved)
        resetReaderTranslation(rawStored, url)
        assertTrue(rawStored.isEmpty())
        assertNull(existingReaderTranslation(rawStored, url))
    }

    @Test
    fun `reader panel guards dirty edits resets overrides and keeps draft across provider edit`() {
        val text = source(panel).replace("\r\n", "\n")
        assertTrue(text.contains("var config by rememberSaveable(bookUrl, stateSaver = TranslationConfigSaver)"))
        assertTrue(text.contains("var showGlossary by rememberSaveable(bookUrl)"))
        assertTrue(text.contains("var editingProviderKey by rememberSaveable(bookUrl)"))
        assertTrue(text.contains("var confirmReset by rememberSaveable(bookUrl)"))
        assertTrue(text.contains("var pendingDiscard by rememberSaveable(bookUrl)"))
        assertTrue(text.contains("val existing = existingReaderTranslation(s.novelTranslation, bookUrl)"))
        assertTrue(text.contains("val dirty = config != (existing ?: NovelTranslation())"))
        assertTrue(text.contains("LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }"))
        assertTrue(text.contains("onClose = {"))
        assertTrue(text.contains("val decision = promptDismissDecision(dirty)"))
        assertTrue(text.contains("if (decision.showDiscard) pendingDiscard = true else onDismiss()"))
        assertTrue(text.contains("onDismissAttempt = {"))
        assertTrue(text.contains("if (decision.showDiscard) pendingDiscard = true"))
        assertTrue(text.contains("decision.blocked"))
        assertFalse(text.contains("onClose = onDismiss"))
        assertTrue(text.contains("doneEnabled = readerTranslationSaveEnabled(config, dirty)"))
        assertTrue(text.contains("saveReaderTranslation(s.novelTranslation, bookUrl, config)"))
        assertTrue(text.contains("resetReaderTranslation(s.novelTranslation, bookUrl)"))
        assertTrue(text.contains("stickyHeader = when {"))
        assertTrue(text.contains("confirmReset ->"))
        assertTrue(text.contains("dirty && pendingDiscard ->"))
        assertTrue(text.contains("ResetOverrideInline("))
        assertTrue(text.contains("DiscardChangesInline("))
        assertTrue(text.contains("descriptionRes = R.string.st_tr_override_discard_desc"))
        assertTrue(text.contains("SheetHeaderAction("))
        assertTrue(text.contains("enabled = existing != null"))
        assertTrue(text.contains("label = stringResource(R.string.st_reset)"))
        assertTrue(text.contains("providerInitiallyExpanded = false"))
        assertTrue(text.contains("TranslationProviderPage("))
        assertTrue(text.contains("GlossarySection("))
        assertTrue(text.contains("EiActionRow("))
        assertTrue(text.contains("R.string.rd_translation_status_book"))
        assertTrue(text.contains("R.string.rd_translation_status_plugin"))
        assertTrue(text.contains("R.string.rd_translation_status_global"))
        assertTrue(text.contains("R.string.rd_translation_status_off"))
        assertTrue(text.contains("R.string.rd_translation_switch_off_hint"))
        assertTrue(text.contains("R.string.st_tr_provider_key_missing_hint"))
        assertTrue(text.contains("effectiveProvider.keyMissing()"))
        assertTrue(text.contains("readerEffectiveTranslation("))
        assertTrue(text.contains("resolveTranslationEnabled("))
        assertTrue(text.contains("resolveTranslationProvider("))
        assertTrue(text.contains("TranslationUsageStore.forBook(bookUrl)?.let"))
        assertFalse(text.contains("EiDialog("))
        // The draft state lives above the provider page branch, so opening and
        // returning from provider settings never drops unsaved edits.
        val configAt = text.indexOf("var config by rememberSaveable(bookUrl, stateSaver = TranslationConfigSaver)")
        val providerBranchAt = text.indexOf("val providerToEditKey = editingProviderKey")
        assertTrue(configAt in 0 until providerBranchAt)
        assertTrue(text.indexOf("TranslationProviderPage(", providerBranchAt) > providerBranchAt)
    }

    @Test
    fun `reader translation strings exist in every locale and orphan keys are gone`() {
        val newKeys = listOf(
            "rd_translation_status_book",
            "rd_translation_status_plugin",
            "rd_translation_status_global",
            "rd_translation_status_off",
            "rd_translation_switch_off_hint",
            "st_tr_provider_inherited",
            "st_tr_edit_provider_cd",
            "st_tr_provider_edit_global_hint",
            "st_tr_provider_key_missing_hint",
        )
        val oldKeys = listOf(
            "rd_translation_level_fmt",
            "rd_level_novel",
            "rd_level_plugin",
            "rd_level_global",
            "rd_level_none",
        )
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            newKeys.forEach { key ->
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
            oldKeys.forEach { key ->
                assertFalse("$locale still has $key", xml.contains("name=\"$key\""))
            }
        }
        val defaultXml = source("src/main/res/values/strings.xml")
        assertTrue(defaultXml.contains("On · This book"))
        assertNotNull(Regex("<string name=\"st_tr_edit_provider_cd\">[^<]*%1\\\$s[^<]*</string>").find(defaultXml))
        assertNotNull(Regex("<string name=\"st_tr_provider_key_missing_hint\">[^<]*%1\\\$s[^<]*</string>").find(defaultXml))
    }
}
