package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.core.text.literalPattern

enum class GlossaryFilter { All, Enabled, Disabled, Auto }

enum class GlossaryBulkAction { EnableAll, DisableAll, DeleteDisabled, DeleteAll }

// Harvested terms carry an internal English note starting with "auto ".
fun isAutoGlossaryTerm(term: GlossaryTerm): Boolean = term.note.startsWith("auto ")

fun glossaryTermMatches(term: GlossaryTerm, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return term.source.contains(q, ignoreCase = true) ||
        term.target.contains(q, ignoreCase = true) ||
        term.note.contains(q, ignoreCase = true)
}

fun glossaryTermVisible(term: GlossaryTerm, query: String, filter: GlossaryFilter): Boolean {
    if (!glossaryTermMatches(term, query)) return false
    return when (filter) {
        GlossaryFilter.All -> true
        GlossaryFilter.Enabled -> term.enabled
        GlossaryFilter.Disabled -> !term.enabled
        GlossaryFilter.Auto -> isAutoGlossaryTerm(term)
    }
}

fun filterGlossaryTerms(
    terms: List<GlossaryTerm>,
    query: String,
    filter: GlossaryFilter,
): List<GlossaryTerm> = terms.filter { glossaryTermVisible(it, query, filter) }

fun applyGlossaryBulk(terms: List<GlossaryTerm>, action: GlossaryBulkAction): List<GlossaryTerm> =
    when (action) {
        GlossaryBulkAction.EnableAll -> terms.map { if (it.enabled) it else it.copy(enabled = true) }
        GlossaryBulkAction.DisableAll -> terms.map { if (it.enabled) it.copy(enabled = false) else it }
        GlossaryBulkAction.DeleteDisabled -> terms.filter { it.enabled }
        GlossaryBulkAction.DeleteAll -> emptyList()
    }

fun glossarySourceConflict(terms: List<GlossaryTerm>, source: String, editingIndex: Int?): Boolean {
    val key = source.trim().lowercase()
    if (key.isEmpty()) return false
    return terms.withIndex().any { (index, term) ->
        index != editingIndex && term.source.trim().lowercase() == key
    }
}

enum class GlossaryRuleOutcome { Added, Updated, Unchanged }

data class GlossaryRuleResult(
    val rules: List<RegexRule>,
    val outcome: GlossaryRuleOutcome,
)

// Adds a whole-word literal rule from a glossary term to a book's list. A rule
// with the same pattern is updated in place instead of duplicated.
fun glossaryRuleForTerm(
    rules: List<RegexRule>,
    term: GlossaryTerm,
    newId: () -> Long,
    applyTo: RegexRuleScope,
): GlossaryRuleResult {
    val source = term.source.trim()
    val target = term.target.trim()
    if (source.isEmpty()) return GlossaryRuleResult(rules, GlossaryRuleOutcome.Unchanged)
    val pattern = literalPattern(source)
    val enabled = target.isNotEmpty() && target != source
    if (rules.any { it.pattern == pattern }) {
        val updated = rules.map { rule ->
            if (rule.pattern != pattern) {
                rule
            } else {
                rule.copy(
                    replacement = target,
                    enabled = enabled,
                    wholeWords = true,
                    scope = applyTo,
                    // Clear the internal auto marker so the rule stops being
                    // treated as an untouched harvested candidate.
                    description = if (rule.description.startsWith("auto ")) "" else rule.description,
                )
            }
        }
        if (updated == rules) return GlossaryRuleResult(rules, GlossaryRuleOutcome.Unchanged)
        return GlossaryRuleResult(updated, GlossaryRuleOutcome.Updated)
    }
    val rule = RegexRule(
        id = newId(),
        pattern = pattern,
        replacement = target,
        description = "",
        enabled = enabled,
        wholeWords = true,
        scope = applyTo,
    )
    return GlossaryRuleResult(rules + rule, GlossaryRuleOutcome.Added)
}

// The glossary term a rule was built from, matched by its literal pattern.
// Enabled terms win when the glossary carries a duplicate source.
fun glossaryTermForRule(rule: RegexRule, terms: List<GlossaryTerm>): GlossaryTerm? {
    if (rule.pattern.isEmpty()) return null
    val matching = terms.filter {
        it.source.isNotBlank() && literalPattern(it.source.trim()) == rule.pattern
    }
    return matching.firstOrNull { it.enabled } ?: matching.firstOrNull()
}

fun glossaryRuleConflicts(rule: RegexRule, term: GlossaryTerm?): Boolean =
    term != null && rule.replacement != term.target.trim()
