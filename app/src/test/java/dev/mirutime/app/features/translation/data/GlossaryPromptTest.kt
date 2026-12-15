package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.GlossaryTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        assertEquals("ei-reader-literary-v5", prompt.version)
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
}
