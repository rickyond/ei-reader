package dev.eireader.app.features.settings.ui

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Global translation polish contracts: URL-keyed overrides, pair gating, limits. */
class TranslationPolishContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val screen = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSettingsScreen.kt"
    private val subScreens = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSubScreens.kt"
    private val manga = "src/main/java/dev/eireader/app/features/settings/ui/MangaTranslationSection.kt"
    private val profiles = "src/main/java/dev/eireader/app/features/settings/ui/CompatibleProfilesSection.kt"
    private val providerScreen = "src/main/java/dev/eireader/app/features/settings/ui/TranslationProviderScreen.kt"
    private val picker = "src/main/java/dev/eireader/app/features/settings/ui/TranslationProviderPicker.kt"

    @Test
    fun `novel overrides use the book url and migrate legacy keys`() {
        val text = source(subScreens)
        assertTrue(text.contains("s.novelTranslation[book.bookUrl]"))
        assertTrue(text.contains("s.novelTranslation[book.bookKey]"))
        assertTrue(text.contains("bookUrl = book.bookUrl"))
        assertTrue(text.contains("legacyKey = book.bookKey"))
        assertTrue(text.contains("s.novelTranslation.remove(legacyKey)"))
    }

    @Test
    fun `global switch requires a valid distinct pair`() {
        val text = source(screen)
        assertTrue(text.contains("s.globalSource.isNotBlank() && s.globalTarget.isNotBlank()"))
        assertTrue(text.contains("!hasGlobalPair && s.globalSource.isBlank() -> R.string.st_tr_global_needs_source"))
        assertTrue(text.contains("!hasGlobalPair -> R.string.st_tr_global_needs_pair"))
        assertTrue(text.contains("sameGlobalPair -> R.string.st_pt_pair_same"))
        assertTrue(text.contains("enabled = globalPairValid"))
        assertTrue(text.contains("s.globalSource == s.globalTarget"))
    }

    @Test
    fun `search translations row stays visible for non-llm providers`() {
        val text = source(screen)
        val searchCard = text.indexOf("item(key = \"search\")")
        val promptsGuard = text.lastIndexOf("if (isLlm) {", text.indexOf("item(key = \"prompts\")"))
        val promptsCard = text.indexOf("item(key = \"prompts\")")
        assertTrue(searchCard > 0)
        assertTrue(promptsGuard > 0)
        assertTrue(searchCard < promptsGuard)
        assertTrue(searchCard < promptsCard)
        val searchBlock = text.substring(searchCard, text.indexOf("item(key = \"prompts\")", searchCard))
        assertTrue(searchBlock.contains("SettingsRoutes.TranslationSearch"))
        assertTrue(searchBlock.contains("R.string.st_ts_title"))
        val promptsBlock = text.substring(promptsCard, text.indexOf("item(key = \"advanced\")", promptsCard))
        assertFalse(promptsBlock.contains("SettingsRoutes.TranslationSearch"))
    }

    @Test
    fun `global sections follow ia order with advanced limits last`() {
        val text = source(screen)
        fun at(key: String): Int = text.indexOf("item(key = \"$key\")")
        val order = listOf("mode", "provider", "cache", "display", "manga", "novels", "plugins", "search", "prompts", "advanced")
        val positions = order.map(::at)
        assertTrue(positions.toString(), positions.all { it > 0 })
        assertEquals(positions.toString(), positions.sorted(), positions)
        // The manga card is conditional on MangaFeature.available; cache is not.
        val mangaAt = at("manga")
        val cacheAt = at("cache")
        assertTrue(text.substring(text.lastIndexOf("if (mangaAvailable) {", mangaAt), mangaAt).isNotBlank())
        assertFalse(text.substring(text.lastIndexOf("if (", cacheAt), cacheAt).contains("mangaAvailable"))
    }

    @Test
    fun `editing a provider only opens its detail page`() {
        val text = source(picker)
        val selectStart = text.indexOf("val select")
        val editStart = text.indexOf("Icons.Filled.Edit")
        val editCall = text.indexOf("onClick = { onEdit(option) }")
        assertTrue(selectStart > 0 && editStart > selectStart && editCall > editStart)
        val selectBlock = text.substring(selectStart, editStart)
        assertTrue(selectBlock.contains("s.provider = option.key"))
        assertTrue(selectBlock.contains("chunkConcurrency"))
        val editBlock = text.substring(editStart, editCall + 40)
        assertFalse(editBlock.contains("s.provider = option.key"))
        assertFalse(editBlock.contains("chunkConcurrency"))
        val screenText = source(screen)
        val detailOpen = screenText.indexOf("onOpen(SettingsRoutes.providerDetail(providerOption.key))")
        assertTrue(detailOpen > 0)
        val detailBlock = screenText.substring(
            screenText.lastIndexOf("EiIconButton(", detailOpen),
            detailOpen + 60,
        )
        assertFalse(detailBlock.contains("providerPickerOpen"))
    }

    @Test
    fun `max output tokens has one llm-only control with a shared cap`() {
        val text = source(screen)
        assertTrue(text.contains("R.string.st_tr_max_output"))
        assertFalse(Regex("R\\.string\\.st_tr_tokens\\b").containsMatchIn(text))
        assertFalse(text.contains("item(key = \"limits\")"))
        assertTrue(text.contains("if (isLlm)"))
        assertTrue(text.contains("range = 0f..16_000f"))
        val profileText = source(profiles)
        assertTrue(profileText.contains("toLimit(16_000)"))
        assertFalse(profileText.contains("toLimit(8_192)"))
    }

    @Test
    fun `language picker keeps global explicit and pair section is open with swap`() {
        val text = source(subScreens)
        assertTrue(text.contains("if (!isGlobal && code == explicit) \"\" else code"))
        assertTrue(text.contains("initiallyExpanded = true"))
        assertTrue(text.contains("R.string.st_pt_swap"))
        assertTrue(text.contains("Icons.Filled.SwapHoriz"))
    }

    @Test
    fun `provider keys sit in provider card before prompts and use the key editor`() {
        val text = source(screen)
        val keysRow = text.indexOf("SettingsRoutes.ProviderKeys")
        val promptsCard = text.indexOf("item(key = \"prompts\")")
        assertTrue(keysRow > 0 && promptsCard > 0)
        assertTrue(keysRow < promptsCard)
        val provider = source(providerScreen)
        assertTrue(Regex("ProviderKeysEditor\\(").findAll(provider).count() >= 6)
        val editor = source("src/main/java/dev/eireader/app/features/settings/ui/ProviderKeysEditor.kt")
        assertTrue(editor.contains("revealable = true"))
        assertTrue(editor.contains("st_tr_key_add"))
        assertFalse(text.contains("deepseek-chat"))
        assertFalse(text.contains("mistral-small-latest"))
    }

    @Test
    fun `picking a service opens its own page with keys and settings`() {
        val text = source(screen)
        assertTrue(text.contains("TranslationProviderSheet("))
        assertTrue(text.contains("onOpen(SettingsRoutes.providerDetail(providerOption.key))"))
        assertTrue(text.contains("providerPickerOpen = true"))
        assertTrue(text.contains("R.string.st_tr_provider_change"))
        assertTrue(text.contains("if (providerOption.hasSettings)"))
        assertFalse(text.contains("SettingsRadioRow("))
        assertFalse(text.contains("ProviderKeysEditor("))
        val pickerText = source(picker)
        assertTrue(pickerText.contains("s.provider = option.key"))
        assertTrue(pickerText.contains("if (option.hasSettings)"))
        assertTrue(pickerText.contains("onClick = { onEdit(option) }"))
        assertTrue(pickerText.contains("TranslationProviderOption.entries.filter { it.isLlm }"))
        assertTrue(pickerText.contains("TranslationProviderOption.entries.filterNot { it.isLlm }"))
        val provider = source(providerScreen)
        assertTrue(provider.contains("R.string.st_tr_openai_url"))
        assertTrue(provider.contains("R.string.st_tr_gemini_model_tip"))
        assertTrue(provider.contains("CompatibleProfilesSection()"))
        assertTrue(provider.contains("R.string.st_tr_yandex_cloud_folder"))
        val common = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsCommon.kt")
        assertTrue(common.contains("ProviderDetail"))
        assertTrue(Regex("hasSettings = false").findAll(common).count() == 3)
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("SettingsRoutes.ProviderDetail"))
        assertTrue(shell.contains("providerHeader"))
    }

    @Test
    fun `sheet provider rows mirror settings with edit for services with settings`() {
        val text = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationConfigContent.kt")
        assertTrue(text.contains("subtitle = stringResource(option.description)"))
        assertTrue(text.contains("trailing = if (hasBadge || option.hasSettings)"))
        assertTrue(text.contains("Icons.Filled.Edit"))
        assertTrue(text.contains("onEditProvider(option)"))
        assertTrue(text.contains("Modifier.padding(horizontal = EiSpace.S)"))
        assertFalse(text.contains("CompatibleProfilesSection()"))
        assertFalse(text.contains("EiDialog("))
    }

    @Test
    fun `provider summary names inherited or active service with endpoint`() {
        assertEquals(
            "Global — Google PA",
            providerSummary("", "Google PA", "Global — Google PA", null),
        )
        assertEquals(
            "Gemini",
            providerSummary("GEMINI", "Gemini", "Global — Gemini", " "),
        )
        assertEquals(
            "Global — OpenAI-compatible · Local",
            providerSummary("", "OpenAI-compatible", "Global — OpenAI-compatible", "Local"),
        )
        assertEquals(
            "OpenAI-compatible · Local",
            providerSummary("OPENAI_COMPATIBLE", "OpenAI-compatible", "Global — OpenAI-compatible", "Local"),
        )
    }

    @Test
    fun `config content orders pair before service and shows provider readiness`() {
        val content = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationConfigContent.kt")
        val enableAt = content.indexOf("title = stringResource(R.string.st_translation_enable)")
        val pairAt = content.indexOf("TranslationPairControls(")
        val providerAt = content.indexOf("title = stringResource(R.string.st_tr_provider)")
        val afterPairAt = content.indexOf("afterPair?.invoke()")
        assertTrue("enable<$pairAt<$providerAt<$afterPairAt", enableAt > 0 && enableAt < pairAt)
        assertTrue("pair<$providerAt", pairAt < providerAt)
        assertTrue("provider<$afterPairAt", providerAt < afterPairAt)
        assertTrue(content.contains("R.string.st_tr_provider_group_ai"))
        assertTrue(content.contains("R.string.st_tr_provider_group_machine"))
        assertTrue(content.contains("TranslationProviderOption.entries.filter { it.isLlm }"))
        assertTrue(content.contains("TranslationProviderOption.entries.filterNot { it.isLlm }"))
        assertTrue(content.contains("option.keyMissing()"))
        assertTrue(content.contains("R.string.st_tr_provider_key_missing"))
        assertTrue(content.contains("R.string.st_tr_provider_experimental"))
        assertTrue(content.contains("R.string.st_tr_provider_inherited"))
        assertTrue(content.contains("R.string.st_tr_compatible_active"))
        assertTrue(content.contains("R.string.st_tr_edit_provider_cd"))
        assertTrue(content.contains("stringResource(R.string.st_tr_edit_provider_cd,"))
        assertTrue(content.contains("stringResource(option.label)"))
        assertTrue(content.contains("R.string.st_tr_provider_edit_global_hint"))
        assertTrue(content.contains("provider.label"))
    }

    @Test
    fun `inherit row shows missing key badge only when inherit is selected`() {
        assertFalse(inheritRowKeyMissing(inheritSelected = false, effectiveProviderMissingKey = false))
        assertFalse(inheritRowKeyMissing(inheritSelected = false, effectiveProviderMissingKey = true))
        assertFalse(inheritRowKeyMissing(inheritSelected = true, effectiveProviderMissingKey = false))
        assertTrue(inheritRowKeyMissing(inheritSelected = true, effectiveProviderMissingKey = true))
        val content = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationConfigContent.kt")
        assertTrue(content.contains("trailing = if (inheritSelected)"))
        assertTrue(content.contains("if (inheritKeyMissing)"))
        assertTrue(content.contains("val missingKey = option.keyMissing()"))
        assertTrue(content.contains("if (missingKey)"))
    }

    @Test
    fun `override save gate stays disabled when clean and allows valid dirty drafts`() {
        val previousSource = AppSettings.globalSource
        val previousTarget = AppSettings.globalTarget
        AppSettings.globalSource = "en"
        AppSettings.globalTarget = "id"
        try {
            val saved = TranslationConfig(enabled = true, source = "en", target = "ru")
            val changed = saved.copy(target = "de")
            assertFalse(overrideTranslationSaveEnabled(existing = null, draft = TranslationConfig()))
            assertFalse(overrideTranslationSaveEnabled(existing = saved, draft = saved))
            assertTrue(overrideTranslationSaveEnabled(existing = null, draft = saved))
            assertTrue(overrideTranslationSaveEnabled(existing = saved, draft = changed))
            assertFalse(
                overrideTranslationSaveEnabled(
                    existing = saved,
                    draft = TranslationConfig(enabled = true, source = "en", target = "en"),
                ),
            )
        } finally {
            AppSettings.globalSource = previousSource
            AppSettings.globalTarget = previousTarget
        }
        val text = source(subScreens)
        assertTrue(text.contains("doneEnabled = overrideTranslationSaveEnabled(existing, config)"))
        assertTrue(Regex("doneEnabled = overrideTranslationSaveEnabled\\(existing, config\\)").findAll(text).count() == 2)
    }

    @Test
    fun `translation config saver preserves every field and sheets restore drafts`() {
        val draft = TranslationConfig(
            enabled = true,
            source = "ja",
            target = "en",
            provider = "OPENAI_COMPATIBLE",
            full = true,
            prompt = "glossary only",
            hideLibrary = false,
            hideHistory = true,
            hideCatalog = true,
            hideSearch = false,
            chapterTitles = false,
        )
        assertEquals(draft, translationConfigFromSaveableRow(translationConfigSaveableRow(draft)))
        val text = source(subScreens)
        assertTrue(text.contains("var config by rememberSaveable(pluginId, stateSaver = TranslationConfigSaver)"))
        assertTrue(text.contains("var editingProviderKey by rememberSaveable(pluginId)"))
        assertTrue(text.contains("var confirmReset by rememberSaveable(pluginId)"))
        assertTrue(text.contains("var pendingDiscard by rememberSaveable(pluginId)"))
        assertTrue(text.contains("var config by rememberSaveable(bookUrl, legacyKey, stateSaver = TranslationConfigSaver)"))
        assertTrue(text.contains("var editingProviderKey by rememberSaveable(bookUrl, legacyKey)"))
        assertTrue(text.contains("var confirmReset by rememberSaveable(bookUrl, legacyKey)"))
        assertTrue(text.contains("var pendingDiscard by rememberSaveable(bookUrl, legacyKey)"))
    }

    @Test
    fun `translation locales are free of mojibake and language rows use a format string`() {
        val locales = listOf(
            "values", "values-ru", "values-es", "values-pt", "values-in", "values-vi",
            "values-fr", "values-de", "values-it", "values-tr", "values-ar",
        )
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            assertFalse("$locale has replacement character", xml.contains('\uFFFD'))
            assertFalse("$locale has mojibake", xml.contains("Ð") || xml.contains("Ù"))
            assertTrue("$locale missing language code format", xml.contains("name=\"st_pt_language_code_fmt\">%1\$s (%2\$s)</string>"))
        }
        assertTrue(source("src/main/res/values-ar/strings.xml").contains("name=\"st_tr_compatible_active\">نشط</string>"))
        assertTrue(source("src/main/res/values-ru/strings.xml").contains("name=\"st_tr_compatible_active\">Активен</string>"))
        val text = source(subScreens)
        assertFalse(text.contains("uiLanguageName(code)} (\$code)"))
        assertTrue(text.contains("stringResource(R.string.st_pt_language_code_fmt, uiLanguageName(code), code)"))
    }

    @Test
    fun `provider picker edit description names the provider and shared sheets gate save`() {
        val pickerText = source(picker)
        assertFalse(pickerText.contains("R.string.st_edit"))
        assertTrue(pickerText.contains("contentDescription = stringResource(R.string.st_tr_edit_provider_cd, stringResource(option.label))"))
        val bookSheets = source("src/main/java/dev/eireader/app/features/book/ui/BookSheets.kt")
        assertTrue(bookSheets.contains("doneEnabled = dirty && isTranslationSaveEnabled(config)"))
        assertTrue(bookSheets.contains("saveReaderTranslation(s.novelTranslation, bookUrl, config)"))
        val mangaPanel = source("src/main/java/dev/eireader/app/features/reader/ui/AppMangaTranslationPanel.kt")
        assertTrue(mangaPanel.contains("doneEnabled = dirty && isTranslationSaveEnabled(config)"))
        assertTrue(mangaPanel.contains("saveReaderTranslation(s.novelTranslation, bookUrl, config)"))
    }

    @Test
    fun `translation editors open pages instead of dialogs inside editors`() {
        val content = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationConfigContent.kt")
        assertFalse(content.contains("EiDialog("))
        val profilesText = source(profiles)
        assertFalse(profilesText.contains("EiDialog("))
        assertTrue(profilesText.contains("CompatibleProfileEditor("))
        assertTrue(profilesText.contains("BackHandler(onBack = onBack)"))
        val editor = source("src/main/java/dev/eireader/app/features/settings/ui/ProviderKeysEditor.kt")
        assertFalse(editor.contains("EiDialog("))
        assertTrue(editor.contains("if (adding)"))
        assertFalse(source(manga).contains("AppBottomSheet("))
        assertFalse(source(screen).contains("EiConfirmDialog("))
        val providerPage = source("src/main/java/dev/eireader/app/features/settings/ui/TranslationProviderScreen.kt")
        assertTrue(providerPage.contains("BackHandler(onBack = onBack)"))
        listOf(
            "reader/ui/AppReaderTranslationPanel.kt",
            "reader/ui/AppMangaTranslationPanel.kt",
            "book/ui/BookSheets.kt",
            "settings/ui/TranslationSubScreens.kt",
        ).forEach { rel ->
            assertTrue(rel, source("src/main/java/dev/eireader/app/features/$rel").contains("TranslationProviderPage("))
        }
    }

    @Test
    fun `key rotation toggle drives the provider config`() {
        val text = source(screen)
        assertTrue(text.contains("R.string.st_tr_key_rotation"))
        assertTrue(text.contains("checked = s.keyRoundRobin"))
        assertTrue(text.contains("onChange = { s.keyRoundRobin = it }"))
        val resolver = source("src/main/java/dev/eireader/app/features/translation/data/TranslationConfigResolver.kt")
        assertTrue(resolver.contains("KeyRotationMode.ROUND_ROBIN"))
        assertTrue(resolver.contains("KeyRotationMode.FAILOVER"))
    }

    @Test
    fun `status rows are not fake actions and dead strings are gone`() {
        val mangaText = source(manga)
        assertFalse(mangaText.contains("onClick = {}"))
        assertTrue(mangaText.contains("SettingsInfoRow("))
        val defaultStrings = source("src/main/res/values/strings.xml")
        val dead = listOf(
            "st_tr_global_title",
            "st_tr_mode_desc",
            "st_tr_pair_desc",
            "st_tr_levels_hint",
            "st_tr_parallel_order",
            "st_tr_parallel_order_desc",
            "st_tr_limits",
            "st_tr_limits_desc",
            "st_tr_tokens",
            "st_tr_tokens_desc",
        )
        dead.forEach { name -> assertFalse("dead string $name", defaultStrings.contains("name=\"$name\"")) }
        assertFalse(defaultStrings.contains("Default: Auto"))
        val deadExtras = listOf(
            "st_tr_openai_compatible_url_tip",
            "st_tr_openai_compatible_model_tip",
            "st_tr_novel_enable",
        )
        val locales = listOf(
            "values", "values-ru", "values-es", "values-pt", "values-in", "values-vi",
            "values-fr", "values-de", "values-it", "values-tr", "values-ar",
        )
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            deadExtras.forEach { name ->
                assertFalse("$locale dead string $name", xml.contains("name=\"$name\""))
            }
        }
    }
}
