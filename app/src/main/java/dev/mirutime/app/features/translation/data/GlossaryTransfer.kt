package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.BackupJson
import dev.mirutime.app.features.settings.data.GlossaryTerm
import kotlinx.serialization.Serializable

/** Portable glossary file: one book's terms, no device-specific ids. */
@Serializable
data class GlossaryFile(
    val version: Int = GlossaryFormatVersion,
    val terms: List<GlossaryTerm> = emptyList(),
)

data class GlossaryImportResult(
    val added: List<GlossaryTerm>,
    val duplicates: Int,
    val invalid: Int,
)

const val GlossaryFormatVersion = 1

/** A glossary file is a settings document; anything bigger is not ours. */
const val MaxGlossaryFileChars = 1_000_000
const val MaxImportedGlossaryTerms = 1_000
private const val MaxImportedTermChars = 200

fun exportGlossary(terms: List<GlossaryTerm>): String =
    BackupJson.encodeToString(GlossaryFile.serializer(), GlossaryFile(terms = terms))

/**
 * Reads a glossary file and returns the terms this book can add. Import is
 * additive: an existing source (case-insensitive) wins, blank or oversized
 * fields are skipped, so importing the same file twice adds nothing.
 */
fun importGlossary(
    text: String,
    existingSources: Set<String>,
): Result<GlossaryImportResult> = runCatching {
    require(text.length <= MaxGlossaryFileChars) { "Glossary file is too large" }
    val file = BackupJson.decodeFromString(GlossaryFile.serializer(), text)
    require(file.version <= GlossaryFormatVersion) { "Unsupported glossary version" }

    val seen = existingSources.toMutableSet()
    val added = ArrayList<GlossaryTerm>()
    var duplicates = 0
    var invalid = (file.terms.size - MaxImportedGlossaryTerms).coerceAtLeast(0)
    file.terms.take(MaxImportedGlossaryTerms).forEach { term ->
        val source = term.source.trim()
        when {
            source.isEmpty() || source.length > MaxImportedTermChars -> invalid++
            term.target.length > MaxImportedTermChars -> invalid++
            // A term with no replacement is a list entry, not a glossary rule.
            term.target.isBlank() -> invalid++
            !seen.add(source.lowercase()) -> duplicates++
            else -> added += term.copy(source = source)
        }
    }
    GlossaryImportResult(added = added, duplicates = duplicates, invalid = invalid)
}
