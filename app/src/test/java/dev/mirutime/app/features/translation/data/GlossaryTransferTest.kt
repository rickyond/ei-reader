package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.GlossaryTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryTransferTest {

    private val terms = listOf(
        GlossaryTerm(source = "mage", target = "mage", note = "kept"),
        GlossaryTerm(source = "Level", target = "Level"),
        GlossaryTerm(source = "skill", target = "Skill", enabled = false),
    )

    @Test
    fun `export then import round-trips every field`() {
        val imported = importGlossary(exportGlossary(terms), emptySet()).getOrThrow()

        assertEquals(3, imported.added.size)
        assertEquals(terms, imported.added)
        assertEquals(0, imported.duplicates)
        assertEquals(0, imported.invalid)
    }

    @Test
    fun `import is additive and skips existing sources case-insensitively`() {
        val result = importGlossary(
            exportGlossary(terms),
            existingSources = setOf("mage", "level"),
        ).getOrThrow()

        assertEquals(listOf("skill"), result.added.map { it.source })
        assertEquals(2, result.duplicates)
        // Disabled terms survive a round trip; the user's choice is content.
        assertTrue(result.added.single().enabled.not())
    }

    @Test
    fun `blank source or target counts as invalid`() {
        val file = exportGlossary(
            listOf(
                GlossaryTerm(source = " ", target = "x"),
                GlossaryTerm(source = "ok", target = "  "),
                GlossaryTerm(source = "fine", target = "bagus"),
            ),
        )

        val result = importGlossary(file, emptySet()).getOrThrow()

        assertEquals(listOf("fine"), result.added.map { it.source })
        assertEquals(2, result.invalid)
    }

    @Test
    fun `a future file version is rejected`() {
        val file = """{"version":${GlossaryFormatVersion + 1},"terms":[]}"""

        assertTrue(importGlossary(file, emptySet()).isFailure)
    }

    @Test
    fun `an oversized picked file is read capped and rejected`() {
        val huge = ByteArray(MaxGlossaryFileChars * 4 + 1_000) { 'a'.code.toByte() }

        val text = readGlossaryText(huge.inputStream())

        // The stream is cut at the cap instead of buffered whole, and the
        // ordinary size check then refuses it.
        assertEquals(MaxGlossaryFileChars * 4 + 1, text.length)
        assertTrue(importGlossary(text, emptySet()).isFailure)
    }
}
