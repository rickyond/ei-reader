package dev.eireader.app.features.reader.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineMarkupTest {

    @Test
    fun `wrap produces nested tags for combined bold and italic`() {
        val text = "plain serif"
        val spans = listOf(
            InlineStyleSpan(0, 5, bold = true),
            InlineStyleSpan(6, 11, bold = true, italic = true),
        )

        assertEquals("<b>plain</b> <b><i>serif</i></b>", InlineMarkup.wrap(text, spans))
    }

    @Test
    fun `round trip wrap parse preserves text and styles`() {
        val text = "Hello brave new world"
        val spans = listOf(
            InlineStyleSpan(0, 5, bold = true),
            InlineStyleSpan(6, 11, italic = true),
            InlineStyleSpan(12, 21, bold = true, italic = true),
        )

        val wrapped = InlineMarkup.wrap(text, spans)
        val parsed = InlineMarkup.parse(wrapped)

        assertEquals(text, parsed.text)
        assertEquals(InlineMarkup.parse(InlineMarkup.wrap(text, parsed.spans)), parsed)
        assertEquals(wrapped, InlineMarkup.wrap(parsed.text, parsed.spans))
    }

    @Test
    fun `overlapping spans split and stay well formed`() {
        val text = "abcdefgh"
        val wrapped = InlineMarkup.wrap(
            text,
            listOf(
                InlineStyleSpan(0, 5, bold = true),
                InlineStyleSpan(3, 8, italic = true),
            ),
        )

        assertEquals("<b>abc<i>de</i></b><i>fgh</i>", wrapped)
        val parsed = InlineMarkup.parse(wrapped)
        assertEquals(
            listOf(
                InlineStyleSpan(0, 3, bold = true),
                InlineStyleSpan(3, 5, bold = true, italic = true),
                InlineStyleSpan(5, 8, italic = true),
            ),
            parsed.spans,
        )
    }

    @Test
    fun `invalid spans are clipped and empty tags are not emitted`() {
        assertEquals("abc", InlineMarkup.wrap("abc", emptyList()))
        assertEquals("abc", InlineMarkup.wrap("abc", listOf(InlineStyleSpan(-4, 0, bold = true))))
        assertEquals("<b>abc</b>", InlineMarkup.wrap("abc", listOf(InlineStyleSpan(-2, 99, bold = true))))
        assertEquals("abc", InlineMarkup.wrap("abc", listOf(InlineStyleSpan(2, 1, bold = true))))
        assertEquals("abc", InlineMarkup.wrap("abc", listOf(InlineStyleSpan(0, 3))))
    }

    @Test
    fun `parse recognizes aliases attributes and case tolerantly`() {
        val parsed = InlineMarkup.parse("<STRONG class=\"x\">hi</STRONG> <Em>there</Em> <b>yo</b>")

        assertEquals("hi there yo", parsed.text)
        assertEquals(
            listOf(
                InlineStyleSpan(0, 2, bold = true),
                InlineStyleSpan(3, 8, italic = true),
                InlineStyleSpan(9, 11, bold = true),
            ),
            parsed.spans,
        )
    }

    @Test
    fun `parse handles malformed unclosed and stray tags`() {
        val unclosed = InlineMarkup.parse("<b>bold <i>both")
        assertEquals("bold both", unclosed.text)
        assertEquals(
            listOf(
                InlineStyleSpan(0, 5, bold = true),
                InlineStyleSpan(5, 9, bold = true, italic = true),
            ),
            unclosed.spans,
        )

        val stray = InlineMarkup.parse("</i>plain</b> tail")
        assertEquals("plain tail", stray.text)
        assertTrue(stray.spans.isEmpty())
    }

    @Test
    fun `unknown tags stay literal in html and programming text`() {
        val parsed = InlineMarkup.parse("<p>Hello<br/> <foo bar=\"1\">world</foo> &lt;3</p>")

        assertEquals("<p>Hello<br/> <foo bar=\"1\">world</foo> <3</p>", parsed.text)
        assertTrue(parsed.spans.isEmpty())
        assertEquals("Hello <div>world</div>", InlineMarkup.strip("<b>Hello</b> <div>world</div>"))
        assertEquals("Map<T> and <x> stay", InlineMarkup.strip("Map<T> and <x> stay"))
    }

    @Test
    fun `wrap escapes literal angle brackets and round trips through parse`() {
        val text = "Use <div> & <b> literal"
        val spans = listOf(InlineStyleSpan(4, 9, bold = true))

        val wrapped = InlineMarkup.wrap(text, spans)

        assertEquals("Use <b>&lt;div&gt;</b> &amp; &lt;b&gt; literal", wrapped)
        val parsed = InlineMarkup.parse(wrapped)
        assertEquals(text, parsed.text)
        assertEquals(spans, parsed.spans)
        assertEquals("a &lt; b", InlineMarkup.wrap("a < b", emptyList()))
        assertEquals("a < b", InlineMarkup.parse("a &lt; b").text)
    }

    @Test
    fun `literal angle brackets survive parse`() {
        assertEquals("a < b and 3 < 5", InlineMarkup.strip("a < b and 3 < 5"))
        assertEquals("x <not closed", InlineMarkup.strip("x <not closed"))
    }

    @Test
    fun `sanitize rebalances tags and normalizes aliases`() {
        assertEquals("plain", InlineMarkup.sanitize("plain"))
        assertEquals(
            "&lt;p&gt;hello&lt;/p&gt; &lt;unknown&gt;world&lt;/unknown&gt;",
            InlineMarkup.sanitize("<p>hello</p> <unknown>world</unknown>"),
        )
        assertEquals(
            "<p>hello</p> <unknown>world</unknown>",
            InlineMarkup.parse(InlineMarkup.sanitize("<p>hello</p> <unknown>world</unknown>")).text,
        )
        assertEquals("<b>bold <i>both</i></b>", InlineMarkup.sanitize("<B>bold <em>both"))
        assertEquals("<b>a <i>b</i></b><i> c</i>", InlineMarkup.sanitize("<strong>a <em>b</strong> c</em>"))
        assertEquals("text with &lt; sign", InlineMarkup.sanitize("text with < sign"))
    }

    @Test
    fun `unknown tags decode basic entities without double escaping`() {
        val raw = """<span title="a &amp; b">text</span>"""

        val parsed = InlineMarkup.parse(raw)
        assertEquals("""<span title="a & b">text</span>""", parsed.text)
        assertEquals(
            """&lt;span title="a &amp; b"&gt;text&lt;/span&gt;""",
            InlineMarkup.toXhtml(raw, ::escape),
        )
    }

    @Test
    fun `parse decodes quote and apostrophe entities one pass`() {
        val parsed = InlineMarkup.parse("He said &quot;it&apos;s&quot; fine")

        assertEquals("""He said "it's" fine""", parsed.text)
        // One pass only: escaped entity text stays literal, matching the search SQL.
        assertEquals("&lt; &gt; &quot; &apos;", InlineMarkup.parse("&amp;lt; &amp;gt; &amp;quot; &amp;apos;").text)
        assertEquals("a &lt; b", InlineMarkup.parse("a &amp;lt; b").text)
    }

    @Test
    fun `toXhtml escapes only text chunks and closes tags`() {
        val escaped = InlineMarkup.toXhtml("<b>a & b</b> <i>c<5</i> tail", ::escape)

        assertEquals("<b>a &amp; b</b> <i>c&lt;5</i> tail", escaped)
        assertFalse(escaped.contains("&lt;b&gt;"))
        assertTrue(escaped.contains("<b>"))
        assertTrue(escaped.contains("</i>"))
        // Escaped entities decode in parse and are escaped exactly once here.
        assertEquals(
            "<b>&lt;div&gt; &amp; x</b>",
            InlineMarkup.toXhtml("<b>&lt;div&gt; &amp; x</b>", ::escape),
        )
    }

    @Test
    fun `toXhtml from spans escapes every chunk`() {
        val result = InlineMarkup.toXhtml(
            "x & <y>",
            listOf(InlineStyleSpan(0, 1, bold = true), InlineStyleSpan(4, 7, italic = true)),
            ::escape,
        )

        assertEquals("<b>x</b> &amp; <i>&lt;y&gt;</i>", result)
    }

    private fun escape(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
