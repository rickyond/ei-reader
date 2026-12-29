package dev.eireader.data.library

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Cache stats/clear must only see chapters still in the library, ignore
 * non-COMPLETE rows in the chapter count, and drop blocks with their rows.
 */
class TranslationCacheStatsTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `stats count complete rows and blocks then clear empties cache`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "stats.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val book = repository.saveBook(cacheBook("https://cache.test/a", "Alpha"))
            val chapters = repository.replaceChapters(
                book,
                listOf(
                    ChapterSeed(1, "https://cache.test/a/1", "One"),
                    ChapterSeed(2, "https://cache.test/a/2", "Two"),
                    ChapterSeed(3, "https://cache.test/a/3", "Three"),
                    ChapterSeed(4, "https://cache.test/a/4", "Four"),
                    ChapterSeed(5, "https://cache.test/a/5", "Five"),
                ),
                at = 1L,
            )
            repository.saveChapterTranslationWithBlocks(
                cacheTranslation(chapters[0].chapterId, "COMPLETE"),
                listOf(cacheBlock(0, "dragon one"), cacheBlock(1, "dragon two")),
            )
            repository.saveChapterTranslationWithBlocks(
                cacheTranslation(chapters[1].chapterId, "COMPLETE"),
                listOf(cacheBlock(0, "dragon three")),
            )
            repository.saveChapterTranslationFailure(
                cacheTranslation(chapters[2].chapterId, "FAILED"),
            )
            val removedId = repository.saveChapterTranslationWithBlocks(
                cacheTranslation(chapters[3].chapterId, "COMPLETE"),
                listOf(cacheBlock(0, "dragon removed")),
            )
            repository.markChapterRemoved(chapters[3].chapterId, 2L)
            val pendingId = repository.saveChapterTranslation(
                cacheTranslation(chapters[4].chapterId, "PENDING"),
            )
            repository.saveTranslationBlock(cacheBlock(0, "queue only").copy(translationId = pendingId))

            // Only COMPLETE rows/blocks on non-removed chapters count.
            assertEquals(
                TranslationCacheStats(chapters = 2, blocks = 3),
                repository.translationCacheStats(),
            )

            // Only the two non-removed COMPLETE rows are cleared.
            assertEquals(2, repository.clearTranslationCache())

            assertEquals(TranslationCacheStats(chapters = 0, blocks = 0), repository.translationCacheStats())
            assertTrue(repository.searchTranslationBlocks("dragon").isEmpty())
            assertEquals(
                listOf("queue only"),
                repository.searchTranslationBlocks("queue").map { it.translatedText },
            )
            // PENDING/FAILED queue rows survive clear.
            assertNotNull(cacheTranslationRow(repository, chapters[2].chapterId))
            assertNotNull(cacheTranslationRow(repository, chapters[4].chapterId))
            assertEquals(1, db.libraryDao().translationBlocks(pendingId).size)
            // Soft-removed chapter cache stays untouched, including its blocks.
            assertNotNull(cacheTranslationRow(repository, chapters[3].chapterId))
            assertEquals(1, db.libraryDao().translationBlocks(removedId).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `stats count one chapter with several complete rows once`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "stats-distinct.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val book = repository.saveBook(cacheBook("https://cache.test/b", "Beta"))
            val chapters = repository.replaceChapters(
                book,
                listOf(ChapterSeed(1, "https://cache.test/b/1", "One")),
                at = 1L,
            )
            repository.saveChapterTranslationWithBlocks(
                cacheTranslation(chapters.single().chapterId, "COMPLETE"),
                listOf(cacheBlock(0, "dragon one"), cacheBlock(1, "dragon two")),
            )
            repository.saveChapterTranslationWithBlocks(
                cacheTranslation(chapters.single().chapterId, "COMPLETE").copy(
                    provider = "OPENAI",
                    target = "jv",
                ),
                listOf(cacheBlock(0, "dragon three")),
            )

            assertEquals(
                TranslationCacheStats(chapters = 1, blocks = 3),
                repository.translationCacheStats(),
            )
            assertEquals(2, repository.clearTranslationCache())
            assertEquals(
                TranslationCacheStats(chapters = 0, blocks = 0),
                repository.translationCacheStats(),
            )
        } finally {
            db.close()
        }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("eireader-translation-cache").toFile().also { tempDirs += it }
}

private fun cacheBook(url: String, title: String) = BookEntity(
    installId = "cache",
    url = url,
    title = title,
    author = "Author",
    coverUrl = null,
    contentType = "Novel",
    rating = 0.0,
    shelfId = "reading",
    totalChapters = 1,
    inLibrary = true,
    addedAt = 1L,
    updatedAt = 1L,
    lastReadAt = null,
    lastChapterId = null,
    lastChapterIndex = null,
    chapterListHash = null,
    lastUpdateAt = null,
    genresJson = "[]",
)

private fun cacheTranslation(chapterId: Long, status: String) = ChapterTranslationEntity(
    chapterId = chapterId,
    source = "en",
    target = "id",
    provider = "GEMINI",
    model = "m",
    promptHash = "p",
    sourceHash = "h",
    pipelineVersion = "v",
    status = status,
    updatedAt = 1L,
)

private suspend fun cacheTranslationRow(
    repository: LibraryRepository,
    chapterId: Long,
) = repository.chapterTranslation(
    chapterId = chapterId,
    source = "en",
    target = "id",
    provider = "GEMINI",
    promptHash = "p",
    sourceHash = "h",
    pipelineVersion = "v",
)

private fun cacheBlock(index: Int, text: String) = TranslationBlockEntity(
    translationId = 0,
    blockIndex = index,
    sourceTextHash = "h-$index",
    translatedText = text,
)
