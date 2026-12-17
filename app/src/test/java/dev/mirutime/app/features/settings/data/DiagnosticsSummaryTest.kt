package dev.mirutime.app.features.settings.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsSummaryTest {

    @Test
    fun `host keeps only the authority`() {
        assertEquals("llm.test", hostOf("https://llm.test/v1"))
        assertEquals("127.0.0.1:11434", hostOf("http://127.0.0.1:11434"))
        // Credentials embedded in the url must not survive.
        assertEquals("gateway.test", hostOf("https://user:pass@gateway.test/v1"))
        // A baseUrl whose path was dropped still leaks a query key if the
        // query is kept; only host:port may leave the device.
        assertEquals("gateway.test", hostOf("https://gateway.test?key=sk-secret"))
        assertEquals("gateway.test:8443", hostOf("https://gateway.test:8443/v1?api_key=x#f"))
        assertEquals("-", hostOf(""))
        assertEquals("bare.test", hostOf("bare.test"))
    }

    @Test
    fun `header describes the build and the translation setup without keys`() {
        val settings = PersistedSettings(
            provider = "OPENAI_COMPATIBLE",
            globalSource = "en",
            globalTarget = "id",
            translationGlobalMode = true,
            timeoutSeconds = 240,
            maxAttempts = 4,
            maxCharsPerRequest = 3_000,
            maxOutputTokens = 2_048,
            chunkConcurrency = 2,
            openAiCompatibleKeys = "sk-live-must-not-appear",
            compatibleProfileId = "p2",
            compatibleProfiles = listOf(
                CompatibleProfile(
                    id = "p2",
                    name = "Gateway",
                    baseUrl = "https://user:secret@llm.test/v1",
                    model = "free-model",
                    keys = "sk-profile-must-not-appear",
                    timeoutSeconds = 300,
                    maxAttempts = 8,
                    maxCharsPerRequest = 2_000,
                    chunkConcurrency = 1,
                    maxOutputTokens = 4_096,
                ),
            ),
        )

        val header = diagnosticsHeader(
            version = "0.1.19-debug",
            buildType = "plainDebug",
            commit = "abc1234",
            device = "Pixel 7",
            androidSdk = 34,
            locale = "in",
            settings = settings,
        )

        assertTrue(header.contains("version=0.1.19-debug"))
        assertTrue(header.contains("device=Pixel 7 android=34 locale=in"))
        assertTrue(header.contains("provider=OPENAI_COMPATIBLE source=en target=id"))
        assertTrue(header.contains("timeout=240s attempts=4"))
        assertTrue(header.contains("active=p2"))
        // The profile row explains the real limits an active profile overrides.
        assertTrue(header.contains("host=llm.test model=free-model timeout=300 attempts=8"))
        assertFalse(header.contains("must-not-appear"))
        assertFalse(header.contains("secret@"))
    }
}
