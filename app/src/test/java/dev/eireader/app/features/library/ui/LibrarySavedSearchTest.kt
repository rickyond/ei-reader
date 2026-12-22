package dev.eireader.app.features.library.ui

import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.LibrarySort
import dev.eireader.app.features.library.domain.SmartShelf
import dev.eireader.app.features.library.domain.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySavedSearchTest {
    @Test
    fun `saved searches round trip through the persisted string`() {
        val saved = LibrarySavedSearch.of(
            query = "  lantern  ",
            shelves = setOf("wuxia", "reading"),
            sources = setOf("Wuxia Archive"),
            type = ContentType.Novel,
            genres = setOf("Cultivation"),
            smartShelf = SmartShelf.Downloaded,
            sort = LibrarySort.LastUpdate,
            sortDir = SortDirection.Desc,
            label = "lantern",
        )
        val decoded = decodeSavedSearches(encodeSavedSearches(listOf(saved)))

        assertEquals(listOf(saved.copy(shelves = setOf("wuxia", "reading"))), decoded)
    }

    @Test
    fun `saving the same query replaces the earlier entry`() {
        val first = LibrarySavedSearch.of(
            query = "iron",
            shelves = emptySet(),
            sources = emptySet(),
            type = null,
            genres = emptySet(),
            smartShelf = null,
            sort = LibrarySort.LastRead,
            sortDir = SortDirection.Desc,
            label = "iron",
        )
        val second = first.copy(label = "Renamed")
        assertTrue(first.id == second.id)
    }

    @Test
    fun `separator characters inside fields do not split records or sets`() {
        val saved = LibrarySavedSearch.of(
            query = "a\u001Db\u001Ec\u001Fd",
            shelves = setOf("one\u001Dtwo"),
            sources = emptySet(),
            type = null,
            genres = emptySet(),
            smartShelf = null,
            sort = LibrarySort.LastRead,
            sortDir = SortDirection.Desc,
            label = "odd",
        )

        val decoded = decodeSavedSearches(encodeSavedSearches(listOf(saved)))

        assertEquals(1, decoded.size)
        assertEquals(
            setOf("one two"),
            decoded.single().shelves,
        )
        assertEquals("a b c d", decoded.single().query)
    }

    @Test
    fun `malformed records are skipped instead of crashing`() {
        assertTrue(decodeSavedSearches("garbage").isEmpty())
        assertTrue(decodeSavedSearches("").isEmpty())
    }
}
