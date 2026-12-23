package dev.eireader.app.features.translation.data

import dev.eireader.app.features.translation.domain.ChapterTranslationResult
import dev.eireader.app.features.translation.domain.TranslationRequest
import dev.eireader.data.library.ChapterTranslationEntity
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.libraryBookKey
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationRevision
import dev.eireader.translator.TranslationUnit
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomTranslationCacheTest {

    @Test
    fun `the route key resolves the book when two installs share the url`() = runTest {
        val dao = twoInstalls()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(request(bookUrl = libraryBookKey(INSTALL_A, SHARED_URL)), result())

        assertEquals(1, dao.rows.size)
        assertEquals(1L, dao.rows.single().chapterId)
    }

    @Test
    fun `an ambiguous raw url saves nothing`() = runTest {
        val dao = twoInstalls()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(request(bookUrl = SHARED_URL), result())

        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `the saved row keeps the provider of the request`() = runTest {
        val dao = twoInstalls()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(
            request(bookUrl = libraryBookKey(INSTALL_A, SHARED_URL)),
            result(provider = ProviderId.OPENAI_COMPATIBLE),
        )

        assertEquals(ProviderId.GEMINI.name, dao.rows.single().provider)
    }

    @Test
    fun `load same config ignores the source revision but not the prompt`() = runTest {
        val dao = twoInstalls()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))
        val request = request(bookUrl = libraryBookKey(INSTALL_A, SHARED_URL))
        cache.save(request, result())

        // The same prompt and another revision still match.
        val otherRevision = request.copy(revision = request.revision.copy(sourceHash = "other"))
        assertEquals(mapOf(1 to "stored"), cache.loadSameConfig(otherRevision))

        // Another prompt is a different translation.
        val otherPrompt = request.copy(prompt = prompt().copy(text = "Another prompt"))
        assertNull(cache.loadSameConfig(otherPrompt))
    }

    @Test
    fun `a synthetic chapter url saves by index when the stored url differs`() = runTest {
        val dao = FakeLibraryDao(
            books = listOf(
                translationTestBook(bookId = 1, url = LOCAL_URL).copy(installId = LOCAL_INSTALL),
            ),
            chapters = listOf(
                translationTestChapter(7L, 2, bookId = 1).copy(url = "$LOCAL_URL#chapter=2"),
            ),
            rows = mutableListOf(),
            blocks = HashMap(),
        )
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(
            request(
                bookUrl = libraryBookKey(LOCAL_INSTALL, LOCAL_URL),
                chapterUrl = "ei-book:v1:00:#chapter=2",
            ),
            result(),
        )

        assertEquals(1, dao.rows.size)
        assertEquals(7L, dao.rows.single().chapterId)
    }

    @Test
    fun `an unknown chapter index saves nothing`() = runTest {
        val dao = FakeLibraryDao(
            books = listOf(
                translationTestBook(bookId = 1, url = LOCAL_URL).copy(installId = LOCAL_INSTALL),
            ),
            chapters = listOf(
                translationTestChapter(7L, 2, bookId = 1).copy(url = "$LOCAL_URL#chapter=2"),
            ),
            rows = mutableListOf(),
            blocks = HashMap(),
        )
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(
            request(
                bookUrl = libraryBookKey(LOCAL_INSTALL, LOCAL_URL),
                chapterUrl = "$LOCAL_URL#chapter=9",
            ),
            result(),
        )

        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `load reuses a complete translation made by another provider`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())

        val reused = cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI))

        assertEquals(mapOf(1 to "stored"), reused)
        assertEquals(1, dao.rows.size)
        assertEquals(ProviderId.GEMINI.name, dao.rows.single().provider)
    }

    @Test
    fun `an exact provider hit wins over a newer row from another provider`() = runTest {
        val dao = singleBookDao()
        var clock = 10L
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy), now = { clock })
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result(text = "gemini"))
        clock = 20L
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI), result(text = "openai"))

        assertEquals(
            mapOf(1 to "gemini"),
            cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI)),
        )
        assertEquals(
            mapOf(1 to "openai"),
            cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)),
        )
    }

    @Test
    fun `a failed row for the active provider still reuses another provider`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy), now = { 10L })
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())
        cache.markFailed(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI))

        assertTrue(
            dao.rows.any { it.provider == ProviderId.OPENAI.name && it.status == "FAILED" },
        )
        assertEquals(
            mapOf(1 to "stored"),
            cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)),
        )
    }

    @Test
    fun `another provider is not reused when prompt content target or source differs`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())
        val other = request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)

        assertNull(cache.load(other.copy(prompt = prompt().copy(text = "Another prompt"))))
        assertNull(
            cache.load(other.copy(revision = other.revision.copy(sourceHash = "other-content"))),
        )
        assertNull(
            cache.load(other.copy(revision = other.revision.copy(pipelineVersion = "reader-2"))),
        )
        assertNull(cache.load(other.copy(target = LanguageCode.parse("de"))))
        assertNull(cache.load(other.copy(source = LanguageCode.parse("ja"))))
    }

    @Test
    fun `a complete row without blocks does not hide another provider`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy), now = { 20L })
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI), result(text = "openai"))
        val request = request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI)
        dao.rows += ChapterTranslationEntity(
            chapterId = 1L,
            source = request.source!!.value,
            target = request.target.value,
            provider = ProviderId.GEMINI.name,
            model = null,
            promptHash = ChapterTranslationPlanner.promptHash(request.prompt),
            sourceHash = request.revision.sourceHash,
            pipelineVersion = request.revision.pipelineVersion,
            status = "COMPLETE",
            updatedAt = 99L,
        )

        assertEquals(mapOf(1 to "openai"), cache.load(request))
        assertEquals(mapOf(1 to "openai"), cache.loadLatest(request))
        assertEquals(mapOf(1 to "openai"), cache.loadSameConfig(request))
    }

    @Test
    fun `a newer blockless row does not hide an older valid provider row`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy), now = { 10L })
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI), result(text = "openai"))
        val base = request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI)
        dao.rows += ChapterTranslationEntity(
            chapterId = 1L,
            source = base.source!!.value,
            target = base.target.value,
            provider = ProviderId.GEMINI.name,
            model = null,
            promptHash = ChapterTranslationPlanner.promptHash(base.prompt),
            sourceHash = base.revision.sourceHash,
            pipelineVersion = base.revision.pipelineVersion,
            status = "COMPLETE",
            updatedAt = 99L,
        )

        assertEquals(
            mapOf(1 to "openai"),
            cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.ANTHROPIC)),
        )
    }

    @Test
    fun `latest cross-provider reuse still requires the same prompt source and pipeline`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())
        val other = request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)

        assertNull(cache.loadLatest(other.copy(prompt = prompt().copy(text = "Another prompt"))))
        assertNull(
            cache.loadLatest(other.copy(revision = other.revision.copy(sourceHash = "other-content"))),
        )
        assertNull(
            cache.loadLatest(other.copy(revision = other.revision.copy(pipelineVersion = "reader-2"))),
        )
        assertNull(
            cache.loadSameConfig(
                other.copy(revision = other.revision.copy(pipelineVersion = "reader-2")),
            ),
        )
    }

    @Test
    fun `latest cache rejects the active provider row with another prompt or content`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy), now = { 10L })
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())
        val same = request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI)

        assertNull(cache.loadLatest(same.copy(prompt = prompt().copy(text = "Another prompt"))))
        assertNull(
            cache.loadLatest(same.copy(revision = same.revision.copy(sourceHash = "other-content"))),
        )
        assertNull(
            cache.loadLatest(same.copy(revision = same.revision.copy(pipelineVersion = "reader-2"))),
        )
        assertEquals(mapOf(1 to "stored"), cache.loadLatest(same))
    }

    @Test
    fun `latest caches fall back to another provider`() = runTest {
        val dao = singleBookDao()
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))
        cache.save(request(bookUrl = BOOK_URL, provider = ProviderId.GEMINI), result())
        val other = request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)

        assertEquals(mapOf(1 to "stored"), cache.loadLatest(other))
        assertEquals(
            mapOf(1 to "stored"),
            cache.loadSameConfig(
                other.copy(revision = other.revision.copy(sourceHash = "other-content")),
            ),
        )
        assertNull(
            cache.loadSameConfig(
                other.copy(prompt = prompt().copy(text = "Another prompt")),
            ),
        )
    }

    @Test
    fun `a complete row without blocks is a miss even across providers`() = runTest {
        val dao = singleBookDao()
        dao.rows += ChapterTranslationEntity(
            chapterId = 1L,
            source = "en",
            target = "ru",
            provider = ProviderId.GEMINI.name,
            model = null,
            promptHash = ChapterTranslationPlanner.promptHash(prompt()),
            sourceHash = "hash",
            pipelineVersion = "reader-1",
            status = "COMPLETE",
            updatedAt = 1L,
        )
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        assertNull(cache.load(request(bookUrl = BOOK_URL, provider = ProviderId.OPENAI)))
    }

    @Test
    fun `an exact chapter url wins over the index inside it`() = runTest {
        // Fixture on purpose: the row matched by url has another order than the
        // fragment says, so only the url-first order can return chapter 5.
        val dao = FakeLibraryDao(
            books = listOf(
                translationTestBook(bookId = 1, url = LOCAL_URL).copy(installId = LOCAL_INSTALL),
            ),
            chapters = listOf(
                translationTestChapter(5L, 7, bookId = 1).copy(url = "$LOCAL_URL#chapter=1"),
                translationTestChapter(9L, 1, bookId = 1).copy(url = "$LOCAL_URL#chapter=99"),
            ),
            rows = mutableListOf(),
            blocks = HashMap(),
        )
        val cache = RoomTranslationCache(LibraryRepository(dao.proxy))

        cache.save(
            request(
                bookUrl = libraryBookKey(LOCAL_INSTALL, LOCAL_URL),
                chapterUrl = "$LOCAL_URL#chapter=1",
            ),
            result(),
        )

        assertEquals(5L, dao.rows.single().chapterId)
    }

    private fun singleBookDao(): FakeLibraryDao = FakeLibraryDao(
        books = listOf(translationTestBook(bookId = 1, url = BOOK_URL)),
        chapters = listOf(translationTestChapter(1L, 1, bookId = 1)),
        rows = mutableListOf(),
        blocks = HashMap(),
    )

    private fun twoInstalls(): FakeLibraryDao = FakeLibraryDao(
        books = listOf(
            translationTestBook(bookId = 1, url = SHARED_URL).copy(installId = INSTALL_A),
            translationTestBook(bookId = 2, url = SHARED_URL).copy(installId = INSTALL_B),
        ),
        chapters = listOf(translationTestChapter(1L, 1, bookId = 1)),
        rows = mutableListOf<ChapterTranslationEntity>(),
        blocks = HashMap(),
    )

    private fun request(
        bookUrl: String,
        provider: ProviderId = ProviderId.GEMINI,
        chapterUrl: String = "https://example.test/book/1/1",
    ) = TranslationRequest(
        bookId = 1L,
        bookUrl = bookUrl,
        chapterUrl = chapterUrl,
        units = listOf(TranslationUnit(id = "1", text = "Hello")),
        source = LanguageCode.parse("en"),
        target = LanguageCode.parse("ru"),
        provider = provider,
        prompt = prompt(),
        revision = TranslationRevision(sourceHash = "hash", pipelineVersion = "reader-1"),
    )

    private fun result(
        provider: ProviderId = ProviderId.GEMINI,
        text: String = "stored",
    ) = ChapterTranslationResult(
        translations = mapOf(1 to text),
        provider = provider,
        model = null,
    )

    private companion object {
        const val BOOK_URL = "https://example.test/book/1"
        const val SHARED_URL = "https://example.test/book/shared"
        const val INSTALL_A = "install-a"
        const val INSTALL_B = "install-b"
        const val LOCAL_URL = "local://book-1"
        const val LOCAL_INSTALL = "local-books"
    }
}
