package dev.eireader.app.features.translation.data

import dev.eireader.translator.TokenUsage
import java.io.File
import java.nio.charset.StandardCharsets

/** One book has one row whether it was opened from the library key or a raw URL. */
private fun usageKey(bookUrl: String): String {
    val trimmed = bookUrl.trim()
    return if (trimmed.isEmpty()) "" else dev.eireader.data.library.bookKeyUrl(trimmed)
}

/** Tokens one book's translations have cost, as the endpoints reported them. */
data class BookTokenUsage(
    val promptTokens: Long = 0,
    val completionTokens: Long = 0,
    val requests: Int = 0,
    val updatedAt: Long = 0,
) {
    val total: Long get() = promptTokens + completionTokens

    internal fun plus(usage: TokenUsage, at: Long): BookTokenUsage = BookTokenUsage(
        promptTokens = promptTokens + usage.promptTokens,
        completionTokens = completionTokens + usage.completionTokens,
        requests = requests + 1,
        updatedAt = at,
    )

    internal fun plus(other: BookTokenUsage): BookTokenUsage = BookTokenUsage(
        promptTokens = promptTokens + other.promptTokens,
        completionTokens = completionTokens + other.completionTokens,
        requests = requests + other.requests,
        updatedAt = maxOf(updatedAt, other.updatedAt),
    )
}

/**
 * Bounded on-device token meter. Only OpenAI-style endpoints report usage, so a
 * book translated by the free providers simply keeps no row; nothing is
 * estimated. It lives in its own file because it is diagnostic data, not user
 * settings: backup/restore may drop it without losing anything restorable.
 */
object TranslationUsageStore {
    /** One row per book; beyond this the least recently used book goes. */
    private const val MAX_BOOKS = 200

    private val rows = LinkedHashMap<String, BookTokenUsage>()
    private var backingFile: File? = null

    @Synchronized
    fun initialize(file: File) {
        if (backingFile != null) return
        backingFile = file
        if (!file.isFile) return
        runCatching {
            file.forEachLine(StandardCharsets.UTF_8) { line ->
                val fields = line.split('\t')
                if (fields.size < 5) return@forEachLine
                val book = fields[0].trim()
                if (book.isEmpty()) return@forEachLine
                rows[book] = BookTokenUsage(
                    promptTokens = fields[1].toLongOrNull() ?: 0,
                    completionTokens = fields[2].toLongOrNull() ?: 0,
                    requests = fields[3].toIntOrNull() ?: 0,
                    updatedAt = fields[4].toLongOrNull() ?: 0,
                )
            }
        }
        trim()
    }

    /** Called from the translation worker; a blank book or a zero report is ignored. */
    @Synchronized
    fun record(bookUrl: String, usage: TokenUsage, now: Long = System.currentTimeMillis()) {
        val book = usageKey(bookUrl)
        if (book.isEmpty() || usage.total <= 0) return
        val current = rows.remove(book) ?: BookTokenUsage()
        rows[book] = current.plus(usage, now)
        trim()
        persist()
    }

    @Synchronized
    fun forBook(bookUrl: String): BookTokenUsage? = rows[usageKey(bookUrl)]

    @Synchronized
    fun total(): BookTokenUsage =
        rows.values.fold(BookTokenUsage()) { sum, row -> sum.plus(row) }

    @Synchronized
    fun books(): Int = rows.size

    @Synchronized
    fun clear() {
        rows.clear()
        persist()
    }

    /** Test seam: forget the file and rows between cases. */
    internal fun resetForTests() {
        synchronized(this) {
            rows.clear()
            backingFile = null
        }
    }

    private fun trim() {
        while (rows.size > MAX_BOOKS) {
            rows.remove(rows.keys.first())
        }
    }

    private fun persist() {
        val file = backingFile ?: return
        val text = buildString {
            for ((book, row) in rows) {
                // A book url never contains a tab, but never write one if it does.
                append(book.replace('\t', ' ').replace('\n', ' '))
                append('\t').append(row.promptTokens)
                append('\t').append(row.completionTokens)
                append('\t').append(row.requests)
                append('\t').append(row.updatedAt)
                append('\n')
            }
        }
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text, StandardCharsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(text, StandardCharsets.UTF_8)
                tmp.delete()
            }
        }
    }
}
