package dev.mirutime.app.features.translation.data

import dev.mirutime.translator.TranslationUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationQualityTest {

    @Test
    fun `source script left in the translation is flagged`() {
        val units = listOf(TranslationUnit("0", "他走进宗门，看见师父。"))
        val report = assessTranslationQuality(units, mapOf(0 to "他走进宗门，看见师父。"))

        assertEquals(QualityIssue.Untranslated, report.issues[0])
        assertEquals(1, report.untranslated)
        assertTrue(report.mostlyUntranslated)
    }

    @Test
    fun `a translated block is not flagged`() {
        val units = listOf(TranslationUnit("0", "他走进宗门，看见师父。"))
        val report = assessTranslationQuality(
            units,
            mapOf(0 to "He walked into the sect and saw his master."),
        )

        assertTrue(report.issues.isEmpty())
        assertEquals(1, report.passed)
        assertFalse(report.mostlyUntranslated)
    }

    @Test
    fun `proper nouns kept in the source script are a minority and stay unflagged`() {
        val units = listOf(TranslationUnit("0", "韩非走进宗门。"))
        val report = assessTranslationQuality(
            units,
            mapOf(0 to "Han Fei 韩 walked into the sect."),
        )

        assertTrue(report.issues.isEmpty())
    }

    @Test
    fun `japanese kana leak is flagged`() {
        val units = listOf(TranslationUnit("0", "彼は剣を抜いた。"))
        val report = assessTranslationQuality(units, mapOf(0 to "彼は剣を抜いた。"))

        assertEquals(QualityIssue.Untranslated, report.issues[0])
    }

    @Test
    fun `a latin source is never flagged by script`() {
        val units = listOf(TranslationUnit("0", "Hello world"))
        // Identical text, but both are Latin: the gate must stay quiet here.
        val report = assessTranslationQuality(units, mapOf(0 to "Hello world"))

        assertTrue(report.issues.isEmpty())
    }

    @Test
    fun `an empty translation is an Empty issue and never fails the chapter`() {
        val units = listOf(TranslationUnit("0", "他走进宗门。"))
        val report = assessTranslationQuality(units, mapOf(0 to "   "))

        assertEquals(QualityIssue.Empty, report.issues[0])
        assertEquals(0, report.untranslated)
        assertFalse(report.mostlyUntranslated)
    }

    @Test
    fun `blank source blocks are not counted`() {
        val units = listOf(
            TranslationUnit("0", "他走进宗门。"),
            TranslationUnit("1", "   "),
        )
        val report = assessTranslationQuality(
            units,
            mapOf(0 to "He walked into the sect.", 1 to "   "),
        )

        assertEquals(1, report.total)
        assertTrue(report.issues.isEmpty())
    }

    @Test
    fun `a minority of leaked blocks is kept`() {
        val units = listOf(
            TranslationUnit("0", "他走进宗门。"),
            TranslationUnit("1", "他拔出了剑。"),
            TranslationUnit("2", "他击败了敌人。"),
        )
        val report = assessTranslationQuality(
            units,
            mapOf(
                0 to "He walked into the sect.",
                1 to "He drew his sword.",
                2 to "他击败了敌人。",
            ),
        )

        assertEquals(1, report.untranslated)
        assertFalse(report.mostlyUntranslated)
    }

    @Test
    fun `a majority of leaked blocks fails`() {
        val units = listOf(
            TranslationUnit("0", "他走进宗门。"),
            TranslationUnit("1", "他拔出了剑。"),
            TranslationUnit("2", "他击败了敌人。"),
        )
        val report = assessTranslationQuality(
            units,
            mapOf(
                0 to "He walked into the sect.",
                1 to "他拔出了剑。",
                2 to "他击败了敌人。",
            ),
        )

        assertEquals(2, report.untranslated)
        assertTrue(report.mostlyUntranslated)
    }
}
