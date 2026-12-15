package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.GlossaryTerm
import dev.mirutime.data.library.bookKeyUrl

/** RPG classes with a stable Indonesian-reader convention of keeping the English term. */
val DEFAULT_GLOSSARY_TERMS: List<GlossaryTerm> = listOf(
    "mage", "wizard", "sorcerer", "warlock", "necromancer", "assassin", "rogue",
    "knight", "paladin", "ranger", "bard", "druid",
).map { GlossaryTerm(source = it, target = it, note = "Kept in English in RPG context") }

fun defaultGlossaryForSource(sourceLanguage: String?): List<GlossaryTerm> =
    if (sourceLanguage?.substringBefore('-')?.equals("en", ignoreCase = true) == true) {
        DEFAULT_GLOSSARY_TERMS
    } else {
        emptyList()
    }

/** Resolve an existing normalized key without creating a second editable copy. */
fun glossaryStorageKey(bookUrl: String): String {
    if (bookUrl in AppSettings.novelGlossaries) return bookUrl
    val canonicalUrl = bookKeyUrl(bookUrl)
    if (canonicalUrl in AppSettings.novelGlossaries) return canonicalUrl
    return bookUrl
}

/** Read defaults without writing user settings from translation identity/read paths. */
fun effectiveBookGlossary(bookUrl: String, sourceLanguage: String?): List<GlossaryTerm> {
    val key = glossaryStorageKey(bookUrl)
    return AppSettings.novelGlossaries[key] ?: defaultGlossaryForSource(sourceLanguage)
}

/** Seed only when this English-source book has no glossary; user edits are never replaced. */
fun ensureDefaultGlossary(bookUrl: String, sourceLanguage: String?) {
    val defaults = defaultGlossaryForSource(sourceLanguage)
    if (defaults.isEmpty()) return
    synchronized(AppSettings) {
        val key = glossaryStorageKey(bookUrl)
        if (key in AppSettings.novelGlossaries) return
        AppSettings.novelGlossaries[key] = defaults
    }
}

/** Serialize glossary mutations with term harvesting to avoid lost read-modify-write updates. */
fun updateBookGlossary(
    bookUrl: String,
    sourceLanguage: String?,
    transform: (List<GlossaryTerm>) -> List<GlossaryTerm>,
): List<GlossaryTerm> = synchronized(AppSettings) {
    val key = glossaryStorageKey(bookUrl)
    val current = AppSettings.novelGlossaries[key] ?: defaultGlossaryForSource(sourceLanguage)
    transform(current).also { AppSettings.novelGlossaries[key] = it }
}
