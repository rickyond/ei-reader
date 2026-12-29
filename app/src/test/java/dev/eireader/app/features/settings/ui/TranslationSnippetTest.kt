package dev.eireader.app.features.settings.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationSnippetTest {
    @Test
    fun `short block is returned whole with whitespace collapsed`() {
        assertEquals(
            "the dragon awakens",
            translationSnippet("the  dragon\nawakens", "dragon"),
        )
    }

    @Test
    fun `long block keeps the match and marks the cut sides`() {
        val text = "a".repeat(300) + " dragon " + "b".repeat(300)
        val snippet = translationSnippet(text, "dragon")

        assertTrue(snippet.contains("dragon"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertTrue(snippet.length <= 162)
    }

    @Test
    fun `missing match falls back to the head`() {
        val text = "c".repeat(400)
        assertEquals("c".repeat(160) + "…", translationSnippet(text, "dragon"))
    }

    @Test
    fun `markup is stripped before snippet and match lookup`() {
        assertEquals(
            "Halo dunia",
            translationSnippet("<b>Halo</b> dunia", "halo"),
        )
        assertEquals(
            "a < b",
            translationSnippet("a &lt; b", "a"),
        )
    }

    @Test
    fun `decoded entities and collapsed whitespace match the normalized query`() {
        val text = "a".repeat(200) + "He said &quot;hi&quot;\n\nworld  again" + "b".repeat(200)
        val snippet = translationSnippet(text, "  \"hi\"\nworld ")

        assertTrue(snippet.contains("\"hi\" world again"))
    }

    @Test
    fun `match is found regardless of case`() {
        val text = "x".repeat(200) + " The Dragon " + "y".repeat(200)
        assertTrue(translationSnippet(text, "dragon").contains("The Dragon"))
    }
}
