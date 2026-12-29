package dev.eireader.data.library

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Search across stored translated chapters. The join is what makes the result
 * useful (book + chapter to jump to), and the LIKE pattern must treat the
 * user's `%`/`_` as text instead of wildcards.
 */
class TranslationSearchTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `finds blocks across books and joins the owning chapter`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "search.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val firstBook = repository.saveBook(searchBook("https://search.test/a", "Alpha"))
            val firstChapter = repository.replaceChapters(
                firstBook,
                listOf(
                    ChapterSeed(1, "https://search.test/a/1", "One"),
                    ChapterSeed(2, "https://search.test/a/2", "Two"),
                ),
                at = 1L,
            )
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(firstChapter[1].chapterId),
                listOf(searchBlock(0, "The dragon awakens.")),
            )
            val secondBook = repository.saveBook(searchBook("https://search.test/b", "Beta"))
            val secondChapter = repository.replaceChapters(
                secondBook,
                listOf(ChapterSeed(3, "https://search.test/b/3", "Three")),
                at = 1L,
            ).single()
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(secondChapter.chapterId),
                listOf(searchBlock(0, "No match here."), searchBlock(1, "A dragon sleeps.")),
            )

            val hits = repository.searchTranslationBlocks("dragon")

            assertEquals(listOf("Alpha", "Beta"), hits.map { it.bookTitle })
            assertEquals(listOf(2, 3), hits.map { it.chapterIndex })
            assertEquals("Two", hits[0].chapterTitle)
            assertEquals("https://search.test/b", hits[1].bookUrl)
            assertEquals(secondChapter.chapterId, hits[1].chapterId)
        } finally {
            db.close()
        }
    }

    @Test
    fun `wildcards in the query are literal text`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "literal.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(searchBook("https://search.test/w", "W"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://search.test/w/1", "One")),
                at = 1L,
            ).single().chapterId
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(chapterId),
                listOf(
                    searchBlock(0, "Gain 100% experience."),
                    searchBlock(1, "Gain 1000 experience."),
                    searchBlock(2, "Use snake_case names."),
                ),
            )

            assertEquals(
                listOf("Gain 100% experience."),
                repository.searchTranslationBlocks("100%").map { it.translatedText },
            )
            assertEquals(
                listOf("Use snake_case names."),
                repository.searchTranslationBlocks("e_c").map { it.translatedText },
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `same block cached for two providers is one hit and the limit holds`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "dedupe.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(searchBook("https://search.test/d", "D"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://search.test/d/1", "One")),
                at = 1L,
            ).single().chapterId
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(chapterId),
                listOf(searchBlock(0, "shared line"), searchBlock(1, "shared line")),
            )
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(chapterId).copy(provider = "OPENAI"),
                listOf(searchBlock(0, "shared line")),
            )

            assertEquals(1, repository.searchTranslationBlocks("shared line").size)
            assertEquals(1, repository.searchTranslationBlocks("shared line", limit = 1).size)
            assertTrue(repository.searchTranslationBlocks("  ").isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `search matches plain text across markup tags and entities`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "markup.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(searchBook("https://search.test/m", "M"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://search.test/m/1", "One")),
                at = 1L,
            ).single().chapterId
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(chapterId),
                listOf(
                    searchBlock(0, "<b>Halo</b> dunia"),
                    searchBlock(1, "a &lt; b &amp; c"),
                    searchBlock(2, "x <B>Y</B> z"),
                ),
            )

            assertEquals(
                listOf("<b>Halo</b> dunia"),
                repository.searchTranslationBlocks("Halo dunia").map { it.translatedText },
            )
            assertEquals(
                listOf("a &lt; b &amp; c"),
                repository.searchTranslationBlocks("a < b & c").map { it.translatedText },
            )
            assertEquals(
                listOf("x <B>Y</B> z"),
                repository.searchTranslationBlocks("x Y z").map { it.translatedText },
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `search matches decoded quotes and whitespace runs like the snippet`() = runTest {
        val db = buildLibraryDatabase(libraryDatabaseBuilder(File(tempDir(), "normalized.db")))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(searchBook("https://search.test/n", "N"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://search.test/n/1", "One")),
                at = 1L,
            ).single().chapterId
            repository.saveChapterTranslationWithBlocks(
                searchTranslation(chapterId),
                listOf(
                    searchBlock(0, "He said &quot;hello&quot; softly."),
                    searchBlock(1, "first\n\nsecond  third"),
                    searchBlock(2, "It&apos;s <i>fine</i> now"),
                ),
            )

            assertEquals(
                listOf("He said &quot;hello&quot; softly."),
                repository.searchTranslationBlocks("\"hello\"").map { it.translatedText },
            )
            assertEquals(
                listOf("It&apos;s <i>fine</i> now"),
                repository.searchTranslationBlocks("it's fine").map { it.translatedText },
            )
            assertEquals(
                listOf("first\n\nsecond  third"),
                repository.searchTranslationBlocks("second third").map { it.translatedText },
            )
            assertEquals(
                listOf("first\n\nsecond  third"),
                repository.searchTranslationBlocks("  first\n\nsecond ").map { it.translatedText },
            )
            assertEquals(
                emptyList<String>(),
                repository.searchTranslationBlocks("100%").map { it.translatedText },
            )
        } finally {
            db.close()
        }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("eireader-translation-search").toFile().also { tempDirs += it }
}

private fun searchBook(url: String, title: String) = BookEntity(
    installId = "search",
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

private fun searchTranslation(chapterId: Long) = ChapterTranslationEntity(
    chapterId = chapterId,
    source = "",
    target = "ru",
    provider = "GEMINI",
    model = "m",
    promptHash = "p",
    sourceHash = "h",
    pipelineVersion = "v",
    status = "COMPLETE",
    updatedAt = 1L,
)

private fun searchBlock(index: Int, text: String) = TranslationBlockEntity(
    translationId = 0,
    blockIndex = index,
    sourceTextHash = "h-$index",
    translatedText = text,
)
