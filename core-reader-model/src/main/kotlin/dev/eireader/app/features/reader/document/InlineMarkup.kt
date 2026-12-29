package dev.eireader.app.features.reader.document

/** Plain text plus inline styling ranges over [text]. */
data class MarkupText(val text: String, val spans: List<InlineStyleSpan>)

/**
 * Bidirectional mapping between plain text + [InlineStyleSpan] and the tiny
 * `<b>`/`<i>` markup sent to LLM translators. Parsing is deliberately lenient:
 * only b/i/em/strong are recognized, every other html-like token stays literal
 * text, and unclosed/stray tags never fail. Literal `&`, `<` and `>` are
 * escaped by [wrap] and decoded back by [parse].
 */
object InlineMarkup {
    private val TAG = Regex("""<(/?)([A-Za-z][^>]*)>""")

    /** Wraps bold/italic runs into nested `<b>`/`<i>` tags, escaping literal `&`, `<`, `>`. */
    fun wrap(text: String, spans: List<InlineStyleSpan>): String = render(text, spans, ::escapeText)

    /** Parses markup into plain text + normalized, sorted spans. */
    fun parse(marked: String): MarkupText {
        val out = StringBuilder()
        val raw = mutableListOf<InlineStyleSpan>()
        val boldOpens = ArrayDeque<Int>()
        val italicOpens = ArrayDeque<Int>()
        var last = 0
        for (match in TAG.findAll(marked)) {
            appendDecoded(out, marked, last, match.range.first)
            val inner = match.groupValues[2].trim()
            val closing = match.groupValues[1] == "/"
            val name = inner.takeWhile { !it.isWhitespace() }.lowercase().trimEnd('/')
            val selfClosing = inner.endsWith("/")
            val bold = name == "b" || name == "strong"
            val italic = name == "i" || name == "em"
            if (!bold && !italic) {
                appendDecoded(out, match.value, 0, match.value.length)
            } else if (!selfClosing) {
                val stack = if (bold) boldOpens else italicOpens
                if (closing) {
                    val start = stack.removeLastOrNull()
                    if (start != null && out.length > start) {
                        raw += InlineStyleSpan(start, out.length, bold = bold, italic = italic)
                    }
                } else {
                    stack.addLast(out.length)
                }
            }
            last = match.range.last + 1
        }
        appendDecoded(out, marked, last, marked.length)
        for (start in boldOpens) {
            if (out.length > start) raw += InlineStyleSpan(start, out.length, bold = true)
        }
        for (start in italicOpens) {
            if (out.length > start) raw += InlineStyleSpan(start, out.length, italic = true)
        }
        val text = out.toString()
        return MarkupText(text, normalize(text.length, raw))
    }

    fun strip(marked: String): String = parse(marked).text

    /** Re-emits balanced `<b>`/`<i>` markup, or plain text when no span remains. */
    fun sanitize(marked: String): String {
        val parsed = parse(marked)
        return wrap(parsed.text, parsed.spans)
    }

    /** Escapes text chunks (never tags) and emits valid XHTML/EPUB inline markup. */
    fun toXhtml(marked: String, escape: (String) -> String): String {
        val parsed = parse(marked)
        return toXhtml(parsed.text, parsed.spans, escape)
    }

    fun toXhtml(text: String, spans: List<InlineStyleSpan>, escape: (String) -> String): String =
        render(text, spans, escape)

    /** Clips, splits and merges spans into disjoint sorted runs. */
    private fun normalize(length: Int, spans: List<InlineStyleSpan>): List<InlineStyleSpan> {
        if (length <= 0) return emptyList()
        val clean = spans.mapNotNull { span ->
            if (!span.bold && !span.italic) return@mapNotNull null
            val start = span.start.coerceIn(0, length)
            val end = span.end.coerceIn(0, length)
            if (start >= end) null else span.copy(start = start, end = end)
        }
        if (clean.isEmpty()) return emptyList()
        val cuts = sortedSetOf(0, length)
        for (span in clean) {
            cuts += span.start
            cuts += span.end
        }
        val points = cuts.toList()
        val runs = mutableListOf<InlineStyleSpan>()
        for (index in 0 until points.size - 1) {
            val start = points[index]
            val end = points[index + 1]
            if (start >= end) continue
            var bold = false
            var italic = false
            for (span in clean) {
                if (span.start <= start && end <= span.end) {
                    if (span.bold) bold = true
                    if (span.italic) italic = true
                }
            }
            if (!bold && !italic) continue
            val previous = runs.lastOrNull()
            if (previous != null && previouslyContinuous(previous, start, bold, italic)) {
                runs[runs.lastIndex] = previous.copy(end = end)
            } else {
                runs += InlineStyleSpan(start, end, bold = bold, italic = italic)
            }
        }
        return runs
    }

    private fun previouslyContinuous(
        previous: InlineStyleSpan,
        start: Int,
        bold: Boolean,
        italic: Boolean,
    ): Boolean = previous.end == start && previous.bold == bold && previous.italic == italic

    private inline fun render(
        text: String,
        spans: List<InlineStyleSpan>,
        transform: (String) -> String,
    ): String {
        if (text.isEmpty()) return ""
        val runs = normalize(text.length, spans)
        if (runs.isEmpty()) return transform(text)
        val out = StringBuilder()
        val open = mutableListOf<Char>()
        var cursor = 0
        for (run in runs) {
            if (run.start > cursor) {
                closeAll(out, open)
                out.append(transform(text.substring(cursor, run.start)))
            }
            val desired = buildList {
                if (run.bold) add('b')
                if (run.italic) add('i')
            }
            var common = 0
            while (common < open.size && common < desired.size && open[common] == desired[common]) common++
            while (open.size > common) {
                out.append("</").append(open.removeAt(open.lastIndex)).append('>')
            }
            while (open.size < desired.size) {
                val tag = desired[open.size]
                out.append('<').append(tag).append('>')
                open += tag
            }
            out.append(transform(text.substring(run.start, run.end)))
            cursor = run.end
        }
        closeAll(out, open)
        if (cursor < text.length) out.append(transform(text.substring(cursor)))
        return out.toString()
    }

    private fun closeAll(out: StringBuilder, open: MutableList<Char>) {
        while (open.isNotEmpty()) {
            out.append("</").append(open.removeAt(open.lastIndex)).append('>')
        }
    }

    private fun escapeText(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(c)
            }
        }
    }

    /**
     * Appends `source[from, to)` decoding `&lt;`/`&gt;`/`&quot;`/`&apos;`/`&amp;`
     * in one pass, same entity set as the search SQL normalization in
     * `LibraryDao.searchTranslationBlocks`.
     */
    private fun appendDecoded(out: StringBuilder, source: String, from: Int, to: Int) {
        var i = from
        while (i < to) {
            val c = source[i]
            if (c == '&') {
                when {
                    i + 4 <= to && source.startsWith("&lt;", i) -> {
                        out.append('<')
                        i += 4
                    }
                    i + 4 <= to && source.startsWith("&gt;", i) -> {
                        out.append('>')
                        i += 4
                    }
                    i + 6 <= to && source.startsWith("&quot;", i) -> {
                        out.append('"')
                        i += 6
                    }
                    i + 6 <= to && source.startsWith("&apos;", i) -> {
                        out.append('\'')
                        i += 6
                    }
                    i + 5 <= to && source.startsWith("&amp;", i) -> {
                        out.append('&')
                        i += 5
                    }
                    else -> {
                        out.append('&')
                        i++
                    }
                }
            } else {
                out.append(c)
                i++
            }
        }
    }
}
