package dev.eireader.app.features.translation.data

import dev.eireader.translator.TranslationUnit

/**
 * Post-translation sanity check. The provider layer already retries a chunk
 * whose line count does not match, but a chunk can come back intact and still
 * be untranslated: a model echoes the source, or stops after a few good blocks.
 * Those blocks must not be saved as "translated", or the reader shows source
 * text captioned as a translation.
 *
 * The signal is the writing system, not a language guess: if the chapter's
 * source is mostly Han and a block's translation is still mostly Han, that block
 * did not get translated. Proper nouns kept in the original script stay a
 * minority and are not flagged.
 */
internal enum class WritingSystem(private val matches: (Char) -> Boolean) {
    Latin({ it in 'A'..'Z' || it in 'a'..'z' || it.code in 0x00C0..0x024F }),
    Cyrillic({ it.code in 0x0400..0x04FF }),
    Hangul({ it.code in 0xAC00..0xD7A3 || it.code in 0x1100..0x11FF || it.code in 0x3130..0x318F }),
    Han({ it.code in 0x4E00..0x9FFF || it.code in 0x3400..0x4DBF || it.code in 0xF900..0xFAFF }),

    // Han + kana together: a Japanese source mixes both, so a leaked block is
    // caught whether it is kanji- or kana-heavy. Han is listed before Japanese
    // so a Chinese chapter (no kana) still resolves to Han on a count tie.
    Japanese({ it.code in 0x4E00..0x9FFF || it.code in 0x3040..0x30FF }),
    Thai({ it.code in 0x0E00..0x0E7F }),
    Arabic({ it.code in 0x0600..0x06FF || it.code in 0x0750..0x077F }),
    Devanagari({ it.code in 0x0900..0x097F });

    fun count(text: String): Int = text.count(matches)
}

enum class QualityIssue { Empty, Untranslated }

data class QualityReport(
    val total: Int,
    val issues: Map<Int, QualityIssue>,
) {
    val flagged: Int get() = issues.size
    val passed: Int get() = total - flagged
    val untranslated: Int get() = issues.count { it.value == QualityIssue.Untranslated }

    /**
     * Most blocks are still in the source script: the run is not a translation.
     * A minority of leaked blocks is kept (better than nothing) and only logged.
     */
    val mostlyUntranslated: Boolean get() = untranslated > 0 && untranslated * 2 > total
}

/**
 * Assesses a completed chapter. [translations] is keyed by block index, the same
 * key the engine returns and the reader caches.
 */
internal fun assessTranslationQuality(
    units: List<TranslationUnit>,
    translations: Map<Int, String>,
): QualityReport {
    val sourceSystem = sourceSystem(units)
    val issues = LinkedHashMap<Int, QualityIssue>()
    var total = 0
    for (unit in units) {
        if (unit.text.isBlank()) continue
        val index = unit.id.toIntOrNull() ?: continue
        total++
        val translated = translations[index]
        when {
            translated.isNullOrBlank() -> issues[index] = QualityIssue.Empty
            sourceSystem != null -> {
                val letters = translated.count { it.isLetter() }
                if (letters > 0 && sourceSystem.count(translated) * 2 > letters) {
                    issues[index] = QualityIssue.Untranslated
                }
            }
        }
    }
    return QualityReport(total, issues)
}

/** Dominant non-Latin script of the whole chapter, or null for a Latin source. */
private fun sourceSystem(units: List<TranslationUnit>): WritingSystem? {
    val counts = WritingSystem.entries.associateWith { system ->
        units.sumOf { system.count(it.text) }
    }
    val best = counts.maxBy { it.value }
    return if (best.value == 0 || best.key == WritingSystem.Latin) null else best.key
}
