package dev.eireader.app.features.settings.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.eireader.app.BuildConfig
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.diagnosticsHeader
import dev.eireader.app.features.updates.data.AppRelease
import dev.eireader.core.log.EiFileLogger
import dev.eireader.core.log.EiLog
import dev.eireader.core.log.LogExporter
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.SettingsPage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun openExternal(context: android.content.Context, url: String, onFailure: () -> Unit) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        // Settings can be hosted by a non-Activity context, where Android
        // rejects startActivity without this flag.
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure { e ->
        EiLog.w("settings", "event=about_link_failed host=${Uri.parse(url).host}", e)
        onFailure()
    }
}

// About: brand hero with version (tap copies it, long-press copies the commit),
// update check, release notes, support diagnostics/log sharing and legal link.
@Composable
fun AboutSettingsScreen(
    contentPadding: PaddingValues,
    onOpenLicense: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboardManager.current
    val locale = LocalEiLocale.current
    val versionName = BuildConfig.VERSION_NAME
    val buildType = BuildConfig.BUILD_TYPE
    val commit = BuildConfig.GIT_COMMIT
    val versionLabel = AboutUiModel.versionLabel(versionName, buildType, commit)
    val scope = rememberCoroutineScope()
    var checkOpen by remember { mutableStateOf(false) }
    var exportingLogs by remember { mutableStateOf(false) }
    var logSummary by remember { mutableStateOf<SupportLogSummary?>(null) }
    val appUpdateFetch = remember(context) { appReleaseFetch(context) }
    val copyIcon: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            tint = LocalEiExtraColors.current.muted,
            modifier = Modifier.size(EiSize.Indicator),
        )
    }
    val linkFailed = {
        Toast.makeText(
            context,
            resources.getString(R.string.st_about_link_failed),
            Toast.LENGTH_SHORT,
        ).show()
    }
    fun open(url: String) = openExternal(context, url, linkFailed)
    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    fun diagnostics(): String = diagnosticsHeader(
        version = versionName,
        buildType = buildType,
        commit = commit,
        device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        androidSdk = Build.VERSION.SDK_INT,
        locale = locale.toLanguageTag(),
        settings = AppSettings.persistedSnapshot(),
    )
    fun copy(text: String) {
        clipboard.setText(AnnotatedString(text))
        toast(resources.getString(R.string.st_copied))
    }

    // The log directory is scanned off the main thread; the row shows the
    // loading placeholder until the summary arrives.
    LaunchedEffect(Unit) {
        logSummary = withContext(Dispatchers.IO) {
            AboutUiModel.supportLogSummary(EiFileLogger.currentDirectory())
        }
    }

    fun shareLogs() {
        if (exportingLogs) return
        val current = logSummary
        if (current != null && !current.hasLogs) {
            toast(resources.getString(R.string.st_support_logs_empty))
            return
        }
        // Set before launching so a second tap in the same frame is ignored;
        // the finally below resets it even when diagnostics() or the export fails.
        exportingLogs = true
        scope.launch {
            try {
                // A log without the environment explains symptoms, not causes;
                // the header is written first and carries no credentials.
                val written = withContext(Dispatchers.IO) {
                    EiFileLogger.flush()
                    runCatching {
                        val header = diagnostics()
                        val dir = EiFileLogger.currentDirectory() ?: return@runCatching null
                        val outDir = File(context.cacheDir, "logs").apply { mkdirs() }
                        val file = File(
                            outDir,
                            AboutUiModel.logExportFileName(
                                System.currentTimeMillis(),
                                UUID.randomUUID().toString().take(8),
                            ),
                        )
                        val headerBytes = header.toByteArray(Charsets.UTF_8)
                        val bytes = file.outputStream().use { stream ->
                            stream.write(headerBytes)
                            headerBytes.size + LogExporter.write(dir, stream)
                        }
                        if (bytes <= 0L) {
                            file.delete()
                            null
                        } else {
                            AboutUiModel.pruneExportedLogs(outDir)
                            file
                        }
                    }
                }
                val file = written.getOrNull()
                when {
                    written.isFailure -> toast(resources.getString(R.string.st_support_logs_failed))
                    file == null -> toast(resources.getString(R.string.st_support_logs_empty))
                    else -> {
                        // FileProvider and ClipData resolve through the provider
                        // and package manager; keep them off the main thread and
                        // only post the share sheet from main.
                        val prepared = withContext(Dispatchers.IO) {
                            runCatching {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = ClipData.newUri(context.contentResolver, "logs", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                Intent.createChooser(
                                    send,
                                    resources.getString(R.string.st_support_logs),
                                )
                            }
                        }
                        prepared.onFailure { e ->
                            EiLog.w(
                                "settings",
                                "event=about_logs_share_failed class=${e::class.simpleName}",
                            )
                            toast(resources.getString(R.string.st_support_logs_failed))
                        }.getOrNull()?.let { chooser ->
                            runCatching {
                                if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(chooser)
                            }.onFailure { e ->
                                EiLog.w(
                                    "settings",
                                    "event=about_logs_share_failed class=${e::class.simpleName}",
                                )
                                toast(resources.getString(R.string.st_support_logs_failed))
                            }
                        }
                    }
                }
            } finally {
                exportingLogs = false
            }
        }
    }

    val logsSubtitle = when {
        exportingLogs -> stringResource(R.string.loading_exporting)
        else -> {
            val summary = logSummary
            when {
                summary == null -> stringResource(R.string.loading_value)
                !summary.hasLogs -> stringResource(R.string.st_support_logs_empty)
                else -> pluralStringResource(
                    R.plurals.st_support_logs_summary_fmt,
                    summary.files,
                    summary.files,
                    formatBytes(summary.bytes, locale),
                )
            }
        }
    }

    SettingsPage(contentPadding) {
        item(key = "hero") {
            EiSectionCard(
                title = stringResource(R.string.st_about_desc),
                trailing = {
                    Image(
                        painter = painterResource(R.drawable.ic_ei_logo),
                        contentDescription = null,
                        modifier = Modifier.size(EiSize.Touch),
                    )
                },
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Info,
                    title = stringResource(R.string.st_about_version),
                    subtitle = versionLabel,
                    // A copy still shows the navigation arrow by default, which
                    // promises a drill-in; the copy glyph names the real action.
                    trailing = copyIcon,
                    onClick = { copy(versionLabel) },
                    onClickLabel = stringResource(R.string.st_about_copy_version),
                    onLongClick = { copy(commit) },
                    onLongClickLabel = stringResource(R.string.st_about_copy_commit),
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.SystemUpdate,
                    title = stringResource(R.string.st_updates_check_now),
                    subtitle = stringResource(R.string.st_updates_check_desc),
                    onClick = { checkOpen = true },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.NewReleases,
                    title = stringResource(R.string.st_about_releases),
                    subtitle = stringResource(R.string.st_about_releases_desc),
                    onClick = { open(AppRelease.ReleasesUrl) },
                )
            }
        }
        item(key = "support") {
            EiSectionCard(
                title = stringResource(R.string.st_support),
                description = stringResource(R.string.st_support_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Description,
                    title = stringResource(R.string.st_support_logs),
                    subtitle = logsSubtitle,
                    enabled = !exportingLogs,
                    trailing = if (exportingLogs) {
                        {
                            EiSpinner(
                                strokeWidth = 2.dp,
                                color = LocalEiExtraColors.current.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                tint = LocalEiExtraColors.current.muted,
                                modifier = Modifier.size(EiSize.Indicator),
                            )
                        }
                    },
                    onClick = { shareLogs() },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.ContentCopy,
                    title = stringResource(R.string.st_about_copy_diagnostics),
                    subtitle = stringResource(R.string.st_about_copy_diagnostics_desc),
                    trailing = copyIcon,
                    onClick = { copy(diagnostics()) },
                    onClickLabel = stringResource(R.string.st_about_copy_diagnostics),
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.BugReport,
                    title = stringResource(R.string.st_about_report),
                    subtitle = stringResource(R.string.st_about_report_desc),
                    onClick = {
                        val title = resources.getString(
                            R.string.st_about_issue_title_fmt,
                            versionLabel,
                        )
                        val body = resources.getString(
                            R.string.st_about_issue_body_fmt,
                            diagnostics(),
                        )
                        open(AboutUiModel.issueUrl(AppRelease.NewIssueUrl, title, body))
                    },
                )
            }
        }
        item(key = "links") {
            EiSectionCard(
                title = stringResource(R.string.st_about),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Code,
                    title = stringResource(R.string.st_about_repo),
                    subtitle = AppRelease.RepoUrl.removePrefix("https://"),
                    onClick = { open(AppRelease.RepoUrl) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Policy,
                    title = stringResource(R.string.st_about_license),
                    subtitle = stringResource(R.string.st_about_license_desc),
                    onClick = onOpenLicense,
                )
            }
        }
    }

    if (checkOpen) {
        AppUpdateSheet(
            fetch = appUpdateFetch,
            onClose = { checkOpen = false },
        )
    }
}

// Legal/attribution sub-page: upstream credit plus the bundled GPL-3.0 text.
@Composable
fun AboutLicenseScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var licenseText by remember { mutableStateOf<String?>(null) }
    var licenseFailed by remember { mutableStateOf(false) }
    val linkFailed = {
        Toast.makeText(
            context,
            resources.getString(R.string.st_about_link_failed),
            Toast.LENGTH_SHORT,
        ).show()
    }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.resources.openRawResource(R.raw.eireader_license)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }.getOrNull()
        }
        if (loaded.isNullOrBlank()) {
            licenseFailed = true
        } else {
            licenseText = loaded
        }
    }
    SettingsPage(contentPadding) {
        item(key = "upstream") {
            EiSectionCard(
                title = stringResource(R.string.st_about_license_heading),
                description = stringResource(R.string.st_about_attribution),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Code,
                    title = stringResource(R.string.st_about_upstream),
                    subtitle = stringResource(R.string.st_about_upstream_desc),
                    onClick = {
                        openExternal(context, AppRelease.UpstreamUrl, linkFailed)
                    },
                )
            }
        }
        item(key = "license") {
            EiSectionCard(
                title = stringResource(R.string.st_about_license),
                contentPadding = PaddingValues(horizontal = EiSpace.L, vertical = EiSpace.M),
            ) {
                val text = licenseText
                Text(
                    text = when {
                        text != null -> text
                        licenseFailed -> stringResource(R.string.st_about_license_failed)
                        else -> stringResource(R.string.loading_value)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (text != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        LocalEiExtraColors.current.muted
                    },
                )
            }
        }
    }
}
