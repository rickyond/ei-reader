package dev.eireader.app.features.settings.ui

import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.core.text.RegexRuleTarget
import dev.eireader.core.text.applyRulesFor
import dev.eireader.core.text.regexError
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Term replacement behavior helpers and screen contracts. */
class RegexRulesContractTest {
    private fun rule(
        id: Long = 1,
        pattern: String = "foo",
        replacement: String = "",
        description: String = "",
        enabled: Boolean = true,
        wholeWords: Boolean = false,
    ) = RegexRule(
        id = id,
        pattern = pattern,
        replacement = replacement,
        description = description,
        enabled = enabled,
        wholeWords = wholeWords,
        scope = RegexRuleScope.Both,
    )

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `search matches pattern replacement and description`() {
        val r = rule(pattern = "ad\\w+", replacement = "clean", description = "note for translator")
        assertTrue(ruleMatches(r, ""))
        assertTrue(ruleMatches(r, "AD"))
        assertTrue(ruleMatches(r, "clean"))
        assertTrue(ruleMatches(r, "TRANSLATOR"))
        assertFalse(ruleMatches(r, "missing"))
    }

    @Test
    fun `filter combines with search and covers off invalid and auto`() {
        val invalid = rule(1, pattern = "[unclosed")
        val duplicateA = rule(2, pattern = "same", enabled = false)
        val duplicateB = rule(3, pattern = "same")
        val auto = rule(4, pattern = "Name", description = "auto detected; fill in the replacement", enabled = false)
        val manual = rule(5, pattern = "Clean", replacement = "Neat")
        val rules = listOf(invalid, duplicateA, duplicateB, auto, manual)
        val duplicates = duplicatePatternsOf(rules)
        assertEquals(setOf("same"), duplicates)

        assertTrue(ruleHasError(invalid))
        assertFalse(ruleHasError(manual))
        assertTrue(isDuplicatePattern(duplicateA, duplicates))
        assertFalse(isDuplicatePattern(manual, duplicates))
        assertTrue(isAutoRule(auto))
        assertFalse(isAutoRule(manual))

        fun visible(query: String, filter: RegexRuleFilter) =
            rules.filter { ruleVisible(it, query, filter, duplicates) }

        assertEquals(rules, visible("", RegexRuleFilter.All))
        assertEquals(listOf(duplicateA, auto), visible("", RegexRuleFilter.Off))
        assertEquals(listOf(invalid, duplicateA, duplicateB), visible("", RegexRuleFilter.Invalid))
        assertEquals(listOf(auto), visible("", RegexRuleFilter.Auto))
        assertEquals(listOf(duplicateA, duplicateB), visible("same", RegexRuleFilter.Invalid))
        assertEquals(listOf(auto), visible("fill in", RegexRuleFilter.Auto))
        assertTrue(visible("neat", RegexRuleFilter.Off).isEmpty())
    }

    @Test
    fun `enable all auto only turns on auto rules with a replacement`() {
        val blankAuto = rule(
            1,
            pattern = "Name",
            enabled = false,
            description = "auto detected; fill in the replacement",
        )
        val readyAuto = rule(
            2,
            pattern = "Term",
            replacement = "Istilah",
            enabled = false,
            description = "auto detected; fill in the replacement",
        )
        val manual = rule(3, pattern = "x", replacement = "y", enabled = false)
        val result = enableAutoRules(listOf(blankAuto, readyAuto, manual))
        assertFalse(result[0].enabled)
        assertTrue(result[1].enabled)
        assertFalse(result[2].enabled)
    }

    @Test
    fun `rule templates compile and transform sample text`() {
        assertTrue(RegexRuleTemplate.entries.isNotEmpty())
        for (template in RegexRuleTemplate.entries) {
            assertTrue(template.pattern.isNotBlank())
            assertEquals(null, regexError(template.pattern))
        }
        val spaces = RegexRuleTemplate.CollapseSpaces
        assertEquals("a b", Regex(spaces.pattern).replace("a    b", spaces.replacement))
        val blanks = RegexRuleTemplate.CollapseBlankLines
        assertEquals("a\n\nb", Regex(blanks.pattern).replace("a\n\n\n\nb", blanks.replacement))
    }

    @Test
    fun `move swaps visible neighbours in the full list and leaves hidden rules in place`() {
        val first = rule(1, pattern = "first")
        val hidden = rule(2, pattern = "hidden", enabled = false)
        val last = rule(3, pattern = "last")
        val rules = listOf(first, hidden, last)
        val visible = listOf(first, last)

        val movedUp = moveRuleInList(rules, visible, last.id, -1)
        assertEquals(listOf(last, hidden, first), movedUp)
        val movedDown = moveRuleInList(rules, visible, first.id, 1)
        assertEquals(listOf(last, hidden, first), movedDown)

        assertSame(rules, moveRuleInList(rules, visible, first.id, -1))
        assertSame(rules, moveRuleInList(rules, visible, last.id, 1))
        assertSame(rules, moveRuleInList(rules, visible, hidden.id, 1))
    }

    @Test
    fun `whole words master matches all rules and mixed state turns all on then off`() {
        val mixed = listOf(
            rule(1, pattern = "a", wholeWords = true),
            rule(2, pattern = "b", wholeWords = false),
        )
        assertFalse(allRulesWholeWords(mixed))
        val enabled = toggleAllWholeWords(mixed)
        assertTrue(allRulesWholeWords(enabled))
        assertTrue(enabled.all { it.wholeWords })
        val disabled = toggleAllWholeWords(enabled)
        assertFalse(allRulesWholeWords(disabled))
        assertTrue(disabled.none { it.wholeWords })
        assertFalse(allRulesWholeWords(emptyList()))
        assertTrue(toggleAllWholeWords(emptyList()).isEmpty())
    }

    @Test
    fun `preview projects only the edited list with its apply-to scope`() {
        val rules = listOf(
            rule(1, pattern = "foo", replacement = "bar").copy(scope = RegexRuleScope.Original, enabled = true),
            rule(2, pattern = "off", replacement = "x", enabled = false),
        )
        val preview = previewRules(rules, RegexRuleScope.Translation)
        assertTrue(preview.all { it.scope == RegexRuleScope.Translation })
        assertEquals(1, preview.count { it.enabled })
        assertEquals(RegexRuleScope.Original, rules.first().scope)
        assertEquals("foo", applyRulesFor(preview, "foo", RegexRuleTarget.Original))
        assertEquals("bar", applyRulesFor(preview, "foo", RegexRuleTarget.Translation))
    }

    @Test
    fun `screen uses action controls empty state and inline feedback`() {
        val screen = source("src/main/java/dev/eireader/app/features/settings/ui/RegexRulesScreen.kt")
        assertFalse(Regex("""EiFilterChip\(\s*selected = false""").containsMatchIn(screen))
        assertFalse(screen.contains("onClick = {}"))
        assertTrue(screen.contains("enabled = rules.isNotEmpty()"))
        assertTrue(screen.contains("EiDropdownMenu("))
        assertTrue(screen.contains("EiEmptyState("))
        assertTrue(screen.contains("R.string.st_rx_empty_desc"))
        assertTrue(screen.contains("R.string.st_rx_error_syntax"))
        assertTrue(screen.contains("R.string.st_rx_error_duplicate"))
        assertTrue(screen.contains("regexError(rule.pattern)"))
        assertTrue(screen.contains("R.string.st_rx_auto_badge"))
        assertTrue(screen.contains("R.string.st_rx_enable_auto"))
        assertTrue(screen.contains("EiConfirmDialog("))
        assertTrue(screen.contains("ruleVisible(it, trimmedQuery, filter, duplicates)"))
        assertFalse(screen.contains("R.string.st_rx_reorder"))
        // Cross-link to the book glossary: badge on literal-pattern matches,
        // conflict hint, read-only lookup without seeding defaults.
        assertTrue(screen.contains("glossaryTermForRule(rule, glossaryTerms)"))
        assertTrue(screen.contains("glossaryRuleConflicts(rule, glossaryTerm)"))
        assertTrue(screen.contains("glossaryStorageKey(it)"))
        assertTrue(screen.contains("R.string.st_rx_glossary_badge"))
        assertTrue(screen.contains("R.string.st_rx_glossary_conflict_fmt"))
        assertFalse(screen.contains("ensureDefaultGlossary"))
    }
}
