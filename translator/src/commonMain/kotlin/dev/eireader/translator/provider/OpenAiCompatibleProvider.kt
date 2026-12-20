package dev.eireader.translator.provider

import dev.eireader.translator.ProviderId
import dev.eireader.translator.TokenUsage
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationFailure
import dev.eireader.translator.TranslationHttpClient
import dev.eireader.translator.TranslationProviderConfig
import dev.eireader.translator.TranslationUnit
import dev.eireader.translator.internal.KeyRotator
import dev.eireader.translator.internal.KeyedHttpExecutor
import dev.eireader.translator.internal.LLM_UNIT_OVERHEAD
import dev.eireader.translator.internal.ProviderRequest
import dev.eireader.translator.internal.ProviderResult
import dev.eireader.translator.internal.TranslationProvider
import dev.eireader.translator.internal.boundedMap
import dev.eireader.translator.internal.chunkUnitGroups
import dev.eireader.translator.internal.jsonInput
import dev.eireader.translator.internal.llmMaxChars
import dev.eireader.translator.internal.parseTranslations
import dev.eireader.translator.internal.renderPrompt
import dev.eireader.translator.internal.splitToBudget
import dev.eireader.translator.internal.translationsJsonSchema
import dev.eireader.translator.internal.withProviderTimeout
import dev.eireader.translator.openAiCompatibleChatEndpoint
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.TimeSource

/** Any OpenAI chat-completions compatible endpoint (OpenRouter, Ollama, LM Studio...). */
internal class OpenAiCompatibleProvider(
    private val http: TranslationHttpClient,
    config: TranslationProviderConfig,
    timeSource: TimeSource,
) : TranslationProvider {
    override val id: ProviderId = ProviderId.OPENAI_COMPATIBLE

    private val model = config.model?.takeIf { it.isNotBlank() }
    private val endpoint = config.baseUrl?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let(::openAiCompatibleChatEndpoint)
    private val timeout = config.timeout
    private val maxOutputTokens = config.maxOutputTokens?.takeIf { it > 0 } ?: DEFAULT_MAX_OUTPUT
    private val maxCharsPerRequest = config.maxCharsPerRequest
    private val useJsonSchema = config.useJsonSchema
    private val concurrency = config.chunkConcurrency.coerceIn(1, 32)
    private val keys = KeyRotator(config.apiKeys, timeSource = timeSource, mode = config.keyRotation)
    private val executor = KeyedHttpExecutor(keys, id, config.maxAttempts, retryTimeout = false)

    override suspend fun translate(request: ProviderRequest): ProviderResult {
        val resolvedModel = model ?: throw TranslationFailure(
            TranslationError.InvalidRequest(id, "model is required"),
        )
        val url = endpoint ?: throw TranslationFailure(
            TranslationError.InvalidRequest(id, "baseUrl is required"),
        )
        val prompt = renderPrompt(request.prompt, request.source, request.target)
        val maxChars = llmMaxChars(
            configured = maxCharsPerRequest,
            maxOutputTokens = maxOutputTokens,
            defaultMaxOutputTokens = DEFAULT_MAX_OUTPUT,
            target = request.target,
        )
        val plan = splitToBudget(request.units, maxChars, id)
        val groups = chunkUnitGroups(plan.units, maxChars, overheadPerUnit = LLM_UNIT_OVERHEAD)
        val results = if (concurrency == 1) {
            groups.map { group -> translateGroup(group, prompt, resolvedModel, url) }
        } else {
            boundedMap(groups, concurrency) { group ->
                translateGroup(group, prompt, resolvedModel, url)
            }
        }
        val translations = linkedMapOf<String, String>()
        var usage: TokenUsage? = null
        for (parsed in results) {
            translations.putAll(parsed.translations)
            usage = parsed.usage?.let { seen -> usage?.plus(seen) ?: seen } ?: usage
        }

        return ProviderResult(plan.restore(translations), resolvedModel, usage = usage)
    }

    /** One request's result: the translations plus whatever the endpoint billed. */
    private data class ChunkOutcome(
        val translations: Map<String, String>,
        val usage: TokenUsage?,
    )

    private suspend fun translateGroup(
        group: List<TranslationUnit>,
        prompt: String,
        model: String,
        url: String,
        timeoutDepth: Int = 0,
    ): ChunkOutcome = try {
        translateGroupOnce(group, prompt, model, url)
    } catch (failure: TranslationFailure) {
        // The model hit its output cap (finish_reason=length) or dropped ids:
        // replaying the identical body would fail again, so halve the group.
        val truncated = failure.error is TranslationError.Truncated
        // A timed-out chunk is usually just too large for this endpoint, so
        // splitting works where waiting the same timeout again does not. The
        // depth stops a permanently unreachable endpoint from fanning out.
        val timedOut = failure.timedOut && timeoutDepth < MAX_TIMEOUT_BISECT_DEPTH
        if ((!truncated && !timedOut) || group.size < 2) throw failure
        val mid = group.size / 2
        val left = translateGroup(group.subList(0, mid), prompt, model, url, timeoutDepth + 1)
        val right = translateGroup(group.subList(mid, group.size), prompt, model, url, timeoutDepth + 1)
        ChunkOutcome(
            translations = left.translations + right.translations,
            usage = right.usage?.let { seen -> left.usage?.plus(seen) ?: seen } ?: left.usage,
        )
    }

    private suspend fun translateGroupOnce(
        group: List<TranslationUnit>,
        prompt: String,
        model: String,
        url: String,
    ): ChunkOutcome = executor.execute(
        request = { key ->
            withProviderTimeout(id, timeout) {
                http.post(
                    url = url,
                    body = body(model, prompt, jsonInput(group)),
                    contentType = ContentType.Application.Json.toString(),
                    headers = mapOf(
                        HttpHeaders.Authorization to "Bearer ${key.orEmpty()}",
                    ),
                )
            }
        },
        parse = { response ->
            val reply = parseContent(response.bodyAsText(), group.size)
            ChunkOutcome(
                translations = parseTranslations(reply.text, group, id),
                usage = reply.usage,
            )
        },
        // The caller bisects, so a retry here would only repeat the same body.
        retryTruncated = false,
    )

    private fun body(model: String, prompt: String, input: String): String = buildJsonObject {
        put("model", model)
        putJsonArray("messages") {
            add(
                buildJsonObject {
                    put("role", "system")
                    put("content", prompt)
                },
            )
            add(
                buildJsonObject {
                    put("role", "user")
                    put("content", input)
                },
            )
        }
        put("max_tokens", maxOutputTokens)
        putJsonObject("response_format") {
            if (useJsonSchema) {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "translations")
                    put("strict", true)
                    put("schema", translationsJsonSchema)
                }
            } else {
                put("type", "json_object")
            }
        }
    }.toString()

    private data class ParsedReply(val text: String, val usage: TokenUsage?)

    private fun parseContent(body: String, expected: Int): ParsedReply {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(id, "unexpected OpenAI-compatible response"),
            )

        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(id, "OpenAI-compatible response has no choices"),
            )

        when (choice["finish_reason"]?.jsonPrimitive?.contentOrNull) {
            "length" -> throw TranslationFailure(
                TranslationError.Truncated(id, expected, 0),
            )
            "content_filter" -> throw TranslationFailure(
                TranslationError.ContentBlocked(id, "content_filter"),
            )
        }

        val messageText = when (val content = choice["message"]?.jsonObject?.get("content")) {
            is JsonPrimitive -> content.contentOrNull
            is JsonArray -> content.mapNotNull { part ->
                val obj = part as? JsonObject ?: return@mapNotNull null
                when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                    "text", "output_text", null -> obj["text"]?.jsonPrimitive?.contentOrNull
                    else -> null
                }
            }.joinToString("")
            else -> null
        }
        // Older/legacy-compatible servers answer with choices[0].text instead
        // of a message object; keep that as the fallback.
        val text = (messageText ?: choice["text"]?.jsonPrimitive?.contentOrNull)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(id, "OpenAI-compatible returned empty text"),
            )

        return ParsedReply(text, parseUsage(root))
    }

    /** `usage` is optional in the OpenAI payload; an absent or zero block stays null. */
    private fun parseUsage(root: JsonObject): TokenUsage? {
        val usage = root["usage"] as? JsonObject ?: return null
        val prompt = usage["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: 0
        val completion = usage["completion_tokens"]?.jsonPrimitive?.intOrNull ?: 0
        return if (prompt <= 0 && completion <= 0) null else TokenUsage(prompt, completion)
    }

    private companion object {
        const val DEFAULT_MAX_OUTPUT = 4_096

        // 4 000 chars -> 2 000 -> 1 000 -> 500; deeper than that and the
        // endpoint is simply unreachable, not merely slow.
        const val MAX_TIMEOUT_BISECT_DEPTH = 3
    }
}
