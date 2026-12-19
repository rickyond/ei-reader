package dev.eireader.app.features.dashboard.data

import dev.eireader.app.features.dashboard.domain.ReadingTotals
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
                "durationBetween" -> {
                    sumCalls++
                    throw AssertionError("Per-day SUM query used: ${method.name}")
                }
                else -> throw AssertionError("Unexpected DAO call: ${method.name}")
            }
        } as LibraryDao
    }

    private fun session(startedAt: Long, durationMs: Long, kind: String) =
        ReadingSessionEntity(
            bookId = 1,
            chapterId = null,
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
                session(starts[3], 50, "reading"),
                session(starts[5], 300, "reading"),
                session(todayStart, 7, "reading"),
                session(todayStart + 3_600_000, 1_000, "reading"),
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
        assertEquals(0, dao.sumCalls)
        assertEquals(startOf(today.minusDays(6)), dao.rangeFrom)
        assertEquals(startOf(today.plusDays(1)), dao.rangeTo)
        assertEquals(ReadingTotals(readMs = 1_007, listenMs = 2_000), stats.today)
        assertEquals(300, stats.yesterdayMs)
        assertEquals(listOf(400L, 0L, 0L, 50L, 0L, 300L, 3_007L), stats.weekMs)
    }
}
