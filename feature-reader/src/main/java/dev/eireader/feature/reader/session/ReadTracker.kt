package dev.eireader.feature.reader.session

import dev.eireader.feature.reader.api.ReaderContentSource

class ReadTracker(private val content: ReaderContentSource) {
    private val marked = mutableSetOf<String>()

    suspend fun markFinished(bookUrl: String, chapterIndex: Int) {
        if (marked.add("$bookUrl#$chapterIndex")) {
            content.markRead(bookUrl, chapterIndex, true)
        }
    }
}
