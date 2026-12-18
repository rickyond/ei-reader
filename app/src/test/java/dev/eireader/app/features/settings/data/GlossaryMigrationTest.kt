package dev.eireader.app.features.settings.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryMigrationTest {
    @Test
    fun disablesOnlyLegacyAutoEnabledTermsAndMarksThemAsReviewedCandidates() {
        val migrated = migrateLegacyAutoGlossaries(
            mapOf(
                "book" to listOf(
                    GlossaryTerm("Inner Court", "Inner Court", "auto kept in English", enabled = true),
                    GlossaryTerm("mage", "mage", "Kept in English in RPG context", enabled = true),
                    GlossaryTerm("approved", "approved", "auto candidate; review before enabling", enabled = true),
                    GlossaryTerm("九天雷体", "", "auto candidate; set English equivalent", enabled = false),
                ),
            ),
        ).getValue("book")

        assertFalse(migrated[0].enabled)
        assertEquals("legacy auto candidate; review before enabling", migrated[0].note)
        assertTrue(migrated[1].enabled)
        assertTrue(migrated[2].enabled)
        assertFalse(migrated[3].enabled)
        assertEquals(migrated, migrateLegacyAutoGlossaries(mapOf("book" to migrated)).getValue("book"))
    }
}
