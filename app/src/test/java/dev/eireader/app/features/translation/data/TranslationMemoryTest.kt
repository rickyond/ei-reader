package dev.eireader.app.features.translation.data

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
    fun aQueuedRewriteKeepsRowsWrittenBeforeIt() {
        val file = temporaryFolder.newFile("queued-rewrite.tsv")
        TranslationMemory.initialize(file)
        // Appends and a rewrite are queued back to back; the rewrite writes a
        // snapshot, so a row from an earlier queued append must not be lost.
        TranslationMemory.put("one", "satu", "chapter://a")
        TranslationMemory.put("two", "dua", "chapter://b")
        TranslationMemory.put("one", "satu v2", "chapter://a")

        TranslationMemory.clearForTests()
        TranslationMemory.initialize(file)

        assertEquals("satu v2", TranslationMemory.get("one"))
        assertEquals("dua", TranslationMemory.get("two"))
    }

    @Test
    fun keyChangesWhenPromptOrSourceChanges() {
        val base = translationMemoryKey("book", "en", "id", "prompt-1", "Mage enters")

        assertNotEquals(base, translationMemoryKey("book", "en", "id", "prompt-2", "Mage enters"))
        assertNotEquals(base, translationMemoryKey("book", "en", "id", "prompt-1", "Wizard enters"))
        assertNotEquals(base, translationMemoryKey("book", "id", "en", "prompt-1", "Mage enters"))
        // No provider in the identity: rotating endpoints must keep the memory.
        assertEquals(base, translationMemoryKey("book", "en", "id", "prompt-1", "Mage enters"))
        // The pre-v0.1.25 key still differs, so the fallback lookup is not a no-op.
        assertNotEquals(
            base,
            legacyTranslationMemoryKey("book", "en", "id", "GEMINI", "prompt-1", "Mage enters"),
        )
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
        // A write is queued; clearing must win over it, not race with it.
        TranslationMemory.clearAll()
        TranslationMemory.flushWrites()

        assertEquals(0, TranslationMemory.count())
        assertFalse(file.exists())
    }

    @Test
    fun oneBookCannotEvictAnotherBooksBlocks() {
        repeat(TranslationMemory.MAX_PER_BOOK + 5) { index ->
            TranslationMemory.put("big-$index", "besar $index", "chapter://big", "book://big")
        }
        TranslationMemory.put("small-1", "kecil", "chapter://small", "book://small")

        assertEquals(TranslationMemory.MAX_PER_BOOK, TranslationMemory.records().count { it.book == "book://big" })
        assertEquals(listOf("kecil"), TranslationMemory.records().filter { it.book == "book://small" }.map { it.value })
        // The oldest rows of the big book are the ones that went.
        assertEquals(null, TranslationMemory.get("big-0"))
        assertEquals("besar 3004", TranslationMemory.get("big-3004"))
    }

    @Test
    fun aFileWrittenBeforeThePerBookCapStillLoads() {
        val file = temporaryFolder.newFile("legacy-memory.tsv")
        fun b64(text: String) = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(text.toByteArray())
        file.writeText("${b64("old")}\t${b64("lama")}\t${b64("chapter://one")}\n")
        TranslationMemory.initialize(file)

        assertEquals("lama", TranslationMemory.get("old"))
        assertEquals("", TranslationMemory.records().single().book)
    }

    @Test
    fun aBookSurvivesExportAndImport() {
        TranslationMemory.put("one", "satu", "chapter://a", "book://a")
        val exported = exportTranslationMemory()
        TranslationMemory.clearAll()

        importTranslationMemory(exported).getOrThrow()

        assertEquals("book://a", TranslationMemory.records().single().book)
    }

    @Test
    fun exportRoundTripsIntoAnotherDeviceAndStaysIdempotent() {
        val file = temporaryFolder.newFile("transferred-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("one", "satu", "chapter://a")
        TranslationMemory.put("two", "dua", "chapter://b")

        val exported = exportTranslationMemory()
        TranslationMemory.clearAll()
        assertEquals(0, TranslationMemory.count())

        assertEquals(2, importTranslationMemory(exported).getOrThrow())
        assertEquals(
            mapOf("satu" to listOf("chapter://a"), "dua" to listOf("chapter://b")),
            TranslationMemory.records().associate { it.value to it.chapters },
        )
        // Importing the same file again changes nothing.
        assertEquals(0, importTranslationMemory(exported).getOrThrow())
    }

    @Test
    fun importReplacesTheValueAndUnionsChapterOwners() {
        val file = temporaryFolder.newFile("merge-memory.tsv")
        TranslationMemory.initialize(file)
        TranslationMemory.put("one", "lama", "chapter://a")

        val merged = importTranslationMemory(
            """{"version":1,"entries":[{"key":"one","value":"baru","chapters":["chapter://b"]}]}""",
        ).getOrThrow()

        assertEquals(1, merged)
        assertEquals("baru", TranslationMemory.get("one"))
        assertEquals(
            setOf("chapter://a", "chapter://b"),
            TranslationMemory.records().single().chapters.toSet(),
        )
    }

    @Test
    fun importRejectsAForeignDocument() {
        assertTrue(importTranslationMemory("not a memory file").isFailure)
        assertTrue(
            importTranslationMemory("""{"version":2,"entries":[]}""").isFailure,
        )
    }
}
