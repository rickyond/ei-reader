package dev.eireader.translator.internal

import dev.eireader.translator.LanguageCode
import dev.eireader.translator.PromptSpec
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TokenUsage
import dev.eireader.translator.TranslationUnit

internal data class ProviderRequest(
    val units: List<TranslationUnit>,
    val source: LanguageCode?,
    val target: LanguageCode,
    val prompt: PromptSpec?,
)

internal data class ProviderResult(
    val translations: Map<String, String>,
    val model: String?,
    val detectedSource: LanguageCode? = null,
    /** Null when the endpoint reported no token counts. */
    val usage: TokenUsage? = null,
)

internal interface TranslationProvider {
    val id: ProviderId

    suspend fun translate(request: ProviderRequest): ProviderResult

    suspend fun detect(text: String): LanguageCode? = null
}
