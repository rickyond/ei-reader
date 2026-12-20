package dev.eireader.app.features.library.ui

import dev.eireader.app.features.library.data.FolderImportFile
import dev.eireader.app.features.library.data.ImportProgress
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Folder import: a picked SAF folder is scanned first, existing library files
 * are skipped, and the scan is searchable before anything is copied.
 */
class FolderImportTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    private fun file(name: String, existing: Boolean = false) = FolderImportFile(
        uri = "content://tree/book/$name",
        fileName = name,
        format = "EPUB",
        alreadyInLibrary = existing,
    )

    @Test
    fun `default selection skips files already in the library`() {
        val files = listOf(
            file("New.epub"),
            file("Already.epub", existing = true),
            file("Other.fb2"),
        )
        assertEquals(
            setOf("content://tree/book/New.epub", "content://tree/book/Other.fb2"),
            defaultFolderSelection(files),
        )
    }

    @Test
    fun `search narrows scanned files by name ignoring case`() {
        val files = listOf(file("Dune.epub"), file("Neuromancer.fb2"), file("Dune Messiah.epub"))
        assertEquals(files, filterFolderImportFiles(files, "  "))
        assertEquals(
            listOf("Dune.epub", "Dune Messiah.epub"),
            filterFolderImportFiles(files, "dune").map { it.fileName },
        )
        assertTrue(filterFolderImportFiles(files, "missing").isEmpty())
    }

    @Test
    fun `folder picker scans first and the sheet skips existing books`() {
        val importSheet = source(
            "src/main/java/dev/eireader/app/features/library/ui/ImportSheet.kt",
        )
        assertTrue(importSheet.contains("ActivityResultContracts.OpenDocumentTree()"))
        assertTrue(importSheet.contains("onFolderPicked?.invoke(uri.toString())"))
        assertTrue(importSheet.contains("R.string.import_folder_choose"))
        // The pickers are the sheet's only content: show them without a tap.
        assertTrue(importSheet.contains("collapsible = false"))

        val sheet = source(
            "src/main/java/dev/eireader/app/features/library/ui/FolderImportSheet.kt",
        )
        assertTrue(sheet.contains("defaultFolderSelection(files)"))
        assertTrue(sheet.contains("filterFolderImportFiles(files, query)"))
        assertTrue(sheet.contains("file.alreadyInLibrary"))
        assertTrue(sheet.contains("R.string.import_folder_in_library"))
        assertTrue(sheet.contains("EiSearchBar("))
        assertTrue(sheet.contains("EiCheckbox("))
        assertTrue(sheet.contains("onImport(chosen)"))

        val screen = source(
            "src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt",
        )
        assertTrue(screen.contains("provider.scanFolder(treeUri)"))
        assertTrue(screen.contains("onFolderPicked = { uri -> scanImportFolder(uri) }"))
        assertTrue(screen.contains("FolderImportSheet("))
        assertTrue(screen.contains("provider.importFiles(files)"))

        val room = source(
            "src/main/java/dev/eireader/app/features/library/data/RoomLibraryDataProvider.kt",
        )
        assertTrue(room.contains("library.localBookFileByUri(file.uri) != null"))
        assertTrue(room.contains("alreadyInLibrary ="))

        val folders = source(
            "src/main/java/dev/eireader/app/features/finder/data/LocalSourceFolders.kt",
        )
        assertTrue(folders.contains("BookImportExtensions = BookFolderExtensions + \"pdf\""))
        assertTrue(folders.contains("fun importableBookFiles(uri: Uri)"))
        assertTrue(folders.contains(".fb2.zip"))
    }

    @Test
    fun `multi-book imports report progress in picker and folder sheets`() {
        val screen = source(
            "src/main/java/dev/eireader/app/features/library/ui/LibraryScreen.kt",
        )
        assertTrue(screen.contains("importProgress = ImportProgress(done = 0, total = files.size)"))
        assertTrue(screen.contains("provider.importFiles(files) { done, total ->"))
        assertTrue(screen.contains("importProgress = null"))
        assertTrue(screen.contains("progress = importProgress"))

        val importSheet = source(
            "src/main/java/dev/eireader/app/features/library/ui/ImportSheet.kt",
        )
        assertTrue(importSheet.contains("progress: ImportProgress? = null"))
        assertTrue(importSheet.contains("progress?.takeIf { busy && it.total > 1 }"))
        assertTrue(importSheet.contains("ImportProgressBlock(multiProgress)"))
        assertTrue(importSheet.contains("CardProgressBar(fraction = progress.fraction"))
        assertTrue(importSheet.contains("R.string.import_progress_fmt"))

        val folderSheet = source(
            "src/main/java/dev/eireader/app/features/library/ui/FolderImportSheet.kt",
        )
        assertTrue(folderSheet.contains("progress: ImportProgress? = null"))
        assertTrue(folderSheet.contains("stickyHeader = progress?.takeIf { busy && it.total > 1 }"))
        assertTrue(folderSheet.contains("ImportProgressBlock(shown)"))

        assertEquals(0.5f, ImportProgress(1, 2).fraction)
        assertEquals(0f, ImportProgress(0, 0).fraction)
    }
}
