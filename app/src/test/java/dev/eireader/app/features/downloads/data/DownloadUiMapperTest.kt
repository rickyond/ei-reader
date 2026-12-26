package dev.eireader.app.features.downloads.data

import dev.eireader.data.library.ChapterDownloadState
import dev.eireader.data.library.ChapterEntity
import dev.eireader.data.library.ChapterStatusSnapshot
import dev.eireader.data.library.DownloadTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadUiMapperTest {
    private fun task(id: Long, state: DownloadState, error: String? = null) = DownloadTaskEntity(
        id = id,
        bookId = 1,
        chapterId = id,
        kind = DownloadKind.TEXT.wire,
        state = state.wire,
        createdAt = id,
        updatedAt = id,
        error = error,
    )

    @Test
    fun `running queue reports task progress and a real error`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = listOf(
                task(1, DownloadState.COMPLETED),
                task(2, DownloadState.RUNNING),
                task(3, DownloadState.FAILED, error = "HTTP 503"),
            ),
            downloadedChapters = 1,
            chapterCount = 3,
        )!!

        assertEquals(DownloadState.RUNNING, ui.state)
        assertEquals(1, ui.completedTasks)
        assertEquals(3, ui.taskCount)
        assertEquals(1f / 3f, ui.progress, 0.0001f)
        assertEquals("HTTP 503", ui.error)
        assertEquals(1, ui.downloaded)
    }

    @Test
    fun `paused wins over failed until the user acts`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = listOf(
                task(1, DownloadState.PAUSED),
                task(2, DownloadState.FAILED),
            ),
            downloadedChapters = 0,
            chapterCount = 3,
        )!!

        assertEquals(DownloadState.PAUSED, ui.state)
        assertTrue(ui.isPaused)
    }

    @Test
    fun `source action outranks running and keeps the bounded reason`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = listOf(
                task(1, DownloadState.COMPLETED),
                task(2, DownloadState.RUNNING),
                task(3, DownloadState.NEEDS_SOURCE_ACTION, error = "Cloudflare verification required"),
            ),
            downloadedChapters = 1,
            chapterCount = 3,
        )!!

        assertEquals(DownloadState.NEEDS_SOURCE_ACTION, ui.state)
        assertTrue(ui.isNeedsSourceAction)
        assertEquals("Cloudflare verification required", ui.error)
        assertEquals(1, ui.completedTasks)
    }

    @Test
    fun `network wait outranks queued rows`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = listOf(
                task(1, DownloadState.WAITING_NETWORK, error = "Network error"),
                task(2, DownloadState.QUEUED),
            ),
            downloadedChapters = 0,
            chapterCount = 3,
        )!!

        assertEquals(DownloadState.WAITING_NETWORK, ui.state)
        assertTrue(ui.isWaitingNetwork)
    }

    @Test
    fun `no tasks means no queue row`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = emptyList(),
            downloadedChapters = 2,
            chapterCount = 3,
        )

        assertEquals(null, ui)
    }

    @Test
    fun `a partially downloaded failed or active book is only in the queue tab`() {
        val rows = listOf(
            row(1, DownloadState.FAILED, downloaded = 4),
            row(2, DownloadState.RUNNING, downloaded = 4),
            row(3, DownloadState.PAUSED, downloaded = 4),
            row(4, DownloadState.WAITING_NETWORK, downloaded = 4),
            row(5, DownloadState.NEEDS_SOURCE_ACTION, downloaded = 4),
            row(6, DownloadState.COMPLETED, downloaded = 4),
        )

        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), rows.queueTabRows().map { it.bookId })
        assertEquals(listOf(6L), rows.downloadedTabRows().map { it.bookId })
    }

    @Test
    fun `a cancelled book keeps its downloaded chapters in the downloaded tab`() {
        val rows = listOf(
            row(1, DownloadState.CANCELLED, downloaded = 2),
            row(2, DownloadState.CANCELLED, downloaded = 0),
            row(3, DownloadState.COMPLETED, downloaded = 0),
        )

        assertEquals(emptyList<DownloadBookUi>(), rows.queueTabRows())
        assertEquals(listOf(1L, 3L), rows.downloadedTabRows().map { it.bookId })
    }

    @Test
    fun `download rows filter by title and kind and sort by recent, title or size`() {
        fun item(
            id: Long,
            title: String,
            kind: DownloadKind,
            size: Long,
            recent: Long = 0L,
        ) = DownloadBookUi(
            bookId = id,
            bookUrl = "https://example.test/book/$id",
            title = title,
            coverUrl = null,
            kind = kind,
            downloaded = 1,
            chapterCount = 2,
            completedTasks = 1,
            taskCount = 2,
            state = DownloadState.COMPLETED,
            error = null,
            sizeBytes = size,
            lastActivityAt = recent,
        )
        val rows = listOf(
            item(1, "Beta Tale", DownloadKind.TEXT, size = 300, recent = 30),
            item(2, "Alpha Comic", DownloadKind.MANGA, size = 100, recent = 10),
            item(3, "alpha novel", DownloadKind.TEXT, size = 200, recent = 20),
        )

        assertEquals(listOf(2L, 3L), rows.filterRows("ALPHA", DownloadFilter.All).map { it.bookId })
        assertEquals(listOf(2L), rows.filterRows("", DownloadFilter.Manga).map { it.bookId })
        assertEquals(listOf(1L, 3L), rows.filterRows("", DownloadFilter.Text).map { it.bookId })
        assertEquals(emptyList<DownloadBookUi>(), rows.filterRows("zzz", DownloadFilter.All))

        // Recent follows task activity time (30 > 20 > 10), not bookId or list order.
        assertEquals(listOf(1L, 3L, 2L), rows.sortRows(DownloadSort.Recent).map { it.bookId })
        assertEquals(listOf(1L, 3L, 2L), rows.shuffled().sortRows(DownloadSort.Recent).map { it.bookId })
        assertEquals(listOf(1L, 3L, 2L), rows.sortRows(DownloadSort.Size).map { it.bookId })
        assertEquals(listOf(2L, 3L, 1L), rows.sortRows(DownloadSort.Title).map { it.bookId })
    }

    @Test
    fun `recent sort uses latest task activity instead of book id`() {
        val tasks = listOf(
            task(1, DownloadState.COMPLETED).copy(
                bookId = 1,
                createdAt = 10L,
                updatedAt = 300L,
            ),
            task(2, DownloadState.COMPLETED).copy(
                bookId = 2,
                createdAt = 200L,
                updatedAt = 200L,
            ),
        )
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = tasks,
            downloadedChapters = 2,
            chapterCount = 2,
        )!!

        assertEquals(300L, ui.lastActivityAt)
        val newer = ui.copy(bookId = 1, lastActivityAt = 300L)
        val older = ui.copy(bookId = 2, lastActivityAt = 200L)
        assertEquals(
            listOf(1L, 2L),
            listOf(older, newer).sortRows(DownloadSort.Recent).map { it.bookId },
        )
    }

    @Test
    fun `download schedule specs follow wifi and charging preferences`() {
        assertEquals(androidx.work.NetworkType.CONNECTED, downloadConstraintsSpec(false, false).networkType)
        assertEquals(false, downloadConstraintsSpec(false, false).requiresCharging)
        assertEquals(androidx.work.NetworkType.UNMETERED, downloadConstraintsSpec(true, false).networkType)
        assertEquals(false, downloadConstraintsSpec(true, false).requiresCharging)
        assertEquals(true, downloadConstraintsSpec(false, true).requiresCharging)
        assertEquals(true, downloadConstraintsSpec(true, true).requiresCharging)
        assertEquals(androidx.work.NetworkType.UNMETERED, downloadConstraintsSpec(true, true).networkType)
    }

    @Test
    fun `manage chapters maps downloaded, queued and untouched chapters with size`() {
        val chapters = listOf(
            ChapterEntity(chapterId = 12, bookId = 1, idx = 2, url = "u2", title = "Two", updatedAt = 1),
            ChapterEntity(chapterId = 11, bookId = 1, idx = 1, url = "u1", title = "", updatedAt = 1),
            ChapterEntity(chapterId = 13, bookId = 1, idx = 3, url = "u3", title = "Three", updatedAt = 1),
        )
        val snapshot = ChapterStatusSnapshot(
            bookId = 1,
            chapterCount = 3,
            readIndexes = emptySet(),
            downloadedIndexes = setOf(1),
            downloadedUrls = emptySet(),
            translatedIndexes = emptySet(),
            translatedUrls = emptySet(),
            lastIndex = 3,
            lastChapterId = 13,
            lastReadIndex = null,
            lastReadUrl = null,
            downloads = mapOf(2 to ChapterDownloadState(DownloadState.FAILED.wire, 0.4)),
            sizeBytes = mapOf(1 to 120L, 2 to 30L),
        )

        val rows = chapterManagerRows(chapters, snapshot)
        assertEquals(listOf(1, 2, 3), rows.map { it.index })
        assertEquals("#1", rows[0].title)
        assertEquals(DownloadState.COMPLETED, rows[0].state)
        assertEquals(true, rows[0].downloaded)
        assertEquals(120L, rows[0].sizeBytes)
        assertEquals(DownloadState.FAILED, rows[1].state)
        assertEquals(false, rows[1].downloaded)
        assertEquals(30L, rows[1].sizeBytes)
        assertEquals(null, rows[2].state)
        assertEquals(false, rows[2].hasOutputOrWork)
    }

    @Test
    fun `bulk queue actions pick only rows they can move`() {
        val rows = listOf(
            row(1, DownloadState.RUNNING, downloaded = 1),
            row(2, DownloadState.QUEUED, downloaded = 0),
            row(3, DownloadState.PAUSED, downloaded = 1),
            row(4, DownloadState.WAITING_NETWORK, downloaded = 1),
            row(5, DownloadState.NEEDS_SOURCE_ACTION, downloaded = 1),
            row(6, DownloadState.FAILED, downloaded = 1),
            row(7, DownloadState.COMPLETED, downloaded = 5),
            row(8, DownloadState.CANCELLED, downloaded = 2),
        ).queueTabRows()

        assertEquals(listOf(1L, 2L, 4L), rows.bulkPauseIds())
        assertEquals(listOf(3L), rows.bulkResumeIds())
        assertEquals(listOf(4L, 5L, 6L), rows.bulkRetryIds())
    }

    @Test
    fun `downloaded size is summed from persisted chapter bytes and defaults to zero`() {
        val ui = DownloadUiMapper.map(
            book = testBook(),
            tasks = listOf(task(1, DownloadState.COMPLETED)),
            downloadedChapters = 1,
            chapterCount = 1,
            sizeBytes = 2048L,
        )!!
        assertEquals(2048L, ui.sizeBytes)
        assertEquals(0L, row(1, DownloadState.QUEUED, downloaded = 0).sizeBytes)
    }

    @Test
    fun `queue summary counts active, paused, blocked and failed rows once`() {
        val rows = listOf(
            row(1, DownloadState.RUNNING, downloaded = 1),
            row(2, DownloadState.QUEUED, downloaded = 0),
            row(3, DownloadState.PAUSED, downloaded = 1),
            row(4, DownloadState.WAITING_NETWORK, downloaded = 1),
            row(5, DownloadState.NEEDS_SOURCE_ACTION, downloaded = 1),
            row(6, DownloadState.FAILED, downloaded = 1),
            row(7, DownloadState.COMPLETED, downloaded = 5),
            row(8, DownloadState.CANCELLED, downloaded = 2),
        )

        val summary = rows.queueTabRows().queueSummary()
        assertEquals(2, summary.active)
        assertEquals(1, summary.paused)
        assertEquals(2, summary.blocked)
        assertEquals(1, summary.failed)
        assertEquals(false, summary.isEmpty)
        assertEquals(true, emptyList<DownloadBookUi>().queueSummary().isEmpty)
    }

    private fun row(bookId: Long, state: DownloadState, downloaded: Int) = DownloadBookUi(
        bookId = bookId,
        bookUrl = "https://example.test/book/$bookId",
        title = "Book $bookId",
        coverUrl = null,
        kind = DownloadKind.TEXT,
        downloaded = downloaded,
        chapterCount = 10,
        completedTasks = 1,
        taskCount = 2,
        state = state,
        error = null,
    )
}
