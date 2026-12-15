package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.GlossaryTerm
import dev.mirutime.data.library.libraryBookKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultGlossaryTest {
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
