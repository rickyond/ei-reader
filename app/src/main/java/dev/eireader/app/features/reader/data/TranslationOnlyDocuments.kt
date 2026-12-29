package dev.eireader.app.features.reader.data

import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.app.features.reader.document.SentenceSplitter
import dev.eireader.core.log.EiLog
import dev.eireader.core.text.RegexRuleTarget
import dev.eireader.core.text.applyRulesFor
import dev.eireader.data.library.BookEntity
import dev.eireader.data.library.ChapterEntity
import dev.eireader.data.library.ChapterTranslationEntity
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.TranslationBlockEntity
import dev.eireader.feature.reader.api.ReaderTextRules
import dev.eireader.translator.LanguageCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Builds a readable document from cached translated blocks when the original
 * chapter cannot be loaded. Each stored block becomes a paragraph whose
 * "original" is the translated text, so selection, search and TTS have
 * something to point at.
 */
internal fun translationOnlyDocument(
    bookUrl: String,
    chapterIndex: Int,
    chapterUrl: String,
    title: String,
    blocks: List<TranslationBlockEntity>,
): ReaderDocument? {
    val readable = blocks
        .sortedBy { it.blockIndex }
        .map { block -> block to InlineMarkup.parse(block.translatedText) }
        .filter { (_, parsed) -> parsed.text.isNotBlank() }
    if (readable.isEmpty()) return null
    return ReaderDocument(
        bookUrl = bookUrl,
        chapterUrl = chapterUrl,
        chapterIndex = chapterIndex,
        title = title,
        blocks = readable.map { (block, parsed) ->
            ReaderBlock(
                id = BlockId(chapterUrl, block.blockIndex),
                kind = BlockKind.Paragraph,
                original = parsed.text,
                sentences = SentenceSplitter.spans(parsed.text),
                inlineSpans = parsed.spans,
            )
        },
        translationOnly = true,
    )
}

/** Translation-stage cleanup applied before a synthetic document is built. */
internal fun cleanTranslationOnlyBlocks(
    bookUrl: String,
    blocks: List<TranslationBlockEntity>,
): List<TranslationBlockEntity> {
    if (blocks.isEmpty()) return blocks
    val cleaned = cleanTranslatedBlocks(
        bookUrl,
        blocks.associate { it.blockIndex to it.translatedText },
    )
    return blocks.map { block ->
        block.copy(translatedText = cleaned[block.blockIndex] ?: block.translatedText)
    }
}

/** Same value the planner stores, so a cached query matches exactly. */
internal fun normalizedPair(source: String, target: String): Pair<String, String> =
    normalized(source) to normalized(target)

private fun normalized(value: String): String =
    runCatching { LanguageCode.parse(value).value }.getOrElse { "" }

internal class TranslationOnlyDocuments(
    private val bookById: suspend (Long) -> BookEntity?,
    private val bookIdByUrl: suspend (String) -> Long?,
    private val chapterByIndex: suspend (Long, Int) -> ChapterEntity?,
    private val latest:
        suspend (Long, String, String, String, String, String?, String) -> ChapterTranslationEntity?,
    private val latestAnyProvider:
        suspend (Long, String, String, String, String?, String) -> ChapterTranslationEntity? =
        { _, _, _, _, _, _ -> null },
    private val blocks: suspend (Long) -> List<TranslationBlockEntity>,
    private val clean: (String, List<TranslationBlockEntity>) -> List<TranslationBlockEntity> =
        ::cleanTranslationOnlyBlocks,
    private val textRules: ReaderTextRules = AppReaderTextRules(),
) {
    constructor(library: LibraryRepository) : this(
        bookById = { library.book(it) },
        bookIdByUrl = library::bookIdByUrlUnique,
        chapterByIndex = library::chapterByIndex,
        latest = library::latestCompleteChapterTranslationForProvider,
        latestAnyProvider = library::latestCompleteChapterTranslationAnyProvider,
        blocks = library::translationBlocks,
    )

    suspend fun load(
        bookUrl: String,
        chapterIndex: Int,
        source: String,
        target: String,
        provider: String,
        promptHash: String,
        sourceHash: String?,
        pipelineVersion: String,
    ): ReaderDocument? {
        val (sourceCode, targetCode) = normalizedPair(source, target)
        val bookId = bookIdByUrl(bookUrl) ?: return null
        val book = bookById(bookId) ?: return null
        if (book.contentType.equals(ContentType.Manga.name, ignoreCase = true) ||
            book.contentType.equals(ContentType.Video.name, ignoreCase = true)
        ) {
            return null
        }
        val chapter = chapterByIndex(bookId, chapterIndex) ?: return null
        // A blockless COMPLETE row of the active provider must not hide a
        // usable row, including one cached by another provider.
        val hit = latest(
            chapter.chapterId,
            sourceCode,
            targetCode,
            provider,
            promptHash,
            sourceHash,
            pipelineVersion,
        )?.takeIf { it.status.equals("COMPLETE", ignoreCase = true) }
            ?.let { row -> row to blocks(row.translationId) }
            ?.takeIf { (_, cached) -> cached.isNotEmpty() }
            ?: latestAnyProvider(
                chapter.chapterId,
                sourceCode,
                targetCode,
                promptHash,
                sourceHash,
                pipelineVersion,
            )?.let { row -> row to blocks(row.translationId) }
                ?.takeIf { (_, cached) -> cached.isNotEmpty() }
            ?: return null
        val (row, rawBlocks) = hit
        return withContext(Dispatchers.Default) {
            val cleanedBlocks = clean(bookUrl, rawBlocks)
            val title = applyRulesFor(
                textRules.effectiveRules(bookUrl),
                chapter.title,
                RegexRuleTarget.Original,
            )
            val document = translationOnlyDocument(
                bookUrl = bookUrl,
                chapterIndex = chapterIndex,
                chapterUrl = chapter.url,
                title = title,
                blocks = cleanedBlocks,
            ) ?: return@withContext null
            val span = rawBlocks.maxOf { it.blockIndex } - rawBlocks.minOf { it.blockIndex } + 1
            if (rawBlocks.size < span) {
                EiLog.w(
                    "translation",
                    "translation-only sparse chapterIndex=$chapterIndex " +
                        "blocks=${document.blocks.size} raw=${rawBlocks.size} span=$span",
                )
            } else {
                EiLog.d(
                    "translation",
                    "translation-only chapterIndex=$chapterIndex blocks=${document.blocks.size}",
                )
            }
            // Row write time; only a pagination cache key, not a source revision.
            document.copy(revision = row.updatedAt)
        }
    }
}
