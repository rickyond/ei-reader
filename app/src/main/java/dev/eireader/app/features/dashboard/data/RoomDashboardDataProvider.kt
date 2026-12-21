package dev.eireader.app.features.dashboard.data

import dev.eireader.app.features.dashboard.domain.DashboardBook
import dev.eireader.app.features.dashboard.domain.HistoryEntry
import dev.eireader.app.features.dashboard.domain.ReadingRangeStats
import dev.eireader.app.features.dashboard.domain.ReadingStats
import dev.eireader.app.features.dashboard.domain.ReadingTotals
import dev.eireader.app.features.dashboard.domain.StatsRange
import dev.eireader.app.features.dashboard.domain.UpdateItem
import dev.eireader.app.features.library.data.BookCoverStore
import dev.eireader.app.features.library.data.loadTranslatedTitles
import dev.eireader.app.features.library.data.resolveStoredCover
import dev.eireader.app.core.jsonStringField
import dev.eireader.app.core.relativeTimeLabel
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.translation.data.MetadataTranslationStore
import dev.eireader.app.features.translation.data.RoomMetadataTranslationStore
import dev.eireader.app.features.translation.data.TitleSurface
import dev.eireader.data.library.BookCoverEntity
import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.BookReadStats
import dev.eireader.data.library.LibraryRepository
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Dashboard/history view over the Room library. Reading-time samples and
// update detection do not have tables yet: stats stay at zero and updates are
// empty until those stores land.
class RoomDashboardDataProvider(
    private val library: LibraryRepository,
    // Same precedence as Library/Book: local cover file, stored remote URL,
    // then the legacy books.coverUrl. Null keeps previews/tests compiling.
    private val coverStore: BookCoverStore? = null,
    private val translations: MetadataTranslationStore? =
        RoomMetadataTranslationStore(library),
    private val now: () -> Long = System::currentTimeMillis,
    private val sourceName: (String) -> String = { it },
    private val locale: () -> Locale = { Locale.getDefault() },
) : DashboardDataProvider {
    override suspend fun libraryBookCount(): Int = library.libraryBookCount()

    override suspend fun readingStats(): ReadingStats {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        fun startOf(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        // One range read for the week chart and the streak (same bucket rule as
        // durationBetween's [from, to)). Streak covers at most a year so the
        // read stays bounded on old installs.
        val firstWeekDay = today.minusDays(6)
        val firstStreakDay = today.minusDays(StreakWindowDays - 1)
        val firstMonthDay = today.minusDays(29)
        val weekBounds = LongArray(8) { index -> startOf(firstWeekDay.plusDays(index.toLong())) }
        val monthBounds = LongArray(31) { index -> startOf(firstMonthDay.plusDays(index.toLong())) }
        val readByDay = LongArray(7)
        val listenByDay = LongArray(7)
        val monthByDay = LongArray(30)
        val activeDays = mutableSetOf<LocalDate>()
        val chapterDurations = mutableMapOf<Long, Long>()
        val readingByHour = IntArray(24)
        library.sessionsBetween(startOf(firstStreakDay), startOf(today.plusDays(1))).forEach { session ->
            if (session.durationMs <= 0L || session.kind !in SessionKinds) return@forEach
            val startedAt = session.startedAt
            val started = Instant.ofEpochMilli(startedAt).atZone(zone)
            activeDays += started.toLocalDate()
            if (session.kind == "reading") {
                readingByHour[started.hour]++
                session.chapterId?.let { chapterId ->
                    chapterDurations[chapterId] =
                        (chapterDurations[chapterId] ?: 0L) + session.durationMs
                }
            }
            if (startedAt >= monthBounds[0] && startedAt < monthBounds[30]) {
                var monthDay = 29
                while (monthDay > 0 && startedAt < monthBounds[monthDay]) monthDay--
                monthByDay[monthDay] += session.durationMs
            }
            // Older than the week chart: only the streak and insights matter.
            if (startedAt < weekBounds[0] || startedAt >= weekBounds[7]) return@forEach
            var day = 6
            while (day > 0 && startedAt < weekBounds[day]) day--
            when (session.kind) {
                "reading" -> readByDay[day] += session.durationMs
                "tts" -> listenByDay[day] += session.durationMs
            }
        }
        var peakHour: Int? = null
        var peakCount = 0
        for (hour in 0..23) {
            if (readingByHour[hour] > peakCount) {
                peakCount = readingByHour[hour]
                peakHour = hour
            }
        }
        val avgChapterMs = chapterDurations.values
            .takeIf { it.isNotEmpty() }
            ?.let { values -> values.sum() / values.size }
        return ReadingStats(
            today = ReadingTotals(readMs = readByDay[6], listenMs = listenByDay[6]),
            yesterdayMs = readByDay[5] + listenByDay[5],
            weekMs = (0..6).map { readByDay[it] + listenByDay[it] },
            streakDays = readingStreakDays(activeDays, today, StreakWindowDays),
            bestStreakDays = longestStreakDays(activeDays),
            avgChapterMs = avgChapterMs,
            peakHour = peakHour,
            booksFinished = library.completedBookCount(),
            monthMs = (0..29).map { monthByDay[it] },
        )
    }

    override suspend fun readingRange(range: StatsRange): ReadingRangeStats {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now()).atZone(zone).toLocalDate()
        fun startOf(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayAfterToday = startOf(today.plusDays(1))
        if (range == StatsRange.ALL) {
            // Every session since the start of time, grouped into calendar
            // months from the first active month through the current one.
            val sessions = library.sessionsBetween(0L, dayAfterToday)
                .filter { it.durationMs > 0L && it.kind in SessionKinds }
            if (sessions.isEmpty()) return ReadingRangeStats(emptyList(), 0L, 0)
            val dates = sessions.map {
                Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()
            }
            val firstMonth = dates.min().withDayOfMonth(1)
            val currentMonth = today.withDayOfMonth(1)
            val months = generateSequence(firstMonth) { month ->
                month.plusMonths(1).takeIf { !it.isAfter(currentMonth) }
            }.toList()
            val index = months.withIndex().associate { it.value to it.index }
            val monthly = LongArray(months.size)
            sessions.forEachIndexed { i, session ->
                index[dates[i].withDayOfMonth(1)]?.let { monthly[it] += session.durationMs }
            }
            return ReadingRangeStats(
                buckets = monthly.toList(),
                totalMs = monthly.sum(),
                activeDays = dates.toSet().size,
            )
        }
        val days = if (range == StatsRange.WEEK) 7 else 30
        val firstDay = today.minusDays(days - 1L)
        val bounds = LongArray(days + 1) { i -> startOf(firstDay.plusDays(i.toLong())) }
        val daily = LongArray(days)
        val activeDays = mutableSetOf<LocalDate>()
        library.sessionsBetween(bounds[0], bounds[days]).forEach { session ->
            if (session.durationMs <= 0L || session.kind !in SessionKinds) return@forEach
            val startedAt = session.startedAt
            activeDays += Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate()
            var day = days - 1
            while (day > 0 && startedAt < bounds[day]) day--
            daily[day] += session.durationMs
        }
        return ReadingRangeStats(
            buckets = daily.toList(),
            totalMs = daily.sum(),
            activeDays = activeDays.size,
        )
    }

    override suspend fun continueReading(): DashboardBook? {
        val timestamp = now()
        val row = library.history(1).firstOrNull() ?: return null
        val batch = batch(listOf(row), TitleSurface.Library)
        val book = row.toDashboardBook(timestamp, batch)
        val sessions = library.sessions(row.bookId, EstimateSessionLimit)
        return book.copy(
            estimatedLeftMs = estimateTimeLeftMs(book.totalChapters, book.readChapters, sessions),
        )
    }

    override suspend fun nextUp(): List<DashboardBook> {
        val timestamp = now()
        // SQL returns only the unfinished candidates (LIMIT 4); batch stats
        // supply the exact counters for those rows.
        val rows = library.unfinishedLibraryBooks(4)
        if (rows.isEmpty()) return emptyList()
        val batch = batch(rows, TitleSurface.Library)
        return rows.map { it.toDashboardBook(timestamp, batch) }
            .distinctBy { it.bookKey }
    }

    override suspend fun updates(): List<UpdateItem> {
        val timestamp = now()
        val rows = library.booksWithUpdates()
        if (rows.isEmpty()) return emptyList()
        val batch = batch(rows, TitleSurface.Library)
        return rows.map { row ->
            UpdateItem(
                book = row.toDashboardBook(timestamp, batch),
                newChapters = row.newChapters,
            )
        }
    }

    override suspend fun history(limit: Int): List<HistoryEntry> {
        val timestamp = now()
        val rows = library.history(limit)
        if (rows.isEmpty()) return emptyList()
        val batch = batch(rows, TitleSurface.History)
        return rows.map { it.toHistoryEntry(timestamp, batch) }
    }

    override suspend fun fullHistory(): List<HistoryEntry> {
        val timestamp = now()
        // A real cap: the History screen is a list, and an unbounded read grows
        // with the library. 500 covers any practical history.
        val rows = library.history(MaxHistoryRows)
        if (rows.isEmpty()) return emptyList()
        val batch = batch(rows, TitleSurface.History)
        return rows.map { it.toHistoryEntry(timestamp, batch) }
    }

    override suspend fun deleteHistory(bookUrls: List<String>) {
        if (bookUrls.isEmpty()) return
        val ids = library.bookIdsByUrls(bookUrls).values.toList()
        if (ids.isNotEmpty()) library.deleteHistory(ids)
    }

    override suspend fun clearHistory() = library.clearHistory()

    private data class DashboardBatch(
        val stats: Map<Long, BookReadStats>,
        val covers: Map<Long, BookCoverEntity>,
        val translatedTitles: Map<Long, String>,
    )

    private suspend fun batch(rows: List<BookEntity>, surface: TitleSurface): DashboardBatch = DashboardBatch(
        // Only the visible/history rows need counters; never scan every
        // chapter on the dashboard. The repository chunks ids below 999.
        stats = library.readChapterStatsFor(rows.map { it.bookId }),
        covers = library.bookCoversFor(rows.map { it.bookId }),
        translatedTitles = loadTranslatedTitles(rows, translations, surface),
    )

    private fun BookEntity.toDashboardBook(
        timestamp: Long,
        batch: DashboardBatch,
    ): DashboardBook {
        val readCount = batch.stats[bookId]?.readCount ?: 0
        return DashboardBook(
            bookUrl = bookUrl,
            title = title,
            translatedTitle = batch.translatedTitles[bookId],
            source = installId.ifBlank { hostOf(bookUrl) },
            installId = installId,
            sourceLabel = jsonStringField(extrasJson, "opdsCatalogName")
                ?: sourceName(installId.ifBlank { hostOf(bookUrl) }),
            author = authorRaw.ifBlank { author },
            rating = rating.toFloat(),
            totalChapters = totalChapters,
            readChapters = readCount,
            updatedLabel = relativeLabel(updatedAt, timestamp),
            hasNewChapters = newChapters > 0,
            coverUrl = dashboardCoverUrl(coverStore, bookId, batch.covers[bookId], coverUrl),
            contentType = runCatching { ContentType.valueOf(contentType) }
                .getOrDefault(ContentType.Novel),
        )
    }

    private fun BookEntity.toHistoryEntry(
        timestamp: Long,
        batch: DashboardBatch,
    ): HistoryEntry = HistoryEntry(
        book = toDashboardBook(timestamp, batch),
        chapter = lastChapterIndex ?: 0,
        readLabel = lastReadAt?.let { relativeLabel(it, timestamp) }.orEmpty(),
    )

    private fun relativeLabel(at: Long, timestamp: Long): String =
        relativeTimeLabel(at, timestamp, locale())
}

// Dashboard share of the one cover precedence; a seam for JVM tests without
// a Room database (local file, then remote row, then legacy coverUrl).
internal fun dashboardCoverUrl(
    coverStore: BookCoverStore?,
    bookId: Long,
    cover: BookCoverEntity?,
    fallback: String?,
): String? = resolveStoredCover(coverStore, bookId, cover, fallback)

private fun hostOf(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrNull().orEmpty()

/** Upper bound for the full History screen; see [RoomDashboardDataProvider.fullHistory]. */
private const val MaxHistoryRows = 500

private const val StreakWindowDays = 365L
private const val EstimateSessionLimit = 50
private val SessionKinds = setOf("reading", "tts")

// Streak = consecutive active days ending today; while today is still open, a
// chain ending yesterday keeps counting until the day ends.
internal fun readingStreakDays(
    activeDays: Set<LocalDate>,
    today: LocalDate,
    windowDays: Long = StreakWindowDays,
): Int {
    var cursor = when {
        today in activeDays -> today
        today.minusDays(1) in activeDays -> today.minusDays(1)
        else -> return 0
    }
    val floor = today.minusDays(windowDays - 1)
    var count = 0
    while (cursor >= floor && cursor in activeDays) {
        count++
        cursor = cursor.minusDays(1)
    }
    return count
}

// Longest run of consecutive active days in the read window.
internal fun longestStreakDays(activeDays: Set<LocalDate>): Int {
    if (activeDays.isEmpty()) return 0
    val days = activeDays.sorted()
    var best = 1
    var run = 1
    for (index in 1 until days.size) {
        run = if (days[index] == days[index - 1].plusDays(1)) run + 1 else 1
        if (run > best) best = run
    }
    return best
}

// Average time per chapter from recent reading sessions x chapters left.
internal fun estimateTimeLeftMs(
    totalChapters: Int,
    readChapters: Int,
    sessions: List<dev.eireader.data.library.ReadingSessionEntity>,
): Long? {
    val remaining = (totalChapters - readChapters).coerceAtLeast(0)
    if (remaining == 0 || totalChapters <= 0) return null
    val perChapter = sessions
        .asSequence()
        .filter { it.kind == "reading" && it.durationMs > 0L && it.chapterId != null }
        .groupBy { it.chapterId }
        .values
        .map { list -> list.sumOf { it.durationMs } }
    if (perChapter.isEmpty()) return null
    val average = perChapter.sum() / perChapter.size
    if (average <= 0L) return null
    return average * remaining
}
