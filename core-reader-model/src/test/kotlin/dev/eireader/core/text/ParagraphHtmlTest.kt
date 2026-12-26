package dev.eireader.core.text

import org.junit.Assert.assertEquals
import org.junit.Test

class ParagraphHtmlTest {

    @Test
    fun `newlines split paragraphs and text is escaped`() {
        assertEquals(
            "<p>A &amp; B</p><p>C &lt;tag&gt;</p>",
            textToParagraphHtml("A & B\n\n  C <tag>  \n\n"),
        )
    }

    @Test
    fun `blank text yields empty html`() {
        assertEquals("", textToParagraphHtml("   \n  \n"))
    }

    @Test
    fun `block html is preserved`() {
        val html = "<p>One</p><p><img src=\"images/1.jpg\"/></p>"
        assertEquals(html, chapterHtml(html))
    }

    @Test
    fun `plain text with a literal less-than is escaped`() {
        assertEquals("<p>Tom &amp; Jerry &lt;tag&gt;</p>", chapterHtml("Tom & Jerry <tag>"))
    }

    @Test
    fun `local body splits on blank lines and keeps a lone newline as a break`() {
        assertEquals(
            "<p>Verse one<br/>verse two</p><p>Next paragraph</p>",
            localTextToParagraphHtml("Verse one\nverse two\n\nNext paragraph\n"),
        )
    }

    @Test
    fun `local body escapes text around an explicit line break`() {
        assertEquals("<p>a &lt; b<br/>c &amp; d</p>", localTextToParagraphHtml("a < b\nc & d "))
    }

    @Test
    fun `local body with only whitespace yields empty html`() {
        assertEquals("", localTextToParagraphHtml(" \n\n \n "))
    }

    @Test
    fun `plain local body escapes tags and ampersands`() {
        assertEquals(
            "<p>Tom &amp; &lt;b&gt;bold&lt;/b&gt; &lt;i&gt;soft&lt;/i&gt;</p>",
            localTextToParagraphHtml("Tom & <b>bold</b> <i>soft</i>"),
        )
        assertEquals(
            "<p>&lt;script&gt;x&lt;/script&gt; &lt;b&gt;ok&lt;/b&gt;</p>",
            localTextToParagraphHtml("<script>x</script> <b>ok</b>"),
        )
    }

    @Test
    fun `preserveInline keeps epub entities and bold tags without double escaping`() {
        val html = "<p>AT&amp;T <b>bold</b></p>"
        assertEquals(html, chapterHtml("<p>AT&amp;T <b>bold</b></p>"))
        assertEquals(html, localTextToParagraphHtml("AT&amp;T <b>bold</b>", preserveInline = true))
    }

    @Test
    fun `preserveInline keeps epub emitted tags and entities but not escaped literals`() {
        assertEquals(
            "<p>Use &lt;b&gt;x&lt;/b&gt; and <b>bold</b><br/>next</p>",
            localTextToParagraphHtml("Use &lt;b&gt;x&lt;/b&gt; and <b>bold</b>\nnext", preserveInline = true),
        )
    }
}
