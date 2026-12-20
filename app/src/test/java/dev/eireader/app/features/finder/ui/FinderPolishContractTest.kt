package dev.eireader.app.features.finder.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finder polish contracts: short header label, load error + retry, import progress. */
class FinderPolishContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `finder wires error retry and import progress`() {
        val screen = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")

        assertTrue(screen.contains("R.string.finder_extensions_short"))
        assertTrue(screen.contains("sourcesFailed = true"))
        assertTrue(screen.contains("all == null && sourcesFailed"))
        assertTrue(screen.contains("R.string.finder_error_title"))
        assertTrue(screen.contains("R.string.finder_error_reload"))
        assertTrue(screen.contains("reloadAttempt++"))

        assertTrue(screen.contains("importing = true"))
        assertTrue(screen.contains("importProgress = ImportProgress(0, files.size)"))
        assertTrue(screen.contains("provider.importLocal(files) { done, total ->"))
        assertTrue(screen.contains("busy = importing"))
        assertTrue(screen.contains("progress = importProgress"))
        assertTrue(screen.contains("onClose = { if (!importing && !folderScanning) importOpen = false }"))
    }

    @Test
    fun `finder import providers report per-file progress`() {
        val plugin = source(
            "src/main/java/dev/eireader/app/features/finder/data/PluginFinderDataProvider.kt",
        )
        assertTrue(plugin.contains("onProgress(index + 1, files.size)"))

        val fake = source("src/main/java/dev/eireader/app/features/finder/data/FakeFinderData.kt")
        assertTrue(fake.contains("onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }"))
        assertTrue(fake.contains("onProgress(index + 1, files.size)"))
    }

    @Test
    fun `finder import polish keeps one close action and accurate copy`() {
        val sheet = source("src/main/java/dev/eireader/app/features/library/ui/ImportSheet.kt")
        assertTrue(!sheet.contains("doneLabel"))
        assertTrue(sheet.contains("closeEnabled = !busy"))
        assertTrue(sheet.contains("EiActionRow("))
        assertTrue(!sheet.contains("ImportPickerCard"))
        assertTrue(!sheet.contains("application/x-cbr"))
        assertTrue(sheet.contains("R.string.import_choose"))
        assertTrue(sheet.contains("R.string.import_multi"))

        val screen = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")
        assertTrue(Regex("onLibraryChanged\\(\\)").findAll(screen).count() >= 2)

        val strings = source("src/main/res/values/strings.xml")
        assertTrue(!strings.contains("finder_import_title"))
        assertTrue(strings.contains("EPUB, FB2, TXT, PDF or CBZ. Files stay on this device."))
        assertTrue(strings.contains("<string name=\"import_choose\">Choose files</string>"))
        assertTrue(strings.contains("<string name=\"import_multi\">Single or multiple files</string>"))
    }

    @Test
    fun `finder import sheet offers the same folder flow as library`() {
        val screen = source("src/main/java/dev/eireader/app/features/finder/ui/FinderScreen.kt")
        assertTrue(screen.contains("folderBusy = folderScanning"))
        assertTrue(screen.contains("onFolderPicked = { uri -> scanImportFolder(uri) }"))
        assertTrue(screen.contains("provider.scanFolder(treeUri)"))
        assertTrue(screen.contains("R.string.import_folder_empty"))
        assertTrue(screen.contains("FolderImportSheet("))
        assertTrue(screen.contains("progress = importProgress"))
        assertTrue(screen.contains("folderScan = null"))

        val provider = source(
            "src/main/java/dev/eireader/app/features/finder/data/PluginFinderDataProvider.kt",
        )
        assertTrue(provider.contains("override suspend fun scanFolder(treeUri: String)"))
        assertTrue(provider.contains("store.importableBookFiles(Uri.parse(treeUri))"))
        assertTrue(provider.contains("alreadyInLibrary = repo.localBookFileByUri("))
    }
}
