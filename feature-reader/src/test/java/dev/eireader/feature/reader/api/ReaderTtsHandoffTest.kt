package dev.eireader.feature.reader.api

import dev.eireader.feature.reader.session.RestorePhase
import dev.eireader.feature.tts.TtsStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderTtsHandoffTest {
    private val book = listOf("book#chapter=1", "book#chapter=2")

    @Test
    fun `handoff applies only to its target chapter`() {
        assertTrue(ttsHandoffApplies(activeChapterIndex = 3, target = 3))
        assertFalse(ttsHandoffApplies(activeChapterIndex = 3, target = 4))
    }

    @Test
    fun `a paused session follows the visible chapter of its own book`() {
        assertEquals(
            PausedFollow.Seek,
            pausedFollowAction(
                status = TtsStatus.Paused,
                spokenChapterUrl = "book#chapter=1",
                visibleChapterUrl = "book#chapter=2",
                bookChapterUrls = book,
            ),
        )
    }

    @Test
    fun `the same chapter never moves the session`() {
        assertEquals(
            PausedFollow.None,
            pausedFollowAction(
                status = TtsStatus.Paused,
                spokenChapterUrl = "book#chapter=1",
                visibleChapterUrl = "book#chapter=1",
                bookChapterUrls = book,
            ),
        )
    }

    @Test
    fun `a paused session of another book is left alone`() {
        // The controller is app-scoped and survives Back: opening another book
        // must not drag the foreign cursor into it.
        assertEquals(
            PausedFollow.None,
            pausedFollowAction(
                status = TtsStatus.Paused,
                spokenChapterUrl = "other#chapter=7",
                visibleChapterUrl = "book#chapter=1",
                bookChapterUrls = book,
            ),
        )
    }

    @Test
    fun `running speech stops on a chapter change`() {
        for (status in listOf(TtsStatus.Playing, TtsStatus.Loading)) {
            assertEquals(
                status.name,
                PausedFollow.Stop,
                pausedFollowAction(
                    status = status,
                    spokenChapterUrl = "book#chapter=1",
                    visibleChapterUrl = "book#chapter=2",
                    bookChapterUrls = book,
                ),
            )
        }
    }

    @Test
    fun `a missing spoken chapter is no action`() {
        assertEquals(
            PausedFollow.None,
            pausedFollowAction(
                status = TtsStatus.Playing,
                spokenChapterUrl = null,
                visibleChapterUrl = "book#chapter=1",
                bookChapterUrls = book,
            ),
        )
    }

    @Test
    fun `leaving the reader keeps a paused session and stops the rest`() {
        assertFalse(shouldStopTtsOnExit(TtsStatus.Paused))
        assertTrue(shouldStopTtsOnExit(TtsStatus.Playing))
        assertTrue(shouldStopTtsOnExit(TtsStatus.Loading))
        assertTrue(shouldStopTtsOnExit(TtsStatus.Idle))
    }

    @Test
    fun `listen starts once the restored chapter is ready`() {
        assertTrue(shouldAutoStartTts(true, false, true, RestorePhase.Ready))
        assertFalse(shouldAutoStartTts(false, false, true, RestorePhase.Ready))
        assertFalse(shouldAutoStartTts(true, true, true, RestorePhase.Ready))
        assertFalse(shouldAutoStartTts(true, false, false, RestorePhase.Ready))
        assertFalse(shouldAutoStartTts(true, false, true, RestorePhase.Restoring))
        assertFalse(shouldAutoStartTts(true, false, true, RestorePhase.Failed))
    }

    @Test
    fun `listen takes over a previous session and skips the paused restore`() {
        val screen = source(
            "feature-reader/src/main/java/dev/eireader/feature/reader/api/ReaderScreen.kt",
        )
        // A paused/playing session from an earlier Listen tap must not block
        // the new one; the old Idle-only guard left the tap silent.
        val startBlock = screen.substringAfter("LaunchedEffect(startTtsOnOpen, state.restorePhase")
            .substringBefore("// \"Start here\"")
        assertFalse(startBlock.contains("TtsStatus.Idle"))
        assertTrue(startBlock.contains("shouldAutoStartTts("))
        // Restoring the persisted paused cursor after the fresh start would
        // overwrite playback as paused, so Listen skips that restore.
        val restoreBlock = screen.substringAfter("val session = restoreSession ?: return@LaunchedEffect")
            .substringBefore("val document = activeDocument ?: return@LaunchedEffect")
        assertTrue(restoreBlock.contains("if (startTtsOnOpen)"))
    }

    private fun source(path: String): String = File(repoRoot, path).readText()

    private companion object {
        val repoRoot: File = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile }
            ?: error("repository root not found")
    }
}
