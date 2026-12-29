package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.PersistedSettings
import dev.eireader.data.library.bookKeyUrl

/** RPG classes with a stable Indonesian-reader convention of keeping the English term. */
private const val DEFAULT_NOTE = "Kept in English in RPG context"

val DEFAULT_GLOSSARY_TERMS: List<GlossaryTerm> = listOf(
    "mage", "wizard", "sorcerer", "warlock", "necromancer", "assassin", "rogue",
    "knight", "paladin", "ranger", "bard", "druid", "cleric", "shaman", "berserker",
    "summoner", "tamer", "spellblade", "swordmaster",
    // LitRPG / VRMMORPG labels a translator would otherwise localize.
    "LitRPG", "VRMMORPG", "MMORPG", "NPC", "PvP", "PvE", "HP", "MP", "XP",
    "level up", "status window", "skill tree", "cooldown", "respawn",
).map { GlossaryTerm(source = it, target = it, note = DEFAULT_NOTE) }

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

/** Read defaults/top-ups without writing user settings from translation identity/read paths. */
fun effectiveBookGlossary(bookUrl: String, sourceLanguage: String?): List<GlossaryTerm> {
    // Master switch off: no term reaches the prompt, the panel count reads 0.
    if (!AppSettings.glossaryEnabled) return emptyList()
    // Per-book switch off: the same, but only for this book.
    if (!isBookGlossaryEnabled(bookUrl)) return emptyList()
    val key = glossaryStorageKey(bookUrl)
    val stored = AppSettings.novelGlossaries[key] ?: return defaultGlossaryForSource(sourceLanguage)
    // A book harvested while master was off has only auto terms stored; show
    // the missing defaults an untouched English book would get, without
    // materializing them from this read path.
    return stored + missingDefaults(key, stored, defaultGlossaryForSource(sourceLanguage))
}

/** Defaults an untouched stored list is still missing; curated/cleared lists get none. */
private fun missingDefaults(
    key: String,
    current: List<GlossaryTerm>,
    defaults: List<GlossaryTerm>,
): List<GlossaryTerm> {
    if (defaults.isEmpty() || current.isEmpty()) return emptyList()
    if (AppSettings.glossaryEditAt[key] != null) return emptyList()
    if (current.any { it.note != DEFAULT_NOTE && !it.note.startsWith("auto ") }) return emptyList()
    val known = current.mapTo(HashSet()) { it.source.trim().lowercase() }
    return defaults.filter { it.source.trim().lowercase() !in known }
}

/**
 * Timestamp before which translated chapters predate the effective glossary.
 * Master activation only counts while the book has effective terms, so an off
 * switch or empty glossary flags no chapter stale.
 */
fun glossaryStaleBaseline(bookUrl: String, sourceLanguage: String?): Long {
    val editedAt = AppSettings.glossaryEditAt[glossaryStorageKey(bookUrl)] ?: 0L
    if (effectiveBookGlossary(bookUrl, sourceLanguage).none { it.enabled }) return editedAt
    return maxOf(editedAt, AppSettings.glossaryEnabledAt)
}

/** Master switch; an off→on transition moves the stale baseline. */
fun setMasterGlossaryEnabled(enabled: Boolean) {
    synchronized(AppSettings) {
        if (enabled && !AppSettings.glossaryEnabled) {
            AppSettings.glossaryEnabledAt = System.currentTimeMillis()
        }
        AppSettings.glossaryEnabled = enabled
    }
}

/**
 * Restored backups bypass the master switch UI, so an enabled glossary with
 * no recorded activation must start its stale baseline at restore time.
 */
fun PersistedSettings.withGlossaryActivationStamp(
    now: Long = System.currentTimeMillis(),
): PersistedSettings =
    if (glossaryEnabled && glossaryEnabledAt == 0L) copy(glossaryEnabledAt = now) else this

/** The per-book switch; the master switch is checked separately by callers. */
fun isBookGlossaryEnabled(bookUrl: String): Boolean {
    val off = AppSettings.glossaryOffBooks
    return bookUrl !in off && glossaryStorageKey(bookUrl) !in off
}

/** Turning it back on restores the stored terms; nothing is deleted either way. */
fun setBookGlossaryEnabled(bookUrl: String, enabled: Boolean) {
    synchronized(AppSettings) {
        val key = glossaryStorageKey(bookUrl)
        val wasOff = key in AppSettings.glossaryOffBooks
        if (enabled) {
            AppSettings.glossaryOffBooks.removeAll { it == key || it == bookUrl }
        } else if (key !in AppSettings.glossaryOffBooks) {
            AppSettings.glossaryOffBooks.add(key)
        }
        // The switch changes the effective terms, so the same edit clock the
        // glossary editor uses must move: chapters translated while it was off
        // did not receive these terms.
        if (wasOff != !enabled) AppSettings.glossaryEditAt[key] = System.currentTimeMillis()
    }
}

/** Seed only when this English-source book has no glossary; user edits are never replaced. */
fun ensureDefaultGlossary(bookUrl: String, sourceLanguage: String?) {
    if (!AppSettings.glossaryEnabled) return
    if (!isBookGlossaryEnabled(bookUrl)) return
    val defaults = defaultGlossaryForSource(sourceLanguage)
    if (defaults.isEmpty()) return
    synchronized(AppSettings) {
        val key = glossaryStorageKey(bookUrl)
        val current = AppSettings.novelGlossaries[key]
        if (current == null) {
            AppSettings.novelGlossaries[key] = defaults
            return
        }
        // An untouched default set (plus its harvested terms) gains the terms
        // added by a later app version; a glossary the user curated, cleared or
        // edited (including deleting a default) is left alone.
        val missing = missingDefaults(key, current, defaults)
        if (missing.isNotEmpty()) AppSettings.novelGlossaries[key] = current + missing
    }
}

/** Serialize glossary mutations with term harvesting to avoid lost read-modify-write updates. */
fun updateBookGlossary(
    bookUrl: String,
    sourceLanguage: String?,
    touchEditClock: Boolean = true,
    transform: (List<GlossaryTerm>) -> List<GlossaryTerm>,
): List<GlossaryTerm> = synchronized(AppSettings) {
    val key = glossaryStorageKey(bookUrl)
    val baseline = if (AppSettings.glossaryEnabled && isBookGlossaryEnabled(bookUrl)) {
        defaultGlossaryForSource(sourceLanguage)
    } else {
        emptyList()
    }
    val current = AppSettings.novelGlossaries[key] ?: baseline
    val updated = transform(current)
    if (updated != current) {
        AppSettings.novelGlossaries[key] = updated
        // Only a change in the effective (enabled) terms moves the clock:
        // saving the editor without touching a term, or cleaning up disabled
        // harvested candidates, must not mark the whole book stale. Harvest
        // passes touchEditClock = false so collected terms stay stale-neutral.
        if (touchEditClock && updated.filter { it.enabled } != current.filter { it.enabled }) {
            AppSettings.glossaryEditAt[key] = System.currentTimeMillis()
        }
    }
    updated
}
