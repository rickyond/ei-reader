package dev.eireader.app.features.settings.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupInspectionTest {

    private fun manifest(
        format: Int = BackupFormatVersion,
        settingsIncluded: Boolean = true,
        apiKeysIncluded: Boolean? = true,
    ) = BackupManifest(
        formatVersion = format,
        appVersion = "1.2.3",
        createdAt = 1_700_000_000_000L,
        settingsIncluded = settingsIncluded,
        apiKeysIncluded = apiKeysIncluded,
        database = BackupEntry(
            name = DATABASE_ENTRY,
            size = 2,
            sha256 = sha256Hex("db".encodeToByteArray()),
        ),
        counts = BackupCounts(
            localBooks = 3,
            libraryBooks = 4,
            totalBooks = 5,
            localFiles = 6,
            pluginFiles = 1,
        ),
    )

    private fun manifestJson(value: BackupManifest = manifest()): ByteArray =
        BackupJson.encodeToString(BackupManifest.serializer(), value).encodeToByteArray()

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `valid archive exposes manifest details for the confirm sheet`() {
        val bytes = zipOf(
            MANIFEST_ENTRY to manifestJson(),
            DATABASE_ENTRY to "db".encodeToByteArray(),
        )
        val result = inspectBackupManifest(ByteArrayInputStream(bytes))

        assertTrue(result is BackupInspection.Valid)
        val manifest = (result as BackupInspection.Valid).manifest
        assertEquals("1.2.3", manifest.appVersion)
        assertTrue(manifest.settingsIncluded)
        assertEquals(true, manifest.apiKeysIncluded)
        assertEquals(4, manifest.counts.libraryBooks)
        assertEquals(6, manifest.counts.localFiles)
        assertEquals(1, manifest.counts.pluginFiles)
    }

    @Test
    fun `new manifest without keys records an explicit false`() {
        val json = manifestJson(manifest(apiKeysIncluded = false)).decodeToString()
        assertTrue(json.contains("\"apiKeysIncluded\":false"))
        val bytes = zipOf(MANIFEST_ENTRY to json.encodeToByteArray())

        val result = inspectBackupManifest(ByteArrayInputStream(bytes))

        assertTrue(result is BackupInspection.Valid)
        assertEquals(false, (result as BackupInspection.Valid).manifest.apiKeysIncluded)
    }

    @Test
    fun `old manifest without api keys flag inspects with unknown status`() {
        val json = JsonObject(
            Json.parseToJsonElement(manifestJson().decodeToString()).jsonObject -
                "apiKeysIncluded",
        ).toString()
        assertFalse(json.contains("apiKeysIncluded"))
        val bytes = zipOf(MANIFEST_ENTRY to json.encodeToByteArray())

        val result = inspectBackupManifest(ByteArrayInputStream(bytes))

        assertTrue(result is BackupInspection.Valid)
        val manifest = (result as BackupInspection.Valid).manifest
        assertEquals(BackupFormatVersion, manifest.formatVersion)
        assertNull(manifest.apiKeysIncluded)
    }

    @Test
    fun `empty stream is rejected as empty`() {
        val result = inspectBackupManifest(ByteArrayInputStream(ByteArray(0)))
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.Empty),
            result,
        )
    }

    @Test
    fun `non backup streams and archives without leading manifest are not backups`() {
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.NotBackup),
            inspectBackupManifest(ByteArrayInputStream("hello".encodeToByteArray())),
        )
        val otherZip = zipOf("notes.txt" to "not a backup".encodeToByteArray())
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.NotBackup),
            inspectBackupManifest(ByteArrayInputStream(otherZip)),
        )
        val manifestSecond = zipOf(
            "notes.txt" to "not a backup".encodeToByteArray(),
            MANIFEST_ENTRY to manifestJson(),
        )
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.NotBackup),
            inspectBackupManifest(ByteArrayInputStream(manifestSecond)),
        )
    }

    @Test
    fun `present but undecodable manifest is corrupt`() {
        val badJson = zipOf(MANIFEST_ENTRY to "{not json".encodeToByteArray())
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.Corrupt),
            inspectBackupManifest(ByteArrayInputStream(badJson)),
        )
        val emptyJsonObject = zipOf(MANIFEST_ENTRY to "{}".encodeToByteArray())
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.Corrupt),
            inspectBackupManifest(ByteArrayInputStream(emptyJsonObject)),
        )
        val missingField = zipOf(
            MANIFEST_ENTRY to JsonObject(
                Json.parseToJsonElement(manifestJson().decodeToString()).jsonObject -
                    "database",
            ).toString().encodeToByteArray(),
        )
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.Corrupt),
            inspectBackupManifest(ByteArrayInputStream(missingField)),
        )
    }

    @Test
    fun `truncated archive with partial manifest is corrupt`() {
        val bytes = zipOf(
            MANIFEST_ENTRY to manifestJson(),
            DATABASE_ENTRY to "db".encodeToByteArray(),
        )
        val truncated = bytes.copyOf(bytes.size / 2)
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.Corrupt),
            inspectBackupManifest(ByteArrayInputStream(truncated)),
        )
    }

    @Test
    fun `unsupported format version is rejected before merge`() {
        val future = zipOf(MANIFEST_ENTRY to manifestJson(manifest(format = 99)))
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.UnsupportedFormat),
            inspectBackupManifest(ByteArrayInputStream(future)),
        )
        val zero = zipOf(MANIFEST_ENTRY to manifestJson(manifest(format = 0)))
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.UnsupportedFormat),
            inspectBackupManifest(ByteArrayInputStream(zero)),
        )
    }

    @Test
    fun `valid two megabyte manifest passes the shared limit`() {
        val large = manifest().copy(appVersion = "1.2.3-" + "x".repeat(2 * 1024 * 1024))
        val json = manifestJson(large)
        assertTrue(json.size > 1024 * 1024 && json.size <= MAX_ARCHIVE_MANIFEST_BYTES)
        val bytes = zipOf(MANIFEST_ENTRY to json)

        val result = inspectBackupManifest(ByteArrayInputStream(bytes))

        assertTrue(result is BackupInspection.Valid)
        assertEquals(large.appVersion, (result as BackupInspection.Valid).manifest.appVersion)
    }

    @Test
    fun `manifest over the shared sixteen megabyte limit is too large`() {
        val huge = ByteArray(MAX_ARCHIVE_MANIFEST_BYTES + 8) { 32 }
        val bytes = zipOf(MANIFEST_ENTRY to huge)
        assertEquals(
            BackupInspection.Invalid(BackupInspectError.TooLarge),
            inspectBackupManifest(ByteArrayInputStream(bytes)),
        )
    }
}
