package dev.eireader.app.features.translation.data

import dev.eireader.app.features.book.data.PluginBookIndex

import dev.eireader.app.features.settings.data.CompatibleProfile
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.data.TranslationPair
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import dev.eireader.translator.KeyRotationMode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationProviderConfig
import kotlin.time.Duration.Companion.seconds

/**
 * Plain snapshot of every translation setting the provider configs depend on.
 * Kept free of Compose/Android state so the resolver stays JVM-testable.
 */
data class TranslationSettingsSnapshot(
    val googlePaKeys: String = "",
    val geminiKeys: String = "",
    val geminiModel: String = "",
    val openAiKeys: String = "",
    val openAiModel: String = "",
    val openAiBaseUrl: String = "",
    val openAiCompatibleKeys: String = "",
    val openAiCompatibleModel: String = "",
    val openAiCompatibleBaseUrl: String = "",
    val compatibleProfiles: List<CompatibleProfile> = emptyList(),
    val compatibleProfileId: String = "",
    val anthropicKeys: String = "",
    val anthropicModel: String = "",
    val deeplKeys: String = "",
    val yandexCloudKeys: String = "",
    val yandexCloudFolderId: String = "",
    val maxOutputTokens: Int = 0,
    val timeoutSeconds: Int = 180,
    val maxAttempts: Int = 6,
    val maxCharsPerRequest: Int = 0,
    val chunkConcurrency: Int = 8,
    // True = rotate keys per request; false = first key until it fails.
    val keyRoundRobin: Boolean = true,
)

private const val OPENAI_DEFAULT_BASE_URL = "https://api.openai.com"

private fun String.trimmedOrNull(): String? = trim().takeIf { it.isNotEmpty() }

private fun parseApiKeys(raw: String): List<String> =
    raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

/** Maps the settings snapshot to one provider config per [ProviderId]. */
fun resolveProviderConfigs(
    settings: TranslationSettingsSnapshot,
): List<TranslationProviderConfig> {
    // Only the active saved endpoint is used: keys rotate inside that one
    // profile, never onto another saved profile/provider (e.g. a different
    // gateway with its own keys). The pre-profile single config is only a
    // seed/fallback for installs that never saved one.
    val activeCompatible = activeCompatibleProfile(
        profiles = settings.compatibleProfiles,
        activeId = settings.compatibleProfileId,
    )
    val compatible = if (activeCompatible != null) {
        val profile = activeCompatible
        listOf(
            resolveProviderConfig(
                settings,
                ProviderId.OPENAI_COMPATIBLE,
                apiKeys = profile.keys,
                model = profile.model,
                baseUrl = profile.baseUrl,
                profile = profile,
            ),
        )
    } else {
        listOf(
            resolveProviderConfig(
                settings,
                ProviderId.OPENAI_COMPATIBLE,
                apiKeys = settings.openAiCompatibleKeys,
                model = settings.openAiCompatibleModel,
                baseUrl = settings.openAiCompatibleBaseUrl,
            ),
        )
    }
    return buildList {
        add(resolveProviderConfig(settings, ProviderId.GOOGLE_PA, settings.googlePaKeys))
        add(resolveProviderConfig(settings, ProviderId.GOOGLE_FREE, ""))
        add(resolveProviderConfig(settings, ProviderId.GEMINI, settings.geminiKeys, settings.geminiModel))
        add(
            resolveProviderConfig(
                settings,
                ProviderId.OPENAI,
                apiKeys = settings.openAiKeys,
                model = settings.openAiModel,
                baseUrl = settings.openAiBaseUrl.trim().ifBlank { OPENAI_DEFAULT_BASE_URL },
            ),
        )
        addAll(compatible)
        add(resolveProviderConfig(settings, ProviderId.ANTHROPIC, settings.anthropicKeys, settings.anthropicModel))
        add(resolveProviderConfig(settings, ProviderId.DEEPL, settings.deeplKeys))
        add(
            resolveProviderConfig(
                settings,
                ProviderId.YANDEX_CLOUD,
                settings.yandexCloudKeys,
                folderId = settings.yandexCloudFolderId,
            ),
        )
        add(resolveProviderConfig(settings, ProviderId.YANDEX_FREE, ""))
        add(resolveProviderConfig(settings, ProviderId.YANDEX_PA, ""))
    }
}

/** One provider config from the shared limits; callers pass the endpoint fields. */
fun resolveProviderConfig(
    settings: TranslationSettingsSnapshot,
    provider: ProviderId,
    apiKeys: String,
    model: String? = null,
    baseUrl: String? = null,
    folderId: String? = null,
    // Saved profile whose own limits win over the global ones (0 = inherit).
    profile: CompatibleProfile? = null,
): TranslationProviderConfig {
    val cap = if (provider == ProviderId.YANDEX_PA) 16 else 32
    return TranslationProviderConfig(
        provider = provider,
        apiKeys = parseApiKeys(apiKeys),
        model = model?.trimmedOrNull(),
        baseUrl = baseUrl?.trimmedOrNull(),
        maxOutputTokens = (profile?.maxOutputTokens ?: 0).takeIf { it > 0 }
            ?: settings.maxOutputTokens.takeIf { it > 0 },
        timeout = ((profile?.timeoutSeconds ?: 0).takeIf { it > 0 }
            ?: settings.timeoutSeconds.coerceAtLeast(1)).seconds,
        maxAttempts = (profile?.maxAttempts ?: 0).takeIf { it > 0 }
            ?: settings.maxAttempts.coerceAtLeast(1),
        maxCharsPerRequest = (profile?.maxCharsPerRequest ?: 0).takeIf { it > 0 }
            ?: settings.maxCharsPerRequest.takeIf { it > 0 },
        folderId = folderId?.trimmedOrNull(),
        useJsonSchema = false,
        keyRotation = if (settings.keyRoundRobin) {
            KeyRotationMode.ROUND_ROBIN
        } else {
            KeyRotationMode.FAILOVER
        },
        chunkConcurrency = ((profile?.chunkConcurrency ?: 0).takeIf { it > 0 }
            ?: settings.chunkConcurrency).coerceIn(1, cap),
    )
}

/** Config for the active provider id; null when the id is unknown. */
fun resolveActiveProviderConfig(
    settings: TranslationSettingsSnapshot,
    provider: String,
): TranslationProviderConfig? {
    val id = ProviderId.from(provider) ?: return null
    return resolveProviderConfigs(settings).firstOrNull { it.provider == id }
}

/** Config for the OpenAI-compatible endpoint the user is testing or editing. */
fun resolveCompatibleProfileConfig(
    settings: TranslationSettingsSnapshot,
    profile: CompatibleProfile,
): TranslationProviderConfig = resolveProviderConfig(
    settings = settings,
    provider = ProviderId.OPENAI_COMPATIBLE,
    apiKeys = profile.keys,
    model = profile.model,
    baseUrl = profile.baseUrl,
    profile = profile,
)

/** Translation is on when any of the three levels agrees. */
fun resolveTranslationEnabled(
    novel: TranslationConfig?,
    plugin: TranslationConfig?,
    globalEnabled: Boolean,
): Boolean = novel?.enabled == true || plugin?.enabled == true || globalEnabled

/**
 * FULL scope (title + description + chapter titles) cascades like the pair:
 * an enabled novel decides, then an enabled plugin. A disabled level never
 * leaks its stored flag, and the global level has no scope of its own.
 */
fun resolveTranslationFull(
    novel: TranslationConfig?,
    plugin: TranslationConfig?,
): Boolean = novel?.takeIf { it.enabled }?.full
    ?: plugin?.takeIf { it.enabled }?.full
    ?: false

/**
 * Pair cascade: enabled per-novel → enabled plugin → global. Mirrors NoveLA's
 * `resolveTranslationPair`: a disabled novel does not leak its stored pair,
 * and a disabled plugin never contributes one.
 */
fun resolveTranslationPair(
    novel: TranslationConfig?,
    plugin: TranslationConfig?,
    globalEnabled: Boolean,
    globalSource: String,
    globalTarget: String,
): TranslationPair {
    val novelPair = novel?.takeIf { it.enabled }?.toPairOrNull()
    val pluginPair = plugin?.takeIf { it.enabled }?.toPairOrNull()
    // An enabled level with no pair of its own means "use the global
    // languages": the editor renders both sides as "Global — <language>", so
    // the switch alone is the intent to translate. Global mode only decides
    // whether a book with no enabled level translates at all.
    val enabledLevel = novel?.enabled == true || plugin?.enabled == true
    val globalPair = if (enabledLevel || globalEnabled) {
        TranslationPair(globalSource, globalTarget)
    } else {
        TranslationPair("", "")
    }
    val pair = novelPair ?: pluginPair ?: return globalPair
    // The editor renders a blank side as "Global — <language>", so a saved
    // side overrides its level while a blank one falls back to the next level.
    // The global languages are defaults, not part of the global-mode switch:
    // a target-only per-novel choice must still inherit the global source.
    val fallback = when {
        novelPair != null -> pluginPair ?: TranslationPair(globalSource, globalTarget)
        else -> TranslationPair(globalSource, globalTarget)
    }
    return TranslationPair(
        source = pair.source.ifBlank { fallback.source },
        target = pair.target.ifBlank { fallback.target },
    )
}

/**
 * Provider cascade: enabled per-novel → enabled plugin → global. A disabled
 * level never contributes its stored provider, and a blank one falls through
 * to the next level.
 */
fun resolveTranslationProvider(
    novel: TranslationConfig?,
    plugin: TranslationConfig?,
    globalProvider: String,
): String {
    val novelProvider = novel?.takeIf { it.enabled }?.provider?.trim()
    if (!novelProvider.isNullOrEmpty()) return novelProvider

    val pluginProvider = plugin?.takeIf { it.enabled }?.provider?.trim()
    if (!pluginProvider.isNullOrEmpty()) return pluginProvider

    return globalProvider
}

private fun TranslationConfig.toPairOrNull(): TranslationPair? {
    val rawSource = source.trim()
    val rawTarget = target.trim()
    return if (rawSource.isEmpty() && rawTarget.isEmpty()) null else TranslationPair(rawSource, rawTarget)
}

/** Plugin id encoded in a book URL: "fake://toonsource/book" -> "toonsource". */
internal fun pluginIdOf(bookUrl: String): String {
    val rest = bookUrl.substringAfter("://", bookUrl)
    return rest.substringBefore('/').ifBlank { bookUrl }
}

/**
 * Real source id of a book for per-plugin settings. Plugins serve their own
 * page URLs, so the host is NOT the plugin id; prefer the URL→plugin index and
 * only fall back to the URL host when the book was never indexed this process
 * (FR-023). The fallback keeps pre-existing behavior for local/legacy URLs.
 */
internal fun translationSourceId(bookUrl: String): String =
    PluginBookIndex.sourceForBook(bookUrl) ?: pluginIdOf(bookUrl)
