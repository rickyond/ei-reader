package dev.eireader.app.features.settings.ui

import dev.eireader.app.features.settings.data.NovelPrompt
import dev.eireader.data.library.TranslationCacheStats
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 3 translation contracts: provider picker, test probe, cache card, scope hint, pair rows. */
class TranslationWave3ContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val screen = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSettingsScreen.kt"
    private val picker = "src/main/java/dev/eireader/app/features/settings/ui/TranslationProviderPicker.kt"
    private val testRow = "src/main/java/dev/eireader/app/features/settings/ui/TranslationTestRow.kt"
    private val cacheCard = "src/main/java/dev/eireader/app/features/settings/ui/TranslationCacheCard.kt"
    private val providerScreen = "src/main/java/dev/eireader/app/features/settings/ui/TranslationProviderScreen.kt"
    private val subScreens = "src/main/java/dev/eireader/app/features/settings/ui/TranslationSubScreens.kt"
    private val common = "src/main/java/dev/eireader/app/features/settings/ui/SettingsCommon.kt"
    private val shell = "src/main/java/dev/eireader/app/shell/EiShell.kt"

    private val locales = listOf(
        "values", "values-ru", "values-es", "values-pt", "values-in", "values-vi",
        "values-fr", "values-de", "values-it", "values-tr", "values-ar",
    )

    @Test
    fun `provider flags split keyless free services and experimental ones`() {
        val keyless = listOf(
            TranslationProviderOption.GoogleFree,
            TranslationProviderOption.YandexFree,
            TranslationProviderOption.YandexPa,
        )
        assertTrue(keyless.none { it.needsApiKey() })
        val keyed = listOf(
            TranslationProviderOption.GooglePa,
            TranslationProviderOption.Gemini,
            TranslationProviderOption.OpenAi,
            TranslationProviderOption.OpenAiCompatible,
            TranslationProviderOption.Anthropic,
            TranslationProviderOption.DeepL,
            TranslationProviderOption.YandexCloud,
        )
        assertTrue(keyed.all { it.needsApiKey() })
        assertTrue(TranslationProviderOption.YandexFree.isExperimental())
        assertTrue(TranslationProviderOption.YandexPa.isExperimental())
        assertTrue(TranslationProviderOption.entries.none { it != TranslationProviderOption.YandexFree && it != TranslationProviderOption.YandexPa && it.isExperimental() })
        val text = source(common)
        assertTrue(text.contains("activeCompatibleProfile("))
        assertTrue(text.contains("active?.keys ?: AppSettings.openAiCompatibleKeys"))
        assertTrue(text.contains("fun TranslationProviderOption.keyMissing()"))
    }

    @Test
    fun `provider picker groups rows with badges and one layer sheet`() {
        val text = source(picker)
        assertTrue(text.contains("AppBottomSheet("))
        assertFalse(text.contains("EiDialog("))
        assertFalse(text.contains("EiConfirmDialog("))
        assertTrue(text.contains("R.string.st_tr_provider_group_ai"))
        assertTrue(text.contains("R.string.st_tr_provider_group_machine"))
        assertTrue(text.contains("TranslationProviderOption.entries.filter { it.isLlm }"))
        assertTrue(text.contains("TranslationProviderOption.entries.filterNot { it.isLlm }"))
        assertTrue(text.contains("EiPickerRow("))
        assertTrue(text.contains("R.string.st_tr_compatible_active"))
        assertTrue(text.contains("R.string.st_tr_provider_experimental"))
        assertTrue(text.contains("R.string.st_tr_provider_key_missing"))
        assertTrue(text.contains("emphasized = true"))
        assertTrue(text.contains("EiTag("))
        assertTrue(text.contains("EiIconButton("))
        assertTrue(text.contains("Icons.Filled.Edit"))
        assertTrue(text.contains("if (option.hasSettings)"))
        assertTrue(text.contains("val select:"))
        assertTrue(text.contains("s.chunkConcurrency = s.chunkConcurrency.coerceAtMost(option.maxChunkConcurrency)"))
        // Persisted non-canonical keys still match a row so Active badge shows.
        assertTrue(text.contains("val resolvedActiveKey = TranslationProviderOption.from(activeKey).key"))
        assertEquals(2, Regex("activeKey = resolvedActiveKey").findAll(text).count())
        assertEquals("GEMINI", TranslationProviderOption.from("GEMINI").key)
        // Persisted keys outside the enum fall back to the safe default,
        // matching TranslationProviderScreen's active check.
        assertEquals("GOOGLE_PA", TranslationProviderOption.from("gemini").key)
        assertEquals("GOOGLE_PA", TranslationProviderOption.from("legacy").key)
    }

    @Test
    fun `global translation summary opens picker and keeps keys test cache and scope hint`() {
        val text = source(screen)
        assertTrue(text.contains("var providerPickerOpen by remember"))
        assertTrue(text.contains("SettingsValueRow("))
        assertTrue(text.contains("stringResource(providerOption.label)"))
        assertTrue(text.contains("stringResource(providerOption.description)"))
        assertTrue(text.contains("R.string.st_tr_provider_change"))
        assertTrue(text.contains("providerPickerOpen = true"))
        assertTrue(text.contains("TranslationTestRow(providerKey = providerOption.key)"))
        assertTrue(text.contains("SettingsRoutes.ProviderKeys"))
        assertTrue(text.contains("TranslationCacheCard(library = library)"))
        assertTrue(text.contains("SettingsHint(stringResource(R.string.st_tr_scope_hint))"))
        assertTrue(text.contains("library: LibraryRepository"))
        assertTrue(text.contains("if (providerPickerOpen) {"))
        assertTrue(text.contains("TranslationProviderSheet("))
        assertTrue(text.contains("onEdit = {"))
        assertFalse(text.contains("SettingsRadioRow("))
        assertFalse(text.contains("EiConfirmDialog("))
        val shellText = source(shell).replace("\r\n", "\n")
        assertTrue(shellText.contains(".libraryRepository"))
        assertFalse(shellText.contains("as dev.eireader.app.EiApp)\n                        .libraryRepository"))
        assertTrue(shellText.contains("library = app.libraryRepository"))
        assertTrue(shellText.contains("TranslationSettingsScreen("))
        assertTrue(text.contains("activeKey = TranslationProviderOption.from(s.provider).key"))
    }

    @Test
    fun `test translation row probes active provider with timing and failure text`() {
        val text = source(testRow)
        assertTrue(text.contains("internal const val TRANSLATION_TEST_SAMPLE = \"Hello\""))
        assertTrue(text.contains(".testActiveProvider(sample = TRANSLATION_TEST_SAMPLE)"))
        assertTrue(text.contains("System.nanoTime()"))
        assertTrue(text.contains("describeTranslationFailure(outcome.error).take(120)"))
        assertTrue(text.contains("R.string.st_tr_compatible_test_ok"))
        assertTrue(text.contains("R.string.st_tr_compatible_test_failed"))
        assertTrue(text.contains("R.string.st_tr_test_translation"))
        assertFalse(text.contains("st_tr_test_sample"))
        assertTrue(text.contains("if (testing) return@SettingsValueRow"))
        // State is keyed by provider and the old job is cancelled on switch,
        // so an in-flight result can never land on the new provider or lock it.
        assertTrue(text.contains("remember(providerKey)"))
        assertTrue(text.contains("DisposableEffect(providerKey)"))
        assertTrue(text.contains("probeJob?.cancel()"))
        assertTrue(text.contains("catch (e: CancellationException)"))
        assertTrue(text.contains("throw e"))
        assertTrue(text.contains("ensureActive()"))
        assertTrue(text.contains("if (isActive)"))
        assertTrue(text.contains("describeTranslationFailure(null)"))
        assertFalse(text.contains("LaunchedEffect(providerKey)"))
        assertTrue(text.contains("try {"))
        assertTrue(text.contains("} finally {"))
        assertTrue(text.contains("testing = false"))
        assertFalse(text.contains("EiLog"))
        assertFalse(text.contains("android.util.Log"))
        assertFalse(text.contains("println("))
        val detail = source(providerScreen)
        assertTrue(detail.contains("val activeProviderKey = TranslationProviderOption.from(s.provider).key"))
        assertTrue(detail.contains("option.key == activeProviderKey"))
        assertTrue(detail.contains("TranslationTestRow(providerKey = option.key)"))
        val graph = source("src/main/java/dev/eireader/app/di/TranslationGraph.kt")
        assertTrue(graph.contains("val (resolvedSource, resolvedTarget) = resolveProbePair(target, AppSettings.globalTarget)"))
        assertFalse(graph.contains("pingLanguage(source, AppSettings.globalSource"))
        assertFalse(graph.contains("resolvedSource = if (resolvedTarget == PING_TARGET)"))
        assertTrue(graph.contains("return PING_SOURCE to safeTarget"))
    }

    @Test
    fun `cache card loads stats on io and clears after inline confirm`() {
        val text = source(cacheCard)
        assertTrue(text.contains("library.translationCacheStats()"))
        assertTrue(text.contains("library.clearTranslationCache()"))
        assertTrue(text.contains("withContext(Dispatchers.IO)"))
        assertTrue(text.contains("var reloadToken by remember"))
        assertTrue(text.contains("LaunchedEffect(library, reloadToken)"))
        assertTrue(text.contains("onClick = { reloadToken += 1 }"))
        assertTrue(text.contains("R.string.st_tr_cache_retry"))
        assertTrue(text.contains("var panel by remember"))
        assertTrue(text.contains("if (!panel.confirming)"))
        assertTrue(text.contains("panel = panel.open()"))
        assertTrue(text.contains("panel = panel.cancel()"))
        assertTrue(text.contains("panel = panel.startClear()"))
        assertTrue(text.contains("panel = panel.clearResult(outcome.clearFailed)"))
        assertTrue(text.contains("R.string.st_tr_cache_clear_confirm_title"))
        assertTrue(text.contains("R.string.st_tr_cache_clear_confirm_desc"))
        assertTrue(text.contains("busy = clearing"))
        assertTrue(text.contains("R.string.st_tr_cache_chapters"))
        assertTrue(text.contains("R.string.st_tr_cache_blocks"))
        assertTrue(text.contains("clearCacheThenReload("))
        assertFalse(text.contains("EiConfirmDialog("))
        assertFalse(text.contains("AlertDialog("))
    }

    @Test
    fun `cache confirm state clears stale failure on reopen and cancel`() {
        val failed = CacheConfirmUiState(confirming = true, clearFailed = true)
        val reopened = failed.open()
        assertTrue(reopened.confirming)
        assertFalse(reopened.clearFailed)
        val cancelled = failed.cancel()
        assertFalse(cancelled.confirming)
        assertFalse(cancelled.clearFailed)
        val retry = failed.startClear()
        assertTrue(retry.confirming)
        assertFalse(retry.clearFailed)
        val stillFailed = retry.clearResult(failed = true)
        assertTrue(stillFailed.confirming)
        assertTrue(stillFailed.clearFailed)
        val done = stillFailed.clearResult(failed = false)
        assertFalse(done.confirming)
        assertFalse(done.clearFailed)
    }

    @Test
    fun `cache clear helper keeps clear and reload failures separate`() = runBlocking {
        var reloadCalled = false
        val clearFail = clearCacheThenReload(
            clear = { throw IllegalStateException("boom") },
            reload = {
                reloadCalled = true
                TranslationCacheStats(1, 2)
            },
        )
        assertTrue(clearFail.clearFailed)
        assertFalse(clearFail.reloadFailed)
        assertFalse(reloadCalled)
        assertEquals(TranslationCacheStats(0, 0), clearFail.stats)

        val reloadFail = clearCacheThenReload(
            clear = {},
            reload = { throw IllegalStateException("boom") },
        )
        assertFalse(reloadFail.clearFailed)
        assertTrue(reloadFail.reloadFailed)
        assertEquals(TranslationCacheStats(0, 0), reloadFail.stats)

        val ok = clearCacheThenReload(
            clear = {},
            reload = { TranslationCacheStats(3, 4) },
        )
        assertFalse(ok.clearFailed)
        assertFalse(ok.reloadFailed)
        assertEquals(TranslationCacheStats(3, 4), ok.stats)
    }

    @Test
    fun `prompt discard guard blocks every dismiss while dirty`() {
        assertFalse(promptDismissIsBlocked(false))
        assertTrue(promptDismissIsBlocked(true))
        val clean = promptDismissDecision(false)
        assertFalse(clean.blocked)
        assertFalse(clean.showDiscard)
        val dirty = promptDismissDecision(true)
        assertTrue(dirty.blocked)
        assertTrue(dirty.showDiscard)
        // Second Back/scrim while the discard panel is already open stays blocked.
        assertEquals(dirty, promptDismissDecision(true))
        val text = source(screen)
        assertFalse(text.contains("dirty && !pendingDiscard"))
        assertTrue(text.contains("onDismissAttempt = {"))
        assertTrue(text.contains("val decision = promptDismissDecision(dirty)"))
        assertTrue(text.contains("if (decision.showDiscard) pendingDiscard = true else onClose()"))
        assertTrue(text.contains("if (decision.showDiscard) pendingDiscard = true"))
        assertTrue(text.contains("decision.blocked"))
        assertTrue(text.contains("internal fun DiscardChangesInline("))
        assertTrue(text.contains("onDiscard = onClose"))
        assertTrue(text.contains("onKeepEditing = { pendingDiscard = false }"))
        assertTrue(text.contains("onSaveText(text)"))
        assertTrue(text.contains("LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }"))
    }

    @Test
    fun `novel prompt dirty tracks text and append mode changes`() {
        val item = NovelPrompt("url", "Title", "Prompt", append = false)
        assertFalse(novelPromptDirty("Prompt", false, item))
        assertTrue(novelPromptDirty("Prompt edited", false, item))
        assertTrue(novelPromptDirty("Prompt", true, item))
        assertTrue(novelPromptDirty("Prompt edited", true, item))
    }

    @Test
    fun `novel prompt sheet guards dirty dismiss like the global prompt sheet`() {
        val text = source(subScreens).replace("\r\n", "\n")
        val start = text.indexOf("private fun NovelPromptSheet(")
        val end = text.indexOf("private fun TranslationListSkeleton(", start)
        assertTrue(start > 0 && end > start)
        val sheet = text.substring(start, end)
        assertTrue(sheet.contains("val dirty = novelPromptDirty(text, append, item)"))
        assertTrue(sheet.contains("onDismissAttempt = {"))
        assertTrue(sheet.contains("val decision = promptDismissDecision(dirty)"))
        assertTrue(sheet.contains("if (decision.showDiscard) pendingDiscard = true else onClose()"))
        assertTrue(sheet.contains("if (decision.showDiscard) pendingDiscard = true"))
        assertTrue(sheet.contains("decision.blocked"))
        assertTrue(sheet.contains("stickyHeader = if (dirty && pendingDiscard)"))
        assertTrue(sheet.contains("DiscardChangesInline("))
        assertTrue(sheet.contains("descriptionRes = R.string.st_np_discard_desc"))
        assertTrue(sheet.contains("onDiscard = onClose"))
        assertTrue(sheet.contains("onKeepEditing = { pendingDiscard = false }"))
        assertTrue(sheet.contains("LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }"))
        // Apply saves both fields and closes; Delete asks for inline confirm first.
        assertTrue(sheet.contains("item.copy(prompt = text, append = append)"))
        assertTrue(sheet.contains("var pendingDelete by remember"))
        assertTrue(sheet.contains("R.string.st_np_delete_confirm_title"))
        assertTrue(sheet.contains("R.string.st_np_delete_confirm_desc"))
        assertTrue(sheet.contains("R.string.st_cancel"))
        assertTrue(sheet.contains("onClick = { pendingDelete = true }"))
        assertTrue(sheet.contains("s.novelPrompts.removeAll { it.bookUrl == item.bookUrl }"))
        assertTrue(sheet.contains("onClose()"))
    }

    @Test
    fun `novel prompts empty state distinguishes no data from no search matches`() {
        val text = source(subScreens)
        val start = text.indexOf("fun NovelPromptsScreen(")
        val end = text.indexOf("internal fun novelPromptDirty(", start)
        assertTrue(start > 0 && end > start)
        val screen = text.substring(start, end)
        assertTrue(screen.contains("if (s.novelPrompts.isEmpty())"))
        assertTrue(screen.contains("else if (shown.isEmpty())"))
        assertTrue(screen.contains("R.string.st_tr_overrides_no_results_title"))
        assertTrue(screen.contains("R.string.st_tr_overrides_no_results_desc"))
        assertTrue(screen.contains("R.string.st_ts_clear_search"))
        assertTrue(screen.contains("onAction = { query = \"\" }"))
    }

    @Test
    fun `override sheets keep reset and discard panels in sticky header and guard dirty`() {
        val text = source(subScreens).replace("\r\n", "\n")
        val pluginStart = text.indexOf("fun PluginTranslationSheet(")
        val novelStart = text.indexOf("private fun NovelTranslationSheet(")
        val resetStart = text.indexOf("internal fun ResetOverrideInline(")
        assertTrue(pluginStart > 0 && novelStart > pluginStart && resetStart > novelStart)
        listOf(
            text.substring(pluginStart, novelStart),
            text.substring(novelStart, resetStart),
        ).forEach { sheet ->
            assertTrue(sheet.contains("val dirty = config !="))
            assertTrue(sheet.contains("LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }"))
            assertTrue(sheet.contains("onDismissAttempt = {"))
            assertTrue(sheet.contains("stickyHeader = when {"))
            assertTrue(sheet.contains("confirmReset ->"))
            assertTrue(sheet.contains("dirty && pendingDiscard ->"))
            assertTrue(sheet.contains("DiscardChangesInline("))
            assertTrue(sheet.contains("descriptionRes = R.string.st_tr_override_discard_desc"))
            assertTrue(sheet.contains("ResetOverrideInline("))
            // Reset/discard are no longer rendered inside the scrollable body.
            val bodyMarker = sheet.indexOf(") {\n        TranslationConfigContent(")
            assertTrue(bodyMarker > 0)
            assertFalse(sheet.substring(bodyMarker).contains("ResetOverrideInline("))
            assertFalse(sheet.substring(bodyMarker).contains("DiscardChangesInline("))
        }
    }

    @Test
    fun `novel prompt discard description exists in every locale`() {
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            assertTrue("$locale missing st_np_discard_desc", xml.contains("name=\"st_np_discard_desc\""))
        }
    }

    @Test
    fun `google pa description requires a key in every locale`() {
        assertTrue(TranslationProviderOption.GooglePa.needsApiKey())
        val noKeyClaims = listOf(
            "no api key", "tidak perlu", "kein api", "aucune clé", "nessuna chiave",
            "no necesita", "não precisa", "không cần", "gerekmez", "не требуется", "لا تحتاج",
        )
        val regex = Regex("<string name=\"st_provider_google_pa_desc\">([^<]*)</string>")
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            val desc = regex.find(xml)?.groupValues?.get(1)
            assertTrue("$locale missing google_pa description", desc != null)
            val lower = desc!!.lowercase()
            noKeyClaims.forEach { claim ->
                assertFalse("$locale still claims no key: $desc", lower.contains(claim))
            }
            assertTrue("$locale google_pa description lacks API key wording: $desc", desc.contains("API"))
        }
    }

    @Test
    fun `override summary shows language names instead of raw codes`() {
        val text = source(subScreens).replace("\r\n", "\n")
        val start = text.indexOf("private fun overrideSummary(")
        val end = text.indexOf("\n}\n", start)
        assertTrue(start > 0 && end > start)
        val block = text.substring(start, end)
        assertTrue(block.contains("config.source.ifBlank { s.globalSource }"))
        assertTrue(block.contains("?.let { uiLanguageName(it) }"))
        assertTrue(block.contains("?: notSet"))
        assertEquals(2, Regex("uiLanguageName\\(").findAll(block).count())
        assertTrue(block.contains("stringResource(R.string.st_pt_pair_fmt, source, target)"))
    }

    @Test
    fun `recent pair row has one apply affordance and language picker is lazy`() {
        val text = source(subScreens)
        val pairStart = text.indexOf("private fun RecentPairRow(")
        val pairEnd = text.indexOf("private fun LanguageRow(")
        assertTrue(pairStart > 0 && pairEnd > pairStart)
        val pair = text.substring(pairStart, pairEnd)
        assertEquals(1, Regex("onClick = onApply").findAll(pair).count())
        assertFalse(pair.contains("EiButton("))
        assertFalse(pair.contains("\"\$from → \$to\""))
        assertTrue(pair.contains("stringResource(R.string.st_pt_pair_fmt, from, to)"))
        assertTrue(pair.contains("stringResource(R.string.st_pt_pair_apply_cd, pairLabel)"))
        assertTrue(pair.contains("role = Role.Button"))
        assertTrue(pair.contains("onClickLabel = applyDescription"))
        assertTrue(pair.contains("onClick = onApply"))
        assertFalse(pair.contains("semantics { contentDescription = applyDescription }"))
        assertTrue(pair.contains("heightIn(min = EiSize.Row)"))
        assertTrue(pair.contains("contentDescription = stringResource(R.string.st_delete)"))
        val pickerStart = text.indexOf("private fun LanguagePickerSheet(")
        assertTrue(pickerStart > 0 && pairStart > pickerStart)
        val sheet = text.substring(pickerStart, pairStart)
        assertTrue(sheet.contains("contentScrollable = false"))
        assertTrue(sheet.contains("LazyColumn("))
        assertTrue(sheet.contains(".weight(1f)"))
    }

    @Test
    fun `wave 3 strings exist in every locale and docs keep the scope note`() {
        val keys = listOf(
            "st_tr_provider_group_ai",
            "st_tr_provider_group_machine",
            "st_tr_provider_experimental",
            "st_tr_provider_key_missing",
            "st_tr_provider_change",
            "st_tr_scope_hint",
            "st_tr_test_translation",
            "st_tr_cache_title",
            "st_tr_cache_desc",
            "st_tr_cache_loading",
            "st_tr_cache_chapters",
            "st_tr_cache_blocks",
            "st_tr_cache_load_failed",
            "st_tr_cache_clear",
            "st_tr_cache_clear_confirm_title",
            "st_tr_cache_clear_confirm_desc",
            "st_tr_cache_clear_failed",
        )
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            keys.forEach { key ->
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
            assertFalse(
                "$locale still has removed st_tr_test_sample",
                xml.contains("name=\"st_tr_test_sample\""),
            )
        }
        assertEquals("Hello", TRANSLATION_TEST_SAMPLE)
        // Docs are local-only and not tracked; check the scope note when they are
        // present (local checkouts), skip on clean CI checkouts.
        val features = sequenceOf(
            File("docs/FEATURES.md"),
            File("app/docs/FEATURES.md"),
            File("../docs/FEATURES.md"),
        ).firstOrNull { it.isFile }?.readText()
        if (features != null) {
            assertTrue(features.contains("st_tr_scope_hint"))
            assertTrue(features.contains("provider picker"))
            assertTrue(features.contains("Translation cache"))
            assertTrue(features.contains("source probe selalu `en`"))
            assertTrue(features.contains("kartu Manga (hanya bila `MangaFeature.available`)"))
        }
    }

    @Test
    fun `reviewer round 3 strings exist in every locale`() {
        val keys = listOf(
            "st_np_delete_confirm_title",
            "st_np_delete_confirm_desc",
            "st_tr_cache_retry",
            "st_pt_pair_apply_cd",
            "st_tr_override_discard_desc",
        )
        locales.forEach { locale ->
            val xml = source("src/main/res/$locale/strings.xml")
            keys.forEach { key ->
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
        }
    }
}
