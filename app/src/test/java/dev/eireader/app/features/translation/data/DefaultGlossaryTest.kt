package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.data.library.libraryBookKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DefaultGlossaryTest {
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

    @Test
    fun seedsEnglishRpgTermsOnlyForBooksWithoutAnExplicitGlossary() {
        val seededBook = "https://test.invalid/default-glossary-seed"
        val emptyBook = "https://test.invalid/default-glossary-empty"
        try {
            AppSettings.novelGlossaries.remove(seededBook)
            AppSettings.novelGlossaries[emptyBook] = emptyList()

            ensureDefaultGlossary(seededBook, "en")
            ensureDefaultGlossary(emptyBook, "en")

            val seeded = AppSettings.novelGlossaries.getValue(seededBook)
            assertTrue(seeded.any { it.source == "mage" && it.target == "mage" })
            assertTrue(seeded.any { it.source == "VRMMORPG" && it.target == "VRMMORPG" })
            assertEquals("Kept in English in RPG context", seeded.first { it.source == "mage" }.note)
            assertTrue(AppSettings.novelGlossaries.getValue(emptyBook).isEmpty())

            AppSettings.novelGlossaries[seededBook] = listOf(GlossaryTerm("mage", "magus", "custom"))
            ensureDefaultGlossary(seededBook, "en")
            assertEquals("magus", AppSettings.novelGlossaries.getValue(seededBook).single().target)
        } finally {
            AppSettings.novelGlossaries.remove(seededBook)
            AppSettings.novelGlossaries.remove(emptyBook)
        }
    }

    @Test
    fun defaultEnglishTermsAreReadOnlyAndOnlyUsedForEnglishSource() {
        val bookUrl = "https://test.invalid/source-gated-defaults"
        AppSettings.novelGlossaries.remove(bookUrl)
        try {
            assertTrue(effectiveBookGlossary(bookUrl, "zh").isEmpty())
            assertTrue(bookUrl !in AppSettings.novelGlossaries)
            assertTrue(effectiveBookGlossary(bookUrl, "en-US").any { it.source == "mage" })
            assertTrue(bookUrl !in AppSettings.novelGlossaries)
        } finally {
            AppSettings.novelGlossaries.remove(bookUrl)
        }
    }

    @Test
    fun anUntouchedDefaultSetGainsNewDefaultTermsButACuratedOneDoesNot() {
        val stale = "https://test.invalid/default-glossary-stale"
        val curated = "https://test.invalid/default-glossary-curated"
        try {
            AppSettings.novelGlossaries[stale] =
                listOf(GlossaryTerm("mage", "mage", "Kept in English in RPG context"))
            AppSettings.novelGlossaries[curated] =
                listOf(GlossaryTerm("mage", "penyihir", "my own mapping"))
            AppSettings.glossaryEditAt.remove(stale)
            AppSettings.glossaryEditAt.remove(curated)

            ensureDefaultGlossary(stale, "en")
            ensureDefaultGlossary(curated, "en")

            val upgraded = AppSettings.novelGlossaries.getValue(stale)
            assertTrue(upgraded.any { it.source == "VRMMORPG" })
            assertEquals(1, upgraded.count { it.source == "mage" })
            assertEquals(
                listOf(GlossaryTerm("mage", "penyihir", "my own mapping")),
                AppSettings.novelGlossaries.getValue(curated),
            )
        } finally {
            AppSettings.novelGlossaries.remove(stale)
            AppSettings.novelGlossaries.remove(curated)
            AppSettings.glossaryEditAt.remove(stale)
            AppSettings.glossaryEditAt.remove(curated)
        }
    }

    @Test
    fun aDeletedDefaultTermIsNotRestoredByLaterSeeding() {
        val bookUrl = "https://test.invalid/default-glossary-deleted"
        try {
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
            ensureDefaultGlossary(bookUrl, "en")

            updateBookGlossary(bookUrl, "en") { terms ->
                terms.filterNot { it.source == "mage" }
            }
            ensureDefaultGlossary(bookUrl, "en")

            val terms = AppSettings.novelGlossaries.getValue(bookUrl)
            assertFalse(terms.any { it.source == "mage" })
            assertTrue(terms.any { it.source == "wizard" })
        } finally {
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
        }
    }

    @Test
    fun glossaryEditClockMovesOnlyWhenEnabledTermsChange() {
        val bookUrl = "https://test.invalid/default-glossary-clock"
        try {
            AppSettings.novelGlossaries[bookUrl] = listOf(
                GlossaryTerm("Mage", "Mage", "Kept in English in RPG context", enabled = true),
                GlossaryTerm("Knight", "Knight", "auto candidate; review before enabling", enabled = false),
            )
            AppSettings.glossaryEditAt[bookUrl] = 42L

            // Disabled-only cleanup keeps the stored list change but not the clock.
            updateBookGlossary(bookUrl, "en") { terms -> terms.filter { it.enabled } }
            assertEquals(42L, AppSettings.glossaryEditAt.getValue(bookUrl))
            assertEquals(listOf("Mage"), AppSettings.novelGlossaries.getValue(bookUrl).map { it.source })

            // Changing an enabled term's target moves the clock.
            updateBookGlossary(bookUrl, "en") { terms ->
                terms.map { it.copy(target = "Penyihir") }
            }
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) > 42L)

            val beforeToggle = AppSettings.glossaryEditAt.getValue(bookUrl)
            updateBookGlossary(bookUrl, "en") { terms -> terms.map { it.copy(enabled = false) } }
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) >= beforeToggle)
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) > 42L)
        } finally {
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
        }
    }

    @Test
    fun effectiveGlossaryTopsUpHarvestedOfflineListWithoutWriting() {
        val bookUrl = "https://test.invalid/effective-harvested-en"
        val curatedBook = "https://test.invalid/effective-curated-en"
        val clearedBook = "https://test.invalid/effective-cleared-en"
        val previousEnabled = AppSettings.glossaryEnabled
        val previousAt = AppSettings.glossaryEnabledAt
        AppSettings.glossaryEnabled = false
        listOf(bookUrl, curatedBook, clearedBook).forEach { key ->
            AppSettings.novelGlossaries.remove(key)
            AppSettings.glossaryEditAt.remove(key)
            AppSettings.glossaryOffBooks.removeAll { it == key }
        }
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))
            val storedBefore = AppSettings.novelGlossaries.getValue(bookUrl)
            assertEquals(listOf("Silent Moon Pavilion"), storedBefore.map { it.source })

            AppSettings.glossaryEnabled = true
            val effective = effectiveBookGlossary(bookUrl, "en")
            assertTrue(effective.any { it.source == "Silent Moon Pavilion" })
            assertTrue(effective.any { it.source == "mage" && it.target == "mage" })
            // Reading effective terms does not materialize defaults or move clocks.
            assertEquals(storedBefore, AppSettings.novelGlossaries.getValue(bookUrl))
            assertTrue(bookUrl !in AppSettings.glossaryEditAt)

            // Non-English sources keep their stored terms only (no RPG defaults).
            val zhBook = "https://test.invalid/effective-zh"
            AppSettings.novelGlossaries[zhBook] = listOf(
                GlossaryTerm("Silent Moon Pavilion", "Silent Moon Pavilion", "auto active"),
            )
            assertEquals(
                listOf("Silent Moon Pavilion"),
                effectiveBookGlossary(zhBook, "zh").map { it.source },
            )
            AppSettings.novelGlossaries.remove(zhBook)

            // Curated and explicitly cleared lists stay untouched.
            AppSettings.novelGlossaries[curatedBook] = listOf(
                GlossaryTerm("mage", "penyihir", "my own mapping"),
            )
            assertEquals(
                listOf("mage"),
                effectiveBookGlossary(curatedBook, "en").map { it.source },
            )
            AppSettings.novelGlossaries[clearedBook] = emptyList()
            assertTrue(effectiveBookGlossary(clearedBook, "en").isEmpty())
        } finally {
            AppSettings.glossaryEnabled = previousEnabled
            AppSettings.glossaryEnabledAt = previousAt
            listOf(bookUrl, curatedBook, clearedBook).forEach { key ->
                AppSettings.novelGlossaries.remove(key)
                AppSettings.glossaryEditAt.remove(key)
                AppSettings.glossaryOffBooks.removeAll { it == key }
            }
        }
    }

    @Test
    fun normalizedBookKeyReusesOneGlossaryEntry() {
        val canonicalUrl = "https://test.invalid/normalized-glossary"
        val routeKey = libraryBookKey("source", canonicalUrl)
        AppSettings.novelGlossaries[canonicalUrl] = listOf(GlossaryTerm("mage", "magus"))
        try {
            ensureDefaultGlossary(routeKey, "en")

            assertEquals(canonicalUrl, glossaryStorageKey(routeKey))
            assertFalse(routeKey in AppSettings.novelGlossaries)
            assertEquals("magus", AppSettings.novelGlossaries[canonicalUrl]?.single()?.target)
        } finally {
            AppSettings.novelGlossaries.remove(routeKey)
            AppSettings.novelGlossaries.remove(canonicalUrl)
        }
    }
}
