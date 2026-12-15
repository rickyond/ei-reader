package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.GlossaryTerm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TermHarvestTest {
    private var autoEnableWas = true

    @Before
    fun rememberAutoEnable() {
        autoEnableWas = AppSettings.autoEnableGlossaryTerms
        AppSettings.autoEnableGlossaryTerms = true
    }

    @After
    fun restoreAutoEnable() {
        AppSettings.autoEnableGlossaryTerms = autoEnableWas
    }

    @Test
    fun harvestsNamesThatAlsoAppearMidSentenceAndKeepsUserTerms() {
        val bookUrl = "https://test.invalid/harvest-terms"
        val original = AppSettings.novelGlossaries[bookUrl]
        AppSettings.novelGlossaries[bookUrl] = listOf(GlossaryTerm("mage", "mage", "user"))
        try {
            val texts = listOf(
                "He used Heavenly Golden Thunder Body again.",
                "The Heavenly Golden Thunder Body glowed. 《九天雷体》 activated.",
                "The Old master returned.",
                "And Chief Oh called.",
                "But Jeon Myeong entered. Has Jeon Myeong returned?",
                "Both Director Kim and Deputy Oh Hyun waited.",
                "He relied on Ghostly Yin Transforming Immortal Body again.",
                "Raise The Sword opened the fight.",
                "Hearing His Voice ended the chapter.",
                "Golden Core\nOnly The Strong survived.",
            )

            harvestTerms(bookUrl, "en", texts)
            val terms = AppSettings.novelGlossaries.getValue(bookUrl)

            assertEquals("user", terms.first { it.source == "mage" }.note)
            val skillCandidate = terms.first { it.source == "Heavenly Golden Thunder Body" }
            assertEquals("Heavenly Golden Thunder Body", skillCandidate.target)
            assertTrue(skillCandidate.enabled)
            assertEquals("auto active", skillCandidate.note)
            val cjkCandidate = terms.first { it.source == "九天雷体" }
            assertEquals("九天雷体", cjkCandidate.target)
            assertEquals("auto active", cjkCandidate.note)
            assertTrue(cjkCandidate.enabled)
            assertTrue(terms.none { it.source == "Director Kim" })
            assertTrue(terms.none { it.source == "The Old" })
            assertTrue(terms.none {
                it.source.startsWith("And ") || it.source.startsWith("But ") ||
                    it.source.startsWith("Only ") || it.source.startsWith("Has ") ||
                    it.source.startsWith("Both ")
            })
            assertTrue(terms.any { it.source == "Jeon Myeong" })
            assertTrue(terms.any { it.source == "Ghostly Yin Transforming Immortal Body" })
            // Sentence openers that never appear mid-sentence are ordinary prose.
            assertTrue(terms.none { it.source == "Raise The Sword" })
            assertTrue(terms.none { it.source == "Hearing His Voice" })
            assertTrue(terms.none { "Only The Strong" in it.source || "Golden Core Only" in it.source })
        } finally {
            if (original == null) AppSettings.novelGlossaries.remove(bookUrl)
            else AppSettings.novelGlossaries[bookUrl] = original
        }
    }

    @Test
    fun reviewModeAddsDisabledCandidates() {
        val bookUrl = "https://test.invalid/harvest-review-mode"
        val original = AppSettings.novelGlossaries[bookUrl]
        AppSettings.novelGlossaries[bookUrl] = emptyList()
        AppSettings.autoEnableGlossaryTerms = false
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            val term = AppSettings.novelGlossaries.getValue(bookUrl)
                .first { it.source == "Silent Moon Pavilion" }
            assertEquals("Silent Moon Pavilion", term.target)
            assertEquals("auto candidate; review before enabling", term.note)
            assertFalse(term.enabled)
        } finally {
            if (original == null) AppSettings.novelGlossaries.remove(bookUrl)
            else AppSettings.novelGlossaries[bookUrl] = original
        }
    }

    @Test
    fun anySourceLanguageCanAutoActivateItsHarvestedNames() {
        val bookUrl = "https://test.invalid/harvest-spanish-source"
        val original = AppSettings.novelGlossaries[bookUrl]
        AppSettings.novelGlossaries[bookUrl] = emptyList()
        try {
            harvestTerms(bookUrl, "es", listOf("Visitó la Casa Roja ayer. Vio la Casa Roja al fondo."))

            val term = AppSettings.novelGlossaries.getValue(bookUrl)
                .first { it.source == "Casa Roja" }
            // A preserved spelling works for every source, not only English.
            assertEquals("Casa Roja", term.target)
            assertEquals("auto active", term.note)
            assertTrue(term.enabled)
        } finally {
            if (original == null) AppSettings.novelGlossaries.remove(bookUrl)
            else AppSettings.novelGlossaries[bookUrl] = original
        }
    }

    @Test
    fun normalizesLeadingSentenceWordsInExistingHarvestedCandidates() {
        val bookUrl = "https://test.invalid/normalize-harvested-terms"
        val original = AppSettings.novelGlossaries[bookUrl]
        AppSettings.novelGlossaries[bookUrl] = listOf(
            GlossaryTerm("And Chief Oh", "And Chief Oh", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("But Jeon Myeong", "But Jeon Myeong", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("Jeon Myeong", "Jeon Myeong", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("Only Jeon Myeong", "Only Jeon Myeong", "auto active", enabled = true),
            GlossaryTerm("Golden Core Only The Strong", "Golden Core Only The Strong", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("Heavenly Golden Thunder Body", "Heavenly Golden Thunder Body", "auto active", enabled = true),
            GlossaryTerm("Qi", "Qi", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("And Jeon Myeong", "Custom target", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("Director Kim", "Director Kim", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("User And Name", "Manual target", "manual", enabled = false),
        )
        try {
            normalizeHarvestedGlossary(bookUrl, "en")
            val terms = AppSettings.novelGlossaries.getValue(bookUrl)

            assertTrue(terms.none { it.source == "And Chief Oh" || it.source == "Chief Oh" })
            assertEquals(1, terms.count { it.source == "Jeon Myeong" })
            assertTrue(terms.first { it.source == "Jeon Myeong" }.enabled)
            assertTrue(terms.any { it.source == "Heavenly Golden Thunder Body" && it.enabled })
            assertTrue(terms.none { "Only The Strong" in it.source || "Golden Core Only" in it.source })
            assertTrue(terms.any { it.source == "Qi" && it.enabled.not() })
            assertTrue(terms.any { it.source == "And Jeon Myeong" && it.target == "Custom target" })
            assertTrue(terms.any { it.source == "Director Kim" })
            assertTrue(terms.any { it.source == "User And Name" && it.target == "Manual target" })
        } finally {
            if (original == null) AppSettings.novelGlossaries.remove(bookUrl)
            else AppSettings.novelGlossaries[bookUrl] = original
        }
    }

    @Test
    fun repeatedHarvestOfSameChapterDoesNotGrowGlossaryPastItsCandidateBatch() {
        val bookUrl = "https://test.invalid/harvest-idempotence"
        val original = AppSettings.novelGlossaries[bookUrl]
        AppSettings.novelGlossaries[bookUrl] = emptyList()
        try {
            val suffixes = listOf(
                "Amber", "Azure", "Bronze", "Crimson", "Crystal", "Ebon", "Emerald", "Fallen",
                "Golden", "Hidden", "Ivory", "Jade", "Jadeite", "Lunar", "Obsidian", "Phantom",
                "Radiant", "Silver", "Storm", "Violet", "Winter", "Yellow", "Zenith", "Ancient",
                "Blazing",
            )
            val texts = suffixes.flatMap { suffix ->
                listOf(
                    "He used the ${suffix} Thunder Technique.",
                    "The ${suffix} Thunder Technique answered.",
                )
            }

            harvestTerms(bookUrl, "en", texts)
            val firstCount = AppSettings.novelGlossaries.getValue(bookUrl).size
            harvestTerms(bookUrl, "en", texts)

            assertEquals(20, firstCount)
            assertEquals(firstCount, AppSettings.novelGlossaries.getValue(bookUrl).size)
        } finally {
            if (original == null) AppSettings.novelGlossaries.remove(bookUrl)
            else AppSettings.novelGlossaries[bookUrl] = original
        }
    }
}
