package dev.eireader.app.features.translation.domain

import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.core.api.Outcome
import dev.eireader.translator.BatchTranslationRequest
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.MetadataTranslationRequest
import dev.eireader.translator.PromptSpec
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TokenUsage
import dev.eireader.translator.TranslationManager
import dev.eireader.translator.TranslationRevision
import dev.eireader.translator.TranslationScope
import dev.eireader.translator.TranslationUnit

/** One chapter translation job, independent of the translator library types. */
data class TranslationRequest(
    val bookId: Long,
    val bookUrl: String,
    val chapterUrl: String,
    val units: List<TranslationUnit>,
    val source: LanguageCode?,
    val target: LanguageCode,
    val provider: ProviderId,
    val prompt: PromptSpec?,
    val revision: TranslationRevision,
    // FULL also translates metadata; the character pipeline stays STANDARD.
    val scope: TranslationScope = TranslationScope.STANDARD,
)

data class ChapterTranslationResult(
    val translations: Map<Int, String>,
    val provider: ProviderId,
    val model: String?,
    /** Provider-reported tokens for this chapter; null when the endpoint sent none. */
    val usage: TokenUsage? = null,
)

/** One metadata batch (title/synopsis/chapter titles) of a book. */
data class MetadataRequest(
    val bookId: Long,
    val key: String,
    val units: List<TranslationUnit>,
    val source: LanguageCode?,
    val target: LanguageCode,
    val provider: ProviderId,
    val prompt: PromptSpec?,
)

data class MetadataTranslationResult(
    val translations: Map<Int, String>,
    val provider: ProviderId,
    val model: String?,
)

interface TranslationEngine {
    suspend fun translateChapter(request: TranslationRequest): Outcome<ChapterTranslationResult>

    /** Metadata path: the library guarantees free-only providers here. */
    suspend fun translateMetadata(request: MetadataRequest): Outcome<MetadataTranslationResult>
}

/** Adapts [TranslationManager] to the reader's block-indexed contract. */
class ManagerTranslationEngine(
    private val managerProvider: () -> TranslationManager,
) : TranslationEngine {
    private val manager: TranslationManager get() = managerProvider()

    override suspend fun translateChapter(
        request: TranslationRequest,
    ): Outcome<ChapterTranslationResult> =
        when (
            val result = manager.translateBatch(
                BatchTranslationRequest(
                    bookId = request.bookId,
                    chapterKey = request.chapterUrl,
                    units = request.units,
                    source = request.source,
                    target = request.target,
                    provider = request.provider,
                    prompt = request.prompt,
                    scope = request.scope,
                    revision = request.revision,
                ),
            )
        ) {
            is Outcome.Ok -> Outcome.Ok(
                ChapterTranslationResult(
                    translations = result.value.translations.toIndexTranslations()
                        .mapValues { (_, text) -> InlineMarkup.sanitize(text) },
                    provider = result.value.provider,
                    model = result.value.model,
                    usage = result.value.usage,
                ),
            )
            is Outcome.Err -> result
        }

    override suspend fun translateMetadata(
        request: MetadataRequest,
    ): Outcome<MetadataTranslationResult> =
        when (
            val result = manager.translateMetadata(
                MetadataTranslationRequest(
                    bookId = request.bookId,
                    key = request.key,
                    units = request.units,
                    source = request.source,
                    target = request.target,
                    provider = request.provider,
                    prompt = request.prompt,
                ),
            )
        ) {
            is Outcome.Ok -> Outcome.Ok(
                MetadataTranslationResult(
                    translations = result.value.translations.toIndexTranslations(),
                    provider = result.value.provider,
                    model = result.value.model,
                ),
            )
            is Outcome.Err -> result
        }
}

private fun Map<String, String>.toIndexTranslations(): Map<Int, String> =
    mapNotNull { (id, text) -> id.toIntOrNull()?.let { index -> index to text } }.toMap()
