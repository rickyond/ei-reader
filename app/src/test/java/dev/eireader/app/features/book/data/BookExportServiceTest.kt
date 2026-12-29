package dev.eireader.app.features.book.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BookExportServiceTest {

    @Test
    fun `explicit epub mode extra round trips every mode`() {
        EpubTranslationMode.entries.forEach { mode ->
            assertEquals(
                mode,
                epubTranslationModeFrom(mode.name, legacyIncludeTranslation = true),
            )
            assertEquals(
                mode,
                epubTranslationModeFrom(mode.name, legacyIncludeTranslation = false),
            )
        }
    }

    @Test
    fun `legacy boolean extra maps to translated and original`() {
        assertEquals(EpubTranslationMode.Translated, epubTranslationModeFrom(null, true))
        assertEquals(EpubTranslationMode.Original, epubTranslationModeFrom(null, false))
        // Unknown mode name falls back to the old boolean.
        assertEquals(EpubTranslationMode.Translated, epubTranslationModeFrom("Bogus", true))
        assertEquals(EpubTranslationMode.Original, epubTranslationModeFrom("Bogus", false))
    }
}
