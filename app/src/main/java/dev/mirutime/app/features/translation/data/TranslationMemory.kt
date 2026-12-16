package dev.mirutime.app.features.translation.data

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** One stored block for the management screen; the key is a hash, not text. */
data class MemoryRecord(
    val key: String,
    val value: String,
    val chapters: List<String>,
    val book: String = "",
)

/** Small bounded, on-device block memory shared by chapters of the same book. */
object TranslationMemory {
    private const val MAX_ENTRIES = 5_000

    /**
     * One book cannot fill the whole store: a 5 000-block book used to evict
     * every other book's rows. Its own oldest rows go first instead.
     */
    internal const val MAX_PER_BOOK = 3_000
    private const val MAX_CHAPTERS_PER_ENTRY = 8

    private data class Entry(var value: String, val book: String, val chapters: MutableSet<String>)

    private val entries = LinkedHashMap<String, Entry>(MAX_ENTRIES, 0.75f, true)
    private val pendingOwnerRecords = linkedSetOf<Pair<String, String>>()
    private var backingFile: File? = null

    // Every disk write runs on one background thread. The reader asks for a
    // block from the main thread, and rewriting 5 000 rows there is exactly the
    // jank this store must not cause; the map stays authoritative.
    private val writer = Executors.newSingleThreadExecutor { task ->
        Thread(task, "translation-memory-writer").apply { isDaemon = true }
    }
    // Bumped by clearAll(): a write queued before the wipe must not resurrect
    // the deleted file.
    private var writeEpoch = 0

    private fun scheduleWrite(block: () -> Unit) {
        val epoch = writeEpoch
        runCatching {
            writer.execute {
                synchronized(this@TranslationMemory) {
                    if (epoch == writeEpoch) block()
                }
            }
        }
    }

    /** Waits for queued writes; tests and shutdown only. */
    internal fun flushWrites() {
        runCatching { writer.submit {}.get(5, TimeUnit.SECONDS) }
    }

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
                // Files written before the per-book cap carry only three fields.
                val book = fields.getOrNull(3)?.let(::decode).orEmpty()
                val entry = entries.getOrPut(key) { Entry(value, book, linkedSetOf()) }
                if (chapter.isNotBlank()) entry.chapters += chapter
            }
        }
        var ownersTrimmed = false
        entries.values.forEach { if (trimOwners(it.chapters)) ownersTrimmed = true }
        trimBooks()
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
        // Resolve the rows now (the map may change before the write runs) and
        // hand the bytes to the background writer.
        val rows = pending.mapNotNull { (key, chapter) ->
            val entry = entries[key] ?: return@mapNotNull null
            Triple(key, chapter, entry)
        }
        if (rows.isEmpty()) return
        scheduleWrite {
            runCatching {
                file.parentFile?.mkdirs()
                OutputStreamWriter(FileOutputStream(file, true), StandardCharsets.UTF_8).use { writer ->
                    rows.forEach { (key, chapter, entry) ->
                        writeRows(writer, key, entry.value, listOf(chapter), entry.book)
                    }
                }
            }
        }
    }

    @Synchronized
    fun put(key: String, value: String, chapterUrl: String, bookUrl: String = "") {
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
        entries[key] = Entry(
            value = value,
            book = bookUrl,
            chapters = linkedSetOf<String>().apply { if (chapterUrl.isNotBlank()) add(chapterUrl) },
        )
        // The per-book cap is checked only for a new row; an update cannot grow
        // the book.
        val trimmedBook = trimBooks()
        val exceededLimit = entries.size > MAX_ENTRIES
        trimToLimit()
        if (exceededLimit || trimmedBook) {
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
        MemoryRecord(
            key = key,
            value = entry.value,
            chapters = entry.chapters.toList(),
            book = entry.book,
        )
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
        // Queued writes belong to the wiped store; unlinking is cheap, so it
        // stays here and runs after any write that already passed the epoch check.
        writeEpoch++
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
                val entry = Entry(record.value, record.book, linkedSetOf())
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
        trimBooks()
        trimToLimit()
        rewriteFile()
        return changed
    }

    /**
     * Drops the store between tests. Writes are asynchronous, so this waits for
     * them first: a reload right after must see the rows the test just wrote.
     */
    internal fun clearForTests() {
        flushWrites()
        synchronized(this) {
            entries.clear()
            pendingOwnerRecords.clear()
            backingFile = null
        }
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

    /**
     * Evicts the oldest rows of any book above [MAX_PER_BOOK], in LRU order, so
     * the newest translations of the book being read survive. Returns whether
     * anything was dropped.
     */
    private fun trimBooks(): Boolean {
        if (entries.isEmpty()) return false
        val counts = HashMap<String, Int>()
        entries.values.forEach { entry ->
            if (entry.book.isNotBlank()) counts[entry.book] = (counts[entry.book] ?: 0) + 1
        }
        if (counts.none { it.value > MAX_PER_BOOK }) return false
        // Collect first: `entries[key]` would count as an access and reorder the
        // LRU map under the iterator.
        val dropped = mutableListOf<String>()
        entries.forEach { (key, entry) ->
            val count = counts[entry.book] ?: return@forEach
            if (count > MAX_PER_BOOK) {
                dropped += key
                counts[entry.book] = count - 1
            }
        }
        dropped.forEach(entries::remove)
        return dropped.isNotEmpty()
    }

    private fun trimToLimit() {
        while (entries.size > MAX_ENTRIES) {
            val oldest = entries.keys.firstOrNull() ?: return
            entries.remove(oldest)
        }
    }

    private fun writeRows(
        writer: Appendable,
        key: String,
        value: String,
        chapters: Collection<String>,
        book: String,
    ) {
        if (chapters.isEmpty()) {
            writer.append(encode(key)).append('\t')
                .append(encode(value)).append('\t')
                .append('\t').append(encode(book)).append('\n')
            return
        }
        chapters.forEach { chapter ->
            writer.append(encode(key)).append('\t')
                .append(encode(value)).append('\t')
                .append(encode(chapter)).append('\t')
                .append(encode(book)).append('\n')
        }
    }

    private fun appendEntry(key: String, entry: Entry) {
        val file = backingFile ?: return
        // Snapshot the row now; the map keeps moving while the write waits its turn.
        val value = entry.value
        val chapters = entry.chapters.toList()
        val book = entry.book
        scheduleWrite {
            runCatching {
                file.parentFile?.mkdirs()
                OutputStreamWriter(FileOutputStream(file, true), StandardCharsets.UTF_8).use { writer ->
                    writeRows(writer, key, value, chapters, book)
                }
            }
        }
    }

    private fun rewriteFile() {
        val file = backingFile ?: return
        pendingOwnerRecords.clear()
        scheduleWrite {
            runCatching {
                writeSnapshot(file)
            }
        }
    }

    /** Full rewrite; runs on the writer thread so 5 000 rows never block a caller. */
    private fun writeSnapshot(file: File) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        OutputStreamWriter(FileOutputStream(temporary, false), StandardCharsets.UTF_8).use { writer ->
            entries.forEach { (key, entry) ->
                writeRows(writer, key, entry.value, entry.chapters, entry.book)
            }
        }
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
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
