package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.core.text.RegexRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TermHarvestTest {
    private var autoEnableWas = true
    private var glossaryWas = true

    @Before
    fun rememberSwitches() {
        autoEnableWas = AppSettings.autoEnableGlossaryTerms
        glossaryWas = AppSettings.glossaryEnabled
        AppSettings.autoEnableGlossaryTerms = true
        AppSettings.glossaryEnabled = true
    }

    @After
    fun restoreSwitches() {
        AppSettings.autoEnableGlossaryTerms = autoEnableWas
        AppSettings.glossaryEnabled = glossaryWas
    }

    private fun rules(bookUrl: String): List<RegexRule> =
        AppSettings.novelRegexRules[bookUrl].orEmpty()

    private fun rule(bookUrl: String, term: String): RegexRule =
        rules(bookUrl).first { it.pattern == term }

    @Test
    fun harvestsMidSentenceNamesAsInactiveTermReplacementRules() {
        val bookUrl = "https://test.invalid/harvest-terms"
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
        try {
            harvestTerms(bookUrl, "en", texts)
            val seeded = rules(bookUrl)

            val skill = rule(bookUrl, "Heavenly Golden Thunder Body")
            // A detected term only seeds the rule: the user fills the target.
            assertEquals("", skill.replacement)
            assertFalse(skill.enabled)
            assertTrue(skill.wholeWords)
            assertEquals("auto detected; fill in the replacement", skill.description)
            assertEquals(rule(bookUrl, "九天雷体").pattern, "九天雷体")
            assertTrue(seeded.none { it.pattern == "Director Kim" })
            assertTrue(seeded.none { it.pattern == "The Old" })
            assertTrue(
                seeded.none {
                    it.pattern.startsWith("And ") || it.pattern.startsWith("But ") ||
                        it.pattern.startsWith("Only ") || it.pattern.startsWith("Has ") ||
                        it.pattern.startsWith("Both ")
                },
            )
            assertTrue(seeded.any { it.pattern == "Jeon Myeong" })
            assertTrue(seeded.any { it.pattern == "Ghostly Yin Transforming Immortal Body" })
            // Sentence openers that never appear mid-sentence are ordinary prose.
            assertTrue(seeded.none { it.pattern == "Raise The Sword" })
            assertTrue(seeded.none { it.pattern == "Hearing His Voice" })
            assertTrue(seeded.none { "Only The Strong" in it.pattern || "Golden Core Only" in it.pattern })
            // Detection no longer writes the glossary.
            assertTrue(AppSettings.novelGlossaries[bookUrl].isNullOrEmpty())
        } finally {
            AppSettings.novelRegexRules.remove(bookUrl)
            AppSettings.novelGlossaries.remove(bookUrl)
        }
    }

    @Test
    fun detectionSwitchOffAddsNothing() {
        val bookUrl = "https://test.invalid/harvest-review-mode"
        AppSettings.autoEnableGlossaryTerms = false
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            assertTrue(rules(bookUrl).isEmpty())
        } finally {
            AppSettings.novelRegexRules.remove(bookUrl)
        }
    }

    @Test
    fun masterGlossarySwitchOffBeatsTheDetectionSwitch() {
        val bookUrl = "https://test.invalid/harvest-master-off"
        AppSettings.glossaryEnabled = false
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            assertTrue(rules(bookUrl).isEmpty())
        } finally {
            AppSettings.novelRegexRules.remove(bookUrl)
        }
    }

    @Test
    fun anySourceLanguageSeedsItsHarvestedNames() {
        val bookUrl = "https://test.invalid/harvest-spanish-source"
        try {
            harvestTerms(bookUrl, "es", listOf("Visitó la Casa Roja ayer. Vio la Casa Roja al fondo."))

            assertEquals("Casa Roja", rule(bookUrl, "Casa Roja").pattern)
        } finally {
            AppSettings.novelRegexRules.remove(bookUrl)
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
    fun normalizingDisabledHarvestedCandidatesDoesNotMoveTheEditClock() {
        val bookUrl = "https://test.invalid/normalize-clock"
        AppSettings.novelGlossaries[bookUrl] = listOf(
            GlossaryTerm("And Chief Oh", "And Chief Oh", "auto candidate; review before enabling", enabled = false),
            GlossaryTerm("Heavenly Golden Thunder Body", "Heavenly Golden Thunder Body", "auto active", enabled = true),
        )
        AppSettings.glossaryEditAt[bookUrl] = 42L
        try {
            // Dropping a disabled noise candidate changes the stored list only.
            normalizeHarvestedGlossary(bookUrl, "en")
            assertEquals(42L, AppSettings.glossaryEditAt.getValue(bookUrl))
            assertTrue(AppSettings.novelGlossaries.getValue(bookUrl).none { it.source == "And Chief Oh" })

            // Changing an enabled term is effective and moves the clock.
            updateBookGlossary(bookUrl, "en") { terms ->
                terms.map { it.copy(target = "Tubuh Guntur Emas Surgawi") }
            }
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) > 42L)

            val beforeDisable = AppSettings.glossaryEditAt.getValue(bookUrl)
            updateBookGlossary(bookUrl, "en") { terms -> terms.map { it.copy(enabled = false) } }
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) >= beforeDisable)
        } finally {
            AppSettings.novelGlossaries.remove(bookUrl)
            AppSettings.glossaryEditAt.remove(bookUrl)
        }
    }

    @Test
    fun repeatedHarvestOfSameChapterDoesNotGrowRulesPastItsCandidateBatch() {
        val bookUrl = "https://test.invalid/harvest-idempotence"
        val suffixes = listOf(
            "Amber", "Azure", "Bronze", "Crimson", "Crystal", "Ebon", "Emerald", "Fallen",
            "Golden", "Hidden", "Ivory", "Jade", "Jadeite", "Lunar", "Obsidian", "Phantom",
            "Radiant", "Silver", "Storm", "Violet", "Winter", "Yellow", "Zenith", "Ancient",
            "Blazing",
        )
        val texts = suffixes.flatMap { suffix ->
            listOf(
                "He used the $suffix Thunder Technique.",
                "The $suffix Thunder Technique answered.",
            )
        }
        try {
            harvestTerms(bookUrl, "en", texts)
            val firstCount = rules(bookUrl).size
            harvestTerms(bookUrl, "en", texts)

            assertEquals(20, firstCount)
            assertEquals(firstCount, rules(bookUrl).size)
        } finally {
            AppSettings.novelRegexRules.remove(bookUrl)
        }
    }
}
