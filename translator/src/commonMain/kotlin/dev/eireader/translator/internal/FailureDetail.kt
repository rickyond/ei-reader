package dev.eireader.translator.internal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_DETAIL_CHARS = 200
private val URL_PATTERN = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
private val TAG_PATTERN = Regex("<[^>]*>")
private val SPACES = Regex("\\s+")
private val BEARER_PATTERN = Regex("""(?i)\bbearer\s+[^\s"',}]+""")
private val SK_PATTERN = Regex("""\bsk-[A-Za-z0-9._-]+""")
private val SECRET_FIELD_PATTERN = Regex(
    """(?i)["']?\b(api[_-]?key|access[_-]?token|refresh[_-]?token|token|secret|password|authorization)""" +
        """\b["']?\s*[:=]\s*["']?[^\s"'&,}]+""",
)

/**
 * Short description of a failed response body: the provider's `error.message`
 * when the body is JSON, otherwise a redacted excerpt (markup stripped, keys,
 * tokens, Bearer values and URLs removed). Always one bounded line so a full
 * endpoint or credential never leaks into an error message.
 */
internal fun failureDetail(rawBody: String): String {
    val body = rawBody.trim()
    val jsonMessage = runCatching {
        val root = Json.parseToJsonElement(body).jsonObject
        when (val error = root["error"]) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
            is JsonPrimitive -> error.contentOrNull
            else -> null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
    val detail = jsonMessage ?: body.replace(TAG_PATTERN, " ")
    return detail
        .replace(BEARER_PATTERN, "Bearer [redacted]")
        .replace(SK_PATTERN, "[redacted]")
        .replace(SECRET_FIELD_PATTERN) { "${it.groupValues[1]}=[redacted]" }
        .replace(URL_PATTERN, "[url]")
        .replace(SPACES, " ")
        .trim()
        .take(MAX_DETAIL_CHARS)
}
