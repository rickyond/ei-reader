package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.CompatibleProfile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderKeysVaultTest {

    private val pass = "correct-horse".toCharArray()

    @After
    fun clearKeys() {
        AppSettings.googlePaKeys = ""
        AppSettings.geminiKeys = ""
        AppSettings.openAiKeys = ""
        AppSettings.openAiCompatibleKeys = ""
        AppSettings.anthropicKeys = ""
        AppSettings.deeplKeys = ""
        AppSettings.yandexCloudKeys = ""
        AppSettings.compatibleProfiles = emptyList()
        AppSettings.openAiBaseUrl = "https://api.openai.com"
        AppSettings.openAiModel = "gpt-4o-mini"
        AppSettings.geminiModel = "gemini-3.5-flash-lite"
        AppSettings.anthropicModel = "claude-sonnet-5-5"
        AppSettings.openAiCompatibleBaseUrl = ""
        AppSettings.openAiCompatibleModel = ""
        AppSettings.yandexCloudFolderId = ""
    }

    @Test
    fun `encrypt then decrypt round-trips every slot`() {
        val file = ProviderKeysFile(
            keys = mapOf("OPENAI" to "sk-a\nsk-b", "GEMINI" to "g-1"),
            profiles = mapOf("p1" to "local-key"),
            profileDetails = listOf(
                ProviderProfileRecord(
                    id = "p1",
                    name = "Local",
                    baseUrl = "http://192.168.1.7:11434",
                    model = "qwen3:8b",
                    keys = "local-key",
                    maxOutputTokens = 16_000,
                ),
            ),
            endpoints = ProviderEndpoints(
                openAiModel = "gpt-4o-mini",
                geminiModel = "gemini-3.5-flash-lite",
                yandexCloudFolderId = "folder-1",
            ),
        )

        val restored = decryptProviderKeys(encryptProviderKeys(file, pass), pass).getOrThrow()

        assertEquals(file, restored)
        assertEquals(16_000, restored.profileDetails.single().maxOutputTokens)
    }

    @Test
    fun `an older file is migrated on decrypt`() {
        val legacy = ProviderKeysFile(
            version = 0,
            keys = mapOf("OPENAI" to "sk-a"),
            profiles = mapOf("p1" to "k1", "" to "orphan"),
            profileDetails = listOf(
                ProviderProfileRecord(
                    id = "p1",
                    baseUrl = "  https://a.example/v1 ",
                    timeoutSeconds = 99_999,
                    chunkConcurrency = 99,
                ),
                // A hand-edited file can repeat an id; the first record wins.
                ProviderProfileRecord(id = "p1", baseUrl = "https://dupe.example/v1"),
                ProviderProfileRecord(id = " ", baseUrl = "https://blank-id.example/v1"),
            ),
        )

        val restored = decryptProviderKeys(encryptProviderKeys(legacy, pass), pass).getOrThrow()

        assertEquals(ProviderKeysFormatVersion, restored.version)
        assertEquals(mapOf("p1" to "k1"), restored.profiles)
        val record = restored.profileDetails.single()
        assertEquals("p1", record.id)
        assertEquals("https://a.example/v1", record.baseUrl)
        assertEquals(900, record.timeoutSeconds)
        assertEquals(32, record.chunkConcurrency)
        assertEquals(0, record.maxAttempts)
    }

    @Test
    fun `encrypted body never contains a key or a provider name`() {
        val secret = "sk-do-not-leak-me"
        val text = encryptProviderKeys(ProviderKeysFile(keys = mapOf("OPENAI" to secret)), pass)

        assertFalse(text.contains(secret))
        assertFalse(text.contains("OPENAI"))
        assertFalse(text.contains("sk-do-not-leak-me".take(6)))
    }

    @Test
    fun `wrong passphrase fails without returning data`() {
        val text = encryptProviderKeys(ProviderKeysFile(keys = mapOf("OPENAI" to "sk-a")), pass)

        assertTrue(decryptProviderKeys(text, "wrong-pass".toCharArray()).isFailure)
    }

    @Test
    fun `plaintext or foreign json is rejected`() {
        val plain = """{"version":1,"keys":{"OPENAI":"sk-a"},"profiles":{}}"""

        assertTrue(decryptProviderKeys(plain, pass).isFailure)
    }

    @Test
    fun `tampered ciphertext is rejected`() {
        val text = encryptProviderKeys(ProviderKeysFile(keys = mapOf("OPENAI" to "sk-a")), pass)
        val flipped = text.replace("\"data\":\"", "\"data\":\"A")

        assertTrue(decryptProviderKeys(flipped, pass).isFailure)
    }

    @Test
    fun `short passphrase is refused on export`() {
        assertTrue(
            runCatching {
                encryptProviderKeys(ProviderKeysFile(), "short".toCharArray())
            }.isFailure,
        )
    }

    @Test
    fun `collect drops empty slots and apply fills only what the file mentions`() {
        AppSettings.googlePaKeys = ""
        AppSettings.openAiKeys = "sk-existing"
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", baseUrl = "https://a", keys = "keep-me"),
            CompatibleProfile(id = "p2", baseUrl = "https://b", keys = ""),
        )

        val collected = collectProviderKeys()
        assertEquals(setOf("OPENAI"), collected.keys.keys)
        assertEquals(setOf("p1"), collected.profiles.keys)

        val applied = applyProviderKeys(
            ProviderKeysFile(
                keys = mapOf("GEMINI" to "g-new", "OPENAI_COMPATIBLE" to ""),
                profiles = mapOf("p2" to "p2-key", "p9" to "unknown"),
            ),
        )

        // Gemini plus the matched profile p2; the blank slot and unknown id skip.
        assertEquals(2, applied)
        assertEquals("g-new", AppSettings.geminiKeys)
        assertEquals("sk-existing", AppSettings.openAiKeys)
        assertEquals("keep-me", AppSettings.compatibleProfiles.first { it.id == "p1" }.keys)
        assertEquals("p2-key", AppSettings.compatibleProfiles.first { it.id == "p2" }.keys)
    }

    @Test
    fun `clear blanks every key but keeps profiles endpoints and models`() {
        AppSettings.openAiKeys = "sk-a"
        AppSettings.deeplKeys = "dl-a"
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(
                id = "p1",
                name = "Gateway",
                baseUrl = "https://gateway.example/v1",
                model = "free/model",
                keys = "k1\nk2",
            ),
            CompatibleProfile(id = "p2", baseUrl = "https://b", model = "m2"),
        )

        val cleared = clearProviderKeys()

        assertEquals(3, cleared)
        assertEquals("", AppSettings.openAiKeys)
        assertEquals("", AppSettings.deeplKeys)
        val profiles = AppSettings.compatibleProfiles
        assertEquals(2, profiles.size)
        assertTrue(profiles.all { it.keys.isEmpty() })
        assertEquals("https://gateway.example/v1", profiles.first().baseUrl)
        assertEquals("free/model", profiles.first().model)
        assertEquals(0, providerKeysCount())
    }

    @Test
    fun `providerKeysCount sums configured providers and profiles`() {
        AppSettings.openAiKeys = "sk-a"
        AppSettings.compatibleProfiles = listOf(CompatibleProfile(id = "p1", keys = "k"))

        assertEquals(2, providerKeysCount())
        assertEquals(2, providerKeyCount())
    }

    @Test
    fun `providerKeyCount sums every key per provider and profile`() {
        AppSettings.openAiKeys = "sk-a\nsk-b\nsk-a\n\n"
        AppSettings.deeplKeys = "d1"
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", keys = "k1\nk2"),
            CompatibleProfile(id = "p2", keys = "k3"),
        )

        assertEquals(4, providerKeysCount())
        assertEquals(6, providerKeyCount())
    }

    @Test
    fun `collect carries endpoint and model so a reinstall needs no retyping`() {
        AppSettings.openAiBaseUrl = "https://gateway.example"
        AppSettings.openAiModel = "gpt-4o-mini"
        AppSettings.geminiModel = "gemini-3.5-flash-lite"
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(
                id = "p1",
                name = "Gateway",
                baseUrl = "https://gateway.example/v1",
                model = "some/model:free",
                keys = "sk-1",
            ),
        )

        val file = collectProviderKeys()

        assertEquals("https://gateway.example", file.endpoints.openAiBaseUrl)
        assertEquals("gpt-4o-mini", file.endpoints.openAiModel)
        assertEquals("gemini-3.5-flash-lite", file.endpoints.geminiModel)
        assertEquals("https://gateway.example/v1", file.profileDetails.single().baseUrl)
        assertEquals("some/model:free", file.profileDetails.single().model)
    }

    @Test
    fun `import restores endpoint model and creates a profile this device does not have`() {
        val file = ProviderKeysFile(
            keys = mapOf("ANTHROPIC" to "sk-ant"),
            profileDetails = listOf(
                ProviderProfileRecord(
                    id = "p1",
                    name = "Slow free gateway",
                    baseUrl = "https://slow.example/v1",
                    model = "free/model",
                    keys = "sk-free",
                ),
            ),
            endpoints = ProviderEndpoints(anthropicModel = "claude-sonnet-5-5"),
        )

        val applied = applyProviderKeys(file)

        assertEquals(2, applied)
        assertEquals("sk-ant", AppSettings.anthropicKeys)
        assertEquals("claude-sonnet-5-5", AppSettings.anthropicModel)
        val profile = AppSettings.compatibleProfiles.single()
        assertEquals("Slow free gateway", profile.name)
        assertEquals("https://slow.example/v1", profile.baseUrl)
        assertEquals("free/model", profile.model)
        assertEquals("sk-free", profile.keys)
    }

    @Test
    fun `import keeps both profiles when the file reuses an id for another endpoint`() {
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(
                id = "p1",
                name = "Mine",
                baseUrl = "https://mine.example/v1",
                model = "mine/model",
                keys = "mine-key",
            ),
        )

        val applied = applyProviderKeys(
            ProviderKeysFile(
                // The shared legacy map carries the same id; it belongs to the
                // other gateway and must not be written onto the local profile.
                profiles = mapOf("p1" to "their-key"),
                profileDetails = listOf(
                    ProviderProfileRecord(
                        id = "p1",
                        name = "Their gateway",
                        baseUrl = "https://theirs.example/v1",
                        model = "their/model",
                        keys = "their-key",
                    ),
                ),
            ),
        )

        assertEquals(1, applied)
        val profiles = AppSettings.compatibleProfiles
        assertEquals(2, profiles.size)
        val mine = profiles.first { it.id == "p1" }
        assertEquals("Mine", mine.name)
        assertEquals("https://mine.example/v1", mine.baseUrl)
        assertEquals("mine-key", mine.keys)
        val theirs = profiles.first { it.id != "p1" }
        assertEquals("p2", theirs.id)
        assertEquals("Their gateway", theirs.name)
        assertEquals("their-key", theirs.keys)
    }

    @Test
    fun `import patches a profile whose baseUrl only differs in case or spacing`() {
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", baseUrl = "https://Same.Example/v1", model = "old"),
        )

        val applied = applyProviderKeys(
            ProviderKeysFile(
                profileDetails = listOf(
                    ProviderProfileRecord(
                        id = "p1",
                        baseUrl = "  https://same.example/v1  ",
                        model = "new/model",
                        keys = "new-key",
                    ),
                ),
            ),
        )

        assertEquals(1, applied)
        val profile = AppSettings.compatibleProfiles.single()
        assertEquals("p1", profile.id)
        assertEquals("new/model", profile.model)
        assertEquals("new-key", profile.keys)
    }

    @Test
    fun `import keeps the stored model when the file leaves it blank`() {
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", baseUrl = "https://a", model = "keep/model", keys = "old"),
        )

        applyProviderKeys(
            ProviderKeysFile(
                profileDetails = listOf(ProviderProfileRecord(id = "p1", keys = "new")),
            ),
        )

        assertEquals("keep/model", AppSettings.compatibleProfiles.single().model)
        assertEquals("https://a", AppSettings.compatibleProfiles.single().baseUrl)
        assertEquals("new", AppSettings.compatibleProfiles.single().keys)
    }
}
