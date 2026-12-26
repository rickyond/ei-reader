package dev.eireader.core.reader.html

import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.InlineStyleSpan
import dev.eireader.app.features.reader.document.SentenceSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderHtmlParserDocumentTest {
    @Test
    fun `document blocks keep stable ids and sentence spans`() {
        val blocks = ReaderHtmlParser.parseDocument(
            html = "<h2>Title</h2><p>One. Two!</p>",
            chapterUrl = "b#chapter=1",
        )

        assertEquals(2, blocks.size)
        assertEquals(BlockKind.Heading, blocks[0].kind)
        assertEquals(BlockId("b#chapter=1", 0), blocks[0].id)
        assertEquals(BlockId("b#chapter=1", 1), blocks[1].id)
        assertEquals(
            listOf(SentenceSpan(0, 4), SentenceSpan(5, 9)),
            blocks[1].sentences,
        )
    }

    @Test
    fun `long paragraph gets sentence spans from the shared splitter`() {
        val text = "For a few minutes after that, Sunny was in a dark mood. But then he pulled himself out of it and inhaled deeply, trying to enjoy the fresh air. Indeed, air like that was hard to come by in the real world: micro dust and other pollutants made it rough and unpleasant."
        val blocks = ReaderHtmlParser.parseDocument("<p>$text</p>", "c")

        assertEquals(3, blocks.single().sentences.size)
        assertEquals(text, blocks.single().sentences.joinToString(" ") { text.substring(it.start, it.end) })
        assertEquals(text.length, blocks.single().sentences.last().end)
    }

    @Test
    fun `inline images become image blocks with resolved urls`() {
        val blocks = ReaderHtmlParser.parseDocument(
            html = "<p>before<img src=\"/img/a.png\" alt=\"A\"/>after</p>" +
                "<p><img src=\"https://cdn.site/b.jpg\"/></p>",
            chapterUrl = "https://site/book/chapter/1",
        )

        assertEquals(
            listOf(BlockKind.Paragraph, BlockKind.Image, BlockKind.Paragraph, BlockKind.Image),
            blocks.map { it.kind },
        )
        assertEquals("before", blocks[0].original)
        assertEquals("https://site/img/a.png", blocks[1].imageRef)
        assertEquals("A", blocks[1].original)
        assertEquals("after", blocks[2].original)
        assertEquals("https://cdn.site/b.jpg", blocks[3].imageRef)
    }

    @Test
    fun `image alt text is angle-normalized`() {
        val blocks = ReaderHtmlParser.parseDocument(
            html = "<p><img src=\"a.png\" alt=\"Power < 10\"/></p>",
            chapterUrl = "c",
        )

        assertEquals("Power ⟨ 10", blocks.single { it.kind == BlockKind.Image }.original)
    }

    @Test
    fun `oversized paragraph is split into bounded blocks`() {
        val longText = (1..2_000).joinToString(" ") { "word" }
        val blocks = ReaderHtmlParser.parseDocument("<p>$longText</p>", "c")

        assertTrue(blocks.size > 1)
        assertTrue(blocks.all { it.original.length <= 4_000 })
        assertEquals(longText, blocks.joinToString(" ") { it.original })
    }

    @Test
    fun `plain text chapter without markup becomes one block per paragraph`() {
        val html = "<h4 data-testid=\"heading\" class=\"font-set-b18\">Chapter 1\n\nFirst.\n\nSecond."
        val blocks = ReaderHtmlParser.parseDocument(html, "c")

        assertEquals(listOf("Chapter 1", "First.", "Second."), blocks.map { it.original })
        assertEquals(listOf(0, 1, 2), blocks.map { it.id.index })
        assertTrue(blocks.all { it.kind == BlockKind.Paragraph })
        assertTrue("no block may hold several paragraphs", blocks.none { it.original.contains("\n\n") })
    }

    @Test
    fun `blank line inside one markup block becomes separate blocks`() {
        val blocks = ReaderHtmlParser.parseDocument("<div>One.\n\nTwo.<br/><br/>Three.</div>", "c")

        assertEquals(listOf("One.", "Two.", "Three."), blocks.map { it.original })
    }

    @Test
    fun `single line break stays inside the paragraph`() {
        val blocks = ReaderHtmlParser.parseDocument("<p>Rose.\nThorn.</p>", "c")

        assertEquals(listOf("Rose.\nThorn."), blocks.map { it.original })
    }

    @Test
    fun `source newline next to a br stays one line break`() {
        val blocks = ReaderHtmlParser.parseDocument("<p>Rose.<br>\nThorn.<br>\nBud.</p>", "c")

        assertEquals(listOf("Rose.\nThorn.\nBud."), blocks.map { it.original })
    }

    @Test
    fun `spaces around a br do not create a paragraph`() {
        val blocks = ReaderHtmlParser.parseDocument("<p>Rose. <br> Thorn.</p>", "c")

        assertEquals(listOf("Rose.\nThorn."), blocks.map { it.original })
    }

    @Test
    fun `two br still separate paragraphs`() {
        val blocks = ReaderHtmlParser.parseDocument("<p>Rose.<br><br>Thorn.</p>", "c")

        assertEquals(listOf("Rose.", "Thorn."), blocks.map { it.original })
    }

    @Test
    fun `plain text becomes one paragraph`() {
        val blocks = ReaderHtmlParser.parseDocument("One line", "c")
        assertEquals(1, blocks.size)
        assertEquals(BlockKind.Paragraph, blocks[0].kind)
        assertEquals("One line", blocks[0].original)
    }

    @Test
    fun `inline bold and italic become spans over plain text`() {
        val block = ReaderHtmlParser.parseDocument(
            "<p>Plain <b>bold <i>both</i></b> and <em>soft</em>.</p>",
            "c",
        ).single()

        assertEquals("Plain bold both and soft.", block.original)
        assertEquals(
            listOf(
                InlineStyleSpan(6, 11, bold = true),
                InlineStyleSpan(11, 15, bold = true, italic = true),
                InlineStyleSpan(20, 24, italic = true),
            ),
            block.inlineSpans,
        )
    }

    @Test
    fun `inline spans stay aligned across paragraph splits and hard wraps`() {
        val split = ReaderHtmlParser.parseDocument(
            "<p>A <b>one</b>.\n\nTwo <i>three</i>.</p>",
            "c",
        )
        assertEquals(listOf("A one.", "Two three."), split.map { it.original })
        assertEquals(listOf(InlineStyleSpan(2, 5, bold = true)), split[0].inlineSpans)
        assertEquals(listOf(InlineStyleSpan(4, 9, italic = true)), split[1].inlineSpans)

        val long = ReaderHtmlParser.parseDocument("<p><b>${"word ".repeat(900)}</b></p>", "c")
        assertTrue(long.size > 1)
        assertTrue(long.all { block ->
            block.inlineSpans == listOf(InlineStyleSpan(0, block.original.length, bold = true))
        })
    }

    @Test
    fun `escaped markup stays literal text and rewritten regex text drops spans`() {
        val escaped = ReaderHtmlParser.parseDocument("<p>&lt;b&gt;bold&lt;/b&gt;</p>", "c").single()
        assertEquals("⟨b⟩bold⟨/b⟩", escaped.original)
        assertTrue(escaped.inlineSpans.isEmpty())

        val rewritten = ReaderHtmlParser.parseDocument("<p><b>one</b></p>", "c") { it.uppercase() }.single()
        assertEquals("ONE", rewritten.original)
        assertTrue(rewritten.inlineSpans.isEmpty())
    }

    @Test
    fun `spans survive br variants and unicode edge whitespace`() {
        val blocks = ReaderHtmlParser.parseDocument(
            "<p><b>a</b><br>\n<b>b</b></p>" +
                "<p><i>c</i><br class=\"x\">d</p>" +
                "<p><b>e</b><br/>\u3000<b>f</b></p>",
            "c",
        )

        assertEquals(listOf("a\nb", "cd", "e\nf"), blocks.map { it.original })
        assertEquals(
            listOf(
                InlineStyleSpan(0, 1, bold = true),
                InlineStyleSpan(2, 3, bold = true),
            ),
            blocks[0].inlineSpans,
        )
        assertEquals(listOf(InlineStyleSpan(0, 1, italic = true)), blocks[1].inlineSpans)
        assertEquals(
            listOf(
                InlineStyleSpan(0, 1, bold = true),
                InlineStyleSpan(2, 3, bold = true),
            ),
            blocks[2].inlineSpans,
        )
    }

    @Test
    fun `oversized block tracks opened style depth across an image split`() {
        val huge = "a".repeat(200_001)
        val blocks = ReaderHtmlParser.parseDocument(
            "<p><b>$huge<img src=\"x.png\"/>after</b></p>",
            "c",
        )

        val after = blocks.last()
        assertEquals(BlockKind.Paragraph, after.kind)
        assertEquals("after", after.original)
        assertEquals(listOf(InlineStyleSpan(0, 5, bold = true)), after.inlineSpans)
    }

    @Test
    fun `oversized block tracks closed style depth across an image split`() {
        val huge = "a".repeat(200_001)
        val blocks = ReaderHtmlParser.parseDocument(
            "<p><b>before<img src=\"x.png\"/>$huge</b><img src=\"y.png\"/>after</p>",
            "c",
        )

        val after = blocks.last()
        assertEquals(BlockKind.Paragraph, after.kind)
        assertEquals("after", after.original)
        assertTrue(after.inlineSpans.isEmpty())
    }

    @Test
    fun `inline style survives an image in the middle`() {
        val blocks = ReaderHtmlParser.parseDocument("<p><b>before<img src=\"x.png\"/>after</b></p>", "c")

        assertEquals(
            listOf(BlockKind.Paragraph, BlockKind.Image, BlockKind.Paragraph),
            blocks.map { it.kind },
        )
        assertEquals("before", blocks[0].original)
        assertEquals("after", blocks[2].original)
        assertEquals(listOf(InlineStyleSpan(0, 6, bold = true)), blocks[0].inlineSpans)
        assertEquals(listOf(InlineStyleSpan(0, 5, bold = true)), blocks[2].inlineSpans)
    }
}
