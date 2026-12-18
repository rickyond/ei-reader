package dev.eireader.app.core

import android.content.Context
import androidx.work.WorkManager
import java.io.File

// One-time bridge for installs created before the MiruTime -> EI Reader rename:
// files and scheduled work still carry the old names, while the app now opens
// the new ones. Safe to run on every start: it only moves when the old path
// exists and the new one does not.
internal object LegacyStorageMigration {
    private const val OldDb = "mirutime.db"
    private const val NewDb = "eireader.db"
    private val DbSuffixes = listOf("", "-wal", "-shm", "-journal")
    private val PrefFiles = listOf("settings", "kv", "view_state")
    private val LegacyWorkNames = listOf(
        "mirutime-library-update",
        "mirutime-library-update-launch",
        "mirutime-auto-backup",
        "mirutime-auto-backup-now",
        "mirutime-app-update",
    )

    fun migrate(context: Context) {
        runCatching { migrateFiles(File(context.applicationInfo.dataDir)) }
        runCatching {
            val workManager = WorkManager.getInstance(context)
            LegacyWorkNames.forEach { workManager.cancelUniqueWork(it) }
        }
    }

    internal fun migrateFiles(dataDir: File) {
        val databases = File(dataDir, "databases")
        DbSuffixes.forEach { suffix ->
            moveIfNeeded(File(databases, OldDb + suffix), File(databases, NewDb + suffix))
        }
        val prefs = File(dataDir, "shared_prefs")
        PrefFiles.forEach { name ->
            moveIfNeeded(File(prefs, "mirutime_$name.xml"), File(prefs, "eireader_$name.xml"))
        }
        val files = File(dataDir, "files")
        moveIfNeeded(File(files, "mirutime_plugins"), File(files, "eireader_plugins"))
    }

    private fun moveIfNeeded(from: File, to: File) {
        if (!from.exists() || to.exists()) return
        to.parentFile?.mkdirs()
        if (!from.renameTo(to)) {
            from.copyRecursively(to, overwrite = false)
            from.deleteRecursively()
        }
    }
}
