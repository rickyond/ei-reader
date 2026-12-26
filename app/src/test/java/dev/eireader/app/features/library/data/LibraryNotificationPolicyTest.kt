package dev.eireader.app.features.library.data

import dev.eireader.app.features.library.domain.LibraryRunFilter
import dev.eireader.app.features.library.domain.LibraryRunRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryNotificationPolicyTest {
    @Test
    fun `quiet window wraps midnight and equal bounds disable it`() {
        assertTrue(isQuietHour(22, start = 22, end = 7))
        assertTrue(isQuietHour(23, start = 22, end = 7))
        assertTrue(isQuietHour(2, start = 22, end = 7))
        assertFalse(isQuietHour(7, start = 22, end = 7))
        assertFalse(isQuietHour(12, start = 22, end = 7))
        assertTrue(isQuietHour(12, start = 9, end = 17))
        assertFalse(isQuietHour(8, start = 9, end = 17))
        assertFalse(isQuietHour(12, start = 8, end = 8))
    }

    @Test
    fun `quiet hours suppress every notification kind inside the window`() {
        for (kind in UpdateNotificationKind.entries) {
            assertEquals(
                UpdateNotificationAction.Suppress,
                decideUpdateNotification(
                    kind = kind,
                    hour = 23,
                    errorsOnly = false,
                    quietHours = true,
                    quietStart = 22,
                    quietEnd = 7,
                    dailyDigest = false,
                    digestAlreadyPostedToday = false,
                ),
            )
            assertEquals(
                UpdateNotificationAction.Post,
                decideUpdateNotification(
                    kind = UpdateNotificationKind.Failure,
                    hour = 12,
                    errorsOnly = false,
                    quietHours = true,
                    quietStart = 22,
                    quietEnd = 7,
                    dailyDigest = false,
                    digestAlreadyPostedToday = false,
                ),
            )
        }
    }

    @Test
    fun `errors only drops successful results but keeps failures and challenges`() {
        fun decide(kind: UpdateNotificationKind) = decideUpdateNotification(
            kind = kind,
            hour = 12,
            errorsOnly = true,
            quietHours = false,
            quietStart = 22,
            quietEnd = 7,
            dailyDigest = false,
            digestAlreadyPostedToday = false,
        )

        assertEquals(UpdateNotificationAction.Suppress, decide(UpdateNotificationKind.Result))
        assertEquals(UpdateNotificationAction.Post, decide(UpdateNotificationKind.Failure))
        assertEquals(UpdateNotificationAction.Post, decide(UpdateNotificationKind.Challenge))
    }

    @Test
    fun `quiet hours defer successful results to the digest but suppress alerts`() {
        fun decide(kind: UpdateNotificationKind, dailyDigest: Boolean) = decideUpdateNotification(
            kind = kind,
            hour = 23,
            errorsOnly = false,
            quietHours = true,
            quietStart = 22,
            quietEnd = 7,
            dailyDigest = dailyDigest,
            digestAlreadyPostedToday = false,
        )

        assertEquals(
            UpdateNotificationAction.Accumulate,
            decide(UpdateNotificationKind.Result, dailyDigest = true),
        )
        assertEquals(
            UpdateNotificationAction.Suppress,
            decide(UpdateNotificationKind.Challenge, dailyDigest = true),
        )
        assertEquals(
            UpdateNotificationAction.Suppress,
            decide(UpdateNotificationKind.Failure, dailyDigest = true),
        )
        assertEquals(
            UpdateNotificationAction.Suppress,
            decide(UpdateNotificationKind.Result, dailyDigest = false),
        )
    }

    @Test
    fun `errors only keeps digest results silent`() {
        assertEquals(
            UpdateNotificationAction.Suppress,
            decideUpdateNotification(
                kind = UpdateNotificationKind.Result,
                hour = 12,
                errorsOnly = true,
                quietHours = false,
                quietStart = 22,
                quietEnd = 7,
                dailyDigest = true,
                digestAlreadyPostedToday = false,
            ),
        )
    }

    @Test
    fun `digest flush delay waits for hour, quiet end, or fires now when due`() {
        val zone = java.time.ZoneId.of("UTC")
        fun at(hour: Int, minute: Int, day: Int = 25): Long =
            java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)
                .toInstant().toEpochMilli()
        fun delay(
            now: Long,
            hour: Int,
            postedToday: Boolean = false,
            quietHours: Boolean = false,
            quietStart: Int = 22,
            quietEnd: Int = 7,
        ) = digestFlushDelayMillis(
            now = now,
            hour = hour,
            postedToday = postedToday,
            quietHours = quietHours,
            quietStart = quietStart,
            quietEnd = quietEnd,
            digestHour = 8,
            zone = zone,
        )

        assertEquals(2L * 60L * 60L * 1000L, delay(at(6, 0), hour = 6))
        assertEquals(0L, delay(at(9, 0), hour = 9))
        assertEquals(
            23L * 60L * 60L * 1000L,
            delay(at(9, 0), hour = 9, postedToday = true),
        )
        // Quiet 8..17 covers the digest hour: wake at 17:00 the same day.
        assertEquals(
            5L * 60L * 60L * 1000L,
            delay(at(12, 0), hour = 12, quietHours = true, quietStart = 8, quietEnd = 17),
        )
        // Quiet 22..7 wraps past midnight: a pending digest waits for 08:00.
        assertEquals(
            10L * 60L * 60L * 1000L,
            delay(at(22, 0), hour = 22, quietHours = true, quietStart = 22, quietEnd = 7),
        )
        // Quiet 6..10 covers the digest hour when scheduling the day before.
        assertEquals(
            3L * 60L * 60L * 1000L,
            delay(at(7, 0), hour = 7, quietHours = true, quietStart = 6, quietEnd = 10),
        )
        // Next-day digest also skips a quiet window that covers 08:00.
        assertEquals(
            32L * 60L * 60L * 1000L,
            delay(
                at(9, 0),
                hour = 9,
                postedToday = true,
                quietHours = true,
                quietStart = 8,
                quietEnd = 17,
            ),
        )
    }

    @Test
    fun `daily digest accumulates before its hour and posts once per day`() {
        fun decide(hour: Int, postedToday: Boolean) = decideUpdateNotification(
            kind = UpdateNotificationKind.Result,
            hour = hour,
            errorsOnly = false,
            quietHours = false,
            quietStart = 22,
            quietEnd = 7,
            dailyDigest = true,
            digestAlreadyPostedToday = postedToday,
            digestHour = 8,
        )

        assertEquals(UpdateNotificationAction.Accumulate, decide(hour = 7, postedToday = false))
        assertEquals(UpdateNotificationAction.PostDigest, decide(hour = 8, postedToday = false))
        assertEquals(UpdateNotificationAction.Accumulate, decide(hour = 9, postedToday = true))
    }

    @Test
    fun `top target picks the book with most new chapters and skips empty entries`() {
        val targets = listOf(
            UpdatedBook("", "Blank", 9),
            UpdatedBook("zero", "Zero", 0),
            UpdatedBook("b", "Beta", 3),
            UpdatedBook("a", "Alpha", 3),
        )

        assertEquals("a", libraryUpdateTopTarget(targets)?.bookKey)
        assertEquals(null, libraryUpdateTopTarget(emptyList()))
    }

    @Test
    fun `next digest delay targets today or tomorrow at digest hour`() {
        val zone = java.time.ZoneId.of("UTC")
        fun at(hour: Int, minute: Int, day: Int = 25): Long =
            java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)
                .toInstant().toEpochMilli()

        assertEquals(
            2L * 60L * 60L * 1000L,
            nextDigestDelayMillis(at(6, 0), digestHour = 8, zone = zone),
        )
        assertEquals(
            23L * 60L * 60L * 1000L,
            nextDigestDelayMillis(at(9, 0), digestHour = 8, zone = zone),
        )
        assertEquals(
            24L * 60L * 60L * 1000L,
            nextDigestDelayMillis(at(8, 0), digestHour = 8, zone = zone),
        )
    }

    @Test
    fun `posted challenge alert never also accumulates its chapters into the digest`() {
        assertFalse(
            shouldAccumulateChallengeDigest(
                action = UpdateNotificationAction.Post,
                newChapters = 3,
                dailyDigest = true,
                errorsOnly = false,
            ),
        )
        assertTrue(
            shouldAccumulateChallengeDigest(
                action = UpdateNotificationAction.Suppress,
                newChapters = 3,
                dailyDigest = true,
                errorsOnly = false,
            ),
        )
        assertFalse(
            shouldAccumulateChallengeDigest(
                action = UpdateNotificationAction.Suppress,
                newChapters = 3,
                dailyDigest = false,
                errorsOnly = false,
            ),
        )
        assertFalse(
            shouldAccumulateChallengeDigest(
                action = UpdateNotificationAction.Suppress,
                newChapters = 3,
                dailyDigest = true,
                errorsOnly = true,
            ),
        )
        assertFalse(
            shouldAccumulateChallengeDigest(
                action = UpdateNotificationAction.Suppress,
                newChapters = 0,
                dailyDigest = true,
                errorsOnly = false,
            ),
        )
    }

    @Test
    fun `pending digest is rescheduled only when enabled unposted non-empty and permitted`() {
        fun should(
            dailyDigest: Boolean = true,
            errorsOnly: Boolean = false,
            pendingChapters: Int = 4,
            lastDigestDay: String = "2026-12-24",
            today: String = "2026-12-25",
            canPost: Boolean = true,
        ) = shouldSchedulePendingDigest(
            dailyDigest = dailyDigest,
            errorsOnly = errorsOnly,
            pendingChapters = pendingChapters,
            lastDigestDay = lastDigestDay,
            today = today,
            canPost = canPost,
        )

        assertTrue(should())
        assertFalse(should(dailyDigest = false))
        assertFalse(should(errorsOnly = true))
        assertFalse(should(pendingChapters = 0))
        assertFalse(should(lastDigestDay = "2026-12-25"))
        assertFalse(should(canPost = false))
    }

    @Test
    fun `run history filters by updated and failed counts`() {
        val history = listOf(
            LibraryRunRecord(at = 3, checked = 5, updated = 0, failed = 2, skipped = 0),
            LibraryRunRecord(at = 2, checked = 4, updated = 1, failed = 0, skipped = 0),
            LibraryRunRecord(at = 1, checked = 3, updated = 0, failed = 0, skipped = 1),
        )

        assertEquals(history, filterRunHistory(history, LibraryRunFilter.All))
        assertEquals(listOf(2L), filterRunHistory(history, LibraryRunFilter.Updated).map { it.at })
        assertEquals(listOf(3L), filterRunHistory(history, LibraryRunFilter.Failed).map { it.at })
    }
}
