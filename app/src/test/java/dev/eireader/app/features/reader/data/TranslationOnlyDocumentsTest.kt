package dev.eireader.app.features.reader.data

import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineStyleSpan
import dev.eireader.app.features.reader.document.SentenceSplitter
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.ChapterEntity
import dev.eireader.data.library.ChapterTranslationEntity
import dev.eireader.data.library.TranslationBlockEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationOnlyDocumentsTest {

    @Test
    fun `cached blocks become paragraph blocks in index order without an original`() {
        val document = translationOnlyDocument(
            bookUrl = "book",
            chapterIndex = 3,
            chapterUrl = "book#chapter=3",
            title = "Глава 3",
            blocks = listOf(block(2, "Third"), block(0, "First"), block(1, " ")),
        )

        requireNotNull(document)
        assertTrue(document.translationOnly)
        assertEquals(listOf(0, 2), document.blocks.map { it.id.index })
        assertEquals(listOf("First", "Third"), document.blocks.map { it.original })
        assertTrue(document.blocks.all { it.kind == BlockKind.Paragraph })
        assertTrue(document.blocks.all { it.sentences.isNotEmpty() })
    }

    @Test
    fun `blank-only cached blocks produce no document`() {
        assertNull(
            translationOnlyDocument(
                bookUrl = "book",
                chapterIndex = 1,
                chapterUrl = "book#chapter=1",
                title = "One",
                blocks = listOf(block(0, " "), block(1, "")),
            ),
        )
    }

    @Test
    fun `cached translated markup becomes plain text with inline spans`() {
        val document = translationOnlyDocument(
            bookUrl = "book",
            chapterIndex = 1,
            chapterUrl = "book#chapter=1",
            title = "One",
            blocks = listOf(block(0, "<b>Bold</b> and <i>soft</i> <div>tag</div>")),
        )

        val readerBlock = requireNotNull(document).blocks.single()
        assertEquals("Bold and soft <div>tag</div>", readerBlock.original)
        assertEquals(
            listOf(
                InlineStyleSpan(0, 4, bold = true),
                InlineStyleSpan(9, 13, italic = true),
            ),
            readerBlock.inlineSpans,
        )
        assertEquals(SentenceSplitter.spans(readerBlock.original), readerBlock.sentences)

        val escaped = translationOnlyDocument(
            bookUrl = "book",
            chapterIndex = 1,
            chapterUrl = "book#chapter=1",
            title = "One",
            blocks = listOf(block(0, "a &lt; b")),
        )
        assertEquals("a < b", requireNotNull(escaped).blocks.single().original)
    }

    @Test
    fun `language codes keep the region and normalize case`() {
        assertEquals("en" to "ru-RU", normalizedPair("EN", "ru-RU"))
        assertEquals("en" to "ru", normalizedPair("en", "RU"))
    }

    @Test
    fun `markup-only cached blocks are skipped`() {
        val document = translationOnlyDocument(
            bookUrl = "book",
            chapterIndex = 1,
            chapterUrl = "book#chapter=1",
            title = "One",
            blocks = listOf(block(0, "<b></b>"), block(1, "<b>Real</b>")),
        )

        val readerBlock = requireNotNull(document).blocks.single()
        assertEquals(1, readerBlock.id.index)
        assertEquals("Real", readerBlock.original)
        assertNull(
            translationOnlyDocument(
                bookUrl = "book",
                chapterIndex = 1,
                chapterUrl = "book#chapter=1",
                title = "One",
                blocks = listOf(block(0, "<b></b>")),
            ),
        )
    }

    @Test
    fun `cached blocks apply translation rules only`() = runTest {
        withRules(rule(RegexRuleScope.Translation, "AD"), applyTo = RegexRuleScope.Translation) {
            val cleaned = cleanTranslationOnlyBlocks("book", listOf(block(0, "AD TITLE")))
            assertEquals(" TITLE", cleaned.single().translatedText)
        }
    }

    @Test
    fun `translation-only cleanup matches across tags without touching tags`() = runTest {
        withRules(rule(RegexRuleScope.Translation, "Halo dunia"), applyTo = RegexRuleScope.Translation) {
            val cleaned = cleanTranslationOnlyBlocks("book", listOf(block(0, "<b>Halo</b> dunia")))
            assertEquals("", cleaned.single().translatedText)
        }
        withRules(rule(RegexRuleScope.Translation, "<b>"), applyTo = RegexRuleScope.Translation) {
            val cleaned = cleanTranslationOnlyBlocks("book", listOf(block(0, "<b>Halo</b> dunia")))
            assertEquals("<b>Halo</b> dunia", cleaned.single().translatedText)
        }
    }

    @Test
    fun `load normalizes the query, cleans blocks, titles and revisions the document`() = runTest {
        withRules(rule(RegexRuleScope.Original, "TITLE"), applyTo = RegexRuleScope.Original) {
            AppSettings.setNovelRegexApplyTo("book", RegexRuleScope.Translation)
            AppSettings.novelRegexRules["book"] = listOf(rule(RegexRuleScope.Translation, "AD"))
            try {
            var seenSource: String? = null
            var seenTarget: String? = null
            val documents = TranslationOnlyDocuments(
                bookById = { testBook() },
                bookIdByUrl = { 1L },
                chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "TITLE title") },
                latest = { chapterId, source, target, provider, promptHash, sourceHash, pipeline ->
                    assertEquals(7L, chapterId)
                    assertEquals("p", promptHash)
                    assertEquals("s", sourceHash)
                    assertEquals("v", pipeline)
                    seenSource = source
                    seenTarget = target
                    ChapterTranslationEntity(
                        chapterId = chapterId,
                        source = source,
                        target = target,
                        provider = provider,
                        model = null,
                        promptHash = "p",
                        sourceHash = "s",
                        pipelineVersion = "v",
                        status = "COMPLETE",
                        updatedAt = 42L,
                    )
                },
                blocks = { listOf(block(0, "AD TITLE")) },
            )

            val document = documents.load("book", 1, "EN", "ru-RU", "GEMINI", "p", "s", "v")

            assertEquals("en", seenSource)
            assertEquals("ru-RU", seenTarget)
            assertEquals(" title", document?.title)
            assertEquals(" TITLE", document?.blocks?.single()?.original)
            assertEquals(42L, document?.revision)
            } finally {
                AppSettings.novelRegexRules.remove("book")
                AppSettings.novelRegexApplyTo.remove("book")
            }
        }
    }

    @Test
    fun `load falls back to a complete row from another provider`() = runTest {
        var askedProvider: String? = null
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, provider, _, _, _ ->
                askedProvider = provider
                null
            },
            latestAnyProvider = { chapterId, source, target, promptHash, sourceHash, pipeline ->
                assertEquals(7L, chapterId)
                assertEquals("en", source)
                assertEquals("ru", target)
                assertEquals("p", promptHash)
                assertEquals("s", sourceHash)
                assertEquals("v", pipeline)
                translationRow(provider = "OPENAI")
            },
            blocks = { id ->
                if (id == 1L) listOf(block(0, "dari-provider-lama")) else emptyList()
            },
        )

        val document = documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v")

        assertEquals("GEMINI", askedProvider)
        assertEquals("dari-provider-lama", document?.blocks?.single()?.original)
    }

    @Test
    fun `load forwards prompt and pipeline and rejects another prompt or pipeline`() = runTest {
        var seenPrompt: String? = null
        var seenPipeline: String? = null
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, _, _, _, _ -> null },
            latestAnyProvider = { _, _, _, promptHash, _, pipeline ->
                seenPrompt = promptHash
                seenPipeline = pipeline
                if (promptHash == "p" && pipeline == "v") {
                    translationRow(provider = "OPENAI")
                } else {
                    null
                }
            },
            blocks = { listOf(block(0, "dari-provider-lama")) },
        )

        assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p2", "s", "v"))
        assertEquals("p2", seenPrompt)
        assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v2"))
        assertEquals("v2", seenPipeline)
        assertEquals(
            "dari-provider-lama",
            documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v")
                ?.blocks?.single()?.original,
        )
    }

    @Test
    fun `load forwards an unknown source revision to the fallback`() = runTest {
        var seenSourceHash: String? = "unset"
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, _, _, _, _ -> null },
            latestAnyProvider = { _, _, _, _, sourceHash, _ ->
                seenSourceHash = sourceHash
                translationRow(provider = "OPENAI")
            },
            blocks = { listOf(block(0, "dari-provider-lama")) },
        )

        val document = documents.load("book", 1, "en", "ru", "GEMINI", "p", null, "v")

        assertNull(seenSourceHash)
        assertEquals("dari-provider-lama", document?.blocks?.single()?.original)
    }

    @Test
    fun `load prefers the active provider row over another provider`() = runTest {
        var fallbackCalls = 0
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, provider, promptHash, sourceHash, pipeline ->
                assertEquals("GEMINI", provider)
                assertEquals("p", promptHash)
                assertEquals("s", sourceHash)
                assertEquals("v", pipeline)
                translationRow()
            },
            latestAnyProvider = { _, _, _, _, _, _ ->
                fallbackCalls++
                translationRow(translationId = 2L, provider = "OPENAI")
            },
            blocks = { listOf(block(0, "aktif")) },
        )

        val document = documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v")

        assertEquals(0, fallbackCalls)
        assertEquals("aktif", document?.blocks?.single()?.original)
    }

    @Test
    fun `load rejects an active provider row with another prompt, revision or pipeline`() =
        runTest {
            val documents = TranslationOnlyDocuments(
                bookById = { testBook() },
                bookIdByUrl = { 1L },
                chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
                latest = { _, _, _, _, promptHash, sourceHash, pipeline ->
                    if (promptHash == "p" && sourceHash == "s" && pipeline == "v") {
                        translationRow()
                    } else {
                        null
                    }
                },
                latestAnyProvider = { _, _, _, _, _, _ -> null },
                blocks = { listOf(block(0, "aktif")) },
            )

            assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p2", "s", "v"))
            assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p", "other", "v"))
            assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v2"))
            assertEquals(
                "aktif",
                documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v")
                    ?.blocks?.single()?.original,
            )
        }

    @Test
    fun `a blockless active provider row does not hide another provider`() = runTest {
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, _, _, _, _ -> translationRow(translationId = 1L) },
            latestAnyProvider = { _, _, _, _, _, _ ->
                translationRow(translationId = 2L, provider = "OPENAI")
            },
            blocks = { id ->
                if (id == 2L) listOf(block(0, "dari-provider-lama")) else emptyList()
            },
        )

        val document = documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v")

        assertEquals("dari-provider-lama", document?.blocks?.single()?.original)
    }

    @Test
    fun `a blockless fallback row is still a miss`() = runTest {
        val documents = TranslationOnlyDocuments(
            bookById = { testBook() },
            bookIdByUrl = { 1L },
            chapterByIndex = { _, _ -> testChapter(7L, idx = 1, title = "One") },
            latest = { _, _, _, _, _, _, _ -> null },
            latestAnyProvider = { _, _, _, _, _, _ ->
                translationRow(translationId = 2L, provider = "OPENAI")
            },
            blocks = { emptyList() },
        )

        assertNull(documents.load("book", 1, "en", "ru", "GEMINI", "p", "s", "v"))
    }

    @Test
    fun `load returns null for a manga book`() = runTest {
        assertNull(
            documents(book = testBook(contentType = "Manga"))
                .load("book", 1, "en", "ru", "GEMINI", "p", "s", "v"),
        )
    }

    @Test
    fun `load returns null without a cached row`() = runTest {
        assertNull(documents(row = null).load("book", 1, "en", "ru", "GEMINI", "p", "s", "v"))
    }

    @Test
    fun `load returns null for blank blocks`() = runTest {
        assertNull(
            documents(blocks = listOf(block(0, " ")))
                .load("book", 1, "en", "ru", "GEMINI", "p", "s", "v"),
        )
    }

    private fun documents(
        book: BookEntity = testBook(),
        chapter: ChapterEntity = testChapter(7L, idx = 1, title = "One"),
        row: ChapterTranslationEntity? = translationRow(),
        blocks: List<TranslationBlockEntity> = listOf(block(0, "text")),
    ) = TranslationOnlyDocuments(
        bookById = { book },
        bookIdByUrl = { 1L },
        chapterByIndex = { _, _ -> chapter },
        latest = { _, _, _, _, _, _, _ -> row },
        blocks = { blocks },
    )

    private fun translationRow(
        translationId: Long = 1L,
        provider: String = "GEMINI",
        promptHash: String = "p",
        sourceHash: String = "s",
        pipelineVersion: String = "v",
    ) = ChapterTranslationEntity(
        translationId = translationId,
        chapterId = 7L,
        source = "en",
        target = "ru",
        provider = provider,
        model = null,
        promptHash = promptHash,
        sourceHash = sourceHash,
        pipelineVersion = pipelineVersion,
        status = "COMPLETE",
        updatedAt = 42L,
    )

    private fun testBook(contentType: String = "Novel") = BookEntity(
        bookId = 1L,
        installId = "test",
        url = "https://x.test/book",
        title = "Test",
        author = "Author",
        coverUrl = null,
        contentType = contentType,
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

    private fun testChapter(chapterId: Long, idx: Int, title: String) = ChapterEntity(
        chapterId = chapterId,
        bookId = 1L,
        idx = idx,
        url = "https://x.test/book/$idx",
        title = title,
        updatedAt = 1L,
    )

    private suspend fun withRules(
        vararg rules: RegexRule,
        applyTo: RegexRuleScope = RegexRuleScope.Both,
        block: suspend () -> Unit,
    ) {
        val previous = AppSettings.globalRegexRules.toList()
        val previousApplyTo = AppSettings.globalRegexApplyTo
        try {
            AppSettings.setGlobalRegexApplyTo(applyTo)
            AppSettings.replaceGlobalRules(rules.toList())
            block()
        } finally {
            AppSettings.replaceGlobalRules(previous)
            AppSettings.setGlobalRegexApplyTo(previousApplyTo)
        }
    }

    private fun rule(scope: RegexRuleScope, pattern: String) = RegexRule(
        id = pattern.hashCode().toLong(),
        pattern = pattern,
        replacement = "",
        description = "",
        enabled = true,
        wholeWords = false,
        scope = scope,
    )

    private fun block(index: Int, text: String) = TranslationBlockEntity(
        translationId = 1,
        blockIndex = index,
        sourceTextHash = "h",
        translatedText = text,
    )
}
