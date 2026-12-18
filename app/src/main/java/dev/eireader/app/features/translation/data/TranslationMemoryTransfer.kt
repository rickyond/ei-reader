package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.BackupJson
import kotlinx.serialization.Serializable
import java.io.InputStream

/**
 * Portable translation-memory file. Keys are hashes of the block identity, so a
 * merge on another device can only hit the same block; the translated value and
 * the owning chapters travel with them. Export is separate from the settings
 * backup and the key vault: it carries no secret, only cached translations.
 */
@Serializable
data class TranslationMemoryFile(
    val version: Int = TranslationMemoryFormatVersion,
    val entries: List<TranslationMemoryEntry> = emptyList(),
)

@Serializable
data class TranslationMemoryEntry(
    val key: String,
    val value: String,
    val chapters: List<String> = emptyList(),
    /** Which book the block came from; files from before the per-book cap omit it. */
    val book: String = "",
)

const val TranslationMemoryFormatVersion = 1

/** 5 000 blocks of novel text; anything bigger is not one of ours. */
const val MaxTranslationMemoryFileChars = 10_000_000

private const val MaxImportedMemoryEntries = 5_000

fun exportTranslationMemory(): String = BackupJson.encodeToString(
    TranslationMemoryFile.serializer(),
    TranslationMemoryFile(
        entries = TranslationMemory.records().map { record ->
            TranslationMemoryEntry(
                key = record.key,
                value = record.value,
                chapters = record.chapters,
                book = record.book,
            )
        },
    ),
)

/** Bounded read: a multi-gigabyte SAF document cannot OOM the app. */
fun readTranslationMemoryText(stream: InputStream): String =
    readUtf8Text(stream, MaxTranslationMemoryFileChars)

/**
 * Merges an exported cache into this device's memory. Existing rows win by key
 * only when the incoming value is blank; otherwise the incoming value replaces
 * it. Rows beyond [MaxImportedMemoryEntries] are ignored and the store trims
 * itself to its own limit.
 */
fun importTranslationMemory(text: String): Result<Int> = runCatching {
    require(text.length <= MaxTranslationMemoryFileChars) { "Translation memory file is too large" }
    val file = BackupJson.decodeFromString(TranslationMemoryFile.serializer(), text)
    require(file.version <= TranslationMemoryFormatVersion) { "Unsupported translation memory version" }
    TranslationMemory.merge(
        file.entries.take(MaxImportedMemoryEntries).map { entry ->
            MemoryRecord(
                key = entry.key,
                value = entry.value,
                chapters = entry.chapters,
                book = entry.book,
            )
        },
    )
}
