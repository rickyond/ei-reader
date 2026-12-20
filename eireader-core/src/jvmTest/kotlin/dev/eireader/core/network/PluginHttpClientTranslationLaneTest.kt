package dev.eireader.core.network

import com.sun.net.httpserver.HttpServer
import dev.eireader.core.api.ContentType
import dev.eireader.core.api.PluginMetadata
import dev.eireader.core.host.FakeCookieStore
import dev.eireader.core.host.FakeSystemInfo
import dev.eireader.core.host.RecordingLogger
import dev.eireader.core.network.cf.CfOptions
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// Translation lane regression: the client-wide 10s socket timeout and the 3s
// GET retry ladder must not apply to provider requests whose own deadline
// (config.timeout, up to 900s) is longer. Slow LLM replies used to surface as
// "Socket timeout" before the provider timeout could fire.
class PluginHttpClientTranslationLaneTest {
    private val metadata = PluginMetadata(
        id = "translation",
        name = "Translation",
        baseUrl = "https://example.com",
        contentType = ContentType.NOVEL,
        language = "en",
        api = 1,
        version = "1.0.0",
        sha256 = "",
        cfOptions = CfOptions(statuses = listOf(403, 429)),
    )

    @Test
    fun transportRetriesOffFailsFastOnGet() = runBlocking {
        var calls = 0
        val engine = MockEngine {
            calls++
            throw IOException("connection reset")
        }
        val client = PluginHttpClient(
            metadata = metadata,
            systemInfo = FakeSystemInfo(),
            cookieStore = FakeCookieStore(),
            logger = RecordingLogger(),
            engine = engine,
            transportRetries = false,
        )

        assertFailsWith<IOException> {
            client.get("translation", "https://example.com/x")
        }
        assertEquals(1, calls)
        client.close()
    }

    @Test
    fun raisedSocketTimeoutLetsASlowPostAnswer() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/slow") { exchange ->
            Thread.sleep(400)
            val body = "slow reply".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        val url = "http://127.0.0.1:${server.address.port}/slow"
        try {
            val short = PluginHttpClient(
                metadata = metadata,
                systemInfo = FakeSystemInfo(),
                cookieStore = FakeCookieStore(),
                logger = RecordingLogger(),
                engine = createEngine(),
                socketTimeoutMs = 100,
                transportRetries = false,
            )
            assertFails {
                short.post("translation", url, "{}", contentType = "application/json")
            }
            short.close()

            val long = PluginHttpClient(
                metadata = metadata,
                systemInfo = FakeSystemInfo(),
                cookieStore = FakeCookieStore(),
                logger = RecordingLogger(),
                engine = createEngine(),
                socketTimeoutMs = 5_000,
                transportRetries = false,
            )
            val response = long.post("translation", url, "{}", contentType = "application/json")
            assertEquals(HttpStatusCode.OK, response.status)
            assertTrue("slow reply" in response.bodyAsText())
            long.close()
        } finally {
            server.stop(0)
        }
    }
}
