package dev.eireader.app.features.translation.data

import dev.eireader.app.di.resolveProbePair
import dev.eireader.app.features.settings.data.CompatibleProfile
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.data.TranslationPair
import dev.eireader.translator.KeyRotationMode
import dev.eireader.translator.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class TranslationConfigResolverTest {

    private fun configs(snapshot: TranslationSettingsSnapshot = TranslationSettingsSnapshot()) =
        resolveProviderConfigs(snapshot)

    private fun config(
        provider: ProviderId,
        snapshot: TranslationSettingsSnapshot = TranslationSettingsSnapshot(),
    ) = configs(snapshot).first { it.provider == provider }

    @Test
    fun `all ten providers are mapped exactly once`() {
        assertEquals(ProviderId.entries.toList(), configs().map { it.provider })
    }

    @Test
    fun `api keys are trimmed deduplicated and blank lines dropped`() {
        val google = config(
            ProviderId.GOOGLE_PA,
            TranslationSettingsSnapshot(googlePaKeys = " key-a \n\nkey-b\n key-a \n"),
        )

        assertEquals(listOf("key-a", "key-b"), google.apiKeys)
        assertTrue(config(ProviderId.GOOGLE_FREE).apiKeys.isEmpty())
        assertTrue(config(ProviderId.YANDEX_FREE).apiKeys.isEmpty())
    }

    @Test
    fun `key rotation follows the round robin setting`() {
        val defaults = configs(TranslationSettingsSnapshot())
        assertTrue(defaults.all { it.keyRotation == KeyRotationMode.ROUND_ROBIN })

        val failover = configs(TranslationSettingsSnapshot(keyRoundRobin = false, googlePaKeys = "a\nb"))
        assertTrue(failover.all { it.keyRotation == KeyRotationMode.FAILOVER })

        val compatible = resolveCompatibleProfileConfig(
            TranslationSettingsSnapshot(keyRoundRobin = false),
            CompatibleProfile(id = "p1", keys = "k1\nk2"),
        )
        assertEquals(listOf("k1", "k2"), compatible.apiKeys)
        assertEquals(KeyRotationMode.FAILOVER, compatible.keyRotation)
    }

    @Test
    fun `models and base urls follow settings`() {
        val snapshot = TranslationSettingsSnapshot(
            geminiModel = " gemini-test ",
            openAiKeys = "sk-openai",
            openAiModel = " gpt-test ",
            openAiBaseUrl = "",
            openAiCompatibleKeys = "sk-compat",
            openAiCompatibleModel = " ",
            openAiCompatibleBaseUrl = " https://llm.example/v1 ",
            anthropicModel = "claude-test",
            yandexCloudFolderId = " folder-1 ",
        )

        assertEquals("gemini-test", config(ProviderId.GEMINI, snapshot).model)
        assertEquals("gpt-test", config(ProviderId.OPENAI, snapshot).model)
        assertEquals("https://api.openai.com", config(ProviderId.OPENAI, snapshot).baseUrl)
        assertNull(config(ProviderId.OPENAI_COMPATIBLE, snapshot).model)
        assertEquals("https://llm.example/v1", config(ProviderId.OPENAI_COMPATIBLE, snapshot).baseUrl)
        assertEquals("claude-test", config(ProviderId.ANTHROPIC, snapshot).model)
        assertEquals("folder-1", config(ProviderId.YANDEX_CLOUD, snapshot).folderId)
    }

    @Test
    fun `zero limits map to contract defaults`() {
        val defaults = configs(TranslationSettingsSnapshot(maxOutputTokens = 0, maxCharsPerRequest = 0))
        assertTrue(defaults.all { it.maxOutputTokens == null })
        assertTrue(defaults.all { it.maxCharsPerRequest == null })

        val explicit = configs(TranslationSettingsSnapshot(maxOutputTokens = 1024, maxCharsPerRequest = 500))
        assertTrue(explicit.all { it.maxOutputTokens == 1024 })
        assertTrue(explicit.all { it.maxCharsPerRequest == 500 })
    }

    @Test
    fun `timeout and attempt count map to provider config`() {
        val gemini = config(
            ProviderId.GEMINI,
            TranslationSettingsSnapshot(timeoutSeconds = 45, maxAttempts = 3),
        )

        assertEquals(45.seconds, gemini.timeout)
        assertEquals(3, gemini.maxAttempts)
    }

    @Test
    fun `concurrency is clamped to provider limits`() {
        assertEquals(32, config(ProviderId.GOOGLE_PA, TranslationSettingsSnapshot(chunkConcurrency = 99)).chunkConcurrency)
        assertEquals(1, config(ProviderId.GOOGLE_FREE, TranslationSettingsSnapshot(chunkConcurrency = 0)).chunkConcurrency)
        assertEquals(16, config(ProviderId.YANDEX_PA, TranslationSettingsSnapshot(chunkConcurrency = 32)).chunkConcurrency)
        assertEquals(1, config(ProviderId.YANDEX_PA, TranslationSettingsSnapshot(chunkConcurrency = 0)).chunkConcurrency)
    }

    @Test
    fun `json schema stays off`() {
        assertTrue(configs().none { it.useJsonSchema })
    }

    @Test
    fun `active compatible profile overrides the legacy endpoint`() {
        val snapshot = TranslationSettingsSnapshot(
            openAiCompatibleKeys = "legacy-key",
            openAiCompatibleModel = "legacy-model",
            openAiCompatibleBaseUrl = "https://legacy.example/v1",
            compatibleProfiles = listOf(
                CompatibleProfile(
                    id = "p1",
                    name = "Gateway",
                    baseUrl = "http://192.168.1.10:20128/v1",
                    model = "Free-Smart",
                    keys = "gw-key\n",
                ),
                CompatibleProfile(id = "p2", baseUrl = "https://other.example/v1", model = "other", keys = "other-key"),
            ),
            compatibleProfileId = "p1",
        )

        val compatible = config(ProviderId.OPENAI_COMPATIBLE, snapshot)
        assertEquals("http://192.168.1.10:20128/v1", compatible.baseUrl)
        assertEquals("Free-Smart", compatible.model)
        assertEquals(listOf("gw-key"), compatible.apiKeys)

        val second = config(
            ProviderId.OPENAI_COMPATIBLE,
            snapshot.copy(compatibleProfileId = "p2"),
        )
        assertEquals("https://other.example/v1", second.baseUrl)
        assertEquals(listOf("other-key"), second.apiKeys)
    }

    @Test
    fun `saved profiles never act as fallbacks for each other`() {
        val snapshot = TranslationSettingsSnapshot(
            compatibleProfiles = listOf(
                CompatibleProfile(id = "p1", name = "commandcode", baseUrl = "https://one/v1", model = "one", keys = "k1\nk1b"),
                CompatibleProfile(id = "p2", name = "token router", baseUrl = "https://two/v1", model = "two", keys = "k2"),
                CompatibleProfile(id = "p3", baseUrl = "https://three/v1", model = "three", keys = "k3"),
            ),
            compatibleProfileId = "p2",
        )

        val compatible = configs(snapshot).filter { it.provider == ProviderId.OPENAI_COMPATIBLE }

        // Only the active profile: keys rotate inside it, never onto p1/p3.
        assertEquals(1, compatible.size)
        assertEquals("https://two/v1", compatible.single().baseUrl)
        assertEquals(listOf("k2"), compatible.single().apiKeys)
    }

    @Test
    fun `without saved profiles the legacy compatible endpoint still works`() {
        val snapshot = TranslationSettingsSnapshot(
            openAiCompatibleKeys = "legacy-key",
            openAiCompatibleModel = "legacy-model",
            openAiCompatibleBaseUrl = "https://legacy.example/v1",
        )

        val compatible = config(ProviderId.OPENAI_COMPATIBLE, snapshot)
        assertEquals("https://legacy.example/v1", compatible.baseUrl)
        assertEquals("legacy-model", compatible.model)
    }

    @Test
    fun `profile limits win over the global ones and zero inherits them`() {
        val slow = CompatibleProfile(
            id = "p1",
            baseUrl = "https://slow.example/v1",
            model = "free/model",
            keys = "k",
            timeoutSeconds = 600,
            maxAttempts = 4,
            maxCharsPerRequest = 1500,
            chunkConcurrency = 1,
            maxOutputTokens = 1024,
        )
        val inherits = CompatibleProfile(id = "p2", baseUrl = "https://fast.example/v1", keys = "k2")
        val snapshot = TranslationSettingsSnapshot(
            timeoutSeconds = 45,
            maxAttempts = 2,
            maxCharsPerRequest = 700,
            chunkConcurrency = 3,
            compatibleProfiles = listOf(slow, inherits),
            compatibleProfileId = "p1",
        )

        val slowConfig = config(ProviderId.OPENAI_COMPATIBLE, snapshot)
        assertEquals(600.seconds, slowConfig.timeout)
        assertEquals(4, slowConfig.maxAttempts)
        assertEquals(1500, slowConfig.maxCharsPerRequest)
        assertEquals(1, slowConfig.chunkConcurrency)
        assertEquals(1024, slowConfig.maxOutputTokens)

        val fast = config(
            ProviderId.OPENAI_COMPATIBLE,
            snapshot.copy(compatibleProfileId = "p2"),
        )
        assertEquals(45.seconds, fast.timeout)
        assertEquals(2, fast.maxAttempts)
        assertEquals(700, fast.maxCharsPerRequest)
        assertEquals(3, fast.chunkConcurrency)
        assertNull(fast.maxOutputTokens)
    }

    @Test
    fun `profile config reuses the shared limits`() {
        val snapshot = TranslationSettingsSnapshot(
            timeoutSeconds = 45,
            maxAttempts = 2,
            maxCharsPerRequest = 700,
            chunkConcurrency = 3,
        )
        val profile = CompatibleProfile(id = "p9", baseUrl = "https://x.example/v1", model = "m", keys = "k")

        val compatible = resolveCompatibleProfileConfig(snapshot, profile)
        assertEquals(45.seconds, compatible.timeout)
        assertEquals(2, compatible.maxAttempts)
        assertEquals(700, compatible.maxCharsPerRequest)
        assertEquals(3, compatible.chunkConcurrency)
        assertEquals(ProviderId.OPENAI_COMPATIBLE, compatible.provider)
    }

    @Test
    fun `enabled is an OR of novel plugin and global levels`() {
        assertFalse(resolveTranslationEnabled(null, null, globalEnabled = false))
        assertTrue(resolveTranslationEnabled(TranslationConfig(enabled = true), null, globalEnabled = false))
        assertTrue(resolveTranslationEnabled(null, TranslationConfig(enabled = true), globalEnabled = false))
        assertTrue(resolveTranslationEnabled(null, null, globalEnabled = true))
        assertFalse(
            resolveTranslationEnabled(
                TranslationConfig(enabled = false),
                TranslationConfig(enabled = false),
                globalEnabled = false,
            ),
        )
    }

    @Test
    fun `enabled novel pair wins over plugin and global`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = true, source = "fr", target = "de"),
            plugin = TranslationConfig(enabled = true, source = "ja", target = "ko"),
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("fr", "de"), pair)
    }

    @Test
    fun `disabled novel does not leak its pair`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = false, source = "fr", target = "de"),
            plugin = TranslationConfig(enabled = true, source = "ja", target = "ko"),
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("ja", "ko"), pair)
    }

    @Test
    fun `enabled plugin wins over global`() {
        val pair = resolveTranslationPair(
            novel = null,
            plugin = TranslationConfig(enabled = true, source = "ja", target = "ko"),
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("ja", "ko"), pair)
    }

    @Test
    fun `disabled plugin does not leak and global pair applies`() {
        val pair = resolveTranslationPair(
            novel = null,
            plugin = TranslationConfig(enabled = false, source = "ja", target = "ko"),
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("en", "ru"), pair)
    }

    @Test
    fun `global pair applies only when global translation is enabled`() {
        assertEquals(
            TranslationPair("en", "ru"),
            resolveTranslationPair(null, null, true, "en", "ru"),
        )
        assertEquals(
            TranslationPair("", ""),
            resolveTranslationPair(null, null, false, "en", "ru"),
        )
    }

    @Test
    fun `enabled novel without a pair uses the global languages when global mode is off`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = true),
            plugin = null,
            globalEnabled = false,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("en", "ru"), pair)
    }

    @Test
    fun `enabled plugin without a pair uses the global languages when global mode is off`() {
        val pair = resolveTranslationPair(
            novel = null,
            plugin = TranslationConfig(enabled = true),
            globalEnabled = false,
            globalSource = "ja",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("ja", "ru"), pair)
    }

    @Test
    fun `enabled novel without its own pair inherits from global`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = true),
            plugin = null,
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("en", "ru"), pair)
    }

    @Test
    fun `enabled novel partial pair inherits the missing side from global`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = true, target = "ru"),
            plugin = null,
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("en", "ru"), pair)
    }

    @Test
    fun `partial pair inherits global languages even when global mode is off`() {
        val pair = resolveTranslationPair(
            novel = TranslationConfig(enabled = true, target = "ru"),
            plugin = null,
            globalEnabled = false,
            globalSource = "en",
            globalTarget = "",
        )

        assertEquals(TranslationPair("en", "ru"), pair)
    }

    @Test
    fun `enabled plugin partial pair inherits the missing side from global`() {
        val pair = resolveTranslationPair(
            novel = null,
            plugin = TranslationConfig(enabled = true, source = "ja"),
            globalEnabled = true,
            globalSource = "en",
            globalTarget = "ru",
        )

        assertEquals(TranslationPair("ja", "ru"), pair)
    }

    @Test
    fun `enabled novel provider wins over plugin and global`() {
        val provider = resolveTranslationProvider(
            novel = TranslationConfig(enabled = true, provider = "GEMINI"),
            plugin = TranslationConfig(enabled = true, provider = "DEEPL"),
            globalProvider = "GOOGLE_PA",
        )

        assertEquals("GEMINI", provider)
    }

    @Test
    fun `disabled novel provider is ignored`() {
        val provider = resolveTranslationProvider(
            novel = TranslationConfig(enabled = false, provider = "GEMINI"),
            plugin = TranslationConfig(enabled = true, provider = "DEEPL"),
            globalProvider = "GOOGLE_PA",
        )

        assertEquals("DEEPL", provider)
    }

    @Test
    fun `blank novel provider falls through to the plugin`() {
        val provider = resolveTranslationProvider(
            novel = TranslationConfig(enabled = true, provider = "   "),
            plugin = TranslationConfig(enabled = true, provider = " DEEPL "),
            globalProvider = "GOOGLE_PA",
        )

        assertEquals("DEEPL", provider)
    }

    @Test
    fun `disabled plugin provider is ignored`() {
        val provider = resolveTranslationProvider(
            novel = null,
            plugin = TranslationConfig(enabled = false, provider = "DEEPL"),
            globalProvider = "GOOGLE_PA",
        )

        assertEquals("GOOGLE_PA", provider)
    }

    @Test
    fun `active provider config resolves from the settings snapshot`() {
        val snapshot = TranslationSettingsSnapshot(
            geminiKeys = "gem-key",
            geminiModel = "gemini-test",
        )

        val gemini = resolveActiveProviderConfig(snapshot, "gemini")
        assertEquals(ProviderId.GEMINI, gemini?.provider)
        assertEquals("gemini-test", gemini?.model)
        assertEquals(1, gemini?.apiKeys?.size)
        assertNull(resolveActiveProviderConfig(snapshot, "NOT_A_PROVIDER"))
    }

    @Test
    fun `active provider config rejects blank id`() {
        assertNull(resolveActiveProviderConfig(TranslationSettingsSnapshot(), ""))
    }

    @Test
    fun `provider falls back to global`() {
        val provider = resolveTranslationProvider(
            novel = TranslationConfig(enabled = true),
            plugin = TranslationConfig(enabled = true),
            globalProvider = "GOOGLE_PA",
        )

        assertEquals("GOOGLE_PA", provider)
    }

    @Test
    fun `probe source is pinned english and english target flips to indonesian`() {
        fun pair(target: String?, global: String): Pair<String, String> =
            resolveProbePair(target, global).let { it.first.value to it.second.value }

        // Global pair ja->ko must still probe "Hello" as en->ko, never ja->ko.
        assertEquals("en" to "ko", pair(null, "ko"))
        assertEquals("en" to "ru", pair(null, "ru"))
        // Target en cannot share source en, so only the target flips to id.
        assertEquals("en" to "id", pair(null, "en"))
        assertEquals("en" to "id", pair("en", "ko"))
        // Caller target wins over global target.
        assertEquals("en" to "ja", pair("ja", "ko"))
        assertEquals("en" to "id", pair("", ""))
    }
}
