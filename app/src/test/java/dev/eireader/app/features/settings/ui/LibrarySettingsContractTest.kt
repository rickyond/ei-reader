package dev.eireader.app.features.settings.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Library settings: list mode hides grid-only rows, continue card toggle, search keywords. */
class LibrarySettingsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `list layout hides grid-only rows and shows the list note`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        val gridCard = page.substringAfter("item(key = \"grid\")")
            .substringBefore("item(key = \"continue\")")
        assertTrue(gridCard.contains("if (s.listLayout == \"grid\")"))
        assertTrue(gridCard.contains("R.string.st_library_columns"))
        assertTrue(gridCard.contains("cardStyleLabel(s.cardStyle)"))
        assertTrue(gridCard.contains("SettingsHint(stringResource(R.string.lib_list_note))"))
    }

    @Test
    fun `continue reading card is editable from settings and reset`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        val settings = source("src/main/java/dev/eireader/app/features/settings/data/AppSettings.kt")
        assertTrue(page.contains("item(key = \"continue\")"))
        assertTrue(page.contains("R.string.lib_section_continue"))
        assertTrue(page.contains("R.string.lib_continue_card_show"))
        assertTrue(page.contains("checked = s.libraryShowContinue"))
        assertTrue(page.contains("onChange = { s.libraryShowContinue = it }"))
        val reset = settings.substringAfter("fun resetLibraryDefaults()")
            .substringBefore("fun resetUpdatesDefaults()")
        assertTrue(reset.contains("libraryShowContinue = false"))
    }

    @Test
    fun `home summary and search reflect library layout, cards, order and continue card`() {
        val home = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        val summary = home.substringAfter("val librarySummary =")
            .substringBefore("val updatesSummary =")
        assertTrue(summary.contains("if (settings.listLayout == \"grid\")"))
        assertTrue(summary.contains("cardStyleLabel(settings.cardStyle)"))
        assertTrue(summary.contains("stringResource(R.string.st_layout_list)"))
        val search = home.substringAfter("val showLibrary = hit(")
            .substringBefore("val showMigration = hit(")
        assertTrue(search.contains("R.string.st_library_layout"))
        assertTrue(search.contains("R.string.st_layout_grid"))
        assertTrue(search.contains("R.string.st_layout_list"))
        assertTrue(search.contains("R.string.st_order_newest"))
        assertTrue(search.contains("R.string.st_order_oldest"))
        assertTrue(search.contains("R.string.lib_section_continue"))
        assertTrue(search.contains("R.string.lib_continue_card_show"))
    }

    @Test
    fun `sort, preview and reset copy live on the library page`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        assertTrue(page.contains("item(key = \"sort\")"))
        assertTrue(page.contains("librarySortLabelRes(s.librarySort)"))
        assertTrue(page.contains("R.string.st_library_sort_direction"))
        assertTrue(page.contains("R.string.st_sort_ascending"))
        assertTrue(page.contains("R.string.st_sort_descending"))
        assertTrue(page.contains("s.librarySortDir = it.defaultDirection()"))
        assertTrue(page.contains("LibraryLayoutPreview("))
        assertTrue(page.contains("R.string.st_reset_library_title"))
        assertTrue(page.contains("R.string.st_reset_library_desc"))
        val search = page.substringAfter("if (sortSheet)")
            .substringBefore("if (directionSheet)")
        assertTrue(search.contains("LibrarySort.entries"))
    }

    @Test
    fun `library sort defaults are shared with the library shelf`() {
        val library = source("src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt")
        val persistence = source("src/main/java/dev/eireader/app/features/settings/data/SettingsPersistence.kt")
        val home = source("src/main/java/dev/eireader/app/features/settings/ui/SettingsScreen.kt")
        assertTrue(library.contains("val sort = AppSettings.librarySort"))
        assertTrue(library.contains("val sortDir = AppSettings.librarySortDir"))
        assertTrue(library.contains("AppSettings.librarySort = newSort"))
        assertFalse(library.contains("rememberPersistedEnum(\"library.sort\""))
        assertTrue(persistence.contains("KEY_LIBRARY_SORT = \"LIBRARY_DEFAULT_SORT\""))
        assertTrue(persistence.contains("KEY_LIBRARY_SORT_DIR = \"LIBRARY_DEFAULT_SORT_DIR\""))
        assertTrue(home.contains("librarySortLabelRes(settings.librarySort)"))
        val homeSearch = home.substringAfter("val showLibrary = hit(")
            .substringBefore("val showMigration = hit(")
        assertTrue(homeSearch.contains("R.string.lib_sort_title"))
        assertTrue(homeSearch.contains("R.string.st_sort_ascending"))
        assertTrue(homeSearch.contains("R.string.st_sort_descending"))
    }

    @Test
    fun `library presets fill layout columns and card style together`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        assertTrue(page.contains("R.string.st_library_preset"))
        assertTrue(page.contains("libraryPresetLabelRes(s.listLayout, s.gridColumns, s.cardStyle)"))
        assertTrue(page.contains("presetSheet = true"))
        assertTrue(page.contains("s.listLayout = \"grid\""))
        assertTrue(page.contains("s.gridColumns = preset.columns"))
        assertTrue(page.contains("s.cardStyle = preset.style"))
        assertTrue(page.contains("LibraryPreset.entries.firstOrNull"))
        assertTrue(page.contains("R.string.st_library_preset_custom"))
    }

    @Test
    fun `card badges toggle without touching the card style`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        val card = source("src/main/java/dev/eireader/app/features/library/ui/LibraryCard.kt")
        assertTrue(page.contains("item(key = \"badges\")"))
        assertTrue(page.contains("s.libraryCardProgress = it"))
        assertTrue(page.contains("s.libraryCardSource = it"))
        assertTrue(page.contains("s.libraryCardDownloaded = it"))
        assertTrue(card.contains("AppSettings.libraryCardProgress"))
        assertTrue(card.contains("AppSettings.libraryCardSource"))
        assertTrue(card.contains("AppSettings.libraryCardDownloaded"))
        assertTrue(card.contains("R.string.lib_smart_downloaded"))
    }

    @Test
    fun `default shelf seeds the library only before a saved choice exists`() {
        val page = source("src/main/java/dev/eireader/app/features/settings/ui/LibraryUpdatesSettingsScreens.kt")
        val library = source("src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt")
        assertTrue(page.contains("item(key = \"shelf\")"))
        assertTrue(page.contains("s.libraryDefaultShelf = it"))
        assertTrue(page.contains("libraryDefaultShelfLabelRes(s.libraryDefaultShelf)"))
        assertTrue(library.contains("val defaultShelf = AppSettings.libraryDefaultShelf"))
        assertTrue(library.contains("val hasSavedShelves = remember { prefs.contains(\"library.shelves\") }"))
        assertTrue(library.contains("val hasSavedSmartShelf = remember { prefs.contains(\"library.smartShelf\") }"))
        assertTrue(library.contains("!hasSavedSmartShelf && defaultShelf == LibraryDefaultShelf.Reading"))
        assertTrue(library.contains("default = if (hasSavedShelves)"))
        assertTrue(library.contains("LibraryDefaultShelf.Reading"))
        assertTrue(library.contains("LibraryDefaultShelf.Unread -> SmartShelf.Unread"))
        assertTrue(library.contains("LibraryDefaultShelf.Updates -> SmartShelf.Updates"))
    }

    @Test
    fun `card source toggle keeps progress and the list card renders footers`() {
        val card = sequenceOf(
            File("ui-kit/src/main/java/dev/eireader/uikit/BookCard.kt"),
            File("../ui-kit/src/main/java/dev/eireader/uikit/BookCard.kt"),
        ).first { it.isFile }.readText()
        val libraryCard = source("src/main/java/dev/eireader/app/features/library/ui/LibraryCard.kt")
        assertTrue(libraryCard.contains("source = if (catalog || !AppSettings.libraryCardSource) null else book.sourceLabel"))
        assertTrue(card.contains("val hasProgress = readChapters != null || totalChapters != null"))
        assertTrue(card.contains("spec.statusAbove && (!source.isNullOrBlank() || hasProgress || newChapters > 0)"))
        assertTrue(Regex("private fun StatusRow\\(\\s+source: String\\?,").containsMatchIn(card))
        assertTrue(card.contains("footer = footer,"))
        assertTrue(card.contains("footer?.invoke()"))
    }

    @Test
    fun `download badge comes from the room batch and deleted books drop chapter overrides`() {
        val room = source("src/main/java/dev/eireader/app/features/library/data/RoomLibraryDataProvider.kt")
        val book = source("src/main/java/dev/eireader/app/features/book/data/PluginBookDataProvider.kt")
        assertTrue(room.contains("downloadedBookIds = runCatching { library.downloadedBookIdsFor(bookIds) }"))
        assertTrue(room.contains("hasDownloaded = entity.bookId in downloadedBookIds"))
        assertTrue(room.contains("AppSettings.bookChapterOrder.remove(it)"))
        assertTrue(book.contains("AppSettings.bookChapterOrder.remove(bookUrl)"))
    }

    @Test
    fun `chapter order override is per book while the global default stays`() {
        val book = source("src/main/java/dev/eireader/app/features/book/ui/BookScreen.kt")
        val settings = source("src/main/java/dev/eireader/app/features/settings/data/AppSettings.kt")
        val persistence = source("src/main/java/dev/eireader/app/features/settings/data/SettingsPersistence.kt")
        assertTrue(book.contains("AppSettings.bookChapterOrder[bookUrl] ?: AppSettings.newestFirst"))
        assertTrue(book.contains("AppSettings.setBookChapterOrder(bookUrl, newestFirst)"))
        assertFalse(book.contains("AppSettings.newestFirst = newestFirst"))
        assertTrue(settings.contains("fun setBookChapterOrder(bookUrl: String, newestFirst: Boolean)"))
        assertTrue(persistence.contains("KEY_BOOK_CHAPTER_ORDER = \"BOOK_CHAPTER_ORDER\""))
        assertTrue(persistence.contains("KEY_LIBRARY_CARD_PROGRESS"))
        assertTrue(persistence.contains("KEY_LIBRARY_DEFAULT_SHELF"))
    }

    @Test
    fun `dead card strip strings are removed from every locale`() {
        val locales = listOf(
            "values", "values-ar", "values-de", "values-es", "values-fr",
            "values-in", "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
        )
        for (locale in locales) {
            val strings = source("src/main/res/$locale/strings.xml")
            assertFalse("$locale still has st_library_strip", strings.contains("st_library_strip"))
        }
    }

    @Test
    fun `large ideas strings exist in every locale`() {
        val locales = listOf(
            "values", "values-ar", "values-de", "values-es", "values-fr",
            "values-in", "values-it", "values-pt", "values-ru", "values-tr", "values-vi",
        )
        val keys = listOf(
            "st_library_preset", "st_library_preset_compact", "st_library_preset_comfortable",
            "st_library_preset_large", "st_library_preset_custom", "st_library_badges",
            "st_library_show_progress", "st_library_show_source", "st_library_show_downloaded",
            "st_library_default_shelf", "st_library_open_shelf",
        )
        for (locale in locales) {
            val strings = source("src/main/res/$locale/strings.xml")
            for (key in keys) {
                assertTrue("$locale missing $key", strings.contains("name=\"$key\""))
            }
        }
    }
}
