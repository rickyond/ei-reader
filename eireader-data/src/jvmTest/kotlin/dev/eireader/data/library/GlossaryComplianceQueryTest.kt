package dev.eireader.data.library

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * The glossary check compares stored COMPLETE rows against the current prompt.
 * Every prompt hash must survive the query (a chapter can have one row per
 * glossary edit) and failed or removed rows must not count.
 */
class GlossaryComplianceQueryTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `returns every COMPLETE identity and skips failed rows`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "glossary-check.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(glossaryBook("https://gc.test/book"))
            val chapters = repository.replaceChapters(
                bookId,
                listOf(
                    ChapterSeed(1, "https://gc.test/book/1", "One"),
                    ChapterSeed(2, "https://gc.test/book/2", "Two"),
                    ChapterSeed(3, "https://gc.test/book/3", "Three"),
                ),
                at = 1L,
            )
            repository.saveChapterTranslationWithBlocks(
                glossaryTranslation(chapters[0].chapterId, promptHash = "old"),
                listOf(glossaryBlock(0, "old translation")),
            )
            repository.saveChapterTranslationWithBlocks(
                glossaryTranslation(chapters[0].chapterId, promptHash = "new"),
                listOf(glossaryBlock(0, "new translation")),
            )
            repository.saveChapterTranslationFailure(
                glossaryTranslation(chapters[1].chapterId, promptHash = "new")
                    .copy(status = "FAILED"),
            )
            repository.saveChapterTranslationWithBlocks(
                glossaryTranslation(chapters[2].chapterId, promptHash = "new"),
                listOf(glossaryBlock(0, "third")),
            )

            val rows = repository.chapterTranslationIdentityRows("https://gc.test/book")

            assertEquals(listOf(1, 1, 3), rows.map { it.chapterIndex })
            assertEquals(
                setOf("old", "new"),
                rows.filter { it.chapterIndex == 1 }.mapTo(HashSet()) { it.promptHash },
            )
            assertEquals("One", rows.first().chapterTitle)
            // The glossary clock compares against this timestamp.
            assertEquals(1L, rows.first().updatedAt)
            assertTrue(rows.none { it.chapterIndex == 2 })
            // Routes carry the opaque library key; the repository decodes it.
            assertEquals(
                rows.size,
                repository.chapterTranslationIdentityRows(
                    libraryBookKey("glossary", "https://gc.test/book"),
                ).size,
            )
        } finally {
            db.close()
        }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("eireader-glossary-check").toFile().also { tempDirs += it }
}

private fun glossaryBook(url: String) = BookEntity(
    installId = "glossary",
    url = url,
    title = "Glossary book",
    author = "Author",
    coverUrl = null,
    contentType = "Novel",
    rating = 0.0,
    shelfId = "reading",
    totalChapters = 3,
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

private fun glossaryTranslation(chapterId: Long, promptHash: String) = ChapterTranslationEntity(
    chapterId = chapterId,
    source = "en",
    target = "id",
    provider = "GEMINI",
    model = "m",
    promptHash = promptHash,
    sourceHash = "h",
    pipelineVersion = "reader-3-terms",
    status = "COMPLETE",
    updatedAt = 1L,
)

private fun glossaryBlock(index: Int, text: String) = TranslationBlockEntity(
    translationId = 0,
    blockIndex = index,
    sourceTextHash = "h-$index",
    translatedText = text,
)
