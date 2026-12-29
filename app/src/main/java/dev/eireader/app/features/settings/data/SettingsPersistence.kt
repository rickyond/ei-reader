package dev.eireader.app.features.settings.data

import android.content.SharedPreferences
import dev.eireader.app.features.finder.domain.CatalogFilters
import dev.eireader.app.features.finder.domain.CatalogSort
import dev.eireader.app.features.finder.domain.FilterPreset
import dev.eireader.app.features.finder.domain.LocalSources
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.LibraryDefaultShelf
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.LibraryRunRecord
import dev.eireader.app.features.library.domain.LibraryUpdateScope
import dev.eireader.app.features.library.domain.SortDirection
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

// Values that must survive process death. Compose-only state (selection
// dialogs, scroll positions, ...) deliberately stays out of this class.
// Keys are the real persisted preference keys.
val defaultPromptPresets: List<Pair<String, String>> = listOf(
    "Literary" to "Translate {source_language} web novel text into {target_language}. Keep the author's voice, names and honorifics.",
    "Literal" to "Translate from {source_language} to {target_language} as literally as possible. Do not add or remove information.",
)

// The built-in local sources are pinned on a fresh install.
// Only a missing pref falls back here; an explicit empty list stays empty.
val defaultPinnedSources: List<String> = listOf(LocalSources.Books, LocalSources.Manga)

// ReaderStyle is intentionally absent: PrefsReaderConfigStore owns it in its
// own preferences file. The download manager's fake work list and the
// selection/dialog/draft state of settings screens are also not settings.
@Serializable
data class PersistedSettings(
    val appLanguage: String = "system",
    val videoVariantByBook: Map<String, String> = emptyMap(),
    val videoAutoNext: Boolean = true,
    val videoSeekStepMs: Int = 10_000,
    val videoControllerAutoHideMs: Int = 3_500,
    val videoGestureDragThreshold: Float = 0.06f,
    val videoGestureSwappedSides: Boolean = false,
    val videoGestureDoubleTap: Boolean = true,
    val videoGestureVerticalSwipe: Boolean = true,
    val videoGestureLongPressSpeed: Boolean = true,
    val gridColumns: Int = 3,
    val listLayout: String = "grid",
    val libraryShowContinue: Boolean = false,
    val libraryCardProgress: Boolean = true,
    val libraryCardSource: Boolean = true,
    val libraryCardDownloaded: Boolean = true,
    val libraryDefaultShelf: LibraryDefaultShelf = LibraryDefaultShelf.All,
    val bookChapterOrder: Map<String, Boolean> = emptyMap(),
    val cardStyle: CardStyle = CardStyle.Mat,
    val textScale: Int = 100,
    val uiScale: Int = 100,
    val newestFirst: Boolean = true,
    val librarySort: LibrarySort = LibrarySort.LastRead,
    val librarySortDir: SortDirection = SortDirection.Desc,
    val dailyGoalMinutes: Int = 20,
    val pinnedSources: List<String> = defaultPinnedSources,
    val filterPresets: Map<String, List<FilterPreset>> = emptyMap(),
    val searchHistory: Map<String, List<String>> = emptyMap(),
    val sourceOpenCounts: Map<String, Int> = emptyMap(),
    val lastSourceId: String = "",
    val catalogCoverBackfill: Boolean = true,
    val appUpdateCheck: Boolean = true,
    val appUpdateLastCheckedAt: Long = 0L,
    val appUpdateSkippedVersion: String = "",
    val appUpdateRemindAt: Long = 0L,
    val libraryAutoUpdate: Boolean = true,
    val libraryLastRunAt: Long = 0L,
    val libraryLastRunFailed: Boolean = false,
    val libraryLastChecked: Int = 0,
    val libraryLastUpdated: Int = 0,
    val libraryLastFailed: Int = 0,
    val libraryLastSkipped: Int = 0,
    val libraryIntervalHours: Int = 24,
    val libraryUpdateScope: LibraryUpdateScope = LibraryUpdateScope.All,
    val updateWifiOnly: Boolean = false,
    val updateWhileCharging: Boolean = true,
    val libraryAutoDownload: Boolean = false,
    val downloadWifiOnly: Boolean = false,
    val downloadChargingOnly: Boolean = false,
    val libraryMutedBooks: List<String> = emptyList(),
    val libraryRunHistory: List<LibraryRunRecord> = emptyList(),
    val libraryQuietHours: Boolean = false,
    val libraryQuietStartHour: Int = 22,
    val libraryQuietEndHour: Int = 7,
    val libraryErrorsOnly: Boolean = false,
    val libraryDailyDigest: Boolean = false,
    val libraryDigestLastDay: String = "",
    val libraryDigestChecked: Int = 0,
    val libraryDigestUpdated: Int = 0,
    val libraryDigestFailed: Int = 0,
    val libraryDigestNewChapters: Int = 0,
    val translationGlobalMode: Boolean = false,
    val globalSource: String = "en",
    val globalTarget: String = "id",
    val provider: String = "GOOGLE_PA",
    val mangaTranslationMode: String = "chapter",
    val mangaTranslationAhead: Int = 5,
    val googlePaKeys: String = "",
    val geminiKeys: String = "",
    val geminiModel: String = "gemini-3.5-flash-lite",
    val openAiKeys: String = "",
    val openAiModel: String = "gpt-4o-mini",
    val openAiBaseUrl: String = "https://api.openai.com",
    val openAiCompatibleKeys: String = "",
    val openAiCompatibleModel: String = "",
    val openAiCompatibleBaseUrl: String = "",
    val compatibleProfiles: List<CompatibleProfile> = emptyList(),
    val compatibleProfileId: String = "",
    val anthropicKeys: String = "",
    val anthropicModel: String = "claude-sonnet-5-5",
    val deeplKeys: String = "",
    val yandexCloudKeys: String = "",
    val yandexCloudFolderId: String = "",
    val activePrompt: String = "",
    val mangaPrompt: String = "",
    val promptPresets: List<Pair<String, String>> = defaultPromptPresets,
    val promptEnglishLocale: Boolean = true,
    val maxOutputTokens: Int = 0,
    val timeoutSeconds: Int = 180,
    val maxAttempts: Int = 6,
    val maxCharsPerRequest: Int = 0,
    val chunkConcurrency: Int = 8,
    // True = spread requests across every key (round-robin); false = use the
    // first key until it fails, then the next (failover).
    val keyRoundRobin: Boolean = true,
    val useJsonSchema: Boolean = false,
    val parallelEnabled: Boolean = false,
    val parallelOrder: String = "TRANSLATION_FIRST",
    val novelPrompts: List<NovelPrompt> = emptyList(),
    val pluginTranslation: Map<String, PluginTranslation> = emptyMap(),
    val novelTranslation: Map<String, NovelTranslation> = emptyMap(),
    val novelGlossaries: Map<String, List<GlossaryTerm>> = emptyMap(),
    // Books whose glossary switch is off; terms stay stored but are not applied.
    val glossaryOffBooks: List<String> = emptyList(),
    val autoEnableGlossaryTerms: Boolean = true,
    // Master switch for glossary injection and default seeding. Harvest is
    // gated by autoEnableGlossaryTerms, not this switch.
    // Starts off so fresh installs opt in.
    val glossaryEnabled: Boolean = false,
    // Epoch ms of the last off->on master transition; 0 = none recorded.
    val glossaryEnabledAt: Long = 0L,
    // Per-book epoch ms of the last effective glossary change; absence means
    // "no edit recorded", so no chapter is stale by that measure.
    val glossaryEditAt: Map<String, Long> = emptyMap(),
    val translationFavorites: List<String> = emptyList(),
    val translationRecentPairs: List<TranslationPair> = emptyList(),
    val globalRegexRules: List<RegexRule> = emptyList(),
    val novelRegexRules: Map<String, List<RegexRule>> = emptyMap(),
    // Null means "written by a build without list-level apply-to": derive from
    // the stored per-rule scopes instead of resetting every rule to Both.
    val globalRegexApplyTo: RegexRuleScope? = null,
    val novelRegexApplyTo: Map<String, RegexRuleScope> = emptyMap(),
    val nextRuleId: Long = 100L,
    val userAgent: String = "",
    val cloudflareBypass: Boolean = true,
    val downloadDelayMs: Int = 2000,
    val autoBackup: Boolean = false,
    val backupDirectory: String = "",
    val backupMaxCount: Int = 5,
    val backupIntervalMinutes: Int = 1440,
    val backupIncludeImages: Boolean = true,
    val backupIncludeSettings: Boolean = true,
    val backupIncludeApiKeys: Boolean = false,
    val backupIncludePlugins: Boolean = true,
    val backupIncludeHistoryOnly: Boolean = false,
    val backupLastTimestamp: Long = 0L,
    val autoBackupLastTimestamp: Long = 0L,
    val exportDirectory: String = "",
    // Schema version of `book_search` content written by this build. 0 = the
    // index predates genres in `books.genresJson`, so startup backfills it.
    val searchIndexVersion: Int = 0,
) {
    /** Copy with every API key blank, for a backup that may leave the device. */
    fun withoutApiKeys(): PersistedSettings = copy(
        googlePaKeys = "",
        geminiKeys = "",
        openAiKeys = "",
        openAiCompatibleKeys = "",
        anthropicKeys = "",
        deeplKeys = "",
        yandexCloudKeys = "",
        // Profiles carry their own key: wiping the legacy fields alone would
        // still leak the active endpoint's credential.
        compatibleProfiles = compatibleProfiles.map { it.copy(keys = "") },
    )

    // API keys must never reach a log line. The generated data-class toString
    // would print every field, so keep only non-secret values here.
    override fun toString(): String =
        "PersistedSettings(provider=$provider, translationGlobalMode=$translationGlobalMode, " +
            "globalSource=$globalSource, globalTarget=$globalTarget, " +
            "presets=${promptPresets.size}, maxOutputTokens=$maxOutputTokens, " +
            "timeoutSeconds=$timeoutSeconds, maxAttempts=$maxAttempts, " +
            "chunkConcurrency=$chunkConcurrency, keyRoundRobin=$keyRoundRobin, appLanguage=$appLanguage, " +
            "gridColumns=$gridColumns, listLayout=$listLayout, cardStyle=$cardStyle, " +
            "librarySort=$librarySort, librarySortDir=$librarySortDir, " +
            "bookChapterOrder=${bookChapterOrder.size}, " +
            "pinnedSources=${pinnedSources.size}, filterPresets=${filterPresets.size}, " +
            "novelPrompts=${novelPrompts.size}, pluginTranslation=${pluginTranslation.size}, " +
            "novelTranslation=${novelTranslation.size}, favorites=${translationFavorites.size}, " +
            "recentPairs=${translationRecentPairs.size}, " +
            "globalRegexRules=${globalRegexRules.size}, novelRegexRules=${novelRegexRules.size}, " +
            "autoBackup=$autoBackup, backupMaxCount=$backupMaxCount, " +
            "backupIntervalMinutes=$backupIntervalMinutes, " +
            "backupIncludeImages=$backupIncludeImages, " +
            "backupIncludeSettings=$backupIncludeSettings, " +
            "backupIncludeApiKeys=$backupIncludeApiKeys, " +
            "backupIncludePlugins=$backupIncludePlugins, " +
            "backupIncludeHistoryOnly=$backupIncludeHistoryOnly, " +
            "backupLastTimestamp=$backupLastTimestamp, " +
            "autoBackupLastTimestamp=$autoBackupLastTimestamp)"
}

// JVM-testable seam over SharedPreferences. Values are String/Int/Long/Boolean.
interface KeyValueStore {
    fun contains(key: String): Boolean
    fun getString(key: String): String?
    fun getInt(key: String): Int?
    fun getLong(key: String): Long?
    fun getBoolean(key: String): Boolean?
    // False when the platform store refused the write (commit() failure).
    fun put(values: Map<String, Any>): Boolean
}

// Old persisted card names stay readable. The UI and renderer only use the
// approved presets; backup/restore never loses the user's choice.
internal fun migrateCardStyle(raw: String?): CardStyle = when (raw) {
    null -> CardStyle.Mat
    "CoverTitle" -> CardStyle.OnCover
    "BelowCover" -> CardStyle.Mat
    "Stats" -> CardStyle.ProgressAbove
    "Horizontal" -> CardStyle.Horizontal
    else -> CardStyle.entries.firstOrNull { it.name == raw } ?: CardStyle.Mat
}

// The 2.0/1.5 chips shipped in the first release are shut down (404 on the API),
// so a stored id is mapped to the current lite tier instead of failing at runtime.
internal fun migrateGeminiModel(id: String): String = when (id) {
    "gemini-2.0-flash-exp", "gemini-1.5-flash", "gemini-1.5-pro" -> "gemini-3.5-flash-lite"
    else -> id
}

class SharedPreferencesKeyValueStore(
    private val prefs: SharedPreferences,
) : KeyValueStore {

    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getInt(key: String): Int? =
        if (prefs.contains(key)) prefs.getInt(key, 0) else null

    override fun getLong(key: String): Long? =
        if (prefs.contains(key)) prefs.getLong(key, 0L) else null

    override fun getBoolean(key: String): Boolean? =
        if (prefs.contains(key)) prefs.getBoolean(key, false) else null

    override fun put(values: Map<String, Any>): Boolean {
        val editor = prefs.edit()
        values.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Boolean -> editor.putBoolean(key, value)
                else -> error("Unsupported settings value type: ${value::class.java.name}")
            }
        }
        // Callers run this on Dispatchers.IO; commit() keeps a process death
        // from dropping the last write (apply() is fire-and-forget).
        return editor.commit()
    }
}

class SettingsStore(private val values: KeyValueStore) {
    // The immediate pin write and the app's debounced snapshot writer both go
    // through this store; skip the identical second write.
    private var lastPersisted: PersistedSettings? = null

    fun load(): PersistedSettings {
        val defaults = PersistedSettings()
        val loaded = PersistedSettings(
            appLanguage = values.getString(KEY_APP_LANGUAGE) ?: defaults.appLanguage,
            videoVariantByBook = values.getString(KEY_VIDEO_VARIANT_BY_BOOK)
                ?.let(::decodeVideoVariants)
                ?: defaults.videoVariantByBook,
            videoAutoNext = values.getBoolean(KEY_VIDEO_AUTO_NEXT) ?: defaults.videoAutoNext,
            videoSeekStepMs = values.getInt(KEY_VIDEO_SEEK_STEP_MS) ?: defaults.videoSeekStepMs,
            videoControllerAutoHideMs = values.getInt(KEY_VIDEO_CONTROLLER_AUTO_HIDE_MS)
                ?: defaults.videoControllerAutoHideMs,
            // Stored as whole percent: 0.06 -> 6. The slider only emits
            // hundredths, so the round trip is lossless.
            videoGestureDragThreshold = values.getInt(KEY_VIDEO_GESTURE_DRAG_THRESHOLD)
                ?.let { it / 100f }
                ?: defaults.videoGestureDragThreshold,
            videoGestureSwappedSides = values.getBoolean(KEY_VIDEO_GESTURE_SWAPPED_SIDES)
                ?: defaults.videoGestureSwappedSides,
            videoGestureDoubleTap = values.getBoolean(KEY_VIDEO_GESTURE_DOUBLE_TAP)
                ?: defaults.videoGestureDoubleTap,
            videoGestureVerticalSwipe = values.getBoolean(KEY_VIDEO_GESTURE_VERTICAL_SWIPE)
                ?: defaults.videoGestureVerticalSwipe,
            videoGestureLongPressSpeed = values.getBoolean(KEY_VIDEO_GESTURE_LONG_PRESS_SPEED)
                ?: defaults.videoGestureLongPressSpeed,
            gridColumns = values.getInt(KEY_GRID_COLUMNS) ?: defaults.gridColumns,
            listLayout = values.getString(KEY_LIST_LAYOUT) ?: defaults.listLayout,
            libraryShowContinue = values.getBoolean(KEY_LIBRARY_SHOW_CONTINUE)
                ?: defaults.libraryShowContinue,
            libraryCardProgress = values.getBoolean(KEY_LIBRARY_CARD_PROGRESS)
                ?: defaults.libraryCardProgress,
            libraryCardSource = values.getBoolean(KEY_LIBRARY_CARD_SOURCE)
                ?: defaults.libraryCardSource,
            libraryCardDownloaded = values.getBoolean(KEY_LIBRARY_CARD_DOWNLOADED)
                ?: defaults.libraryCardDownloaded,
            libraryDefaultShelf = runCatching {
                LibraryDefaultShelf.valueOf(values.getString(KEY_LIBRARY_DEFAULT_SHELF) ?: "")
            }.getOrDefault(defaults.libraryDefaultShelf),
            bookChapterOrder = values.getString(KEY_BOOK_CHAPTER_ORDER)
                ?.let(::decodeBookChapterOrder)
                ?: defaults.bookChapterOrder,
            cardStyle = migrateCardStyle(
                values.getString(KEY_CARD_STYLE) ?: values.getString(KEY_CARD_STYLE_LEGACY),
            ),
            // Legacy stores used UI_SCALE for the text scale. On the first
            // load after this change it becomes textScale; uiScale starts at
            // 100 and both keys are written on the next save.
            textScale = (
                if (values.contains(KEY_TEXT_SCALE)) {
                    values.getInt(KEY_TEXT_SCALE) ?: defaults.textScale
                } else {
                    values.getInt(KEY_UI_SCALE) ?: defaults.textScale
                }
                ).coerceIn(50, 150),
            uiScale = (
                if (values.contains(KEY_TEXT_SCALE)) {
                    values.getInt(KEY_UI_SCALE) ?: defaults.uiScale
                } else {
                    defaults.uiScale
                }
                ).coerceIn(50, 150),
            newestFirst = values.getBoolean(KEY_NEWEST_FIRST) ?: defaults.newestFirst,
            librarySort = runCatching {
                LibrarySort.valueOf(values.getString(KEY_LIBRARY_SORT) ?: "")
            }.getOrDefault(defaults.librarySort),
            librarySortDir = runCatching {
                SortDirection.valueOf(values.getString(KEY_LIBRARY_SORT_DIR) ?: "")
            }.getOrDefault(defaults.librarySortDir),
            dailyGoalMinutes = (values.getInt(KEY_DAILY_GOAL_MINUTES)
                ?: defaults.dailyGoalMinutes).coerceIn(5, 120),
            pinnedSources = values.getString(KEY_PINNED_SOURCES)
                ?.let(::decodeStringList)
                ?: defaults.pinnedSources,
            filterPresets = values.getString(KEY_FILTER_PRESETS)
                ?.let(::decodeFilterPresets)
                ?: defaults.filterPresets,
            searchHistory = values.getString(KEY_SEARCH_HISTORY)
                ?.let(::decodeSearchHistory)
                ?: defaults.searchHistory,
            sourceOpenCounts = values.getString(KEY_SOURCE_OPEN_COUNTS)
                ?.let(::decodeSourceOpenCounts)
                ?: defaults.sourceOpenCounts,
            lastSourceId = values.getString(KEY_LAST_SOURCE_ID) ?: defaults.lastSourceId,
            appUpdateCheck = values.getBoolean(KEY_APP_UPDATE_CHECK) ?: defaults.appUpdateCheck,
            appUpdateLastCheckedAt = values.getLong(KEY_APP_UPDATE_LAST_CHECKED_AT)
                ?: defaults.appUpdateLastCheckedAt,
            appUpdateSkippedVersion = values.getString(KEY_APP_UPDATE_SKIPPED_VERSION)
                ?: defaults.appUpdateSkippedVersion,
            appUpdateRemindAt = values.getLong(KEY_APP_UPDATE_REMIND_AT)
                ?: defaults.appUpdateRemindAt,
            libraryAutoUpdate = values.getBoolean(KEY_LIBRARY_AUTO_UPDATE)
                ?: defaults.libraryAutoUpdate,
            libraryLastRunAt = values.getLong(KEY_LIBRARY_LAST_RUN)
                ?: defaults.libraryLastRunAt,
            libraryLastRunFailed = values.getBoolean(KEY_LIBRARY_LAST_RUN_FAILED)
                ?: defaults.libraryLastRunFailed,
            libraryLastChecked = values.getInt(KEY_LIBRARY_LAST_CHECKED)
                ?: defaults.libraryLastChecked,
            libraryLastUpdated = values.getInt(KEY_LIBRARY_LAST_UPDATED)
                ?: defaults.libraryLastUpdated,
            libraryLastFailed = values.getInt(KEY_LIBRARY_LAST_FAILED)
                ?: defaults.libraryLastFailed,
            libraryLastSkipped = values.getInt(KEY_LIBRARY_LAST_SKIPPED)
                ?: defaults.libraryLastSkipped,
            libraryIntervalHours = values.getInt(KEY_LIBRARY_INTERVAL_HOURS)
                ?: defaults.libraryIntervalHours,
            libraryUpdateScope = runCatching {
                LibraryUpdateScope.valueOf(values.getString(KEY_LIBRARY_UPDATE_SCOPE) ?: "")
            }.getOrDefault(defaults.libraryUpdateScope),
            updateWifiOnly = values.getBoolean(KEY_UPDATE_WIFI_ONLY) ?: defaults.updateWifiOnly,
            updateWhileCharging = values.getBoolean(KEY_UPDATE_WHILE_CHARGING)
                ?: defaults.updateWhileCharging,
            libraryAutoDownload = values.getBoolean(KEY_LIBRARY_AUTO_DOWNLOAD)
                ?: defaults.libraryAutoDownload,
            downloadWifiOnly = values.getBoolean(KEY_DOWNLOAD_WIFI_ONLY)
                ?: defaults.downloadWifiOnly,
            downloadChargingOnly = values.getBoolean(KEY_DOWNLOAD_CHARGING_ONLY)
                ?: defaults.downloadChargingOnly,
            libraryMutedBooks = values.getString(KEY_LIBRARY_MUTED_BOOKS)
                ?.let(::decodeStringList)
                ?: defaults.libraryMutedBooks,
            libraryRunHistory = values.getString(KEY_LIBRARY_RUN_HISTORY)
                ?.let(::decodeRunHistory)
                ?: defaults.libraryRunHistory,
            libraryQuietHours = values.getBoolean(KEY_LIBRARY_QUIET_HOURS)
                ?: defaults.libraryQuietHours,
            libraryQuietStartHour = (values.getInt(KEY_LIBRARY_QUIET_START_HOUR)
                ?: defaults.libraryQuietStartHour).coerceIn(0, 23),
            libraryQuietEndHour = (values.getInt(KEY_LIBRARY_QUIET_END_HOUR)
                ?: defaults.libraryQuietEndHour).coerceIn(0, 23),
            libraryErrorsOnly = values.getBoolean(KEY_LIBRARY_ERRORS_ONLY)
                ?: defaults.libraryErrorsOnly,
            libraryDailyDigest = values.getBoolean(KEY_LIBRARY_DAILY_DIGEST)
                ?: defaults.libraryDailyDigest,
            libraryDigestLastDay = values.getString(KEY_LIBRARY_DIGEST_LAST_DAY)
                ?: defaults.libraryDigestLastDay,
            libraryDigestChecked = values.getInt(KEY_LIBRARY_DIGEST_CHECKED)
                ?: defaults.libraryDigestChecked,
            libraryDigestUpdated = values.getInt(KEY_LIBRARY_DIGEST_UPDATED)
                ?: defaults.libraryDigestUpdated,
            libraryDigestFailed = values.getInt(KEY_LIBRARY_DIGEST_FAILED)
                ?: defaults.libraryDigestFailed,
            libraryDigestNewChapters = values.getInt(KEY_LIBRARY_DIGEST_NEW_CHAPTERS)
                ?: defaults.libraryDigestNewChapters,
            translationGlobalMode = values.getBoolean(KEY_TRANSLATION_GLOBAL_MODE)
                ?: defaults.translationGlobalMode,
            globalSource = values.getString(KEY_GLOBAL_SOURCE) ?: defaults.globalSource,
            globalTarget = values.getString(KEY_GLOBAL_TARGET)
                ?.ifBlank { defaults.globalTarget }
                ?: defaults.globalTarget,
            provider = values.getString(KEY_PROVIDER) ?: defaults.provider,
            mangaTranslationMode = values.getString(KEY_MANGA_MODE)
                ?: defaults.mangaTranslationMode,
            mangaTranslationAhead = values.getInt(KEY_MANGA_AHEAD)
                ?: defaults.mangaTranslationAhead,
            googlePaKeys = values.getString(KEY_GOOGLE_PA_KEYS) ?: defaults.googlePaKeys,
            geminiKeys = values.getString(KEY_GEMINI_KEYS) ?: defaults.geminiKeys,
            geminiModel = migrateGeminiModel(
                values.getString(KEY_GEMINI_MODEL) ?: defaults.geminiModel,
            ),
            openAiKeys = values.getString(KEY_OPENAI_KEYS) ?: defaults.openAiKeys,
            openAiModel = values.getString(KEY_OPENAI_MODEL) ?: defaults.openAiModel,
            openAiBaseUrl = values.getString(KEY_OPENAI_BASE_URL) ?: defaults.openAiBaseUrl,
            openAiCompatibleKeys = values.getString(KEY_OPENAI_COMPATIBLE_KEYS)
                ?: defaults.openAiCompatibleKeys,
            openAiCompatibleModel = values.getString(KEY_OPENAI_COMPATIBLE_MODEL)
                ?: defaults.openAiCompatibleModel,
            openAiCompatibleBaseUrl = values.getString(KEY_OPENAI_COMPATIBLE_BASE_URL)
                ?: defaults.openAiCompatibleBaseUrl,
            compatibleProfiles = values.getString(KEY_COMPATIBLE_PROFILES)
                ?.let(::decodeCompatibleProfiles)
                ?: defaults.compatibleProfiles,
            compatibleProfileId = values.getString(KEY_COMPATIBLE_PROFILE_ID)
                ?: defaults.compatibleProfileId,
            anthropicKeys = values.getString(KEY_ANTHROPIC_KEYS) ?: defaults.anthropicKeys,
            anthropicModel = values.getString(KEY_ANTHROPIC_MODEL) ?: defaults.anthropicModel,
            deeplKeys = values.getString(KEY_DEEPL_KEYS) ?: defaults.deeplKeys,
            yandexCloudKeys = values.getString(KEY_YANDEX_CLOUD_KEYS)
                ?: defaults.yandexCloudKeys,
            yandexCloudFolderId = values.getString(KEY_YANDEX_CLOUD_FOLDER_ID)
                ?: defaults.yandexCloudFolderId,
            activePrompt = values.getString(KEY_ACTIVE_PROMPT) ?: defaults.activePrompt,
            mangaPrompt = values.getString(KEY_MANGA_PROMPT) ?: defaults.mangaPrompt,
            promptPresets = values.getString(KEY_PROMPT_PRESETS)
                ?.let(::decodePresets)
                ?: defaults.promptPresets,
            promptEnglishLocale = values.getBoolean(KEY_PROMPT_ENGLISH_LOCALE)
                ?: defaults.promptEnglishLocale,
            maxOutputTokens = values.getInt(KEY_MAX_OUTPUT_TOKENS)
                ?: defaults.maxOutputTokens,
            timeoutSeconds = values.getInt(KEY_TIMEOUT_SECONDS) ?: defaults.timeoutSeconds,
            maxAttempts = values.getInt(KEY_MAX_ATTEMPTS) ?: defaults.maxAttempts,
            maxCharsPerRequest = values.getInt(KEY_MAX_CHARS_PER_REQUEST)
                ?: defaults.maxCharsPerRequest,
            chunkConcurrency = values.getInt(KEY_CHUNK_CONCURRENCY)
                ?: defaults.chunkConcurrency,
            keyRoundRobin = values.getBoolean(KEY_KEY_ROUND_ROBIN)
                ?: defaults.keyRoundRobin,
            useJsonSchema = values.getBoolean(KEY_USE_JSON_SCHEMA) ?: defaults.useJsonSchema,
            parallelEnabled = values.getBoolean(KEY_PARALLEL_ENABLED)
                ?: defaults.parallelEnabled,
            parallelOrder = values.getString(KEY_PARALLEL_ORDER) ?: defaults.parallelOrder,
            novelPrompts = values.getString(KEY_NOVEL_PROMPTS)
                ?.let(::decodeNovelPrompts)
                ?: defaults.novelPrompts,
            pluginTranslation = values.getString(KEY_PLUGIN_TRANSLATION)
                ?.let(::decodeTranslationMap)
                ?: defaults.pluginTranslation,
            novelTranslation = values.getString(KEY_NOVEL_TRANSLATION)
                ?.let(::decodeTranslationMap)
                ?: defaults.novelTranslation,
            novelGlossaries = values.getString(KEY_NOVEL_GLOSSARIES)
                ?.let(::decodeGlossaryMap)
                ?: defaults.novelGlossaries,
            glossaryOffBooks = values.getString(KEY_GLOSSARY_OFF_BOOKS)
                ?.let(::decodeStringList)
                ?: defaults.glossaryOffBooks,
            autoEnableGlossaryTerms = values.getBoolean(KEY_GLOSSARY_AUTO_ENABLE)
                ?: defaults.autoEnableGlossaryTerms,
            // Legacy stores predate the new off default: a store that already
            // has settings saved but no glossary key keeps the old ON value.
            glossaryEnabled = values.getBoolean(KEY_GLOSSARY_ENABLED)
                ?: if (values.contains(KEY_APP_LANGUAGE)) true else defaults.glossaryEnabled,
            glossaryEnabledAt = values.getLong(KEY_GLOSSARY_ENABLED_AT)
                ?: defaults.glossaryEnabledAt,
            glossaryEditAt = values.getString(KEY_GLOSSARY_EDIT_AT)
                ?.let(::decodeGlossaryEditAt)
                ?: defaults.glossaryEditAt,
            translationFavorites = values.getString(KEY_TRANSLATION_FAVORITES)
                ?.let(::decodeStringList)
                ?: defaults.translationFavorites,
            translationRecentPairs = values.getString(KEY_TRANSLATION_RECENT_PAIRS)
                ?.let(::decodePairs)
                ?: defaults.translationRecentPairs,
            globalRegexRules = values.getString(KEY_GLOBAL_REGEX_RULES)
                ?.let(::decodeRules)
                ?: defaults.globalRegexRules,
            novelRegexRules = values.getString(KEY_NOVEL_REGEX_RULES)
                ?.let(::decodeNovelRules)
                ?: defaults.novelRegexRules,
            globalRegexApplyTo = values.getString(KEY_GLOBAL_REGEX_APPLY_TO)
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { RegexRuleScope.valueOf(it) }.getOrNull() },
            novelRegexApplyTo = values.getString(KEY_NOVEL_REGEX_APPLY_TO)
                ?.let(::decodeRegexApplyTo)
                ?: defaults.novelRegexApplyTo,
            nextRuleId = values.getLong(KEY_NEXT_RULE_ID) ?: defaults.nextRuleId,
            userAgent = values.getString(KEY_USER_AGENT) ?: defaults.userAgent,
            cloudflareBypass = values.getBoolean(KEY_CLOUDFLARE_BYPASS)
                ?: defaults.cloudflareBypass,
            catalogCoverBackfill = values.getBoolean(KEY_CATALOG_COVER_BACKFILL)
                ?: defaults.catalogCoverBackfill,
            downloadDelayMs = values.getInt(KEY_DOWNLOAD_DELAY_MS) ?: defaults.downloadDelayMs,
            autoBackup = values.getBoolean(KEY_AUTO_BACKUP) ?: defaults.autoBackup,
            backupDirectory = values.getString(KEY_BACKUP_DIRECTORY) ?: defaults.backupDirectory,
            backupMaxCount = values.getInt(KEY_BACKUP_MAX_COUNT) ?: defaults.backupMaxCount,
            backupIntervalMinutes = values.getInt(KEY_BACKUP_INTERVAL_MINUTES)
                ?: defaults.backupIntervalMinutes,
            backupIncludeImages = values.getBoolean(KEY_BACKUP_INCLUDE_IMAGES)
                ?: defaults.backupIncludeImages,
            backupIncludeSettings = values.getBoolean(KEY_BACKUP_INCLUDE_SETTINGS)
                ?: defaults.backupIncludeSettings,
            backupIncludeApiKeys = values.getBoolean(KEY_BACKUP_INCLUDE_API_KEYS)
                ?: defaults.backupIncludeApiKeys,
            backupIncludePlugins = values.getBoolean(KEY_BACKUP_INCLUDE_PLUGINS)
                ?: defaults.backupIncludePlugins,
            backupIncludeHistoryOnly = values.getBoolean(KEY_BACKUP_INCLUDE_HISTORY_ONLY)
                ?: defaults.backupIncludeHistoryOnly,
            backupLastTimestamp = values.getLong(KEY_BACKUP_LAST_TIMESTAMP)
                ?: defaults.backupLastTimestamp,
            autoBackupLastTimestamp = values.getLong(KEY_AUTO_BACKUP_LAST_TIMESTAMP)
                ?: defaults.autoBackupLastTimestamp,
            exportDirectory = values.getString(KEY_EXPORT_DIRECTORY) ?: defaults.exportDirectory,
            searchIndexVersion = values.getInt(KEY_SEARCH_INDEX_VERSION)
                ?: defaults.searchIndexVersion,
        )
        lastPersisted = loaded
        return loaded
    }

    fun save(settings: PersistedSettings): Boolean {
        if (settings == lastPersisted) return true
        val written = values.put(
            mapOf(
                KEY_APP_LANGUAGE to settings.appLanguage,
                KEY_VIDEO_VARIANT_BY_BOOK to encodeVideoVariants(settings.videoVariantByBook),
                KEY_VIDEO_AUTO_NEXT to settings.videoAutoNext,
                KEY_VIDEO_SEEK_STEP_MS to settings.videoSeekStepMs,
                KEY_VIDEO_CONTROLLER_AUTO_HIDE_MS to settings.videoControllerAutoHideMs,
                KEY_VIDEO_GESTURE_DRAG_THRESHOLD to
                    (settings.videoGestureDragThreshold * 100).roundToInt(),
                KEY_VIDEO_GESTURE_SWAPPED_SIDES to settings.videoGestureSwappedSides,
                KEY_VIDEO_GESTURE_DOUBLE_TAP to settings.videoGestureDoubleTap,
                KEY_VIDEO_GESTURE_VERTICAL_SWIPE to settings.videoGestureVerticalSwipe,
                KEY_VIDEO_GESTURE_LONG_PRESS_SPEED to settings.videoGestureLongPressSpeed,
                KEY_GRID_COLUMNS to settings.gridColumns,
                KEY_LIST_LAYOUT to settings.listLayout,
                KEY_LIBRARY_SHOW_CONTINUE to settings.libraryShowContinue,
                KEY_LIBRARY_CARD_PROGRESS to settings.libraryCardProgress,
                KEY_LIBRARY_CARD_SOURCE to settings.libraryCardSource,
                KEY_LIBRARY_CARD_DOWNLOADED to settings.libraryCardDownloaded,
                KEY_LIBRARY_DEFAULT_SHELF to settings.libraryDefaultShelf.name,
                KEY_BOOK_CHAPTER_ORDER to encodeBookChapterOrder(settings.bookChapterOrder),
                KEY_CARD_STYLE to settings.cardStyle.name,
                KEY_TEXT_SCALE to settings.textScale,
                KEY_UI_SCALE to settings.uiScale,
                KEY_NEWEST_FIRST to settings.newestFirst,
                KEY_LIBRARY_SORT to settings.librarySort.name,
                KEY_LIBRARY_SORT_DIR to settings.librarySortDir.name,
                KEY_DAILY_GOAL_MINUTES to settings.dailyGoalMinutes.coerceIn(5, 120),
                KEY_PINNED_SOURCES to encodeStringList(settings.pinnedSources),
                KEY_FILTER_PRESETS to encodeFilterPresets(settings.filterPresets),
                KEY_SEARCH_HISTORY to encodeSearchHistory(settings.searchHistory),
                KEY_SOURCE_OPEN_COUNTS to encodeSourceOpenCounts(settings.sourceOpenCounts),
                KEY_LAST_SOURCE_ID to settings.lastSourceId,
                KEY_APP_UPDATE_CHECK to settings.appUpdateCheck,
                KEY_APP_UPDATE_LAST_CHECKED_AT to settings.appUpdateLastCheckedAt,
                KEY_APP_UPDATE_SKIPPED_VERSION to settings.appUpdateSkippedVersion,
                KEY_APP_UPDATE_REMIND_AT to settings.appUpdateRemindAt,
                KEY_LIBRARY_AUTO_UPDATE to settings.libraryAutoUpdate,
                KEY_LIBRARY_LAST_RUN to settings.libraryLastRunAt,
                KEY_LIBRARY_LAST_RUN_FAILED to settings.libraryLastRunFailed,
                KEY_LIBRARY_LAST_CHECKED to settings.libraryLastChecked,
                KEY_LIBRARY_LAST_UPDATED to settings.libraryLastUpdated,
                KEY_LIBRARY_LAST_FAILED to settings.libraryLastFailed,
                KEY_LIBRARY_LAST_SKIPPED to settings.libraryLastSkipped,
                KEY_LIBRARY_INTERVAL_HOURS to settings.libraryIntervalHours,
                KEY_LIBRARY_UPDATE_SCOPE to settings.libraryUpdateScope.name,
                KEY_UPDATE_WIFI_ONLY to settings.updateWifiOnly,
                KEY_UPDATE_WHILE_CHARGING to settings.updateWhileCharging,
                KEY_LIBRARY_AUTO_DOWNLOAD to settings.libraryAutoDownload,
                KEY_DOWNLOAD_WIFI_ONLY to settings.downloadWifiOnly,
                KEY_DOWNLOAD_CHARGING_ONLY to settings.downloadChargingOnly,
                KEY_LIBRARY_MUTED_BOOKS to encodeStringList(settings.libraryMutedBooks),
                KEY_LIBRARY_RUN_HISTORY to encodeRunHistory(settings.libraryRunHistory),
                KEY_LIBRARY_QUIET_HOURS to settings.libraryQuietHours,
                KEY_LIBRARY_QUIET_START_HOUR to settings.libraryQuietStartHour.coerceIn(0, 23),
                KEY_LIBRARY_QUIET_END_HOUR to settings.libraryQuietEndHour.coerceIn(0, 23),
                KEY_LIBRARY_ERRORS_ONLY to settings.libraryErrorsOnly,
                KEY_LIBRARY_DAILY_DIGEST to settings.libraryDailyDigest,
                KEY_LIBRARY_DIGEST_LAST_DAY to settings.libraryDigestLastDay,
                KEY_LIBRARY_DIGEST_CHECKED to settings.libraryDigestChecked,
                KEY_LIBRARY_DIGEST_UPDATED to settings.libraryDigestUpdated,
                KEY_LIBRARY_DIGEST_FAILED to settings.libraryDigestFailed,
                KEY_LIBRARY_DIGEST_NEW_CHAPTERS to settings.libraryDigestNewChapters,
                KEY_TRANSLATION_GLOBAL_MODE to settings.translationGlobalMode,
                KEY_GLOBAL_SOURCE to settings.globalSource,
                KEY_GLOBAL_TARGET to settings.globalTarget,
                KEY_PROVIDER to settings.provider,
                KEY_MANGA_MODE to settings.mangaTranslationMode,
                KEY_MANGA_AHEAD to settings.mangaTranslationAhead,
                KEY_GOOGLE_PA_KEYS to settings.googlePaKeys,
                KEY_GEMINI_KEYS to settings.geminiKeys,
                KEY_GEMINI_MODEL to settings.geminiModel,
                KEY_OPENAI_KEYS to settings.openAiKeys,
                KEY_OPENAI_MODEL to settings.openAiModel,
                KEY_OPENAI_BASE_URL to settings.openAiBaseUrl,
                KEY_OPENAI_COMPATIBLE_KEYS to settings.openAiCompatibleKeys,
                KEY_OPENAI_COMPATIBLE_MODEL to settings.openAiCompatibleModel,
                KEY_OPENAI_COMPATIBLE_BASE_URL to settings.openAiCompatibleBaseUrl,
                KEY_COMPATIBLE_PROFILES to encodeCompatibleProfiles(settings.compatibleProfiles),
                KEY_COMPATIBLE_PROFILE_ID to settings.compatibleProfileId,
                KEY_ANTHROPIC_KEYS to settings.anthropicKeys,
                KEY_ANTHROPIC_MODEL to settings.anthropicModel,
                KEY_DEEPL_KEYS to settings.deeplKeys,
                KEY_YANDEX_CLOUD_KEYS to settings.yandexCloudKeys,
                KEY_YANDEX_CLOUD_FOLDER_ID to settings.yandexCloudFolderId,
                KEY_ACTIVE_PROMPT to settings.activePrompt,
                KEY_MANGA_PROMPT to settings.mangaPrompt,
                KEY_PROMPT_PRESETS to encodePresets(settings.promptPresets),
                KEY_PROMPT_ENGLISH_LOCALE to settings.promptEnglishLocale,
                KEY_MAX_OUTPUT_TOKENS to settings.maxOutputTokens,
                KEY_TIMEOUT_SECONDS to settings.timeoutSeconds,
                KEY_MAX_ATTEMPTS to settings.maxAttempts,
                KEY_MAX_CHARS_PER_REQUEST to settings.maxCharsPerRequest,
                KEY_CHUNK_CONCURRENCY to settings.chunkConcurrency,
                KEY_KEY_ROUND_ROBIN to settings.keyRoundRobin,
                KEY_USE_JSON_SCHEMA to settings.useJsonSchema,
                KEY_PARALLEL_ENABLED to settings.parallelEnabled,
                KEY_PARALLEL_ORDER to settings.parallelOrder,
                KEY_NOVEL_PROMPTS to encodeNovelPrompts(settings.novelPrompts),
                KEY_PLUGIN_TRANSLATION to encodeTranslationMap(settings.pluginTranslation),
                KEY_NOVEL_TRANSLATION to encodeTranslationMap(settings.novelTranslation),
                KEY_NOVEL_GLOSSARIES to encodeGlossaryMap(settings.novelGlossaries),
                KEY_GLOSSARY_OFF_BOOKS to encodeStringList(settings.glossaryOffBooks),
                KEY_GLOSSARY_AUTO_ENABLE to settings.autoEnableGlossaryTerms,
                KEY_GLOSSARY_ENABLED to settings.glossaryEnabled,
                KEY_GLOSSARY_ENABLED_AT to settings.glossaryEnabledAt,
                KEY_GLOSSARY_EDIT_AT to encodeGlossaryEditAt(settings.glossaryEditAt),
                KEY_TRANSLATION_FAVORITES to encodeStringList(settings.translationFavorites),
                KEY_TRANSLATION_RECENT_PAIRS to encodePairs(settings.translationRecentPairs),
                KEY_GLOBAL_REGEX_RULES to encodeRules(settings.globalRegexRules),
                KEY_NOVEL_REGEX_RULES to encodeNovelRules(settings.novelRegexRules),
                KEY_GLOBAL_REGEX_APPLY_TO to (settings.globalRegexApplyTo?.name ?: ""),
                KEY_NOVEL_REGEX_APPLY_TO to encodeRegexApplyTo(settings.novelRegexApplyTo),
                KEY_NEXT_RULE_ID to settings.nextRuleId,
                KEY_USER_AGENT to settings.userAgent,
                KEY_CLOUDFLARE_BYPASS to settings.cloudflareBypass,
                KEY_CATALOG_COVER_BACKFILL to settings.catalogCoverBackfill,
                KEY_DOWNLOAD_DELAY_MS to settings.downloadDelayMs,
                KEY_AUTO_BACKUP to settings.autoBackup,
                KEY_BACKUP_DIRECTORY to settings.backupDirectory,
                KEY_BACKUP_MAX_COUNT to settings.backupMaxCount,
                KEY_BACKUP_INTERVAL_MINUTES to settings.backupIntervalMinutes,
                KEY_BACKUP_INCLUDE_IMAGES to settings.backupIncludeImages,
                KEY_BACKUP_INCLUDE_SETTINGS to settings.backupIncludeSettings,
                KEY_BACKUP_INCLUDE_API_KEYS to settings.backupIncludeApiKeys,
                KEY_BACKUP_INCLUDE_PLUGINS to settings.backupIncludePlugins,
                KEY_BACKUP_INCLUDE_HISTORY_ONLY to settings.backupIncludeHistoryOnly,
                KEY_BACKUP_LAST_TIMESTAMP to settings.backupLastTimestamp,
                KEY_AUTO_BACKUP_LAST_TIMESTAMP to settings.autoBackupLastTimestamp,
                KEY_EXPORT_DIRECTORY to settings.exportDirectory,
                KEY_SEARCH_INDEX_VERSION to settings.searchIndexVersion,
            ),
        )
        if (written) lastPersisted = settings
        return written
    }

    companion object {
        const val PREFS_NAME = "eireader_settings"

        private const val KEY_APP_LANGUAGE = "APP_LANGUAGE_CODE"
        private const val KEY_VIDEO_VARIANT_BY_BOOK = "VIDEO_VARIANT_BOOK_QUALITY_MAP"
        private const val KEY_VIDEO_AUTO_NEXT = "VIDEO_AUTO_NEXT_ENABLED"
        private const val KEY_VIDEO_SEEK_STEP_MS = "VIDEO_SEEK_STEP_MS"
        private const val KEY_VIDEO_CONTROLLER_AUTO_HIDE_MS = "VIDEO_CONTROLLER_AUTO_HIDE_MS"
        private const val KEY_VIDEO_GESTURE_DRAG_THRESHOLD = "VIDEO_GESTURE_DRAG_THRESHOLD"
        private const val KEY_VIDEO_GESTURE_SWAPPED_SIDES = "VIDEO_GESTURE_SWAPPED_SIDES"
        private const val KEY_VIDEO_GESTURE_DOUBLE_TAP = "VIDEO_GESTURE_DOUBLE_TAP"
        private const val KEY_VIDEO_GESTURE_VERTICAL_SWIPE = "VIDEO_GESTURE_VERTICAL_SWIPE"
        private const val KEY_VIDEO_GESTURE_LONG_PRESS_SPEED = "VIDEO_GESTURE_LONG_PRESS_SPEED"
        private const val KEY_GRID_COLUMNS = "BOOKS_GRID_COLUMNS"
        private const val KEY_DAILY_GOAL_MINUTES = "DASHBOARD_DAILY_GOAL_MINUTES"
        private const val KEY_LIST_LAYOUT = "BOOKS_LIST_LAYOUT_MODE"
        private const val KEY_LIBRARY_SHOW_CONTINUE = "LIBRARY_SHOW_CONTINUE"
        private const val KEY_LIBRARY_CARD_PROGRESS = "LIBRARY_CARD_PROGRESS"
        private const val KEY_LIBRARY_CARD_SOURCE = "LIBRARY_CARD_SOURCE"
        private const val KEY_LIBRARY_CARD_DOWNLOADED = "LIBRARY_CARD_DOWNLOADED"
        private const val KEY_LIBRARY_DEFAULT_SHELF = "LIBRARY_DEFAULT_SHELF"
        private const val KEY_BOOK_CHAPTER_ORDER = "BOOK_CHAPTER_ORDER"
        private const val KEY_CARD_STYLE = "LIBRARY_CARD_STYLE"
        // Builds before this key existed stored the card style under the retired
        // source-strip key, so it is still read once and rewritten under the new
        // key on the next save.
        private const val KEY_CARD_STYLE_LEGACY = "LIBRARY_SOURCE_STRIP_POSITION"
        private const val KEY_UI_SCALE = "UI_SCALE"
        private const val KEY_TEXT_SCALE = "TEXT_SCALE"
        private const val KEY_NEWEST_FIRST = "CHAPTERS_SORT_ASCENDING"
        private const val KEY_LIBRARY_SORT = "LIBRARY_DEFAULT_SORT"
        private const val KEY_LIBRARY_SORT_DIR = "LIBRARY_DEFAULT_SORT_DIR"
        private const val KEY_PINNED_SOURCES = "FINDER_PINNED_SOURCES"
        private const val KEY_FILTER_PRESETS = "FINDER_FILTER_PRESETS"
        private const val KEY_SEARCH_HISTORY = "FINDER_SEARCH_HISTORY"
        private const val KEY_SOURCE_OPEN_COUNTS = "FINDER_SOURCE_OPEN_COUNTS"
        private const val KEY_LAST_SOURCE_ID = "FINDER_LAST_SOURCE_ID"
        private const val KEY_APP_UPDATE_CHECK = "GLOBAL_APP_UPDATER_CHECKER_ENABLED"
        private const val KEY_APP_UPDATE_LAST_CHECKED_AT = "GLOBAL_APP_UPDATER_LAST_CHECKED_AT"
        private const val KEY_APP_UPDATE_SKIPPED_VERSION = "GLOBAL_APP_UPDATER_SKIPPED_VERSION"
        private const val KEY_APP_UPDATE_REMIND_AT = "GLOBAL_APP_UPDATER_REMIND_AT"
        private const val KEY_LIBRARY_AUTO_UPDATE = "GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_ENABLED"
        private const val KEY_LIBRARY_LAST_RUN = "GLOBAL_APP_LIBRARY_LAST_RUN_AT"
        private const val KEY_LIBRARY_LAST_RUN_FAILED = "GLOBAL_APP_LIBRARY_LAST_RUN_FAILED"
        private const val KEY_LIBRARY_LAST_CHECKED = "GLOBAL_APP_LIBRARY_LAST_CHECKED"
        private const val KEY_LIBRARY_LAST_UPDATED = "GLOBAL_APP_LIBRARY_LAST_UPDATED"
        private const val KEY_LIBRARY_LAST_FAILED = "GLOBAL_APP_LIBRARY_LAST_FAILED"
        private const val KEY_LIBRARY_LAST_SKIPPED = "GLOBAL_APP_LIBRARY_LAST_SKIPPED"
        private const val KEY_LIBRARY_INTERVAL_HOURS = "GLOBAL_APP_AUTOMATIC_LIBRARY_UPDATES_INTERVAL_HOURS"
        private const val KEY_LIBRARY_UPDATE_SCOPE = "GLOBAL_APP_LIBRARY_UPDATE_SCOPE"
        private const val KEY_UPDATE_WIFI_ONLY = "GLOBAL_APP_UPDATES_WIFI_ONLY"
        private const val KEY_UPDATE_WHILE_CHARGING = "GLOBAL_APP_UPDATES_WHILE_CHARGING"
        private const val KEY_LIBRARY_AUTO_DOWNLOAD = "GLOBAL_APP_LIBRARY_AUTO_DOWNLOAD"
        private const val KEY_DOWNLOAD_WIFI_ONLY = "GLOBAL_APP_DOWNLOAD_WIFI_ONLY"
        private const val KEY_DOWNLOAD_CHARGING_ONLY = "GLOBAL_APP_DOWNLOAD_CHARGING_ONLY"
        private const val KEY_LIBRARY_MUTED_BOOKS = "GLOBAL_APP_LIBRARY_MUTED_BOOKS"
        private const val KEY_LIBRARY_RUN_HISTORY = "GLOBAL_APP_LIBRARY_RUN_HISTORY"
        private const val KEY_LIBRARY_QUIET_HOURS = "GLOBAL_APP_LIBRARY_QUIET_HOURS"
        private const val KEY_LIBRARY_QUIET_START_HOUR = "GLOBAL_APP_LIBRARY_QUIET_START_HOUR"
        private const val KEY_LIBRARY_QUIET_END_HOUR = "GLOBAL_APP_LIBRARY_QUIET_END_HOUR"
        private const val KEY_LIBRARY_ERRORS_ONLY = "GLOBAL_APP_LIBRARY_ERRORS_ONLY"
        private const val KEY_LIBRARY_DAILY_DIGEST = "GLOBAL_APP_LIBRARY_DAILY_DIGEST"
        private const val KEY_LIBRARY_DIGEST_LAST_DAY = "GLOBAL_APP_LIBRARY_DIGEST_LAST_DAY"
        private const val KEY_LIBRARY_DIGEST_CHECKED = "GLOBAL_APP_LIBRARY_DIGEST_CHECKED"
        private const val KEY_LIBRARY_DIGEST_UPDATED = "GLOBAL_APP_LIBRARY_DIGEST_UPDATED"
        private const val KEY_LIBRARY_DIGEST_FAILED = "GLOBAL_APP_LIBRARY_DIGEST_FAILED"
        private const val KEY_LIBRARY_DIGEST_NEW_CHAPTERS = "GLOBAL_APP_LIBRARY_DIGEST_NEW_CHAPTERS"
        private const val KEY_TRANSLATION_GLOBAL_MODE = "TRANSLATION_GLOBAL_MODE"
        private const val KEY_GLOBAL_SOURCE = "GLOBAL_TRANSLATION_PREFERRED_SOURCE"
        private const val KEY_GLOBAL_TARGET = "GLOBAL_TRANSLATION_PREFERRED_TARGET"
        private const val KEY_PROVIDER = "TRANSLATION_PROVIDER"
        private const val KEY_MANGA_MODE = "MANGA_TRANSLATION_MODE"
        private const val KEY_MANGA_AHEAD = "MANGA_TRANSLATION_AHEAD"
        private const val KEY_GOOGLE_PA_KEYS = "TRANSLATION_GOOGLE_PA_KEYS"
        private const val KEY_GEMINI_KEYS = "TRANSLATION_GEMINI_KEYS"
        private const val KEY_GEMINI_MODEL = "TRANSLATION_GEMINI_MODEL"
        private const val KEY_OPENAI_KEYS = "TRANSLATION_OPENAI_KEYS"
        private const val KEY_OPENAI_MODEL = "TRANSLATION_OPENAI_MODEL"
        private const val KEY_OPENAI_BASE_URL = "TRANSLATION_OPENAI_BASE_URL"
        private const val KEY_OPENAI_COMPATIBLE_KEYS = "TRANSLATION_OPENAI_COMPATIBLE_KEYS"
        private const val KEY_OPENAI_COMPATIBLE_MODEL = "TRANSLATION_OPENAI_COMPATIBLE_MODEL"
        private const val KEY_OPENAI_COMPATIBLE_BASE_URL = "TRANSLATION_OPENAI_COMPATIBLE_BASE_URL"
        private const val KEY_COMPATIBLE_PROFILES = "TRANSLATION_COMPATIBLE_PROFILES"
        private const val KEY_COMPATIBLE_PROFILE_ID = "TRANSLATION_COMPATIBLE_PROFILE_ID"
        private const val KEY_ANTHROPIC_KEYS = "TRANSLATION_ANTHROPIC_KEYS"
        private const val KEY_ANTHROPIC_MODEL = "TRANSLATION_ANTHROPIC_MODEL"
        private const val KEY_DEEPL_KEYS = "TRANSLATION_DEEPL_KEYS"
        private const val KEY_YANDEX_CLOUD_KEYS = "TRANSLATION_YANDEX_CLOUD_KEYS"
        private const val KEY_YANDEX_CLOUD_FOLDER_ID = "TRANSLATION_YANDEX_CLOUD_FOLDER_ID"
        private const val KEY_ACTIVE_PROMPT = "TRANSLATION_ACTIVE_SYSTEM_PROMPT"
        private const val KEY_MANGA_PROMPT = "TRANSLATION_MANGA_SYSTEM_PROMPT"
        private const val KEY_PROMPT_PRESETS = "TRANSLATION_PROMPT_PRESETS"
        private const val KEY_PROMPT_ENGLISH_LOCALE = "TRANSLATION_PROMPT_USE_ENGLISH_LOCALE"
        private const val KEY_MAX_OUTPUT_TOKENS = "TRANSLATION_MAX_OUTPUT_TOKENS"
        private const val KEY_TIMEOUT_SECONDS = "TRANSLATION_TIMEOUT_SECONDS"
        private const val KEY_MAX_ATTEMPTS = "TRANSLATION_MAX_ATTEMPTS"
        private const val KEY_MAX_CHARS_PER_REQUEST = "TRANSLATION_MAX_CHARS_PER_REQUEST"
        private const val KEY_CHUNK_CONCURRENCY = "TRANSLATION_CHUNK_CONCURRENCY"
        private const val KEY_KEY_ROUND_ROBIN = "TRANSLATION_KEY_ROUND_ROBIN"
        private const val KEY_USE_JSON_SCHEMA = "TRANSLATION_USE_JSON_SCHEMA"
        private const val KEY_PARALLEL_ENABLED = "TRANSLATION_PARALLEL_ENABLED"
        private const val KEY_PARALLEL_ORDER = "TRANSLATION_PARALLEL_ORDER"
        private const val KEY_NOVEL_PROMPTS = "TRANSLATION_NOVEL_PROMPTS"
        private const val KEY_PLUGIN_TRANSLATION = "TRANSLATION_PLUGIN_MAP"
        private const val KEY_NOVEL_TRANSLATION = "TRANSLATION_BOOK_ENABLED_MAP"
        private const val KEY_NOVEL_GLOSSARIES = "TRANSLATION_BOOK_GLOSSARIES"
        private const val KEY_GLOSSARY_OFF_BOOKS = "TRANSLATION_BOOK_GLOSSARY_OFF"
        private const val KEY_GLOSSARY_AUTO_ENABLE = "TRANSLATION_GLOSSARY_AUTO_ENABLE_TERMS"
        private const val KEY_GLOSSARY_ENABLED = "TRANSLATION_GLOSSARY_ENABLED"
        private const val KEY_GLOSSARY_ENABLED_AT = "TRANSLATION_GLOSSARY_ENABLED_AT"
        private const val KEY_GLOSSARY_EDIT_AT = "TRANSLATION_GLOSSARY_EDIT_AT"
        private const val KEY_TRANSLATION_FAVORITES = "TRANSLATION_FAVORITE_LANGUAGES"
        private const val KEY_TRANSLATION_RECENT_PAIRS = "TRANSLATION_RECENT_PAIRS"
        private const val KEY_GLOBAL_REGEX_RULES = "USER_REGEX_CLEANUP_RULES"
        private const val KEY_NOVEL_REGEX_RULES = "USER_REGEX_CLEANUP_RULES_PER_NOVEL"
        private const val KEY_GLOBAL_REGEX_APPLY_TO = "USER_REGEX_CLEANUP_APPLY_TO"
        private const val KEY_NOVEL_REGEX_APPLY_TO = "USER_REGEX_CLEANUP_APPLY_TO_PER_NOVEL"
        private const val KEY_NEXT_RULE_ID = "USER_REGEX_CLEANUP_NEXT_ID"
        private const val KEY_USER_AGENT = "SCRAPER_USER_AGENT"
        private const val KEY_CLOUDFLARE_BYPASS = "CLOUDFLARE_BYPASS_ENABLED"
        private const val KEY_CATALOG_COVER_BACKFILL = "CATALOG_COVER_BACKFILL"
        private const val KEY_DOWNLOAD_DELAY_MS = "DOWNLOAD_DELAY_MS"
        private const val KEY_AUTO_BACKUP = "BACKUP_AUTO_ENABLED"
        private const val KEY_BACKUP_DIRECTORY = "BACKUP_DIRECTORY_URI"
        private const val KEY_BACKUP_MAX_COUNT = "BACKUP_MAX_COUNT"
        private const val KEY_BACKUP_INTERVAL_MINUTES = "BACKUP_INTERVAL_MINUTES"
        private const val KEY_BACKUP_INCLUDE_IMAGES = "BACKUP_INCLUDE_IMAGES"
        private const val KEY_BACKUP_INCLUDE_SETTINGS = "BACKUP_INCLUDE_SETTINGS"
        private const val KEY_BACKUP_INCLUDE_API_KEYS = "BACKUP_INCLUDE_API_KEYS"
        private const val KEY_BACKUP_INCLUDE_PLUGINS = "BACKUP_INCLUDE_PLUGINS"
        private const val KEY_BACKUP_INCLUDE_HISTORY_ONLY = "BACKUP_INCLUDE_HISTORY_ONLY"
        private const val KEY_BACKUP_LAST_TIMESTAMP = "BACKUP_LAST_TIMESTAMP"
        private const val KEY_AUTO_BACKUP_LAST_TIMESTAMP = "BACKUP_AUTO_LAST_TIMESTAMP"
        private const val KEY_EXPORT_DIRECTORY = "EXPORT_DIRECTORY_URI"
        private const val KEY_SEARCH_INDEX_VERSION = "SEARCH_INDEX_VERSION"

        // Length-prefixed encoding keeps arbitrary prompt text (colons,
        // newlines, separators) intact without adding a JSON dependency.
        // Kept on the original per-field format so presets written before the
        // rest of the settings snapshot became durable still load.
        internal fun encodePresets(presets: List<Pair<String, String>>): String =
            buildString {
                presets.forEach { (name, prompt) ->
                    append(name.length).append(':').append(name)
                    append(prompt.length).append(':').append(prompt)
                }
            }

        internal fun decodePresets(raw: String): List<Pair<String, String>> {
            val result = ArrayList<Pair<String, String>>()
            var index = 0
            while (index < raw.length) {
                val nameColon = raw.indexOf(':', index)
                if (nameColon < 0) break
                val nameLength = raw.substring(index, nameColon).toIntOrNull() ?: break
                val nameStart = nameColon + 1
                val nameEnd = nameStart + nameLength
                if (nameEnd > raw.length) break
                val promptColon = raw.indexOf(':', nameEnd)
                if (promptColon < 0) break
                val promptLength = raw.substring(nameEnd, promptColon).toIntOrNull() ?: break
                val promptStart = promptColon + 1
                val promptEnd = promptStart + promptLength
                if (promptEnd > raw.length) break
                result += raw.substring(nameStart, nameEnd) to raw.substring(promptStart, promptEnd)
                index = promptEnd
            }
            return result
        }

        internal fun encodeStringList(values: List<String>): String =
            encodeRecords(values.map(::listOf))

        internal fun decodeStringList(raw: String): List<String> =
            decodeRecords(raw).mapNotNull { it.firstOrNull() }

        internal fun encodeRunHistory(history: List<LibraryRunRecord>): String =
            encodeRecords(
                history.map {
                    listOf(
                        it.at.toString(),
                        it.checked.toString(),
                        it.updated.toString(),
                        it.failed.toString(),
                        it.skipped.toString(),
                        it.newChapters.toString(),
                    )
                },
            )

        internal fun decodeRunHistory(raw: String): List<LibraryRunRecord> =
            decodeRecords(raw).mapNotNull { fields ->
                if (fields.size < 5) return@mapNotNull null
                LibraryRunRecord(
                    at = fields[0].toLongOrNull() ?: return@mapNotNull null,
                    checked = fields[1].toIntOrNull() ?: return@mapNotNull null,
                    updated = fields[2].toIntOrNull() ?: return@mapNotNull null,
                    failed = fields[3].toIntOrNull() ?: return@mapNotNull null,
                    skipped = fields[4].toIntOrNull() ?: return@mapNotNull null,
                    newChapters = fields.getOrNull(5)?.toIntOrNull() ?: 0,
                )
            }

        internal fun encodeBookChapterOrder(map: Map<String, Boolean>): String =
            encodeRecords(map.map { (bookUrl, newestFirst) -> listOf(bookUrl, newestFirst.toString()) })

        internal fun decodeBookChapterOrder(raw: String): Map<String, Boolean> {
            val result = linkedMapOf<String, Boolean>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2 || fields[0].isBlank()) return@forEach
                fields[1].toBooleanStrictOrNull()?.let { result[fields[0]] = it }
            }
            return result
        }

        internal fun encodeVideoVariants(map: Map<String, String>): String =
            encodeRecords(map.map { (bookUrl, quality) -> listOf(bookUrl, quality) })

        internal fun decodeVideoVariants(raw: String): Map<String, String> {
            val result = linkedMapOf<String, String>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2 || fields[0].isBlank()) return@forEach
                result[fields[0]] = fields[1]
            }
            return result
        }

        internal fun encodePairs(pairs: List<TranslationPair>): String =
            encodeRecords(pairs.map { listOf(it.source, it.target) })

        internal fun decodePairs(raw: String): List<TranslationPair> =
            decodeRecords(raw).mapNotNull { fields ->
                if (fields.size < 2) null else TranslationPair(fields[0], fields[1])
            }

        internal fun encodeRules(rules: List<RegexRule>): String =
            encodeRecords(rules.map(::ruleFields))

        internal fun decodeRules(raw: String): List<RegexRule> =
            decodeRecords(raw).mapNotNull(::ruleFromFields)

        internal fun encodeNovelPrompts(prompts: List<NovelPrompt>): String =
            encodeRecords(
                prompts.map { listOf(it.bookUrl, it.title, it.prompt, it.append.toString()) },
            )

        internal fun decodeNovelPrompts(raw: String): List<NovelPrompt> =
            decodeRecords(raw).mapNotNull { fields ->
                if (fields.size < 4) return@mapNotNull null
                NovelPrompt(
                    bookUrl = fields[0],
                    title = fields[1],
                    prompt = fields[2],
                    append = fields[3].toBooleanStrictOrNull() ?: false,
                )
            }

        internal fun encodeTranslationMap(map: Map<String, TranslationConfig>): String =
            encodeRecords(map.map { (key, config) -> listOf(key) + translationFields(config) })

        internal fun decodeTranslationMap(raw: String): Map<String, TranslationConfig> {
            val result = linkedMapOf<String, TranslationConfig>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 11) return@forEach
                result[fields[0]] = translationFromFields(fields.drop(1))
            }
            return result
        }

        internal fun encodeGlossaryEditAt(map: Map<String, Long>): String =
            encodeRecords(map.map { (key, at) -> listOf(key, at.toString()) })

        internal fun decodeGlossaryEditAt(raw: String): Map<String, Long> {
            val result = linkedMapOf<String, Long>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2 || fields[0].isBlank()) return@forEach
                fields[1].toLongOrNull()?.let { result[fields[0]] = it }
            }
            return result
        }

        internal fun encodeGlossaryMap(map: Map<String, List<GlossaryTerm>>): String =
            encodeRecords(
                map.flatMap { (bookUrl, terms) ->
                    if (terms.isEmpty()) listOf(listOf(bookUrl, "", "", "", ""))
                    else terms.map { term ->
                        listOf(bookUrl, term.source, term.target, term.note, term.enabled.toString())
                    }
                },
            )

        internal fun decodeGlossaryMap(raw: String): Map<String, List<GlossaryTerm>> {
            val result = linkedMapOf<String, MutableList<GlossaryTerm>>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 5 || fields[0].isBlank()) return@forEach
                val terms = result.getOrPut(fields[0]) { mutableListOf() }
                if (fields[1].isNotEmpty() || fields[2].isNotEmpty()) {
                    terms += GlossaryTerm(
                        source = fields[1],
                        target = fields[2],
                        note = fields[3],
                        enabled = fields[4].toBooleanStrictOrNull() ?: true,
                    )
                }
            }
            return result.mapValues { (_, terms) -> terms.toList() }
        }

        internal fun encodeCompatibleProfiles(profiles: List<CompatibleProfile>): String =
            encodeRecords(
                profiles.map {
                    listOf(
                        it.id,
                        it.name,
                        it.baseUrl,
                        it.model,
                        it.keys,
                        it.timeoutSeconds.toString(),
                        it.maxAttempts.toString(),
                        it.maxCharsPerRequest.toString(),
                        it.chunkConcurrency.toString(),
                        it.maxOutputTokens.toString(),
                    )
                },
            )

        internal fun decodeCompatibleProfiles(raw: String): List<CompatibleProfile> =
            decodeRecords(raw).mapNotNull { fields ->
                if (fields.size < 5 || fields[0].isBlank()) {
                    null
                } else {
                    // Records saved before per-profile limits simply end at the
                    // key field; missing numbers mean "follow the global ones".
                    CompatibleProfile(
                        id = fields[0],
                        name = fields[1],
                        baseUrl = fields[2],
                        model = fields[3],
                        keys = fields[4],
                        timeoutSeconds = fields.getOrNull(5)?.toIntOrNull() ?: 0,
                        maxAttempts = fields.getOrNull(6)?.toIntOrNull() ?: 0,
                        maxCharsPerRequest = fields.getOrNull(7)?.toIntOrNull() ?: 0,
                        chunkConcurrency = fields.getOrNull(8)?.toIntOrNull() ?: 0,
                        maxOutputTokens = fields.getOrNull(9)?.toIntOrNull() ?: 0,
                    )
                }
            }

        internal fun encodeNovelRules(map: Map<String, List<RegexRule>>): String =
            encodeRecords(
                map.flatMap { (key, rules) -> rules.map { listOf(key) + ruleFields(it) } },
            )

        internal fun encodeRegexApplyTo(map: Map<String, RegexRuleScope>): String =
            encodeRecords(map.map { (key, target) -> listOf(key, target.name) })

        internal fun decodeRegexApplyTo(raw: String): Map<String, RegexRuleScope> {
            val result = linkedMapOf<String, RegexRuleScope>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2) return@forEach
                val target = runCatching { RegexRuleScope.valueOf(fields[1]) }.getOrNull()
                    ?: return@forEach
                result[fields[0]] = target
            }
            return result
        }

        internal fun encodeFilterPresets(map: Map<String, List<FilterPreset>>): String =
            encodeRecords(
                map.flatMap { (sourceId, presets) ->
                    presets.map { listOf(sourceId) + presetFields(it) }
                },
            )

        internal fun encodeSearchHistory(map: Map<String, List<String>>): String =
            encodeRecords(
                map.flatMap { (key, history) -> history.map { listOf(key, it) } },
            )

        internal fun decodeSearchHistory(raw: String): Map<String, List<String>> {
            val result = linkedMapOf<String, MutableList<String>>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2) return@forEach
                result.getOrPut(fields[0]) { mutableListOf() }.add(fields[1])
            }
            return result
        }

        internal fun encodeSourceOpenCounts(map: Map<String, Int>): String =
            encodeRecords(map.map { (id, count) -> listOf(id, count.toString()) })

        internal fun decodeSourceOpenCounts(raw: String): Map<String, Int> {
            val result = linkedMapOf<String, Int>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 2 || fields[0].isBlank()) return@forEach
                val count = fields[1].toIntOrNull()?.takeIf { it > 0 } ?: return@forEach
                result[fields[0]] = count
            }
            return result
        }

        internal fun decodeFilterPresets(raw: String): Map<String, List<FilterPreset>> {
            val result = linkedMapOf<String, MutableList<FilterPreset>>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 6) return@forEach
                val preset = presetFromFields(fields.drop(1)) ?: return@forEach
                result.getOrPut(fields[0]) { mutableListOf() }.add(preset)
            }
            return result
        }

        internal fun decodeNovelRules(raw: String): Map<String, List<RegexRule>> {
            val result = linkedMapOf<String, MutableList<RegexRule>>()
            decodeRecords(raw).forEach { fields ->
                if (fields.size < 7) return@forEach
                val rule = ruleFromFields(fields.drop(1)) ?: return@forEach
                result.getOrPut(fields[0]) { mutableListOf() }.add(rule)
            }
            return result
        }

        // Old records end after the genre list. New records append this marker
        // and the plugin values so old presets keep decoding unchanged.
        private const val PluginValuesMarker = "\u0000plugin-values"

        private fun presetFields(preset: FilterPreset): List<String> {
            val pluginValues = preset.filters.pluginValues.filterValues { it.isNotEmpty() }
            val pluginEntries = pluginValues.toSortedMap().entries.flatMap { (key, values) ->
                listOf(key, values.size.toString()) + values
            }
            return listOf(
                preset.name,
                preset.filters.sort.name,
                preset.filters.descending.toString(),
                preset.filters.ongoingOnly.toString(),
                preset.filters.query,
            ) + preset.filters.genres.toList() +
                listOf(PluginValuesMarker, pluginValues.size.toString()) +
                pluginEntries
        }

        private fun presetFromFields(fields: List<String>): FilterPreset? {
            if (fields.size < 5) return null
            val marker = (5 until fields.size).firstOrNull { fields[it] == PluginValuesMarker }
            val genresEnd = marker ?: fields.size
            val pluginValues = if (marker == null) {
                emptyMap()
            } else {
                decodePluginValues(fields, marker + 1)
            }
            return FilterPreset(
                name = fields[0],
                filters = CatalogFilters(
                    query = fields[4],
                    sort = CatalogSort.entries.firstOrNull { it.name == fields[1] }
                        ?: CatalogSort.Popular,
                    descending = fields[2].toBooleanStrictOrNull() ?: true,
                    ongoingOnly = fields[3].toBooleanStrictOrNull() ?: false,
                    genres = fields.subList(5, genresEnd).filter { it.isNotBlank() }.toSet(),
                    pluginValues = pluginValues,
                ),
            )
        }

        private fun decodePluginValues(
            fields: List<String>,
            start: Int,
        ): Map<String, List<String>> {
            val count = fields.getOrNull(start)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val result = linkedMapOf<String, List<String>>()
            var index = start + 1
            repeat(count) {
                val key = fields.getOrNull(index++) ?: return@repeat
                val size = fields.getOrNull(index++)?.toIntOrNull()?.coerceAtLeast(0) ?: return@repeat
                val end = minOf(index + size, fields.size)
                val values = fields.subList(index, end)
                index = end
                if (key.isNotBlank() && values.isNotEmpty()) result[key] = values.toList()
            }
            return result
        }

        private fun ruleFields(rule: RegexRule): List<String> = listOf(
            rule.id.toString(),
            rule.pattern,
            rule.replacement,
            rule.description,
            rule.enabled.toString(),
            rule.wholeWords.toString(),
            rule.scope.name,
        )

        private fun ruleFromFields(fields: List<String>): RegexRule? {
            if (fields.size < 6) return null
            return RegexRule(
                id = fields[0].toLongOrNull() ?: return null,
                pattern = fields[1],
                replacement = fields[2],
                description = fields[3],
                enabled = fields[4].toBooleanStrictOrNull() ?: true,
                wholeWords = fields[5].toBooleanStrictOrNull() ?: false,
                // Records written before rule scopes existed mean NoveLA's
                // "apply to both" behaviour.
                scope = fields.getOrNull(6)
                    ?.let { runCatching { RegexRuleScope.valueOf(it) }.getOrNull() }
                    ?: RegexRuleScope.Both,
            )
        }

        private fun translationFields(config: TranslationConfig): List<String> = listOf(
            config.enabled.toString(),
            config.source,
            config.target,
            config.provider,
            config.full.toString(),
            config.prompt,
            config.hideLibrary.toString(),
            config.hideHistory.toString(),
            config.hideCatalog.toString(),
            config.hideSearch.toString(),
            config.chapterTitles.toString(),
        )

        private fun translationFromFields(fields: List<String>): TranslationConfig =
            TranslationConfig(
                enabled = fields[0].toBooleanStrictOrNull() ?: false,
                source = fields[1],
                target = fields[2],
                provider = fields[3],
                full = fields[4].toBooleanStrictOrNull() ?: false,
                prompt = fields[5],
                hideLibrary = fields[6].toBooleanStrictOrNull() ?: false,
                hideHistory = fields[7].toBooleanStrictOrNull() ?: false,
                hideCatalog = fields[8].toBooleanStrictOrNull() ?: false,
                hideSearch = fields[9].toBooleanStrictOrNull() ?: false,
                // Older records have no chapter-titles field: translate as before.
                chapterTitles = fields.getOrNull(10)?.toBooleanStrictOrNull() ?: true,
            )

        // Format: <records>;<fields>;<len>:<value>... Values may contain any
        // character, including ':' and ';', because only the length matters.
        internal fun encodeRecords(records: List<List<String>>): String = buildString {
            append(records.size).append(';')
            records.forEach { fields ->
                append(fields.size).append(';')
                fields.forEach { field -> append(field.length).append(':').append(field) }
            }
        }

        internal fun decodeRecords(raw: String): List<List<String>> {
            val result = ArrayList<List<String>>()
            var index = 0

            fun readInt(): Int? {
                val separator = raw.indexOf(';', index)
                if (separator < 0) return null
                val value = raw.substring(index, separator).toIntOrNull() ?: return null
                index = separator + 1
                return value
            }

            val recordCount = readInt() ?: return emptyList()
            if (recordCount < 0) return emptyList()
            repeat(recordCount) {
                val fieldCount = readInt() ?: return result
                if (fieldCount < 0) return result
                val fields = ArrayList<String>(fieldCount)
                repeat(fieldCount) {
                    val colon = raw.indexOf(':', index)
                    if (colon < 0) return result
                    val length = raw.substring(index, colon).toIntOrNull() ?: return result
                    if (length < 0) return result
                    val start = colon + 1
                    val end = start + length
                    if (end > raw.length) return result
                    fields += raw.substring(start, end)
                    index = end
                }
                result += fields
            }
            return result
        }
    }
}
