package dev.mirutime.app.features.translation.data

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64

/** One stored block for the management screen; the key is a hash, not text. */
data class MemoryRecord(val key: String, val value: String, val chapters: List<String>)

/** Small bounded, on-device block memory shared by chapters of the same book. */
object TranslationMemory {
    private const val MAX_ENTRIES = 5_000
    private const val MAX_CHAPTERS_PER_ENTRY = 8

    private data class Entry(var value: String, val chapters: MutableSet<String>)

    private val entries = LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true)
    private val pendingOwnerRecords = linkedSetOf<Pair<String, String>>()
    private var backingFile: File? = null

    @Synchronized
    fun initialize(file: File) {
        if (backingFile != null) return
        backingFile = file
        if (!file.isFile) return
        runCatching {
            file.forEachLine(StandardCharsets.UTF_8) { line ->
                val fields = line.split('\t')
                if (fields.size < 2) return@forEachLine
                val key = decode(fields[0]) ?: return@forEachLine
                val value = decode(fields[1]) ?: return@forEachLine
                if (key.isBlank() || value.isBlank()) return@forEachLine
                val chapter = fields.getOrNull(2)?.let(::decode).orEmpty()
                val entry = entries.getOrPut(key) { Entry(value, linkedSetOf()) }
                if (chapter.isNotBlank()) entry.chapters += chapter
            }
        }
        var ownersTrimmed = false
        entries.values.forEach { if (trimOwners(it.chapters)) ownersTrimmed = true }
        trimToLimit()
        if (ownersTrimmed) rewriteFile()
    }

    @Synchronized
    fun get(key: String, chapterUrl: String? = null): String? {
        val entry = entries[key] ?: return null
        if (!chapterUrl.isNullOrBlank() && entry.chapters.add(chapterUrl)) {
            if (trimOwners(entry.chapters)) {
                rewriteFile()
            } else {
                pendingOwnerRecords += key to chapterUrl
            }
        }
        return entry.value
    }

    @Synchronized
    fun flushOwnerChanges() {
        if (pendingOwnerRecords.isEmpty()) return
        val file = backingFile ?: return
        val pending = pendingOwnerRecords.toList()
        pendingOwnerRecords.clear()
        runCatching {
            file.parentFile?.mkdirs()
            OutputStreamWriter(FileOutputStream(file, true), StandardCharsets.UTF_8).use { writer ->
                pending.forEach { (key, chapter) ->
                    val entry = entries[key] ?: return@forEach
                    writer.append(encode(key)).append('\t')
                        .append(encode(entry.value)).append('\t')
                        .append(encode(chapter)).append('\n')
                }
            }
        }
    }

    @Synchronized
    fun put(key: String, value: String, chapterUrl: String) {
        if (key.isBlank() || value.isBlank()) return
        val existing = entries[key]
        if (existing != null) {
            val valueChanged = existing.value != value
            val ownerAdded = chapterUrl.isNotBlank() && existing.chapters.add(chapterUrl)
            val ownersTrimmed = trimOwners(existing.chapters)
            existing.value = value
            when {
                valueChanged || ownersTrimmed -> rewriteFile()
                ownerAdded -> pendingOwnerRecords += key to chapterUrl
            }
            return
        }
        entries[key] = Entry(value, linkedSetOf<String>().apply { if (chapterUrl.isNotBlank()) add(chapterUrl) })
        val exceededLimit = entries.size > MAX_ENTRIES
        trimToLimit()
        if (exceededLimit) {
            rewriteFile()
            return
        }
        appendEntry(key, entries[key] ?: return)
    }

    /** Removes memory owned only by forgotten chapters; shared rows stay usable. */
    @Synchronized
    fun forgetChapters(chapterUrls: Collection<String>) {
        if (chapterUrls.isEmpty()) return
        val forgotten = chapterUrls.toSet()
        var changed = pendingOwnerRecords.removeAll { it.second in forgotten }
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (entry.chapters.removeAll(forgotten)) {
                changed = true
                if (entry.chapters.isEmpty()) iterator.remove()
            }
        }
        if (changed) rewriteFile()
    }

    @Synchronized
    fun count(): Int = entries.size

    /** Least recently used first, matching the trim order. */
    @Synchronized
    fun records(): List<MemoryRecord> = entries.map { (key, entry) ->
        MemoryRecord(key = key, value = entry.value, chapters = entry.chapters.toList())
    }

    /** Drop one stored block; false when the key was already gone. */
    @Synchronized
    fun remove(key: String): Boolean {
        if (entries.remove(key) == null) return false
        pendingOwnerRecords.removeAll { it.first == key }
        rewriteFile()
        return true
    }

    /** Drop every block. The file is deleted, so the next run starts clean. */
    @Synchronized
    fun clearAll() {
        entries.clear()
        pendingOwnerRecords.clear()
        backingFile?.delete()
    }

    /**
     * Merges exported rows: the incoming value wins because it came from the
     * device that translated the block, and chapter owners are unioned so the
     * rows stay usable on both devices. Returns how many rows changed.
     */
    @Synchronized
    fun merge(records: List<MemoryRecord>): Int {
        var changed = 0
        records.forEach { record ->
            if (record.key.isBlank() || record.value.isBlank()) return@forEach
            val existing = entries[record.key]
            if (existing == null) {
                val entry = Entry(record.value, linkedSetOf())
                record.chapters.filter { it.isNotBlank() }.forEach { entry.chapters += it }
                trimOwners(entry.chapters)
                entries[record.key] = entry
                changed++
            } else {
                val valueChanged = existing.value != record.value
                existing.value = record.value
                val ownersAdded = record.chapters.count { it.isNotBlank() && existing.chapters.add(it) }
                val ownersTrimmed = trimOwners(existing.chapters)
                if (valueChanged || ownersAdded > 0 || ownersTrimmed) changed++
            }
        }
        trimToLimit()
        rewriteFile()
        return changed
    }

    @Synchronized
    internal fun clearForTests() {
        entries.clear()
        pendingOwnerRecords.clear()
        backingFile = null
    }

    private fun trimOwners(chapters: MutableSet<String>): Boolean {
        var trimmed = false
        while (chapters.size > MAX_CHAPTERS_PER_ENTRY) {
            val oldest = chapters.firstOrNull() ?: break
            chapters.remove(oldest)
            trimmed = true
        }
        return trimmed
    }

    private fun trimToLimit() {
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: return
            entries.remove(oldest)
        }
    }

    private fun appendEntry(key: String, entry: Entry) {
        val file = backingFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            OutputStreamWriter(FileOutputStream(file, true), StandardCharsets.UTF_8).use { writer ->
                if (entry.chapters.isEmpty()) {
                    writer.append(encode(key)).append('\t').append(encode(entry.value)).append('\t').append('\n')
                } else {
                    entry.chapters.forEach { chapter ->
                        writer.append(encode(key)).append('\t')
                            .append(encode(entry.value)).append('\t')
                            .append(encode(chapter)).append('\n')
                    }
                }
            }
        }
    }

    private fun rewriteFile() {
        val file = backingFile ?: return
        pendingOwnerRecords.clear()
        runCatching {
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "${file.name}.tmp")
            OutputStreamWriter(FileOutputStream(temporary, false), StandardCharsets.UTF_8).use { writer ->
                entries.forEach { (key, entry) ->
                    if (entry.chapters.isEmpty()) {
                        writer.append(encode(key)).append('\t').append(encode(entry.value)).append('\t').append('\n')
                    } else {
                        entry.chapters.forEach { chapter ->
                            writer.append(encode(key)).append('\t')
                                .append(encode(entry.value)).append('\t')
                                .append(encode(chapter)).append('\n')
                        }
                    }
                }
            }
            if (!temporary.renameTo(file)) {
                temporary.copyTo(file, overwrite = true)
                temporary.delete()
            }
        }
    }

    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun decode(value: String): String? =
        runCatching { String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8) }.getOrNull()
}

internal fun translationMemoryKey(
    bookUrl: String,
    source: String,
    target: String,
    provider: String,
    promptHash: String,
    text: String,
): String {
    val identity = listOf(bookUrl, source, target, provider, promptHash, text).joinToString("\u0000")
    return MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
