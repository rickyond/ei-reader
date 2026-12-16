package dev.mirutime.translator

import dev.mirutime.core.api.MiruError
import dev.mirutime.core.api.Outcome
import dev.mirutime.translator.internal.KtorTranslationHttpClient
import dev.mirutime.translator.internal.ProviderRequest
import dev.mirutime.translator.internal.ProviderResult
import dev.mirutime.translator.internal.TranslationProvider
import dev.mirutime.translator.internal.renderPrompt
import dev.mirutime.translator.internal.stableHash
import dev.mirutime.translator.provider.AnthropicProvider
import dev.mirutime.translator.provider.DeepLProvider
import dev.mirutime.translator.provider.GeminiProvider
import dev.mirutime.translator.provider.GoogleFreeProvider
import dev.mirutime.translator.provider.GooglePaProvider
import dev.mirutime.translator.provider.OpenAiCompatibleProvider
import dev.mirutime.translator.provider.OpenAiProvider
import dev.mirutime.translator.provider.YandexCloudProvider
import dev.mirutime.translator.provider.YandexFreeProvider
import dev.mirutime.translator.provider.YandexPageProvider
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlin.time.TimeSource

class TranslationManagerImpl(
    private val http: TranslationHttpClient,
    configs: List<TranslationProviderConfig>,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val detectProvider: ProviderId = ProviderId.GOOGLE_FREE,
) : TranslationManager {
    constructor(
        client: HttpClient,
        configs: List<TranslationProviderConfig>,
        timeSource: TimeSource = TimeSource.Monotonic,
        detectProvider: ProviderId = ProviderId.GOOGLE_FREE,
    ) : this(KtorTranslationHttpClient(client), configs, timeSource, detectProvider)

    // One ProviderId can carry several configs: the active OpenAI-compatible
    // endpoint plus the saved profiles as ordered fallbacks. Other providers
    // have exactly one config. Order is preserved; the active one is first.
    private val providers: Map<ProviderId, List<TranslationProvider>> =
        configs.groupBy { it.provider }.mapValues { (_, grouped) ->
            grouped.map(::providerFor)
        }

    private fun providerFor(config: TranslationProviderConfig): TranslationProvider =
        when (config.provider) {
            ProviderId.GOOGLE_PA -> GooglePaProvider(http, config, timeSource)
            ProviderId.GOOGLE_FREE -> GoogleFreeProvider(http, config, timeSource)
            ProviderId.GEMINI -> GeminiProvider(http, config, timeSource)
            ProviderId.OPENAI -> OpenAiProvider(http, config, timeSource)
            ProviderId.OPENAI_COMPATIBLE -> OpenAiCompatibleProvider(http, config, timeSource)
            ProviderId.ANTHROPIC -> AnthropicProvider(http, config, timeSource)
            ProviderId.DEEPL -> DeepLProvider(http, config, timeSource)
            ProviderId.YANDEX_CLOUD -> YandexCloudProvider(http, config, timeSource)
            ProviderId.YANDEX_FREE -> YandexFreeProvider(http, config, timeSource)
            ProviderId.YANDEX_PA -> YandexPageProvider(http, config, timeSource)
        }

    override suspend fun translateBatch(
        request: BatchTranslationRequest,
    ): Outcome<BatchTranslationResult> = executeBatch(
        units = request.units,
        source = request.source,
        target = request.target,
        provider = request.provider,
        prompt = request.prompt,
    )

    override suspend fun translateMetadata(
        request: MetadataTranslationRequest,
    ): Outcome<BatchTranslationResult> {
        // Metadata never spends LLM or paid providers: a free selection is
        // honored, anything else walks the free chain. When everything fails
        // the last error is returned.
        val chain = if (request.provider in FREE_PROVIDERS) {
            listOf(request.provider)
        } else {
            FREE_PROVIDER_ORDER
        }
        var lastError: MiruError? = null
        for (providerId in chain) {
            when (
                val result = executeBatch(
                    units = request.units,
                    source = request.source,
                    target = request.target,
                    provider = providerId,
                    prompt = request.prompt,
                )
            ) {
                is Outcome.Ok -> return result
                is Outcome.Err -> lastError = result.error
            }
        }
        return Outcome.Err(
            lastError
                ?: TranslationError.InvalidRequest(request.provider, "no free metadata provider"),
        )
    }

    private suspend fun executeBatch(
        units: List<TranslationUnit>,
        source: LanguageCode?,
        target: LanguageCode,
        provider: ProviderId,
        prompt: PromptSpec?,
    ): Outcome<BatchTranslationResult> {
        if (units.isEmpty()) {
            return Outcome.Ok(
                BatchTranslationResult(
                    translations = emptyMap(),
                    provider = provider,
                    model = null,
                    promptHash = "",
                    detectedSource = null,
                ),
            )
        }

        val ids = units.map { it.id }
        if (ids.size != ids.toSet().size) {
            return Outcome.Err(TranslationError.InvalidRequest(null, "duplicate translation unit id"))
        }

        val blank = units
            .filter { it.text.isBlank() }
            .associate { it.id to it.text }
        val toTranslate = units.filter { it.text.isNotBlank() }

        var resolvedSource = source
        var detected: LanguageCode? = null
        if (toTranslate.isNotEmpty() && resolvedSource == null) {
            val detectSample = toTranslate.firstOrNull { unit -> unit.text.any(Char::isLetter) }
                ?: toTranslate.first()
            when (val result = detectLanguage(detectSample.text)) {
                is Outcome.Ok -> {
                    resolvedSource = result.value
                    detected = result.value
                }

                is Outcome.Err -> {
                    // Detection being unavailable is not fatal; the provider may auto-detect.
                    // InvalidRequest also covers a detect provider that is not configured.
                    if (
                        result.error !is TranslationError.InvalidResponse &&
                        result.error !is TranslationError.InvalidRequest
                    ) {
                        return Outcome.Err(result.error)
                    }
                }
            }
        }

        if (toTranslate.isEmpty()) {
            return Outcome.Ok(
                BatchTranslationResult(
                    translations = blank,
                    provider = provider,
                    model = null,
                    promptHash = "",
                    detectedSource = detected,
                ),
            )
        }

        val candidates = providers[provider]
            ?: return Outcome.Err(
                TranslationError.InvalidRequest(provider, "provider is not configured"),
            )

        // Active endpoint first. A dead key, an exhausted quota or a network
        // error on it falls through to the next saved profile instead of
        // failing the whole chapter; a content/parse error stops immediately,
        // because a different endpoint would only repeat it.
        var active: TranslationProvider? = null
        var result: ProviderResult? = null
        var lastError: MiruError? = null
        for (candidate in candidates) {
            try {
                result = candidate.translate(
                    ProviderRequest(
                        units = toTranslate,
                        source = resolvedSource,
                        target = target,
                        prompt = prompt,
                    ),
                )
                active = candidate
                break
            } catch (e: TranslationFailure) {
                lastError = e.error
                if (!e.error.isProfileFailover()) return Outcome.Err(e.error)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Never swallow VM errors (OOM, stack overflow); everything
                // else on this endpoint is treated as a transport failure and
                // falls through to the next saved profile.
                if (e is Error) throw e
                lastError = TranslationError.Network(candidate.id, e.message)
            }
        }
        val translator = active
        val translated = result
        if (translator == null || translated == null) {
            return Outcome.Err(
                lastError
                    ?: TranslationError.InvalidRequest(provider, "provider is not configured"),
            )
        }

        val expected = toTranslate.map { it.id }.toSet()
        if (translated.translations.keys != expected) {
            return Outcome.Err(
                TranslationError.Truncated(translator.id, expected.size, translated.translations.size),
            )
        }

        return Outcome.Ok(
            BatchTranslationResult(
                translations = blank + translated.translations,
                provider = translator.id,
                model = translated.model,
                promptHash = promptHash(translator.id, prompt, resolvedSource, target),
                detectedSource = detected,
                usage = translated.usage,
            ),
        )
    }

    override suspend fun translateTitle(request: TitleTranslationRequest): Outcome<String> {
        if (request.title.isBlank()) {
            return Outcome.Err(
                TranslationError.InvalidRequest(request.provider, "title is blank"),
            )
        }

        // Titles are metadata: LLM and paid providers are never used, the free
        // chain runs PA first (same rule as translateMetadata).
        val chain = if (request.provider in FREE_PROVIDERS) {
            listOf(request.provider)
        } else {
            FREE_PROVIDER_ORDER
        }

        var lastError: MiruError? = null
        for (providerId in chain) {
            val provider = providers[providerId]?.firstOrNull() ?: continue

            val result = try {
                provider.translate(
                    ProviderRequest(
                        units = listOf(TranslationUnit("title", request.title)),
                        source = request.source,
                        target = request.target,
                        prompt = request.prompt,
                    ),
                )
            } catch (e: TranslationFailure) {
                lastError = e.error
                continue
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = TranslationError.Network(provider.id, e.message)
                continue
            }

            val translated = result.translations["title"]
            if (!translated.isNullOrBlank() && translated != request.title) {
                return Outcome.Ok(translated)
            }
            lastError = TranslationError.InvalidResponse(
                provider.id,
                if (translated.isNullOrBlank()) {
                    "empty title translation"
                } else {
                    "title translation is identical to the original"
                },
            )
        }

        return Outcome.Err(
            lastError ?: TranslationError.InvalidRequest(request.provider, "no title provider configured"),
        )
    }

    override suspend fun detectLanguage(text: String): Outcome<LanguageCode> {
        val provider = providers[detectProvider]?.firstOrNull()
            ?: return Outcome.Err(
                TranslationError.InvalidRequest(detectProvider, "detect provider is not configured"),
            )

        val detected = try {
            provider.detect(text)
        } catch (e: TranslationFailure) {
            return Outcome.Err(e.error)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return Outcome.Err(TranslationError.Network(provider.id, e.message))
        }

        return detected?.let { Outcome.Ok(it) }
            ?: Outcome.Err(
                TranslationError.InvalidResponse(provider.id, "language detection failed"),
            )
    }

    private fun promptHash(
        provider: ProviderId,
        prompt: PromptSpec?,
        source: LanguageCode?,
        target: LanguageCode,
    ): String = if (provider in LLM_PROVIDERS) {
        stableHash(renderPrompt(prompt, source, target))
    } else {
        ""
    }
}

/** Errors worth retrying on the next saved endpoint; others are content-level. */
private fun MiruError.isProfileFailover(): Boolean = when (this) {
    is TranslationError.Auth,
    is TranslationError.Quota,
    is TranslationError.RateLimited,
    is TranslationError.Network,
    -> true
    else -> false
}

private val LLM_PROVIDERS = setOf(
    ProviderId.GEMINI,
    ProviderId.OPENAI,
    ProviderId.OPENAI_COMPATIBLE,
    ProviderId.ANTHROPIC,
)

/** Free backends — the only ones metadata may use. */
private val FREE_PROVIDERS = setOf(
    ProviderId.GOOGLE_PA,
    ProviderId.GOOGLE_FREE,
    ProviderId.YANDEX_PA,
    ProviderId.YANDEX_FREE,
)

/** Fallback order when the selected provider is LLM or paid. */
private val FREE_PROVIDER_ORDER = listOf(
    ProviderId.GOOGLE_PA,
    ProviderId.GOOGLE_FREE,
    ProviderId.YANDEX_PA,
    ProviderId.YANDEX_FREE,
)
