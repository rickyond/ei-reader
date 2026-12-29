package dev.eireader.app.features.settings.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiStorageBar
import dev.eireader.uikit.EiStorageSlice
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsInfoRow
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsTextField
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.BatteryOptimization
import dev.eireader.app.features.settings.data.BatteryOptimizationState
import dev.eireader.app.features.settings.data.ConnectionKind
import dev.eireader.app.features.settings.data.ConnectionStatus
import dev.eireader.app.features.settings.data.DataLoadState
import dev.eireader.app.features.settings.data.StorageBucket
import dev.eireader.app.features.settings.data.StorageRowStatus
import dev.eireader.app.features.settings.data.StorageUsage
import dev.eireader.app.features.settings.data.clearAllCacheBuckets
import dev.eireader.app.features.settings.data.clearAllCaches
import dev.eireader.app.features.settings.data.dataLoadState
import dev.eireader.app.features.settings.data.storageRowStatus
import dev.eireader.app.features.settings.data.NetworkConstraints
import dev.eireader.app.features.translation.data.LocalNetworkAccess
import dev.eireader.core.network.isValidScraperUserAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import dev.eireader.uikit.EiSpinner

// Network: scraper identity, Cloudflare, polite delays and the background-work
// (battery) switch. Mirrors NoveLA's section; the dead
// CLOUDFLARE_CHALLENGE_TIMEOUT key is intentionally absent, and WTR-Lab source
// options now live in the plugin's own settings sheet.
@Composable
fun NetworkSettingsScreen(
    contentPadding: PaddingValues,
    onOpenDownloads: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
) {
    val s = AppSettings
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // The system, not a saved flag, owns this state; refresh on every resume
    // (the opt-out dialog is a separate activity).
    var battery by remember(context) { mutableStateOf(BatteryOptimization.status(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                battery = BatteryOptimization.status(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // NoveLA rule: the header value must be plain Latin text.
    val uaError = if (isValidScraperUserAgent(s.userAgent)) {
        null
    } else {
        stringResource(R.string.st_network_ua_invalid)
    }
    // One entry point for the Android 17+ local-network grant: LAN repo,
    // translation and video all depend on it. Once granted the row stays as
    // status + a way into the system app details page to manage/revoke it.
    val localNetwork = rememberLocalNetworkGrant()
    val connection = rememberConnectionStatus()
    val showLocalNetwork = Build.VERSION.SDK_INT >= LocalNetworkAccess.RequiredApi
    var resetConfirm by remember { mutableStateOf(false) }

    SettingsPage(contentPadding) {
        item(key = "connection") {
            EiSectionCard(
                title = stringResource(R.string.st_network_connection),
                description = stringResource(R.string.st_network_connection_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsInfoRow(
                    title = stringResource(R.string.st_network_connection_status),
                    value = stringResource(connectionKindLabel(connection.kind)),
                    subtitle = connectionDetail(connection),
                )
            }
        }
        item(key = "limits") {
            EiSectionCard(
                title = stringResource(R.string.st_network_limits),
                description = stringResource(R.string.st_network_limits_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.dl_prefs_title),
                    subtitle = networkLimitsSummary(
                        NetworkConstraints(
                            wifiOnly = s.downloadWifiOnly,
                            chargingOnly = s.downloadChargingOnly,
                        ),
                        R.string.dl_prefs_wifi_only,
                        R.string.dl_prefs_charging_only,
                        R.string.st_network_limits_any,
                    ),
                    value = "",
                    onClick = onOpenDownloads,
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_updates_library),
                    subtitle = networkLimitsSummary(
                        NetworkConstraints(
                            wifiOnly = s.updateWifiOnly,
                            chargingOnly = s.updateWhileCharging,
                        ),
                        R.string.st_updates_wifi_only,
                        R.string.st_updates_charging,
                        R.string.st_network_limits_any,
                    ),
                    value = "",
                    onClick = onOpenUpdates,
                )
            }
        }
        item(key = "requests") {
            EiSectionCard(
                title = stringResource(R.string.st_network_requests),
                description = stringResource(R.string.st_network_requests_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_network_cloudflare),
                    subtitle = stringResource(R.string.st_network_cloudflare_desc),
                    checked = s.cloudflareBypass,
                    onChange = { s.cloudflareBypass = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_network_cover_backfill),
                    subtitle = stringResource(R.string.st_network_cover_backfill_desc),
                    checked = s.catalogCoverBackfill,
                    onChange = { s.catalogCoverBackfill = it },
                )
                EiRowDivider()
                SettingsTextField(
                    label = stringResource(R.string.st_network_ua),
                    value = s.userAgent,
                    onChange = { s.userAgent = it },
                    placeholder = stringResource(R.string.st_network_ua_empty),
                    tip = stringResource(R.string.st_network_ua_tip),
                    error = uaError,
                    singleLine = false,
                    maxLines = 3,
                )
                if (s.userAgent.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .padding(start = EiSpace.L, end = EiSpace.L, bottom = EiSpace.S),
                    ) {
                        EiCompactButton(
                            label = stringResource(R.string.st_network_ua_use_default),
                            onClick = { s.userAgent = "" },
                        )
                    }
                }
                if (showLocalNetwork) {
                    EiRowDivider()
                    SettingsValueRow(
                        title = stringResource(R.string.st_net_local_network_title),
                        subtitle = stringResource(
                            when {
                                localNetwork.granted -> R.string.st_net_local_network_manage
                                localNetwork.denied -> R.string.st_net_local_network_denied
                                else -> R.string.st_net_local_network_desc
                            },
                        ),
                        value = stringResource(
                            if (localNetwork.granted) {
                                R.string.st_net_local_network_allowed
                            } else {
                                R.string.st_tr_local_network_grant
                            },
                        ),
                        onClick = if (localNetwork.granted) localNetwork.manage else localNetwork.request,
                    )
                }
            }
        }
        item(key = "delays") {
            EiSectionCard(
                title = stringResource(R.string.st_network_delays),
                description = stringResource(R.string.st_network_delays_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSliderRow(
                    title = stringResource(R.string.st_network_download_delay),
                    subtitle = stringResource(R.string.st_network_download_delay_desc),
                    valueText = stringResource(R.string.st_ms_fmt, s.downloadDelayMs),
                    value = s.downloadDelayMs.toFloat(),
                    range = 0f..10_000f,
                    steps = 39,
                    onChange = { s.downloadDelayMs = it.toInt() },
                    onReset = if (s.downloadDelayMs != 2000) {
                        { s.downloadDelayMs = 2000 }
                    } else {
                        null
                    },
                    resetDescription = stringResource(R.string.st_network_delay_reset),
                )
            }
        }
        item(key = "background") {
            EiSectionCard(
                title = stringResource(R.string.st_network_background),
                description = stringResource(R.string.st_network_battery_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_network_battery),
                    subtitle = stringResource(
                        when (battery.state) {
                            BatteryOptimizationState.Ignored -> R.string.st_network_battery_off
                            BatteryOptimizationState.Optimized -> R.string.st_network_battery_on
                            BatteryOptimizationState.Unsupported ->
                                R.string.st_network_battery_unavailable
                        },
                    ),
                    value = stringResource(
                        when (battery.state) {
                            BatteryOptimizationState.Ignored -> R.string.st_status_ok
                            BatteryOptimizationState.Optimized -> R.string.st_status_fix
                            BatteryOptimizationState.Unsupported -> R.string.st_status_unavailable
                        },
                    ),
                    onClick = {
                        // Never flip local state: only the system dialog can
                        // change it, and the next resume reads the result.
                        val acted = if (battery.ignoring) {
                            BatteryOptimization.openSettings(context)
                        } else {
                            BatteryOptimization.requestIgnore(context)
                        }
                        if (!acted) {
                            Toast.makeText(
                                context,
                                resources.getString(R.string.st_network_battery_unsupported),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }
        }
        item(key = "reset") {
            EiSectionCard(
                title = stringResource(R.string.st_reset),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_reset_network_row),
                    value = "",
                    onClick = { resetConfirm = true },
                )
            }
        }
    }

    if (resetConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_reset_network_title),
            description = stringResource(R.string.st_reset_network_desc),
            onClose = { resetConfirm = false },
            doneLabel = stringResource(R.string.st_reset_defaults),
            doneDanger = true,
            closeLabel = stringResource(R.string.st_cancel),
            onDone = {
                resetConfirm = false
                AppSettings.resetNetworkDefaults()
            },
            content = {},
        )
    }
}

private fun connectionKindLabel(kind: ConnectionKind): Int = when (kind) {
    ConnectionKind.Offline -> R.string.st_network_connection_offline
    ConnectionKind.Wifi -> R.string.st_network_connection_wifi
    ConnectionKind.Cellular -> R.string.st_network_connection_cellular
    ConnectionKind.Ethernet -> R.string.st_network_connection_ethernet
    ConnectionKind.Vpn -> R.string.st_network_connection_vpn
    ConnectionKind.Other -> R.string.st_network_connection_other
}

@Composable
private fun connectionDetail(status: ConnectionStatus): String? {
    if (!status.connected) return null
    return listOf(
        stringResource(
            if (status.metered) {
                R.string.st_network_connection_metered
            } else {
                R.string.st_network_connection_unmetered
            },
        ),
        stringResource(
            if (status.validated) {
                R.string.st_network_connection_validated
            } else {
                R.string.st_network_connection_unvalidated
            },
        ),
    ).joinToString(" · ")
}

@Composable
private fun networkLimitsSummary(
    constraints: NetworkConstraints,
    wifiOnlyLabel: Int,
    chargingOnlyLabel: Int,
    anyNetworkLabel: Int,
): String {
    val labels = mutableListOf<String>()
    if (constraints.wifiOnly) labels += stringResource(wifiOnlyLabel)
    if (constraints.chargingOnly) labels += stringResource(chargingOnlyLabel)
    if (labels.isEmpty()) labels += stringResource(anyNetworkLabel)
    return labels.joinToString(" · ")
}

// Data: what the app keeps on the device, with a Clear button per clearable
// bucket and a confirmation sheet. Database and imported content are never
// cleared here, so each row explains how much of its size will be freed versus
// kept.
@Composable
fun DataSettingsScreen(contentPadding: PaddingValues) {
    val locale = LocalEiLocale.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val storage = remember(context) {
        (context.applicationContext as dev.eireader.app.EiApp).storageUsageService
    }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var usage by remember { mutableStateOf(StorageUsage.Empty) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var hasUsage by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    val reloadMutex = remember { Mutex() }
    var initialDone by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<StorageBucket?>(null) }
    var cleaning by remember { mutableStateOf<StorageBucket?>(null) }
    var clearAllConfirm by remember { mutableStateOf(false) }
    var clearingAll by remember { mutableStateOf(false) }
    var outOfLibraryConfirm by remember { mutableStateOf(false) }
    var purgingOutOfLibrary by remember { mutableStateOf(false) }
    val loadState = dataLoadState(loading, hasUsage, loadFailed)
    val buckets = StorageBucket.entries.filter {
        it != StorageBucket.MangaTranslations ||
            dev.eireader.app.features.manga.MangaFeature.compiledIn()
    }
    val clearAllBuckets = clearAllCacheBuckets(usage, buckets)
    val clearAllBytes = clearAllBuckets.sumOf { usage.clearableBytesFor(it) }

    fun toastFreed(freed: Long) {
        if (freed <= 0L) return
        Toast.makeText(
            context,
            resources.getString(R.string.st_data_freed_fmt, formatBytes(freed, locale)),
            Toast.LENGTH_SHORT,
        ).show()
    }

    // A failed refresh keeps the last known usage and surfaces an error row;
    // it never resets the screen to fake 0 B values. Returns whether the
    // refresh succeeded so callers never report freed bytes from stale usage.
    // Serialized so resuming while a refresh is in flight never interleaves.
    suspend fun reload(): Boolean = reloadMutex.withLock {
        refreshing = true
        try {
            val result = runCancellable { storage.refresh() }
            result.onSuccess {
                usage = it
                hasUsage = true
                loadFailed = false
            }.onFailure { loadFailed = true }
            loading = false
            initialDone = true
            result.isSuccess
        } finally {
            refreshing = false
        }
    }

    LaunchedEffect(storage) { reload() }

    // Re-read on every return to the foreground without toggling `loading`,
    // which would flash spinners over the rows. The first ON_RESUME during
    // initial load is skipped because LaunchedEffect already refreshed.
    DisposableEffect(lifecycleOwner, storage) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && initialDone && !refreshing) {
                scope.launch { reload() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SettingsPage(contentPadding) {
        item(key = "storage") {
            EiSectionCard(
                title = stringResource(R.string.st_data_storage),
                description = stringResource(
                    R.string.st_data_total_fmt,
                    when (loadState) {
                        DataLoadState.Loading -> stringResource(R.string.loading_value)
                        DataLoadState.Unavailable -> stringResource(R.string.st_data_unavailable)
                        DataLoadState.Ready -> formatBytes(usage.totalBytes, locale)
                    },
                ),
                contentPadding = PaddingValues(0.dp),
            ) {
                // Same proportional bar as Downloads; hidden while loading or
                // when every bucket is 0 B.
                val barSlices = buckets.mapNotNull { bucket ->
                    val bytes = usage.bytesFor(bucket)
                    if (loadState != DataLoadState.Ready || bytes <= 0L) {
                        null
                    } else {
                        val label = stringResource(bucketTitle(bucket))
                        EiStorageSlice(label, bytes, storageBucketColor(bucket)) to
                            "$label ${formatBytes(bytes, locale)}"
                    }
                }
                if (barSlices.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(
                            start = EiSpace.L,
                            end = EiSpace.L,
                            top = EiSpace.S,
                            bottom = EiSpace.S,
                        ),
                    ) {
                        EiStorageBar(
                            slices = barSlices.map { it.first },
                            contentDescription = stringResource(
                                R.string.dl_storage_bar_cd,
                                barSlices.joinToString(", ") { it.second },
                            ),
                        )
                    }
                    EiRowDivider()
                }
                buckets.forEachIndexed { index, bucket ->
                    if (index > 0) EiRowDivider()
                    val size = usage.bytesFor(bucket)
                    val clearable = usage.isClearable(bucket)
                    val status = storageRowStatus(size, clearable)
                    val keptBytes = usage.keptBytesFor(bucket)
                    val showBreakdown = loadState == DataLoadState.Ready &&
                        bucket != StorageBucket.Database &&
                        keptBytes > 0L
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = EiSize.Row)
                            .padding(start = EiSpace.L, end = EiSpace.S),
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(bucketTitle(bucket)),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when (loadState) {
                                    DataLoadState.Loading -> stringResource(R.string.loading_value)
                                    DataLoadState.Unavailable -> stringResource(R.string.st_data_unavailable)
                                    DataLoadState.Ready -> stringResource(
                                        R.string.st_data_size_fmt,
                                        formatBytes(size, locale),
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                            )
                            if (showBreakdown) {
                                val clearableBytes = usage.clearableBytesFor(bucket)
                                Text(
                                    text = if (clearableBytes > 0L) {
                                        stringResource(
                                            R.string.st_data_breakdown_fmt,
                                            formatBytes(clearableBytes, locale),
                                            formatBytes(keptBytes, locale),
                                        )
                                    } else {
                                        stringResource(
                                            R.string.st_data_kept_fmt,
                                            formatBytes(keptBytes, locale),
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalEiExtraColors.current.muted,
                                )
                            }
                            if (bucket == StorageBucket.Database) {
                                Text(
                                    text = stringResource(R.string.st_data_database_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalEiExtraColors.current.muted,
                                )
                            }
                        }
                        when {
                            loadState == DataLoadState.Loading -> EiSpinner(
                                strokeWidth = 2.dp,
                                color = LocalEiExtraColors.current.accent,
                                modifier = Modifier
                                    .padding(end = EiSpace.M)
                                    .padding(EiSpace.Xs)
                                    .size(EiSize.Indicator),
                            )

                            loadState == DataLoadState.Unavailable -> Unit

                            status == StorageRowStatus.Clearable -> Box(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .padding(end = EiSpace.Xs),
                            ) {
                                val clearDescription = stringResource(
                                    R.string.st_data_clear_bucket_fmt,
                                    stringResource(bucketTitle(bucket)),
                                )
                                EiCompactButton(
                                    label = stringResource(R.string.st_data_clear),
                                    modifier = Modifier.semantics {
                                        contentDescription = clearDescription
                                    },
                                    ink = MaterialTheme.colorScheme.error,
                                    enabled = cleaning == null && !clearingAll && !purgingOutOfLibrary,
                                    busy = cleaning == bucket,
                                    busyDescription = stringResource(R.string.st_data_clearing),
                                    onClick = { confirm = bucket },
                                )
                            }

                            status == StorageRowStatus.Empty -> Text(
                                text = stringResource(R.string.st_data_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                                modifier = Modifier.padding(end = EiSpace.M),
                            )

                            // Non-Database kept bytes already read as "kept" in the
                            // breakdown line above, so only Database (no breakdown)
                            // needs the trailing label.
                            status == StorageRowStatus.Kept && !showBreakdown -> Text(
                                text = stringResource(R.string.st_data_kept),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                                modifier = Modifier.padding(end = EiSpace.M),
                            )

                            else -> Unit
                        }
                    }
                }
                if (loadState == DataLoadState.Ready && clearAllBuckets.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = EiSpace.L,
                                end = EiSpace.S,
                                top = EiSpace.S,
                                bottom = EiSpace.Xs,
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .padding(end = EiSpace.Xs),
                        ) {
                            EiCompactButton(
                                label = stringResource(R.string.st_data_clear_all),
                                ink = MaterialTheme.colorScheme.error,
                                enabled = cleaning == null && !clearingAll && !purgingOutOfLibrary,
                                busy = clearingAll,
                                busyDescription = stringResource(R.string.st_data_clearing),
                                onClick = { clearAllConfirm = true },
                            )
                        }
                    }
                }
                if (loadFailed && !loading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = EiSpace.L, end = EiSpace.S, top = EiSpace.S),
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
                    ) {
                        Text(
                            text = stringResource(R.string.st_data_load_failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        EiCompactButton(
                            label = stringResource(R.string.st_data_retry),
                            enabled = !refreshing,
                            onClick = { scope.launch { reload() } },
                        )
                    }
                }
                SettingsHint(stringResource(R.string.st_data_hint))
            }
        }
        item(key = "out-of-library") {
            EiSectionCard(
                title = stringResource(R.string.st_data_out_of_library),
                description = stringResource(R.string.st_data_out_of_library_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = EiSize.Row)
                        .padding(start = EiSpace.L, end = EiSpace.S),
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (loadState) {
                                DataLoadState.Loading -> stringResource(R.string.st_data_loading)
                                DataLoadState.Unavailable -> stringResource(R.string.st_data_unavailable)
                                DataLoadState.Ready -> stringResource(
                                    R.string.st_data_out_of_library_count,
                                    usage.outOfLibraryBookCount,
                                    usage.orphanBookDirCount,
                                    formatBytes(usage.orphanBookBytes, locale),
                                )
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(IntrinsicSize.Max)
                            .padding(end = EiSpace.Xs),
                    ) {
                        val clearDescription = stringResource(
                            R.string.st_data_clear_bucket_fmt,
                            stringResource(R.string.st_data_out_of_library),
                        )
                        EiCompactButton(
                            label = stringResource(R.string.st_data_clear),
                            modifier = Modifier.semantics {
                                contentDescription = clearDescription
                            },
                            ink = MaterialTheme.colorScheme.error,
                            enabled = loadState == DataLoadState.Ready &&
                                cleaning == null &&
                                !clearingAll &&
                                !purgingOutOfLibrary &&
                                (usage.outOfLibraryBookCount > 0 || usage.orphanBookDirCount > 0),
                            busy = purgingOutOfLibrary,
                            busyDescription = stringResource(R.string.st_data_clearing),
                            onClick = { outOfLibraryConfirm = true },
                        )
                    }
                }
            }
        }
    }

    confirm?.let { bucket ->
        AppBottomSheet(
            title = stringResource(bucketTitle(bucket)),
            description = stringResource(R.string.st_data_confirm_desc),
            onClose = { confirm = null },
            doneLabel = stringResource(R.string.st_data_clear),
            doneDanger = true,
            onDone = done@{
                if (cleaning != null || clearingAll || purgingOutOfLibrary) return@done
                confirm = null
                cleaning = bucket
                scope.launch {
                    val before = usage.bytesFor(bucket)
                    try {
                        // Never finish silently as success: surface the failure
                        // and refresh whatever is actually left.
                        val result = runCancellable { storage.clear(bucket) }
                        val reloaded = reload()
                        if (result.isFailure) {
                            Toast.makeText(
                                context,
                                R.string.st_data_clear_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (reloaded) {
                            toastFreed(before - usage.bytesFor(bucket))
                        }
                    } finally {
                        cleaning = null
                    }
                }
            },
        ) {
            Text(
                text = stringResource(bucketWarning(bucket)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (clearAllConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_data_clear_all),
            description = stringResource(
                R.string.st_data_clear_all_desc,
                formatBytes(clearAllBytes, locale),
            ),
            onClose = { clearAllConfirm = false },
            doneLabel = stringResource(R.string.st_data_clear),
            doneDanger = true,
            onDone = done@{
                if (cleaning != null || clearingAll || purgingOutOfLibrary) return@done
                clearAllConfirm = false
                val targets = clearAllBuckets
                if (targets.isNotEmpty()) {
                    // cleaning is set before launch so every other Clear
                    // action is disabled from the first frame of the batch.
                    val before = usage
                    clearingAll = true
                    cleaning = targets.first()
                    scope.launch {
                        try {
                            val failed = clearAllCaches(targets) { bucket ->
                                cleaning = bucket
                                storage.clear(bucket)
                            }
                            val reloaded = reload()
                            if (failed.isNotEmpty()) {
                                // Partial success still reloaded above; report the
                                // failure rather than claiming everything is done.
                                Toast.makeText(
                                    context,
                                    R.string.st_data_clear_failed,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else if (reloaded) {
                                toastFreed(before.totalBytes - usage.totalBytes)
                            }
                        } finally {
                            cleaning = null
                            clearingAll = false
                        }
                    }
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                Text(
                    text = stringResource(R.string.st_data_clear_all_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                clearAllBuckets.forEach { bucket ->
                    Text(
                        text = stringResource(bucketTitle(bucket)),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalEiExtraColors.current.muted,
                    )
                }
            }
        }
    }

    if (outOfLibraryConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_data_out_of_library),
            description = stringResource(R.string.st_data_out_of_library_confirm_desc),
            onClose = { outOfLibraryConfirm = false },
            doneLabel = stringResource(R.string.st_data_clear),
            doneDanger = true,
            onDone = done@{
                if (cleaning != null || clearingAll || purgingOutOfLibrary) return@done
                outOfLibraryConfirm = false
                purgingOutOfLibrary = true
                scope.launch {
                    val before = usage
                    try {
                        val result = runCancellable { storage.purgeOutOfLibrary() }
                        val reloaded = reload()
                        if (result.isFailure) {
                            Toast.makeText(
                                context,
                                R.string.st_data_clear_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (reloaded) {
                            // Purge shrinks counted bucket bytes and sweeps leftover
                            // orphan book directories, so both count as freed.
                            toastFreed(
                                (before.totalBytes - usage.totalBytes) +
                                    (before.orphanBookBytes - usage.orphanBookBytes),
                            )
                        }
                    } finally {
                        purgingOutOfLibrary = false
                    }
                }
            },
        ) {
            Text(
                text = stringResource(R.string.st_data_out_of_library_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// Like runCatching, but cooperative cancellation is never swallowed as a
// load/clear failure.
private suspend fun <T> runCancellable(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancel: CancellationException) {
    throw cancel
} catch (error: Exception) {
    Result.failure(error)
}

private fun bucketTitle(bucket: StorageBucket): Int = when (bucket) {
    StorageBucket.Database -> R.string.st_data_database
    StorageBucket.Images -> R.string.st_data_images
    StorageBucket.NovelCache -> R.string.st_data_novels
    StorageBucket.MangaCache -> R.string.st_data_manga
    StorageBucket.MangaTranslations -> R.string.st_data_manga_translations
    StorageBucket.OfflineVideo -> R.string.st_data_video
}

private fun bucketWarning(bucket: StorageBucket): Int = when (bucket) {
    StorageBucket.Database -> R.string.st_data_database_warning
    StorageBucket.Images -> R.string.st_data_images_warning
    StorageBucket.NovelCache -> R.string.st_data_novels_warning
    StorageBucket.MangaCache -> R.string.st_data_manga_warning
    StorageBucket.MangaTranslations -> R.string.st_data_manga_translations_warning
    StorageBucket.OfflineVideo -> R.string.st_data_video_warning
}
