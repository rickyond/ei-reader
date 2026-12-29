package dev.eireader.translator

import dev.eireader.core.api.EiError
import dev.eireader.core.api.Outcome
import dev.eireader.translator.internal.withProviderTimeout
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.seconds

private val PING_SAMPLE = "Hello"
private val PING_SOURCE = LanguageCode.parse("en")
private val PING_TARGET = LanguageCode.parse("id")

/**
 * Generic "test active provider" probe: one short translation through the real
 * [TranslationManagerImpl] path (no cache/DB writes), with the whole call capped
 * at 15 seconds regardless of the configured timeout.
 */
suspend fun pingProvider(
    http: TranslationHttpClient,
    config: TranslationProviderConfig,
    sample: String = PING_SAMPLE,
    source: LanguageCode? = PING_SOURCE,
    target: LanguageCode = PING_TARGET,
): Outcome<String> {
    val text = sample.trim()
    if (text.isEmpty()) {
        return Outcome.Err(TranslationError.InvalidRequest(config.provider, "sample is empty"))
    }
    val timeout = config.timeout.coerceIn(1.seconds, 15.seconds)
    val manager = TranslationManagerImpl(
        http = http,
        configs = listOf(config.copy(timeout = timeout)),
    )
    val request = BatchTranslationRequest(
        bookId = 0,
        chapterKey = "ping",
        units = listOf(TranslationUnit("ping", text)),
        source = source,
        target = target,
        provider = config.provider,
    )
    return try {
        withProviderTimeout(config.provider, timeout) {
            when (val outcome = manager.translateBatch(request)) {
                is Outcome.Err -> Outcome.Err(sanitizePingError(outcome.error, config.provider))
                is Outcome.Ok -> {
                    val translated = outcome.value.translations["ping"]?.trim().orEmpty()
                    if (translated.isEmpty()) {
                        Outcome.Err(
                            TranslationError.InvalidResponse(config.provider, "empty ping translation"),
                        )
                    } else {
                        Outcome.Ok(translated)
                    }
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: TranslationFailure) {
        Outcome.Err(sanitizePingError(e.error, config.provider))
    } catch (e: Throwable) {
        if (e is Error) throw e
        Outcome.Err(TranslationError.Network(config.provider, PING_NETWORK_ERROR))
    }
}

private const val PING_NETWORK_ERROR = "request failed"

// Raw HTTP bodies and transport messages can carry keys, internal hosts or
// URLs and end up in the settings UI, so the probe replaces every
// provider-supplied message with a fixed one (type/status/retryAfter stay).
private fun sanitizePingError(error: EiError, provider: ProviderId): EiError = when (error) {
    is TranslationError -> when (error) {
        is TranslationError.Auth -> error.copy(message = "authentication failed")
        is TranslationError.RateLimited -> error.copy(message = "rate limited")
        is TranslationError.Quota -> error.copy(message = "quota exceeded")
        is TranslationError.InvalidRequest -> error.copy(message = "invalid request")
        is TranslationError.InvalidResponse -> error.copy(message = "invalid response")
        is TranslationError.Network -> error.copy(message = PING_NETWORK_ERROR)
        is TranslationError.Server -> error.copy(message = PING_NETWORK_ERROR)
        is TranslationError.ContentBlocked -> error.copy(finishReason = "content blocked")
        is TranslationError.Truncated -> error
        is TranslationError.LocalNetworkRequired -> error
        is TranslationError.CleartextNotAllowed -> error
        TranslationError.Cancelled -> error
    }
    else -> TranslationError.Network(provider, PING_NETWORK_ERROR)
}
