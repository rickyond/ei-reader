package dev.eireader.feature.reader.ui

import android.net.Uri
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.api.ReaderAssetPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStyleAssetTrackerTest {
    private class FakeAssets : ReaderAssetPort {
        val deletedFonts = mutableListOf<String>()
        val deletedBackgrounds = mutableListOf<String>()

        override suspend fun importBackground(
            uri: Uri,
            previousPath: String?,
        ): ReaderAssetPort.StoredAsset? = null

        override suspend fun importFont(
            uri: Uri,
            previousPath: String?,
        ): ReaderAssetPort.StoredAsset? = null

        override fun deleteBackground(path: String?) {
            if (path != null) deletedBackgrounds += path
        }

        override fun deleteFont(path: String?) {
            if (path != null) deletedFonts += path
        }
    }

    @Test
    fun `commit keeps referenced imports and deletes the rest`() {
        val assets = FakeAssets()
        val tracker = ReaderStyleAssetTracker()
        tracker.trackFont("/fonts/f1.ttf")
        tracker.trackFont("/fonts/f2.ttf")
        tracker.trackBackground("/bg/b1.jpg")
        tracker.trackBackground("/bg/b2.jpg")
        val committed = ReaderStyle().copy(
            customFontPath = "/fonts/f2.ttf",
            backgroundImagePath = "/bg/b2.jpg",
        )

        tracker.releaseUnreferenced(committed, assets)

        assertEquals(listOf("/fonts/f1.ttf"), assets.deletedFonts)
        assertEquals(listOf("/bg/b1.jpg"), assets.deletedBackgrounds)
        // Kept files are now owned by the committed style, not the draft.
        tracker.discardAll(assets)
        assertEquals(listOf("/fonts/f1.ttf"), assets.deletedFonts)
        assertEquals(listOf("/bg/b1.jpg"), assets.deletedBackgrounds)
    }

    @Test
    fun `cancel discards every imported file`() {
        val assets = FakeAssets()
        val tracker = ReaderStyleAssetTracker()
        tracker.trackFont("/fonts/f1.ttf")
        tracker.trackFont("/fonts/f2.ttf")
        tracker.trackBackground("/bg/b1.jpg")

        tracker.discardAll(assets)

        assertEquals(listOf("/fonts/f1.ttf", "/fonts/f2.ttf"), assets.deletedFonts)
        assertEquals(listOf("/bg/b1.jpg"), assets.deletedBackgrounds)
        tracker.discardAll(assets)
        assertEquals(2, assets.deletedFonts.size)
        assertEquals(1, assets.deletedBackgrounds.size)
    }

    @Test
    fun `reverting to the persisted style deletes abandoned draft imports`() {
        val assets = FakeAssets()
        val tracker = ReaderStyleAssetTracker()
        val persisted = ReaderStyle().copy(customFontPath = "/fonts/old.ttf")
        tracker.trackFont("/fonts/draft.ttf")
        tracker.trackBackground("/bg/draft.jpg")

        tracker.releaseUnreferenced(persisted, assets)

        assertEquals(listOf("/fonts/draft.ttf"), assets.deletedFonts)
        assertEquals(listOf("/bg/draft.jpg"), assets.deletedBackgrounds)
        // Once released the tracker is empty, so a later dispose is a no-op.
        tracker.releaseUnreferenced(persisted, assets)
        assertEquals(1, assets.deletedFonts.size)
        assertEquals(1, assets.deletedBackgrounds.size)
    }

    @Test
    fun `replaced persisted assets are deleted only when the path changes`() {
        val assets = FakeAssets()
        val previous = ReaderStyle().copy(
            customFontPath = "/fonts/old.ttf",
            backgroundImagePath = "/bg/old.jpg",
        )

        releaseReplacedStyleAssets(previous, previous.copy(fontSizeSp = 20), assets)
        assertTrue(assets.deletedFonts.isEmpty())
        assertTrue(assets.deletedBackgrounds.isEmpty())

        releaseReplacedStyleAssets(
            previous,
            previous.copy(customFontPath = null, backgroundImagePath = "/bg/new.jpg"),
            assets,
        )
        assertEquals(listOf("/fonts/old.ttf"), assets.deletedFonts)
        assertEquals(listOf("/bg/old.jpg"), assets.deletedBackgrounds)
    }

    @Test
    fun `blank paths are ignored`() {
        val assets = FakeAssets()
        val tracker = ReaderStyleAssetTracker()
        tracker.trackFont(" ")
        tracker.trackFont(null)
        tracker.trackBackground("")

        tracker.discardAll(assets)

        assertTrue(assets.deletedFonts.isEmpty())
        assertTrue(assets.deletedBackgrounds.isEmpty())
    }

    @Test
    fun `completed import is handed to the tracker and kept`() = runBlocking {
        val tracked = mutableListOf<String>()
        val deleted = mutableListOf<String?>()

        val asset = importReaderAsset(
            import = { "font-1" },
            pathOf = { it },
            onImported = { tracked += it },
            delete = { deleted += it },
        )

        assertEquals("font-1", asset)
        assertEquals(listOf("font-1"), tracked)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `failed handoff deletes the created import`() = runBlocking {
        val deleted = mutableListOf<String?>()
        var caught: Throwable? = null
        try {
            importReaderAsset(
                import = { "font-2" },
                pathOf = { it },
                onImported = { error("tracker unavailable") },
                delete = { deleted += it },
            )
        } catch (e: Throwable) {
            caught = e
        }

        assertTrue(caught is IllegalStateException)
        assertEquals(listOf<String?>("font-2"), deleted)
    }

    @Test
    fun `cancelled import rethrows and never tracks the partial result`() = runBlocking {
        var tracked = false
        var caught: Throwable? = null
        try {
            importReaderAsset<String>(
                import = { throw CancellationException("left screen") },
                pathOf = { it },
                onImported = { tracked = true },
                delete = {},
            )
        } catch (e: Throwable) {
            caught = e
        }

        assertTrue(caught is CancellationException)
        assertFalse(tracked)
    }

    @Test
    fun `null import returns null without deleting or tracking`() = runBlocking {
        var tracked = false
        var deleted = false

        val asset = importReaderAsset<String>(
            import = { null },
            pathOf = { it },
            onImported = { tracked = true },
            delete = { deleted = true },
        )

        assertEquals(null, asset)
        assertFalse(tracked)
        assertFalse(deleted)
    }
}
