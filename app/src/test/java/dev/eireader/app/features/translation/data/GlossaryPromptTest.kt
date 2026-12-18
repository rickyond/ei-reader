package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.translation.domain.TranslationRequest
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationRevision
import dev.eireader.translator.TranslationUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryPromptTest {
    @Test
    fun glossaryUsesBuiltinPromptAndOnlyEnabledTerms() {
        val prompt = composePrompt(
            base = "",
            override = "",
            append = false,
            glossary = listOf(
                GlossaryTerm("mage", "mage"),
                GlossaryTerm("assassin", "pembunuh", enabled = false),
            ),
        )?.text

        assertNotNull(prompt)
        assertTrue(prompt!!.contains("professional literary translator"))
        assertTrue(prompt.contains("\"mage\" → \"mage\""))
        assertFalse(prompt.contains("\"assassin\" → \"pembunuh\""))
        assertTrue(prompt.contains("translations"))
    }

    @Test
    fun emptyIndonesianPromptRetainsCacheVersionForPolicyChanges() {
        val prompt = composePrompt(
            base = "",
            override = "",
            append = false,
            targetLanguage = "id-ID",
        )

        assertNotNull(prompt)
        assertEquals("", prompt!!.text)
        assertEquals("ei-reader-literary-v6", prompt.version)
        assertNull(
            composePrompt(base = "", override = "", append = false, targetLanguage = "en"),
        )
    }

    @Test
    fun customPromptAndGlossaryAreComposedOnce() {
        val prompt = composePrompt(
            base = "Custom prompt from the reader",
            override = "Book-specific style",
            append = true,
            glossary = listOf(GlossaryTerm("Heavenly Golden Thunder Body", "Heavenly Golden Thunder Body")),
        )!!.text

        assertTrue(prompt.contains("Book-specific style"))
        assertTrue(prompt.contains("\"Heavenly Golden Thunder Body\" → \"Heavenly Golden Thunder Body\""))
        assertFalse(prompt.contains("INDONESIAN NOVEL TRANSLATION POLICY"))
    }

    @Test
    fun growingGlossaryKeepsThePromptIdentityStable() {
        val before = composePrompt(
            base = "",
            override = "",
            append = false,
            glossary = listOf(GlossaryTerm("mage", "mage")),
        )!!
        val after = composePrompt(
            base = "",
            override = "",
            append = false,
            glossary = listOf(
                GlossaryTerm("mage", "mage"),
                GlossaryTerm("Sword Saint", "Sword Saint"),
            ),
        )!!

        // Harvested terms change what the model sees...
        assertNotEquals(before.text, after.text)
        assertTrue(after.text.contains("\"Sword Saint\" → \"Sword Saint\""))
        // ...but not which translation row the chapter owns.
        assertEquals(
            ChapterTranslationPlanner.promptHash(before),
            ChapterTranslationPlanner.promptHash(after),
        )
    }

    @Test
    fun aRealPromptChangeStillChangesTheIdentity() {
        val first = composePrompt(base = "Prompt A", override = "", append = false)
        val second = composePrompt(base = "Prompt B", override = "", append = false)

        assertNotEquals(
            ChapterTranslationPlanner.promptHash(first),
            ChapterTranslationPlanner.promptHash(second),
        )
    }

    @Test
    fun aGrownGlossaryDoesNotRelabelAFinishedChapter() {
        // The reader compares this key with its live entry to decide whether the
        // chapter may still be shown translated; harvest must not change it.
        fun request(glossary: List<GlossaryTerm>) = TranslationRequest(
            bookId = 1,
            bookUrl = "book",
            chapterUrl = "chapter",
            units = listOf(TranslationUnit("0", "Hello")),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
            provider = ProviderId.GEMINI,
            prompt = composePrompt(base = "", override = "", append = false, glossary = glossary),
            revision = TranslationRevision(sourceHash = "source", pipelineVersion = "p"),
        )

        assertEquals(
            translationConfigKey(request(listOf(GlossaryTerm("mage", "mage")))),
            translationConfigKey(
                request(
                    listOf(GlossaryTerm("mage", "mage"), GlossaryTerm("Sword Saint", "Sword Saint")),
                ),
            ),
        )
    }
}
