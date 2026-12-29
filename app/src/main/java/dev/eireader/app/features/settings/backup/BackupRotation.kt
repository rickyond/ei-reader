package dev.eireader.app.features.settings.backup

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One app-named backup as returned by a SAF tree query. */
data class BackupFileInfo(
    val documentId: String,
    val displayName: String,
    val lastModified: Long,
    val sizeBytes: Long = 0L,
)

/**
 * Pure naming/rotation rules shared by the SAF helper and unit tests.
 *
 * Only files this app creates are ever matched: `eireader-backup-...` and
 * `eireader-auto-...` (plus the pre-rename `mirutime-` names so old archives
 * are still recognised). Anything else in the user's tree is left alone.
 * Rotation only ever considers automatic backups; manual backups are kept.
 */
object BackupRotation {
    private val FileNameFormat = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    private val AppBackupName = Regex("""^(?:eireader|mirutime)-(backup|auto)-\d{8}-\d{6}\.zip$""")
    private val AutoBackupName = Regex("""^(?:eireader|mirutime)-auto-\d{8}-\d{6}\.zip$""")
    private val AppPartName = Regex("""^(?:eireader|mirutime)-(backup|auto)-\d{8}-\d{6}\.zip\.part$""")

    const val PartSuffix = ".part"

    /** A part older than this cannot belong to a live backup in this process. */
    const val StalePartMillis = 10 * 60_000L

    /** Grace period before a just-finished archive becomes rotation-eligible. */
    const val RotationGraceMillis = 2 * 60_000L

    fun fileName(now: Long, auto: Boolean): String {
        val timestamp = FileNameFormat.format(
            Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()),
        )
        return "eireader-${if (auto) "auto" else "backup"}-$timestamp.zip"
    }

    fun partName(finalName: String): String = "$finalName$PartSuffix"

    fun isAppBackup(displayName: String): Boolean = AppBackupName.matches(displayName)

    fun isAutoBackup(displayName: String): Boolean = AutoBackupName.matches(displayName)

    fun isAppPart(displayName: String): Boolean = AppPartName.matches(displayName)

    fun isStalePart(file: BackupFileInfo, now: Long): Boolean =
        isAppPart(file.displayName) &&
            (file.lastModified <= 0L || now - file.lastModified >= StalePartMillis)

    /**
     * Completed app backups (manual + auto) for the UI list: `.part` files and
     * anything not created by this app are hidden. Newest first; when
     * lastModified ties or is unknown (0), the timestamped name breaks the tie.
     */
    fun visibleBackups(files: List<BackupFileInfo>): List<BackupFileInfo> =
        files
            .filter { isAppBackup(it.displayName) }
            .sortedWith(
                compareByDescending<BackupFileInfo> { it.lastModified }
                    .thenByDescending { it.displayName },
            )

    /**
     * Returns the oldest completed automatic backups to delete so at most
     * [maxCount] auto backups remain. Manual backups, non-app files and
     * in-progress `.part` files are never selected. [excludedNames] protects
     * the archive this run just created; auto files younger than
     * [RotationGraceMillis] are recent and stay as well.
     * Oldest is lastModified first, with the timestamped name as a
     * deterministic fallback.
     */
    fun selectForDeletion(
        files: List<BackupFileInfo>,
        maxCount: Int,
        excludedNames: Set<String> = emptySet(),
        now: Long = 0L,
    ): List<BackupFileInfo> {
        val keep = maxCount.coerceAtLeast(1)
        val appFiles = files
            .filter { isAutoBackup(it.displayName) && it.displayName !in excludedNames }
            .filter { now <= 0L || it.lastModified <= 0L ||
                now - it.lastModified >= RotationGraceMillis }
            .sortedWith(compareBy<BackupFileInfo>({ it.lastModified }, { it.displayName }))
        if (appFiles.size <= keep) return emptyList()
        return appFiles.dropLast(keep)
    }
}
