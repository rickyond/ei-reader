package dev.eireader.translator.internal

import dev.eireader.translator.KeyRotationMode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationFailure
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class KeyedHttpExecutorTest {

    @Test
    fun `transport preflight failure is not retried as a network error`() = runTest {
        var calls = 0
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 3,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<HttpResponse>(
                request = {
                    calls++
                    throw TranslationFailure(
                        TranslationError.LocalNetworkRequired(ProviderId.OPENAI_COMPATIBLE),
                        preflight = true,
                    )
                },
                parse = { error("unreachable") },
            )
        }

        assertEquals(1, calls)
        assertIs<TranslationError.LocalNetworkRequired>(failure.error)
    }

    @Test
    fun `provider timeout still follows the retry ladder`() = runTest {
        var calls = 0
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI,
            maxAttempts = 3,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<HttpResponse>(
                request = {
                    calls++
                    throw TranslationFailure(TranslationError.Network(ProviderId.OPENAI, "timed out"))
                },
                parse = { error("unreachable") },
            )
        }

        assertEquals(3, calls)
        assertIs<TranslationError.Network>(failure.error)
    }

    @Test
    fun `a timed-out chunk goes back to the caller instead of being resent`() = runTest {
        var calls = 0
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 3,
            retryTimeout = false,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<HttpResponse>(
                request = {
                    calls++
                    throw TranslationFailure(
                        TranslationError.Network(ProviderId.OPENAI_COMPATIBLE, "request timed out"),
                        timedOut = true,
                    )
                },
                parse = { error("unreachable") },
            )
        }

        assertEquals(1, calls)
        assertTrue(failure.timedOut)
        assertIs<TranslationError.Network>(failure.error)
    }

    @Test
    fun `a single rejected key is retried instead of parked for an hour`() = runTest {
        var calls = 0
        val client = HttpClient(
            MockEngine {
                calls++
                respond("""{"error":{"code":"invalid_api_key"}}""", status = HttpStatusCode.Unauthorized)
            },
        )
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("only")),
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 3,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<Unit>(
                request = { client.get("https://test/") },
                parse = { error("unreachable") },
            )
        }

        assertEquals(3, calls)
        assertIs<TranslationError.Auth>(failure.error)
    }

    @Test
    fun `failover keeps using the backup key after a 429 without Retry-After`() = runTest {
        val time = TestTimeSource()
        val keys = KeyRotator(
            listOf("key-a", "key-b"),
            timeSource = time,
            mode = KeyRotationMode.FAILOVER,
        )
        val used = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                val key = request.url.encodedPath.trimStart('/')
                used += key
                if (key == "key-a") {
                    respond("rate limited", status = HttpStatusCode.TooManyRequests)
                } else {
                    respond("ok")
                }
            },
        )
        val executor = KeyedHttpExecutor(
            keys = keys,
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 2,
        )
        suspend fun run() {
            executor.execute<Unit>(
                request = { key -> client.get("https://test/$key") },
                parse = { },
            )
        }

        run()
        // Well past the old 250ms backoff, still inside the failover cooldown.
        time += 10.seconds
        run()

        assertEquals(listOf("key-a", "key-b", "key-b"), used)
    }

    @Test
    fun `truncated parse is not retried when the caller bisects`() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { respond("ok") })
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.GOOGLE_PA,
            maxAttempts = 3,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<Unit>(
                request = {
                    calls++
                    client.get("https://test/")
                },
                parse = {
                    throw TranslationFailure(TranslationError.Truncated(ProviderId.GOOGLE_PA, 2, 1))
                },
                retryTruncated = false,
            )
        }

        assertEquals(1, calls)
        assertIs<TranslationError.Truncated>(failure.error)
    }

    @Test
    fun `truncated parse keeps the retry ladder by default`() = runTest {
        var calls = 0
        val client = HttpClient(MockEngine { respond("ok") })
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI,
            maxAttempts = 3,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<Unit>(
                request = {
                    calls++
                    client.get("https://test/")
                },
                parse = {
                    throw TranslationFailure(TranslationError.Truncated(ProviderId.OPENAI, 2, 1))
                },
            )
        }

        assertEquals(3, calls)
        assertIs<TranslationError.Truncated>(failure.error)
    }

    @Test
    fun `failure detail redacts secrets tokens and urls on one line`() {
        val detail = failureDetail(
            """{"error":{"message":"bad key sk-secret\n Bearer abc.def token=xyz at https://internal.example/v1?token=q"}}""",
        )

        assertTrue(detail.contains("[redacted]"), detail)
        assertTrue(detail.contains("[url]"), detail)
        assertFalse(detail.contains("sk-secret"), detail)
        assertFalse(detail.contains("abc.def"), detail)
        assertFalse(detail.contains("token=xyz"), detail)
        assertFalse(detail.contains("internal.example"), detail)
        assertFalse(detail.contains("\n"), detail)
        assertTrue(detail.length <= 200, detail)

        val jsonDetail = failureDetail(
            """{"error":{"message":"bad \"api_key\":\"json-secret\""}}""",
        )
        assertFalse(jsonDetail.contains("json-secret"), jsonDetail)
    }

    @Test
    fun `http error message drops secrets from the response body`() = runTest {
        val client = HttpClient(
            MockEngine {
                respond(
                    """{"error":{"message":"bad sk-secret at https://internal.example/v1"}}""",
                    status = HttpStatusCode.BadRequest,
                )
            },
        )
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 1,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<Unit>(
                request = { client.get("https://test/") },
                parse = { },
            )
        }

        val error = assertIs<TranslationError.InvalidRequest>(failure.error)
        assertFalse(error.message.contains("sk-secret"), error.message)
        assertFalse(error.message.contains("internal.example"), error.message)
    }

    @Test
    fun `transport exception message is replaced with a fixed one`() = runTest {
        val executor = KeyedHttpExecutor(
            keys = KeyRotator(listOf("key")),
            provider = ProviderId.OPENAI_COMPATIBLE,
            maxAttempts = 1,
        )

        val failure = assertFailsWith<TranslationFailure> {
            executor.execute<Unit>(
                request = {
                    throw RuntimeException("failed https://internal.example/v1 sk-secret")
                },
                parse = { },
            )
        }

        val error = assertIs<TranslationError.Network>(failure.error)
        assertEquals("request failed", error.message)
        assertFalse(error.message.orEmpty().contains("sk-secret"))
        assertFalse(error.message.orEmpty().contains("internal.example"))
    }
}
