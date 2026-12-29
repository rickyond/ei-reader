package dev.eireader.app.features.settings.data

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** Result of peeking at a selected archive before showing the merge sheet. */
sealed interface BackupInspection {
    data class Valid(val manifest: BackupManifest) : BackupInspection

    data class Invalid(val reason: BackupInspectError) : BackupInspection
}

enum class BackupInspectError {
    Empty,
    NotBackup,
    UnsupportedFormat,
    TooLarge,
    Corrupt,
}

/**
 * Streams only the leading `manifest.json` entry and validates it as an EI
 * Reader backup. No extraction or full archive read happens here; the real
 * restore still re-validates every entry and checksum.
 *
 * Classification: a non-manifest first entry (or non-zip stream) is
 * [BackupInspectError.NotBackup]; a manifest that is present but cannot be
 * decoded, is empty, is truncated, or otherwise fails IO is
 * [BackupInspectError.Corrupt]; a valid manifest with an unsupported
 * `formatVersion` is [BackupInspectError.UnsupportedFormat]; a manifest over
 * the shared 16 MB archive limit is [BackupInspectError.TooLarge].
 */
fun inspectBackupManifest(input: InputStream): BackupInspection {
    val buffered = BufferedInputStream(input)
    buffered.mark(1)
    val first = buffered.read()
    if (first < 0) return BackupInspection.Invalid(BackupInspectError.Empty)
    buffered.reset()
    return try {
        ZipInputStream(buffered).use { zip ->
            val entry = zip.nextEntry
                ?: return BackupInspection.Invalid(BackupInspectError.NotBackup)
            if (entry.name != MANIFEST_ENTRY) {
                return BackupInspection.Invalid(BackupInspectError.NotBackup)
            }
            val bytes = readBounded(zip, MAX_ARCHIVE_MANIFEST_BYTES)
                ?: return BackupInspection.Invalid(BackupInspectError.TooLarge)
            if (bytes.isEmpty()) {
                return BackupInspection.Invalid(BackupInspectError.Corrupt)
            }
            val manifest = try {
                BackupJson.decodeFromString(
                    BackupManifest.serializer(),
                    bytes.decodeToString(),
                )
            } catch (_: Exception) {
                return BackupInspection.Invalid(BackupInspectError.Corrupt)
            }
            if (manifest.formatVersion !in SupportedBackupFormats) {
                return BackupInspection.Invalid(BackupInspectError.UnsupportedFormat)
            }
            BackupInspection.Valid(manifest)
        }
    } catch (_: ZipException) {
        BackupInspection.Invalid(BackupInspectError.Corrupt)
    } catch (_: IOException) {
        BackupInspection.Invalid(BackupInspectError.Corrupt)
    }
}

private fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (out.size() + read > maxBytes) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}
