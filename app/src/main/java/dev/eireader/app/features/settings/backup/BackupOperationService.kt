package dev.eireader.app.features.settings.backup

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.DocumentsContract
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.core.log.EiLog
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.BackupOptions
import dev.eireader.app.features.settings.data.BackupResult
import dev.eireader.app.features.settings.data.RestoreApplyResult
import dev.eireader.app.features.settings.data.RestoreStage
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Single foreground owner for manual backup/restore work started by an Intent.
 *
 * The underlying services already enforce a process-wide gate, so this class
 * only serializes start commands inside one service instance and turns their
 * progress into a dataSync notification. It is deliberately not sticky: after
 * a process death the system must not resurrect a half-written operation.
 */
class BackupOperationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private val monitorOwned = AtomicBoolean(false)
    private var job: Job? = null
    private var lastPercent = -1
    private var lastText = -1

    override fun onCreate() {
        super.onCreate()
        BackupNotifications.ensureChannel(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (!running.get()) stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            BackupOperationRequest.ActionCancel -> {
                val current = BackupOperationMonitor.state.value
                if (monitorOwned.get() && current.running) {
                    BackupOperationMonitor.finish(
                        kind = current.kind ?: BackupOperationKind.Backup,
                        success = false,
                        message = getString(R.string.backup_notification_cancelled),
                        owner = MonitorOwner,
                    )
                }
                job?.cancel()
                stopSelf()
                return START_NOT_STICKY
            }
            BackupOperationRequest.ActionBackup,
            BackupOperationRequest.ActionRestore -> {
                val request = BackupOperationRequest.from(intent)
                if (request == null) {
                    BackupNotifications.notifyResult(
                        this,
                        success = false,
                        restore = intent.action == BackupOperationRequest.ActionRestore,
                        message = getString(R.string.backup_notification_failed_title),
                    )
                    if (!running.get()) stopSelf()
                    return START_NOT_STICKY
                }
                if (!running.compareAndSet(false, true)) {
                    BackupNotifications.notifyBusy(
                        this,
                        restore = request.kind == BackupOperationRequest.Kind.Restore,
                    )
                    return START_NOT_STICKY
                }
                // The auto worker may own the monitor while a manual start
                // arrives; never run two backups or steal its status.
                if (!BackupOperationMonitor.beginIfIdle(
                        request.kind.monitorKind(),
                        MonitorOwner,
                        cancellable = true,
                    )
                ) {
                    running.set(false)
                    BackupNotifications.notifyBusy(
                        this,
                        restore = request.kind == BackupOperationRequest.Kind.Restore,
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                monitorOwned.set(true)
                startForegroundNotification(request)
                job = scope.launch { execute(request) }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        if (monitorOwned.getAndSet(false)) {
            val current = BackupOperationMonitor.state.value
            if (current.running) {
                BackupOperationMonitor.finish(
                    kind = current.kind ?: BackupOperationKind.Backup,
                    success = false,
                    message = getString(R.string.backup_notification_cancelled),
                    owner = MonitorOwner,
                )
            }
        }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun startForegroundNotification(request: BackupOperationRequest) {
        lastPercent = -1
        lastText = -1
        val content = if (request.kind == BackupOperationRequest.Kind.Restore) {
            BackupNotificationContentFactory.restore(
                dev.eireader.app.features.settings.data.RestoreProgress(
                    dev.eireader.app.features.settings.data.RestoreStage.VALIDATING,
                ),
            )
        } else {
            BackupNotificationContentFactory.backup(0)
        }
        val notification = BackupNotifications.progress(this, content, cancelable = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                BackupNotifications.ForegroundId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(BackupNotifications.ForegroundId, notification)
        }
    }

    private suspend fun execute(request: BackupOperationRequest) {
        var success = false
        var message = ""
        EiLog.event("backup", "start", "kind" to request.kind.name, "source" to request.source.name)
        try {
            // A fresh process may start here before startup recovery finished;
            // a restore must wait for it instead of recovering concurrently.
            (application as EiApp).awaitStartup()
            when (request.kind) {
                BackupOperationRequest.Kind.Backup -> {
                    val result = runBackup(request)
                    success = result.success
                    message = if (result.success) {
                        buildBackupMessage(result)
                    } else {
                        BackupErrorMessages.localize(
                            this,
                            result.error,
                            R.string.backup_notification_failed_title,
                        )
                    }
                    EiLog.event(
                        "backup",
                        "result",
                        "kind" to "backup",
                        "ok" to result.success,
                        "bytes" to result.bytes,
                        "entries" to result.entryCount,
                        "books" to result.bookCount,
                        "library" to result.libraryBookCount,
                        "files" to result.localFileCount,
                        "plugins" to result.pluginFileCount,
                    )
                }
                BackupOperationRequest.Kind.Restore -> {
                    val result = runRestore(request)
                    success = result.applied
                    message = if (result.applied) {
                        getString(R.string.backup_notification_restore_done_title)
                    } else {
                        BackupErrorMessages.localize(
                            this,
                            result.error,
                            R.string.backup_notification_restore_failed_title,
                        )
                    }
                    EiLog.event(
                        "backup",
                        "result",
                        "kind" to "restore",
                        "ok" to result.applied,
                        "plugins" to result.pluginsRestored,
                    )
                }
            }
        } catch (e: CancellationException) {
            EiLog.event("backup", "result", "kind" to request.kind.name, "ok" to false, "reason" to "cancelled")
            message = getString(R.string.backup_notification_cancelled)
            throw e
        } catch (e: Exception) {
            EiLog.event(
                "backup",
                "result",
                "kind" to request.kind.name,
                "ok" to false,
                "error" to (e::class.simpleName ?: "error"),
            )
            val restore = request.kind == BackupOperationRequest.Kind.Restore
            message = BackupErrorMessages.localize(
                this,
                e.message,
                if (restore) {
                    R.string.backup_notification_restore_failed_title
                } else {
                    R.string.backup_notification_failed_title
                },
            )
        } finally {
            if (!success && message.isBlank()) {
                message = getString(
                    if (request.kind == BackupOperationRequest.Kind.Restore) {
                        R.string.backup_notification_restore_failed_title
                    } else {
                        R.string.backup_notification_failed_title
                    },
                )
            }
            if (monitorOwned.compareAndSet(true, false)) {
                BackupOperationMonitor.finish(
                    kind = request.kind.monitorKind(),
                    success = success,
                    message = message,
                    owner = MonitorOwner,
                )
            }
            BackupNotifications.notifyResult(
                this,
                success = success,
                restore = request.kind == BackupOperationRequest.Kind.Restore,
                message = message,
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            running.set(false)
            stopSelf()
        }
    }

    private suspend fun runBackup(request: BackupOperationRequest): BackupResult {
        val app = application as EiApp
        val requestedUri = Uri.parse(request.uri)
        val isTree = SafBackupTree.isTreeUri(request.uri)
        // A killed manual backup into a tree folder can leave a stale `.part`.
        // The auto worker already does this; manual tree backups did not.
        if (isTree) {
            runCatching { SafBackupTree.cleanupParts(this, requestedUri) }
        }
        var createdDocument: Uri? = null
        var finalName: String? = null
        val usesTree = request.source == BackupOperationRequest.Source.Auto || isTree
        // A manual CreateDocument URI is a fresh output file owned by this run
        // until backup succeeds; a failure must not leave an empty/broken file.
        val pickerDocument: Uri? = if (usesTree) null else requestedUri
        val destination = if (usesTree) {
            val name = BackupRotation.fileName(
                System.currentTimeMillis(),
                auto = request.source == BackupOperationRequest.Source.Auto,
            )
            finalName = name
            SafBackupTree.createBackupPart(this, requestedUri, name)
                .also { createdDocument = it }
        } else {
            requestedUri
        }
        val result = try {
            contentResolver.openOutputStream(destination, "w")?.use { output ->
                app.backupService.createBackup(output, request.options) { fraction ->
                    BackupOperationMonitor.backupProgress(fraction, MonitorOwner)
                    postProgress(BackupNotificationContentFactory.backup((fraction * 100).toInt()))
                }
            } ?: BackupResult(success = false, error = "Cannot open backup destination")
        } catch (e: CancellationException) {
            deleteOutputs(createdDocument, pickerDocument)
            throw e
        } catch (e: Exception) {
            deleteOutputs(createdDocument, pickerDocument)
            throw e
        }
        if (result.success) {
            val part = createdDocument
            val name = finalName
            if (part != null && name != null) {
                runCatching { SafBackupTree.finalizeBackup(this, part, name) }
                    .onFailure { error ->
                        deleteDocument(part)
                        createdDocument = null
                        return BackupResult(
                            success = false,
                            error = error.message ?: "Cannot finalize the backup document",
                        )
                    }
                createdDocument = null
            }
            persistManualTimestamp(request.source == BackupOperationRequest.Source.Auto)
        } else {
            deleteOutputs(createdDocument, pickerDocument)
            createdDocument = null
        }
        return result
    }

    private fun deleteOutputs(treeDocument: Uri?, pickerDocument: Uri?) {
        BackupOutputCleanup.targets(
            success = false,
            treeDocument = treeDocument,
            pickerDocument = pickerDocument,
        ).forEach { deleteDocument(it) }
    }

    private fun deleteDocument(document: Uri) {
        runCatching { DocumentsContract.deleteDocument(contentResolver, document) }
    }

    private suspend fun runRestore(request: BackupOperationRequest): RestoreApplyResult {
        val app = application as EiApp
        val input = contentResolver.openInputStream(Uri.parse(request.uri))
            ?: return RestoreApplyResult(applied = false, error = "Cannot open backup file")
        return input.use { stream ->
            var lastStage: RestoreStage? = null
            app.restoreService.restoreWithStages(
                input = stream,
                onStage = { progress ->
                    if (progress.stage != lastStage) {
                        lastStage = progress.stage
                        EiLog.event(
                            "backup",
                            "restore-stage",
                            "stage" to progress.stage.name,
                            "total" to progress.total,
                        )
                    }
                    BackupOperationMonitor.restoreProgress(progress, MonitorOwner)
                    postProgress(BackupNotificationContentFactory.restore(progress))
                },
            )
        }
    }

    private fun persistManualTimestamp(auto: Boolean) {
        runCatching {
            val app = application as EiApp
            // Snapshot base: a manual backup must not roll back settings edits
            // that are still inside the debounced save window.
            val current = AppSettings.persistedSnapshot()
            val now = System.currentTimeMillis()
            val updated = if (auto) {
                current.copy(autoBackupLastTimestamp = now)
            } else {
                current.copy(backupLastTimestamp = now)
            }
            app.settingsStore.save(updated)
            AppSettings.applyPersisted(updated)
        }
    }

    private fun postProgress(content: BackupNotificationContent) {
        if (content.percent == lastPercent && content.textRes == lastText) return
        lastPercent = content.percent
        lastText = content.textRes
        runCatching {
            getSystemService(android.app.NotificationManager::class.java)
                ?.notify(
                    BackupNotifications.ForegroundId,
                    BackupNotifications.progress(this, content, cancelable = true),
                )
        }
    }

    private fun buildBackupMessage(result: BackupResult): String =
        if (result.bookCount == result.libraryBookCount) {
            getString(
                R.string.backup_notification_result_same_fmt,
                result.bookCount,
                result.localFileCount,
                result.pluginFileCount,
            )
        } else {
            getString(
                R.string.backup_notification_result_fmt,
                result.bookCount,
                result.libraryBookCount,
                result.localFileCount,
                result.pluginFileCount,
            )
        }

    companion object {
        private const val MonitorOwner = "backup-operation-service"

        fun backupIntent(
            context: Context,
            uri: Uri,
            options: BackupOptions,
            source: BackupOperationRequest.Source = BackupOperationRequest.Source.Manual,
        ): Intent = Intent(context, BackupOperationService::class.java).apply {
            action = BackupOperationRequest.ActionBackup
            putExtra(BackupOperationRequest.ExtraUri, uri.toString())
            putExtra(BackupOperationRequest.ExtraIncludeSettings, options.includeSettings)
            putExtra(BackupOperationRequest.ExtraIncludeImages, options.includeImages)
            putExtra(BackupOperationRequest.ExtraIncludePlugins, options.includePlugins)
            putExtra(BackupOperationRequest.ExtraIncludeHistoryOnly, options.includeHistoryOnly)
            putExtra(BackupOperationRequest.ExtraIncludeApiKeys, options.includeApiKeys)
            putExtra(BackupOperationRequest.ExtraSource, source.name)
        }

        fun restoreIntent(context: Context, uri: Uri): Intent =
            Intent(context, BackupOperationService::class.java).apply {
                action = BackupOperationRequest.ActionRestore
                putExtra(BackupOperationRequest.ExtraUri, uri.toString())
                putExtra(
                    BackupOperationRequest.ExtraSource,
                    BackupOperationRequest.Source.Manual.name,
                )
            }

        fun startBackup(
            context: Context,
            uri: Uri,
            options: BackupOptions,
            source: BackupOperationRequest.Source = BackupOperationRequest.Source.Manual,
        ) {
            startForeground(context, backupIntent(context, uri, options, source))
        }

        fun startRestore(context: Context, uri: Uri) {
            startForeground(context, restoreIntent(context, uri))
        }

        private fun startForeground(context: Context, intent: Intent) {
            context.startForegroundService(intent)
        }

        fun cancelIntent(context: Context): Intent =
            Intent(context, BackupOperationService::class.java).apply {
                action = BackupOperationRequest.ActionCancel
            }
    }
}

private fun BackupOperationRequest.Kind.monitorKind(): BackupOperationKind = when (this) {
    BackupOperationRequest.Kind.Backup -> BackupOperationKind.Backup
    BackupOperationRequest.Kind.Restore -> BackupOperationKind.Restore
}

data class BackupOperationRequest(
    val kind: Kind,
    val uri: String,
    val options: BackupOptions,
    val source: Source,
) {
    enum class Kind { Backup, Restore }
    enum class Source { Manual, Auto }

    companion object {
        const val ActionBackup = "dev.eireader.app.action.BACKUP"
        const val ActionRestore = "dev.eireader.app.action.RESTORE"
        const val ActionCancel = "dev.eireader.app.action.CANCEL_BACKUP"
        const val ExtraUri = "backup_uri"
        const val ExtraIncludeSettings = "backup_include_settings"
        const val ExtraIncludeImages = "backup_include_images"
        const val ExtraIncludePlugins = "backup_include_plugins"
        const val ExtraIncludeHistoryOnly = "backup_include_history_only"
        const val ExtraIncludeApiKeys = "backup_include_api_keys"
        const val ExtraSource = "backup_source"

        fun from(intent: Intent): BackupOperationRequest? {
            val kind = when (intent.action) {
                ActionBackup -> Kind.Backup
                ActionRestore -> Kind.Restore
                else -> return null
            }
            val uri = intent.getStringExtra(ExtraUri)?.takeIf { it.isNotBlank() } ?: return null
            val source = runCatching {
                Source.valueOf(intent.getStringExtra(ExtraSource) ?: Source.Manual.name)
            }.getOrDefault(Source.Manual)
            return BackupOperationRequest(
                kind = kind,
                uri = uri,
                options = BackupOptions(
                    includeSettings = intent.getBooleanExtra(ExtraIncludeSettings, true),
                    includeImages = intent.getBooleanExtra(ExtraIncludeImages, true),
                    includePlugins = intent.getBooleanExtra(ExtraIncludePlugins, false),
                    includeHistoryOnly = intent.getBooleanExtra(ExtraIncludeHistoryOnly, false),
                    includeApiKeys = intent.getBooleanExtra(ExtraIncludeApiKeys, false),
                ),
                source = source,
            )
        }
    }
}

/**
 * Pure decision for which output documents a backup run must delete. Failures
 * remove both a tree `.part` document and a fresh CreateDocument output; a
 * successful backup keeps its output.
 */
internal object BackupOutputCleanup {
    fun <T> targets(success: Boolean, treeDocument: T?, pickerDocument: T?): List<T> =
        if (success) emptyList() else listOfNotNull(treeDocument, pickerDocument)
}

/**
 * Maps the raw English error codes thrown by the backup/restore services onto
 * localized user-facing messages. Unknown messages fall back to the generic
 * failure title, never the raw text, so internal details, paths or URIs never
 * become UI strings.
 */
internal object BackupErrorMessages {
    fun resourceFor(raw: String?): Int? {
        val message = raw?.trim().orEmpty()
        if (message.isEmpty()) return null
        return when {
            message.contains("already running", ignoreCase = true) ||
                message.contains("Another backup", ignoreCase = true) ->
                R.string.backup_notification_busy
            message.contains("Not enough free space", ignoreCase = true) ||
                message.contains("insufficient storage", ignoreCase = true) ->
                R.string.st_backup_error_no_space
            message.contains("too large", ignoreCase = true) ||
                message.contains("larger than its manifest", ignoreCase = true) ||
                message.contains("Too many reader assets", ignoreCase = true) ||
                message.contains("exceeds the size limit", ignoreCase = true) ||
                message.contains("too many entries", ignoreCase = true) ->
                R.string.st_backup_error_too_large
            message.contains("Unsupported backup format", ignoreCase = true) ||
                message.contains("Unsupported reader preferences version", ignoreCase = true) ->
                R.string.st_backup_error_unsupported_format
            message.contains("Cannot create a backup document", ignoreCase = true) ||
                message.contains("Cannot create staging directory", ignoreCase = true) ||
                message.contains("Cannot clear a stale restore directory", ignoreCase = true) ->
                R.string.st_backup_error_create_failed
            message.contains("Cannot finalize the backup document", ignoreCase = true) ->
                R.string.st_backup_error_finalize_failed
            message.contains("Cannot open backup", ignoreCase = true) ||
                message.contains("Cannot open the selected", ignoreCase = true) ->
                R.string.st_backup_error_open_failed
            isInvalidArchiveMessage(message) -> R.string.st_backup_error_invalid_archive
            else -> null
        }
    }

    /** Resource actually shown: mapped localized error or the generic title. */
    fun localizedResFor(raw: String?, fallbackRes: Int): Int =
        resourceFor(raw) ?: fallbackRes

    fun localize(context: Context, raw: String?, fallbackRes: Int): String =
        context.getString(localizedResFor(raw, fallbackRes))

    private fun isInvalidArchiveMessage(message: String): Boolean {
        val markers = listOf(
            "empty",
            "corrupt",
            "truncated",
            "escaping",
            "escapes its destination",
            "manifest",
            "checksum",
            "does not match",
            "is missing",
            "missing ",
            "duplicate",
            "unexpected entry",
            "not a valid",
            "invalid",
            "no leading",
            "validation failed",
        )
        return markers.any { message.contains(it, ignoreCase = true) }
    }
}
