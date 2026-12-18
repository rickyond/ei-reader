package dev.eireader.app.features.translation.data

/** One pair the prompt demanded: source spelling → required target spelling. */
internal data class GlossaryPair(val source: String, val target: String)

private val QUOTED_PAIR = Regex("\"([^\"]+)\"\\s*→\\s*\"([^\"]+)\"")

/**
 * Pairs from the glossary section of the rendered prompt.
 *
 * Reading the prompt instead of the settings keeps the check honest: it judges
 * exactly the terms the model was told to honour, so a per-book switch or a
 * disabled term cannot produce a phantom warning.
 */
internal fun glossaryPairsFromPrompt(prompt: String): List<GlossaryPair> {
    val section = prompt.substringAfter(ChapterTranslationPlanner.GLOSSARY_MARKER, "")
    if (section.isEmpty()) return emptyList()
    return QUOTED_PAIR.findAll(section)
        .mapNotNull { match ->
            val (source, target) = match.destructured
            GlossaryPair(source.trim(), target.trim())
                .takeIf { it.source.isNotEmpty() && it.target.isNotEmpty() }
        }
        .toList()
}

/**
 * Terms the finished text ignored: the source term occurs in the chapter's
 * source blocks while its required target never appears in the translation.
 *
 * Terms absent from this chapter are not judged, because the prompt carries the
 * whole book glossary. Prompt instructions alone cannot be verified by the
 * provider, so this is the only place the contract can be measured.
 */
internal fun glossaryDrift(
    sources: List<String>,
    translations: Collection<String>,
    pairs: List<GlossaryPair>,
): List<String> {
    if (pairs.isEmpty() || sources.isEmpty() || translations.isEmpty()) return emptyList()
    val sourceText = sources.joinToString(" ")
    val targetText = translations.joinToString(" ")
    return pairs
        .filter { occurs(sourceText, it.source) && !occurs(targetText, it.target) }
        .map { it.source }
        .distinct()
}

/** Case-insensitive whole-word match: "mage" must not match "imagen" or "damage". */
private fun occurs(text: String, term: String): Boolean =
    Regex(
        "(?<![\\p{L}\\p{N}])" + Regex.escape(term) + "(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(text)
