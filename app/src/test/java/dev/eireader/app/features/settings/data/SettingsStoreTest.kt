package dev.eireader.app.features.settings.data

import dev.eireader.app.features.finder.domain.CatalogFilters
import dev.eireader.app.features.finder.domain.CatalogSort
import dev.eireader.app.features.finder.domain.FilterPreset
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.LibraryDefaultShelf
import dev.eireader.app.features.library.domain.LibraryRunRecord
import dev.eireader.app.features.library.domain.LibraryRunFilter
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.SortDirection
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {

    @Test
    fun emptyStoreUsesDefaults() {
        val loaded = SettingsStore(InMemoryKeyValueStore()).load()

        assertEquals(PersistedSettings(), loaded)
        assertEquals("en", loaded.globalSource)
        assertEquals("id", loaded.globalTarget)
        assertEquals("GOOGLE_PA", loaded.provider)
        assertTrue(loaded.autoEnableGlossaryTerms)
        assertEquals(0L, loaded.glossaryEnabledAt)
        assertEquals(defaultPromptPresets, loaded.promptPresets)
        assertEquals(180, loaded.timeoutSeconds)
        assertEquals(1440, loaded.backupIntervalMinutes)
        assertTrue(loaded.novelPrompts.isEmpty())
        assertTrue(loaded.pluginTranslation.isEmpty())
        assertTrue(loaded.novelTranslation.isEmpty())
        assertTrue(loaded.translationFavorites.isEmpty())
        assertTrue(loaded.translationRecentPairs.isEmpty())
        assertTrue(loaded.globalRegexRules.isEmpty())
        assertTrue(loaded.novelRegexRules.isEmpty())
        assertEquals(defaultPinnedSources, loaded.pinnedSources)
        assertTrue(loaded.filterPresets.isEmpty())
        assertTrue(loaded.searchHistory.isEmpty())
        assertEquals(3_500, loaded.videoControllerAutoHideMs)
        assertEquals(0.06f, loaded.videoGestureDragThreshold, 0.0001f)
        assertTrue(loaded.novelPrompts.none { it.bookUrl.startsWith("fake://") })
        assertTrue(loaded.novelTranslation.keys.none { it.startsWith("fake://") })
        assertFalse(loaded.toString().contains("fake://"))
    }

    @Test
    fun glossaryPersistenceKeepsTermsAndExplicitlyEmptyBooks() {
        val expected = mapOf(
            "book://with-terms" to listOf(GlossaryTerm("mage", "mage", "Kept in English")),
            "book://empty" to emptyList(),
        )
        val encoded = SettingsStore.encodeGlossaryMap(expected)

        assertEquals(expected, SettingsStore.decodeGlossaryMap(encoded))
    }

    @Test
    fun glossaryMasterSwitchDefaultsOffAndRoundTrips() {
        val values = InMemoryKeyValueStore()
        assertFalse(SettingsStore(values).load().glossaryEnabled)

        SettingsStore(values).save(PersistedSettings(glossaryEnabled = true))

        assertTrue(SettingsStore(values).load().glossaryEnabled)
    }

    @Test
    fun legacyStoreWithoutGlossaryKeyKeepsGlossaryOn() {
        val legacy = InMemoryKeyValueStore()
        legacy.put(mapOf("APP_LANGUAGE_CODE" to "system"))
        assertTrue(SettingsStore(legacy).load().glossaryEnabled)

        val explicitOff = InMemoryKeyValueStore()
        explicitOff.put(mapOf("APP_LANGUAGE_CODE" to "system", "TRANSLATION_GLOSSARY_ENABLED" to false))
        assertFalse(SettingsStore(explicitOff).load().glossaryEnabled)
    }

    @Test
    fun glossaryMasterActivationTimestampDefaultsZeroAndRoundTrips() {
        val values = InMemoryKeyValueStore()
        assertEquals(0L, SettingsStore(values).load().glossaryEnabledAt)

        SettingsStore(values).save(PersistedSettings(glossaryEnabledAt = 1_700_000_000_000L))

        assertEquals(1_700_000_000_000L, SettingsStore(values).load().glossaryEnabledAt)
    }

    @Test
    fun keyRoundRobinPersistenceDefaultsOnAndRoundTrips() {
        val values = InMemoryKeyValueStore()
        assertTrue(SettingsStore(values).load().keyRoundRobin)

        SettingsStore(values).save(PersistedSettings(keyRoundRobin = false))

        assertFalse(SettingsStore(values).load().keyRoundRobin)
        assertTrue(values.contains("TRANSLATION_KEY_ROUND_ROBIN"))
    }

    @Test
    fun cardStyleUsesItsOwnKeyAndStillReadsTheLegacyOne() {
        // Builds before LIBRARY_CARD_STYLE stored the style under the retired
        // source-strip key; that value is read once and rewritten on save.
        val legacy = InMemoryKeyValueStore()
        legacy.put(mapOf("LIBRARY_SOURCE_STRIP_POSITION" to "ProgressAbove"))
        assertEquals(CardStyle.ProgressAbove, SettingsStore(legacy).load().cardStyle)

        val values = InMemoryKeyValueStore()
        SettingsStore(values).save(PersistedSettings(cardStyle = CardStyle.Horizontal))
        assertTrue(values.contains("LIBRARY_CARD_STYLE"))
        assertEquals(CardStyle.Horizontal, SettingsStore(values).load().cardStyle)
        // The strip key is no longer overwritten with a card style.
        assertEquals(null, values.getString("LIBRARY_SOURCE_STRIP_POSITION"))
    }

    @Test
    fun missingKeysKeepDefaultsAndPresentKeysWin() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("TRANSLATION_PROVIDER" to "GEMINI", "BACKUP_MAX_COUNT" to 2))

        val loaded = SettingsStore(values).load()

        assertEquals("GEMINI", loaded.provider)
        assertEquals(2, loaded.backupMaxCount)
        assertEquals(PersistedSettings().geminiModel, loaded.geminiModel)
        assertEquals(PersistedSettings().backupIntervalMinutes, loaded.backupIntervalMinutes)
        assertTrue(loaded.backupIncludeImages)
    }

    @Test
    fun blankLegacyTargetMigratesToIndonesianDefault() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("GLOBAL_TRANSLATION_PREFERRED_TARGET" to ""))

        assertEquals("id", SettingsStore(values).load().globalTarget)
    }

    @Test
    fun shutDownGeminiModelMigratesToCurrentLite() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("TRANSLATION_GEMINI_MODEL" to "gemini-1.5-pro"))

        val loaded = SettingsStore(values).load()

        assertEquals("gemini-3.5-flash-lite", loaded.geminiModel)
    }

    @Test
    fun retiredKeysInOldStoresAreIgnored() {
        val values = InMemoryKeyValueStore()
        values.put(
            mapOf(
                "DOWNLOAD_KEEP_MANGA_CACHE" to false,
                "DOWNLOAD_PAGES_AFTER_VIEW" to true,
                "LIBRARY_SOURCE_STRIP" to "top",
                "MASS_ADD_DELAY_MS" to 1500,
            ),
        )

        val loaded = SettingsStore(values).load()

        assertEquals(PersistedSettings(), loaded)
        val fresh = InMemoryKeyValueStore()
        SettingsStore(fresh).save(PersistedSettings())
        listOf(
            "DOWNLOAD_KEEP_MANGA_CACHE",
            "DOWNLOAD_PAGES_AFTER_VIEW",
            "LIBRARY_SOURCE_STRIP",
            "MASS_ADD_DELAY_MS",
        ).forEach { key -> assertFalse(fresh.contains(key)) }
    }

    @Test
    fun retiredBackupFieldsAreIgnoredWhenDecoding() {
        val json = """
            {
              "appLanguage": "ru",
              "downloadKeepMangaCache": false,
              "downloadPagesAfterView": true,
              "sourceStrip": "top",
              "massAddDelayMs": 1500,
              "gridColumns": 5
            }
        """.trimIndent()

        val decoded = BackupJson.decodeFromString(PersistedSettings.serializer(), json)

        assertEquals("ru", decoded.appLanguage)
        assertEquals(5, decoded.gridColumns)
    }

    @Test
    fun sectionResetsRestoreOnlyTheirOwnDefaults() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.gridColumns = 6
            AppSettings.listLayout = "list"
            AppSettings.cardStyle = CardStyle.ProgressAbove
            AppSettings.newestFirst = false
            AppSettings.libraryShowContinue = true
            AppSettings.libraryCardProgress = false
            AppSettings.libraryCardSource = false
            AppSettings.libraryCardDownloaded = false
            AppSettings.libraryDefaultShelf = LibraryDefaultShelf.Unread
            AppSettings.setBookChapterOrder("book://a", false)
            AppSettings.librarySort = LibrarySort.Title
            AppSettings.librarySortDir = SortDirection.Asc
            AppSettings.appUpdateCheck = false
            AppSettings.libraryAutoUpdate = false
            AppSettings.libraryIntervalHours = 72
            AppSettings.updateWifiOnly = true
            AppSettings.updateWhileCharging = false
            AppSettings.cloudflareBypass = false
            AppSettings.catalogCoverBackfill = false
            AppSettings.userAgent = "EiTest/1.0"
            AppSettings.downloadDelayMs = 5000

            AppSettings.resetLibraryDefaults()
            assertEquals(3, AppSettings.gridColumns)
            assertEquals("grid", AppSettings.listLayout)
            assertEquals(CardStyle.Mat, AppSettings.cardStyle)
            assertTrue(AppSettings.newestFirst)
            assertFalse(AppSettings.libraryShowContinue)
            assertTrue(AppSettings.libraryCardProgress)
            assertTrue(AppSettings.libraryCardSource)
            assertTrue(AppSettings.libraryCardDownloaded)
            assertEquals(LibraryDefaultShelf.All, AppSettings.libraryDefaultShelf)
            assertTrue(AppSettings.bookChapterOrder.isEmpty())
            assertEquals(LibrarySort.LastRead, AppSettings.librarySort)
            assertEquals(SortDirection.Desc, AppSettings.librarySortDir)
            assertFalse(AppSettings.libraryAutoUpdate)

            AppSettings.resetUpdatesDefaults()
            assertTrue(AppSettings.appUpdateCheck)
            assertTrue(AppSettings.libraryAutoUpdate)
            assertEquals(24, AppSettings.libraryIntervalHours)
            assertFalse(AppSettings.updateWifiOnly)
            assertTrue(AppSettings.updateWhileCharging)
            assertEquals("EiTest/1.0", AppSettings.userAgent)

            AppSettings.resetNetworkDefaults()
            assertTrue(AppSettings.cloudflareBypass)
            assertTrue(AppSettings.catalogCoverBackfill)
            assertEquals("", AppSettings.userAgent)
            assertEquals(2000, AppSettings.downloadDelayMs)
            // Download/update limits belong to their own screens and survive a network reset.
            AppSettings.downloadWifiOnly = true
            AppSettings.downloadChargingOnly = true
            AppSettings.updateWifiOnly = true
            AppSettings.updateWhileCharging = false
            AppSettings.resetNetworkDefaults()
            assertTrue(AppSettings.downloadWifiOnly)
            assertTrue(AppSettings.downloadChargingOnly)
            assertTrue(AppSettings.updateWifiOnly)
            assertFalse(AppSettings.updateWhileCharging)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun lastLibraryRunSummaryRoundTripsAndResets() {
        val values = InMemoryKeyValueStore()
        val saved = PersistedSettings(
            libraryLastRunAt = 123_456L,
            libraryLastRunFailed = true,
            libraryLastChecked = 7,
            libraryLastUpdated = 2,
            libraryLastFailed = 1,
            libraryLastSkipped = 3,
            libraryUpdateScope = dev.eireader.app.features.library.domain.LibraryUpdateScope.Reading,
            appUpdateLastCheckedAt = 654_321L,
            appUpdateSkippedVersion = "v2.0.0",
            appUpdateRemindAt = 999_999L,
        )
        SettingsStore(values).save(saved)
        val loaded = SettingsStore(values).load()
        assertEquals(123_456L, loaded.libraryLastRunAt)
        assertTrue(loaded.libraryLastRunFailed)
        assertEquals(7, loaded.libraryLastChecked)
        assertEquals(2, loaded.libraryLastUpdated)
        assertEquals(1, loaded.libraryLastFailed)
        assertEquals(3, loaded.libraryLastSkipped)
        assertEquals(
            dev.eireader.app.features.library.domain.LibraryUpdateScope.Reading,
            loaded.libraryUpdateScope,
        )
        assertEquals(654_321L, loaded.appUpdateLastCheckedAt)
        assertEquals("v2.0.0", loaded.appUpdateSkippedVersion)
        assertEquals(999_999L, loaded.appUpdateRemindAt)

        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.applyPersisted(loaded)
            assertEquals(7, AppSettings.libraryLastChecked)
            assertEquals(
                dev.eireader.app.features.library.domain.LibraryUpdateScope.Reading,
                AppSettings.libraryUpdateScope,
            )
            AppSettings.resetUpdatesDefaults()
            assertEquals(0L, AppSettings.libraryLastRunAt)
            assertFalse(AppSettings.libraryLastRunFailed)
            assertEquals(0, AppSettings.libraryLastChecked)
            assertEquals(0, AppSettings.libraryLastUpdated)
            assertEquals(0, AppSettings.libraryLastFailed)
            assertEquals(0, AppSettings.libraryLastSkipped)
            assertEquals(
                dev.eireader.app.features.library.domain.LibraryUpdateScope.All,
                AppSettings.libraryUpdateScope,
            )
            assertEquals(0L, AppSettings.appUpdateLastCheckedAt)
            assertEquals("", AppSettings.appUpdateSkippedVersion)
            assertEquals(0L, AppSettings.appUpdateRemindAt)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun downloadPreferencesDefaultOffAndRoundTrip() {
        val values = InMemoryKeyValueStore()
        assertFalse(SettingsStore(values).load().downloadWifiOnly)
        assertFalse(SettingsStore(values).load().downloadChargingOnly)

        SettingsStore(values).save(
            PersistedSettings(downloadWifiOnly = true, downloadChargingOnly = true),
        )
        val loaded = SettingsStore(values).load()

        assertTrue(loaded.downloadWifiOnly)
        assertTrue(loaded.downloadChargingOnly)
        assertTrue(values.contains("GLOBAL_APP_DOWNLOAD_WIFI_ONLY"))
        assertTrue(values.contains("GLOBAL_APP_DOWNLOAD_CHARGING_ONLY"))
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.applyPersisted(loaded)
            assertTrue(AppSettings.downloadWifiOnly)
            assertTrue(AppSettings.downloadChargingOnly)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `auto download muted books quiet hours and digest round trip and reset`() {
        val values = InMemoryKeyValueStore()
        val history = listOf(
            LibraryRunRecord(at = 300L, checked = 5, updated = 2, failed = 1, skipped = 1, newChapters = 4),
            LibraryRunRecord(at = 200L, checked = 1, updated = 0, failed = 0, skipped = 0),
        )
        val saved = PersistedSettings(
            libraryAutoDownload = true,
            libraryMutedBooks = listOf("book://muted;with:punctuation"),
            libraryRunHistory = history,
            libraryQuietHours = true,
            libraryQuietStartHour = 23,
            libraryQuietEndHour = 6,
            libraryErrorsOnly = true,
            libraryDailyDigest = true,
            libraryDigestLastDay = "2026-12-25",
            libraryDigestChecked = 4,
            libraryDigestUpdated = 2,
            libraryDigestFailed = 1,
            libraryDigestNewChapters = 5,
        )
        SettingsStore(values).save(saved)

        val loaded = SettingsStore(values).load()

        assertEquals(saved, loaded)
        assertEquals(history, loaded.libraryRunHistory)

        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.applyPersisted(loaded)
            assertTrue(AppSettings.libraryAutoDownload)
            assertEquals(listOf("book://muted;with:punctuation"), AppSettings.libraryMutedBooks)
            assertEquals(history, AppSettings.libraryRunHistory)
            assertTrue(AppSettings.libraryQuietHours)
            assertEquals(23, AppSettings.libraryQuietStartHour)
            assertEquals(6, AppSettings.libraryQuietEndHour)
            assertTrue(AppSettings.libraryErrorsOnly)
            assertTrue(AppSettings.libraryDailyDigest)
            assertEquals("2026-12-25", AppSettings.libraryDigestLastDay)
            assertEquals(5, AppSettings.libraryDigestNewChapters)

            AppSettings.resetUpdatesDefaults()
            assertFalse(AppSettings.libraryAutoDownload)
            assertTrue(AppSettings.libraryMutedBooks.isEmpty())
            assertTrue(AppSettings.libraryRunHistory.isEmpty())
            assertFalse(AppSettings.libraryQuietHours)
            assertEquals(22, AppSettings.libraryQuietStartHour)
            assertEquals(7, AppSettings.libraryQuietEndHour)
            assertFalse(AppSettings.libraryErrorsOnly)
            assertFalse(AppSettings.libraryDailyDigest)
            assertEquals("", AppSettings.libraryDigestLastDay)
            assertEquals(0, AppSettings.libraryDigestChecked)
            assertEquals(0, AppSettings.libraryDigestUpdated)
            assertEquals(0, AppSettings.libraryDigestFailed)
            assertEquals(0, AppSettings.libraryDigestNewChapters)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun unknownLibrarySortFallsBackToDefault() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("LIBRARY_DEFAULT_SORT" to "Nope", "LIBRARY_DEFAULT_SORT_DIR" to "Sideways"))

        val loaded = SettingsStore(values).load()

        assertEquals(LibrarySort.LastRead, loaded.librarySort)
        assertEquals(SortDirection.Desc, loaded.librarySortDir)
    }

    @Test
    fun unknownLibraryDefaultShelfFallsBackToAll() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("LIBRARY_DEFAULT_SHELF" to "Nope"))

        assertEquals(LibraryDefaultShelf.All, SettingsStore(values).load().libraryDefaultShelf)
    }

    @Test
    fun cardTogglesDefaultShelfAndPerBookChapterOrderRoundTrip() {
        val values = InMemoryKeyValueStore()
        val settings = PersistedSettings(
            libraryCardProgress = false,
            libraryCardSource = false,
            libraryCardDownloaded = false,
            libraryDefaultShelf = LibraryDefaultShelf.Unread,
            bookChapterOrder = mapOf("https://example.com/a;b:c" to false, "x" to true),
        )

        SettingsStore(values).save(settings)
        val loaded = SettingsStore(values).load()

        assertEquals(settings, loaded)
        assertEquals(
            mapOf("https://example.com/a;b:c" to false, "x" to true),
            loaded.bookChapterOrder,
        )
        assertTrue(values.contains("BOOK_CHAPTER_ORDER"))
    }

    @Test
    fun perBookChapterOrderOnlyStoresOverrides() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.newestFirst = true
            AppSettings.bookChapterOrder.clear()

            AppSettings.setBookChapterOrder("book://a", false)
            AppSettings.setBookChapterOrder("book://b", true)

            assertEquals(mapOf("book://a" to false), AppSettings.bookChapterOrder)
            AppSettings.newestFirst = false
            AppSettings.setBookChapterOrder("book://a", false)
            assertTrue(AppSettings.bookChapterOrder.isEmpty())
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun legacyUiScaleBecomesTextScaleOnFirstLoad() {
        val values = InMemoryKeyValueStore()
        values.put(mapOf("UI_SCALE" to 150))

        val loaded = SettingsStore(values).load()

        assertEquals(150, loaded.textScale)
        assertEquals(100, loaded.uiScale)
    }

    @Test
    fun roundTripSurvivesANewStoreInstance() {
        val values = InMemoryKeyValueStore()
        val settings = PersistedSettings(
            appLanguage = "ru",
            gridColumns = 5,
            listLayout = "list",
            cardStyle = CardStyle.ProgressAbove,
            libraryShowContinue = true,
            librarySort = LibrarySort.Title,
            librarySortDir = SortDirection.Asc,
            newestFirst = false,
            pinnedSources = listOf("local-books", "wtr-lab"),
            filterPresets = mapOf(
                "wtr-lab" to listOf(
                    FilterPreset(
                        name = "Fantasy; with: punctuation",
                        filters = CatalogFilters(
                            query = "dragon",
                            sort = CatalogSort.Latest,
                            descending = false,
                            genres = setOf("Fantasy", "Action"),
                            ongoingOnly = true,
                        ),
                    ),
                ),
                "local-books" to listOf(FilterPreset("All", CatalogFilters())),
            ),
            searchHistory = mapOf(
                "local-books" to listOf("Dragon", "cultivation"),
                "__global__" to listOf("Solo Leveling"),
            ),
            appUpdateCheck = false,
            libraryAutoUpdate = false,
            libraryIntervalHours = 72,
            updateWifiOnly = true,
            updateWhileCharging = false,
            translationGlobalMode = true,
            globalSource = "ja",
            globalTarget = "ru",
            provider = "OPENAI_COMPATIBLE",
            googlePaKeys = "google-key",
            geminiKeys = "gemini-key",
            geminiModel = "gemma-4-31b-it",
            openAiKeys = "openai-key",
            openAiModel = "gpt-4o",
            openAiBaseUrl = "https://proxy.example",
            openAiCompatibleKeys = "compatible-key",
            openAiCompatibleModel = "local-model",
            openAiCompatibleBaseUrl = "http://localhost:8080/v1",
            compatibleProfiles = listOf(
                CompatibleProfile(
                    id = "p1",
                    name = "Gateway; with: punctuation",
                    baseUrl = "http://192.168.1.10:20128/v1",
                    model = "Free-Smart",
                    keys = "key-one\nkey-two",
                    timeoutSeconds = 600,
                    maxAttempts = 4,
                    maxCharsPerRequest = 1500,
                    chunkConcurrency = 1,
                    maxOutputTokens = 1024,
                ),
                CompatibleProfile(id = "p2", name = "Local", baseUrl = "http://10.0.2.2:11434/v1", model = "qwen"),
            ),
            compatibleProfileId = "p2",
            anthropicKeys = "anthropic-key",
            anthropicModel = "claude-test",
            deeplKeys = "deepl-key",
            yandexCloudKeys = "yandex-key",
            yandexCloudFolderId = "folder-42",
            activePrompt = "Keep names: {source_language} -> {target_language}",
            mangaPrompt = "Natural comic speech",
            promptPresets = listOf(
                "Colon: preset" to "line one\nline two: still one prompt",
                "Empty" to "",
            ),
            promptEnglishLocale = false,
            maxOutputTokens = 4096,
            timeoutSeconds = 30,
            maxAttempts = 2,
            maxCharsPerRequest = 12000,
            chunkConcurrency = 3,
            useJsonSchema = true,
            parallelEnabled = true,
            parallelOrder = "ORIGINAL_FIRST",
            novelPrompts = listOf(
                NovelPrompt(
                    bookUrl = "https://example.com/book;with:punctuation",
                    title = "Line\nbreak",
                    prompt = "Keep \"Archive\"\nand: punctuation; intact",
                    append = true,
                ),
            ),
            pluginTranslation = mapOf(
                "plugin:one" to TranslationConfig(
                    enabled = true,
                    source = "ja",
                    target = "ru",
                    provider = "GEMINI",
                    full = true,
                    prompt = "a;b:c",
                    hideLibrary = true,
                    hideHistory = false,
                    hideCatalog = true,
                    hideSearch = false,
                    chapterTitles = false,
                ),
            ),
            novelTranslation = mapOf(
                "https://example.com/novel" to TranslationConfig(
                    enabled = true,
                    source = "en",
                    target = "de",
                ),
                "https://example.com/off" to TranslationConfig(enabled = false, full = true),
            ),
            autoEnableGlossaryTerms = false,
            translationFavorites = listOf("en", "ru", "ja"),
            translationRecentPairs = listOf(
                TranslationPair("en", "ru"),
                TranslationPair("zh", "en"),
            ),
            globalRegexRules = listOf(
                RegexRule(
                    id = 7,
                    pattern = "(?i)translated by .*",
                    replacement = "",
                    description = "Credits; with: punctuation",
                    enabled = true,
                    wholeWords = false,
                ),
            ),
            novelRegexRules = mapOf(
                "https://example.com/novel" to listOf(
                    RegexRule(8, "\\s{2,}", " ", "Collapse", enabled = false, wholeWords = true),
                ),
            ),
            globalRegexApplyTo = RegexRuleScope.Translation,
            novelRegexApplyTo = mapOf("https://example.com/novel" to RegexRuleScope.Original),
            nextRuleId = 200L,
            userAgent = "EiTest/1.0",
            cloudflareBypass = false,
            catalogCoverBackfill = false,
            downloadDelayMs = 2500,
            autoBackup = true,
            backupDirectory = "content://tree/backups",
            backupMaxCount = 9,
            backupIntervalMinutes = 60,
            backupIncludeImages = true,
            backupIncludeSettings = false,
            backupIncludePlugins = false,
            backupIncludeHistoryOnly = true,
            backupLastTimestamp = 1_700_000_000_000L,
            autoBackupLastTimestamp = 1_700_000_100_000L,
            exportDirectory = "content://tree/exports",
            mangaTranslationMode = "chapter",
            mangaTranslationAhead = 9,
        )

        SettingsStore(values).save(settings)
        val loaded = SettingsStore(values).load()

        assertEquals(settings, loaded)
        assertEquals(CardStyle.ProgressAbove, loaded.cardStyle)
        assertEquals(LibrarySort.Title, loaded.librarySort)
        assertEquals(SortDirection.Asc, loaded.librarySortDir)
        assertEquals("https://example.com/book;with:punctuation", loaded.novelPrompts.single().bookUrl)
        assertEquals("Keep \"Archive\"\nand: punctuation; intact", loaded.novelPrompts.single().prompt)
        assertEquals("a;b:c", loaded.pluginTranslation.getValue("plugin:one").prompt)
        assertFalse(loaded.pluginTranslation.getValue("plugin:one").chapterTitles)
        assertEquals(listOf("local-books", "wtr-lab"), loaded.pinnedSources)
        assertEquals("Fantasy; with: punctuation", loaded.filterPresets.getValue("wtr-lab").single().name)
        assertEquals(setOf("Fantasy", "Action"), loaded.filterPresets.getValue("wtr-lab").single().filters.genres)
        assertEquals(listOf("Dragon", "cultivation"), loaded.searchHistory["local-books"])
        assertEquals(listOf("Solo Leveling"), loaded.searchHistory["__global__"])
        assertEquals(7L, loaded.globalRegexRules.single().id)
        assertEquals(RegexRuleScope.Translation, loaded.globalRegexApplyTo)
        assertEquals(
            RegexRuleScope.Original,
            loaded.novelRegexApplyTo.getValue("https://example.com/novel"),
        )
        assertEquals(200L, loaded.nextRuleId)
        assertFalse(loaded.toString().contains("fake://"))
    }

    @Test
    fun videoPlayerSettingsRoundTrip() {
        val values = InMemoryKeyValueStore()
        val settings = PersistedSettings(
            videoVariantByBook = mapOf(
                "https://example.com/show?a=1" to "1080p",
                "https://example.com/other" to "720p",
            ),
            videoAutoNext = false,
            videoSeekStepMs = 5_000,
            videoControllerAutoHideMs = 15_000,
            videoGestureDragThreshold = 0.12f,
            videoGestureSwappedSides = true,
            videoGestureDoubleTap = false,
            videoGestureVerticalSwipe = false,
            videoGestureLongPressSpeed = false,
        )

        SettingsStore(values).save(settings)
        val loaded = SettingsStore(values).load()

        assertEquals(settings, loaded)
        assertEquals("1080p", loaded.videoVariantByBook["https://example.com/show?a=1"])
        assertEquals(5_000, loaded.videoSeekStepMs)
        assertEquals(15_000, loaded.videoControllerAutoHideMs)
        assertEquals(0.12f, loaded.videoGestureDragThreshold, 0.0001f)
    }

    @Test
    fun emptyCollectionsRoundTripAsEmptyNotFixtures() {
        val values = InMemoryKeyValueStore()
        val settings = PersistedSettings(
            novelPrompts = emptyList(),
            pluginTranslation = emptyMap(),
            novelTranslation = emptyMap(),
            translationFavorites = emptyList(),
            translationRecentPairs = emptyList(),
            globalRegexRules = emptyList(),
            novelRegexRules = emptyMap(),
            pinnedSources = emptyList(),
            filterPresets = emptyMap(),
        )

        SettingsStore(values).save(settings)
        val loaded = SettingsStore(values).load()

        assertEquals(settings, loaded)
        assertTrue(loaded.novelPrompts.isEmpty())
        assertTrue(loaded.pluginTranslation.isEmpty())
        assertTrue(loaded.novelTranslation.isEmpty())
        assertTrue(loaded.translationFavorites.isEmpty())
        assertTrue(loaded.translationRecentPairs.isEmpty())
        assertTrue(loaded.globalRegexRules.isEmpty())
        assertTrue(loaded.novelRegexRules.isEmpty())
        assertTrue(loaded.pinnedSources.isEmpty())
        assertTrue(loaded.filterPresets.isEmpty())
    }

    @Test
    fun missingPinnedPrefSeedsLocalsButExplicitEmptyStaysEmpty() {
        val missing = SettingsStore(InMemoryKeyValueStore()).load()
        assertEquals(listOf("local-books", "local-manga"), missing.pinnedSources)

        val explicit = InMemoryKeyValueStore()
        SettingsStore(explicit).save(PersistedSettings(pinnedSources = emptyList()))
        assertTrue(SettingsStore(explicit).load().pinnedSources.isEmpty())
    }

    @Test
    fun pinnedSourcesToggleRevertsToTheLocalDefaults() {
        val previous = AppSettings.persistedSnapshot()
        val values = InMemoryKeyValueStore()
        try {
            AppSettings.applyPersisted(PersistedSettings())
            assertEquals(listOf("local-books", "local-manga"), AppSettings.pinnedSources)

            AppSettings.togglePinnedSource("local-books")
            AppSettings.togglePinnedSource("wtr-lab")
            assertEquals(listOf("local-manga", "wtr-lab"), AppSettings.pinnedSources)

            assertTrue(SettingsStore(values).save(AppSettings.persistedSnapshot()))
            assertEquals(
                listOf("local-manga", "wtr-lab"),
                SettingsStore(values).load().pinnedSources,
            )
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun sourceOpensPersistAndApply() {
        val previous = AppSettings.persistedSnapshot()
        val values = InMemoryKeyValueStore()
        try {
            AppSettings.applyPersisted(PersistedSettings())
            AppSettings.recordSourceOpened("plugin-a")
            AppSettings.recordSourceOpened("plugin-b")
            AppSettings.recordSourceOpened("plugin-a")
            AppSettings.pinnedSources = listOf("local-books", "local-manga", "plugin-a", "plugin-b")
            AppSettings.movePinnedSource("plugin-b", true)

            assertTrue(SettingsStore(values).save(AppSettings.persistedSnapshot()))
            val loaded = SettingsStore(values).load()
            assertEquals(mapOf("plugin-a" to 2, "plugin-b" to 1), loaded.sourceOpenCounts)
            assertEquals("plugin-a", loaded.lastSourceId)
            assertEquals(listOf("local-books", "local-manga", "plugin-b", "plugin-a"), loaded.pinnedSources)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun mangaTranslationSettingsPersistAndApply() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.mangaTranslationMode = "page"
            AppSettings.mangaTranslationAhead = 9

            val snapshot = AppSettings.persistedSnapshot()
            assertEquals("page", snapshot.mangaTranslationMode)
            assertEquals(9, snapshot.mangaTranslationAhead)

            val values = InMemoryKeyValueStore()
            assertTrue(SettingsStore(values).save(snapshot))

            // Reset, then prove load/apply restores what the snapshot carried.
            AppSettings.applyPersisted(PersistedSettings())
            assertEquals("chapter", AppSettings.mangaTranslationMode)
            AppSettings.applyPersisted(SettingsStore(values).load())
            assertEquals("page", AppSettings.mangaTranslationMode)
            assertEquals(9, AppSettings.mangaTranslationAhead)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun identicalSaveSkipsTheSecondWrite() {
        val values = InMemoryKeyValueStore()
        val store = SettingsStore(values)
        val settings = PersistedSettings(pinnedSources = emptyList())

        assertTrue(store.save(settings))
        assertTrue(store.save(settings))
        assertEquals(1, values.writes)
    }

    @Test
    fun failedSaveReportsFailureAndKeepsThePreviousSnapshot() {
        val values = InMemoryKeyValueStore(failWrites = true)
        val store = SettingsStore(values)

        assertFalse(store.save(PersistedSettings(pinnedSources = emptyList())))
        assertEquals(0, values.writes)
    }

    @Test
    fun apiKeysNeverReachLogsOrToString() {
        val values = InMemoryKeyValueStore()
        val secrets = listOf(
            "google-secret",
            "gemini-secret",
            "openai-secret",
            "compatible-secret",
            "anthropic-secret",
            "deepl-secret",
            "yandex-secret",
        )
        val settings = PersistedSettings(
            googlePaKeys = secrets[0],
            geminiKeys = secrets[1],
            openAiKeys = secrets[2],
            openAiCompatibleKeys = secrets[3],
            anthropicKeys = secrets[4],
            deeplKeys = secrets[5],
            yandexCloudKeys = secrets[6],
        )

        val captured = ByteArrayOutputStream()
        val originalOut = System.out
        val originalErr = System.err
        System.setOut(PrintStream(captured, true))
        System.setErr(PrintStream(captured, true))
        try {
            SettingsStore(values).save(settings)
            SettingsStore(values).load()
            println(settings.toString())
        } finally {
            System.setOut(originalOut)
            System.setErr(originalErr)
        }

        val output = captured.toString()
        secrets.forEach { secret -> assertFalse("leaked $secret in: $output", output.contains(secret)) }
        assertFalse(settings.toString().contains("secret"))
    }

    @Test
    fun loadAppliesValuesToAppSettings() {
        val previous = AppSettings.persistedSnapshot()
        val values = InMemoryKeyValueStore()
        val saved = PersistedSettings(
            provider = "ANTHROPIC",
            anthropicKeys = "anthropic-key",
            globalTarget = "ru",
            translationGlobalMode = true,
            autoBackup = true,
            backupDirectory = "content://tree/backups",
            backupIncludeSettings = true,
            backupIncludeHistoryOnly = true,
            exportDirectory = "content://tree/exports",
            activePrompt = "custom prompt",
            mangaPrompt = "manga custom prompt",
            promptPresets = listOf("Only" to "Only prompt"),
            chunkConcurrency = 4,
            appLanguage = "de",
            gridColumns = 4,
            cardStyle = CardStyle.Horizontal,
            novelPrompts = listOf(NovelPrompt("url", "Title", "Prompt", append = false)),
            novelTranslation = mapOf("url" to TranslationConfig(enabled = true)),
            translationFavorites = listOf("de"),
            translationRecentPairs = listOf(TranslationPair("en", "de")),
            globalRegexRules = listOf(
                RegexRule(11, "a", "b", "Rule", enabled = true, wholeWords = true),
            ),
            novelRegexRules = mapOf(
                "url" to listOf(RegexRule(12, "c", "d", "Novel rule", enabled = false, wholeWords = false)),
            ),
            globalRegexApplyTo = RegexRuleScope.Both,
            novelRegexApplyTo = mapOf("url" to RegexRuleScope.Both),
            nextRuleId = 300L,
            userAgent = "agent",
            pinnedSources = listOf("local-manga", "alpha"),
            filterPresets = mapOf("alpha" to listOf(FilterPreset("Recent", CatalogFilters()))),
            searchHistory = mapOf(
                "alpha" to listOf("Dragon"),
                "__global__" to listOf("Solo"),
            ),
        )
        try {
            SettingsStore(values).save(saved)
            AppSettings.applyPersisted(SettingsStore(values).load())

            assertEquals("ANTHROPIC", AppSettings.provider)
            assertEquals("anthropic-key", AppSettings.anthropicKeys)
            assertEquals("ru", AppSettings.globalTarget)
            assertEquals(true, AppSettings.translationGlobalMode)
            assertEquals(true, AppSettings.autoBackup)
            assertEquals("content://tree/backups", AppSettings.backupDirectory)
            assertEquals(true, AppSettings.backupIncludeHistoryOnly)
            assertEquals("content://tree/exports", AppSettings.exportDirectory)
            assertEquals("custom prompt", AppSettings.activePrompt)
            assertEquals("manga custom prompt", AppSettings.mangaPrompt)
            assertEquals(listOf("Only" to "Only prompt"), AppSettings.promptPresets.toList())
            assertEquals(4, AppSettings.chunkConcurrency)
            assertEquals("de", AppSettings.appLanguage)
            assertEquals(4, AppSettings.gridColumns)
            assertEquals(CardStyle.Horizontal, AppSettings.cardStyle)
            assertEquals(listOf("de"), AppSettings.translationFavorites.toList())
            assertEquals(listOf(TranslationPair("en", "de")), AppSettings.translationRecentPairs.toList())
            assertEquals(11L, AppSettings.globalRegexRules.single().id)
            assertEquals(12L, AppSettings.novelRegexRules.getValue("url").single().id)
            assertEquals("agent", AppSettings.userAgent)
            assertEquals(listOf("local-manga", "alpha"), AppSettings.pinnedSources)
            assertEquals(listOf("Recent"), AppSettings.filterPresets.getValue("alpha").map { it.name })
            assertEquals(listOf("Dragon"), AppSettings.searchHistoryFor("alpha"))
            assertEquals(listOf("Solo"), AppSettings.searchHistoryFor("__global__"))
            assertEquals(saved, AppSettings.persistedSnapshot())
            assertEquals(300L, AppSettings.newRuleId())
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `ui scale is clamped on restore`() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.applyPersisted(PersistedSettings(uiScale = 500))
            assertEquals(150, AppSettings.uiScale)
            AppSettings.applyPersisted(PersistedSettings(uiScale = 10))
            assertEquals(50, AppSettings.uiScale)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `text and ui scales are independent and clamped`() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.applyPersisted(PersistedSettings(textScale = 150, uiScale = 100))
            assertEquals(150, AppSettings.textScale)
            assertEquals(100, AppSettings.uiScale)
            AppSettings.applyPersisted(PersistedSettings(textScale = 500, uiScale = 10))
            assertEquals(150, AppSettings.textScale)
            assertEquals(50, AppSettings.uiScale)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `rule scopes survive a store round trip`() {
        val rules = listOf(
            RegexRule(1, "a", "", "", true, false, RegexRuleScope.Original),
            RegexRule(2, "b", "", "", true, false, RegexRuleScope.Translation),
            RegexRule(3, "c", "", "", true, false, RegexRuleScope.Both),
        )
        val store = SettingsStore(InMemoryKeyValueStore())
        store.save(PersistedSettings(globalRegexRules = rules))

        val loaded = store.load()

        assertEquals(rules, loaded.globalRegexRules)
        assertEquals(rules.map { it.scope }, loaded.globalRegexRules.map { it.scope })
    }

    @Test
    fun `legacy rule records without a scope decode as both`() {
        // Records written before scopes existed have six fields, no seventh.
        val legacy = SettingsStore.encodeRecords(
            listOf(listOf("1", "a", "", "", "true", "false")),
        )

        val rules = SettingsStore.decodeRules(legacy)

        assertEquals(RegexRuleScope.Both, rules.single().scope)
    }

    private class InMemoryKeyValueStore(
        private val failWrites: Boolean = false,
    ) : KeyValueStore {
        private val values = linkedMapOf<String, Any>()
        var writes = 0
            private set

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun getString(key: String): String? = values[key] as? String

        override fun getInt(key: String): Int? = values[key] as? Int

        override fun getLong(key: String): Long? = values[key] as? Long

        override fun getBoolean(key: String): Boolean? = values[key] as? Boolean

        override fun put(values: Map<String, Any>): Boolean {
            if (failWrites) return false
            writes++
            this.values.putAll(values)
            return true
        }
    }
}
