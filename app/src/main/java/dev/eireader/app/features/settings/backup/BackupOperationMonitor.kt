package dev.eireader.app.features.settings.backup

import dev.eireader.app.features.settings.data.RestoreProgress
import dev.eireader.app.features.settings.data.RestoreStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BackupOperationKind { Backup, Restore }

/**
 * One observable view of the foreground manual service and the auto-backup
 * worker.
 *
 * Both writers publish through an owner token: only the owner that started
 * the currently running operation may publish progress, finish it, or clear
 * it. A finished result can be cleared by the settings screen, but clear()
 * never wipes an operation that is still running. Keeping this process-wide
 * (instead of a Compose-owned state) means navigation does not lose progress
 * and the raw backup work never runs in a screen scope. A process death
 * resets the state, which matches START_NOT_STICKY.
 */
data class BackupOperationState(
    val kind: BackupOperationKind? = null,
    val running: Boolean = false,
    val stage: RestoreStage? = null,
    val current: Int = 0,
    val total: Int = 0,
    val percent: Int = 0,
    val success: Boolean? = null,
    val message: String? = null,
    val finishedAt: Long = 0L,
    val cancellable: Boolean = false,
) {
    val finished: Boolean get() = !running && success != null
}

object BackupOperationMonitor {
    private val mutableState = MutableStateFlow(BackupOperationState())
    val state: StateFlow<BackupOperationState> = mutableState.asStateFlow()
    private val lock = Any()
    private var owner: String? = null

    /**
     * Atomically starts a new operation only when nothing else is running.
     * Returns true when [owner] now owns the monitor state and should publish
     * progress and finish; false means another operation already owns it.
     */
    fun beginIfIdle(
        kind: BackupOperationKind,
        owner: String,
        cancellable: Boolean = false,
    ): Boolean =
        synchronized(lock) {
            if (mutableState.value.running) {
                false
            } else {
                this.owner = owner
                mutableState.value = BackupOperationState(
                    kind = kind,
                    running = true,
                    cancellable = cancellable,
                )
                true
            }
        }

    fun backupProgress(fraction: Float, owner: String) {
        synchronized(lock) {
            val current = mutableState.value
            if (!current.running ||
                current.kind != BackupOperationKind.Backup ||
                this.owner != owner
            ) {
                return
            }
            mutableState.value = current.copy(
                percent = (fraction.coerceIn(0f, 1f) * 100).toInt().coerceIn(0, 100),
            )
        }
    }

    fun restoreProgress(progress: RestoreProgress, owner: String) {
        synchronized(lock) {
            val current = mutableState.value
            if (!current.running ||
                current.kind != BackupOperationKind.Restore ||
                this.owner != owner
            ) {
                return
            }
            mutableState.value = current.copy(
                stage = progress.stage,
                current = progress.current,
                total = progress.total,
                percent = BackupNotificationContentFactory.restore(progress).percent,
            )
        }
    }

    fun finish(
        kind: BackupOperationKind,
        success: Boolean,
        message: String?,
        owner: String,
    ) {
        synchronized(lock) {
            val current = mutableState.value
            if (!current.running || current.kind != kind || this.owner != owner) return
            this.owner = null
            mutableState.value = current.copy(
                kind = kind,
                running = false,
                success = success,
                message = message,
                percent = if (success) 100 else current.percent,
                finishedAt = System.currentTimeMillis(),
                cancellable = false,
            )
        }
    }

    /** Clears a displayed result; an in-flight owner's state is left alone. */
    fun clear() {
        synchronized(lock) {
            if (mutableState.value.running) return
            owner = null
            mutableState.value = BackupOperationState()
        }
    }
}
