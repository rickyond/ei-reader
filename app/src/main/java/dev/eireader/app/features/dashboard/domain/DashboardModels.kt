package dev.eireader.app.features.dashboard.domain

import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.data.library.libraryBookKey

// Dashboard UI models. Chapter-level reading lives behind ReaderDataProvider;
// these are the dashboard's read-only view of it.
data class DashboardBook(
    val bookUrl: String,
    val title: String,
    // Persisted/cold-start translation for the active language pair; null
    // falls back to [title] in the row/rail composables.
    val translatedTitle: String? = null,
    val source: String,
    // Raw installId; [source] may synthesize a host for legacy rows.
    val installId: String = "",
    // Plugin display name; falls back to the install id.
    val sourceLabel: String = source,
    val author: String,
    val rating: Float,
    val totalChapters: Int,
    val readChapters: Int,
    val updatedLabel: String,
    val hasNewChapters: Boolean,
    val coverUrl: String? = null,
    val contentType: ContentType = ContentType.Novel,
    // Rough time to finish the rest of the book at the reader's own pace,
    // computed from recent reading sessions; null when there is no sample.
    val estimatedLeftMs: Long? = null,
) {
    // Derived from the counters, never from the (English) fixture label:
    // the UI localizes "Ch. N" itself.
    val isFinished: Boolean get() = totalChapters > 0 && readChapters >= totalChapters
    val nextChapter: Int get() = (readChapters + 1).coerceAtMost(totalChapters.coerceAtLeast(1))
    val progress: Float get() = readChapters.toFloat() / totalChapters.coerceAtLeast(1)
    val percent: Int get() = (progress * 100).toInt().coerceIn(0, 100)
    val chaptersLeft: Int get() = (totalChapters - readChapters).coerceAtLeast(0)
    val bookKey: String = libraryBookKey(installId, bookUrl)
}

data class ReadingTotals(
    val readMs: Long,
    val listenMs: Long,
) {
    val totalMs: Long get() = readMs + listenMs
}

// Time statistics behind the dashboard's top panel. weekMs is the last 7
// days, oldest first, today LAST (its total equals today.totalMs).
data class ReadingStats(
    val today: ReadingTotals,
    val yesterdayMs: Long,
    val weekMs: List<Long>,
    // Consecutive active days ending today (or yesterday while today is still
    // open). Capped at the 365-day range read.
    val streakDays: Int = 0,
    // Longest active-day run inside the same 365-day range.
    val bestStreakDays: Int = 0,
    // Average reading time per chapter (not listening) inside the range.
    val avgChapterMs: Long? = null,
    // Most frequent local start hour (0..23) of reading sessions; null when
    // there is no reading sample.
    val peakHour: Int? = null,
    // Library books with every chapter marked read.
    val booksFinished: Int = 0,
    // Last 30 days oldest first, today LAST (used by the stats heatmap).
    val monthMs: List<Long> = emptyList(),
)

// Stats drill-in time ranges: fixed daily windows for week/month, monthly
// buckets across the whole session history for ALL.
enum class StatsRange { WEEK, MONTH, ALL }

data class ReadingRangeStats(
    // Oldest first, current bucket last. Daily for WEEK/MONTH, monthly for ALL.
    val buckets: List<Long>,
    val totalMs: Long,
    val activeDays: Int,
)

data class UpdateItem(
    val book: DashboardBook,
    val newChapters: Int,
)

data class HistoryEntry(
    val book: DashboardBook,
    // Chapter that was open in this session (not the book's current progress).
    val chapter: Int,
    val readLabel: String,
)
