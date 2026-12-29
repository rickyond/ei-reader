package dev.eireader.app.features.settings.backup

import dev.eireader.app.features.settings.data.RestoreProgress
import dev.eireader.app.features.settings.data.RestoreStage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupOperationMonitorTest {
    private val service = "service-owner"
    private val worker = "worker-owner"

    @Before
    fun setUp() {
        BackupOperationMonitor.clear()
    }

    @After
    fun tearDown() {
        BackupOperationMonitor.clear()
    }

    @Test
    fun `backup progress is clamped and completion carries counts`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, service))
        assertEquals(BackupOperationKind.Backup, BackupOperationMonitor.state.value.kind)
        assertTrue(BackupOperationMonitor.state.value.running)

        BackupOperationMonitor.backupProgress(0.42f, service)
        assertEquals(42, BackupOperationMonitor.state.value.percent)

        BackupOperationMonitor.backupProgress(1.7f, service)
        assertEquals(100, BackupOperationMonitor.state.value.percent)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "Books: 2, files: 4, plugins: 1",
            owner = service,
        )
        val done = BackupOperationMonitor.state.value
        assertFalse(done.running)
        assertTrue(done.finished)
        assertEquals(true, done.success)
        assertEquals(100, done.percent)
        assertTrue(done.finishedAt > 0L)
        assertEquals("Books: 2, files: 4, plugins: 1", done.message)
    }

    @Test
    fun `restore progress exposes stage and counters`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Restore, service))
        BackupOperationMonitor.restoreProgress(
            RestoreProgress(RestoreStage.FILES, 3, 12),
            service,
        )

        val progress = BackupOperationMonitor.state.value
        assertEquals(BackupOperationKind.Restore, progress.kind)
        assertEquals(RestoreStage.FILES, progress.stage)
        assertEquals(3, progress.current)
        assertEquals(12, progress.total)
        assertEquals(75, progress.percent)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Restore,
            success = true,
            message = null,
            owner = service,
        )
    }

    @Test
    fun `failure keeps the last progress and marks the operation finished`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Restore, service))
        BackupOperationMonitor.restoreProgress(
            RestoreProgress(RestoreStage.DATABASE, 1, 2),
            service,
        )
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Restore,
            success = false,
            message = "Backup is missing an entry",
            owner = service,
        )

        val failed = BackupOperationMonitor.state.value
        assertTrue(failed.finished)
        assertEquals(false, failed.success)
        assertEquals(53, failed.percent)
        assertEquals("Backup is missing an entry", failed.message)
    }

    @Test
    fun `beginIfIdle refuses to overwrite a running operation`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, service))
        BackupOperationMonitor.backupProgress(0.5f, service)

        assertFalse(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Restore, worker))
        val still = BackupOperationMonitor.state.value
        assertEquals(BackupOperationKind.Backup, still.kind)
        assertTrue(still.running)
        assertEquals(50, still.percent)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = null,
            owner = service,
        )
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Restore, worker))
        assertEquals(BackupOperationKind.Restore, BackupOperationMonitor.state.value.kind)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Restore,
            success = true,
            message = null,
            owner = worker,
        )
    }

    @Test
    fun `progress for the wrong kind or owner is ignored`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
        BackupOperationMonitor.backupProgress(0.25f, worker)
        assertEquals(25, BackupOperationMonitor.state.value.percent)

        BackupOperationMonitor.restoreProgress(
            RestoreProgress(RestoreStage.FILES, 1, 2),
            worker,
        )
        BackupOperationMonitor.backupProgress(0.9f, service)

        val state = BackupOperationMonitor.state.value
        assertTrue(state.running)
        assertEquals(BackupOperationKind.Backup, state.kind)
        assertEquals(25, state.percent)
        assertEquals(null, state.stage)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = null,
            owner = worker,
        )
    }

    @Test
    fun `progress and finish after finish are ignored`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = false,
            message = "failed",
            owner = worker,
        )
        val finished = BackupOperationMonitor.state.value

        BackupOperationMonitor.backupProgress(0.8f, worker)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "late success",
            owner = worker,
        )

        val state = BackupOperationMonitor.state.value
        assertFalse(state.running)
        assertEquals(false, state.success)
        assertEquals("failed", state.message)
        assertEquals(finished.percent, state.percent)
        assertEquals(finished.finishedAt, state.finishedAt)
    }

    @Test
    fun `finish by the wrong owner or kind never ends the operation`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "stolen",
            owner = service,
        )
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Restore,
            success = true,
            message = "wrong kind",
            owner = worker,
        )

        val still = BackupOperationMonitor.state.value
        assertTrue(still.running)
        assertEquals(BackupOperationKind.Backup, still.kind)
        assertEquals(null, still.success)
        assertFalse(still.finished)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "done",
            owner = worker,
        )
        assertEquals(true, BackupOperationMonitor.state.value.success)
    }

    @Test
    fun `clear never wipes a running operation but clears a finished result`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
        BackupOperationMonitor.backupProgress(0.4f, worker)

        BackupOperationMonitor.clear()

        assertTrue(BackupOperationMonitor.state.value.running)
        assertEquals(BackupOperationKind.Backup, BackupOperationMonitor.state.value.kind)
        assertEquals(40, BackupOperationMonitor.state.value.percent)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "done",
            owner = worker,
        )
        BackupOperationMonitor.clear()
        assertEquals(BackupOperationState(), BackupOperationMonitor.state.value)
    }

    @Test
    fun `owners cannot overwrite or finish each other`() {
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
        assertFalse(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, service))

        BackupOperationMonitor.backupProgress(0.6f, service)
        assertEquals(0, BackupOperationMonitor.state.value.percent)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "service done",
            owner = service,
        )
        assertTrue(BackupOperationMonitor.state.value.running)

        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = "worker done",
            owner = worker,
        )
        val done = BackupOperationMonitor.state.value
        assertFalse(done.running)
        assertEquals("worker done", done.message)

        // A late finish from the other owner cannot rewrite the completed result.
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = false,
            message = "late",
            owner = service,
        )
        assertEquals(true, BackupOperationMonitor.state.value.success)
        assertEquals("worker done", BackupOperationMonitor.state.value.message)
    }

    @Test
    fun `cancellable is opt-in and cleared when the operation finishes`() {
        assertFalse(BackupOperationMonitor.state.value.cancellable)
        assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
        assertFalse(BackupOperationMonitor.state.value.cancellable)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Backup,
            success = true,
            message = null,
            owner = worker,
        )
        BackupOperationMonitor.clear()

        assertTrue(
            BackupOperationMonitor.beginIfIdle(
                BackupOperationKind.Restore,
                service,
                cancellable = true,
            ),
        )
        assertTrue(BackupOperationMonitor.state.value.cancellable)
        BackupOperationMonitor.finish(
            kind = BackupOperationKind.Restore,
            success = false,
            message = "cancelled",
            owner = service,
        )
        assertFalse(BackupOperationMonitor.state.value.cancellable)
        BackupOperationMonitor.clear()
        assertFalse(BackupOperationMonitor.state.value.cancellable)
    }

    @Test
    fun `finish is idempotent after success and after failure`() {
        for ((success, message) in listOf(true to "done", false to "failed")) {
            assertTrue(BackupOperationMonitor.beginIfIdle(BackupOperationKind.Backup, worker))
            BackupOperationMonitor.finish(
                kind = BackupOperationKind.Backup,
                success = success,
                message = message,
                owner = worker,
            )
            val finished = BackupOperationMonitor.state.value
            assertTrue(finished.finished)

            // Late cleanup in finally or a second cancel must not rewrite it.
            BackupOperationMonitor.finish(
                kind = BackupOperationKind.Backup,
                success = !success,
                message = "late",
                owner = worker,
            )
            assertEquals(finished, BackupOperationMonitor.state.value)
            BackupOperationMonitor.clear()
        }
    }
}
