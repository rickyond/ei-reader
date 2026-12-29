package dev.eireader.translator

import dev.eireader.core.api.Outcome
import dev.eireader.translator.internal.KtorTranslationHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class CompatiblePingTest {
    private fun config(vararg keys: String) = TranslationProviderConfig(
        provider = ProviderId.OPENAI_COMPATIBLE,
        apiKeys = keys.toList(),
        model = "test-model",
        baseUrl = "https://test/v1",
        timeout = 10.seconds,
    )

    private fun okBody() = """{"choices":[{"message":{"content":"pong"}}]}"""
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun pingUsesModelsEndpointForTheRoundTrip() = pingTest {
        var method = HttpMethod.Get
        var url = ""
        var auth = ""
        val engine = MockEngine { request ->
            method = request.method
            url = request.url.toString()
            auth = request.headers[HttpHeaders.Authorization].orEmpty()
            respond("""{"data":[{"id":"test-model"}]}""", HttpStatusCode.OK, json)
        }

        val outcome = pingOpenAiCompatible(KtorTranslationHttpClient(HttpClient(engine)), config("sk-one"))

        assertEquals("test-model", assertIs<Outcome.Ok<String>>(outcome).value)
        assertEquals(HttpMethod.Get, method)
        assertEquals("https://test/v1/models", url)
        assertEquals("Bearer sk-one", auth)
    }

    @Test
    fun pingFallsBackToTinyChatWhenModelsIsMissing() = pingTest {
        var sent = ""
        var requests = 0
        val engine = MockEngine { request ->
            requests++
            if (request.method == HttpMethod.Get) {
                respond("not found", HttpStatusCode.NotFound)
            } else {
                sent = request.body.toByteArray().decodeToString()
                respond(okBody(), HttpStatusCode.OK, json)
            }
        }

        val outcome = pingOpenAiCompatible(KtorTranslationHttpClient(HttpClient(engine)), config("sk-one"))

        assertIs<Outcome.Ok<String>>(outcome)
        assertEquals(2, requests)
        assertTrue("\"max_tokens\":1" in sent)
        assertTrue("\"ping\"" in sent)
        assertFalse("response_format" in sent)
        assertFalse("translations" in sent)
        assertFalse("system" in sent)
    }

    @Test
    fun pingFallsThroughRejectedKeyOnce() = pingTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { request ->
            seen += request.headers[HttpHeaders.Authorization].orEmpty()
            if (seen.size == 1) {
                respond("""{"error":"invalid key"}""", HttpStatusCode.Unauthorized)
            } else {
                respond("""{"data":[]}""", HttpStatusCode.OK, json)
            }
        }

        val outcome = pingOpenAiCompatible(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-dead", "sk-good"),
        )

        assertIs<Outcome.Ok<String>>(outcome)
        assertEquals(listOf("Bearer sk-dead", "Bearer sk-good"), seen)
    }

    @Test
    fun pingReturnsAuthErrorWhenEveryKeyFails() = pingTest {
        val engine = MockEngine {
            respond("""{"error":"invalid key"}""", HttpStatusCode.Unauthorized)
        }

        val outcome = pingOpenAiCompatible(KtorTranslationHttpClient(HttpClient(engine)), config("sk-dead"))

        assertEquals(ProviderId.OPENAI_COMPATIBLE, assertIs<TranslationError.Auth>(assertIs<Outcome.Err>(outcome).error).provider)
    }

    @Test
    fun pingRejectsNonCompletionSuccessBody() = pingTest {
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Get) {
                respond("not found", HttpStatusCode.NotFound)
            } else {
                respond("<html>captive portal</html>", HttpStatusCode.OK)
            }
        }

        val outcome = pingOpenAiCompatible(KtorTranslationHttpClient(HttpClient(engine)), config())

        assertIs<TranslationError.InvalidResponse>(assertIs<Outcome.Err>(outcome).error)
    }

    @Test
    fun pingRedactsBodyFromBadRequest() = pingTest {
        val engine = MockEngine {
            respond(
                """{"error":"bad request sk-secret at https://internal.example/v1?token=abc"}""",
                HttpStatusCode.BadRequest,
                json,
            )
        }

        val outcome = pingOpenAiCompatible(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-one"),
        )

        val error = assertIs<TranslationError.InvalidRequest>(assertIs<Outcome.Err>(outcome).error)
        assertEquals("HTTP 400", error.message)
        assertFalse(error.message.contains("sk-secret"))
        assertFalse(error.message.contains("internal.example"))
    }

    @Test
    fun pingRedactsExceptionMessageFromTransportFailure() = pingTest {
        val engine = MockEngine {
            throw RuntimeException("connect sk-secret https://internal.example/v1?token=abc failed")
        }

        val outcome = pingOpenAiCompatible(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-one"),
        )

        val error = assertIs<TranslationError.Network>(assertIs<Outcome.Err>(outcome).error)
        assertEquals("request failed", error.message)
        assertFalse(error.message.orEmpty().contains("sk-secret"))
        assertFalse(error.message.orEmpty().contains("internal.example"))
    }
}

private fun pingTest(block: suspend CoroutineScope.() -> Unit) = runTest {
    withContext(Dispatchers.Default) { block() }
}
