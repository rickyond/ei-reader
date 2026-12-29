package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.PersistedSettings
import dev.eireader.data.library.ChapterTranslationIdentityRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryMasterSwitchTest {
    private val pipeline = ChapterTranslationPlanner.PIPELINE_VERSION
    private val identity = TranslationCacheIdentity(
        source = "en",
        target = "id",
        provider = "GEMINI",
        promptHash = "current",
        pipelineVersion = pipeline,
    )

    @Test
    fun `master switch off stops injection and seeding but harvest still collects`() {
        val bookUrl = "https://test.invalid/master-switch-off"
        val previous = AppSettings.glossaryEnabled
        val previousAt = AppSettings.glossaryEnabledAt
        val previousAuto = AppSettings.autoEnableGlossaryTerms
        AppSettings.novelGlossaries.remove(bookUrl)
        AppSettings.novelRegexRules.remove(bookUrl)
        AppSettings.glossaryEditAt.remove(bookUrl)
        AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        try {
            AppSettings.glossaryEnabled = false
            AppSettings.autoEnableGlossaryTerms = true

            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())

            ensureDefaultGlossary(bookUrl, "en")
            assertTrue(bookUrl !in AppSettings.novelGlossaries)

            harvestTerms(bookUrl, "en", listOf("the Sword Saint met the Sword Saint"))
            val collected = AppSettings.novelGlossaries.getValue(bookUrl)
            assertEquals(listOf("Sword Saint"), collected.map { it.source })
            assertEquals("Sword Saint", collected.single().target)
            assertEquals("auto active", collected.single().note)
            assertTrue(collected.single().enabled)
            assertTrue(AppSettings.novelRegexRules[bookUrl].isNullOrEmpty())
            assertNull(AppSettings.glossaryEditAt[bookUrl])
            // Still inert while the master switch is off.
            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())

            // Back on: the harvested term is effective and defaults can seed.
            setMasterGlossaryEnabled(true)
            val effective = effectiveBookGlossary(bookUrl, "en")
            assertTrue(effective.any { it.source == "Sword Saint" })
            assertTrue(effective.any { it.source == "mage" })
            ensureDefaultGlossary(bookUrl, "en")
            assertTrue(effectiveBookGlossary(bookUrl, "en").any { it.source == "mage" })
        } finally {
            AppSettings.glossaryEnabled = previous
            AppSettings.glossaryEnabledAt = previousAt
            AppSettings.autoEnableGlossaryTerms = previousAuto
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.novelRegexRules.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
            AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        }
    }

    @Test
    fun `master activation timestamp moves only on off to on and is ignored when glossary is inert`() {
        val bookUrl = "https://test.invalid/master-activation-timestamp"
        val previous = AppSettings.glossaryEnabled
        val previousAt = AppSettings.glossaryEnabledAt
        AppSettings.novelGlossaries.remove(bookUrl)
        AppSettings.glossaryEditAt.remove(bookUrl)
        AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        try {
            AppSettings.glossaryEnabled = false
            AppSettings.glossaryEnabledAt = 123L

            setMasterGlossaryEnabled(false)
            assertEquals(123L, AppSettings.glossaryEnabledAt)
            assertEquals(0L, glossaryStaleBaseline(bookUrl, "en"))

            setMasterGlossaryEnabled(true)
            val activatedAt = AppSettings.glossaryEnabledAt
            assertTrue(activatedAt > 123L)
            // Default-only English book (no stored glossary) has effective terms.
            assertEquals(activatedAt, glossaryStaleBaseline(bookUrl, "en"))

            setMasterGlossaryEnabled(true)
            assertEquals(activatedAt, AppSettings.glossaryEnabledAt)

            // Per-book switch off makes the glossary inert, ignoring master time.
            setBookGlossaryEnabled(bookUrl, false)
            AppSettings.glossaryEditAt[bookUrl] = 5L
            assertEquals(5L, glossaryStaleBaseline(bookUrl, "en"))

            // Master off also falls back to the per-book edit clock only.
            setBookGlossaryEnabled(bookUrl, true)
            setMasterGlossaryEnabled(false)
            assertEquals(
                AppSettings.glossaryEditAt.getValue(bookUrl),
                glossaryStaleBaseline(bookUrl, "en"),
            )
        } finally {
            AppSettings.glossaryEnabled = previous
            AppSettings.glossaryEnabledAt = previousAt
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
            AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        }
    }

    @Test
    fun `master enable marks chapters translated while off stale for default and harvested books`() {
        val defaultBook = "https://test.invalid/master-default-only"
        val harvestedBook = "https://test.invalid/master-harvested"
        val previous = AppSettings.glossaryEnabled
        val previousAt = AppSettings.glossaryEnabledAt
        val previousAuto = AppSettings.autoEnableGlossaryTerms
        listOf(defaultBook, harvestedBook).forEach { bookUrl ->
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
            AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        }
        try {
            AppSettings.glossaryEnabled = false
            AppSettings.glossaryEnabledAt = 0L
            AppSettings.autoEnableGlossaryTerms = true

            harvestTerms(
                harvestedBook,
                "en",
                listOf("He entered the Silent Moon Pavilion at dusk."),
            )
            val storedBefore = AppSettings.novelGlossaries.getValue(harvestedBook)
            assertEquals(listOf("Silent Moon Pavilion"), storedBefore.map { it.source })
            assertEquals(0L, glossaryStaleBaseline(defaultBook, "en"))
            assertEquals(0L, glossaryStaleBaseline(harvestedBook, "en"))

            setMasterGlossaryEnabled(false)
            AppSettings.glossaryEnabledAt = 200L
            setMasterGlossaryEnabled(true)
            val activatedAt = AppSettings.glossaryEnabledAt
            assertTrue(activatedAt > 200L)

            assertTrue(effectiveBookGlossary(defaultBook, "en").any { it.source == "mage" })
            val harvestedEffective = effectiveBookGlossary(harvestedBook, "en")
            assertTrue(harvestedEffective.any { it.source == "Silent Moon Pavilion" })
            assertTrue(harvestedEffective.any { it.source == "mage" })
            // Reading the effective glossary never writes defaults to storage.
            assertEquals(storedBefore, AppSettings.novelGlossaries.getValue(harvestedBook))
            assertNull(AppSettings.glossaryEditAt[harvestedBook])

            val before = listOf(row(1, updatedAt = activatedAt - 1), row(2, updatedAt = activatedAt))
            assertEquals(
                listOf(1),
                staleTranslationChapters(
                    before,
                    identity,
                    glossaryStaleBaseline(defaultBook, "en"),
                ).map { it.index },
            )
            assertEquals(
                listOf(1),
                staleTranslationChapters(
                    before,
                    identity,
                    glossaryStaleBaseline(harvestedBook, "en"),
                ).map { it.index },
            )
            // Rows translated after enabling stay current.
            val after = listOf(row(1, updatedAt = activatedAt))
            assertTrue(
                staleTranslationChapters(
                    after,
                    identity,
                    glossaryStaleBaseline(defaultBook, "en"),
                ).isEmpty(),
            )
            assertTrue(
                staleTranslationChapters(
                    after,
                    identity,
                    glossaryStaleBaseline(harvestedBook, "en"),
                ).isEmpty(),
            )
        } finally {
            AppSettings.glossaryEnabled = previous
            AppSettings.glossaryEnabledAt = previousAt
            AppSettings.autoEnableGlossaryTerms = previousAuto
            listOf(defaultBook, harvestedBook).forEach { bookUrl ->
                AppSettings.novelGlossaries.remove(bookUrl)
                AppSettings.glossaryEditAt.remove(bookUrl)
                AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
            }
        }
    }

    @Test
    fun `all disabled terms are not stale after master activation`() {
        val bookUrl = "https://test.invalid/master-all-disabled"
        val previous = AppSettings.glossaryEnabled
        val previousAt = AppSettings.glossaryEnabledAt
        AppSettings.novelGlossaries.remove(bookUrl)
        AppSettings.glossaryEditAt.remove(bookUrl)
        AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        try {
            AppSettings.novelGlossaries[bookUrl] = listOf(
                GlossaryTerm("mage", "mage", "custom", enabled = false),
            )
            AppSettings.glossaryEnabled = false
            setMasterGlossaryEnabled(true)
            assertTrue(AppSettings.glossaryEnabledAt > 0L)
            assertEquals(0L, glossaryStaleBaseline(bookUrl, "en"))
        } finally {
            AppSettings.glossaryEnabled = previous
            AppSettings.glossaryEnabledAt = previousAt
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
            AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
        }
    }

    @Test
    fun `restored enabled glossary without activation timestamp gets stamped`() {
        val stamped = PersistedSettings(glossaryEnabled = true).withGlossaryActivationStamp(now = 777L)
        assertEquals(777L, stamped.glossaryEnabledAt)

        val existing = PersistedSettings(glossaryEnabled = true, glossaryEnabledAt = 123L)
            .withGlossaryActivationStamp(now = 777L)
        assertEquals(123L, existing.glossaryEnabledAt)

        val disabled = PersistedSettings(glossaryEnabled = false).withGlossaryActivationStamp(now = 777L)
        assertEquals(0L, disabled.glossaryEnabledAt)
    }

    private fun row(index: Int, updatedAt: Long) = ChapterTranslationIdentityRow(
        chapterIndex = index,
        chapterTitle = "Chapter $index",
        source = "en",
        target = "id",
        provider = "GEMINI",
        promptHash = "current",
        pipelineVersion = pipeline,
        updatedAt = updatedAt,
    )
}
