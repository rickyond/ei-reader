package dev.eireader.translator.provider

import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationFailure
import dev.eireader.translator.TranslationHttpClient
import dev.eireader.translator.TranslationProviderConfig
import dev.eireader.translator.internal.KeyRotator
import dev.eireader.translator.internal.KeyedHttpExecutor
import dev.eireader.translator.internal.ProviderRequest
import dev.eireader.translator.internal.ProviderResult
import dev.eireader.translator.internal.TextChunk
import dev.eireader.translator.internal.TranslationProvider
import dev.eireader.translator.internal.applyChunkWithFallback
import dev.eireader.translator.internal.boundedMap
import dev.eireader.translator.internal.cappedMaxChars
import dev.eireader.translator.internal.chunkUnits
import dev.eireader.translator.internal.htmlEscape
import dev.eireader.translator.internal.htmlUnescape
import dev.eireader.translator.internal.splitToBudget
import dev.eireader.translator.internal.throttledTranslator
import dev.eireader.translator.internal.validateChunkLines
import dev.eireader.translator.internal.withProviderTimeout
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.TimeSource

/**
 * Paragraph boundary of a translateHtml response. The endpoint keeps `<p>`
 * blocks but drops `<br>` and raw newlines (verified for CJK), so blocks are
 * the only separator that maps one translated line back to one unit.
 */
internal val PA_PARAGRAPH_END = Regex("</p\\s*>", RegexOption.IGNORE_CASE)

private val LEADING_PARAGRAPH_OPEN = Regex("^\\s*<p\\b[^>]*>", RegexOption.IGNORE_CASE)

internal fun stripParagraphMarkup(block: String): String =
    htmlUnescape(block.replace(LEADING_PARAGRAPH_OPEN, "")).trim()

internal class GooglePaProvider(
    private val http: TranslationHttpClient,
    config: TranslationProviderConfig,
    timeSource: TimeSource,
) : TranslationProvider {
    override val id: ProviderId = ProviderId.GOOGLE_PA

    private val endpoint = config.baseUrl?.trimEnd('/')
        ?: "https://translate-pa.googleapis.com/v1/translateHtml"
    private val timeout = config.timeout
    private val maxChars = cappedMaxChars(config.maxCharsPerRequest, MAX_CHARS)
    private val concurrency = config.chunkConcurrency.coerceIn(1, 32)
    private val configuredKeys = config.apiKeys.map { it.trim() }.filter { it.isNotEmpty() }
    // BYO key: the fork ships no shared Google key, so an unconfigured
    // GOOGLE_PA provider reports an auth error instead of borrowing one.
    private val keys = KeyRotator(configuredKeys, timeSource = timeSource, mode = config.keyRotation)
    private val executor = KeyedHttpExecutor(keys, id, config.maxAttempts)

    override suspend fun translate(request: ProviderRequest): ProviderResult {
        val plan = splitToBudget(request.units, maxChars, id)
        // Escape HTML after splitting so entities are never torn mid-token and literal
        // `<tag>`, `</p>`, or `&` in source lines cannot corrupt translateHtml block structure.
        val escapedUnits = plan.units.map { unit ->
            val escaped = htmlEscape(unit.text)
            if (escaped === unit.text) unit else unit.copy(text = escaped)
        }
        // Paragraph blocks, not <br>: this endpoint drops <br> and newlines
        // (especially for CJK), which used to break the unit count and push the
        // whole batch into per-unit requests. </p> markers survive one per unit
        // (verified on 500 CJK titles), so the batch stays one request.
        val chunks = chunkUnits(escapedUnits, maxChars, PA_PARAGRAPH_JOIN)
        val translate: suspend (TextChunk) -> String = throttledTranslator(concurrency, 400) { chunk ->
            translateChunk(chunk, request)
        }
        // A mismatched line count bisects the chunk instead of re-requesting
        // every unit, so one awkward (e.g. CJK) chunk cannot fail the batch and
        // cannot explode into hundreds of small requests either.
        val merged = if (concurrency == 1) {
            buildMap {
                chunks.forEach { chunk ->
                    putAll(
                        applyChunkWithFallback(
                            chunk = chunk,
                            units = escapedUnits,
                            provider = id,
                            separatorRegex = PA_PARAGRAPH_END,
                            transformLine = ::stripParagraphMarkup,
                            translateChunk = translate,
                        ),
                    )
                }
            }
        } else {
            val results = boundedMap(chunks, concurrency) { chunk ->
                applyChunkWithFallback(
                    chunk = chunk,
                    units = escapedUnits,
                    provider = id,
                    separatorRegex = PA_PARAGRAPH_END,
                    transformLine = ::stripParagraphMarkup,
                    translateChunk = translate,
                )
            }
            buildMap { results.forEach { putAll(it) } }
        }
        return ProviderResult(plan.restore(merged), model = null)
    }

    private suspend fun translateChunk(
        chunk: TextChunk,
        request: ProviderRequest,
    ): String = executor.execute(
        request = { key ->
            withProviderTimeout(id, timeout) {
                http.post(
                    url = endpoint,
                    body = payload(chunk, request),
                    contentType = ContentType("application", "json+protobuf").toString(),
                    headers = mapOf(
                        "X-Goog-Api-Key" to key.orEmpty(),
                        HttpHeaders.Origin to "https://translate.google.com",
                    ),
                )
            }
        },
        parse = { response ->
            val raw = parseHtml(response.bodyAsText())
            validateChunkLines(raw, chunk, id, PA_PARAGRAPH_END)
            raw
        },
        // The caller bisects a mismatched chunk, so a retry here would only
        // repeat the same deterministic body and multiply the request count.
        retryTruncated = false,
    )

    private fun payload(chunk: TextChunk, request: ProviderRequest): String =
        buildJsonArray {
            add(
                buildJsonArray {
                    add(JsonPrimitive(chunk.text))
                    add(JsonPrimitive(request.source?.value ?: "auto"))
                    add(JsonPrimitive(request.target.value))
                },
            )
            add(JsonPrimitive("wt_lib"))
        }.toString()

    private fun parseHtml(body: String): String {
        val parsed = runCatching {
            Json.parseToJsonElement(body).jsonArray
                .getOrNull(0)?.jsonArray
                ?.getOrNull(0)?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        return parsed?.takeIf { it.isNotBlank() }
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(id, "unexpected Google PA response"),
            )
    }

    private companion object {
        const val MAX_CHARS = 8_000
        const val PA_PARAGRAPH_JOIN = "</p><p>"
    }
}
