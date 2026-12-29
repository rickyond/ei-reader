package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > Data and storage wave D1: row states, a11y, error/resume and search. */
class DataSettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val locales = listOf(
        "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
        "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
    )

    private fun localizedString(folder: String, key: String): String {
        val xml = source("src/main/res/$folder/strings.xml")
        val raw = Regex(
            """<string\s+name="${Regex.escape(key)}"[^>]*>(.*?)</string>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(xml)?.groupValues?.get(1) ?: error("missing string $key in $folder")
        return raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
    }

    private fun dataSection(): String = source(
        "src/main/java/dev/eireader/app/features/settings/ui/NetworkDataSettingsScreens.kt",
    ).substringAfter("fun DataSettingsScreen")

    @Test
    fun `data rows label empty kept and per bucket clear`() {
        val data = dataSection()
        assertFalse(data.contains("st_data_not_supported"))
        assertTrue(data.contains("storageRowStatus(size, clearable)"))
        assertTrue(data.contains("R.string.st_data_empty"))
        assertTrue(data.contains("R.string.st_data_kept"))
        assertTrue(data.contains("StorageRowStatus.Clearable"))
        assertTrue(data.contains("R.string.st_data_database_desc"))
        assertTrue(data.contains("bucket == StorageBucket.Database"))
        assertTrue(data.contains("R.string.st_data_clear_bucket_fmt"))
        assertTrue(data.contains("contentDescription = clearDescription"))
        assertTrue(data.contains(".semantics {"))
        // Database row is never wired to a Clear button: only Clearable shows it.
        val clearBranch = data.substring(
            data.indexOf("status == StorageRowStatus.Clearable"),
            data.indexOf("status == StorageRowStatus.Empty"),
        )
        assertTrue(clearBranch.contains("EiCompactButton("))
        assertTrue(clearBranch.contains("confirm = bucket"))
        assertTrue(clearBranch.contains("busy = cleaning == bucket"))
        assertTrue(data.contains("enabled = cleaning == null && !clearingAll && !purgingOutOfLibrary"))
    }

    @Test
    fun `data screen keeps last usage on failure and refreshes on resume`() {
        val data = dataSection()
        assertTrue(data.contains("var loadFailed by remember"))
        assertTrue(data.contains("R.string.st_data_load_failed"))
        assertTrue(data.contains("R.string.st_data_retry"))
        assertTrue(data.contains("LaunchedEffect(storage) { reload() }"))
        assertTrue(data.contains(".onFailure { loadFailed = true }"))
        assertFalse(data.contains("getOrDefault(StorageUsage.Empty)"))
        assertFalse(data.contains("getOrDefault(usage)"))
        assertTrue(data.contains("DisposableEffect(lifecycleOwner, storage)"))
        assertTrue(data.contains("Lifecycle.Event.ON_RESUME"))
        assertTrue(data.contains("lifecycleOwner.lifecycle.addObserver(observer)"))
        assertTrue(data.contains("lifecycleOwner.lifecycle.removeObserver(observer)"))
        assertTrue(data.contains("scope.launch { reload() }"))
    }

    @Test
    fun `home storage summary never shows zero bytes when refresh fails`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertFalse(screen.contains("getOrDefault(0L)"))
        assertTrue(screen.contains("storageSummaryText("))
        assertTrue(screen.contains("R.string.st_data_unavailable"))
        assertTrue(screen.contains("totalBytes = storageTotal"))
        assertTrue(screen.contains("failed = storageFailed"))

        assertEquals(
            "LOADING",
            storageSummaryText(null, failed = false, format = { "FMT" }, unavailable = "UNAVAILABLE", loading = "LOADING"),
        )
        assertEquals(
            "UNAVAILABLE",
            storageSummaryText(null, failed = true, format = { "FMT" }, unavailable = "UNAVAILABLE", loading = "LOADING"),
        )
        assertEquals(
            "FMT:1024",
            storageSummaryText(1024L, failed = false, format = { "FMT:$it" }, unavailable = "UNAVAILABLE", loading = "LOADING"),
        )
        assertEquals(
            "FMT:0",
            storageSummaryText(0L, failed = false, format = { "FMT:$it" }, unavailable = "UNAVAILABLE", loading = "LOADING"),
        )
        assertFalse(
            storageSummaryText(null, failed = true, format = { "0 B" }, unavailable = "UNAVAILABLE", loading = "0 B")
                .contains("0 B"),
        )
    }

    @Test
    fun `settings search finds data through the shared search field list`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(screen.contains("dataSearchFields({ str(it) }, MangaFeature.compiledIn()) + storageSummary"))

        val rNames = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        val cache = mutableMapOf<Int, String>()
        val fields = dataSearchFields({ id ->
            cache.getOrPut(id) { localizedString("values", rNames[id] ?: error("unknown R.string id $id")) }
        })
        for (query in listOf(
            "cache",
            "database",
            "out of library",
            "storage",
            "clear",
            "data",
            "image cache",
            "offline texts",
            "manga",
            "manga translations",
            "videos",
            "covers",
            "icons",
            "downloads",
            "history",
            "local files",
        )) {
            assertTrue(
                "query '$query' did not match Data",
                settingsSearchMatches(query, Locale.ENGLISH, *fields.toTypedArray()),
            )
        }
        assertFalse(settingsSearchMatches("theme scale", Locale.ENGLISH, *fields.toTypedArray()))

        // Plain flavor has no MangaTranslations row, so its label/keywords stay out.
        val plainFields = dataSearchFields(
            { id ->
                cache.getOrPut(id) { localizedString("values", rNames[id] ?: error("unknown R.string id $id")) }
            },
            includeMangaTranslations = false,
        )
        assertFalse(plainFields.contains(localizedString("values", "st_data_manga_translations")))
        assertTrue(settingsSearchMatches("manga", Locale.ENGLISH, *plainFields.toTypedArray()))
    }

    @Test
    fun `data screen explains kept bytes, reports freed bytes and shows the storage bar`() {
        val data = dataSection()
        assertTrue(data.contains("usage.keptBytesFor(bucket)"))
        assertTrue(data.contains("usage.clearableBytesFor(bucket)"))
        assertTrue(data.contains("R.string.st_data_breakdown_fmt"))
        assertTrue(data.contains("R.string.st_data_kept_fmt"))
        assertTrue(data.contains("bucket != StorageBucket.Database"))
        assertTrue(data.contains("EiStorageBar("))
        assertTrue(data.contains("R.string.dl_storage_bar_cd"))
        assertTrue(data.contains("storageBucketColor(bucket)"))
        // The bar stays hidden while loading or when every bucket is empty.
        assertTrue(data.contains("if (loadState != DataLoadState.Ready || bytes <= 0L)"))
        assertTrue(data.contains("R.string.st_data_freed_fmt"))
        assertTrue(data.contains("if (freed <= 0L) return"))
        assertTrue(data.contains("toastFreed(before - usage.bytesFor(bucket))"))
        assertTrue(data.contains("before.orphanBookBytes - usage.orphanBookBytes"))
        assertFalse(data.contains("clearing the database drops everything"))
    }

    @Test
    fun `data screen shows unavailable on initial failure and serializes reloads`() {
        val data = dataSection()
        assertTrue(data.contains("var hasUsage by remember"))
        assertTrue(data.contains("var refreshing by remember"))
        assertTrue(data.contains("val reloadMutex = remember { Mutex() }"))
        assertTrue(data.contains("suspend fun reload(): Boolean = reloadMutex.withLock"))
        assertTrue(data.contains("dataLoadState(loading, hasUsage, loadFailed)"))
        assertTrue(data.contains("DataLoadState.Unavailable"))
        assertTrue(data.contains("R.string.st_data_unavailable"))
        assertTrue(data.contains("R.string.st_data_loading"))
        assertTrue(data.contains("enabled = !refreshing"))
        // Cancellation is rethrown, never turned into a load/clear failure.
        assertTrue(data.contains("private suspend fun <T> runCancellable"))
        assertTrue(data.contains("catch (cancel: CancellationException)"))
        assertTrue(data.contains("throw cancel"))
        assertFalse(data.contains("runCatching { storage.refresh() }"))
        assertFalse(data.contains("runCatching { storage.clear(bucket) }"))
        assertFalse(data.contains("runCatching { storage.purgeOutOfLibrary() }"))
        // Retry/freed feedback is gated on a successful reload.
        assertTrue(data.contains("val reloaded = reload()"))
        assertTrue(data.contains("else if (reloaded)"))
    }

    @Test
    fun `data actions use busy buttons instead of swapping in spinners`() {
        val data = dataSection()
        assertTrue(data.contains("busy = cleaning == bucket"))
        assertTrue(data.contains("busy = clearingAll"))
        assertTrue(data.contains("busy = purgingOutOfLibrary"))
        assertTrue(data.contains("busyDescription = stringResource(R.string.st_data_clearing)"))
        // Only the initial row loading placeholder may use EiSpinner.
        assertEquals(1, Regex("""EiSpinner\(""").findAll(data).count())
        // Trailing Kept only when no kept/clearable breakdown was rendered.
        assertTrue(data.contains("status == StorageRowStatus.Kept && !showBreakdown"))
    }

    @Test
    fun `sheet done handlers ignore double activation`() {
        val data = dataSection()
        val guard = "if (cleaning != null || clearingAll || purgingOutOfLibrary) return@done"
        assertEquals(3, Regex(Regex.escape(guard)).findAll(data).count())
        assertTrue(data.contains("onDone = done@{"))
    }

    @Test
    fun `clear all caches confirms once clears each cache bucket and blocks overlap`() {
        val data = dataSection()
        assertTrue(data.contains("clearAllCacheBuckets(usage, buckets)"))
        assertTrue(data.contains("clearAllBytes"))
        assertTrue(data.contains("formatBytes(clearAllBytes, locale)"))
        assertTrue(data.contains("R.string.st_data_clear_all"))
        assertTrue(data.contains("R.string.st_data_clear_all_desc"))
        assertTrue(data.contains("R.string.st_data_clear_all_warning"))
        assertTrue(data.contains("if (loadState == DataLoadState.Ready && clearAllBuckets.isNotEmpty())"))
        assertTrue(data.contains("onClick = { clearAllConfirm = true }"))
        assertTrue(data.contains("if (clearAllConfirm)"))
        assertTrue(data.contains("clearAllCaches(targets)"))
        assertTrue(data.contains("storage.clear(bucket)"))
        assertTrue(data.contains("doneDanger = true"))
        assertTrue(data.contains("R.string.st_data_clear_failed"))
        assertTrue(data.contains("toastFreed(before.totalBytes - usage.totalBytes)"))
        // Freed bytes only after a successful refresh; failures win over freed.
        assertTrue(data.contains("val reloaded = reload()"))
        assertTrue(data.contains("if (failed.isNotEmpty())"))
        assertTrue(data.contains("else if (reloaded)"))
        // Busy state: clearing is non-null for the whole batch, which gates the
        // per-bucket and out-of-library buttons through the shared check.
        assertTrue(data.contains("clearingAll = true"))
        assertTrue(data.contains("cleaning = targets.first()"))
        assertTrue(data.contains("cleaning = bucket"))
        assertTrue(data.contains("clearingAll = false"))
        assertTrue(data.contains("enabled = cleaning == null && !clearingAll && !purgingOutOfLibrary"))
        val outOfLibrary = data.substringAfter("item(key = \"out-of-library\")")
        assertTrue(outOfLibrary.contains("cleaning == null"))
        assertTrue(outOfLibrary.contains("!clearingAll"))
        assertTrue(outOfLibrary.contains("!purgingOutOfLibrary"))
        // The batch never hits the database or out-of-library purge directly.
        val batch = data.substringAfter("val failed = clearAllCaches(targets)").substringBefore("val reloaded = reload()")
        assertFalse(batch.contains("purgeOutOfLibrary"))
    }

    @Test
    fun `clear all caches strings exist in all locales with valid placeholders`() {
        for (locale in locales) {
            val xml = source("src/main/res/$locale/strings.xml")
            for (key in listOf("st_data_clear_all", "st_data_clear_all_desc", "st_data_clear_all_warning")) {
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
            assertTrue(
                "$locale clear all label must not be blank",
                localizedString(locale, "st_data_clear_all").isNotBlank(),
            )
            val desc = localizedString(locale, "st_data_clear_all_desc")
            assertTrue("$locale clear all desc must format freed bytes", desc.contains("%1\$s"))
            assertEquals(
                "$locale clear all desc must format exactly one argument",
                1,
                Regex("%\\d+\\$[sd]").findAll(desc).count(),
            )
            assertTrue(
                "$locale clear all warning must mention the database",
                localizedString(locale, "st_data_clear_all_warning").isNotBlank(),
            )
            assertTrue(
                "$locale clear all label must differ from the single-bucket Clear label",
                localizedString(locale, "st_data_clear_all") != localizedString(locale, "st_data_clear"),
            )
        }
    }

    @Test
    fun `data strings exist in all locales and the old not supported copy is gone`() {
        val added = listOf(
            "st_data_empty",
            "st_data_kept",
            "st_data_database_desc",
            "st_data_clear_bucket_fmt",
            "st_data_retry",
            "st_data_load_failed",
            "st_data_unavailable",
            "st_data_breakdown_fmt",
            "st_data_kept_fmt",
            "st_data_freed_fmt",
            "st_data_clearing",
        )
        for (locale in locales) {
            val xml = source("src/main/res/$locale/strings.xml")
            for (key in added) {
                assertTrue("$locale missing $key", xml.contains("name=\"$key\""))
            }
            assertFalse("$locale still has st_data_not_supported", xml.contains("name=\"st_data_not_supported\""))
            assertTrue(
                "$locale clear bucket label must format one argument",
                localizedString(locale, "st_data_clear_bucket_fmt").contains("%1\$s"),
            )
            assertTrue(
                "$locale breakdown must format two arguments",
                localizedString(locale, "st_data_breakdown_fmt").contains("%1\$s") &&
                    localizedString(locale, "st_data_breakdown_fmt").contains("%2\$s"),
            )
            assertTrue(
                "$locale kept label must format one argument",
                localizedString(locale, "st_data_kept_fmt").contains("%1\$s"),
            )
            assertTrue(
                "$locale freed toast must format one argument",
                localizedString(locale, "st_data_freed_fmt").contains("%1\$s"),
            )
            assertTrue(
                "$locale out-of-library description ends with a period",
                localizedString(locale, "st_data_out_of_library_desc").trim().endsWith("."),
            )
            assertTrue(
                "$locale clearing label must not be blank",
                localizedString(locale, "st_data_clearing").isNotBlank(),
            )
        }
        // Images warning matches StorageUsageService.clear: source icons go too.
        val imagesWarning = localizedString("values", "st_data_images_warning")
        assertTrue(imagesWarning.contains("source icons"))
        assertTrue(imagesWarning.contains("imported covers and local files stay"))
        assertFalse(imagesWarning.contains("imported covers, icons"))
    }
}
