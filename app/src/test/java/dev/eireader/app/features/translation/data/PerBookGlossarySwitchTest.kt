package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PerBookGlossarySwitchTest {

    private val offBook = "https://test.invalid/per-book-glossary-off"
    private val otherBook = "https://test.invalid/per-book-glossary-on"
    private var glossaryWas = false

    @Before
    fun enableGlossary() {
        glossaryWas = AppSettings.glossaryEnabled
        AppSettings.glossaryEnabled = true
    }

    @After
    fun restoreGlossary() {
        AppSettings.glossaryEnabled = glossaryWas
    }

    private fun cleanup() {
        AppSettings.novelGlossaries.remove(offBook)
        AppSettings.novelGlossaries.remove(otherBook)
        AppSettings.glossaryEditAt.remove(offBook)
        AppSettings.glossaryEditAt.remove(otherBook)
        AppSettings.glossaryOffBooks.clear()
    }

    @Test
    fun `adding a term while the switch is off does not materialize defaults`() {
        cleanup()
        val masterWas = AppSettings.glossaryEnabled
        try {
            setBookGlossaryEnabled(offBook, false)
            updateBookGlossary(offBook, "en") { it + GlossaryTerm("guild", "Guild") }
            assertEquals(listOf("guild"), AppSettings.novelGlossaries.getValue(offBook).map { it.source })

            AppSettings.novelGlossaries.remove(otherBook)
            AppSettings.glossaryEnabled = false
            updateBookGlossary(otherBook, "en") { it + GlossaryTerm("guild", "Guild") }
            assertEquals(listOf("guild"), AppSettings.novelGlossaries.getValue(otherBook).map { it.source })
        } finally {
            AppSettings.glossaryEnabled = masterWas
            cleanup()
        }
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
