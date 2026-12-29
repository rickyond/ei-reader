package dev.eireader.app.features.book.ui

import dev.eireader.app.features.book.domain.BookChapter
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.book.domain.membershipRemoveNeedsConfirm
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.video.data.VideoDownloadItem
import dev.eireader.app.features.video.data.VideoDownloadState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookDetailReworkTest {

    private fun chapter(
        index: Int,
        downloaded: Boolean = false,
        offline: Boolean = false,
        translated: Boolean = false,
    ) = BookChapter(
        index = index,
        title = "Chapter $index",
        isRead = false,
        downloaded = downloaded,
        translated = translated,
        downloading = false,
        offline = offline,
    )

    private fun book(chapters: List<BookChapter>) = BookDetails(
        bookUrl = "https://example.test/book/1",
        title = "Book",
        source = "Plugin",
        author = "Author",
        originLanguage = null,
        contentType = ContentType.Novel,
        rating = 0f,
        ongoing = true,
        updatedLabel = "",
        totalChapters = chapters.size,
        readCount = 0,
        readMinutes = 0,
        ttsMinutes = 0,
        inLibrary = true,
        shelfId = "reading",
        genres = emptyList(),
        description = "Synopsis",
        sourceUrl = "https://example.test/book/1",
        authUrl = null,
        chapters = chapters,
    )

    @Test
    fun `missing rating does not consume a stat cell`() {
        assertEquals(
            listOf(StatCell.Rating, StatCell.Progress, StatCell.Time),
            statStripCells(4.5f),
        )
        assertEquals(
            listOf(StatCell.Progress, StatCell.Time),
            statStripCells(0f),
        )
        assertEquals(
            listOf(StatCell.Progress, StatCell.Time),
            statStripCells(-1f),
        )
    }

    @Test
    fun `all chapters downloaded covers text and video states`() {
        val downloaded = listOf(chapter(1, downloaded = true), chapter(2, offline = true))
        assertTrue(allChaptersDownloaded(downloaded, isVideoBook = false, videoDownloads = emptyMap()))
        assertFalse(
            allChaptersDownloaded(
                listOf(chapter(1, downloaded = true), chapter(2)),
                isVideoBook = false,
                videoDownloads = emptyMap(),
            ),
        )
        assertFalse(allChaptersDownloaded(emptyList(), false, emptyMap()))

        fun video(index: Int, state: VideoDownloadState) = VideoDownloadItem(
            bookUrl = "https://example.test/book/1",
            chapterIndex = index,
            chapterUrl = "https://example.test/book/1/$index",
            state = state,
            progress = if (state == VideoDownloadState.Completed) 1f else 0.4f,
        )
        val videoDownloads = mapOf(
            1 to video(1, VideoDownloadState.Completed),
            2 to video(2, VideoDownloadState.Completed),
        )
        assertTrue(
            allChaptersDownloaded(
                listOf(chapter(1), chapter(2)),
                isVideoBook = true,
                videoDownloads = videoDownloads,
            ),
        )
        val partialVideo = videoDownloads + (2 to video(2, VideoDownloadState.Downloading))
        assertFalse(
            allChaptersDownloaded(
                listOf(chapter(1), chapter(2)),
                isVideoBook = true,
                videoDownloads = partialVideo,
            ),
        )
    }

    @Test
    fun `downloaded count includes offline chapters`() {
        val local = book(
            listOf(
                chapter(1, downloaded = true),
                chapter(2, offline = true),
                chapter(3),
            ),
        )
        assertEquals(2, downloadedChapterCount(local, isVideoBook = false, videoCompletedCount = 0))
        assertEquals(4, downloadedChapterCount(local, isVideoBook = true, videoCompletedCount = 4))
    }

    @Test
    fun `new chapters are only the ones absent from the previous list`() {
        assertTrue(newChapterIndexes(emptyList(), listOf(chapter(1), chapter(2))).isEmpty())
        assertEquals(
            setOf(3, 4),
            newChapterIndexes(
                listOf(chapter(1), chapter(2)),
                listOf(chapter(1), chapter(2), chapter(3), chapter(4)),
            ),
        )
        assertTrue(newChapterIndexes(listOf(chapter(1)), listOf(chapter(1))).isEmpty())
    }

    @Test
    fun `removing a book confirms only when local files or translations exist`() {
        assertFalse(membershipRemoveNeedsConfirm(book(listOf(chapter(1)))))
        assertTrue(membershipRemoveNeedsConfirm(book(listOf(chapter(1))), savedTranslations = 1))
        assertTrue(membershipRemoveNeedsConfirm(book(listOf(chapter(1, downloaded = true)))))
        assertTrue(membershipRemoveNeedsConfirm(book(listOf(chapter(1, offline = true)))))
        assertTrue(membershipRemoveNeedsConfirm(book(listOf(chapter(1, translated = true)))))
    }

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).firstOrNull { it.isFile }?.readText()
        ?: error("source not found: $relative")

    @Test
    fun `book detail rework keeps the single refresh path and ax contracts`() {
        val ui = "src/main/java/dev/eireader/app/features/book/ui"
        val screen = listOf(
            "BookScreen.kt",
            "BookDetailHeader.kt",
            "BookDetailStats.kt",
            "BookDetailActions.kt",
            "BookDetailSynopsis.kt",
            "BookDetailTools.kt",
            "BookDetailChapters.kt",
        ).joinToString("\n") { source("$ui/$it") }
        val chapters = source("$ui/BookChaptersSection.kt")
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val header = source("src/main/java/dev/eireader/app/shell/AppHeader.kt")

        // Gear has no 32dp size override; full reparse lives in the gear menu,
        // and the chapter refresh icon is a plain click.
        assertFalse(screen.contains("Modifier.size(EiSize.ButtonCompact)"))
        assertTrue(screen.contains("R.string.book_action_reload_chapters"))
        assertFalse(chapters.contains("onForceRefresh"))
        assertFalse(chapters.contains("onLongClickLabel = stringResource(R.string.book_chapters_full_reparse)"))

        // Stat strip uses the adaptive helper and names the estimate.
        assertTrue(screen.contains("statStripCells(book.rating)"))
        assertTrue(screen.contains("R.string.book_stat_total_time_fmt"))

        // About uses the inline expander and keeps manual translate in FULL.
        assertTrue(screen.contains("ExpandableBody(text = shown, collapsedLines = 3)"))
        assertFalse(screen.contains("takeIf { metadataConfig == null }"))
        assertTrue(screen.contains("book_translate_synopsis"))

        // Download-next-100 is labelled and disables when everything is local.
        assertTrue(screen.contains("R.string.book_btn_download"))
        assertTrue(screen.contains("R.string.book_chapters_all_downloaded"))
        assertTrue(screen.contains("allChaptersDownloaded(book.chapters, isVideoBook, videoDownloads)"))
        assertTrue(screen.contains("enabled = !allDownloaded"))

        // One-tap copy link and new-chapter badge.
        assertTrue(screen.contains("R.string.book_action_copy_link"))
        assertTrue(screen.contains("R.string.st_copied"))
        assertTrue(chapters.contains("R.string.book_ch_new_badge"))
        assertTrue(screen.contains("R.string.book_chapters_new_fmt"))

        // Tools naming and grouping.
        assertTrue(screen.contains("R.string.book_action_tools_cd_fmt"))
        assertTrue(screen.contains("R.string.book_tools_group_translate"))
        assertTrue(screen.contains("R.string.book_tools_group_export"))
        assertTrue(screen.contains("R.string.book_tools_group_more"))

        // Compact shell header only, no second subtitle over the hero.
        assertTrue(header.contains("compact: Boolean = false"))
        assertTrue(shell.contains("val onBook = route == \"book/{bookUrl}\""))
        assertTrue(shell.contains("compact = onBook"))
        assertFalse(shell.contains("compact = bookTitle != null"))
        assertFalse(shell.contains("BookPageSnapshotStore.summaryFor(bookUrl)"))

        // Removal confirmation is a single-layer confirm dialog.
        assertTrue(screen.contains("EiConfirmDialog("))
        assertTrue(screen.contains("membershipRemoveNeedsConfirm(current, readyTranslationCount)"))

        // Chapter row retry uses the 48dp wrapper and one spoken label; expander touch target grows.
        assertTrue(chapters.contains("compactTouchTarget(EiSize.Touch)"))
        assertTrue(chapters.contains("contentDescription = retryLabel"))
        assertFalse(chapters.contains("onClickLabel = retryLabel"))
    }

    @Test
    fun `copy and tool strings are renamed in the default locale`() {
        val strings = source("src/main/res/values/strings.xml")
        assertTrue(strings.contains("<string name=\"book_action_source\">Source &amp; login</string>"))
        assertTrue(strings.contains("<string name=\"book_action_options_fmt\">Tools (%1\$d)</string>"))
        assertTrue(strings.contains("<string name=\"book_btn_download\">Download 100</string>"))
        assertTrue(strings.contains("<string name=\"book_ch_search_hint\">Search chapters</string>"))
    }
}
