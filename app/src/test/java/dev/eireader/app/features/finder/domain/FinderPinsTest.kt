package dev.eireader.app.features.finder.domain

import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.settings.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderPinsTest {

    @Test
    fun `pinned local sources sort above other pinned and unpinned sources`() {
        val sources = listOf(
            source("plugin-pinned", pinned = true),
            source("local-manga", local = true, pinned = true),
            source("plugin-free", pinned = false),
            source("local-books", local = true, pinned = false),
        )

        val sorted = sources.applyBrowse(BrowseFilters())

        assertEquals(
            listOf("local-manga", "plugin-pinned", "local-books", "plugin-free"),
            sorted.map { it.id },
        )
    }

    @Test
    fun `most used sort ranks by open count`() {
        val sources = listOf(
            source("plugin-a", pinned = false),
            source("plugin-b", pinned = false),
            source("plugin-c", pinned = false),
        )

        val sorted = sources.applyBrowse(
            BrowseFilters(sort = SourceSort.MostUsed, descending = true),
            openCounts = mapOf("plugin-a" to 1, "plugin-b" to 5, "plugin-c" to 2),
        )

        assertEquals(listOf("plugin-b", "plugin-c", "plugin-a"), sorted.map { it.id })
    }

    @Test
    fun `pinned order reorders pinned rows`() {
        val sources = listOf(
            source("plugin-a", pinned = true),
            source("plugin-b", pinned = true),
            source("plugin-c", pinned = true),
        )

        val sorted = sources.applyBrowse(
            BrowseFilters(),
            pinnedOrder = listOf("plugin-c", "plugin-a", "plugin-b"),
        )

        assertEquals(listOf("plugin-c", "plugin-a", "plugin-b"), sorted.map { it.id })
    }

    @Test
    fun `moving a pin steps over the local rows instead of dying on them`() {
        val previous = AppSettings.persistedSnapshot()
        try {
            AppSettings.pinnedSources = listOf("local-books", "local-manga", "plugin-a", "plugin-b")

            // Nothing above plugin-a but local rows, which sort first anyway.
            AppSettings.movePinnedSource("plugin-a", true)
            assertEquals(
                listOf("local-books", "local-manga", "plugin-a", "plugin-b"),
                AppSettings.pinnedSources,
            )

            AppSettings.movePinnedSource("plugin-b", true)
            assertEquals(
                listOf("local-books", "local-manga", "plugin-b", "plugin-a"),
                AppSettings.pinnedSources,
            )
        } finally {
            AppSettings.applyPersisted(previous)
        }
    }

    @Test
    fun `withPin flips one row and reverting restores it`() {
        val sources = listOf(
            source("local-books", local = true, pinned = true),
            source("plugin", pinned = false),
        )

        val optimistic = sources.withPin("plugin", pinned = true)
        assertTrue(optimistic.first { it.id == "plugin" }.pinned)
        assertTrue(optimistic.first { it.id == "local-books" }.pinned)

        val reverted = optimistic.withPin("plugin", pinned = false)
        assertFalse(reverted.first { it.id == "plugin" }.pinned)
    }

    private fun source(
        id: String,
        local: Boolean = false,
        pinned: Boolean,
    ) = CatalogSource(
        id = id,
        name = id,
        language = "",
        type = ContentType.Novel,
        version = "",
        pinned = pinned,
        local = local,
    )
}
