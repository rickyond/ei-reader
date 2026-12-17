package dev.mirutime.app.features.translation.data

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTranslationJobsTest {
    private val dir: File = Files.createTempDirectory("book-translation-jobs").toFile()
    private val file = File(dir, "book-translations.txt")

    @After
    fun tearDown() {
        BookTranslationJobs.clearForTests()
        dir.deleteRecursively()
    }

    @Test
    fun `request survives a reload and is dropped after it finishes`() {
        BookTranslationJobs.initialize(file)
        BookTranslationJobs.markRequested("https://example.test/book")

        assertTrue(BookTranslationJobs.books().contains("https://example.test/book"))
        assertEquals(setOf("https://example.test/book"), BookTranslationJobs.active.value)

        // Process restart: same file, empty memory.
        BookTranslationJobs.clearForTests()
        BookTranslationJobs.initialize(file)
        assertEquals(listOf("https://example.test/book"), BookTranslationJobs.books())

        BookTranslationJobs.clear("https://example.test/book")
        BookTranslationJobs.clearForTests()
        BookTranslationJobs.initialize(file)
        assertFalse(BookTranslationJobs.books().contains("https://example.test/book"))
    }

    @Test
    fun `blank and duplicate requests do not stack`() {
        BookTranslationJobs.initialize(file)
        BookTranslationJobs.markRequested("")
        BookTranslationJobs.markRequested("https://example.test/book")
        BookTranslationJobs.markRequested("https://example.test/book")

        assertEquals(1, BookTranslationJobs.books().size)
        assertEquals(1, BookTranslationJobs.active.value.size)
    }
}
