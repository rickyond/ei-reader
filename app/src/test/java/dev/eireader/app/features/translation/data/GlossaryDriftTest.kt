package dev.eireader.app.features.translation.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryDriftTest {

    @Test
    fun `pairs come from the glossary section of the prompt`() {
        val prompt = "Translate faithfully." +
            ChapterTranslationPlanner.GLOSSARY_MARKER +
            "\nGLOSSARY (mandatory; match source terms case-insensitively and preserve each " +
            "target spelling exactly):\n\"mage\" → \"mage\"\n\"level up\" → \"naik level\""

        assertEquals(
            listOf(GlossaryPair("mage", "mage"), GlossaryPair("level up", "naik level")),
            glossaryPairsFromPrompt(prompt),
        )
        assertTrue(glossaryPairsFromPrompt("Translate faithfully.").isEmpty())
    }

    @Test
    fun `a term the translation ignores is reported`() {
        val drift = glossaryDrift(
            sources = listOf("The mage enters the room."),
            translations = listOf("Penyihir itu masuk ke ruangan."),
            pairs = listOf(GlossaryPair("mage", "mage")),
        )

        assertEquals(listOf("mage"), drift)
    }

    @Test
    fun `an honoured term is not reported`() {
        val drift = glossaryDrift(
            sources = listOf("The mage enters the room."),
            translations = listOf("Sang mage masuk ke ruangan."),
            pairs = listOf(GlossaryPair("mage", "mage")),
        )

        assertEquals(emptyList<String>(), drift)
    }

    @Test
    fun `terms absent from the chapter are not judged`() {
        val drift = glossaryDrift(
            sources = listOf("The knight enters the room."),
            translations = listOf("Sang knight masuk ke ruangan."),
            pairs = listOf(GlossaryPair("mage", "mage")),
        )

        assertEquals(emptyList<String>(), drift)
    }

    @Test
    fun `matching is whole word and case insensitive`() {
        // "imagen" and "damage" contain the letters of "mage" but are not the term.
        assertEquals(
            emptyList<String>(),
            glossaryDrift(
                sources = listOf("The imagen took damage."),
                translations = listOf("Gambarnya rusak."),
                pairs = listOf(GlossaryPair("mage", "mage")),
            ),
        )
        // The target side is judged the same way, and multi-word targets work.
        assertEquals(
            emptyList<String>(),
            glossaryDrift(
                sources = listOf("Open the status window."),
                translations = listOf("Buka STATUS WINDOW sekarang."),
                pairs = listOf(GlossaryPair("status window", "status window")),
            ),
        )
    }
}
