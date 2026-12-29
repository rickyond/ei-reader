package dev.eireader.app.features.translation.domain

import dev.eireader.core.api.Outcome
import dev.eireader.translator.BatchTranslationRequest
import dev.eireader.translator.BatchTranslationResult
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.MetadataTranslationRequest
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TitleTranslationRequest
import dev.eireader.translator.TranslationManager
import dev.eireader.translator.TranslationRevision
import dev.eireader.translator.TranslationUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationEngineMarkupTest {

    private val target = LanguageCode.parse("en")

    private class FakeManager(
        private val chapterTranslations: Map<String, String>,
        private val metadataTranslations: Map<String, String> = emptyMap(),
    ) : TranslationManager {
        var lastBatchUnits: List<TranslationUnit> = emptyList()

        override suspend fun translateBatch(request: BatchTranslationRequest): Outcome<BatchTranslationResult> {
            lastBatchUnits = request.units
            return Outcome.Ok(
                BatchTranslationResult(
                    translations = chapterTranslations,
                    provider = request.provider,
                    model = "test",
                    promptHash = "hash",
                    detectedSource = null,
                ),
            )
        }

        override suspend fun translateMetadata(request: MetadataTranslationRequest): Outcome<BatchTranslationResult> =
            Outcome.Ok(
                BatchTranslationResult(
                    translations = metadataTranslations,
                    provider = request.provider,
                    model = "test",
                    promptHash = "hash",
                    detectedSource = null,
                ),
            )

        override suspend fun translateTitle(request: TitleTranslationRequest): Outcome<String> =
            error("unused")

        override suspend fun detectLanguage(text: String): Outcome<LanguageCode> =
            Outcome.Ok(LanguageCode.parse("en"))
    }

    private fun request(units: List<TranslationUnit>) = TranslationRequest(
        bookId = 1,
        bookUrl = "https://example.test/book",
        chapterUrl = "https://example.test/book/1",
        units = units,
        source = null,
        target = target,
        provider = ProviderId.GEMINI,
        prompt = null,
        revision = TranslationRevision(),
    )

    @Test
    fun `chapter translations are sanitized and balanced`() = runBlocking {
        val fake = FakeManager(
            chapterTranslations = mapOf(
                "0" to "<b>bold <i>both</b> tail",
                "1" to "a < b remains literal",
                "2" to "<p>drop</p><foo>keep</foo>",
            ),
        )
        val engine = ManagerTranslationEngine { fake }

        val outcome = engine.translateChapter(
            request(
                listOf(
                    TranslationUnit("0", "<b>bold <i>both</i></b> tail"),
                    TranslationUnit("1", "a < b remains literal"),
                    TranslationUnit("2", "keep"),
                ),
            ),
        )

        assertTrue(outcome is Outcome.Ok)
        val translations = (outcome as Outcome.Ok).value.translations
        assertEquals("<b>bold <i>both</i></b><i> tail</i>", translations[0])
        assertEquals("a &lt; b remains literal", translations[1])
        assertEquals("&lt;p&gt;drop&lt;/p&gt;&lt;foo&gt;keep&lt;/foo&gt;", translations[2])
    }

    @Test
    fun `metadata translations are not sanitized`() = runBlocking {
        val fake = FakeManager(
            chapterTranslations = emptyMap(),
            metadataTranslations = mapOf("0" to "<i>Title</i> & <b>more</b>"),
        )
        val engine = ManagerTranslationEngine { fake }

        val outcome = engine.translateMetadata(
            MetadataRequest(
                bookId = 1,
                key = "book:1",
                units = listOf(TranslationUnit("0", "Title")),
                source = null,
                target = target,
                provider = ProviderId.GEMINI,
                prompt = null,
            ),
        )

        assertTrue(outcome is Outcome.Ok)
        assertEquals(
            "<i>Title</i> & <b>more</b>",
            (outcome as Outcome.Ok).value.translations[0],
        )
    }
}
