package dev.eireader.app.features.book.data

import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.app.features.translation.data.ChapterTranslationConfig
import dev.eireader.app.features.translation.data.ChapterTranslationPlanner
import dev.eireader.app.features.translation.data.TranslationMode
import dev.eireader.app.features.translation.domain.TranslationRequest
import dev.eireader.core.local.exportStreaming
import dev.eireader.core.log.EiLog
import dev.eireader.core.reader.html.ReaderHtmlParser
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleTarget
import dev.eireader.core.text.applyRulesFor
import dev.eireader.translator.PromptSpec
import java.io.File
import java.io.OutputStream
import java.net.URI
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What an EPUB export writes: source only, cached translation, or both. */
enum class EpubTranslationMode { Original, Translated, Bilingual }

/** Outcome of one EPUB export; [Failure.message] is diagnostic only. */
sealed interface EpubExportResult {
    data class Success(val chaptersWritten: Int) : EpubExportResult
    data object NoChapters : EpubExportResult
    data class Failure(val message: String) : EpubExportResult
}

/**
 * Writes a book through the core streaming EPUB writer.
 *
 * Only chapters the library holds locally (`downloaded`, or every chapter of a
 * local file book, marked `offline`) are written; the remote source is never
 * asked for a chapter. The tool badge counts the same chapters, so the export
 * is offline, matches what the screen promises and has a real progress total.
 *
 * Dependencies stay lambdas so the exporter is testable without Room, the
 * plugin runtime or the reader graph:
 * - [coverLoader] reads the local cover cached by BookCoverStore;
 * - [fetchImage] fetches remote artwork with the plugin's sourceId/headers;
 * - [translationsFor] resolves already-cached translations for a chapter
 *   (reader L1 state or Room L2 cache); no translation is ever started here.
 */
class BookEpubExporter(
    private val provider: BookDataProvider,
    private val chapterBodyLoader: suspend (bookUrl: String, chapterIndex: Int) -> String? =
        { _, _ -> null },
    private val coverLoader: suspend (bookUrl: String) -> ByteArray? = { null },
    private val fetchImage: suspend (sourceId: String, url: String) -> ByteArray? = { _, _ -> null },
    private val translationsFor:
        suspend (bookUrl: String, chapterUrl: String, html: String) -> Map<Int, String>? =
        { _, _, _ -> null },
    private val sourceIdFor: (bookUrl: String) -> String = { "" },
    private val rulesFor: (bookUrl: String) -> List<RegexRule> = { emptyList() },
) {
    /**
     * [title] is the display name the caller chose (it carries the language and
     * "Original"/"Translated" tag exactly like the file name), [language] the
     * BCP47 code for dc:language. Both fall back to the book's own metadata so
     * a library without them still exports valid EPUB metadata.
     */
    suspend fun export(
        bookUrl: String,
        mode: EpubTranslationMode,
        outputStream: OutputStream,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        title: String? = null,
        language: String? = null,
    ): EpubExportResult = withContext(Dispatchers.IO) {
        val details = try {
            provider.book(bookUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext EpubExportResult.Failure(e.message ?: "Failed to load book details")
        } ?: return@withContext EpubExportResult.Failure("Book details are unavailable")

        val chapters = try {
            provider.chapters(bookUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext EpubExportResult.Failure(e.message ?: "Failed to load chapters")
        }

        val sourceId = sourceIdFor(bookUrl)
        // Only chapters the library already holds locally are exported: remote
        // ones with a download row, and every chapter of a local file book
        // (`offline`). The remote source is never asked for a chapter: a
        // fallback fetch turned export into a silent full-book download with no
        // progress, and the tile badge counts the same way.
        val chaptersToWrite = chapters.filter { it.downloaded || it.offline }
        if (chaptersToWrite.isEmpty()) return@withContext EpubExportResult.NoChapters

        // Remote artwork is best-effort: an unreachable image host must not turn
        // a local export into hours of sequential 10s timeouts. Past the budget
        // the original src is kept, exactly like a failed download.
        val remoteImageDeadline = System.currentTimeMillis() + REMOTE_IMAGE_BUDGET_MS

        // Cleanup rules run per block in renderChapterXhtml: Original rules on
        // the source text, Translation rules on the plain translated text.
        val rules = rulesFor(bookUrl)
        val sourceLanguage = languageTag(details.originLanguage)?.lowercase(Locale.US)
        val targetLanguage = languageTag(language)?.lowercase(Locale.US)

        var written = 0
        var missing = 0
        val chapterLoader: suspend (Int, Int) -> List<Pair<String, String>> = { offset, count ->
            val end = minOf(offset + count, chaptersToWrite.size)
            if (offset >= end) {
                emptyList()
            } else {
                chaptersToWrite.subList(offset, end).mapNotNull { chapter ->
                    val sourceText = try {
                        // Local file books have no download rows: their body
                        // lives in the on-device reader source (imported copy or
                        // SAF document), which is still a local read.
                        chapterBodyLoader(bookUrl, chapter.index)
                            ?: if (chapter.offline) {
                                provider.chapterContent(bookUrl, chapter.index)?.html
                            } else {
                                null
                            }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    // A stale local flag (file deleted or moved) is skipped and
                    // never fetched remotely: export stays offline.
                    if (sourceText.isNullOrBlank()) {
                        missing++
                        return@mapNotNull null
                    }
                    val chapterUrl = chapter.url ?: "$bookUrl#chapter=${chapter.index}"
                    val blocks = ReaderHtmlParser.parseDocument(
                        resolveImageSources(sourceText, chapterUrl),
                        chapterUrl,
                    )
                    // Original mode never even touches the translation cache:
                    // export stays read-only and offline in every mode.
                    val translations: Map<Int, String> = if (mode == EpubTranslationMode.Original) {
                        emptyMap()
                    } else {
                        try {
                            // The resolver keys the cache off the ORIGINAL html:
                            // ReaderScreen stores sourceHash from this exact text,
                            // not from the image-resolved copy. The planner
                            // applies the Original rules itself.
                            translationsFor(bookUrl, chapterUrl, sourceText)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }.orEmpty()
                    }
                    val html = renderChapterXhtml(
                        blocks = blocks,
                        translations = translations,
                        rules = rules,
                        mode = mode,
                        sourceLanguage = sourceLanguage,
                        targetLanguage = targetLanguage,
                    )
                    val title = applyRulesFor(rules, chapter.title, RegexRuleTarget.Original)
                        .ifBlank { "Chapter ${chapter.index}" }
                    title to html
                }
            }
        }

        val cover = try {
            coverLoader(bookUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        try {
            exportStreaming(
                outputStream = outputStream,
                bookTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                    ?: details.title.ifBlank { "book" },
                // dc:language must be a BCP47 code ("en"), never a display name:
                // normalize whatever the caller or the source metadata says.
                language = (languageTag(language) ?: languageTag(details.originLanguage))
                    ?.lowercase(Locale.US)
                    ?: "und",
                totalChapters = chaptersToWrite.size,
                chapterLoader = chapterLoader,
                coverBytes = cover,
                description = details.description,
                creator = details.author,
                subjects = details.genres,
                imageByteLoader = { src ->
                    try {
                        when {
                            src.startsWith("file:") -> readFileUrlBytes(src)
                            src.startsWith("http://") || src.startsWith("https://") ->
                                if (System.currentTimeMillis() > remoteImageDeadline) {
                                    null
                                } else {
                                    fetchImage(sourceId, src)
                                        ?.takeIf { it.size <= MAX_EXPORT_IMAGE_BYTES }
                                }
                            else -> null
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                },
                onProgress = { done, total ->
                    written = done
                    onProgress(done, total)
                },
                // Every block is already rule-clean and pre-rendered as escaped
                // XHTML (spans/b/i, bilingual pairs): the core writer only
                // embeds images, never strips or transforms the body again.
                textTransform = { text -> text },
                xhtmlBodies = true,
            )
            if (missing > 0) {
                EiLog.event(
                    "book",
                    "epub-skip",
                    "book" to EiLog.idHash(bookUrl),
                    "missing" to missing,
                    "written" to written,
                )
            }
            EpubExportResult.Success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            // The core writer refuses a book with nothing written (stale
            // "downloaded" rows). Only that case is "nothing local to export";
            // any other argument failure stays a visible error.
            if (written > 0) {
                return@withContext EpubExportResult.Failure(e.message ?: "EPUB export failed")
            }
            EiLog.event(
                "book",
                "epub-empty",
                "book" to EiLog.idHash(bookUrl),
                "chapters" to chaptersToWrite.size,
                "missing" to missing,
            )
            EpubExportResult.NoChapters
        } catch (e: Exception) {
            EpubExportResult.Failure(e.message ?: "EPUB export failed")
        }
    }
}

/**
 * Block-based chapter XHTML shared by every export mode. Source blocks keep
 * their inline spans (`<b>`/`<i>`) and receive Original rules; cached
 * translations are parsed as tiny inline markup, receive Translation rules on
 * their plain text, and lose spans when a rule rewrites the text. Images appear
 * once in every mode (with Original-rule-cleaned alt text).
 */
internal fun renderChapterXhtml(
    blocks: List<ReaderBlock>,
    translations: Map<Int, String>,
    rules: List<RegexRule>,
    mode: EpubTranslationMode,
    sourceLanguage: String? = null,
    targetLanguage: String? = null,
): String = buildString {
    for (block in blocks) {
        when (block.kind) {
            BlockKind.Heading, BlockKind.Paragraph -> {
                val heading = block.kind == BlockKind.Heading
                val src = sourceXhtml(block, rules)
                val translated = if (mode == EpubTranslationMode.Original) {
                    null
                } else {
                    translations[block.id.index]
                        ?.takeIf { it.isNotBlank() }
                        ?.let { translationXhtml(it, rules) }
                }
                when (mode) {
                    EpubTranslationMode.Original ->
                        appendBlock(heading, cssClass = null, lang = null, content = src)
                    EpubTranslationMode.Translated ->
                        appendBlock(heading, cssClass = null, lang = null, content = translated ?: src)
                    EpubTranslationMode.Bilingual -> {
                        appendBlock(
                            heading,
                            cssClass = "ei-src",
                            lang = if (heading) null else sourceLanguage,
                            content = src,
                        )
                        if (translated != null) {
                            appendBlock(
                                heading,
                                cssClass = "ei-tr",
                                lang = if (heading) null else targetLanguage,
                                content = translated,
                            )
                        }
                    }
                }
            }
            BlockKind.Image -> block.imageRef?.takeIf { it.isNotBlank() }?.let { src ->
                val alt = applyRulesFor(rules, block.original, RegexRuleTarget.Original)
                if (isNotEmpty()) appendLine()
                append("<p><img src=\"").append(htmlEscape(src))
                    .append("\" alt=\"").append(htmlEscape(alt)).append("\"/></p>")
            }
            BlockKind.Divider -> Unit
        }
    }
}

private fun sourceXhtml(block: ReaderBlock, rules: List<RegexRule>): String {
    val original = block.original
    val text = applyRulesFor(rules, original, RegexRuleTarget.Original)
    return if (text == original) {
        InlineMarkup.toXhtml(text, block.inlineSpans, ::htmlEscape)
    } else {
        // Rules changed the text: stored span offsets no longer match.
        htmlEscape(text)
    }
}

private fun translationXhtml(raw: String, rules: List<RegexRule>): String {
    val parsed = InlineMarkup.parse(raw)
    val text = applyRulesFor(rules, parsed.text, RegexRuleTarget.Translation)
    return if (text == parsed.text) {
        InlineMarkup.toXhtml(text, parsed.spans, ::htmlEscape)
    } else {
        htmlEscape(text)
    }
}

private fun StringBuilder.appendBlock(
    heading: Boolean,
    cssClass: String?,
    lang: String?,
    content: String,
) {
    if (isNotEmpty()) appendLine()
    val tag = if (heading) "h2" else "p"
    append('<').append(tag)
    if (cssClass != null) append(" class=\"").append(cssClass).append('"')
    if (lang != null) append(" lang=\"").append(htmlEscape(lang)).append('"')
    append('>').append(content).append("</").append(tag).append('>')
}

/**
 * Swaps text blocks for ready translations while preserving every image block
 * in its original position. Block indices are exactly the ones the reader's
 * TranslationController uses (ReaderHtmlParser.parseDocument), so only cached
 * results for the current chapter apply.
 */
internal fun translatedChapterHtml(
    html: String,
    chapterUrl: String,
    translations: Map<Int, String>,
    rules: List<RegexRule> = emptyList(),
): String {
    if (html.isBlank()) return html
    // Nothing to swap and nothing to clean: keep the source bytes as they are.
    if (translations.isEmpty() && rules.none { it.enabled && it.pattern.isNotBlank() }) return html
    // Text is parsed as-is (parseDocument cleans it exactly like the reader);
    // only relative image srcs are resolved up front, because the parser's own
    // resolveImageUrl handles http(s) chapter URLs only.
    val blocks = ReaderHtmlParser.parseDocument(resolveImageSources(html, chapterUrl), chapterUrl)
    if (blocks.isEmpty()) return html
    val body = renderChapterXhtml(blocks, translations, rules, EpubTranslationMode.Translated)
    return body.ifBlank { html }
}

/**
 * Builds the exact TranslationRequest the reader saves to Room, from the
 * chapter HTML alone: same block parsing, source hash, and current pipeline version.
 * Passing this request to RoomTranslationCache
 * only ever reads COMPLETE rows; it never submits a translation job.
 *
 * Returns null when translation is off/misconfigured or the chapter has no
 * translatable text blocks.
 */
internal fun cachedTranslationRequest(
    bookUrl: String,
    chapterUrl: String,
    html: String,
    mode: TranslationMode,
    prompt: PromptSpec?,
): TranslationRequest? = ChapterTranslationPlanner.requestFromHtml(
    bookUrl = bookUrl,
    chapterUrl = chapterUrl,
    html = html,
    config = ChapterTranslationConfig(mode = mode, prompt = prompt),
)

/** Reads a file:// image; anything else is left to the remote loader. */
internal fun readFileUrlBytes(src: String): ByteArray? {
    if (!src.startsWith("file:")) return null
    return runCatching {
        val file = File(URI(src))
        if (file.isFile && file.length() in 1..MAX_EXPORT_IMAGE_BYTES) file.readBytes() else null
    }.getOrNull()
}

private const val MAX_EXPORT_IMAGE_BYTES = 32L * 1024 * 1024

// Whole-export budget for remote chapter images (not per image).
private const val REMOTE_IMAGE_BUDGET_MS = 60_000L

private val ImageSrcTag = Regex(
    """(?i)(<img\b[^>]*?\bsrc\s*=\s*["'])([^"']*)(["'])""",
)

/**
 * Resolves relative <img src> values against the chapter URL before the core
 * exporter sees them. The reader parser already does this for translated
 * blocks; the original-HTML export path needs the same treatment.
 */
internal fun resolveImageSources(html: String, chapterUrl: String): String {
    if (html.isBlank() || chapterUrl.isBlank()) return html
    return ImageSrcTag.replace(html) { match ->
        val raw = match.groupValues[2].trim()
        val resolved = when {
            raw.isBlank() -> raw
            raw.startsWith("http://") || raw.startsWith("https://") ||
                raw.startsWith("data:") || raw.startsWith("file:") ||
                raw.startsWith("content:") -> raw
            raw.startsWith("//") -> "https:$raw"
            else -> runCatching { URI(chapterUrl).resolve(raw).toString() }.getOrDefault(raw)
        }
        match.groupValues[1] + resolved + match.groupValues[3]
    }
}

/**
 * Human-safe EPUB file name: "<title>[<LANG> Original|Translated|Bilingual].epub"
 * with path/reserved chars cut. The language tag keeps each export mode of one
 * book apart instead of overwriting the others.
 */
internal fun epubFileName(
    title: String,
    languageCode: String? = null,
    mode: EpubTranslationMode = EpubTranslationMode.Original,
): String {
    val base = title.trim()
        .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
        .replace(Regex("\\s+"), " ")
        .trim(' ', '.')
        .take(120)
        .ifBlank { "book" }
    return "$base${epubLanguageTag(languageCode, mode)}.epub"
}

/**
 * Display title carried into the EPUB metadata, so a local reader shows
 * "Shadow Slave[RU Translated]" instead of a bare title that hides which
 * mode the file is.
 */
internal fun epubDisplayTitle(
    title: String,
    languageCode: String? = null,
    mode: EpubTranslationMode = EpubTranslationMode.Original,
): String = title.trim().ifBlank { "book" } + epubLanguageTag(languageCode, mode)

private fun epubLanguageTag(languageCode: String?, mode: EpubTranslationMode): String {
    val label = when (mode) {
        EpubTranslationMode.Original -> "Original"
        EpubTranslationMode.Translated -> "Translated"
        EpubTranslationMode.Bilingual -> "Bilingual"
    }
    return languageCode?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { "[${it.uppercase(Locale.US)} $label]" }
        .orEmpty()
}

/**
 * ISO code for the language a book or a translation mode reports. Plugins send
 * either a code ("en", "eng") or a display name ("English", "Korean"); an
 * unknown value yields null and the file name just omits the tag.
 */
internal fun languageTag(value: String?): String? {
    val raw = value?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.length in 2..3 && raw.all { it in 'a'..'z' || it in 'A'..'Z' }) {
        return raw.uppercase(Locale.US)
    }
    // shortcut: reverse lookup over the JDK's ISO table, enough for the display
    // names plugins send; extend with an explicit map if a source returns
    // regional names ("Brazilian Portuguese").
    return IsoLanguageCodes[raw.lowercase(Locale.US)]
}

private val IsoLanguageCodes: Map<String, String> by lazy {
    Locale.getISOLanguages().associate { code ->
        Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.US) to
            code.uppercase(Locale.US)
    }
}

internal fun htmlEscape(text: String): String = buildString(text.length) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            // XML 1.0 forbids these controls/noncharacters in XHTML text.
            '\u0000', '\u0001', '\u0002', '\u0003', '\u0004', '\u0005', '\u0006',
            '\u0007', '\u0008', '\u000B', '\u000C', '\u000E', '\u000F', '\u0010',
            '\u0011', '\u0012', '\u0013', '\u0014', '\u0015', '\u0016', '\u0017',
            '\u0018', '\u0019', '\u001A', '\u001B', '\u001C', '\u001D', '\u001E',
            '\u001F', '\uFFFE', '\uFFFF',
            -> append(' ')
            else -> append(c)
        }
    }
}
