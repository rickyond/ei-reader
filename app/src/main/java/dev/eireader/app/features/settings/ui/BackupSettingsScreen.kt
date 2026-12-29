package dev.eireader.app.features.settings.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eireader.app.R
import dev.eireader.app.core.relativeTimeLabel
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChoiceOption
import dev.eireader.uikit.ChoiceSheet
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiConfirmDialog
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsInfoRow
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.app.features.settings.backup.AutoBackupScheduler
import dev.eireader.app.features.settings.backup.AutoBackupStatus
import dev.eireader.app.features.settings.backup.BackupFileInfo
import dev.eireader.app.features.settings.backup.BackupNotifications
import dev.eireader.app.features.settings.backup.BackupOperationKind
import dev.eireader.app.features.settings.backup.BackupOperationMonitor
import dev.eireader.app.features.settings.backup.BackupOperationService
import dev.eireader.app.features.settings.backup.BackupOperationState
import dev.eireader.app.features.settings.backup.BackupRotation
import dev.eireader.app.features.settings.backup.BackupSchedule
import dev.eireader.app.features.settings.backup.SafBackupTree
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.BackupInspectError
import dev.eireader.app.features.settings.data.BackupInspection
import dev.eireader.app.features.settings.data.BackupManifest
import dev.eireader.app.features.settings.data.BackupOptions
import dev.eireader.app.features.settings.data.inspectBackupManifest
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiLinearProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// A forced "Back up to folder now" stays locked while WorkManager waits for a
// manual operation to release the monitor; unlock if the worker never starts.
private const val RunNowQueuedTimeoutMillis = 15_000L

// Backup & restore. The screen only starts the foreground service (manual) or
// WorkManager (auto); it never runs backup code in a Compose scope. Progress
// comes from BackupOperationMonitor, while notifications stay the durable
// surface after the screen is gone.
@Composable
fun BackupSettingsScreen(contentPadding: PaddingValues) {
    val settings = AppSettings
    val context = LocalContext.current
    val resources = LocalResources.current
    val extra = LocalEiExtraColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val operation by BackupOperationMonitor.state.collectAsState()
    val locale = uiLocale()
    val scope = rememberCoroutineScope()

    var intervalSheet by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restoreManifest by remember { mutableStateOf<BackupManifest?>(null) }
    var restoreInspecting by remember { mutableStateOf(false) }
    var pendingOperation by remember { mutableStateOf<PendingOperation?>(null) }
    var pendingEnable by remember { mutableStateOf(false) }
    var openSettingsIfDenied by remember { mutableStateOf(false) }
    var notificationsAllowed by remember {
        mutableStateOf(BackupNotifications.notificationsEnabled(context))
    }
    var refreshKey by remember { mutableIntStateOf(0) }
    var backups by remember { mutableStateOf(emptyList<BackupFileInfo>()) }
    var backupsLoaded by remember { mutableStateOf(false) }
    var backupsFolder by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupFileInfo?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var runNowQueued by remember { mutableStateOf(false) }

    fun toast(res: Int) {
        Toast.makeText(context, resources.getString(res), Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = BackupNotifications.notificationsEnabled(context)
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val folderUri = settings.backupDirectory
    val folderSelected = SafBackupTree.isTreeUri(folderUri)
    val permissionGranted = remember(folderUri, refreshKey) {
        SafBackupTree.hasPersistedPermission(context, folderUri)
    }
    val folderReady = folderSelected && permissionGranted
    val accessLost = folderSelected && !permissionGranted
    val folderName = remember(folderUri, refreshKey, resources) {
        if (!folderSelected) {
            null
        } else {
            SafBackupTree.displayName(context, folderUri)
                ?: resources.getString(R.string.st_backup_folder_selected)
        }
    }
    // accessStatus treats a lost grant as PermissionLost only while auto
    // backup is enabled; with auto off the status stays Off.
    val autoAccess = BackupUiModel.accessStatus(
        autoBackup = settings.autoBackup,
        folderSelected = folderSelected,
        permissionGranted = permissionGranted,
    )

    LaunchedEffect(folderReady, folderUri, refreshKey, operation.finishedAt) {
        // Drop the previous folder's rows immediately so share/delete/restore
        // can never pair a new tree with stale document ids.
        backupsLoaded = false
        backups = emptyList()
        backupsFolder = null
        val tree = folderUri.takeIf { folderReady }?.let(Uri::parse)
        if (tree == null) {
            backupsFolder = folderUri
            backupsLoaded = true
            return@LaunchedEffect
        }
        backups = withContext(Dispatchers.IO) {
            // A revoked/broken provider must read as an empty list, never crash
            // or surface its URI/path in logs.
            runCatching {
                BackupRotation.visibleBackups(SafBackupTree.listBackups(context, tree))
            }.getOrDefault(emptyList())
        }
        backupsFolder = folderUri
        backupsLoaded = true
    }

    LaunchedEffect(settings.backupIntervalMinutes) {
        // The scheduler floors the interval at 60 minutes; showing a smaller
        // value would promise a cadence the worker never uses.
        if (settings.backupIntervalMinutes < BackupSchedule.MinIntervalMinutes) {
            settings.backupIntervalMinutes = BackupSchedule.MinIntervalMinutes.toInt()
        }
    }
    LaunchedEffect(settings.autoBackup, folderReady, refreshKey) {
        if (settings.autoBackup && !folderReady) {
            // Backend policy owns the disable + notification, so a revoked SAF
            // grant cannot leave a periodic job retrying forever.
            AutoBackupScheduler.sync(context, AppSettings.persistedSnapshot())
        }
    }
    LaunchedEffect(operation.running) {
        // The worker claimed the monitor: busy state now comes from the
        // operation itself, so release the local queue lock.
        if (operation.running) runNowQueued = false
    }
    LaunchedEffect(runNowQueued) {
        if (runNowQueued) {
            delay(RunNowQueuedTimeoutMillis)
            runNowQueued = false
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        notificationsAllowed = BackupNotifications.notificationsEnabled(context)
        val queued = pendingOperation
        pendingOperation = null
        if (queued != null) {
            startOperation(context, queued)
        } else if (!notificationsAllowed && openSettingsIfDenied) {
            openNotificationSettings(context)
        }
        openSettingsIfDenied = false
    }

    fun beginOperation(pending: PendingOperation) {
        if (BackupNotifications.canPostNotifications(context)) {
            openSettingsIfDenied = false
            startOperation(context, pending)
        } else {
            pendingOperation = pending
            openSettingsIfDenied = false
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val createArchive = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) beginOperation(PendingOperation.Backup(uri)) }

    fun handleRestorePicked(uri: Uri?) {
        if (uri == null) return
        // Mark busy in the callback itself so no frame sees the restore row
        // enabled between picking the file and the LaunchedEffect starting.
        restoreInspecting = true
        restoreManifest = null
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        restoreUri = uri
    }

    val openBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            handleRestorePicked(result.data?.data)
        }
    }

    // Fallback for devices whose document picker rejects the initial-URI
    // intent before any activity can handle it.
    val openBackupFallback = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> handleRestorePicked(uri) }

    LaunchedEffect(restoreUri) {
        val uri = restoreUri
        if (uri == null) {
            restoreInspecting = false
            restoreManifest = null
            return@LaunchedEffect
        }
        restoreManifest = null
        val inspection = inspectBackupUri(context, uri)
        restoreInspecting = false
        when (inspection) {
            is BackupInspection.Valid -> restoreManifest = inspection.manifest
            is BackupInspection.Invalid -> {
                restoreUri = null
                toast(backupInspectErrorRes(inspection.reason))
            }
        }
    }

    val treePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) {
            pendingEnable = false
            return@rememberLauncherForActivityResult
        }
        val stored = runCatching {
            SafBackupTree.persistPermission(context, uri)
            AutoBackupScheduler.setBackupDirectory(context, uri)
        }.isSuccess
        if (stored) {
            runNowQueued = false
            if (pendingEnable) AutoBackupScheduler.enable(context)
            refreshKey++
        } else {
            toast(R.string.st_backup_folder_pick_failed)
        }
        pendingEnable = false
    }

    fun chooseFolder(enableAfter: Boolean) {
        pendingEnable = enableAfter
        val initial = folderUri
            .takeIf { SafBackupTree.isTreeUri(it) }
            ?.let(Uri::parse)
        treePicker.launch(initial)
    }

    fun shareBackup(file: BackupFileInfo) {
        val tree = folderUri.takeIf { folderReady }?.let(Uri::parse) ?: return
        runCatching {
            val uri = SafBackupTree.documentUri(tree, file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, null))
        }.onFailure { toast(R.string.st_backup_share_failed) }
    }

    // Only the foreground service's manual backup is cancellable; a worker
    // (auto or forced one-time) reports the folder lane instead of the manual row.
    val backupBusy = operation.running &&
        operation.kind == BackupOperationKind.Backup &&
        operation.cancellable
    val folderRunBusy = operation.running &&
        operation.kind == BackupOperationKind.Backup &&
        !operation.cancellable
    val restoreBusy = operation.running && operation.kind == BackupOperationKind.Restore
    val anyBusy = operation.running || pendingOperation != null || restoreInspecting ||
        deleting || runNowQueued
    val listTree = folderUri.takeIf { folderReady }?.let(Uri::parse)

    val never = stringResource(R.string.st_backup_never)
    val lastManual = relativeTime(settings.backupLastTimestamp, never)
    val lastAuto = relativeTime(settings.autoBackupLastTimestamp, never)

    val statusRes = when (autoAccess) {
        AutoBackupAccess.Scheduled -> R.string.st_backup_status_scheduled
        AutoBackupAccess.PermissionLost -> R.string.st_backup_status_permission_lost
        AutoBackupAccess.NeedsFolder -> R.string.st_backup_status_needs_folder
        AutoBackupAccess.Off -> R.string.st_backup_status_off
    }
    val statusColor = when (autoAccess) {
        AutoBackupAccess.Scheduled -> extra.accent
        AutoBackupAccess.PermissionLost -> MaterialTheme.colorScheme.error
        AutoBackupAccess.NeedsFolder, AutoBackupAccess.Off -> extra.muted
    }

    SettingsPage(contentPadding) {
        item(key = "manual") {
            EiSectionCard(
                title = stringResource(R.string.st_backup_section_manual),
                description = stringResource(R.string.st_backup_section_manual_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.Backup,
                    title = stringResource(R.string.st_backup_now),
                    subtitle = if (backupBusy) {
                        stringResource(R.string.st_backup_in_progress)
                    } else {
                        stringResource(R.string.st_backup_now_desc)
                    },
                    onClick = {
                        createArchive.launch(
                            BackupRotation.fileName(System.currentTimeMillis(), auto = false),
                        )
                    },
                    enabled = !anyBusy,
                    trailing = if (backupBusy) {
                        {
                            EiSpinner(
                                modifier = Modifier.padding(EiSpace.Xs),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.Restore,
                    title = stringResource(R.string.st_backup_restore),
                    subtitle = when {
                        restoreBusy -> stringResource(R.string.st_backup_in_progress)
                        restoreInspecting -> stringResource(R.string.backup_stage_validating)
                        else -> stringResource(R.string.st_backup_restore_desc)
                    },
                    onClick = {
                        // Providers report ZIP MIME types inconsistently; the
                        // manifest inspection before the sheet decides validity.
                        val launched = runCatching {
                            openBackup.launch(restorePickerIntent(folderUri))
                        }.isSuccess
                        if (!launched) openBackupFallback.launch(arrayOf("*/*"))
                    },
                    enabled = !anyBusy,
                    trailing = if (restoreBusy || restoreInspecting) {
                        {
                            EiSpinner(
                                modifier = Modifier.padding(EiSpace.Xs),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
                if (operation.kind != null && (operation.running || operation.finished)) {
                    EiRowDivider()
                    OperationStatusBlock(
                        state = operation,
                        onCancel = {
                            runCatching {
                                context.startService(BackupOperationService.cancelIntent(context))
                            }.onFailure { toast(R.string.st_backup_cancel_failed) }
                        },
                    )
                }
                EiRowDivider()
                SettingsInfoRow(
                    title = stringResource(R.string.st_backup_last_manual),
                    value = lastManual,
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_backup_notifications),
                    subtitle = stringResource(R.string.st_backup_notifications_desc),
                    value = stringResource(
                        if (notificationsAllowed) {
                            R.string.st_backup_notifications_on
                        } else {
                            R.string.st_backup_notifications_off
                        },
                    ),
                    valueColor = if (notificationsAllowed) extra.accent else extra.muted,
                    enabled = !anyBusy,
                    onClick = {
                        val runtimeGranted = BackupNotifications.canPostNotifications(context)
                        if (!runtimeGranted &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            openSettingsIfDenied = true
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openNotificationSettings(context)
                        }
                    },
                )
            }
        }
        item(key = "auto") {
            EiSectionCard(
                title = stringResource(R.string.st_backup_auto),
                description = stringResource(R.string.st_backup_auto_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_auto_switch),
                    subtitle = stringResource(R.string.st_backup_auto_switch_desc),
                    checked = settings.autoBackup,
                    enabled = !anyBusy,
                    onChange = { enabled ->
                        if (enabled) {
                            if (folderReady) {
                                AutoBackupScheduler.enable(context)
                                refreshKey++
                            } else {
                                chooseFolder(enableAfter = true)
                            }
                        } else {
                            AutoBackupScheduler.disable(context)
                            refreshKey++
                        }
                    },
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_backup_directory),
                    value = folderName ?: stringResource(R.string.st_backup_not_selected),
                    enabled = !anyBusy,
                    onClick = { chooseFolder(enableAfter = false) },
                )
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.st_backup_interval),
                    value = backupIntervalLabel(settings.backupIntervalMinutes),
                    enabled = !anyBusy,
                    onClick = { if (!anyBusy) intervalSheet = true },
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.st_backup_max),
                    valueText = stringResource(R.string.st_backup_max_fmt, settings.backupMaxCount),
                    value = settings.backupMaxCount.toFloat(),
                    range = 1f..20f,
                    steps = 18,
                    enabled = !anyBusy,
                    onChange = { settings.backupMaxCount = it.toInt() },
                )
                EiRowDivider()
                SettingsInfoRow(
                    title = stringResource(R.string.st_backup_status),
                    value = stringResource(statusRes),
                    valueColor = statusColor,
                )
                EiRowDivider()
                SettingsInfoRow(
                    title = stringResource(R.string.st_backup_last_auto),
                    value = lastAuto,
                )
                EiRowDivider()
                EiActionRow(
                    icon = Icons.Filled.PlayArrow,
                    title = stringResource(R.string.st_backup_run_now),
                    subtitle = if (folderRunBusy || runNowQueued) {
                        stringResource(R.string.st_backup_in_progress)
                    } else {
                        stringResource(R.string.st_backup_run_now_desc)
                    },
                    onClick = {
                        when (
                            AutoBackupScheduler.runNow(
                                context,
                                AppSettings.persistedSnapshot(),
                                force = true,
                            )
                        ) {
                            AutoBackupStatus.Scheduled -> {
                                runNowQueued = true
                                refreshKey++
                                toast(R.string.st_backup_run_now_queued)
                            }
                            AutoBackupStatus.PermissionLost -> {
                                refreshKey++
                                toast(R.string.st_backup_status_permission_lost)
                            }
                            AutoBackupStatus.Disabled -> {
                                refreshKey++
                                toast(R.string.st_backup_status_needs_folder)
                            }
                        }
                    },
                    enabled = folderReady && !anyBusy,
                    trailing = if (folderRunBusy || runNowQueued) {
                        {
                            EiSpinner(
                                modifier = Modifier.padding(EiSpace.Xs),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else {
                        null
                    },
                )
                when {
                    accessLost && settings.autoBackup -> SettingsHint(stringResource(R.string.st_backup_access_lost_hint))
                    !folderSelected -> SettingsHint(stringResource(R.string.st_backup_folder_hint))
                    else -> SettingsHint(stringResource(R.string.st_backup_interval_hint))
                }
            }
        }
        val backupsCurrent = folderReady && backupsLoaded && backupsFolder == folderUri
        if (backupsCurrent && backups.isNotEmpty()) {
            item(key = "folder_list") {
                EiSectionCard(
                    title = stringResource(R.string.st_backup_list_title),
                    description = stringResource(R.string.st_backup_list_desc),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    backups.forEachIndexed { index, file ->
                        if (index > 0) EiRowDivider()
                        val title = if (file.lastModified > 0L) {
                            BackupUiModel.formatBackupDate(file.lastModified, locale)
                        } else {
                            file.displayName
                        }
                        val subtitle = stringResource(
                            R.string.st_backup_list_meta_fmt,
                            BackupUiModel.formatBackupSize(file.sizeBytes, locale),
                            stringResource(BackupUiModel.backupTypeLabelRes(file.displayName)),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !anyBusy, role = Role.Button) {
                                    listTree?.let { tree ->
                                        handleRestorePicked(SafBackupTree.documentUri(tree, file))
                                    }
                                }
                                .defaultMinSize(minHeight = EiSize.Touch)
                                .padding(start = EiSpace.L, end = EiSpace.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = EiSpace.S),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.muted,
                                )
                            }
                            EiIconButton(
                                icon = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.st_backup_share_cd),
                                onClick = { shareBackup(file) },
                                enabled = !anyBusy,
                            )
                            EiIconButton(
                                icon = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.st_backup_delete_cd),
                                onClick = { pendingDelete = file },
                                enabled = !anyBusy,
                            )
                        }
                    }
                }
            }
        } else if (backupsCurrent) {
            item(key = "folder_empty") {
                EiEmptyState(
                    title = stringResource(R.string.st_backup_list_empty_title),
                    description = stringResource(R.string.st_backup_list_empty_desc),
                )
            }
        }
        item(key = "contents") {
            EiSectionCard(
                title = stringResource(R.string.st_backup_section_contents),
                description = stringResource(R.string.st_backup_section_contents_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_settings),
                    subtitle = stringResource(R.string.st_backup_settings_desc),
                    checked = settings.backupIncludeSettings,
                    enabled = !anyBusy,
                    onChange = { settings.backupIncludeSettings = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_api_keys),
                    subtitle = stringResource(R.string.st_backup_api_keys_desc),
                    checked = settings.backupIncludeApiKeys,
                    enabled = settings.backupIncludeSettings && !anyBusy,
                    onChange = { settings.backupIncludeApiKeys = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_images),
                    subtitle = stringResource(R.string.st_backup_images_desc),
                    checked = settings.backupIncludeImages,
                    enabled = !anyBusy,
                    onChange = { settings.backupIncludeImages = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_plugins),
                    subtitle = stringResource(R.string.st_backup_plugins_desc),
                    checked = settings.backupIncludePlugins,
                    enabled = !anyBusy,
                    onChange = { settings.backupIncludePlugins = it },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.st_backup_history_only),
                    subtitle = stringResource(R.string.st_backup_history_only_desc),
                    checked = settings.backupIncludeHistoryOnly,
                    enabled = !anyBusy,
                    onChange = { settings.backupIncludeHistoryOnly = it },
                )
                EiRowDivider()
                SettingsHint(stringResource(R.string.st_backup_contents_hint))
            }
        }
    }

    if (intervalSheet && !anyBusy) {
        ChoiceSheet(
            title = stringResource(R.string.st_backup_interval),
            description = stringResource(R.string.st_backup_interval_desc),
            options = BackupUiModel.intervalOptions.map {
                ChoiceOption(it, backupIntervalLabel(it))
            },
            selected = settings.backupIntervalMinutes,
            onSelect = { if (!anyBusy) settings.backupIntervalMinutes = it },
            onClose = { intervalSheet = false },
        )
    }

    val pendingRestoreUri = restoreUri
    val pendingRestoreManifest = restoreManifest
    if (pendingRestoreUri != null && pendingRestoreManifest != null) {
        AppBottomSheet(
            title = stringResource(R.string.st_backup_restore_confirm_title),
            description = stringResource(R.string.st_backup_restore_confirm_desc),
            onClose = {
                restoreUri = null
                restoreManifest = null
            },
            doneLabel = stringResource(R.string.st_backup_restore_confirm),
            doneDanger = true,
            doneEnabled = !anyBusy,
            onDone = restoreDone@{
                if (anyBusy) return@restoreDone
                restoreUri = null
                restoreManifest = null
                beginOperation(PendingOperation.Restore(pendingRestoreUri))
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                Text(
                    text = backupSummaryText(pendingRestoreManifest),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                )
                Text(
                    text = stringResource(R.string.st_backup_restore_body_books),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val (settingsCopy, keysCopy) = BackupUiModel.restoreCopyRes(
                    pendingRestoreManifest.settingsIncluded,
                    pendingRestoreManifest.apiKeysIncluded,
                )
                Text(
                    text = stringResource(settingsCopy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(keysCopy),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        EiConfirmDialog(
            title = stringResource(R.string.st_backup_delete_confirm_title),
            message = stringResource(R.string.st_backup_delete_confirm_desc),
            confirmLabel = stringResource(R.string.st_delete),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = deleteConfirm@{
                if (anyBusy) return@deleteConfirm
                pendingDelete = null
                val tree = listTree
                if (tree != null) {
                    deleting = true
                    scope.launch {
                        val deleted = withContext(Dispatchers.IO) {
                            SafBackupTree.delete(context, tree, deleteTarget)
                        }
                        deleting = false
                        toast(
                            if (deleted) R.string.st_backup_deleted
                            else R.string.st_backup_delete_failed,
                        )
                        refreshKey++
                    }
                }
            },
            onDismiss = { if (!deleting) pendingDelete = null },
        )
    }
}

internal fun restorePickerIntent(treeUri: String?): Intent {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val tree = treeUri
        ?.takeIf { SafBackupTree.isTreeUri(it) }
        ?.let(Uri::parse)
    if (tree != null) {
        runCatching {
            val root = DocumentsContract.buildDocumentUriUsingTree(
                tree,
                DocumentsContract.getTreeDocumentId(tree),
            )
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, root)
        }
    }
    return intent
}

private suspend fun inspectBackupUri(context: Context, uri: Uri): BackupInspection =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use(::inspectBackupManifest)
                ?: BackupInspection.Invalid(BackupInspectError.Corrupt)
        }.getOrElse { BackupInspection.Invalid(BackupInspectError.Corrupt) }
    }

internal fun backupInspectErrorRes(reason: BackupInspectError): Int = when (reason) {
    BackupInspectError.Empty,
    BackupInspectError.Corrupt,
    -> R.string.st_backup_error_invalid_archive
    BackupInspectError.NotBackup -> R.string.st_backup_inspect_not_backup
    BackupInspectError.UnsupportedFormat -> R.string.st_backup_error_unsupported_format
    BackupInspectError.TooLarge -> R.string.st_backup_error_too_large
}

@Composable
private fun backupSummaryText(manifest: BackupManifest): String {
    val included = stringResource(R.string.st_backup_restore_included)
    val notIncluded = stringResource(R.string.st_backup_restore_not_included)
    val counts = manifest.counts
    val books = BackupUiModel.summaryBooks(manifest)
    val apiKeys = stringResource(BackupUiModel.apiKeysSummaryRes(manifest.apiKeysIncluded))
    val date = if (manifest.createdAt <= 0L) {
        stringResource(R.string.st_backup_never)
    } else {
        BackupUiModel.formatBackupDate(manifest.createdAt, uiLocale())
    }
    return stringResource(
        R.string.st_backup_restore_summary_fmt,
        date,
        manifest.appVersion,
        books,
        counts.localFiles,
        counts.pluginFiles,
        if (manifest.settingsIncluded) included else notIncluded,
        apiKeys,
    )
}

private sealed interface PendingOperation {
    data class Backup(val uri: Uri) : PendingOperation
    data class Restore(val uri: Uri) : PendingOperation
}

private fun startOperation(context: Context, pending: PendingOperation) {
    // The service owns the work; resetting here hides a previous result while
    // the start intent is in flight. The service publishes "running" next.
    BackupOperationMonitor.clear()
    runCatching {
        when (pending) {
            is PendingOperation.Backup -> BackupOperationService.startBackup(
                context,
                pending.uri,
                BackupOptions.fromSettings(),
            )
            is PendingOperation.Restore -> BackupOperationService.startRestore(
                context,
                pending.uri,
            )
        }
    }.onFailure {
        val message = context.getString(
            if (pending is PendingOperation.Restore) {
                R.string.st_backup_restore_failed_title
            } else {
                R.string.st_backup_failed
            },
        )
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

internal fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

@Composable
private fun OperationStatusBlock(
    state: BackupOperationState,
    onCancel: (() -> Unit)? = null,
) {
    val kind = state.kind ?: return
    val extra = LocalEiExtraColors.current
    val stage = stringResource(BackupUiModel.stageLabelRes(kind, state.stage))
    val text = when {
        state.running && kind == BackupOperationKind.Restore && state.total > 0 -> {
            stringResource(
                R.string.st_backup_progress_count_fmt,
                stage,
                state.current,
                state.total,
                state.percent,
            )
        }
        state.running -> stringResource(
            R.string.st_backup_progress_stage_fmt,
            stage,
            state.percent,
        )
        state.success == true -> stringResource(
            if (kind == BackupOperationKind.Restore) {
                R.string.st_backup_restore_done_title
            } else {
                R.string.st_backup_done
            },
        )
        else -> stringResource(
            if (kind == BackupOperationKind.Restore) {
                R.string.st_backup_restore_failed_title
            } else {
                R.string.st_backup_failed
            },
        )
    }
    val color: Color = when {
        state.running || state.success == true -> extra.accent
        else -> MaterialTheme.colorScheme.error
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EiSpace.L, vertical = EiSpace.S)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                if (state.running) stateDescription = text
            },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
        if (state.running) {
            EiLinearProgress(
                progress = { state.percent / 100f },
                color = extra.accent,
                trackColor = extra.accent.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.Xs)
                    .semantics {
                        contentDescription = text
                        stateDescription = text
                    },
            )
        }
        val detail = state.message?.takeIf { it.isNotBlank() && it != text }
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(top = EiSpace.Xxs),
            )
        }
        if (state.running && state.cancellable && onCancel != null) {
            EiButton(
                onClick = onCancel,
                style = EiButtonStyle.Text,
                modifier = Modifier.padding(top = EiSpace.Xs),
            ) {
                Text(text = stringResource(R.string.st_cancel))
            }
        }
    }
}

@Composable
private fun backupIntervalLabel(minutes: Int): String = when (minutes) {
    60 -> stringResource(R.string.st_interval_1h)
    360 -> stringResource(R.string.st_interval_6h)
    720 -> stringResource(R.string.st_interval_12h)
    1440 -> stringResource(R.string.st_interval_24h)
    10080 -> stringResource(R.string.st_interval_week)
    else -> stringResource(R.string.st_interval_minutes_fmt, minutes)
}

private fun relativeTime(timestamp: Long, never: String): String =
    if (timestamp <= 0L) {
        never
    } else {
        relativeTimeLabel(timestamp, System.currentTimeMillis(), uiLocale())
    }
