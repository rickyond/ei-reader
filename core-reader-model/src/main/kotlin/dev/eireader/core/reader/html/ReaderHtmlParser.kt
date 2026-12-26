package dev.eireader.core.reader.html

import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineStyleSpan
import dev.eireader.app.features.reader.document.ReaderBlock as DocumentBlock
import dev.eireader.app.features.reader.document.SentenceSplitter
import dev.eireader.core.text.normalizeAngles
import java.net.URI

object ReaderHtmlParser {
    private val blockTag = Regex(
        "(?is)<(h[1-3]|p|div|li)\\b[^>]*>(.*?)</\\1>",
    )

    // Real HTML tags carry a known name (boolean attributes included) or an
    // attribute with a value. A one-word literal like <Alice> is not a tag:
    // chat handles and LitRPG prose must survive and become ⟨Alice⟩.
    private val KNOWN_HTML_TAGS = listOf(
        "a", "abbr", "article", "aside", "audio", "b", "bdi", "bdo", "big", "blockquote",
        "body", "br", "caption", "center", "cite", "code", "col", "colgroup", "dd", "del",
        "details", "dfn", "div", "dl", "dt", "em", "figcaption", "figure", "font", "footer",
        "h1", "h2", "h3", "h4", "h5", "h6", "head", "header", "hr", "html", "i", "iframe",
        "img", "ins", "kbd", "li", "link", "main", "mark", "marquee", "meta", "nav", "nobr",
        "noscript", "ol", "p", "path", "picture", "pre", "q", "rp", "rt", "ruby", "s", "samp",
        "script", "section", "small", "source", "span", "strike", "strong", "style", "sub",
        "summary", "sup", "svg", "table", "tbody", "td", "tfoot", "th", "thead", "time",
        "title", "tr", "track", "tt", "u", "ul", "var", "video", "wbr",
    )
    private val knownTag = Regex("(?is)</?(?:${KNOWN_HTML_TAGS.joinToString("|")})\\b[^>]*>")
    private val closingTag = Regex("(?is)</[a-z][\\w:-]*\\s*>")
    private val attributedTag =
        Regex("(?is)<[a-z][\\w:-]*(?=\\s+[a-z_:][\\w:.-]*\\s*=)[^<>]*>")
    private val declaration = Regex("(?is)<[!?][^>]*>")

    private val scriptStyle = Regex("(?is)<(script|style)\\b[^>]*>.*?</\\1>")
    // A source newline or spaces next to <br> must not survive as a second
    // newline: that would turn one line break into a paragraph break.
    private val brTag = Regex("(?i)[ \\t]*\\r?\\n?[ \\t]*<br\\s*/?>[ \\t]*\\r?\\n?")
    private val entity = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val spaces = Regex("[ \\t\\u00A0]+")
    private val imgTag = Regex("(?is)<img\\b[^>]*>")
    private val srcAttr = Regex("(?is)\\bsrc\\s*=\\s*[\"']([^\"']*)[\"']")
    private val altAttr = Regex("(?is)\\balt\\s*=\\s*[\"']([^\"']*)[\"']")
    private val tagName = Regex("(?is)^</?\\s*([a-z][\\w:-]*)")

    private val BoldTagNames = setOf("b", "strong")
    private val ItalicTagNames = setOf("i", "em", "cite")
    private val HardWrapBreaks = charArrayOf('.', '!', '?', '…', '\n')

    private data class StyledRun(val text: String, val bold: Boolean, val italic: Boolean)
    private data class StyledText(
        val text: String,
        val spans: List<InlineStyleSpan> = emptyList(),
        // Open b/i depth at the end of the chunk, so rawBlocks can carry style
        // across an <img> split inside <b>before<img/>after</b>.
        val boldDepth: Int = 0,
        val italicDepth: Int = 0,
    )
    private data class StyledPiece(val kind: String, val text: String, val spans: List<InlineStyleSpan>)

    private class StyledRunBuilder {
        private val runs = mutableListOf<StyledRun>()
        private val current = StringBuilder()
        private var curBold = false
        private var curItalic = false
        private var hasCurrent = false

        fun append(text: CharSequence, bold: Boolean, italic: Boolean) {
            if (text.isEmpty()) return
            switchStyle(bold, italic)
            current.append(text)
        }

        fun append(ch: Char, bold: Boolean, italic: Boolean) {
            switchStyle(bold, italic)
            current.append(ch)
        }

        private fun switchStyle(bold: Boolean, italic: Boolean) {
            if (!hasCurrent) {
                hasCurrent = true
                curBold = bold
                curItalic = italic
                return
            }
            if (bold == curBold && italic == curItalic) return
            if (current.isNotEmpty()) runs += StyledRun(current.toString(), curBold, curItalic)
            current.setLength(0)
            curBold = bold
            curItalic = italic
        }

        fun buildRuns(): List<StyledRun> {
            if (hasCurrent && current.isNotEmpty()) runs += StyledRun(current.toString(), curBold, curItalic)
            return runs
        }
    }

    private data class RawBlock(
        val kind: BlockKind,
        val text: String,
        val spans: List<InlineStyleSpan> = emptyList(),
        val imageRef: String? = null,
    )

    // One malformed EPUB paragraph can contain a whole chapter (a 1.4 MB <p>
    // was enough to OOM Compose TextLayout/semantics). Keep one Text bounded:
    // a single paragraph above this size is hard-wrapped at sentence or
    // whitespace boundaries so translation/TTS units stay meaningful.
    private const val MAX_BLOCK_CHARS = 4_000

    // Formatting is dropped above this raw block size: malformed chapters can
    // ship a multi-megabyte "<p>" and building runs for all of it OOMs before
    // hard-wrapping gets a chance to cut it.
    private const val MAX_STYLED_CHARS = 200_000

    // Feeds that ship plain text (no <p>/<br>) hand a whole chapter over as one
    // segment, and a block holding several paragraphs breaks highlight, feed
    // follow and paragraph stepping. One block is one paragraph, so split on
    // blank lines first and hard-wrap only a paragraph that is still too big.
    private val paragraphBreak = Regex("\n[ \t\r]*\n")

    internal fun splitOversized(kind: String, text: String): List<Pair<String, String>> =
        text.split(paragraphBreak).flatMap { paragraph ->
            val trimmed = paragraph.trim()
            when {
                trimmed.isEmpty() -> emptyList()
                trimmed.length <= MAX_BLOCK_CHARS -> listOf(kind to trimmed)
                else -> hardWrap(kind, trimmed)
            }
        }

    private fun hardWrap(kind: String, text: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var rest = text
        while (rest.length > MAX_BLOCK_CHARS) {
            val limit = MAX_BLOCK_CHARS
            var cut = rest.lastIndexOfAny(charArrayOf('.', '!', '?', '…', '\n'), startIndex = limit)
            if (cut < limit / 2) cut = rest.lastIndexOf(' ', startIndex = limit)
            if (cut < limit / 2) cut = limit
            if (cut < rest.length && (rest[cut] == '.' || rest[cut] == '!' || rest[cut] == '?' || rest[cut] == '…' || rest[cut] == '\n')) {
                cut += 1
            }
            val head = rest.substring(0, cut).trim()
            if (head.isNotEmpty()) out += kind to head
            rest = rest.substring(cut).trimStart()
        }
        if (rest.isNotEmpty()) out += kind to rest
        return out
    }

    private fun extractBlockSegments(cleanHtml: String): List<Pair<String, String>> {
        val matches = blockTag.findAll(cleanHtml).toList()
        if (matches.isEmpty()) return listOf("p" to cleanHtml)
        val segments = mutableListOf<Pair<String, String>>()
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                val gap = cleanHtml.substring(cursor, match.range.first)
                if (clean(gap).isNotBlank() || imgTag.containsMatchIn(gap)) {
                    segments += "p" to gap
                }
            }
            val tag = match.groupValues[1].lowercase()
            val inner = match.groupValues[2]
            if (tag == "div" && blockTag.containsMatchIn(inner)) {
                segments += extractBlockSegments(inner)
            } else {
                segments += tag to inner
            }
            cursor = match.range.last + 1
        }
        if (cursor < cleanHtml.length) {
            val tail = cleanHtml.substring(cursor)
            if (clean(tail).isNotBlank() || imgTag.containsMatchIn(tail)) {
                segments += "p" to tail
            }
        }
        return segments
    }

    fun parse(html: String): List<ParsedBlock> {
        val cleanHtml = stripScriptStyle(html)
        val segments = extractBlockSegments(cleanHtml)
        val blocks = segments.mapNotNull { (tag, inner) ->
            val text = clean(inner)
            when {
                text.isBlank() -> null
                tag.startsWith("h") -> ParsedBlock.Heading(text)
                else -> ParsedBlock.Paragraph(text)
            }
        }
        val bounded = blocks.flatMap { block ->
            when (block) {
                is ParsedBlock.Heading -> splitOversized("h", block.text).map { ParsedBlock.Heading(it.second) }
                is ParsedBlock.Paragraph -> splitOversized("p", block.text).map { ParsedBlock.Paragraph(it.second) }
            }
        }
        return bounded
    }

    fun parseDocument(
        html: String,
        chapterUrl: String,
        transform: (String) -> String = { it },
    ): List<DocumentBlock> {
        val cleanHtml = stripScriptStyle(html)
        val raw = extractBlockSegments(cleanHtml).flatMap { (tag, inner) ->
            rawBlocks(tag, inner, chapterUrl)
        }
        val bounded = raw.flatMap { block ->
            if (block.imageRef != null) listOf(block)
            else splitStyled(
                if (block.kind == BlockKind.Heading) "h" else "p",
                block.text,
                block.spans,
            ).map { piece ->
                block.copy(
                    kind = if (piece.kind == "h") BlockKind.Heading else block.kind,
                    text = piece.text,
                    spans = piece.spans,
                )
            }
        }
        return bounded.mapIndexed { index, block ->
            // User regex rules run before spans are computed so offsets always
            // describe the text that is actually rendered.
            val text = transform(block.text)
            // A rule that rewrote the text invalidates the stored offsets; drop
            // formatting instead of painting it over the wrong words.
            val spans = if (text == block.text) block.spans else emptyList()
            DocumentBlock(
                id = BlockId(chapterUrl, index),
                kind = block.kind,
                original = text,
                imageRef = block.imageRef,
                sentences = if (block.kind == BlockKind.Image) emptyList() else SentenceSplitter.spans(text),
                inlineSpans = spans,
            )
        }
    }

    /** Splits one block's HTML into text and image blocks, preserving order. */
    private fun rawBlocks(tag: String, content: String, chapterUrl: String): List<RawBlock> {
        val images = imgTag.findAll(content).toList()
        if (images.isEmpty()) {
            val styled = cleanWithSpans(content)
            return if (styled.text.isBlank()) emptyList() else listOf(
                RawBlock(
                    kind = if (tag.startsWith("h")) BlockKind.Heading else BlockKind.Paragraph,
                    text = styled.text,
                    spans = styled.spans,
                ),
            )
        }
        val result = mutableListOf<RawBlock>()
        var cursor = 0
        var boldDepth = 0
        var italicDepth = 0
        val kind = if (tag.startsWith("h")) BlockKind.Heading else BlockKind.Paragraph
        images.forEach { image ->
            val before = cleanWithSpans(content.substring(cursor, image.range.first), boldDepth, italicDepth)
            boldDepth = before.boldDepth
            italicDepth = before.italicDepth
            if (before.text.isNotBlank()) result += RawBlock(kind, before.text, before.spans)
            val tagText = image.value
            val src = srcAttr.find(tagText)?.groupValues?.get(1)
                ?.replace("&amp;", "&")
                ?.trim()
                .orEmpty()
            if (src.isNotEmpty()) {
                val alt = altAttr.find(tagText)?.groupValues?.get(1)?.trim().orEmpty()
                result += RawBlock(BlockKind.Image, normalizeAngles(alt), imageRef = resolveImageUrl(src, chapterUrl))
            }
            cursor = image.range.last + 1
        }
        val after = cleanWithSpans(content.substring(cursor), boldDepth, italicDepth)
        if (after.text.isNotBlank()) result += RawBlock(kind, after.text, after.spans)
        return result
    }

    private fun splitStyled(
        kind: String,
        text: String,
        spans: List<InlineStyleSpan>,
    ): List<StyledPiece> {
        val out = mutableListOf<StyledPiece>()
        var cursor = 0
        for (match in paragraphBreak.findAll(text)) {
            addStyledParagraph(kind, text, cursor, match.range.first, spans, out)
            cursor = match.range.last + 1
        }
        addStyledParagraph(kind, text, cursor, text.length, spans, out)
        return out
    }

    private fun addStyledParagraph(
        kind: String,
        text: String,
        from: Int,
        to: Int,
        spans: List<InlineStyleSpan>,
        out: MutableList<StyledPiece>,
    ) {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        if (start >= end) return
        if (end - start <= MAX_BLOCK_CHARS) {
            out += StyledPiece(kind, text.substring(start, end), sliceSpans(spans, start, end))
            return
        }
        hardWrapStyled(kind, text, start, end, spans, out)
    }

    private fun hardWrapStyled(
        kind: String,
        text: String,
        from: Int,
        to: Int,
        spans: List<InlineStyleSpan>,
        out: MutableList<StyledPiece>,
    ) {
        var start = from
        while (to - start > MAX_BLOCK_CHARS) {
            val limit = start + MAX_BLOCK_CHARS
            var cut = text.lastIndexOfAny(charArrayOf('.', '!', '?', '…', '\n'), startIndex = limit)
            if (cut < start + MAX_BLOCK_CHARS / 2) cut = text.lastIndexOf(' ', startIndex = limit)
            if (cut < start + MAX_BLOCK_CHARS / 2) cut = limit
            if (cut < to && text[cut] in HardWrapBreaks) cut += 1
            var headEnd = cut
            while (headEnd > start && text[headEnd - 1].isWhitespace()) headEnd--
            if (headEnd > start) {
                out += StyledPiece(kind, text.substring(start, headEnd), sliceSpans(spans, start, headEnd))
            }
            var next = cut
            while (next < to && text[next].isWhitespace()) next++
            start = next
        }
        if (to > start) {
            out += StyledPiece(kind, text.substring(start, to), sliceSpans(spans, start, to))
        }
    }

    private fun sliceSpans(
        spans: List<InlineStyleSpan>,
        from: Int,
        to: Int,
    ): List<InlineStyleSpan> {
        if (spans.isEmpty()) return emptyList()
        // Spans are sorted and non-overlapping in the original text; binary
        // search skips everything that ends before this piece.
        var lo = 0
        var hi = spans.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (spans[mid].end <= from) lo = mid + 1 else hi = mid
        }
        val out = mutableListOf<InlineStyleSpan>()
        var index = lo
        while (index < spans.size && spans[index].start < to) {
            val span = spans[index]
            val start = maxOf(span.start, from)
            val end = minOf(span.end, to)
            if (start < end) {
                out += InlineStyleSpan(start - from, end - from, span.bold, span.italic)
            }
            index++
        }
        return out
    }

    private fun cleanWithSpans(raw: String, boldDepth: Int = 0, italicDepth: Int = 0): StyledText {
        val active = boldDepth > 0 || italicDepth > 0
        if (raw.length > MAX_STYLED_CHARS) {
            // Formatting is still dropped, but tags must update the open
            // depths so an <img> split cannot leak or lose b/i across blocks.
            val scanned = scanStyleDepth(raw, boldDepth, italicDepth)
            return StyledText(
                clean(raw),
                boldDepth = scanned.first,
                italicDepth = scanned.second,
            )
        }
        if ('<' !in raw && !active) {
            return StyledText(
                clean(raw),
                boldDepth = boldDepth,
                italicDepth = italicDepth,
            )
        }
        val styled = styledClean(raw, boldDepth, italicDepth)
        // Keep the existing text contract as the oracle: if the styled walk
        // ever normalizes differently, fall back to plain text instead of
        // painting spans over shifted words.
        val plain = clean(raw)
        return if (styled.text == plain) {
            styled
        } else {
            StyledText(
                plain,
                boldDepth = styled.boldDepth,
                italicDepth = styled.italicDepth,
            )
        }
    }

    private fun styledClean(raw: String, initialBold: Int = 0, initialItalic: Int = 0): StyledText {
        // Same <br> rule as clean(): the surrounding source whitespace/newline
        // becomes one break. Other <br ...> tags are stripped like any tag.
        val prepared = if ('<' in raw) brTag.replace(raw, "\n") else raw
        var boldDepth = initialBold
        var italicDepth = initialItalic
        val builder = StyledRunBuilder()
        var i = 0
        while (i < prepared.length) {
            if (prepared[i] == '<') {
                val tag = matchTagAt(prepared, i)
                if (tag != null) {
                    val token = tag.value
                    val closing = token.startsWith("</")
                    val name = tagName.find(token)?.groupValues?.get(1)?.lowercase().orEmpty()
                    when {
                        name in BoldTagNames -> when {
                            closing -> boldDepth = (boldDepth - 1).coerceAtLeast(0)
                            !token.endsWith("/>") -> boldDepth++
                        }
                        name in ItalicTagNames -> when {
                            closing -> italicDepth = (italicDepth - 1).coerceAtLeast(0)
                            !token.endsWith("/>") -> italicDepth++
                        }
                    }
                    i = tag.range.last + 1
                    continue
                }
            }
            val nextLt = prepared.indexOf('<', i)
            val end = when {
                nextLt > i -> nextLt
                nextLt == i -> i + 1
                else -> prepared.length
            }
            val chunk = prepared.substring(i, end)
            val decoded = if ('&' in chunk) decodeEntities(chunk) else chunk
            builder.append(normalizeAngles(decoded), boldDepth > 0, italicDepth > 0)
            i = end
        }
        val normalized = normalizeStyledRuns(builder.buildRuns())
        return normalized.copy(boldDepth = boldDepth, italicDepth = italicDepth)
    }

    private fun scanStyleDepth(raw: String, initialBold: Int, initialItalic: Int): Pair<Int, Int> {
        var boldDepth = initialBold
        var italicDepth = initialItalic
        var i = 0
        while (i < raw.length) {
            val lt = raw.indexOf('<', i)
            if (lt < 0) break
            val tag = matchTagAt(raw, lt)
            if (tag == null) {
                i = lt + 1
                continue
            }
            val token = tag.value
            val closing = token.startsWith("</")
            val name = tagName.find(token)?.groupValues?.get(1)?.lowercase().orEmpty()
            when {
                name in BoldTagNames -> when {
                    closing -> boldDepth = (boldDepth - 1).coerceAtLeast(0)
                    !token.endsWith("/>") -> boldDepth++
                }
                name in ItalicTagNames -> when {
                    closing -> italicDepth = (italicDepth - 1).coerceAtLeast(0)
                    !token.endsWith("/>") -> italicDepth++
                }
            }
            i = tag.range.last + 1
        }
        return boldDepth to italicDepth
    }

    private fun matchTagAt(raw: String, index: Int): MatchResult? =
        declaration.matchAt(raw, index)
            ?: knownTag.matchAt(raw, index)
            ?: closingTag.matchAt(raw, index)
            ?: attributedTag.matchAt(raw, index)

    private fun normalizeStyledRuns(runs: List<StyledRun>): StyledText {
        val lines = mutableListOf<List<StyledRun>>()
        var line = StyledRunBuilder()
        var hasText = false
        var pendingSpace = false
        var spaceBold = false
        var spaceItalic = false
        var previousCr = false

        fun finishLine() {
            lines += trimTrailingWhitespace(line.buildRuns())
            line = StyledRunBuilder()
            hasText = false
            pendingSpace = false
        }

        for (run in runs) {
            for (ch in run.text) {
                if (ch == '\r' || ch == '\n') {
                    if (ch == '\n' && previousCr) {
                        previousCr = false
                        continue
                    }
                    previousCr = ch == '\r'
                    finishLine()
                    continue
                }
                previousCr = false
                if (ch == ' ' || ch == '\t' || ch == '\u00A0') {
                    if (hasText) {
                        pendingSpace = true
                        spaceBold = run.bold
                        spaceItalic = run.italic
                    }
                    continue
                }
                // clean() trims Unicode whitespace at line edges but only
                // collapses ASCII space/tab/NBSP, so mirror both rules.
                if (!hasText && ch.isWhitespace()) continue
                if (pendingSpace) {
                    line.append(' ', spaceBold, spaceItalic)
                    pendingSpace = false
                }
                hasText = true
                line.append(ch, run.bold, run.italic)
            }
        }
        finishLine()

        var from = 0
        var to = lines.size
        while (from < to && lines[from].isEmpty()) from++
        while (to > from && lines[to - 1].isEmpty()) to--
        val out = StyledRunBuilder()
        for (index in from until to) {
            if (index > from) out.append('\n', false, false)
            for (run in lines[index]) out.append(run.text, run.bold, run.italic)
        }
        return styledTextOf(out.buildRuns())
    }

    private fun trimTrailingWhitespace(runs: List<StyledRun>): List<StyledRun> {
        var end = runs.size
        while (end > 0) {
            val run = runs[end - 1]
            var cut = run.text.length
            while (cut > 0 && run.text[cut - 1].isWhitespace()) cut--
            if (cut > 0) {
                if (cut == run.text.length) return runs.subList(0, end)
                return runs.subList(0, end - 1) + run.copy(text = run.text.substring(0, cut))
            }
            end--
        }
        return emptyList()
    }

    private fun styledTextOf(runs: List<StyledRun>): StyledText {
        val text = StringBuilder()
        val spans = mutableListOf<InlineStyleSpan>()
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val start = text.length
            text.append(run.text)
            if (run.bold || run.italic) {
                val end = text.length
                val last = spans.lastOrNull()
                if (last != null && last.end == start && last.bold == run.bold && last.italic == run.italic) {
                    spans[spans.size - 1] = last.copy(end = end)
                } else {
                    spans += InlineStyleSpan(start, end, run.bold, run.italic)
                }
            }
        }
        return StyledText(text.toString(), spans)
    }

    private fun resolveImageUrl(src: String, chapterUrl: String): String {
        if (src.startsWith("http://") || src.startsWith("https://") ||
            src.startsWith("data:") || src.startsWith("file:") || src.startsWith("content:")
        ) return src
        if (src.startsWith("//")) return "https:$src"
        if (!chapterUrl.startsWith("http://") && !chapterUrl.startsWith("https://")) return src
        return runCatching { URI(chapterUrl).resolve(src).toString() }.getOrDefault(src)
    }

    private fun stripScriptStyle(html: String): String =
        if (html.contains("<script", ignoreCase = true) || html.contains("<style", ignoreCase = true)) {
            scriptStyle.replace(html, " ")
        } else {
            html
        }

    private fun clean(raw: String): String {
        val withBreaks = if ('<' in raw) brTag.replace(raw, "\n") else raw
        val withoutTags = if ('<' in withBreaks) stripTags(withBreaks) else withBreaks
        val decoded = if ('&' in withoutTags) decodeEntities(withoutTags) else withoutTags
        return normalizeAngles(decoded)
            .lines()
            .joinToString("\n") { it.replace(spaces, " ").trim() }
            .trim()
    }

    private fun stripTags(text: String): String {
        val withoutDeclarations = declaration.replace(text, "")
        val withoutKnown = knownTag.replace(withoutDeclarations, "")
        val withoutClosing = closingTag.replace(withoutKnown, "")
        return attributedTag.replace(withoutClosing, "")
    }

    private fun decodeEntities(text: String): String = entity.replace(text) { match ->
        val value = match.groupValues[1]
        val decoded = when {
            value.startsWith("#x", ignoreCase = true) ->
                decodeCodePoint(value.drop(2).toIntOrNull(16))
            value.startsWith("#") ->
                decodeCodePoint(value.drop(1).toIntOrNull())
            else -> HtmlEntities.decode(value)
        }
        // An unknown reference must never reach TTS as "ampersand foo
        // semicolon": drop it, the whitespace pass then tidies the line.
        decoded ?: " "
    }

    private fun decodeCodePoint(codePoint: Int?): String? {
        if (codePoint == null) return null
        if (!Character.isValidCodePoint(codePoint)) return null
        if (codePoint in 0xD800..0xDFFF) return null
        if (codePoint < 0x20 && codePoint != 0x09 && codePoint != 0x0A && codePoint != 0x0D) return null
        if (codePoint in 0x7F..0x9F) return null
        if (codePoint in 0xFDD0..0xFDEF) return null
        val low = codePoint and 0xFFFF
        if (low == 0xFFFE || low == 0xFFFF) return null
        return StringBuilder().appendCodePoint(codePoint).toString()
    }
}
