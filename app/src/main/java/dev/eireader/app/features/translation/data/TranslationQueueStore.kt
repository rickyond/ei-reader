package dev.eireader.app.features.translation.data

import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.ChapterBodyEntity
import dev.eireader.data.library.ChapterEntity
import dev.eireader.data.library.ChapterTranslationEntity
import dev.eireader.data.library.ChapterTranslationQueueRow
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.TranslationBlockEntity

/**
 * Persistence seam for the download-triggered translation queue. Room is the
 * production implementation; tests use an in-memory fake. The queue lives in
 * the existing `chapter_translations` table, so no schema bump is involved.
 */
interface TranslationQueueStore {
    suspend fun book(bookId: Long): BookEntity?
    suspend fun chapter(chapterId: Long): ChapterEntity?
    suspend fun body(chapterId: Long): ChapterBodyEntity?
    suspend fun hasPages(chapterId: Long): Boolean
    suspend fun downloadState(chapterId: Long): String?
    suspend fun queueRows(bookId: Long): List<ChapterTranslationQueueRow>
    suspend fun latest(
        chapterId: Long,
        source: String,
        target: String,
        provider: String,
        promptHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity?
    suspend fun save(row: ChapterTranslationEntity): Long
    suspend fun blocks(translationId: Long): List<TranslationBlockEntity>
    suspend fun delete(translationId: Long)
    /** Deletes a stale queue row, leaving a reader-finished COMPLETE row intact. */
    suspend fun deleteIfNotComplete(translationId: Long): Boolean
    /** Latest COMPLETE row with blocks for this config, from any provider. */
    suspend fun latestCompleteAnyProvider(
        chapterId: Long,
        source: String,
        target: String,
        promptHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity?

    /** Exact cache row for the real (post-download) source hash. */
    suspend fun exact(
        chapterId: Long,
        source: String,
        target: String,
        provider: String,
        promptHash: String,
        sourceHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity?
}

class RoomTranslationQueueStore(
    private val library: LibraryRepository,
) : TranslationQueueStore {
    override suspend fun book(bookId: Long): BookEntity? = library.book(bookId)

    override suspend fun chapter(chapterId: Long): ChapterEntity? = library.chapter(chapterId)

    override suspend fun body(chapterId: Long): ChapterBodyEntity? = library.chapterBody(chapterId)

    override suspend fun hasPages(chapterId: Long): Boolean = library.chapterPage(chapterId) != null

    override suspend fun downloadState(chapterId: Long): String? =
        library.downloadTaskForChapter(chapterId)?.state

    override suspend fun queueRows(bookId: Long): List<ChapterTranslationQueueRow> =
        library.chapterTranslationQueueRows(bookId)

    override suspend fun latest(
        chapterId: Long,
        source: String,
        target: String,
        provider: String,
        promptHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity? = library.latestChapterTranslation(
        chapterId = chapterId,
        source = source,
        target = target,
        provider = provider,
        promptHash = promptHash,
        pipelineVersion = pipelineVersion,
    )

    override suspend fun save(row: ChapterTranslationEntity): Long =
        library.saveChapterTranslation(row)

    override suspend fun blocks(translationId: Long): List<TranslationBlockEntity> =
        library.translationBlocks(translationId)

    override suspend fun delete(translationId: Long) = library.deleteChapterTranslation(translationId)

    override suspend fun deleteIfNotComplete(translationId: Long): Boolean =
        library.deleteChapterTranslationIfNotComplete(translationId) > 0

    override suspend fun latestCompleteAnyProvider(
        chapterId: Long,
        source: String,
        target: String,
        promptHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity? = library.chapterTranslationAnyProviderAnySource(
        chapterId = chapterId,
        source = source,
        target = target,
        promptHash = promptHash,
        pipelineVersion = pipelineVersion,
    )

    override suspend fun exact(
        chapterId: Long,
        source: String,
        target: String,
        provider: String,
        promptHash: String,
        sourceHash: String,
        pipelineVersion: String,
    ): ChapterTranslationEntity? = library.chapterTranslation(
        chapterId = chapterId,
        source = source,
        target = target,
        provider = provider,
        promptHash = promptHash,
        sourceHash = sourceHash,
        pipelineVersion = pipelineVersion,
    )
}
