package dev.eireader.app.features.settings.ui

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.uikit.ChoiceOption
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.eiDecimal
import dev.eireader.app.features.settings.data.AppLanguage
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.SettingsLanguages
import dev.eireader.app.features.settings.data.StorageBucket
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import java.text.Collator
import java.util.Locale

// Routes of the Settings tree. A section is its own screen;
// the home screen only lists them. Regex takes an optional novel (per-novel
// rules, opened from the book page).
object SettingsRoutes {
    const val Appearance = "settings/section/appearance"
    const val Library = "settings/section/library"
    const val Updates = "settings/section/updates"
    const val Downloads = "settings/downloads"
    const val Reader = "settings/section/reader"
    const val Translation = "settings/section/translation"
    const val NovelPrompts = "settings/translation/novels"
    const val TranslationSearch = "settings/translation/search"
    const val Terminology = "settings/terms"
    const val ProviderKeys = "settings/translation/keys"
    const val ProviderDetail = "settings/translation/provider/{provider}"
    fun providerDetail(key: String) = "settings/translation/provider/$key"
    const val NovelTranslation = "settings/translation/books"
    const val PluginTranslation = "settings/translation/plugins"
    const val Regex = "settings/regex"
    const val RegexPattern = "settings/regex?novel={novel}&find={find}"
    const val Network = "settings/section/network"
    const val Data = "settings/section/data"
    const val Backup = "settings/section/backup"
    const val About = "settings/section/about"
    const val AboutLicense = "settings/section/about/license"

    // Used by the shell header: which section a route belongs to.
    fun titleKey(route: String?): String? = when (route) {
        Appearance -> "appearance"
        Library -> "library"
        Updates -> "updates"
        Downloads -> "downloads"
        Reader -> "reader"
        Translation -> "translation"
        NovelPrompts -> "novel_prompts"
        TranslationSearch -> "translation_search"
        Terminology -> "terminology"
        ProviderKeys -> "provider_keys"
        NovelTranslation -> "novel_translation"
        PluginTranslation -> "plugin_translation"
        RegexPattern -> "regex"
        Network -> "network"
        Data -> "data"
        Backup -> "backup"
        About -> "about"
        AboutLicense -> "about_license"
        else -> null
    }
}

// Settings home search: every whitespace-separated word of the query must
// appear in the row's searchable text (title, header description, live
// summary and child keywords). An empty query matches everything.
fun settingsSearchMatches(query: String, locale: Locale, vararg parts: String): Boolean {
    val tokens = query.trim().lowercase(locale)
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    val hay = parts.joinToString(" ").lowercase(locale)
    return tokens.all { it in hay }
}

// Localized language name written in that language ("Русский", "Deutsch").
fun nativeLanguageName(code: String): String {
    val tag = if (code == "in") "id" else code
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayLanguage(locale)
        .replaceFirstChar { it.titlecase(locale) }
        .ifBlank { code }
}

// The language the interface is actually in. Locale.getDefault() is the device
// locale, so it ignores the in-app override.
fun uiLocale(): Locale = AppLanguage.localeFor(AppSettings.appLanguage) ?: Locale.getDefault()

// Language name in [locale] ("Russian" / "Русский") for the translation
// pickers and prompt placeholders.
fun uiLanguageName(code: String, locale: Locale): String {
    val tag = if (code == "in") "id" else code
    return Locale.forLanguageTag(tag).getDisplayLanguage(locale)
        .replaceFirstChar { it.titlecase(locale) }
        .ifBlank { code }
}

// Language name in the UI language ("Russian" / "Русский") for the
// translation pickers, where the user reads names in their own language.
fun uiLanguageName(code: String): String = uiLanguageName(code, uiLocale())

fun formatBytes(bytes: Long, locale: Locale): String {
    if (bytes <= 0L) return eiDecimal(0, 0, locale) + " B"
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes >= gb -> String.format(locale, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(locale, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(locale, "%.0f KB", bytes / kb)
        else -> eiDecimal(bytes, 0, locale) + " B"
    }
}

// Shared slice colors so the Downloads storage card and Settings > Data bar
// stay in sync.
@Composable
fun storageBucketColor(bucket: StorageBucket): Color = when (bucket) {
    StorageBucket.MangaCache -> LocalEiExtraColors.current.accent
    StorageBucket.MangaTranslations -> MaterialTheme.colorScheme.outline
    StorageBucket.Images -> MaterialTheme.colorScheme.tertiary
    StorageBucket.NovelCache -> MaterialTheme.colorScheme.primary
    StorageBucket.OfflineVideo -> MaterialTheme.colorScheme.secondary
    StorageBucket.Database -> LocalEiExtraColors.current.muted
}

// Compact seconds for live Settings summaries: 2000 ms -> "2", 250 -> "0.25"
// using the UI locale's decimal separator. The unit and word order stay in
// string resources.
fun downloadDelaySeconds(ms: Int, locale: Locale): String = eiDecimal(ms / 1000.0, 2, locale)

// Pure assembly of the Settings home network line; labels and format come
// from string resources so word order stays localized.
fun formatNetworkSummary(
    cloudflareOn: Boolean,
    delayText: String,
    cloudflareOnLabel: String,
    cloudflareOffLabel: String,
    format: String,
): String = String.format(
    Locale.ROOT,
    format,
    if (cloudflareOn) cloudflareOnLabel else cloudflareOffLabel,
    delayText,
)

// Pure assembly of the Settings home storage line: null bytes while loading
// or after a failed refresh must never render as "0 B".
fun storageSummaryText(
    totalBytes: Long?,
    failed: Boolean,
    format: (Long) -> String,
    unavailable: String,
    loading: String,
): String = when {
    totalBytes != null -> format(totalBytes)
    failed -> unavailable
    else -> loading
}

// Searchable text for the Settings home Data row. Pure so contract tests
// exercise the same list the screen uses instead of a manual copy.
fun dataSearchFields(
    str: (Int) -> String,
    includeMangaTranslations: Boolean = true,
): List<String> = buildList {
    add(str(R.string.st_data))
    add(str(R.string.st_data_header_desc))
    add(str(R.string.st_data_storage))
    add(str(R.string.st_data_database))
    add(str(R.string.st_data_images))
    add(str(R.string.st_data_novels))
    add(str(R.string.st_data_manga))
    if (includeMangaTranslations) add(str(R.string.st_data_manga_translations))
    add(str(R.string.st_data_video))
    add(str(R.string.st_data_out_of_library))
    add(str(R.string.st_data_out_of_library_desc))
    add(str(R.string.st_data_clear))
    add(str(R.string.st_data_clear_all))
    add(str(R.string.st_data_hint))
    add(str(R.string.st_data_search_keywords))
}

// Searchable text for the Settings home Backup row. Pure so contract tests
// exercise the same list the screen uses instead of a manual copy. Covers every
// `st_backup_*` copy resource (the parity test enforces the full set).
fun backupSearchFields(str: (Int) -> String): List<String> = listOf(
    R.string.st_backup,
    R.string.st_backup_access_lost_hint,
    R.string.st_backup_api_keys,
    R.string.st_backup_api_keys_desc,
    R.string.st_backup_auto,
    R.string.st_backup_auto_desc,
    R.string.st_backup_auto_switch,
    R.string.st_backup_auto_switch_desc,
    R.string.st_backup_cancel_failed,
    R.string.st_backup_contents_hint,
    R.string.st_backup_delete_cd,
    R.string.st_backup_delete_confirm_desc,
    R.string.st_backup_delete_confirm_title,
    R.string.st_backup_delete_failed,
    R.string.st_backup_deleted,
    R.string.st_backup_directory,
    R.string.st_backup_done,
    R.string.st_backup_error_create_failed,
    R.string.st_backup_error_finalize_failed,
    R.string.st_backup_error_invalid_archive,
    R.string.st_backup_error_no_space,
    R.string.st_backup_error_open_failed,
    R.string.st_backup_error_too_large,
    R.string.st_backup_error_unsupported_format,
    R.string.st_backup_failed,
    R.string.st_backup_folder_hint,
    R.string.st_backup_folder_pick_failed,
    R.string.st_backup_folder_selected,
    R.string.st_backup_header_desc,
    R.string.st_backup_history_only,
    R.string.st_backup_history_only_desc,
    R.string.st_backup_images,
    R.string.st_backup_images_desc,
    R.string.st_backup_in_progress,
    R.string.st_backup_inspect_not_backup,
    R.string.st_backup_interval,
    R.string.st_backup_interval_desc,
    R.string.st_backup_interval_hint,
    R.string.st_backup_last_auto,
    R.string.st_backup_last_manual,
    R.string.st_backup_list_desc,
    R.string.st_backup_list_empty_desc,
    R.string.st_backup_list_empty_title,
    R.string.st_backup_list_meta_fmt,
    R.string.st_backup_list_title,
    R.string.st_backup_max,
    R.string.st_backup_max_fmt,
    R.string.st_backup_never,
    R.string.st_backup_not_selected,
    R.string.st_backup_notifications,
    R.string.st_backup_notifications_desc,
    R.string.st_backup_notifications_off,
    R.string.st_backup_notifications_on,
    R.string.st_backup_now,
    R.string.st_backup_now_desc,
    R.string.st_backup_plugins,
    R.string.st_backup_plugins_desc,
    R.string.st_backup_progress_count_fmt,
    R.string.st_backup_progress_stage_fmt,
    R.string.st_backup_restore,
    R.string.st_backup_restore_body_books,
    R.string.st_backup_restore_body_keys_keep,
    R.string.st_backup_restore_body_keys_replace,
    R.string.st_backup_restore_body_settings_keep,
    R.string.st_backup_restore_body_settings_replace,
    R.string.st_backup_restore_confirm,
    R.string.st_backup_restore_confirm_desc,
    R.string.st_backup_restore_confirm_title,
    R.string.st_backup_restore_desc,
    R.string.st_backup_restore_done_title,
    R.string.st_backup_restore_failed_title,
    R.string.st_backup_restore_included,
    R.string.st_backup_restore_not_included,
    R.string.st_backup_restore_not_recorded,
    R.string.st_backup_restore_summary_fmt,
    R.string.st_backup_run_now,
    R.string.st_backup_run_now_desc,
    R.string.st_backup_run_now_queued,
    R.string.st_backup_search_keywords,
    R.string.st_backup_section_contents,
    R.string.st_backup_section_contents_desc,
    R.string.st_backup_section_manual,
    R.string.st_backup_section_manual_desc,
    R.string.st_backup_settings,
    R.string.st_backup_settings_desc,
    R.string.st_backup_share_cd,
    R.string.st_backup_share_failed,
    R.string.st_backup_status,
    R.string.st_backup_status_needs_folder,
    R.string.st_backup_status_off,
    R.string.st_backup_status_permission_lost,
    R.string.st_backup_status_scheduled,
    R.string.st_backup_summary_last_fmt,
    R.string.st_backup_summary_off,
    R.string.st_backup_summary_on,
    R.string.st_backup_type_auto,
    R.string.st_backup_type_manual,
).map(str)

// Searchable text for the Settings home Network row. Pure so contract tests
// exercise the same list the screen uses instead of a manual copy.
fun networkSearchFields(str: (Int) -> String): List<String> = listOf(
    R.string.st_network,
    R.string.st_network_header_desc,
    R.string.st_network_ua,
    R.string.st_network_ua_use_default,
    R.string.st_network_download_delay,
    R.string.st_network_delay_reset,
    R.string.st_network_battery,
    R.string.st_network_battery_on,
    R.string.st_network_battery_off,
    R.string.st_network_cloudflare,
    R.string.st_network_requests,
    R.string.st_network_requests_desc,
    R.string.st_network_cover_backfill,
    R.string.st_network_background,
    R.string.st_net_local_network_title,
    R.string.st_net_local_network_desc,
    R.string.st_net_local_network_allowed,
    R.string.st_net_local_network_manage,
    R.string.st_tr_local_network_allow,
    R.string.st_reset_defaults,
    R.string.st_reset_network_row,
    R.string.st_reset_network_title,
    R.string.st_reset_network_desc,
    R.string.st_network_connection,
    R.string.st_network_connection_desc,
    R.string.st_network_connection_status,
    R.string.st_network_connection_offline,
    R.string.st_network_connection_wifi,
    R.string.st_network_connection_cellular,
    R.string.st_network_connection_ethernet,
    R.string.st_network_connection_vpn,
    R.string.st_network_connection_other,
    R.string.st_network_connection_metered,
    R.string.st_network_connection_unmetered,
    R.string.st_network_connection_validated,
    R.string.st_network_connection_unvalidated,
    R.string.st_network_limits,
    R.string.st_network_limits_desc,
    R.string.st_network_limits_any,
    R.string.dl_prefs_title,
    R.string.dl_prefs_wifi_only,
    R.string.dl_prefs_charging_only,
    R.string.st_updates_library,
    R.string.st_updates_wifi_only,
    R.string.st_updates_charging,
).map(str)

// Searchable text for the Settings home About row. Pure so contract tests
// exercise the same list the screen uses instead of a manual copy.
fun aboutSearchFields(str: (Int) -> String): List<String> =
    AboutUiModel.aboutSearchFields(str)

@Composable
fun appLanguageOptions(): List<ChoiceOption<String>> =
    listOf(ChoiceOption("system", stringResource(R.string.st_language_system))) +
        SettingsLanguages.app
            .map { code -> code to nativeLanguageName(code) }
            // Code-point order would sort every Arabic name by its second letter.
            .sortedWith(compareBy(Collator.getInstance(uiLocale())) { it.second })
            .map { (code, name) -> ChoiceOption(code, name) }

@Composable
fun appLanguageLabel(code: String): String =
    if (code == "system") stringResource(R.string.st_language_system) else nativeLanguageName(code)

// Single catalog of the ten translator providers (matches
// dev.eireader.translator.ProviderId). `key` is the persisted
// TRANSLATION_PROVIDER value; `isLlm` drives the prompt and token controls,
// `maxChunkConcurrency` mirrors the translator's per-provider cap.
enum class TranslationProviderOption(
    val key: String,
    @StringRes val label: Int,
    @StringRes val description: Int,
    val isLlm: Boolean = false,
    val maxChunkConcurrency: Int = 32,
    // False for the free services: they have no keys or settings of their own.
    val hasSettings: Boolean = true,
) {
    GooglePa("GOOGLE_PA", R.string.st_provider_google_pa, R.string.st_provider_google_pa_desc),
    GoogleFree(
        "GOOGLE_FREE",
        R.string.st_provider_google_free,
        R.string.st_provider_google_free_desc,
        hasSettings = false,
    ),
    Gemini("GEMINI", R.string.st_provider_gemini, R.string.st_provider_gemini_desc, isLlm = true),
    OpenAi("OPENAI", R.string.st_provider_openai, R.string.st_provider_openai_desc, isLlm = true),
    OpenAiCompatible(
        "OPENAI_COMPATIBLE",
        R.string.st_provider_openai_compatible,
        R.string.st_provider_openai_compatible_desc,
        isLlm = true,
    ),
    Anthropic("ANTHROPIC", R.string.st_provider_anthropic, R.string.st_provider_anthropic_desc, isLlm = true),
    DeepL("DEEPL", R.string.st_provider_deepl, R.string.st_provider_deepl_desc),
    YandexCloud("YANDEX_CLOUD", R.string.st_provider_yandex_cloud, R.string.st_provider_yandex_cloud_desc),
    YandexFree(
        "YANDEX_FREE",
        R.string.st_provider_yandex_free,
        R.string.st_provider_yandex_free_desc,
        hasSettings = false,
    ),
    YandexPa(
        "YANDEX_PA",
        R.string.st_provider_yandex_pa,
        R.string.st_provider_yandex_pa_desc,
        maxChunkConcurrency = 16,
        hasSettings = false,
    ),
    ;

    companion object {
        fun from(key: String): TranslationProviderOption =
            entries.firstOrNull { it.key == key } ?: GooglePa
    }
}

// Free/unofficial services keep the Experimental badge in the provider picker.
fun TranslationProviderOption.isExperimental(): Boolean =
    this == TranslationProviderOption.YandexFree || this == TranslationProviderOption.YandexPa

// Providers whose own API key is required (mirrors TranslationConfigResolver
// and the providers' KeyedHttpExecutor: Google PA ships no shared key, and an
// empty key list fails auth; free/unofficial services stay keyless).
fun TranslationProviderOption.needsApiKey(): Boolean = when (this) {
    TranslationProviderOption.GoogleFree,
    TranslationProviderOption.YandexFree,
    TranslationProviderOption.YandexPa,
    -> false
    else -> true
}

// Missing-key warning is only shown for providers that actually need a key.
fun TranslationProviderOption.hasApiKey(): Boolean = when (this) {
    TranslationProviderOption.GooglePa -> AppSettings.googlePaKeys.isNotBlank()
    TranslationProviderOption.Gemini -> AppSettings.geminiKeys.isNotBlank()
    TranslationProviderOption.OpenAi -> AppSettings.openAiKeys.isNotBlank()
    TranslationProviderOption.OpenAiCompatible -> {
        val active = activeCompatibleProfile(
            profiles = AppSettings.compatibleProfiles,
            activeId = AppSettings.compatibleProfileId,
        )
        // Profiles own their keys once saved; legacy fields only seed installs
        // that never saved a profile (same rule as resolveProviderConfigs).
        (active?.keys ?: AppSettings.openAiCompatibleKeys).isNotBlank()
    }
    TranslationProviderOption.Anthropic -> AppSettings.anthropicKeys.isNotBlank()
    TranslationProviderOption.DeepL -> AppSettings.deeplKeys.isNotBlank()
    TranslationProviderOption.YandexCloud -> AppSettings.yandexCloudKeys.isNotBlank()
    else -> true
}

fun TranslationProviderOption.keyMissing(): Boolean = needsApiKey() && !hasApiKey()

@Composable
fun providerLabel(provider: String): String =
    stringResource(TranslationProviderOption.from(provider).label)

@Composable
fun intervalLabel(hours: Int): String = stringResource(
    when (hours) {
        0 -> R.string.st_interval_launch
        6 -> R.string.st_interval_6h_best_effort
        12 -> R.string.st_interval_12h
        72 -> R.string.st_interval_72h
        168 -> R.string.st_interval_week
        else -> R.string.st_interval_24h
    },
)

// Header (title, description) string resources of a settings sub-route, null
// for every other route. The shell calls this for the top bar.
fun settingsHeaderRes(route: String?): Pair<Int, Int>? = when (SettingsRoutes.titleKey(route)) {
    "appearance" -> R.string.st_appearance to R.string.st_appearance_header_desc
    "library" -> R.string.st_library to R.string.st_library_header_desc
    "updates" -> R.string.st_updates to R.string.st_updates_header_desc
    "downloads" -> R.string.st_downloads to R.string.st_downloads_header_desc
    "reader" -> R.string.st_reader to R.string.st_reader_header_desc
    "translation" -> R.string.st_translation to R.string.st_translation_header_desc
    "novel_prompts" -> R.string.st_tr_novel_prompts to R.string.st_np_header_desc
    "translation_search" -> R.string.st_ts_title to R.string.st_ts_header_desc
    "terminology" -> R.string.st_terms to R.string.st_terms_header_desc
    "provider_keys" -> R.string.st_keys_title to R.string.st_keys_header_desc
    "novel_translation" -> R.string.st_tr_novels to R.string.st_tr_novels_header_desc
    "plugin_translation" -> R.string.st_tr_plugins to R.string.st_pt_header_desc
    "regex" -> R.string.st_regex to R.string.st_regex_header_desc
    "network" -> R.string.st_network to R.string.st_network_header_desc
    "data" -> R.string.st_data to R.string.st_data_header_desc
    "backup" -> R.string.st_backup to R.string.st_backup_header_desc
    "about" -> R.string.st_about to R.string.st_about_header_desc
    "about_license" -> R.string.st_about_license to R.string.st_about_license_desc
    else -> null
}
