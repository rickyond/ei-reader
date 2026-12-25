package dev.eireader.app.features.library.data

import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import dev.eireader.app.features.settings.data.PersistedSettings
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.library.domain.LibraryRunRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryUpdateSchedulerTest {
    @Test
    fun `default settings keep the 24 hour automatic schedule`() {
        val spec = LibraryUpdateSchedule.spec(PersistedSettings())

        assertFalse(spec.oneTime)
        assertEquals(24L * 60L, spec.intervalMinutes)
    }

    @Test
    fun `launch interval becomes one one-time request`() {
        val spec = LibraryUpdateSchedule.spec(
            PersistedSettings(libraryIntervalHours = 0),
        )

        assertTrue(spec.oneTime)
        assertEquals(0L, spec.intervalMinutes)
        assertEquals(0L, spec.flexMinutes)
        assertEquals(NetworkType.CONNECTED, spec.networkType)
    }

    @Test
    fun `periodic interval and constraints come from settings`() {
        val spec = LibraryUpdateSchedule.spec(
            PersistedSettings(
                libraryIntervalHours = 24,
                updateWifiOnly = true,
                updateWhileCharging = false,
            ),
        )

        assertFalse(spec.oneTime)
        assertEquals(24L * 60L, spec.intervalMinutes)
        assertEquals(LibraryUpdateSchedule.FlexMinutes, spec.flexMinutes)
        assertEquals(NetworkType.UNMETERED, spec.networkType)
        assertFalse(spec.requiresCharging)
        assertTrue(spec.requiresBatteryNotLow)
    }

    @Test
    fun `periodic WorkManager request carries interval flex and constraints`() {
        val spec = LibraryUpdateSchedule.spec(
            PersistedSettings(
                libraryIntervalHours = 12,
                updateWifiOnly = false,
                updateWhileCharging = true,
            ),
        )
        val request = LibraryUpdateScheduler.buildPeriodicRequest(spec)

        val work = request.workSpec
        assertEquals(12L * 60L * 60_000L, work.intervalDuration)
        assertEquals(LibraryUpdateSchedule.FlexMinutes * 60_000L, work.flexDuration)
        assertEquals(12L * 60L * 60_000L, work.initialDelay)
        assertTrue(work.constraints.requiresCharging())
        assertTrue(work.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, work.backoffPolicy)
    }

    @Test
    fun `one-time WorkManager request keeps the same constraints`() {
        val spec = LibraryUpdateSchedule.spec(
            PersistedSettings(libraryIntervalHours = 0, updateWifiOnly = true),
        )
        val request = LibraryUpdateScheduler.buildOneTimeRequest(spec)

        val work = request.workSpec
        assertTrue(work.constraints.requiresCharging())
        assertTrue(work.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.UNMETERED, work.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, work.backoffPolicy)
    }

    @Test
    fun `digest flush request carries flag delay and retry backoff`() {
        val request = LibraryUpdateScheduler.buildDigestFlushRequest(90_000L)
        val work = request.workSpec

        assertTrue(work.input.getBoolean(LibraryUpdateScheduler.KEY_FLUSH_DIGEST, false))
        assertEquals(90_000L, work.initialDelay)
        assertEquals(BackoffPolicy.EXPONENTIAL, work.backoffPolicy)
        assertEquals(30L * 60_000L, work.backoffDelayDuration)
    }

    @Test
    fun `six hour best effort interval is kept and shorter values clamp to six`() {
        val six = LibraryUpdateSchedule.spec(PersistedSettings(libraryIntervalHours = 6))
        assertEquals(6L * 60L, six.intervalMinutes)
        val one = LibraryUpdateSchedule.spec(PersistedSettings(libraryIntervalHours = 1))
        assertEquals(6L * 60L, one.intervalMinutes)
    }

    @Test
    fun `record run keeps the newest ten runs and updates the summary fields`() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.libraryRunHistory.clear()
            for (i in 1..11) {
                LibraryUpdateScheduler.recordRun(
                    UpdateCheckSummary(checked = i, updated = 1, failed = 0, newChapters = 2),
                    at = i.toLong(),
                )
            }
            assertEquals(LibraryUpdateScheduler.MaxRunHistory, AppSettings.libraryRunHistory.size)
            assertEquals(11L, AppSettings.libraryRunHistory.first().at)
            assertEquals(2L, AppSettings.libraryRunHistory.last().at)
            assertEquals(11, AppSettings.libraryLastChecked)
            assertEquals(11L, AppSettings.libraryLastRunAt)
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `append run history caps at the limit and keeps newest first`() {
        val history = (4 downTo 1).map {
            LibraryRunRecord(at = it.toLong(), checked = it, updated = 0, failed = 0, skipped = 0)
        }
        val next = LibraryUpdateScheduler.appendRunHistory(
            history,
            LibraryRunRecord(at = 99L, checked = 9, updated = 1, failed = 0, skipped = 0),
            limit = 3,
        )
        assertEquals(listOf(99L, 4L, 3L), next.map { it.at })
    }

    @Test
    fun `log host drops the rest of a transport url`() {
        assertEquals(
            "api.example.com",
            updateErrorHost("failed for https://api.example.com/repos/x?token=secret"),
        )
        assertEquals("unknown", updateErrorHost("offline"))
        assertEquals("unknown", updateErrorHost(null))
    }
}
