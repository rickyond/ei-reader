package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TermHarvestTest {
    private var autoEnableWas = true
    private var glossaryWas = false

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

    private fun cleanup(bookUrl: String) {
        AppSettings.novelGlossaries.remove(bookUrl)
        AppSettings.novelRegexRules.remove(bookUrl)
        AppSettings.glossaryEditAt.remove(bookUrl)
        AppSettings.glossaryOffBooks.removeAll { it == bookUrl }
    }

    @Test
    fun harvestsMidSentenceNamesIntoBookGlossary() {
        val bookUrl = "https://test.invalid/harvest-terms"
        cleanup(bookUrl)
        AppSettings.novelGlossaries[bookUrl] = listOf(GlossaryTerm("mage", "mage", "user"))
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
            val terms = AppSettings.novelGlossaries.getValue(bookUrl)

            assertEquals("user", terms.first { it.source == "mage" }.note)
            val skill = terms.first { it.source == "Heavenly Golden Thunder Body" }
            assertEquals("Heavenly Golden Thunder Body", skill.target)
            assertEquals("auto active", skill.note)
            assertTrue(skill.enabled)
            val cjk = terms.first { it.source == "九天雷体" }
            assertEquals("九天雷体", cjk.target)
            assertEquals("auto active", cjk.note)
            assertTrue(cjk.enabled)
            assertTrue(terms.none { it.source == "Director Kim" })
            assertTrue(terms.none { it.source == "The Old" })
            assertTrue(
                terms.none {
                    it.source.startsWith("And ") || it.source.startsWith("But ") ||
                        it.source.startsWith("Only ") || it.source.startsWith("Has ") ||
                        it.source.startsWith("Both ")
                },
            )
            assertTrue(terms.any { it.source == "Jeon Myeong" })
            assertTrue(terms.any { it.source == "Ghostly Yin Transforming Immortal Body" })
            // Sentence openers that never appear mid-sentence are ordinary prose.
            assertTrue(terms.none { it.source == "Raise The Sword" })
            assertTrue(terms.none { it.source == "Hearing His Voice" })
            assertTrue(terms.none { "Only The Strong" in it.source || "Golden Core Only" in it.source })
            // Harvest writes the glossary only, never Term replacement rules.
            assertTrue(AppSettings.novelRegexRules[bookUrl].isNullOrEmpty())
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun detectionSwitchOffAddsNothing() {
        val bookUrl = "https://test.invalid/harvest-detection-off"
        cleanup(bookUrl)
        AppSettings.autoEnableGlossaryTerms = false
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            assertTrue(AppSettings.novelGlossaries[bookUrl].isNullOrEmpty())
            assertTrue(AppSettings.novelRegexRules[bookUrl].isNullOrEmpty())
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun masterSwitchOffStillCollectsIntoGlossaryButTermsStayInactive() {
        val bookUrl = "https://test.invalid/harvest-master-off"
        cleanup(bookUrl)
        AppSettings.glossaryEnabled = false
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            val term = AppSettings.novelGlossaries.getValue(bookUrl)
                .first { it.source == "Silent Moon Pavilion" }
            assertEquals("Silent Moon Pavilion", term.target)
            assertEquals("auto active", term.note)
            assertTrue(term.enabled)
            // Master off keeps collected terms out of the prompt until opted in.
            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())
            assertNull(AppSettings.glossaryEditAt[bookUrl])
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun perBookSwitchOffSkipsHarvest() {
        val bookUrl = "https://test.invalid/harvest-per-book-off"
        cleanup(bookUrl)
        try {
            setBookGlossaryEnabled(bookUrl, false)
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            assertTrue(bookUrl !in AppSettings.novelGlossaries)
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun harvestDoesNotMoveEditClockButUserEditsStillDo() {
        val bookUrl = "https://test.invalid/harvest-clock"
        cleanup(bookUrl)
        AppSettings.novelGlossaries[bookUrl] = listOf(
            GlossaryTerm("mage", "mage", "Kept in English in RPG context", enabled = true),
        )
        AppSettings.glossaryEditAt[bookUrl] = 42L
        try {
            harvestTerms(bookUrl, "en", listOf("He entered the Silent Moon Pavilion at dusk."))

            assertEquals(42L, AppSettings.glossaryEditAt.getValue(bookUrl))
            assertTrue(
                AppSettings.novelGlossaries.getValue(bookUrl)
                    .any { it.source == "Silent Moon Pavilion" && it.enabled },
            )

            updateBookGlossary(bookUrl, "en") { it + GlossaryTerm("guild", "Guild") }
            assertTrue(AppSettings.glossaryEditAt.getValue(bookUrl) > 42L)
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun freshInstallHarvestsWhileMasterOffAndEnablingLaterExposesTerms() {
        val bookUrl = "https://test.invalid/harvest-fresh-install"
        cleanup(bookUrl)
        AppSettings.glossaryEnabled = false
        AppSettings.autoEnableGlossaryTerms = true
        try {
            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())

            harvestTerms(
                bookUrl,
                "en",
                listOf(
                    "He entered the Silent Moon Pavilion at dusk.",
                    "He trained the Heavenly Golden Thunder Body daily.",
                ),
            )

            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())
            assertNull(AppSettings.glossaryEditAt[bookUrl])
            val stored = AppSettings.novelGlossaries.getValue(bookUrl)
            assertTrue(
                stored.any {
                    it.source == "Silent Moon Pavilion" && it.target == it.source &&
                        it.note == "auto active" && it.enabled
                },
            )
            assertTrue(
                stored.any {
                    it.source == "Heavenly Golden Thunder Body" && it.target == it.source &&
                        it.note == "auto active" && it.enabled
                },
            )

            AppSettings.glossaryEnabled = true
            val effective = effectiveBookGlossary(bookUrl, "en")
            assertTrue(effective.any { it.source == "Silent Moon Pavilion" })
            assertTrue(effective.any { it.source == "Heavenly Golden Thunder Body" })
            assertTrue(effective.any { it.source == "mage" })
            assertEquals(stored, AppSettings.novelGlossaries.getValue(bookUrl))
            assertNull(AppSettings.glossaryEditAt[bookUrl])

            ensureDefaultGlossary(bookUrl, "en")
            assertTrue(effectiveBookGlossary(bookUrl, "en").any { it.source == "mage" })
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun anySourceLanguageHarvestsItsNames() {
        val bookUrl = "https://test.invalid/harvest-spanish-source"
        cleanup(bookUrl)
        try {
            harvestTerms(bookUrl, "es", listOf("Visitó la Casa Roja ayer. Vio la Casa Roja al fondo."))

            val term = AppSettings.novelGlossaries.getValue(bookUrl).first { it.source == "Casa Roja" }
            assertEquals("Casa Roja", term.target)
            assertEquals("auto active", term.note)
            assertTrue(term.enabled)
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun deduplicatesCaseInsensitivelyAndRepeatedHarvestIsIdempotent() {
        val bookUrl = "https://test.invalid/harvest-dedupe"
        cleanup(bookUrl)
        AppSettings.novelGlossaries[bookUrl] = listOf(
            GlossaryTerm("silent moon pavilion", "Bulan Sunyi", "user"),
        )
        val texts = listOf(
            "He entered the Silent Moon Pavilion at dusk.",
            "He left the Silent Moon Pavilion at dawn.",
            "She found the Amber Thunder Technique.",
        )
        try {
            harvestTerms(bookUrl, "en", texts)
            val first = AppSettings.novelGlossaries.getValue(bookUrl)

            assertEquals(1, first.count { it.source.equals("silent moon pavilion", ignoreCase = true) })
            assertEquals("Bulan Sunyi", first.first { it.source.equals("silent moon pavilion", ignoreCase = true) }.target)
            assertTrue(first.any { it.source == "Amber Thunder Technique" && it.enabled })

            harvestTerms(bookUrl, "en", texts)
            assertEquals(first, AppSettings.novelGlossaries.getValue(bookUrl))
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun repeatedHarvestOfSameChapterStopsAtTwentyNewTermsPerCall() {
        val bookUrl = "https://test.invalid/harvest-idempotence"
        cleanup(bookUrl)
        AppSettings.novelGlossaries[bookUrl] = emptyList()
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
            val firstCount = AppSettings.novelGlossaries.getValue(bookUrl).size
            harvestTerms(bookUrl, "en", texts)

            assertEquals(20, firstCount)
            assertEquals(firstCount, AppSettings.novelGlossaries.getValue(bookUrl).size)
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun harvestStopsAtFiveHundredTermsPerBook() {
        val bookUrl = "https://test.invalid/harvest-cap"
        cleanup(bookUrl)
        AppSettings.novelGlossaries[bookUrl] = (0 until 495).map {
            GlossaryTerm("Seed Term $it", "Seed Term $it", "user")
        }
        val names = listOf(
            "Amber", "Azure", "Bronze", "Crimson", "Crystal",
            "Ebon", "Emerald", "Fallen", "Golden", "Hidden",
        )
        val text = "He used " + names.joinToString(", ") { "the $it Thunder Technique" } + "."
        try {
            harvestTerms(bookUrl, "en", listOf(text))

            val terms = AppSettings.novelGlossaries.getValue(bookUrl)
            assertEquals(500, terms.size)
            assertEquals(5, terms.count { it.note == "auto active" && it.enabled })
        } finally {
            cleanup(bookUrl)
        }
    }

    @Test
    fun normalizesLeadingSentenceWordsInExistingHarvestedCandidates() {
        val bookUrl = "https://test.invalid/normalize-harvested-terms"
        cleanup(bookUrl)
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
            cleanup(bookUrl)
        }
    }

    @Test
    fun normalizingDisabledHarvestedCandidatesDoesNotMoveTheEditClock() {
        val bookUrl = "https://test.invalid/normalize-clock"
        cleanup(bookUrl)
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
            cleanup(bookUrl)
        }
    }
}
