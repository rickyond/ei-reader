package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.core.text.literalPattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryManagementTest {
    private fun term(
        source: String,
        target: String = source,
        note: String = "",
        enabled: Boolean = true,
    ) = GlossaryTerm(source = source, target = target, note = note, enabled = enabled)

    @Test
    fun `search matches source target and note case-insensitively`() {
        val mage = term("Mage", "Penyihir", note = "kept in English")
        assertTrue(glossaryTermMatches(mage, ""))
        assertTrue(glossaryTermMatches(mage, "MAGE"))
        assertTrue(glossaryTermMatches(mage, "penyihir"))
        assertTrue(glossaryTermMatches(mage, "ENGLISH"))
        assertFalse(glossaryTermMatches(mage, "knight"))
    }

    @Test
    fun `filter combines with search and covers enabled disabled auto`() {
        val enabled = term("Mage", "Penyihir")
        val disabled = term("Knight", note = "auto candidate; review before enabling", enabled = false)
        val auto = term("Sword Saint", target = "Sword Saint", note = "auto active", enabled = true)
        val terms = listOf(enabled, disabled, auto)

        assertEquals(terms, filterGlossaryTerms(terms, "", GlossaryFilter.All))
        assertEquals(listOf(enabled, auto), filterGlossaryTerms(terms, "", GlossaryFilter.Enabled))
        assertEquals(listOf(disabled), filterGlossaryTerms(terms, "", GlossaryFilter.Disabled))
        assertEquals(listOf(disabled, auto), filterGlossaryTerms(terms, "", GlossaryFilter.Auto))
        assertEquals(listOf(auto), filterGlossaryTerms(terms, "sword", GlossaryFilter.Auto))
        assertEquals(listOf(disabled), filterGlossaryTerms(terms, "review", GlossaryFilter.Disabled))
        assertTrue(filterGlossaryTerms(terms, "mage", GlossaryFilter.Disabled).isEmpty())
        assertFalse(isAutoGlossaryTerm(enabled))
        assertTrue(isAutoGlossaryTerm(disabled))
    }

    @Test
    fun `bulk actions transform without touching unrelated terms`() {
        val enabled = term("Mage", "Penyihir")
        val disabled = term("Knight", "Ksatria", enabled = false)
        val terms = listOf(enabled, disabled)

        assertEquals(
            listOf(enabled, disabled.copy(enabled = true)),
            applyGlossaryBulk(terms, GlossaryBulkAction.EnableAll),
        )
        assertEquals(
            listOf(enabled.copy(enabled = false), disabled),
            applyGlossaryBulk(terms, GlossaryBulkAction.DisableAll),
        )
        assertEquals(listOf(enabled), applyGlossaryBulk(terms, GlossaryBulkAction.DeleteDisabled))
        assertTrue(applyGlossaryBulk(terms, GlossaryBulkAction.DeleteAll).isEmpty())
    }

    @Test
    fun `source conflict is case-insensitive trimmed and ignores the edited row`() {
        val terms = listOf(term("Mage", "Penyihir"), term("Knight"))
        assertTrue(glossarySourceConflict(terms, " mage ", editingIndex = null))
        assertTrue(glossarySourceConflict(terms, "KNIGHT", editingIndex = 0))
        assertFalse(glossarySourceConflict(terms, "mage", editingIndex = 0))
        assertFalse(glossarySourceConflict(terms, "  ", editingIndex = null))
        assertFalse(glossarySourceConflict(terms, "Dragon", editingIndex = null))
    }

    private fun rule(
        id: Long = 1,
        pattern: String = "Mage",
        replacement: String = "",
        enabled: Boolean = true,
    ) = RegexRule(
        id = id,
        pattern = pattern,
        replacement = replacement,
        description = "",
        enabled = enabled,
        wholeWords = true,
        scope = RegexRuleScope.Both,
    )

    @Test
    fun `glossary rule adds a literal whole-word rule and updates duplicates`() {
        val term = term("Sword Saint", "Santo Pedang")
        val added = glossaryRuleForTerm(emptyList(), term, { 7L }, RegexRuleScope.Translation)
        assertEquals(GlossaryRuleOutcome.Added, added.outcome)
        val created = added.rules.single()
        assertEquals(7L, created.id)
        assertEquals(literalPattern("Sword Saint"), created.pattern)
        assertEquals("Santo Pedang", created.replacement)
        assertEquals("", created.description)
        assertEquals(RegexRuleScope.Translation, created.scope)
        assertTrue(created.enabled)
        assertTrue(created.wholeWords)

        val other = rule(id = 9, pattern = "x", replacement = "y")
        val updated = glossaryRuleForTerm(
            added.rules + other,
            term("Sword Saint", "Pendekar"),
            { error("must not allocate a new id") },
            RegexRuleScope.Both,
        )
        assertEquals(GlossaryRuleOutcome.Updated, updated.outcome)
        assertEquals(2, updated.rules.size)
        val deduped = updated.rules.first { it.id == 7L }
        assertEquals("Pendekar", deduped.replacement)
        assertTrue(deduped.enabled)
        assertTrue(deduped.wholeWords)
        assertEquals(RegexRuleScope.Both, deduped.scope)

        val same = glossaryRuleForTerm(
            updated.rules,
            term("Sword Saint", "Pendekar"),
            { error("must not allocate a new id") },
            RegexRuleScope.Both,
        )
        assertEquals(GlossaryRuleOutcome.Unchanged, same.outcome)
        assertEquals(updated.rules, same.rules)

        // Same source and target stays off: enabling an identical replacement
        // would only churn the text.
        val kept = glossaryRuleForTerm(emptyList(), term("Mage", "Mage"), { 3L }, RegexRuleScope.Both)
        assertFalse(kept.rules.single().enabled)

        val blank = glossaryRuleForTerm(added.rules, term("  ", "x"), { 4L }, RegexRuleScope.Both)
        assertEquals(GlossaryRuleOutcome.Unchanged, blank.outcome)
        assertEquals(added.rules, blank.rules)
    }

    @Test
    fun `glossary rule update resets whole words and scope like a new rule`() {
        val old = rule(
            id = 5,
            pattern = literalPattern("Mage"),
            replacement = "Penyihir",
        ).copy(wholeWords = false, scope = RegexRuleScope.Original)
        val result = glossaryRuleForTerm(
            listOf(old),
            term("Mage", "Penyihir"),
            { error("must not allocate a new id") },
            RegexRuleScope.Translation,
        )
        assertEquals(GlossaryRuleOutcome.Updated, result.outcome)
        val updated = result.rules.single()
        assertTrue(updated.wholeWords)
        assertEquals(RegexRuleScope.Translation, updated.scope)
        assertEquals("Penyihir", updated.replacement)
    }

    @Test
    fun `glossary rule update touches every duplicate pattern and clears only auto descriptions`() {
        val pattern = literalPattern("Mage")
        val auto = rule(
            id = 1,
            pattern = pattern,
            replacement = "",
            enabled = false,
        ).copy(description = "auto detected; fill in the replacement", wholeWords = false)
        val manual = rule(
            id = 2,
            pattern = pattern,
            replacement = "Ahli",
            enabled = false,
        ).copy(description = "my note", scope = RegexRuleScope.Original)
        val unrelated = rule(id = 3, pattern = "x", replacement = "y")

        val result = glossaryRuleForTerm(
            listOf(auto, manual, unrelated),
            term("Mage", "Penyihir"),
            { error("must not allocate a new id") },
            RegexRuleScope.Both,
        )
        assertEquals(GlossaryRuleOutcome.Updated, result.outcome)
        val updated = result.rules.filter { it.pattern == pattern }
        assertEquals(2, updated.size)
        assertTrue(
            updated.all {
                it.replacement == "Penyihir" && it.enabled && it.wholeWords &&
                    it.scope == RegexRuleScope.Both
            },
        )
        // Auto marker is cleared so the rule leaves the bulk-auto group.
        assertEquals("", updated.first { it.id == 1L }.description)
        assertEquals("my note", updated.first { it.id == 2L }.description)
        assertEquals(unrelated, result.rules.first { it.id == 3L })

        val same = glossaryRuleForTerm(
            result.rules,
            term("Mage", "Penyihir"),
            { error("must not allocate a new id") },
            RegexRuleScope.Both,
        )
        assertEquals(GlossaryRuleOutcome.Unchanged, same.outcome)
        assertEquals(result.rules, same.rules)
    }

    @Test
    fun `glossary rule lookup uses literal patterns and flags conflicts`() {
        val disabled = term("Mage", "Penyihir", enabled = false)
        val enabled = term("Mage", "Ahli Sihir", enabled = true)
        val terms = listOf(disabled, enabled, term("A.B", "Titik"))
        val mageRule = rule(pattern = literalPattern("Mage"), replacement = "Penyihir")

        assertEquals("Ahli Sihir", glossaryTermForRule(mageRule, terms)?.target)
        assertTrue(glossaryRuleConflicts(mageRule, glossaryTermForRule(mageRule, terms)))
        val aligned = mageRule.copy(replacement = "Ahli Sihir")
        assertFalse(glossaryRuleConflicts(aligned, glossaryTermForRule(aligned, terms)))

        // A regex wildcard pattern is not the glossary's literal pattern.
        assertNull(glossaryTermForRule(rule(pattern = "A.B"), terms))
        assertNull(glossaryTermForRule(rule(pattern = ""), terms))
        assertFalse(glossaryRuleConflicts(mageRule, null))
    }
}
