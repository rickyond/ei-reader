package dev.eireader.data.library

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest

class LatestChapterTranslationTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `latest COMPLETE row wins regardless of source and prompt hash`() = runTest {
        val file = File(tempDir(), "latest.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/book"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/book/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L),
                listOf(latestBlock(0, "old")),
            )
            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "new", promptHash = "p2", updatedAt = 2L),
                listOf(latestBlock(0, "new")),
            )
            repository.saveChapterTranslationFailure(
                latestTranslation(chapterId, sourceHash = "newest", promptHash = "p3", updatedAt = 3L)
                    .copy(status = "FAILED"),
            )

            val row = repository.latestCompleteChapterTranslation(
                chapterId = chapterId,
                source = "",
                target = "ru",
                provider = "GEMINI",
            )

            assertNotNull(row)
            assertEquals("p2", row.promptHash)
            assertEquals("COMPLETE", row.status)
            assertEquals(
                listOf("new"),
                repository.translationBlocks(row.translationId).map { it.translatedText },
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `a blockless COMPLETE row does not hide the legacy latest completed row`() = runTest {
        val file = File(tempDir(), "legacy-blockless.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/legacy-blockless"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/legacy-blockless/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L),
                listOf(latestBlock(0, "valid")),
            )
            repository.saveChapterTranslation(
                latestTranslation(chapterId, sourceHash = "newer", promptHash = "p2", updatedAt = 2L),
            )

            val row = repository.latestCompleteChapterTranslation(
                chapterId = chapterId,
                source = "",
                target = "ru",
                provider = "GEMINI",
            )

            assertNotNull(row)
            assertEquals("p1", row.promptHash)
            assertEquals("valid", repository.translationBlocks(row.translationId).single().translatedText)
        } finally {
            db.close()
        }
    }

    @Test
    fun `a forced failure replaces the same-config row and drops its blocks`() = runTest {
        val file = File(tempDir(), "forced-failure.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/forced"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/forced/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L),
                listOf(latestBlock(0, "old")),
            )
            repository.saveChapterTranslationFailure(
                latestTranslation(chapterId, sourceHash = "new", promptHash = "p1", updatedAt = 2L)
                    .copy(status = "FAILED", model = null),
            )

            val sameConfig = repository.latestChapterTranslation(
                chapterId = chapterId,
                source = "",
                target = "ru",
                provider = "GEMINI",
                promptHash = "p1",
                pipelineVersion = "v",
            )
            assertEquals("FAILED", sameConfig?.status)
            assertEquals(emptyList(), repository.translationBlocks(sameConfig!!.translationId))
            assertEquals(
                null,
                repository.latestCompleteChapterTranslation(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    provider = "GEMINI",
                ),
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `any provider lookup returns only complete rows of the same revision and prompt`() = runTest {
        val file = File(tempDir(), "any-provider.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/any-provider"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/any-provider/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "content", promptHash = "p1", updatedAt = 1L)
                    .copy(provider = "OPENAI"),
                listOf(latestBlock(0, "openai")),
            )
            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "content", promptHash = "p2", updatedAt = 2L)
                    .copy(provider = "GEMINI"),
                listOf(latestBlock(0, "other-prompt")),
            )
            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "other", promptHash = "p1", updatedAt = 3L)
                    .copy(provider = "GEMINI"),
                listOf(latestBlock(0, "other-content")),
            )
            repository.saveChapterTranslationFailure(
                latestTranslation(chapterId, sourceHash = "content", promptHash = "p1", updatedAt = 4L)
                    .copy(provider = "ANTHROPIC", status = "FAILED"),
            )
            // A newer COMPLETE row without blocks must not hide the valid row.
            repository.saveChapterTranslation(
                latestTranslation(chapterId, sourceHash = "content", promptHash = "p1", updatedAt = 5L)
                    .copy(provider = "DEEPL"),
            )

            val row = repository.chapterTranslationAnyProvider(
                chapterId = chapterId,
                source = "",
                target = "ru",
                promptHash = "p1",
                sourceHash = "content",
                pipelineVersion = "v",
            )

            assertNotNull(row)
            assertEquals("OPENAI", row.provider)
            assertEquals(
                "openai",
                repository.translationBlocks(row.translationId).single().translatedText,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `same-config any provider lookup ignores source revision but not the prompt`() = runTest {
        val file = File(tempDir(), "any-provider-any-source.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/any-source"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/any-source/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L)
                    .copy(provider = "OPENAI"),
                listOf(latestBlock(0, "old-revision")),
            )
            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p2", updatedAt = 2L)
                    .copy(provider = "GEMINI"),
                listOf(latestBlock(0, "other-prompt")),
            )
            repository.saveChapterTranslation(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 3L)
                    .copy(provider = "DEEPL"),
            )

            val samePrompt = repository.chapterTranslationAnyProviderAnySource(
                chapterId = chapterId,
                source = "",
                target = "ru",
                promptHash = "p1",
                pipelineVersion = "v",
            )
            val otherPrompt = repository.chapterTranslationAnyProviderAnySource(
                chapterId = chapterId,
                source = "",
                target = "ru",
                promptHash = "p2",
                pipelineVersion = "v",
            )

            assertNotNull(samePrompt)
            assertEquals("OPENAI", samePrompt.provider)
            assertEquals(
                "old-revision",
                repository.translationBlocks(samePrompt.translationId).single().translatedText,
            )
            assertNotNull(otherPrompt)
            assertEquals("GEMINI", otherPrompt.provider)
        } finally {
            db.close()
        }
    }

    @Test
    fun `latest COMPLETE any provider ignores provider and skips failed rows`() = runTest {
        val file = File(tempDir(), "latest-any-provider.db")
        val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
        try {
            val repository = LibraryRepository(db.libraryDao())
            val bookId = repository.saveBook(latestBook("https://latest.test/latest-any"))
            val chapterId = repository.replaceChapters(
                bookId,
                listOf(ChapterSeed(1, "https://latest.test/latest-any/1", "One")),
                at = 1L,
            ).single().chapterId

            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L),
                listOf(latestBlock(0, "gemini")),
            )
            repository.saveChapterTranslationWithBlocks(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 2L)
                    .copy(provider = "OPENAI"),
                listOf(latestBlock(0, "openai")),
            )
            repository.saveChapterTranslationFailure(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 3L)
                    .copy(provider = "ANTHROPIC", status = "FAILED"),
            )
            // A newer COMPLETE row without blocks is not a valid hit.
            repository.saveChapterTranslation(
                latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 4L)
                    .copy(provider = "DEEPL"),
            )

            val row = repository.latestCompleteChapterTranslationAnyProvider(
                chapterId = chapterId,
                source = "",
                target = "ru",
                promptHash = "p1",
                sourceHash = "old",
                pipelineVersion = "v",
            )

            assertNotNull(row)
            assertEquals("OPENAI", row.provider)
            assertEquals(
                "openai",
                repository.translationBlocks(row.translationId).single().translatedText,
            )
            assertEquals(
                null,
                repository.latestCompleteChapterTranslationAnyProvider(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    promptHash = "p1",
                    sourceHash = "other-revision",
                    pipelineVersion = "v",
                ),
            )
            assertEquals(
                null,
                repository.latestCompleteChapterTranslationAnyProvider(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    promptHash = "p2",
                    sourceHash = "old",
                    pipelineVersion = "v",
                ),
            )
            assertEquals(
                null,
                repository.latestCompleteChapterTranslationAnyProvider(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    promptHash = "p1",
                    sourceHash = "old",
                    pipelineVersion = "v2",
                ),
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `latest any provider with an unknown source revision matches prompt and pipeline`() =
        runTest {
            val file = File(tempDir(), "latest-any-provider-null-source.db")
            val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
            try {
                val repository = LibraryRepository(db.libraryDao())
                val bookId = repository.saveBook(latestBook("https://latest.test/latest-any-null"))
                val chapterId = repository.replaceChapters(
                    bookId,
                    listOf(ChapterSeed(1, "https://latest.test/latest-any-null/1", "One")),
                    at = 1L,
                ).single().chapterId

                repository.saveChapterTranslationWithBlocks(
                    latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L)
                        .copy(provider = "OPENAI"),
                    listOf(latestBlock(0, "valid")),
                )
                // A newer COMPLETE row without blocks is skipped even when the
                // source revision is unknown (translation-only reader path).
                repository.saveChapterTranslation(
                    latestTranslation(chapterId, sourceHash = "newer", promptHash = "p1", updatedAt = 2L)
                        .copy(provider = "GEMINI"),
                )

                val row = repository.latestCompleteChapterTranslationAnyProvider(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    promptHash = "p1",
                    sourceHash = null,
                    pipelineVersion = "v",
                )

                assertNotNull(row)
                assertEquals("OPENAI", row.provider)
                assertEquals(
                    "valid",
                    repository.translationBlocks(row.translationId).single().translatedText,
                )
                assertEquals(
                    null,
                    repository.latestCompleteChapterTranslationAnyProvider(
                        chapterId = chapterId,
                        source = "",
                        target = "ru",
                        promptHash = "p2",
                        sourceHash = null,
                        pipelineVersion = "v",
                    ),
                )
                assertEquals(
                    null,
                    repository.latestCompleteChapterTranslationAnyProvider(
                        chapterId = chapterId,
                        source = "",
                        target = "ru",
                        promptHash = "p1",
                        sourceHash = null,
                        pipelineVersion = "v2",
                    ),
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun `provider latest lookup requires blocks and prompt, source and pipeline identity`() =
        runTest {
            val file = File(tempDir(), "provider-latest.db")
            val db = buildLibraryDatabase(libraryDatabaseBuilder(file))
            try {
                val repository = LibraryRepository(db.libraryDao())
                val bookId = repository.saveBook(latestBook("https://latest.test/provider"))
                val chapterId = repository.replaceChapters(
                    bookId,
                    listOf(ChapterSeed(1, "https://latest.test/provider/1", "One")),
                    at = 1L,
                ).single().chapterId

                repository.saveChapterTranslationWithBlocks(
                    latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 1L),
                    listOf(latestBlock(0, "gemini-valid")),
                )
                repository.saveChapterTranslation(
                    latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 2L),
                )
                repository.saveChapterTranslationWithBlocks(
                    latestTranslation(chapterId, sourceHash = "old", promptHash = "p1", updatedAt = 3L)
                        .copy(provider = "OPENAI"),
                    listOf(latestBlock(0, "openai")),
                )

                val row = repository.latestCompleteChapterTranslationForProvider(
                    chapterId = chapterId,
                    source = "",
                    target = "ru",
                    provider = "GEMINI",
                    promptHash = "p1",
                    sourceHash = "old",
                    pipelineVersion = "v",
                )

                assertNotNull(row)
                assertEquals("GEMINI", row.provider)
                assertEquals(
                    "gemini-valid",
                    repository.translationBlocks(row.translationId).single().translatedText,
                )
                assertEquals(
                    null,
                    repository.latestCompleteChapterTranslationForProvider(
                        chapterId = chapterId,
                        source = "",
                        target = "ru",
                        provider = "GEMINI",
                        promptHash = "p1",
                        sourceHash = "other",
                        pipelineVersion = "v",
                    ),
                )
                assertEquals(
                    null,
                    repository.latestCompleteChapterTranslationForProvider(
                        chapterId = chapterId,
                        source = "",
                        target = "ru",
                        provider = "GEMINI",
                        promptHash = "p2",
                        sourceHash = "old",
                        pipelineVersion = "v",
                    ),
                )
                assertEquals(
                    null,
                    repository.latestCompleteChapterTranslationForProvider(
                        chapterId = chapterId,
                        source = "",
                        target = "ru",
                        provider = "GEMINI",
                        promptHash = "p1",
                        sourceHash = "old",
                        pipelineVersion = "v2",
                    ),
                )
            } finally {
                db.close()
            }
        }

    private fun tempDir(): File =
        Files.createTempDirectory("eireader-latest-translation").toFile().also { tempDirs += it }
}

private fun latestBook(url: String) = BookEntity(
    installId = "latest",
    url = url,
    title = "Title",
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

private fun latestTranslation(
    chapterId: Long,
    sourceHash: String,
    promptHash: String,
    updatedAt: Long,
) = ChapterTranslationEntity(
    chapterId = chapterId,
    source = "",
    target = "ru",
    provider = "GEMINI",
    model = "m",
    promptHash = promptHash,
    sourceHash = sourceHash,
    pipelineVersion = "v",
    status = "COMPLETE",
    updatedAt = updatedAt,
)

private fun latestBlock(index: Int, text: String) = TranslationBlockEntity(
    translationId = 0,
    blockIndex = index,
    sourceTextHash = "h-$index",
    translatedText = text,
)
