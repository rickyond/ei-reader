package dev.eireader.app.features.dashboard.data

import dev.eireader.app.features.dashboard.domain.ReadingTotals
import dev.eireader.app.features.dashboard.domain.StatsRange
import dev.eireader.data.library.LibraryDao
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.ReadingSessionEntity
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

// Dashboard reading stats must come from one range read, bucketed by
// startedAt with the same [from, to) day boundaries the old SUM queries used.
class ReadingStatsRangeTest {

    private class CountingDao(
        val sessions: List<ReadingSessionEntity>,
    ) {
        var sessionsBetweenCalls = 0
        var sumCalls = 0
        var completedCalls = 0
        var rangeFrom = 0L
        var rangeTo = 0L

        val proxy: LibraryDao = Proxy.newProxyInstance(
            LibraryDao::class.java.classLoader,
            arrayOf(LibraryDao::class.java),
        ) { _, method, args ->
            when (method.name) {
                "sessionsBetween" -> {
                    sessionsBetweenCalls++
                    rangeFrom = args!![0] as Long
                    rangeTo = args[1] as Long
                    sessions.filter { it.startedAt >= rangeFrom && it.startedAt < rangeTo }
                }
                "completedBookCount" -> {
                    completedCalls++
                    3
                }
                "durationBetween" -> {
                    sumCalls++
                    throw AssertionError("Per-day SUM query used: ${method.name}")
                }
                else -> throw AssertionError("Unexpected DAO call: ${method.name}")
            }
        } as LibraryDao
    }

    private fun session(
        startedAt: Long,
        durationMs: Long,
        kind: String,
        chapterId: Long? = null,
    ) =
        ReadingSessionEntity(
            bookId = 1,
            chapterId = chapterId,
            startedAt = startedAt,
            endedAt = startedAt + durationMs,
            durationMs = durationMs,
            kind = kind,
        )

    @Test
    fun `reading stats bucket one week range by start day and kind`() = runTest {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 12, 19)
        fun startOf(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        val starts = (6 downTo 0).map { offset -> startOf(today.minusDays(offset.toLong())) }
        val todayStart = startOf(today)
        val dao = CountingDao(
            sessions = listOf(
                session(starts[0], 400, "tts"),
                session(starts[3], 50, "reading", chapterId = 10),
                session(starts[5], 300, "reading", chapterId = 10),
                session(todayStart, 7, "reading", chapterId = 10),
                session(todayStart + 3_600_000, 1_000, "reading", chapterId = 11),
                session(todayStart + 3_600_000, 2_000, "tts"),
                session(todayStart + 3_600_000, 500, "other"),
                session(startOf(today.minusDays(7)), 999, "reading"),
                session(startOf(today.plusDays(1)), 999, "reading"),
            ),
        )
        val provider = RoomDashboardDataProvider(
            library = LibraryRepository(dao.proxy),
            now = { todayStart + 12 * 3_600_000 },
        )

        val stats = provider.readingStats()

        assertEquals(1, dao.sessionsBetweenCalls)
        assertEquals(1, dao.completedCalls)
        assertEquals(0, dao.sumCalls)
        // One bounded year-range read feeds the week chart, streak and insights.
        assertEquals(startOf(today.minusDays(364)), dao.rangeFrom)
        assertEquals(startOf(today.plusDays(1)), dao.rangeTo)
        assertEquals(ReadingTotals(readMs = 1_007, listenMs = 2_000), stats.today)
        assertEquals(300, stats.yesterdayMs)
        assertEquals(listOf(400L, 0L, 0L, 50L, 0L, 300L, 3_007L), stats.weekMs)
        // Today + yesterday are active; day before yesterday is empty.
        assertEquals(2, stats.streakDays)
        assertEquals(2, stats.bestStreakDays)
        // Chapter 10: 50 + 300 + 7 = 357 ms; chapter 11: 1,000 ms -> mean 678.
        assertEquals(678L, stats.avgChapterMs ?: -1L)
        // Three reading sessions start at local midnight, so hour 0 wins
        // regardless of the local hour of the +1h session.
        assertEquals(0, stats.peakHour)
        assertEquals(3, stats.booksFinished)
        assertEquals(30, stats.monthMs.size)
        assertEquals(stats.weekMs, stats.monthMs.takeLast(7))
        // The older 999 ms session falls in the 30-day window but outside the week.
        assertEquals(stats.weekMs.sum() + 999L, stats.monthMs.sum())
    }

    @Test
    fun `reading stats with no sessions leaves insights empty`() = runTest {
        val todayStart = LocalDate.of(2026, 12, 19)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val dao = CountingDao(sessions = emptyList())
        val provider = RoomDashboardDataProvider(
            library = LibraryRepository(dao.proxy),
            now = { todayStart + 12 * 3_600_000 },
        )

        val stats = provider.readingStats()

        assertEquals(0, stats.streakDays)
        assertEquals(0, stats.bestStreakDays)
        assertEquals(null, stats.avgChapterMs)
        assertEquals(null, stats.peakHour)
        assertEquals(3, stats.booksFinished)
    }

    @Test
    fun `reading range buckets 30 days and all-time months`() = runTest {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.of(2026, 12, 19)
        fun startOf(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        val todayStart = startOf(today)
        val dao = CountingDao(
            sessions = listOf(
                session(todayStart + 1_000, 500, "reading"),
                session(todayStart + 2_000, 700, "tts"),
                session(startOf(today.minusDays(29)) + 100, 300, "reading"),
                session(startOf(today.minusDays(40)) + 100, 900, "reading"),
                session(startOf(today.minusMonths(2)) + 100, 1_100, "reading"),
                session(todayStart + 3_000, 0, "reading"),
            ),
        )
        val provider = RoomDashboardDataProvider(
            library = LibraryRepository(dao.proxy),
            now = { todayStart + 12 * 3_600_000 },
        )

        val month = provider.readingRange(StatsRange.MONTH)
        assertEquals(30, month.buckets.size)
        assertEquals(1_500L, month.totalMs)
        assertEquals(2, month.activeDays)
        assertEquals(300L, month.buckets.first())
        assertEquals(1_200L, month.buckets.last())

        val week = provider.readingRange(StatsRange.WEEK)
        assertEquals(7, week.buckets.size)
        assertEquals(1_200L, week.totalMs)
        assertEquals(1, week.activeDays)

        val all = provider.readingRange(StatsRange.ALL)
        assertEquals(3, all.buckets.size)
        assertEquals(3_500L, all.totalMs)
        assertEquals(4, all.activeDays)
    }

    @Test
    fun `longest streak finds the best historical run`() {
        val today = LocalDate.of(2026, 12, 19)
        val active = setOf(
            today,
            today.minusDays(1),
            today.minusDays(4),
            today.minusDays(5),
            today.minusDays(6),
        )
        assertEquals(3, longestStreakDays(active))
        assertEquals(0, longestStreakDays(emptySet()))
        assertEquals(1, longestStreakDays(setOf(today)))
    }

    @Test
    fun `streak counts consecutive active days and keeps an open today alive`() {
        val today = LocalDate.of(2026, 12, 19)
        val three = setOf(today, today.minusDays(1), today.minusDays(2))
        assertEquals(3, readingStreakDays(three, today))
        // Nothing logged yet today: yesterday's chain still counts.
        assertEquals(2, readingStreakDays(setOf(today.minusDays(1), today.minusDays(2)), today))
        // A gap before yesterday does not extend yesterday's chain.
        assertEquals(1, readingStreakDays(setOf(today.minusDays(1), today.minusDays(3)), today))
        // Only older days: no current streak.
        assertEquals(0, readingStreakDays(setOf(today.minusDays(2)), today))
        // Capped at the bounded window.
        val all = (0..400L).map { today.minusDays(it) }.toSet()
        assertEquals(365, readingStreakDays(all, today))
    }

    @Test
    fun `time-left estimate averages reading sessions per chapter`() {
        fun session(chapterId: Long?, durationMs: Long, kind: String = "reading") =
            ReadingSessionEntity(
                bookId = 1,
                chapterId = chapterId,
                startedAt = 0,
                endedAt = 0,
                durationMs = durationMs,
                kind = kind,
            )
        val sessions = listOf(
            session(10, 60_000),
            session(10, 60_000),
            session(11, 240_000),
            session(null, 999_000),
            session(12, 999_000, kind = "tts"),
        )
        // (120_000 + 240_000) / 2 = 180_000 per chapter, 3 chapters left.
        assertEquals(540_000L, estimateTimeLeftMs(10, 7, sessions) ?: -1L)
        // Finished book or no reading sample: no estimate.
        assertEquals(-1L, estimateTimeLeftMs(10, 10, sessions) ?: -1L)
        assertEquals(-1L, estimateTimeLeftMs(10, 7, emptyList()) ?: -1L)
    }
}
