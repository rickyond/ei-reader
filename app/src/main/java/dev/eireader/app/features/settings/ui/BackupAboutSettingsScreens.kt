package dev.eireader.app.features.settings.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.eireader.app.BuildConfig
import dev.eireader.app.R
import dev.eireader.core.log.LogExporter
import dev.eireader.core.log.EiFileLogger
import dev.eireader.core.log.EiLog
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.SettingsPage
import dev.eireader.app.features.updates.data.AppRelease
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.diagnosticsHeader
import dev.eireader.uikit.LocalEiLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LOG_FILE_TIMESTAMP: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault())

// About + support: version (tap copies it), the repository, a bug report
// shortcut and the log export used for troubleshooting.
@Composable
fun AboutSettingsScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboardManager.current
    val locale = LocalEiLocale.current
    val buildInfo = remember {
        val name = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "dev"
        val hash = runCatching { BuildConfig.GIT_COMMIT }.getOrDefault("dev")
        name to hash
    }
    val version = "${buildInfo.first} · ${BuildConfig.BUILD_TYPE} · ${buildInfo.second}"
    fun open(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            // Settings can be hosted by a non-Activity context, where Android
            // rejects startActivity without this flag.
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure { e ->
            EiLog.w("settings", "event=about_link_failed host=${Uri.parse(url).host}", e)
        }
    }
    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    val scope = rememberCoroutineScope()
    var exportingLogs by remember { mutableStateOf(false) }
    val exportLogs = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            exportingLogs = true
            // A log without the environment explains symptoms, not causes; the
            // header is written first and carries no credentials.
            val header = diagnosticsHeader(
                version = buildInfo.first,
                buildType = BuildConfig.BUILD_TYPE,
                commit = buildInfo.second,
                device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                androidSdk = Build.VERSION.SDK_INT,
                locale = locale.toLanguageTag(),
                settings = AppSettings.persistedSnapshot(),
            )
            val written = try {
                withContext(Dispatchers.IO) {
                    EiFileLogger.flush()
                    runCatching {
                        val dir = EiFileLogger.currentDirectory()
                            ?: return@runCatching 0L
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("Cannot open the selected file")
                        val headerBytes = header.toByteArray(Charsets.UTF_8)
                        output.use { stream ->
                            stream.write(headerBytes)
                            headerBytes.size + LogExporter.write(dir, stream)
                        }
                    }
                }
            } finally {
                exportingLogs = false
            }
            when {
                written.isFailure -> toast(resources.getString(R.string.st_support_logs_failed))
                (written.getOrNull() ?: 0L) <= 0L ->
                    toast(resources.getString(R.string.st_support_logs_empty))
                else -> toast(resources.getString(R.string.st_support_logs_exported))
            }
        }
    }

    SettingsPage(contentPadding) {
        item(key = "about") {
            EiSectionCard(
                title = stringResource(R.string.st_about),
                description = stringResource(R.string.st_about_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Info,
                    title = stringResource(R.string.st_about_version),
                    subtitle = version,
                    // A copy still shows the navigation arrow by default, which
                    // promises a drill-in; the copy glyph names the real action.
                    trailing = {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = LocalEiExtraColors.current.muted,
                            modifier = Modifier.size(EiSize.Indicator),
                        )
                    },
                    onClick = {
                        clipboard.setText(AnnotatedString(version))
                        Toast.makeText(
                            context,
                            resources.getString(R.string.st_copied),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Code,
                    title = stringResource(R.string.st_about_repo),
                    subtitle = AppRelease.RepoUrl.removePrefix("https://"),
                    onClick = { open(AppRelease.RepoUrl) },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.BugReport,
                    title = stringResource(R.string.st_about_report),
                    subtitle = stringResource(R.string.st_about_report_desc),
                    onClick = { open(AppRelease.NewIssueUrl) },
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
                    subtitle = if (exportingLogs) {
                        stringResource(R.string.loading_exporting)
                    } else {
                        stringResource(R.string.st_support_logs_desc)
                    },
                    enabled = !exportingLogs,
                    trailing = if (exportingLogs) {
                        {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = LocalEiExtraColors.current.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        val dir = EiFileLogger.currentDirectory()
                        if (dir == null || LogExporter.files(dir).isEmpty()) {
                            toast(resources.getString(R.string.st_support_logs_empty))
                        } else {
                            exportLogs.launch(
                                "eireader-logs-" + LOG_FILE_TIMESTAMP.format(Instant.now()) + ".txt",
                            )
                        }
                    },
                )
            }
        }
    }
}
