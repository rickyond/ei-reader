package dev.eireader.app.features.settings.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.BuildConfig
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.core.log.EiLog
import dev.eireader.app.features.updates.data.AppReleaseFetch
import dev.eireader.app.features.updates.data.AppUpdateChecker
import dev.eireader.app.features.updates.data.AppUpdateResult
import dev.eireader.app.features.updates.data.AppUpdateScheduler
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.LocalEiExtraColors

/** Release check transport shared by Help > Updates and About. */
internal fun appReleaseFetch(context: Context): AppReleaseFetch {
    val app = context.applicationContext as EiApp
    return AppReleaseFetch { url, headers, timeoutMs ->
        app.pluginGraph.fetchRemote(url, headers, timeoutMs, followRedirects = true)
    }
}

/**
 * One-layer check-for-updates sheet shared by Settings > Help > Updates and
 * About. Records the last check, offers remind-later/skip on a new release and
 * retries on failure; transport text is never rendered.
 */
@Composable
internal fun AppUpdateSheet(
    fetch: AppReleaseFetch,
    onClose: () -> Unit,
    onChecked: (Long) -> Unit = {},
) {
    val s = AppSettings
    var attempt by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<AppUpdateResult?>(null) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val linkFailed = stringResource(R.string.st_about_link_failed)
    LaunchedEffect(attempt) {
        checking = true
        // Clear the previous result so retry cannot show stale actions or be
        // tapped twice while the new check is in flight.
        result = null
        val checked = AppUpdateChecker(fetch).check(BuildConfig.VERSION_NAME)
        val now = System.currentTimeMillis()
        s.appUpdateLastCheckedAt = now
        onChecked(now)
        result = checked
        checking = false
    }
    AppBottomSheet(
        title = stringResource(R.string.st_updates_check_now),
        description = stringResource(R.string.st_updates_check_desc),
        onClose = onClose,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val message = if (checking) {
                stringResource(R.string.st_updates_checking)
            } else {
                when (val current = result) {
                    is AppUpdateResult.Available -> stringResource(
                        R.string.st_updates_available_fmt,
                        current.version,
                        BuildConfig.VERSION_NAME,
                    )
                    is AppUpdateResult.UpToDate -> stringResource(
                        R.string.st_updates_latest_fmt,
                        BuildConfig.VERSION_NAME,
                    )
                    AppUpdateResult.NoReleases -> stringResource(R.string.st_updates_no_releases)
                    // The raw transport message carries the full API URL:
                    // never render it. The detail goes to EiLog instead.
                    is AppUpdateResult.Error -> stringResource(
                        updateResultMessageRes(current),
                    )
                    null -> stringResource(R.string.st_updates_checking)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Real indeterminate spinner next to the status text; the
                // check is a network round-trip, not instant.
                if (checking) {
                    EiSpinner(
                        strokeWidth = 2.dp,
                        color = LocalEiExtraColors.current.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (checking) {
                        LocalEiExtraColors.current.muted
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            when (val current = result) {
                is AppUpdateResult.Available -> if (!current.body.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.st_updates_release_notes),
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalEiExtraColors.current.muted,
                        modifier = Modifier.padding(top = EiSpace.S),
                    )
                    Text(
                        text = current.body.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                else -> Unit
            }
            if (!checking) {
                when (val current = result) {
                    is AppUpdateResult.Available -> {
                        EiButton(
                            onClick = {
                                val safe = current.url.startsWith("https://")
                                val opened = safe && runCatching {
                                    uriHandler.openUri(current.url)
                                }.isSuccess
                                if (!opened) {
                                    EiLog.w(
                                        "settings",
                                        "event=update_open_release_failed https=$safe",
                                    )
                                    Toast.makeText(context, linkFailed, Toast.LENGTH_SHORT).show()
                                }
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_open_release))
                        }
                        EiButton(
                            onClick = {
                                s.appUpdateRemindAt =
                                    System.currentTimeMillis() + AppUpdateScheduler.RemindLaterMs
                                onClose()
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_remind_later))
                        }
                        EiButton(
                            onClick = {
                                s.appUpdateSkippedVersion = current.version
                                onClose()
                            },
                            style = EiButtonStyle.Text,
                        ) {
                            Text(stringResource(R.string.st_updates_skip_version))
                        }
                    }
                    is AppUpdateResult.Error -> EiButton(
                        onClick = { attempt++ },
                        style = EiButtonStyle.Text,
                    ) {
                        Text(stringResource(R.string.st_updates_retry))
                    }
                    else -> Unit
                }
            }
        }
    }
}
