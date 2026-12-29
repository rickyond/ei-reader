package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import dev.eireader.app.features.updates.data.AppRelease
import dev.eireader.core.log.EiFileLogger
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > About and License contract: search, version, logs, issue URL, legal asset. */
class AboutSettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private val aboutScreen: String
        get() = source("src/main/java/dev/eireader/app/features/settings/ui/BackupAboutSettingsScreens.kt")
            .substringAfter("fun AboutSettingsScreen(")
            .substringBefore("fun AboutLicenseScreen(")

    private val licenseScreen: String
        get() = source("src/main/java/dev/eireader/app/features/settings/ui/BackupAboutSettingsScreens.kt")
            .substringAfter("fun AboutLicenseScreen(")

    private val locales = listOf(
        "values", "values-ar", "values-de", "values-es", "values-fr", "values-in",
        "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
    )

    private fun xml(folder: String): String = source("src/main/res/$folder/strings.xml")

    @Test
    fun `version label stays clean on release and names the build on debug`() {
        assertEquals("1.2.3", AboutUiModel.versionLabel("1.2.3", "release", "abc1234"))
        assertEquals(
            "1.2.16-debug · 55b7386a",
            AboutUiModel.versionLabel("1.2.16-debug", "debug", "55b7386a"),
        )
        assertEquals(
            "1.2.16-DEBUG · abc1234",
            AboutUiModel.versionLabel("1.2.16-DEBUG", "debug", "abc1234"),
        )
        assertEquals(
            "1.2.3-manga · debug · abc1234",
            AboutUiModel.versionLabel("1.2.3-manga", "debug", "abc1234"),
        )
        assertEquals(
            "1.2.3 · debug · abc1234",
            AboutUiModel.versionLabel("1.2.3", "debug", "abc1234"),
        )
        val screen = aboutScreen
        assertTrue(screen.contains("BuildConfig.VERSION_NAME"))
        assertTrue(screen.contains("AboutUiModel.versionLabel(versionName, buildType, commit)"))
        assertTrue(screen.contains("onLongClick = { copy(commit) }"))
        assertTrue(screen.contains("R.string.st_about_copy_commit"))
        assertTrue(screen.contains("onClickLabel = stringResource(R.string.st_about_copy_version)"))
        assertTrue(screen.contains("onClickLabel = stringResource(R.string.st_about_copy_diagnostics)"))
        assertTrue(screen.contains("onClick = { copy(versionLabel) }"))
        assertTrue(screen.contains("Icons.Filled.ContentCopy"))
        // The version appears once (row subtitle), not duplicated in the hero.
        assertFalse(screen.contains("description = versionLabel"))
        assertEquals(1, Regex("""subtitle = versionLabel""").findAll(screen).count())
        val rows = source("ui-kit/src/main/java/dev/eireader/uikit/EiRows.kt")
        assertTrue(rows.contains("onClickLabel: String? = null"))
        assertTrue(rows.contains("onClickLabel = onClickLabel,"))
    }

    @Test
    fun `export file name is unique per ms and keeps only the newest copies`() {
        val first = AboutUiModel.logExportFileName(1_700_000_000_000L, "aaaa")
        val second = AboutUiModel.logExportFileName(1_700_000_000_000L, "bbbb")
        assertTrue(first.startsWith("eireader-logs-"))
        assertTrue(first.endsWith("-aaaa.txt"))
        assertTrue(second.endsWith("-bbbb.txt"))
        assertFalse(first == second)

        val dir = Files.createTempDirectory("about-log-cache").toFile()
        try {
            val names = listOf(
                "eireader-logs-20260101-000001-000-a.txt",
                "eireader-logs-20260101-000002-000-b.txt",
                "eireader-logs-20260101-000003-000-c.txt",
                "eireader-logs-20260101-000004-000-d.txt",
                "eireader-logs-20260101-000005-000-e.txt",
            )
            names.forEach { File(dir, it).writeText("x") }
            File(dir, "keep-me.log").writeText("x")
            AboutUiModel.pruneExportedLogs(dir)
            val left = dir.list()!!.toSet()
            assertEquals(
                setOf(names[2], names[3], names[4], "keep-me.log"),
                left,
            )
        } finally {
            dir.deleteRecursively()
        }
        val screen = aboutScreen
        assertTrue(Regex("""exportingLogs = true\s+scope\.launch""").containsMatchIn(screen))
        assertTrue(Regex("""finally \{\s+exportingLogs = false""").containsMatchIn(screen))
        assertTrue(screen.contains("AboutUiModel.pruneExportedLogs(outDir)"))
        assertTrue(screen.contains("AboutUiModel.logExportFileName("))
        assertTrue(screen.contains("UUID.randomUUID()"))
    }

    @Test
    fun `issue url is prefilled and encoded without raw newlines`() {
        val body = "Describe the issue:\n\nDiagnostics:\nversion=1.2.3 & api=none"
        val url = AboutUiModel.issueUrl(
            AppRelease.NewIssueUrl,
            "EI Reader issue report (1.2.3)",
            body,
        )
        assertTrue(url.startsWith("${AppRelease.NewIssueUrl}?title="))
        assertTrue(url.contains("EI%20Reader%20issue%20report%20%281.2.3%29"))
        assertTrue(url.contains("version%3D1.2.3%20%26%20api%3Dnone"))
        assertFalse(url.contains("\n"))
        assertFalse(url.contains(" "))
        val screen = aboutScreen
        assertTrue(screen.contains("AboutUiModel.issueUrl(AppRelease.NewIssueUrl, title, body)"))
        assertTrue(screen.contains("R.string.st_about_issue_title_fmt"))
        assertTrue(screen.contains("R.string.st_about_issue_body_fmt"))
        assertTrue(screen.contains("diagnosticsHeader("))
    }

    @Test
    fun `log summary counts the real exporter files`() {
        val dir = Files.createTempDirectory("about-log-summary").toFile()
        try {
            assertEquals(SupportLogSummary(0, 0L), AboutUiModel.supportLogSummary(null))
            assertEquals(SupportLogSummary(0, 0L), AboutUiModel.supportLogSummary(dir))
            val archive = File(dir, "eireader-${LocalDate.now().minusDays(1)}.log")
            archive.writeText("old\n")
            val active = File(dir, EiFileLogger.LOG_NAME)
            active.writeText("active\n")
            val summary = AboutUiModel.supportLogSummary(dir)
            assertEquals(2, summary.files)
            assertEquals(archive.length() + active.length(), summary.bytes)
            assertTrue(summary.hasLogs)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `logs are summarized on IO and shared through FileProvider`() {
        val screen = aboutScreen
        assertTrue(screen.contains("LaunchedEffect(Unit)"))
        assertTrue(screen.contains("withContext(Dispatchers.IO)"))
        assertTrue(screen.contains("AboutUiModel.supportLogSummary(EiFileLogger.currentDirectory())"))
        assertTrue(screen.contains("R.plurals.st_support_logs_summary_fmt"))
        assertTrue(screen.contains("pluralStringResource("))
        assertTrue(screen.contains("formatBytes(summary.bytes, locale)"))
        assertTrue(screen.contains("File(context.cacheDir, \"logs\")"))
        assertTrue(screen.contains("FileProvider.getUriForFile("))
        assertTrue(screen.contains("Intent.ACTION_SEND"))
        assertTrue(screen.contains("Intent.EXTRA_STREAM"))
        assertTrue(screen.contains("ClipData.newUri("))
        assertTrue(screen.contains("Intent.FLAG_GRANT_READ_URI_PERMISSION"))
        assertTrue(
            "FileProvider URI and ClipData must be built in an IO block",
            Regex("""withContext\(Dispatchers\.IO\)\s*\{[^}]*FileProvider\.getUriForFile""", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(screen),
        )
        assertTrue(
            "ClipData must be built in an IO block",
            Regex("""withContext\(Dispatchers\.IO\)\s*\{.*?ClipData\.newUri""", RegexOption.DOT_MATCHES_ALL)
                .containsMatchIn(screen),
        )
        assertFalse(screen.contains("ActivityResultContracts.CreateDocument"))
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertTrue(manifest.contains("android:authorities=\"\${applicationId}.fileprovider\""))
        assertTrue(manifest.contains("android:exported=\"false\""))
        assertTrue(manifest.contains("@xml/file_paths"))
        val paths = source("src/main/res/xml/file_paths.xml")
        assertTrue(paths.contains("<cache-path name=\"support_logs\" path=\"logs/\" />"))
    }

    @Test
    fun `copy diagnostics and report issue stay in the support card`() {
        val screen = aboutScreen
        assertTrue(screen.contains("R.string.st_about_copy_diagnostics"))
        assertTrue(screen.contains("onClick = { copy(diagnostics()) }"))
        assertTrue(screen.contains("settings = AppSettings.persistedSnapshot()"))
        assertTrue(screen.contains("R.string.st_about_report"))
        assertTrue(screen.contains("R.string.st_about_link_failed"))
        assertTrue(source("src/main/java/dev/eireader/app/features/settings/ui/BackupAboutSettingsScreens.kt").contains("event=about_link_failed"))
        assertTrue(screen.contains("event=about_logs_share_failed"))
    }

    @Test
    fun `hero shows logo releases and reuses the shared update sheet`() {
        val screen = aboutScreen
        assertTrue(screen.contains("R.drawable.ic_ei_logo"))
        assertTrue(screen.contains("painterResource(R.drawable.ic_ei_logo)"))
        assertTrue(screen.contains("R.string.st_about_releases"))
        assertTrue(screen.contains("AppRelease.ReleasesUrl"))
        assertTrue(screen.contains("R.string.st_updates_check_now"))
        assertTrue(screen.contains("AppUpdateSheet("))
        assertTrue(screen.contains("appReleaseFetch(context)"))
        val sheet = source("src/main/java/dev/eireader/app/features/settings/ui/AppUpdateSheet.kt")
        assertTrue(sheet.contains("updateResultMessageRes(current)"))
        assertTrue(sheet.contains("R.string.st_updates_release_notes"))
        assertTrue(sheet.contains("R.string.st_updates_retry"))
        assertTrue(sheet.contains("result = null"))
        assertTrue(sheet.contains("if (!checking) {"))
        assertTrue(sheet.contains("runCatching {"))
        assertTrue(sheet.contains("current.url.startsWith(\"https://\")"))
        assertTrue(sheet.contains("R.string.st_about_link_failed"))
        assertTrue(sheet.contains("Toast.LENGTH_SHORT"))
    }

    @Test
    fun `license sub-page opens from about and renders the bundled GPL text`() {
        val common = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsCommon.kt")
        assertTrue(common.contains("const val AboutLicense = \"settings/section/about/license\""))
        assertTrue(common.contains("AboutLicense -> \"about_license\""))
        assertTrue(common.contains("\"about_license\" -> R.string.st_about_license to R.string.st_about_license_desc"))
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("onOpenLicense = { navController.navigate(SettingsRoutes.AboutLicense) }"))
        assertTrue(shell.contains("composable(SettingsRoutes.AboutLicense)"))
        assertTrue(shell.contains("AboutLicenseScreen(contentPadding = padding)"))
        val screen = aboutScreen
        assertTrue(screen.contains("R.string.st_about_license"))
        assertTrue(screen.contains("onClick = onOpenLicense"))
        val legal = licenseScreen
        assertTrue(legal.contains("R.raw.eireader_license"))
        assertTrue(legal.contains("withContext(Dispatchers.IO)"))
        assertTrue(legal.contains("R.string.st_about_license_heading"))
        assertTrue(legal.contains("R.string.st_about_attribution"))
        assertTrue(legal.contains("R.string.st_about_upstream"))
        assertTrue(legal.contains("AppRelease.UpstreamUrl"))
        assertEquals(
            "https://github.com/HnDK0/MiruTime",
            AppRelease.UpstreamUrl,
        )
        val license = source("src/main/res/raw/eireader_license.txt")
        assertTrue(license.contains("GNU GENERAL PUBLIC LICENSE"))
        assertTrue(license.contains("Version 3, 29 June 2007"))
        assertTrue(license.lines().size > 600)
    }

    @Test
    fun `about search fields cover every about key and find support queries`() {
        val ids = aboutSearchFields { it.toString() }.toSet()
        val keys = Regex("""<string\s+name="(st_about[^"]*)""")
            .findAll(xml("values"))
            .map { it.groupValues[1] }
            .toSet()
        assertTrue(keys.isNotEmpty())
        for (name in keys) {
            val id = R.string::class.java.getField(name).getInt(null)
            assertTrue("aboutSearchFields missing $name", id.toString() in ids)
        }
        val values = stringsMap()
        val fields = aboutSearchFields { id -> values[id] ?: "" }
        for (query in listOf("license", "diagnostics", "releases", "export logs", "mirutime", "bug report", "gpl")) {
            assertTrue(
                "query '$query' must match About",
                settingsSearchMatches(query, Locale.US, *fields.toTypedArray()),
            )
        }
        assertFalse(settingsSearchMatches("zebra quasar", Locale.US, *fields.toTypedArray()))
        val settings = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(settings.contains("aboutSearchFields { str(it) } + versionName"))
    }

    @Test
    fun `about copy and keywords exist in all locales`() {
        val keys = listOf(
            "st_about_releases",
            "st_about_releases_desc",
            "st_about_license",
            "st_about_license_desc",
            "st_about_license_heading",
            "st_about_license_failed",
            "st_about_upstream",
            "st_about_upstream_desc",
            "st_about_attribution",
            "st_about_copy_diagnostics",
            "st_about_copy_diagnostics_desc",
            "st_about_link_failed",
            "st_about_copy_commit",
            "st_about_copy_version",
            "st_about_issue_title_fmt",
            "st_about_issue_body_fmt",
        )
        for (folder in locales) {
            val xml = xml(folder)
            for (key in keys) {
                assertTrue(
                    "$folder missing $key",
                    Regex("""<string\s+name="${Regex.escape(key)}"""").containsMatchIn(xml),
                )
            }
            assertTrue(
                "$folder missing plurals st_support_logs_summary_fmt",
                Regex("""<plurals\s+name="st_support_logs_summary_fmt"""").containsMatchIn(xml),
            )
            if (folder != "values") {
                assertFalse(
                    "$folder should not carry st_about_search_keywords",
                    xml.contains("name=\"st_about_search_keywords\""),
                )
            }
        }
        assertTrue(xml("values").contains("name=\"st_about_search_keywords\" translatable=\"false\""))
    }

    private fun stringsMap(): Map<Int, String> = buildMap {
        Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml("values"))
            .forEach { match ->
                val id = runCatching {
                    R.string::class.java.getField(match.groupValues[1]).getInt(null)
                }.getOrNull() ?: return@forEach
                put(id, match.groupValues[2])
            }
    }
}
