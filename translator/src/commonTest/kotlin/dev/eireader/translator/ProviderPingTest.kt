package dev.eireader.translator

import dev.eireader.core.api.Outcome
import dev.eireader.translator.internal.KtorTranslationHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.Headers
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
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ProviderPingTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    private fun config(vararg keys: String) = TranslationProviderConfig(
        provider = ProviderId.OPENAI_COMPATIBLE,
        apiKeys = keys.toList(),
        model = "test-model",
        baseUrl = "https://test/v1",
        timeout = 120.seconds,
    )

    @Test
    fun pingReturnsTranslatedText() = pingTest {
        var method = HttpMethod.Get
        var sent = ""
        val engine = MockEngine { request ->
            method = request.method
            sent = request.body.toByteArray().decodeToString()
            respond(
                """{"choices":[{"message":{"content":"{\"translations\":[{\"id\":\"ping\",\"text\":\"Halo\"}]}"}}]}""",
                HttpStatusCode.OK,
                json,
            )
        }

        val outcome = pingProvider(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-one"),
            sample = "Hello",
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )

        assertEquals("Halo", assertIs<Outcome.Ok<String>>(outcome).value)
        assertEquals(HttpMethod.Post, method)
        assertTrue(sent.contains("Hello"))
    }

    @Test
    fun pingForwardsProviderError() = pingTest {
        val engine = MockEngine {
            respond("""{"error":"invalid key"}""", HttpStatusCode.Unauthorized, json)
        }

        val outcome = pingProvider(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-dead"),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )

        val error = assertIs<TranslationError.Auth>(assertIs<Outcome.Err>(outcome).error)
        assertEquals(ProviderId.OPENAI_COMPATIBLE, error.provider)
    }

    @Test
    fun pingWithEmptyKeysFailsSoftlyAndRejectsBlankSample() = pingTest {
        var requests = 0
        val engine = MockEngine {
            requests++
            respond(
                """{"choices":[{"message":{"content":"{\"translations\":[{\"id\":\"ping\",\"text\":\"Hai\"}]}"}}]}""",
                HttpStatusCode.OK,
                json,
            )
        }
        val http = KtorTranslationHttpClient(HttpClient(engine))

        val noKey = pingProvider(
            http,
            config(),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )
        assertEquals(ProviderId.OPENAI_COMPATIBLE, assertIs<TranslationError.Auth>(assertIs<Outcome.Err>(noKey).error).provider)
        assertEquals(0, requests)

        val blank = pingProvider(
            http,
            config("sk-one"),
            sample = "   ",
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )
        assertIs<TranslationError.InvalidRequest>(assertIs<Outcome.Err>(blank).error)
        assertEquals(0, requests)
    }

    @Test
    fun pingHidesRawNetworkExceptionMessage() = pingTest {
        val engine = MockEngine {
            throw RuntimeException("connect https://internal.example/host?token=secret failed")
        }

        val outcome = pingProvider(
            KtorTranslationHttpClient(HttpClient(engine)),
            config("sk-one").copy(maxAttempts = 1),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )

        val error = assertIs<TranslationError.Network>(assertIs<Outcome.Err>(outcome).error)
        assertEquals(ProviderId.OPENAI_COMPATIBLE, error.provider)
        assertEquals("request failed", error.message)
    }

    @Test
    fun pingSanitizesProviderBodiesOnHttpErrors() = pingTest {
        val authEngine = MockEngine {
            respond(
                """{"error":"bad key sk-secret at https://internal.example/v1?token=abc"}""",
                HttpStatusCode.Unauthorized,
                json,
            )
        }
        val authOutcome = pingProvider(
            KtorTranslationHttpClient(HttpClient(authEngine)),
            config("sk-one").copy(maxAttempts = 1),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )
        val auth = assertIs<TranslationError.Auth>(assertIs<Outcome.Err>(authOutcome).error)
        assertEquals("authentication failed", auth.message)

        val serverEngine = MockEngine {
            respond(
                """<html>500 at https://internal.example/v1?token=abc</html>""",
                HttpStatusCode.InternalServerError,
                headersOf(HttpHeaders.ContentType, "text/html"),
            )
        }
        val serverOutcome = pingProvider(
            KtorTranslationHttpClient(HttpClient(serverEngine)),
            config("sk-one").copy(maxAttempts = 1),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )
        val server = assertIs<TranslationError.Server>(assertIs<Outcome.Err>(serverOutcome).error)
        assertEquals(500, server.status)
        assertEquals("request failed", server.message)
        assertTrue(!server.message.orEmpty().contains("internal.example"))
    }

    @Test
    fun pingSanitizesEveryTypedFailureWithoutLeakingSecrets() = pingTest {
        suspend fun pingFor(
            status: HttpStatusCode,
            body: String,
            headers: Headers = json,
        ): TranslationError {
            val engine = MockEngine { respond(body, status, headers) }
            val outcome = pingProvider(
                KtorTranslationHttpClient(HttpClient(engine)),
                config("sk-one").copy(maxAttempts = 1),
                source = LanguageCode.parse("en"),
                target = LanguageCode.parse("id"),
            )
            return assertIs<TranslationError>(assertIs<Outcome.Err>(outcome).error)
        }

        fun assertClean(name: String, text: String?) {
            val value = text.orEmpty()
            assertTrue(!value.contains("sk-secret"), "$name leaked key: $value")
            assertTrue(!value.contains("internal.example"), "$name leaked url: $value")
        }

        val cases = listOf(
            PingFailureCase(
                name = "quota",
                status = HttpStatusCode.TooManyRequests,
                body = """{"error":{"code":"insufficient_quota","message":"sk-secret https://internal.example/q"}}""",
                headers = json,
                verify = { error ->
                    val quota = assertIs<TranslationError.Quota>(error)
                    assertEquals("quota exceeded", quota.message)
                    assertClean("quota", quota.message)
                },
            ),
            PingFailureCase(
                name = "rate-limited",
                status = HttpStatusCode.TooManyRequests,
                body = "sk-secret https://internal.example/r",
                headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/json"),
                    HttpHeaders.RetryAfter to listOf("7"),
                ),
                verify = { error ->
                    val rateLimited = assertIs<TranslationError.RateLimited>(error)
                    assertEquals("rate limited", rateLimited.message)
                    assertEquals(7.seconds, rateLimited.retryAfter)
                    assertClean("rate-limited", rateLimited.message)
                },
            ),
            PingFailureCase(
                name = "content-blocked",
                status = HttpStatusCode.OK,
                body = """{"choices":[{"finish_reason":"content_filter","message":{"content":"sk-secret https://internal.example/c"}}]}""",
                headers = json,
                verify = { error ->
                    val blocked = assertIs<TranslationError.ContentBlocked>(error)
                    assertEquals("content blocked", blocked.finishReason)
                    assertClean("content-blocked", blocked.finishReason)
                },
            ),
            PingFailureCase(
                name = "invalid-request",
                status = HttpStatusCode.BadRequest,
                body = """{"error":{"message":"sk-secret https://internal.example/b"}}""",
                headers = json,
                verify = { error ->
                    val badRequest = assertIs<TranslationError.InvalidRequest>(error)
                    assertEquals("invalid request", badRequest.message)
                    assertClean("invalid-request", badRequest.message)
                },
            ),
            PingFailureCase(
                name = "invalid-response",
                status = HttpStatusCode.OK,
                body = """{"error":"sk-secret https://internal.example/i"}""",
                headers = json,
                verify = { error ->
                    val badResponse = assertIs<TranslationError.InvalidResponse>(error)
                    assertEquals("invalid response", badResponse.message)
                    assertClean("invalid-response", badResponse.message)
                },
            ),
        )

        for (case in cases) {
            case.verify(pingFor(case.status, case.body, case.headers))
        }
    }
}

private data class PingFailureCase(
    val name: String,
    val status: HttpStatusCode,
    val body: String,
    val headers: Headers,
    val verify: (TranslationError) -> Unit,
)

private fun pingTest(block: suspend CoroutineScope.() -> Unit) = runTest {
    withContext(Dispatchers.Default) { block() }
}
