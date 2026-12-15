package dev.mirutime.app.features.translation.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TranslationMemoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @After
    fun resetMemory() {
        TranslationMemory.clearForTests()
    }

    @Test
    fun entriesSurviveReloadFromDisk() {
        val file = temporaryFolder.newFile("translation-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("identity", "Terjemahan yang tersimpan", "chapter://one")

        TranslationMemory.clearForTests()
        TranslationMemory.initialize(file)

        assertEquals("Terjemahan yang tersimpan", TranslationMemory.get("identity"))
    }

    @Test
    fun aMemoryHitPersistsItsChapterOwnerAcrossRestart() {
        val file = temporaryFolder.newFile("shared-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("shared", "same translation", "chapter://origin")
        TranslationMemory.get("shared", "chapter://reused")
        TranslationMemory.flushOwnerChanges()

        TranslationMemory.clearForTests()
        TranslationMemory.initialize(file)
        TranslationMemory.forgetChapters(listOf("chapter://origin"))

        assertEquals("same translation", TranslationMemory.get("shared"))
        TranslationMemory.forgetChapters(listOf("chapter://reused"))
        assertEquals(null, TranslationMemory.get("shared"))
    }

    @Test
    fun keyChangesWhenPromptOrSourceChanges() {
        val base = translationMemoryKey("book", "en", "id", "GEMINI", "prompt-1", "Mage enters")

        assertNotEquals(base, translationMemoryKey("book", "en", "id", "GEMINI", "prompt-2", "Mage enters"))
        assertNotEquals(base, translationMemoryKey("book", "en", "id", "GEMINI", "prompt-1", "Wizard enters"))
    }

    @Test
    fun managementViewListsAndRemovesEntries() {
        val file = temporaryFolder.newFile("managed-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("one", "satu", "chapter://a")
        TranslationMemory.put("two", "dua", "chapter://b")

        assertEquals(2, TranslationMemory.count())
        assertEquals(setOf("satu", "dua"), TranslationMemory.records().map { it.value }.toSet())
        assertEquals(listOf("chapter://a"), TranslationMemory.records().first { it.key == "one" }.chapters)

        assertTrue(TranslationMemory.remove("one"))
        assertFalse(TranslationMemory.remove("missing"))

        // The removal reaches the file, not only the in-memory map.
        TranslationMemory.clearForTests()
        TranslationMemory.initialize(file)
        assertEquals(listOf("dua"), TranslationMemory.records().map { it.value })
    }

    @Test
    fun clearAllDeletesTheBackingFile() {
        val file = temporaryFolder.newFile("cleared-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("one", "satu", "chapter://a")

        TranslationMemory.clearAll()

        assertEquals(0, TranslationMemory.count())
        assertFalse(file.exists())
    }
}
