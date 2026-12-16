package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.CompatibleProfile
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
    }

    @Test
    fun `encrypt then decrypt round-trips every slot`() {
        val file = ProviderKeysFile(
            keys = mapOf("OPENAI" to "sk-a\nsk-b", "GEMINI" to "g-1"),
            profiles = mapOf("p1" to "local-key"),
        )

        val restored = decryptProviderKeys(encryptProviderKeys(file, pass), pass).getOrThrow()

        assertEquals(file, restored)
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
    fun `providerKeysCount sums configured providers and profiles`() {
        AppSettings.openAiKeys = "sk-a"
        AppSettings.compatibleProfiles = listOf(CompatibleProfile(id = "p1", keys = "k"))

        assertEquals(2, providerKeysCount())
    }
}
