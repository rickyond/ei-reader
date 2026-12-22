package dev.eireader.app.features.library.ui

import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.SmartShelf
import dev.eireader.app.features.library.domain.SortDirection

// Saved library searches: query + every filter/sort the screen holds, encoded
// as \u001e records of \u001f fields (\u001d joins set members) so view-state prefs
// stay a single string and never depend on the settings backup snapshot.
internal data class LibrarySavedSearch(
    val id: String,
    val label: String,
    val query: String = "",
    val shelves: Set<String> = emptySet(),
    val sources: Set<String> = emptySet(),
    val type: ContentType? = null,
    val genres: Set<String> = emptySet(),
    val smartShelf: SmartShelf? = null,
    val sort: LibrarySort = LibrarySort.LastRead,
    val sortDir: SortDirection = SortDirection.Desc,
) {
    companion object {
        fun of(
            query: String,
            shelves: Set<String>,
            sources: Set<String>,
            type: ContentType?,
            genres: Set<String>,
            smartShelf: SmartShelf?,
            sort: LibrarySort,
            sortDir: SortDirection,
            label: String,
        ): LibrarySavedSearch {
            val trimmed = query.trim()
            // Same canonical form as the persisted record, so two searches
            // collapse only when every field (separators included) matches.
            val id = searchFields(
                query = trimmed,
                shelves = shelves,
                sources = sources,
                type = type,
                genres = genres,
                smartShelf = smartShelf,
                sort = sort,
                sortDir = sortDir,
            ).canonical().hashCode().toString()
            return LibrarySavedSearch(
                id = id,
                label = label.trim().ifEmpty { trimmed }.ifEmpty { "All books" },
                query = trimmed,
                shelves = shelves,
                sources = sources,
                type = type,
                genres = genres,
                smartShelf = smartShelf,
                sort = sort,
                sortDir = sortDir,
            )
        }
    }
}

private const val RecordSep = '\u001E'
private const val FieldSep = '\u001F'
private const val SetSep = '\u001D'

// Stored values must not contain a separator, or a query like "a\u001Db" would
// decode as two set members.
private fun escapeField(value: String): String =
    value.replace(RecordSep, ' ').replace(FieldSep, ' ').replace(SetSep, ' ')

// Set members are escaped one by one, then joined with the set separator.
private fun setField(values: Set<String>): String =
    values.sorted().joinToString(SetSep.toString()) { escapeField(it) }

private fun searchFields(
    query: String,
    shelves: Set<String>,
    sources: Set<String>,
    type: ContentType?,
    genres: Set<String>,
    smartShelf: SmartShelf?,
    sort: LibrarySort,
    sortDir: SortDirection,
): List<String> = listOf(
    escapeField(query),
    setField(shelves),
    setField(sources),
    type?.name.orEmpty(),
    setField(genres),
    smartShelf?.name.orEmpty(),
    sort.name,
    sortDir.name,
)

private fun List<String>.canonical(): String = joinToString(FieldSep.toString())

private fun LibrarySavedSearch.fields(): List<String> = listOf(id, label) + searchFields(
    query = query,
    shelves = shelves,
    sources = sources,
    type = type,
    genres = genres,
    smartShelf = smartShelf,
    sort = sort,
    sortDir = sortDir,
)

internal fun encodeSavedSearches(searches: List<LibrarySavedSearch>): String =
    searches.joinToString(RecordSep.toString()) { it.fields().canonical() }

internal fun decodeSavedSearches(raw: String): List<LibrarySavedSearch> {
    if (raw.isEmpty()) return emptyList()
    return raw.split(RecordSep).mapNotNull { record ->
        val f = record.split(FieldSep)
        if (f.size < 10 || f[0].isBlank()) return@mapNotNull null
        fun setAt(i: Int): Set<String> =
            if (f[i].isEmpty()) emptySet() else f[i].split(SetSep).filter { it.isNotBlank() }.toSet()
        LibrarySavedSearch(
            id = f[0],
            // No context here for a localized fallback; the query is the best
            // label for a record that came back without one.
            label = f[1].ifBlank { f[2] },
            query = f[2],
            shelves = setAt(3),
            sources = setAt(4),
            type = f[5].takeIf { it.isNotBlank() }?.let { name -> ContentType.entries.firstOrNull { it.name == name } },
            genres = setAt(6),
            smartShelf = f[7].takeIf { it.isNotBlank() }?.let { name -> SmartShelf.entries.firstOrNull { it.name == name } },
            sort = LibrarySort.entries.firstOrNull { it.name == f[8] } ?: LibrarySort.LastRead,
            sortDir = SortDirection.entries.firstOrNull { it.name == f[9] } ?: SortDirection.Desc,
        )
    }
}
