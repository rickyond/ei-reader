package dev.mirutime.app.features.translation.data

import dev.mirutime.data.library.ChapterTranslationIdentityRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GlossaryComplianceTest {
    private val pipeline = ChapterTranslationPlanner.PIPELINE_VERSION
    private val identity = TranslationCacheIdentity(
        source = "en",
        target = "id",
        provider = "GEMINI",
        promptHash = "current",
        pipelineVersion = pipeline,
    )

    @Test
    fun `chapters whose rows carry the current identity are not stale`() {
        val rows = listOf(row(2), row(1))

        assertEquals(emptyList<StaleTranslationChapter>(), staleTranslationChapters(rows, identity))
    }

    @Test
    fun `any identity difference makes the chapter stale`() {
        val rows = listOf(
            row(1, promptHash = "old"),
            row(2, provider = "OPENAI"),
            row(3, target = "ru"),
            row(4, pipelineVersion = "reader-2"),
        )

        assertEquals(
            listOf(1, 2, 3, 4),
            staleTranslationChapters(rows, identity).map { it.index },
        )
    }

    @Test
    fun `one current row rescues a chapter that also has older rows`() {
        val rows = listOf(row(7, promptHash = "old"), row(7), row(8, promptHash = "old"))

        // Rows are newest first in the query; a matching row anywhere counts.
        assertEquals(listOf(8), staleTranslationChapters(rows, identity).map { it.index })
    }

    @Test
    fun `chapters translated before the last glossary edit are stale`() {
        val rows = listOf(row(1, updatedAt = 100), row(2, updatedAt = 300))

        assertEquals(
            listOf(1),
            staleTranslationChapters(rows, identity, glossaryEditedAt = 200).map { it.index },
        )
        // The row written after the edit is current; nothing is stale when the
        // edit clock never moved.
        assertEquals(
            1,
            staleTranslationChapters(rows, identity, glossaryEditedAt = 299).size,
        )
        assertEquals(
            emptyList<StaleTranslationChapter>(),
            staleTranslationChapters(rows, identity, glossaryEditedAt = 0),
        )
    }

    @Test
    fun `identity comes from the config the reader would use`() {
        val config = ChapterTranslationConfig(
            mode = TranslationMode(source = "en", target = "id", provider = "GEMINI"),
            prompt = null,
        )

        val resolved = translationCacheIdentity(config)
        assertNotNull(resolved)

        assertEquals("en", resolved?.source)
        assertEquals("id", resolved?.target)
        assertEquals("GEMINI", resolved?.provider)
        assertEquals(ChapterTranslationPlanner.promptHash(null), resolved?.promptHash)
        assertEquals(pipeline, resolved?.pipelineVersion)
        // A blank or equal pair is not a translation mode at all.
        assertNull(
            translationCacheIdentity(config.copy(mode = config.mode.copy(target = "en"))),
        )
    }

    private fun row(
        index: Int,
        promptHash: String = "current",
        provider: String = "GEMINI",
        target: String = "id",
        pipelineVersion: String = pipeline,
        updatedAt: Long = 1L,
    ) = ChapterTranslationIdentityRow(
        chapterIndex = index,
        chapterTitle = "Chapter $index",
        source = "en",
        target = target,
        provider = provider,
        promptHash = promptHash,
        pipelineVersion = pipelineVersion,
        updatedAt = updatedAt,
    )
}
