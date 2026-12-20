package dev.eireader.app.features.settings.ui

import java.io.File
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
        assertTrue(text.contains("sameGlobalPair -> R.string.st_pt_pair_same"))
        assertTrue(text.contains("enabled = globalPairValid"))
        assertTrue(text.contains("s.globalSource == s.globalTarget"))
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
        val pick = text.indexOf("onOpen(SettingsRoutes.providerDetail(option.key))")
        assertTrue(pick > 0)
        assertTrue(text.contains("s.provider = option.key"))
        assertTrue(text.contains("if (option.hasSettings)"))
        assertTrue(text.contains("trailing = if (option.hasSettings)"))
        assertFalse(text.contains("ProviderKeysEditor("))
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
        assertTrue(text.contains("trailing = if (option.hasSettings)"))
        assertTrue(text.contains("Icons.Filled.Edit"))
        assertTrue(text.contains("onEditProvider(option)"))
        assertTrue(text.contains("Modifier.padding(horizontal = EiSpace.S)"))
        assertFalse(text.contains("CompatibleProfilesSection()"))
        assertFalse(text.contains("EiDialog("))
    }

    @Test
    fun `translation editors open a page and never stack modals`() {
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
    }
}
