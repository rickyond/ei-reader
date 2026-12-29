package dev.eireader.feature.reader.ui

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.eireader.app.features.reader.document.BlockId
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.inlinePlainText
import dev.eireader.feature.reader.parseInlineMarkup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatedMarkupTest {

    @Test
    fun `legacy plain translation stays plain with no spans`() {
        val markup = parseInlineMarkup("Plain text")

        assertEquals("Plain text", markup.text)
        assertTrue(markup.spans.isEmpty())
        assertEquals("Plain text", inlinePlainText("Plain text"))
    }

    @Test
    fun `translated markup maps spans onto plain text and slices by base offset`() {
        val markup = parseInlineMarkup("<b>Bold</b> plain <i>soft</i>")
        assertEquals("Bold plain soft", markup.text)

        val full = ReaderStyle.Default.paragraphText(
            markup.text,
            applyFirstLetterBold = false,
            spans = markup.spans,
        )
        assertTrue(full.spanStyles.any { it.start == 0 && it.end == 4 && it.item.fontWeight == FontWeight.Bold })
        assertTrue(full.spanStyles.any { it.start == 11 && it.end == 15 && it.item.fontStyle == FontStyle.Italic })

        val raw = markup.text.substring(5, 15)
        val slice = ReaderStyle.Default.paragraphText(
            raw = raw,
            applyFirstLetterBold = false,
            spans = markup.spans,
            baseOffset = 5,
        )
        assertEquals("plain soft", slice.text)
        assertTrue(slice.spanStyles.none { it.item.fontWeight == FontWeight.Bold })
        assertTrue(slice.spanStyles.any { it.start == 6 && it.end == 10 && it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun `feed pair plan offsets stay on plain translated text`() {
        val original = "First sentence here. Second sentence here."
        val block = ReaderBlock(BlockId("chapter", 0), BlockKind.Paragraph, original)
        val markup = parseInlineMarkup("<b>First sentence here.</b> <i>Second sentence here.</i>")
        val plan = feedPairPlan(block, markup.text, splitSentences = true)

        assertEquals(
            listOf("First sentence here.", "Second sentence here."),
            plan.map { it.translated },
        )
        plan.forEach { copy ->
            assertEquals(
                copy.translated,
                markup.text.substring(copy.translatedStart, copy.translatedStart + copy.translated.length),
            )
        }
        assertFalse(plan.any { "<" in it.translated })
    }

    @Test
    fun `escaped literal markup stays plain text through parse and pairing`() {
        val markup = parseInlineMarkup("Use &lt;b&gt; tag &amp; &lt;div&gt;")
        assertEquals("Use <b> tag & <div>", markup.text)
        assertTrue(markup.spans.isEmpty())
        assertEquals("Use <b> tag & <div>", inlinePlainText("Use &lt;b&gt; tag &amp; &lt;div&gt;"))

        val block = ReaderBlock(BlockId("chapter", 0), BlockKind.Paragraph, "Use <b> tag.")
        val plan = feedPairPlan(block, markup.text, splitSentences = false)
        assertEquals("Use <b> tag & <div>", plan.single().translated)
    }
}
