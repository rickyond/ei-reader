package dev.mirutime.app.features.translation.data

import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Books whose whole-book translation was requested and has not finished.
 *
 * The controller queue is memory-only, so a pass dies with the process. This
 * file keeps one URL per line and is replayed on the next launch, which is what
 * makes "translate the whole book, resume later" honest.
 */
object BookTranslationJobs {
    private val requested = linkedSetOf<String>()
    private val activeState = MutableStateFlow<Set<String>>(emptySet())
    private var backingFile: File? = null

    /** Books with a pending or running pass; the book page shows the tile as active. */
    val active: StateFlow<Set<String>> = activeState.asStateFlow()

    @Synchronized
    fun initialize(file: File) {
        if (backingFile != null) return
        backingFile = file
        if (file.isFile) {
            runCatching {
                file.forEachLine(StandardCharsets.UTF_8) { line ->
                    val url = decode(line.trim())
                    if (!url.isNullOrBlank()) requested += url
                }
            }
        }
        publish()
    }

    @Synchronized
    fun books(): List<String> = requested.toList()

    @Synchronized
    fun markRequested(bookUrl: String) {
        if (bookUrl.isBlank() || !requested.add(bookUrl)) return
        write()
        publish()
    }

    /** Only clears a stored request: a running pass is cancelled by its owner. */
    @Synchronized
    fun clear(bookUrl: String) {
        if (!requested.remove(bookUrl)) return
        write()
        publish()
    }

    internal fun clearForTests() {
        synchronized(this) {
            requested.clear()
            backingFile = null
        }
        publish()
    }

    private fun publish() {
        activeState.value = requested.toSet()
    }

    private fun write() {
        val file = backingFile ?: return
        // Atomic publish: a kill mid-write must not leave a half list that the
        // next launch decodes as "no pending books".
        runCatching {
            file.parentFile?.mkdirs()
            val text = requested.joinToString("\n", postfix = "\n") { encode(it) }
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text, StandardCharsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(text, StandardCharsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun encode(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun decode(value: String): String? =
        runCatching { String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8) }.getOrNull()
}
