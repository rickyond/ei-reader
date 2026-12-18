package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerBookGlossarySwitchTest {

    private val offBook = "https://test.invalid/per-book-glossary-off"
    private val otherBook = "https://test.invalid/per-book-glossary-on"

    private fun cleanup() {
        AppSettings.novelGlossaries.remove(offBook)
        AppSettings.novelGlossaries.remove(otherBook)
        AppSettings.glossaryOffBooks.clear()
    }

    @Test
    fun `book switch off keeps terms but stops injection and seeding`() {
        cleanup()
        try {
            ensureDefaultGlossary(offBook, "en")
            assertTrue(effectiveBookGlossary(offBook, "en").any { it.source == "mage" })

            setBookGlossaryEnabled(offBook, false)
            assertTrue(isBookGlossaryEnabled(offBook).not())
            assertTrue(effectiveBookGlossary(offBook, "en").isEmpty())
            // Terms are still stored, so turning it back on restores them.
            assertTrue(AppSettings.novelGlossaries[offBook].orEmpty().isNotEmpty())

            // Seeding must not run while the switch is off.
            AppSettings.novelGlossaries.remove(offBook)
            ensureDefaultGlossary(offBook, "en")
            assertTrue(offBook !in AppSettings.novelGlossaries)

            setBookGlossaryEnabled(offBook, true)
            assertTrue(isBookGlossaryEnabled(offBook))
            assertTrue(effectiveBookGlossary(offBook, "en").any { it.source == "mage" })
        } finally {
            cleanup()
        }
    }

    @Test
    fun `one book off leaves every other book alone`() {
        cleanup()
        try {
            updateBookGlossary(offBook, "en") { listOf(GlossaryTerm("guild", "Guild")) }
            updateBookGlossary(otherBook, "en") { listOf(GlossaryTerm("guild", "Guild")) }

            setBookGlossaryEnabled(offBook, false)

            assertTrue(effectiveBookGlossary(offBook, "en").isEmpty())
            assertEquals(
                listOf("guild"),
                effectiveBookGlossary(otherBook, "en").map { it.source },
            )
        } finally {
            cleanup()
        }
    }

    @Test
    fun `off list round-trips through the settings encoding`() {
        val keys = listOf(offBook, "https://test.invalid/with:colon|pipe")

        val decoded = SettingsStore.decodeStringList(SettingsStore.encodeStringList(keys))

        assertEquals(keys, decoded)
    }
}
