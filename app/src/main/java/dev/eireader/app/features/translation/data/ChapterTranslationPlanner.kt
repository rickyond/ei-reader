package dev.eireader.app.features.translation.data

import dev.eireader.data.library.bookKeyUrl
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.domain.TranslationRequest
import dev.eireader.core.reader.html.ReaderHtmlParser
import dev.eireader.core.text.RegexRuleTarget
import dev.eireader.core.text.applyRulesFor
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.PromptSpec
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationRevision
import dev.eireader.translator.TranslationUnit
import dev.eireader.translator.internal.defaultTranslationPromptTemplate
import dev.eireader.translator.usesLlmPrompt

/** One resolved translation mode + the prompt the reader/book page uses. */
data class ChapterTranslationConfig(
    val mode: TranslationMode,
    val prompt: PromptSpec?,
)

/**
 * Single place that turns a parsed chapter (or its HTML) into the exact
 * TranslationRequest the reader and the book-list bulk action submit. Keeping
 * the parser, block filter, prompt and revision here means both paths persist
 * compatible translation rows for the same chapter.
 */
object ChapterTranslationPlanner {

    /** Cache identity for persisted reader translations; bump with the parser. */
    const val PIPELINE_VERSION = "reader-3-terms"

    /**
     * Placeholder source hash on a download-intent row: the body is not
     * downloaded yet, so the real block hash cannot be computed. The worker
     * replaces it before the first provider call; it never reaches COMPLETE.
     */
    const val PENDING_SOURCE_HASH = "PENDING"

    /**
     * Stable source identity for the translation cache. [List.hashCode] cannot
     * be used: [ReaderBlock] includes [BlockKind], and enum hash codes are
     * identity-based, so the key changed on every process start and the disk
     * cache never hit.
     */
    fun sourceHash(blocks: List<ReaderBlock>): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        blocks.forEach { block ->
            digest.update(block.id.index.toString().toByteArray())
            digest.update(0)
            digest.update(block.kind.name.toByteArray())
            digest.update(0)
            digest.update(block.original.toByteArray())
            digest.update(0)
            digest.update(block.imageRef.orEmpty().toByteArray())
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Starts the book-glossary section appended by [composePrompt]. */
    const val GLOSSARY_MARKER = "\n\n--- EI READER BOOK GLOSSARY ---"

    /** Assembled literary prompt version; bump to re-translate every chapter. */
    const val PROMPT_VERSION = "ei-reader-literary-v6"

    /**
     * Cache identity of a prompt: the glossary section is content, not identity.
     * Auto-harvest grows the glossary after every translated chapter, so hashing
     * it invalidated the whole book's rows each time and finished text fell back
     * to the source while the chapter was re-translated.
     */
    fun promptIdentity(prompt: PromptSpec?): String {
        val body = prompt?.text.orEmpty().substringBefore(GLOSSARY_MARKER)
        // A blank body is rendered as the built-in template, so enabling the
        // first glossary term must not change which rows a chapter owns.
        val normalized = body.ifBlank { defaultTranslationPromptTemplate() }
        val version = prompt?.version.orEmpty().ifBlank { PROMPT_VERSION }
        return normalized + "\u0000" + version
    }

    /**
     * Identity of the actual prompt text, glossary included. The block memory
     * must follow glossary edits: a hit made before a term was added would
     * otherwise be served, and persisted, against the new glossary.
     */
    fun promptContentHash(prompt: PromptSpec?): String =
        sha256(prompt?.text.orEmpty() + "\u0000" + prompt?.version.orEmpty())

    /** Same identity RoomTranslationCache stores; one place, no drift. */
    fun promptHash(prompt: PromptSpec?): String = sha256(promptIdentity(prompt))

    private fun sha256(text: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(text.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

    /** The active book config, or null when the pair/provider is not usable. */
    fun config(bookUrl: String, mode: TranslationMode?): ChapterTranslationConfig? {
        if (mode == null || !mode.hasPair) return null
        if (ProviderId.from(mode.provider) == null) return null
        if (runCatching { LanguageCode.parse(mode.target) }.getOrNull() == null) return null
        val actualUrl = bookKeyUrl(bookUrl)
        val novelPrompt = AppSettings.novelPrompts.firstOrNull {
            it.bookUrl == bookUrl || it.bookUrl == actualUrl
        }
        val glossary = effectiveBookGlossary(bookUrl, mode.source)
        val prompt = composePrompt(
            base = AppSettings.activePrompt,
            override = novelPrompt?.prompt.orEmpty(),
            append = novelPrompt?.append == true,
            glossary = glossary,
            targetLanguage = mode.target,
        )
        return ChapterTranslationConfig(mode = mode, prompt = prompt)
    }

    fun request(document: ReaderDocument, config: ChapterTranslationConfig): TranslationRequest? {
        val body = document.bodyBlocks()
        return request(
            bookUrl = document.bookUrl,
            chapterUrl = document.chapterUrl,
            blocks = body,
            config = config,
            // Hash every parsed block, not only the units: requestFromHtml
            // parses the same document and must hit the same cache row.
            sourceHash = sourceHash(document.blocks),
        )
    }

    fun requestFromHtml(
        bookUrl: String,
        chapterUrl: String,
        html: String,
        config: ChapterTranslationConfig,
    ): TranslationRequest? {
        // Match the reader pipeline: cleanup rules are applied before the
        // request is built, so a translated unit is keyed to the same source
        // text the reader shows.
        val rules = AppSettings.effectiveRules(bookUrl)
        val blocks = ReaderHtmlParser.parseDocument(html, chapterUrl)
            .map { block ->
                block.copy(
                    original = applyRulesFor(rules, block.original, RegexRuleTarget.Original),
                )
            }
        return request(
            bookUrl = bookUrl,
            chapterUrl = chapterUrl,
            blocks = blocks,
            config = config,
            sourceHash = sourceHash(blocks),
        )
    }

    fun request(
        bookUrl: String,
        chapterUrl: String,
        blocks: List<ReaderBlock>,
        config: ChapterTranslationConfig,
        sourceHash: String = sourceHash(blocks),
    ): TranslationRequest? {
        val mode = config.mode
        if (!mode.hasPair) return null
        val provider = ProviderId.from(mode.provider) ?: return null
        val target = runCatching { LanguageCode.parse(mode.target) }.getOrNull() ?: return null
        val source = runCatching { LanguageCode.parse(mode.source) }.getOrNull()
        val prompt = config.prompt
        val units = blocks
            .filter { it.kind == BlockKind.Heading || it.kind == BlockKind.Paragraph }
            .mapNotNull { block ->
                val original = block.original
                val start = original.indexOfFirst { !it.isWhitespace() }
                if (start < 0) return@mapNotNull null
                val end = original.indexOfLast { !it.isWhitespace() } + 1
                val plain = original.substring(start, end)
                val text = if (provider.usesLlmPrompt && block.inlineSpans.isNotEmpty()) {
                    val spans = block.inlineSpans.mapNotNull { span ->
                        val clippedStart = (span.start - start).coerceIn(0, plain.length)
                        val clippedEnd = (span.end - start).coerceIn(0, plain.length)
                        if (clippedStart >= clippedEnd) null
                        else span.copy(start = clippedStart, end = clippedEnd)
                    }
                    InlineMarkup.wrap(plain, spans)
                } else {
                    plain
                }
                TranslationUnit(id = block.id.index.toString(), text = text)
            }
        if (units.isEmpty()) return null

        return TranslationRequest(
            bookId = bookUrl.hashCode().toLong(),
            bookUrl = bookUrl,
            chapterUrl = chapterUrl,
            units = units,
            source = source,
            target = target,
            provider = provider,
            prompt = prompt,
            revision = TranslationRevision(
                sourceHash = sourceHash,
                pipelineVersion = PIPELINE_VERSION,
            ),
        )
    }
}
