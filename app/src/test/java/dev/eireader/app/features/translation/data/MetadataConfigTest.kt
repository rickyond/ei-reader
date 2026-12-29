package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.translator.ProviderId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataConfigTest {
    private val bookUrl = "fake://lib/one"

    @After
    fun cleanup() {
        AppSettings.novelTranslation.remove(bookUrl)
        AppSettings.novelGlossaries.remove(bookUrl)
    }

    private fun store(provider: String, full: Boolean = true): MetadataConfig? {
        AppSettings.novelTranslation[bookUrl] = TranslationConfig(
            enabled = true,
            source = "en",
            target = "ru",
            provider = provider,
            full = full,
        )
        return metadataConfigFor(bookUrl)
    }

    // The free-provider guarantee lives in the translator library; the app
    // passes the user's selection through untouched.
    @Test
    fun `selected provider is passed through`() {
        assertEquals(ProviderId.GEMINI, store("GEMINI")?.provider)
        assertEquals(ProviderId.GOOGLE_PA, store("GOOGLE_PA")?.provider)
        assertNotNull(store("DEEPL"))
    }

    @Test
    fun `metadata prompt includes the book glossary`() {
        val glossaryWas = AppSettings.glossaryEnabled
        AppSettings.glossaryEnabled = true
        try {
            AppSettings.novelGlossaries[bookUrl] = listOf(GlossaryTerm("mage", "mage"))

            val config = store("GEMINI")

            assertNotNull(config?.prompt)
            assertTrue(config!!.prompt!!.text.contains("\"mage\" → \"mage\""))
        } finally {
            AppSettings.glossaryEnabled = glossaryWas
        }
    }

    @Test
    fun `standard scope yields no metadata config`() {
        // "Главы" translates chapter text only: title, description and chapter
        // titles stay original and a cached FULL row must not leak back.
        assertNull(store("GEMINI", full = false))
        assertNotNull(store("GEMINI", full = true))
    }

    @Test
    fun `synopsis lane resolves a config in standard scope`() {
        // The About card asks for the description on demand; the FULL gate is
        // what standard scope must not cross, not the whole config.
        assertNull(store("GEMINI", full = false))
        val description = descriptionConfigFor(bookUrl)
        assertNotNull(description)
        assertEquals("ru", description?.target?.value)
    }
}