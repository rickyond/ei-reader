package dev.eireader.app.features.finder.domain

import dev.eireader.app.features.library.domain.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceQueryTest {
    private val sources = listOf(
        CatalogSource(
            id = "chikari",
            name = "Chikari Novel",
            language = "EN",
            type = ContentType.Novel,
            version = "1.0",
            pinned = true,
        ),
        CatalogSource(
            id = "local-books",
            name = "Local books",
            language = "",
            type = ContentType.Novel,
            version = "",
            pinned = false,
            local = true,
        ),
        CatalogSource(
            id = "mangadex",
            name = "MangaDex",
            language = "ID",
            type = ContentType.Manga,
            version = "2.0",
            pinned = false,
        ),
    )

    @Test
    fun `blank query keeps every source`() {
        assertEquals(sources, sources.applySourceQuery(""))
        assertEquals(sources, sources.applySourceQuery("   "))
    }

    @Test
    fun `query matches name id language or type`() {
        assertEquals(listOf("chikari"), sources.applySourceQuery("  chik  ").map { it.id })
        assertEquals(listOf("local-books"), sources.applySourceQuery("LOCAL").map { it.id })
        assertEquals(listOf("mangadex"), sources.applySourceQuery("id").map { it.id })
        assertEquals(listOf("mangadex"), sources.applySourceQuery("manga").map { it.id })
    }

    @Test
    fun `no match returns empty list`() {
        assertTrue(sources.applySourceQuery("nothing-here").isEmpty())
    }

    @Test
    fun `active filters cover type language and sort`() {
        assertFalse(BrowseFilters().hasActiveFilters)
        assertTrue(BrowseFilters(types = setOf(ContentType.Manga)).hasActiveFilters)
        assertTrue(BrowseFilters(languages = setOf("EN")).hasActiveFilters)
        assertTrue(BrowseFilters(sort = SourceSort.Library).hasActiveFilters)
        assertTrue(BrowseFilters(descending = true).hasActiveFilters)
    }
}
