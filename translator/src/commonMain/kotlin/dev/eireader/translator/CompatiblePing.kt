package dev.eireader.translator

import dev.eireader.core.api.Outcome
import dev.eireader.translator.internal.withProviderTimeout
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Ping for the settings "Test connection" row. A chat completion waits for the
 * model to generate (seconds on reasoning models), so the probe asks
 * `/models` first: that is the real network round-trip. Servers that do not
 * expose `/models` fall back to one tiny chat request (no system prompt, no
 * JSON mode, no retries). Each configured key is tried once.
 */
suspend fun pingOpenAiCompatible(
    http: TranslationHttpClient,
    config: TranslationProviderConfig,
): Outcome<String> {
    val id = ProviderId.OPENAI_COMPATIBLE
    val model = config.model?.trim()?.takeIf { it.isNotEmpty() }
        ?: return Outcome.Err(TranslationError.InvalidRequest(id, "model is required"))
    val baseUrl = config.baseUrl?.trim()?.takeIf { it.isNotEmpty() }
        ?: return Outcome.Err(TranslationError.InvalidRequest(id, "baseUrl is required"))
    val chatUrl = openAiCompatibleChatEndpoint(baseUrl)
    val modelsUrl = openAiCompatibleModelsEndpoint(baseUrl)
    val timeout = config.timeout.coerceAtMost(15.seconds)
    val keys: List<String?> = config.apiKeys
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .ifEmpty { listOf(null) }

    var lastError: TranslationError? = null
    for (key in keys) {
        val outcome = probe(http, id, modelsUrl, chatUrl, model, key, timeout)
        when (outcome) {
            is Outcome.Ok -> return outcome
            is Outcome.Err -> when (val error = outcome.error) {
                is TranslationError.Auth, is TranslationError.RateLimited -> lastError = error
                else -> return outcome
            }
        }
    }
    return Outcome.Err(lastError ?: TranslationError.Network(id, "connection failed"))
}

private suspend fun probe(
    http: TranslationHttpClient,
    id: ProviderId,
    modelsUrl: String,
    chatUrl: String,
    model: String,
    key: String?,
    timeout: Duration,
): Outcome<String> = try {
    withProviderTimeout(id, timeout) {
        val headers = if (key != null) {
            mapOf(HttpHeaders.Authorization to "Bearer $key")
        } else {
            emptyMap()
        }
        val response = http.get(url = modelsUrl, headers = headers)
        val status = response.status.value
        when {
            response.status.isSuccess() -> {
                // The model list can be megabytes; dropping the body keeps
                // the ping to the round-trip without downloading it.
                response.bodyAsChannel().cancel(CancellationException("ping done"))
                Outcome.Ok(model)
            }
            status == 404 || status == 405 -> chatPing(
                http,
                id,
                chatUrl,
                model,
                headers,
            )
            else -> errorOutcome(id, status, response.bodyAsText())
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (e: TranslationFailure) {
    Outcome.Err(e.error)
} catch (e: Throwable) {
    Outcome.Err(TranslationError.Network(id, e.message))
}

private suspend fun chatPing(
    http: TranslationHttpClient,
    id: ProviderId,
    chatUrl: String,
    model: String,
    headers: Map<String, String>,
): Outcome<String> {
    val body = buildJsonObject {
        put("model", model)
        putJsonArray("messages") {
            add(
                buildJsonObject {
                    put("role", "user")
                    put("content", "ping")
                },
            )
        }
        put("max_tokens", 1)
    }.toString()
    val response = http.post(
        url = chatUrl,
        body = body,
        contentType = ContentType.Application.Json.toString(),
        headers = headers,
    )
    val text = response.bodyAsText()
    val status = response.status.value
    return when {
        response.status.isSuccess() && "\"choices\"" in text -> Outcome.Ok(model)
        response.status.isSuccess() -> Outcome.Err(
            TranslationError.InvalidResponse(id, "not a chat completion response"),
        )
        else -> errorOutcome(id, status, text)
    }
}

private fun errorOutcome(id: ProviderId, status: Int, text: String): Outcome<String> = when {
    status == 401 || status == 403 -> Outcome.Err(TranslationError.Auth(id, "HTTP $status"))
    status == 429 -> Outcome.Err(TranslationError.RateLimited(id, message = "HTTP $status"))
    status in 500..599 -> Outcome.Err(TranslationError.Server(id, status, "HTTP $status"))
    else -> Outcome.Err(
        TranslationError.InvalidRequest(id, "HTTP $status: ${text.take(200)}"),
    )
}
