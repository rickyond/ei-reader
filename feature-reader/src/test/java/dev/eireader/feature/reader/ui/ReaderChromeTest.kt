package dev.eireader.feature.reader.ui

import androidx.compose.ui.graphics.Color
import dev.eireader.app.features.reader.document.ReaderChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderChromeTest {
    @Test
    fun `chapter jump maps stored indices to positional ordinals with fallback titles`() {
        val chapters = listOf(
            ReaderChapter("c1", 2, "  Intro  ", false),
            ReaderChapter("c2", 5, "   ", false),
            ReaderChapter("c3", 9, "Ending", false),
        )
        val items = chapterJumpItems(
            chapters = chapters,
            activeChapterIndex = 5,
            fallbackTitle = { ordinal, total -> "Chapter $ordinal / $total" },
        )
        assertEquals(listOf(2, 5, 9), items.map { it.index })
        assertEquals(listOf(1, 2, 3), items.map { it.ordinal })
        assertEquals(
            listOf("Intro", "Chapter 2 / 3", "Ending"),
            items.map { it.title },
        )
        assertFalse(items[0].selected)
        assertTrue(items[1].selected)
        assertFalse(items[2].selected)
    }

    @Test
    fun `progress caption prefers a running sleep timer over the chapter percent`() {
        assertEquals("42%", readerProgressCaptionText(timerLabel = null, percentLabel = "42%"))
        assertEquals("Stops in 5m", readerProgressCaptionText(timerLabel = "Stops in 5m", percentLabel = "42%"))
    }

    @Test
    fun `chrome colors reuse the reader page surface and ink with muted and border alphas`() {
        val surface = Color(0xFF102030)
        val content = Color(0xFFF0E0D0)
        val colors = ReaderChromeColors.from(surface, content)
        assertEquals(surface, colors.surface)
        assertEquals(content, colors.content)
        assertEquals(content.copy(alpha = ReaderChromeMutedAlpha), colors.muted)
        assertEquals(content.copy(alpha = ReaderChromeBorderAlpha), colors.border)
        assertEquals(ReaderChromeMutedAlpha, colors.muted.alpha, 0.002f)
        assertEquals(ReaderChromeBorderAlpha, colors.border.alpha, 0.002f)
    }

    @Test
    fun `mini player owns the dock tts action while visible and never shows in manga`() {
        assertFalse(shouldShowTtsMiniPlayer(ttsSessionActive = false, miniPlayerAlways = false, isManga = false))
        assertTrue(shouldShowTtsMiniPlayer(ttsSessionActive = true, miniPlayerAlways = false, isManga = false))
        assertTrue(shouldShowTtsMiniPlayer(ttsSessionActive = false, miniPlayerAlways = true, isManga = false))
        assertFalse(shouldShowTtsMiniPlayer(ttsSessionActive = true, miniPlayerAlways = true, isManga = true))
        assertFalse(shouldShowDockTtsAction(ttsEnabled = true, hasMiniPlayer = true))
        assertTrue(shouldShowDockTtsAction(ttsEnabled = true, hasMiniPlayer = false))
        assertFalse(shouldShowDockTtsAction(ttsEnabled = false, hasMiniPlayer = false))
    }

    @Test
    fun `progress description keeps the timer plus chapter and percent`() {
        assertEquals(
            "Chapter 3 / 10 \u00b7 42%",
            readerProgressDescription(
                timerDescription = null,
                chapterLabel = "Chapter 3 / 10",
                percentLabel = "42%",
            ),
        )
        assertEquals(
            "Sleep timer: stops in 5m \u00b7 Chapter 3 / 10 \u00b7 42%",
            readerProgressDescription(
                timerDescription = "Sleep timer: stops in 5m",
                chapterLabel = "Chapter 3 / 10",
                percentLabel = "42%",
            ),
        )
    }
}
