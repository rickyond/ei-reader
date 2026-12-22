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
            val id = listOf(
                trimmed,
                shelves.sorted().joinToString(","),
                sources.sorted().joinToString(","),
                type?.name.orEmpty(),
                genres.sorted().joinToString(","),
                smartShelf?.name.orEmpty(),
                sort.name,
                sortDir.name,
            ).joinToString("|").hashCode().toString()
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

internal fun encodeSavedSearches(searches: List<LibrarySavedSearch>): String =
    searches.joinToString(RecordSep.toString()) { s ->
        listOf(
            s.id,
            s.label,
            s.query,
            s.shelves.joinToString(SetSep.toString()),
            s.sources.joinToString(SetSep.toString()),
            s.type?.name.orEmpty(),
            s.genres.joinToString(SetSep.toString()),
            s.smartShelf?.name.orEmpty(),
            s.sort.name,
            s.sortDir.name,
        ).joinToString(FieldSep.toString()) { it.replace(RecordSep, ' ').replace(FieldSep, ' ') }
    }

internal fun decodeSavedSearches(raw: String): List<LibrarySavedSearch> {
    if (raw.isEmpty()) return emptyList()
    return raw.split(RecordSep).mapNotNull { record ->
        val f = record.split(FieldSep)
        if (f.size < 10 || f[0].isBlank()) return@mapNotNull null
        fun setAt(i: Int): Set<String> =
            if (f[i].isEmpty()) emptySet() else f[i].split(SetSep).filter { it.isNotBlank() }.toSet()
        LibrarySavedSearch(
            id = f[0],
            label = f[1].ifBlank { "All books" },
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
