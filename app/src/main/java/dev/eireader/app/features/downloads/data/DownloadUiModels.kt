package dev.eireader.app.features.downloads.data

import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.ChapterEntity
import dev.eireader.data.library.ChapterStatusSnapshot
import dev.eireader.data.library.libraryBookKey
import dev.eireader.data.library.DownloadTaskEntity

/** Per-book queue card. Built from Room tasks + the real stored-body count. */
data class DownloadBookUi(
    val bookId: Long,
    val bookUrl: String,
    val title: String,
    val coverUrl: String?,
    val kind: DownloadKind,
    val downloaded: Int,
    val chapterCount: Int,
    val completedTasks: Int,
    val taskCount: Int,
    val state: DownloadState,
    val error: String?,
    // Downloaded bytes on device; 0 when unknown (queued-only rows).
    val sizeBytes: Long = 0,
    // Latest download task activity (createdAt/updatedAt); 0 when unknown.
    val lastActivityAt: Long = 0L,
) {
    val progress: Float
        get() = if (taskCount <= 0) 0f else completedTasks.toFloat() / taskCount
    val isActive: Boolean get() = state == DownloadState.QUEUED || state == DownloadState.RUNNING
    val isPaused: Boolean get() = state == DownloadState.PAUSED
    val isFailed: Boolean get() = state == DownloadState.FAILED
    val isWaitingNetwork: Boolean get() = state == DownloadState.WAITING_NETWORK
    val isNeedsSourceAction: Boolean get() = state == DownloadState.NEEDS_SOURCE_ACTION
    val isBlocked: Boolean get() = isWaitingNetwork || isNeedsSourceAction
}

private val DownloadBookUi.isQueueTab: Boolean
    get() = isActive || isPaused || isFailed || isBlocked

/** Queue tab: unfinished work the user can act on. */
fun List<DownloadBookUi>.queueTabRows(): List<DownloadBookUi> =
    filter { it.isQueueTab }

/**
 * Downloaded tab: finished or stopped rows that still have content on device.
 * Queue rows are excluded so a partially downloaded, paused/failed book never
 * appears in both tabs; a cancelled book whose completed chapters remain stays.
 */
fun List<DownloadBookUi>.downloadedTabRows(): List<DownloadBookUi> =
    filter { row ->
        !row.isQueueTab && (row.state == DownloadState.COMPLETED || row.downloaded > 0)
    }

/** Queue header counts; states are mutually exclusive so the sum is the row count. */
data class QueueSummary(
    val active: Int,
    val paused: Int,
    val failed: Int,
    val blocked: Int,
) {
    val isEmpty: Boolean get() = active + paused + failed + blocked == 0
}

/** Client-side search/filter/sort for the Downloaded and Queue tabs. */
enum class DownloadFilter { All, Text, Manga }
enum class DownloadSort { Recent, Title, Size }

fun List<DownloadBookUi>.filterRows(
    query: String,
    filter: DownloadFilter,
): List<DownloadBookUi> {
    val needle = query.trim()
    return filter { row ->
        val kindMatches = when (filter) {
            DownloadFilter.All -> true
            DownloadFilter.Text -> row.kind == DownloadKind.TEXT
            DownloadFilter.Manga -> row.kind == DownloadKind.MANGA
        }
        kindMatches && (needle.isEmpty() || row.title.contains(needle, ignoreCase = true))
    }
}

fun List<DownloadBookUi>.sortRows(sort: DownloadSort): List<DownloadBookUi> = when (sort) {
    DownloadSort.Recent -> sortedWith(
        compareByDescending<DownloadBookUi> { it.lastActivityAt }
            .thenByDescending { it.bookId },
    )
    DownloadSort.Title -> sortedBy { it.title.lowercase() }
    DownloadSort.Size -> sortedByDescending { it.sizeBytes }
}

/** One chapter row in the per-book manage sheet. */
data class ChapterManagerRow(
    val index: Int,
    val title: String,
    val state: DownloadState?,
    val progress: Double,
    val downloaded: Boolean,
    val sizeBytes: Long,
) {
    val hasOutputOrWork: Boolean get() = downloaded || state != null
}

fun chapterManagerRows(
    chapters: List<ChapterEntity>,
    snapshot: ChapterStatusSnapshot?,
): List<ChapterManagerRow> = chapters
    .sortedBy { it.idx }
    .map { chapter ->
        val downloaded = snapshot?.downloadedIndexes?.contains(chapter.idx) == true
        val task = snapshot?.downloads?.get(chapter.idx)
        ChapterManagerRow(
            index = chapter.idx,
            title = chapter.title.ifBlank { "#${chapter.idx}" },
            state = task?.state?.let(DownloadState::from)
                ?: if (downloaded) DownloadState.COMPLETED else null,
            progress = task?.progress ?: 0.0,
            downloaded = downloaded,
            sizeBytes = snapshot?.sizeBytes?.get(chapter.idx) ?: 0L,
        )
    }

/** Bulk queue actions target only rows they can move; cancel covers every queue row. */
fun List<DownloadBookUi>.bulkPauseIds(): List<Long> =
    filter { it.isActive || it.isWaitingNetwork }.map { it.bookId }

fun List<DownloadBookUi>.bulkResumeIds(): List<Long> =
    filter { it.isPaused }.map { it.bookId }

fun List<DownloadBookUi>.bulkRetryIds(): List<Long> =
    filter { it.isFailed || it.isBlocked }.map { it.bookId }

fun List<DownloadBookUi>.queueSummary(): QueueSummary = QueueSummary(
    active = count { it.isActive },
    paused = count { it.isPaused },
    failed = count { it.isFailed },
    blocked = count { it.isBlocked },
)

object DownloadUiMapper {
    fun map(
        book: BookEntity,
        tasks: List<DownloadTaskEntity>,
        downloadedChapters: Int,
        chapterCount: Int,
        sizeBytes: Long = 0,
    ): DownloadBookUi? {
        if (tasks.isEmpty()) return null
        val states = tasks.mapNotNull { DownloadState.from(it.state) }
        // A book-wide source block or a network wait outranks a single failed
        // chapter; the card must never hide it behind "running/failed".
        val firstError = tasks.firstOrNull {
            DownloadState.from(it.state) in setOf(
                DownloadState.NEEDS_SOURCE_ACTION,
                DownloadState.WAITING_NETWORK,
                DownloadState.FAILED,
            )
        }?.error
        val state = when {
            states.any { it == DownloadState.NEEDS_SOURCE_ACTION } ->
                DownloadState.NEEDS_SOURCE_ACTION
            states.any { it == DownloadState.WAITING_NETWORK } -> DownloadState.WAITING_NETWORK
            states.any { it == DownloadState.RUNNING } -> DownloadState.RUNNING
            states.any { it == DownloadState.QUEUED } -> DownloadState.QUEUED
            states.any { it == DownloadState.PAUSED } -> DownloadState.PAUSED
            states.any { it == DownloadState.FAILED } -> DownloadState.FAILED
            states.any { it == DownloadState.COMPLETED } -> DownloadState.COMPLETED
            else -> DownloadState.CANCELLED
        }
        return DownloadBookUi(
            bookId = book.bookId,
            bookUrl = libraryBookKey(book.installId, book.url),
            title = book.title,
            coverUrl = book.coverUrl,
            kind = DownloadKind.from(tasks.first().kind) ?: DownloadKind.TEXT,
            downloaded = downloadedChapters,
            chapterCount = chapterCount.coerceAtLeast(tasks.size),
            completedTasks = states.count { it == DownloadState.COMPLETED },
            taskCount = tasks.size,
            state = state,
            error = firstError,
            sizeBytes = sizeBytes,
            lastActivityAt = tasks.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) } ?: 0L,
        )
    }
}
