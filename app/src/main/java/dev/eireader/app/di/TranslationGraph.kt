package dev.eireader.app.di

import android.content.Context
import android.os.Build
import dev.eireader.app.di.host.AndroidSystemInfo
import dev.eireader.app.di.host.AppCookieStore
import dev.eireader.app.di.host.EiCoreLogger
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.CompatibleProfile
import dev.eireader.app.features.translation.data.LocalNetworkAccess
import dev.eireader.app.features.translation.data.TranslationSettingsSnapshot
import dev.eireader.app.features.translation.data.resolveActiveProviderConfig
import dev.eireader.app.features.translation.data.resolveCompatibleProfileConfig
import dev.eireader.app.features.translation.data.resolveProviderConfigs
import dev.eireader.app.features.translation.data.translationUrlError
import dev.eireader.core.api.ContentType
import dev.eireader.core.api.Outcome
import dev.eireader.core.api.PluginMetadata
import dev.eireader.core.api.SUPPORTED_PLUGIN_API
import dev.eireader.core.network.PluginHttpClient
import dev.eireader.core.network.cf.CfGate
import dev.eireader.translator.CoreTranslationHttpClient
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationManager
import dev.eireader.translator.TranslationManagerImpl
import dev.eireader.translator.pingOpenAiCompatible
import dev.eireader.translator.pingProvider
import io.ktor.client.engine.HttpClientEngine

private const val SOURCE_ID = "translation"

// Matches the largest per-profile timeout the settings screen allows (900s);
// the provider's own withProviderTimeout still cancels sooner when configured.
private const val TRANSLATION_SOCKET_TIMEOUT_MS = 900_000L

// `gate` is the process-wide CfGate owned by PluginGraph: translation only
// reads cooldown state, it never solves (no solver is wired below). The cookie
// store is the same process-wide WebView-backed one the plugin client uses, so
// a provider host only ever sees cookies scoped to its own domain.
class TranslationGraph(context: Context, gate: CfGate, engine: HttpClientEngine) {
    private val appContext = context.applicationContext
    private val cookieStore = AppCookieStore.get()

    // The HTTP client is independent of provider settings; only the manager's
    // provider configs have to be rebuilt.
    // `engine` is PluginGraph.plainEngine (system DNS): the OpenAI-compatible
    // provider may point at a user-run local server (Ollama/LM Studio on
    // 10.0.2.2 or 192.168.x), which SafeDns would reject. The plugin engine
    // keeps the address gate.
    private val http: CoreTranslationHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CoreTranslationHttpClient(
            PluginHttpClient(
                metadata = TRANSLATION_METADATA,
                systemInfo = AndroidSystemInfo,
                cookieStore = cookieStore,
                logger = EiCoreLogger,
                engine = engine,
                gate = gate,
                // Provider timeouts (up to 900s) own the deadline; the 10s
                // plugin socket timeout and 3s GET ladder would abort slow
                // LLM replies as "Socket timeout" first.
                socketTimeoutMs = TRANSLATION_SOCKET_TIMEOUT_MS,
                transportRetries = false,
                // No whole-call deadline: a slow redirect or challenge must not
                // expire at 90s before the provider timeout (up to 900s) fires.
                defaultDeadlineMs = null,
            ),
            sourceId = SOURCE_ID,
            // One transport guard covers batch, metadata, title and detection:
            // a LAN endpoint without the grant or a public http base URL fails
            // before Ktor's retries/timeouts instead of surfacing a timeout.
            preflight = ::endpointError,
        )
    }

    private fun endpointError(url: String) = translationUrlError(
        url = url,
        openAiBaseUrl = AppSettings.openAiBaseUrl,
        // Every saved endpoint, not only the active one: the settings screen can
        // test a profile before it is selected, and the guard must still run.
        compatibleBaseUrls = AppSettings.compatibleProfiles.map { it.baseUrl } +
            AppSettings.openAiCompatibleBaseUrl,
        sdkInt = Build.VERSION.SDK_INT,
        granted = LocalNetworkAccess.isGranted(appContext),
    )

    /**
     * Lightweight ping for a saved OpenAI-compatible endpoint: one tiny chat
     * request instead of a full translation, so the settings row reports the
     * real connection latency.
     */
    suspend fun testCompatibleProfile(profile: CompatibleProfile): Outcome<String> =
        pingOpenAiCompatible(http, resolveCompatibleProfileConfig(settingsSnapshot(), profile))

    /**
     * Tests the active provider with one short sample translation. Never writes
     * the translation cache and never changes the selected provider.
     *
     * The sample is fixed English, so the probe source is always English; only
     * the target follows the caller/global target, falling back to Indonesian
     * when that target is English so the pair never collides.
     */
    suspend fun testActiveProvider(
        sample: String,
        target: String? = null,
    ): Outcome<String> {
        val config = resolveActiveProviderConfig(settingsSnapshot(), AppSettings.provider)
            ?: return Outcome.Err(
                TranslationError.InvalidRequest(
                    ProviderId.from(AppSettings.provider),
                    "provider is not configured",
                ),
            )
        val (resolvedSource, resolvedTarget) = resolveProbePair(target, AppSettings.globalTarget)
        return pingProvider(
            http = http,
            config = config,
            sample = sample,
            source = resolvedSource,
            target = resolvedTarget,
        )
    }

    private data class Cached(
        val snapshot: TranslationSettingsSnapshot,
        val manager: TranslationManager,
    )

    @Volatile
    private var cached: Cached? = null

    /**
     * Current manager. Rebuilt only when the settings snapshot changes (key,
     * model, budget, concurrency), never per request: callers take it at the
     * start of a browser/reader session and keep it for that session.
     */
    val manager: TranslationManager
        get() {
            cached?.let { if (it.snapshot == settingsSnapshot()) return it.manager }
            return synchronized(this) {
                // Re-read inside the lock: another thread may have published a
                // newer snapshot while this one was waiting, and publishing a
                // manager paired with the older one would silently regress it.
                val snapshot = settingsSnapshot()
                val current = cached
                if (current != null && current.snapshot == snapshot) {
                    current.manager
                } else {
                    TranslationManagerImpl(
                        http = http,
                        configs = resolveProviderConfigs(snapshot),
                    ).also { cached = Cached(snapshot, it) }
                }
            }
        }
}

private val PING_SOURCE = LanguageCode.parse("en")
private val PING_TARGET = LanguageCode.parse("id")

// The probe sample is fixed English ("Hello"), so the source is pinned to
// English rather than the global source (whose language the sample is not in).
// The target follows `target ?: globalTarget`; an English target would collide
// with the sample, so it flips to Indonesian instead of changing the source.
internal fun resolveProbePair(
    target: String?,
    globalTarget: String,
): Pair<LanguageCode, LanguageCode> {
    val parsedTarget = pingLanguage(target, globalTarget, PING_TARGET)
    val safeTarget = if (parsedTarget == PING_SOURCE) PING_TARGET else parsedTarget
    return PING_SOURCE to safeTarget
}

private fun pingLanguage(raw: String?, global: String, fallback: LanguageCode): LanguageCode {
    val candidate = raw?.trim()?.takeIf { it.isNotEmpty() }
        ?: global.trim().takeIf { it.isNotEmpty() }
        ?: return fallback
    return runCatching { LanguageCode.parse(candidate) }.getOrNull() ?: fallback
}

private fun settingsSnapshot() = TranslationSettingsSnapshot(
    googlePaKeys = AppSettings.googlePaKeys,
    geminiKeys = AppSettings.geminiKeys,
    geminiModel = AppSettings.geminiModel,
    openAiKeys = AppSettings.openAiKeys,
    openAiModel = AppSettings.openAiModel,
    openAiBaseUrl = AppSettings.openAiBaseUrl,
    openAiCompatibleKeys = AppSettings.openAiCompatibleKeys,
    openAiCompatibleModel = AppSettings.openAiCompatibleModel,
    openAiCompatibleBaseUrl = AppSettings.openAiCompatibleBaseUrl,
    compatibleProfiles = AppSettings.compatibleProfiles,
    compatibleProfileId = AppSettings.compatibleProfileId,
    anthropicKeys = AppSettings.anthropicKeys,
    anthropicModel = AppSettings.anthropicModel,
    deeplKeys = AppSettings.deeplKeys,
    yandexCloudKeys = AppSettings.yandexCloudKeys,
    yandexCloudFolderId = AppSettings.yandexCloudFolderId,
    maxOutputTokens = AppSettings.maxOutputTokens,
    timeoutSeconds = AppSettings.timeoutSeconds,
    maxAttempts = AppSettings.maxAttempts,
    maxCharsPerRequest = AppSettings.maxCharsPerRequest,
    chunkConcurrency = AppSettings.chunkConcurrency,
    keyRoundRobin = AppSettings.keyRoundRobin,
)

private val TRANSLATION_METADATA = PluginMetadata(
    id = SOURCE_ID,
    name = "Translation",
    baseUrl = "https://translate.googleapis.com",
    contentType = ContentType.NOVEL,
    language = "en",
    api = SUPPORTED_PLUGIN_API,
    version = "1.0.0",
    sha256 = "",
)
