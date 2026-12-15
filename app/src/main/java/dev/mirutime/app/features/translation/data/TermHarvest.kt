package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.GlossaryTerm

private val capitalizedTerm = Regex("""\b[A-Z][a-z]+(?:[ \t]+[A-Z][a-z]+){1,5}\b""")
private val quotedCjkTerm = Regex("""[《「]([^》」]{2,16})[》」]""")
private val leadingNoiseWords = setOf(
    "A", "An", "And", "Although", "After", "As", "At", "Because", "Before", "Both", "But",
    "By", "Finally", "For", "From", "Has", "Have", "He", "Her", "Here", "His", "However",
    "I", "If", "In", "Into", "It", "Its", "My", "Nor", "Of", "On", "Only", "Or", "Our",
    "She", "So", "Suddenly", "That", "The", "Their", "Them", "Then", "There", "These", "They",
    "This", "Those", "Though", "To", "Was", "We", "Were", "When", "Where", "While", "Who",
    "With", "Yet", "You", "Your", "Hearing", "Raise", "Raising", "Reaching", "Having", "Seeing",
    "Looking", "Being", "Feeling", "Knowing", "Finding", "Following", "Thinking", "Taking", "Making",
    "Coming", "Going", "Standing", "Watching", "Listening", "Holding", "Turning", "Returning",
)
private val titles = setOf(
    "Director", "Chief", "Manager", "Section", "Deputy", "Chairman", "President",
    "Mister", "Missus", "Sir", "Lady", "Lord", "Chapter", "Volume", "Tuan", "Nona",
)
private const val MAX_AUTO_TERMS_PER_BOOK = 500

/** Adds bounded candidates after a successful translation; auto-active ones join the prompt. */
fun harvestTerms(
    bookUrl: String,
    sourceLanguage: String?,
    texts: List<String>,
    maxNewTerms: Int = 20,
) {
    val counts = linkedMapOf<String, Int>()
    val midSentenceCounts = linkedMapOf<String, Int>()
    val quotedTerms = HashSet<String>()
    texts.forEach { text ->
        capitalizedTerm.findAll(text).forEach candidate@{ match ->
            val term = cleanCandidate(match.value) ?: return@candidate
            counts[term] = (counts[term] ?: 0) + 1
            if (hasMidSentenceEvidence(text, match)) {
                midSentenceCounts[term] = (midSentenceCounts[term] ?: 0) + 1
            }
        }
        quotedCjkTerm.findAll(text).forEach candidate@{ match ->
            val term = match.groupValues[1].trim()
            if (term.length in 2..16) {
                quotedTerms += term
                counts[term] = (counts[term] ?: 0) + 1
            }
        }
    }

    // A phrase that only ever opens a sentence is ordinary prose ("Raise The
    // Sword", "Hearing His Voice"), not a name. A real term also appears
    // mid-sentence sooner or later, so require that evidence before harvesting.
    val candidates = counts.entries
        .filter { (term, count) ->
            term in quotedTerms || (midSentenceCounts[term] ?: 0) >= 1 &&
                (term.count { it == ' ' } + 1 >= 3 || count >= 2)
        }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(maxNewTerms.coerceAtLeast(0))
        .map { it.key }

    if (candidates.isEmpty()) return
    // Auto-activation forces target == source, which only makes sense when the
    // source already uses the reader-facing Latin spelling (English books).
    val englishSource = sourceLanguage?.substringBefore('-')?.equals("en", ignoreCase = true) == true
    updateBookGlossary(bookUrl, sourceLanguage) { existing ->
        val known = existing.mapTo(HashSet()) { it.source.trim().lowercase() }
        val remainingCapacity = (MAX_AUTO_TERMS_PER_BOOK - existing.size).coerceAtLeast(0)
        val fresh = candidates
            .filter { it.lowercase() !in known }
            .take(remainingCapacity)
            .map { term ->
                val needsEnglishTarget = term in quotedTerms
                val autoActivate =
                    AppSettings.autoEnableGlossaryTerms && englishSource && !needsEnglishTarget
                GlossaryTerm(
                    source = term,
                    target = if (needsEnglishTarget) "" else term,
                    note = when {
                        needsEnglishTarget -> "auto candidate; set English equivalent"
                        autoActivate -> "auto active"
                        else -> "auto candidate; review before enabling"
                    },
                    enabled = autoActivate,
                )
            }
        existing + fresh
    }
}

/** True when [index] starts a sentence, a heading, or a dialogue line. */
private fun startsSentence(text: String, index: Int): Boolean {
    var i = index - 1
    while (i >= 0 && (text[i] == ' ' || text[i] == '\t')) i--
    if (i < 0) return true
    return text[i] in ".!?…\n\r\"'“”‘’—–:(["
}

/**
 * A match whose own first word is a connector ("But Jeon Myeong") names a term
 * that sits mid-sentence, even though the match itself starts the sentence.
 */
private fun hasMidSentenceEvidence(text: String, match: MatchResult): Boolean {
    val firstWord = match.value.trimStart().takeWhile { it != ' ' && it != '\t' }
    return isLeadingNoiseWord(firstWord) || !startsSentence(text, match.range.first)
}

private fun cleanCandidate(raw: String): String? {
    val words = raw.trim().split(Regex("[ \\t]+")).dropWhile(::isLeadingNoiseWord)
    if (words.size < 2 || isTitle(words.first()) || words.drop(1).any(::isLeadingNoiseWord)) return null
    val term = words.joinToString(" ")
    return term.takeIf { it.length in 7..100 }
}

private fun hasSentenceNoise(raw: String): Boolean {
    val words = raw.trim().split(Regex("[ \\t]+"))
    return words.firstOrNull()?.let(::isLeadingNoiseWord) == true || words.drop(1).any(::isLeadingNoiseWord)
}

private fun isLeadingNoiseWord(word: String): Boolean =
    leadingNoiseWords.any { it.equals(word, ignoreCase = true) }

private fun isTitle(word: String): Boolean = titles.any { it.equals(word, ignoreCase = true) }

/** Cleans stale harvested candidates when the user opens the glossary editor. */
fun normalizeHarvestedGlossary(bookUrl: String, sourceLanguage: String?) {
    if (glossaryStorageKey(bookUrl) !in AppSettings.novelGlossaries) return
    updateBookGlossary(bookUrl, sourceLanguage) { existing ->
        val known = existing
            .filterNot(::isHarvestedCandidate)
            .mapTo(HashSet()) { it.source.trim().lowercase() }
        // User-edited targets are authoritative; they are never deduplicated away.
        existing
            .filter { isHarvestedCandidate(it) && it.target != it.source }
            .mapTo(known) { it.source.trim().lowercase() }
        // An auto-active term owns its cleaned spelling, so an earlier stale
        // disabled twin cannot shadow it or win the dedupe.
        val autoActive = existing
            .filter { isHarvestedCandidate(it) && it.enabled && it.target == it.source }
            .mapNotNullTo(HashSet()) { normalizedHarvestedSource(it)?.lowercase() }
        existing.mapNotNull { term ->
            if (!isHarvestedCandidate(term) || term.source.any { it.code >= 128 }) {
                return@mapNotNull term
            }
            if (term.target != term.source) {
                return@mapNotNull term
            }
            val source = normalizedHarvestedSource(term) ?: return@mapNotNull null
            val lower = source.lowercase()
            if (!term.enabled && lower in autoActive) return@mapNotNull null
            if (!known.add(lower)) return@mapNotNull null
            if (source == term.source) term else term.copy(source = source, target = source)
        }
    }
}

/** The cleaned spelling of a harvested candidate, or null when it is pure noise. */
private fun normalizedHarvestedSource(term: GlossaryTerm): String? =
    if (hasSentenceNoise(term.source)) cleanCandidate(term.source) else term.source.trim()

private fun isHarvestedCandidate(term: GlossaryTerm): Boolean =
    term.note.startsWith("auto candidate") || term.note.startsWith("legacy auto candidate") ||
        term.note == "auto active" || term.note == "auto kept in English"
