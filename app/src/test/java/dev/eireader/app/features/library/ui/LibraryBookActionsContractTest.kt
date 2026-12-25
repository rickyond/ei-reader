package dev.eireader.app.features.library.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Per-book action menu wiring: long-press outside selection opens the sheet,
 * inside selection it keeps range-select, and every row calls a real provider
 * action for the single book key.
 */
class LibraryBookActionsContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `library long press opens the per-book sheet outside selection mode`() {
        val screen = source("src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt")

        assertTrue(screen.contains("onLongPress = { onLongPressBook(book) }"))
        val handler = screen.substringAfter("fun onLongPressBook(book: LibraryBook) {")
            .substringBefore("fun runOnBook(")
        assertTrue(handler.contains("if (selection.active)"))
        assertTrue(handler.contains("longPressSelection(book.bookKey)"))
        assertTrue(handler.contains("actionBook = book"))
        // Both card layouts (grid and list) route through the same handler.
        assertTrue(
            screen.split("onLongPress = { onLongPressBook(book) }").size - 1 >= 2,
        )
    }

    @Test
    fun `the per-book sheet exposes quick actions wired to provider calls`() {
        val screen = source("src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt")
        val sheet = source("src/main/java/dev/eireader/app/features/library/ui/LibraryBulkActions.kt")

        assertTrue(screen.contains("LibraryBookActionsSheet("))
        assertTrue(screen.contains("provider.markBooksRead(it, read = !finished)"))
        assertTrue(screen.contains("provider.moveBooks(it, target)"))
        assertTrue(screen.contains("provider.deleteBooks(urls)"))
        assertTrue(screen.contains("provider.refreshCover(book.bookKey)"))

        assertTrue(sheet.contains("closeLabel = stringResource(R.string.lib_cancel)"))
        assertTrue(sheet.contains("fun LibraryBookActionsSheet("))
        assertTrue(sheet.contains("R.string.lib_bulk_mark_unread"))
        assertTrue(sheet.contains("R.string.lib_bulk_mark_read"))
        assertTrue(sheet.contains("R.string.lib_bulk_move"))
        assertTrue(sheet.contains("R.string.lib_action_refresh_cover"))
        assertTrue(sheet.contains("R.string.lib_action_mute_updates"))
        assertTrue(sheet.contains("R.string.lib_action_unmute_updates"))
        assertTrue(sheet.contains("onToggleUpdatesMute"))
        assertTrue(screen.contains("AppSettings.libraryMutedBooks.add(book.bookKey)"))
        assertTrue(screen.contains("updatesMuted = book.bookKey in AppSettings.libraryMutedBooks"))
        assertTrue(sheet.contains("R.string.book_btn_select"))
        assertTrue(sheet.contains("R.string.lib_bulk_delete"))

        // Single-book delete uses its own confirm title, not the plural bulk one.
        assertTrue(sheet.contains("R.string.lib_delete_book_title"))
        assertTrue(sheet.contains("selectedCount == 1"))
    }
}
