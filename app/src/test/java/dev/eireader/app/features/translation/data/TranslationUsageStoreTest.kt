package dev.eireader.app.features.translation.data

import dev.eireader.translator.TokenUsage
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslationUsageStoreTest {
    private val dir: File = Files.createTempDirectory("translation-usage").toFile()
    private val file = File(dir, "translation-usage.tsv")

    @After
    fun tearDown() {
        TranslationUsageStore.resetForTests()
        dir.deleteRecursively()
    }

    @Test
    fun `records accumulate per book and ignore empty reports`() {
        TranslationUsageStore.initialize(file)

        TranslationUsageStore.record("book-a", TokenUsage(100, 40), now = 1L)
        TranslationUsageStore.record("book-a", TokenUsage(10, 5), now = 2L)
        TranslationUsageStore.record("book-b", TokenUsage(7, 3), now = 3L)
        // A blank book or a zero report must not create a row.
        TranslationUsageStore.record("", TokenUsage(50, 50), now = 4L)
        TranslationUsageStore.record("book-c", TokenUsage(0, 0), now = 5L)

        assertEquals(BookTokenUsage(110, 45, requests = 2, updatedAt = 2L), TranslationUsageStore.forBook("book-a"))
        assertEquals(1, TranslationUsageStore.forBook("book-b")?.requests)
        assertNull(TranslationUsageStore.forBook(""))
        assertNull(TranslationUsageStore.forBook("book-c"))
        assertEquals(2, TranslationUsageStore.books())
        assertEquals(165L, TranslationUsageStore.total().total)
    }

    @Test
    fun `library key and raw url are the same book`() {
        TranslationUsageStore.initialize(file)
        val key = dev.eireader.data.library.libraryBookKey("install", "https://book.test/1")

        TranslationUsageStore.record(key, TokenUsage(10, 5), now = 1L)
        TranslationUsageStore.record("https://book.test/1", TokenUsage(10, 5), now = 2L)

        assertEquals(1, TranslationUsageStore.books())
        assertEquals(30L, TranslationUsageStore.forBook(key)?.total)
        assertEquals(30L, TranslationUsageStore.forBook("https://book.test/1")?.total)
    }

    @Test
    fun `rows survive a reload from disk`() {
        TranslationUsageStore.initialize(file)
        TranslationUsageStore.record("book-a", TokenUsage(100, 40), now = 1L)

        // Simulate process restart: same file, empty memory.
        TranslationUsageStore.resetForTests()
        TranslationUsageStore.initialize(file)

        assertEquals(BookTokenUsage(100, 40, requests = 1, updatedAt = 1L), TranslationUsageStore.forBook("book-a"))
    }

    @Test
    fun `the oldest book goes when the meter hits its cap`() {
        TranslationUsageStore.initialize(file)

        TranslationUsageStore.record("book-0", TokenUsage(1, 0), now = 0L)
        for (index in 1..200) {
            TranslationUsageStore.record("book-$index", TokenUsage(1, 0), now = index.toLong())
        }

        assertEquals(200, TranslationUsageStore.books())
        assertNull(TranslationUsageStore.forBook("book-0"))
        assertEquals(1L, TranslationUsageStore.forBook("book-200")?.total ?: 0L)
    }

    @Test
    fun `clear drops the file`() {
        TranslationUsageStore.initialize(file)
        TranslationUsageStore.record("book-a", TokenUsage(10, 10), now = 1L)
        TranslationUsageStore.clear()

        assertEquals(0, TranslationUsageStore.books())
        TranslationUsageStore.resetForTests()
        TranslationUsageStore.initialize(file)
        assertEquals(0, TranslationUsageStore.books())
    }
}
