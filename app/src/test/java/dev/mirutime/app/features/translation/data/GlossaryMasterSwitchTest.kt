package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryMasterSwitchTest {

    @Test
    fun `master switch off stops injection seeding and harvesting`() {
        val bookUrl = "https://test.invalid/master-switch-off"
        val previous = AppSettings.glossaryEnabled
        AppSettings.novelGlossaries.remove(bookUrl)
        try {
            AppSettings.glossaryEnabled = false

            assertTrue(effectiveBookGlossary(bookUrl, "en").isEmpty())

            ensureDefaultGlossary(bookUrl, "en")
            assertTrue(bookUrl !in AppSettings.novelGlossaries)

            harvestTerms(bookUrl, "en", listOf("the Sword Saint met the Sword Saint"))
            assertTrue(bookUrl !in AppSettings.novelGlossaries)
            assertTrue(AppSettings.novelRegexRules[bookUrl].isNullOrEmpty())

            // Back on: the same book behaves exactly as before the switch.
            AppSettings.glossaryEnabled = true
            assertTrue(effectiveBookGlossary(bookUrl, "en").any { it.source == "mage" })
        } finally {
            AppSettings.glossaryEnabled = previous
            AppSettings.novelGlossaries.remove(bookUrl)
        }
    }
}
