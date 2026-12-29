package dev.eireader.app.features.settings.data

import dev.eireader.data.library.ChapterPageFiles
import dev.eireader.data.library.LibraryStorageUsage
import dev.eireader.data.library.StoredFileBytes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageUsageServiceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val sizeOf: (String) -> Long? =
        { path -> File(path).takeIf { it.isFile }?.length() }

    @Test
    fun `aggregates real file sizes per category`() {
        val cover = file("cover.jpg", 300)
        val icon = file("icon.png", 400)
        val body = file("body.html", 100)
        val page = file("page.jpg", 200)
        val novel = file("novel.epub", 500)
        val manga = file("manga.cbz", 600)

        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 1_000,
                pageBytes = 2_000,
                coverBytes = 3_000,
                iconBytes = 4_000,
                novelBytes = 5_000,
                mangaBytes = 6_000,
                bodyFiles = listOf(StoredFileBytes(body.absolutePath, 100)),
                pageFiles = listOf(ChapterPageFiles("""["${page.absolutePath}"]""", 200)),
                coverFiles = listOf(StoredFileBytes(cover.absolutePath, 300)),
                iconFiles = listOf(StoredFileBytes(icon.absolutePath, 400)),
                novelFiles = listOf(StoredFileBytes(novel.absolutePath, 500)),
                mangaFiles = listOf(StoredFileBytes(manga.absolutePath, 600)),
            ),
            databaseBytes = 700,
            videoBytes = 800,
            sizeOf = sizeOf,
        )

        assertEquals(700L, usage.databaseBytes)
        assertEquals(800L, usage.videoBytes)
        assertEquals(700L, usage.imageBytes)
        assertEquals(600L, usage.novelCacheBytes)
        assertEquals(800L, usage.mangaCacheBytes)
        assertEquals(3_600L, usage.totalBytes)
        assertEquals(2, usage.clearableNovelCount)
        assertEquals(1, usage.clearableMangaCount)
        assertEquals(4, usage.clearableImageCount)
        assertEquals(7, usage.coverCount)
        assertEquals(8, usage.bookCount)
        assertEquals(9, usage.chapterCount)
        assertEquals(10, usage.localFileCount)
    }

    @Test
    fun `missing files fall back to database sums without crashing`() {
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 1_000,
                pageBytes = 2_000,
                coverBytes = 3_000,
                iconBytes = 4_000,
                novelBytes = 5_000,
                mangaBytes = 6_000,
                bodyFiles = listOf(StoredFileBytes("/missing/body.html", 1_000)),
                pageFiles = listOf(ChapterPageFiles("""["/missing/page.jpg"]""", 2_000)),
                coverFiles = listOf(StoredFileBytes("/missing/cover.jpg", 3_000)),
                iconFiles = listOf(StoredFileBytes("/missing/icon.png", 4_000)),
                novelFiles = listOf(StoredFileBytes("/missing/novel.epub", 5_000)),
                mangaFiles = listOf(StoredFileBytes("/missing/manga.cbz", 6_000)),
            ),
            databaseBytes = 700,
            videoBytes = 0,
            sizeOf = sizeOf,
        )

        assertEquals(7_000L, usage.imageBytes)
        assertEquals(6_000L, usage.novelCacheBytes)
        assertEquals(8_000L, usage.mangaCacheBytes)
        assertEquals(21_700L, usage.totalBytes)
    }

    @Test
    fun `video clear goes through the manager callback only`() = kotlinx.coroutines.runBlocking {
        var imageClears = 0
        var videoClears = 0

        clearStorageBucket(
            bucket = StorageBucket.OfflineVideo,
            clearImages = { imageClears++ },
            clearNovelCache = {},
            clearMangaCache = {},
            clearVideo = { videoClears++ },
            clearImageLoader = {},
        )

        assertEquals(0, imageClears)
        assertEquals(1, videoClears)
    }

    @Test
    fun `row status maps bytes and clearability to empty clearable or kept`() {
        assertEquals(StorageRowStatus.Empty, storageRowStatus(0L, clearable = true))
        assertEquals(StorageRowStatus.Empty, storageRowStatus(0L, clearable = false))
        assertEquals(StorageRowStatus.Clearable, storageRowStatus(1_024L, clearable = true))
        assertEquals(StorageRowStatus.Kept, storageRowStatus(1_024L, clearable = false))

        // Database is never clearable: a nonzero DB reads as Kept, not "not supported".
        val db = StorageUsage(databaseBytes = 500L)
        assertEquals(
            StorageRowStatus.Kept,
            storageRowStatus(db.bytesFor(StorageBucket.Database), db.isClearable(StorageBucket.Database)),
        )
        // Imported covers keep Images non-clearable after Clear.
        val importedOnly = StorageUsage(imageBytes = 700L, coverCount = 1)
        assertEquals(
            StorageRowStatus.Kept,
            storageRowStatus(importedOnly.bytesFor(StorageBucket.Images), importedOnly.isClearable(StorageBucket.Images)),
        )
        // Clearable remote covers make Images clearable.
        val clearable = StorageUsage(imageBytes = 700L, clearableImageBytes = 100L)
        assertEquals(
            StorageRowStatus.Clearable,
            storageRowStatus(clearable.bytesFor(StorageBucket.Images), clearable.isClearable(StorageBucket.Images)),
        )
        // Counts are observability only: no clearable bytes means Kept.
        val countOnly = StorageUsage(imageBytes = 700L, clearableImageCount = 2)
        assertFalse(countOnly.isClearable(StorageBucket.Images))
        assertEquals(
            StorageRowStatus.Kept,
            storageRowStatus(countOnly.bytesFor(StorageBucket.Images), countOnly.isClearable(StorageBucket.Images)),
        )
    }

    @Test
    fun `images are clearable only for removable covers or the image cache`() {
        // Remote cover rows will be deleted by Clear.
        assertTrue(
            StorageUsage(imageBytes = 512, clearableImageBytes = 128)
                .isClearable(StorageBucket.Images),
        )
        // Only the disposable Coil cache holds bytes.
        assertTrue(
            StorageUsage(imageBytes = 512, imageCacheBytes = 512)
                .isClearable(StorageBucket.Images),
        )
        // Imported/user-override covers are library content: Clear would not
        // touch them, so the button must stay off.
        assertFalse(
            StorageUsage(imageBytes = 512, coverCount = 1).isClearable(StorageBucket.Images),
        )
        // A journal-only image_cache directory is no longer counted.
        assertFalse(
            StorageUsage(imageBytes = 0, imageCacheBytes = 0).isClearable(StorageBucket.Images),
        )
        // A stale clearable-row count with zero clearable bytes is not clearable.
        assertFalse(
            StorageUsage(imageBytes = 512, clearableImageCount = 3).isClearable(StorageBucket.Images),
        )
    }

    @Test
    fun `image cache bytes are part of the images bucket`() {
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 0,
                pageBytes = 0,
                coverBytes = 0,
                iconBytes = 0,
                novelBytes = 0,
                mangaBytes = 0,
                bodyFiles = emptyList(),
                pageFiles = emptyList(),
                coverFiles = listOf(StoredFileBytes("/missing/cover.jpg", 500)),
                iconFiles = listOf(StoredFileBytes("/missing/icon.png", 400)),
                novelFiles = emptyList(),
                mangaFiles = emptyList(),
            ),
            databaseBytes = 0,
            videoBytes = 0,
            imageCacheBytes = 900,
            sizeOf = sizeOf,
        )

        assertEquals(1_800L, usage.imageBytes)
        assertEquals(900L, usage.imageCacheBytes)
    }

    @Test
    fun `image cache dir size skips coil journal bookkeeping`() {
        val dir = temp.newFolder("image_cache")
        file("image_cache/journal", 100)
        file("image_cache/journal.tmp", 50)
        file("image_cache/journal.bkp", 25)
        file("image_cache/a.jpg", 200)
        File(dir, "nested").apply { mkdirs() }
        File(temp.root, "image_cache/nested/b.jpg").apply { writeBytes(ByteArray(300)) }

        // After DiskCache.clear() only the journal remains; it must read as 0.
        assertEquals(500L, directoryBytes(dir))
        assertEquals(0L, directoryBytes(File(temp.root, "missing")))
        assertEquals(0L, directoryBytes(null))
    }

    @Test
    fun `journal-only image cache is not clearable`() {
        val dir = temp.newFolder("image_cache_journal_only")
        File(dir, "journal").writeBytes(ByteArray(100))

        assertFalse(
            StorageUsage(imageBytes = 0, imageCacheBytes = directoryBytes(dir))
                .isClearable(StorageBucket.Images),
        )
    }

    @Test
    fun `clearing images also empties the shared image loader cache`() = kotlinx.coroutines.runBlocking {
        var imageClears = 0
        var loaderClears = 0

        clearStorageBucket(
            bucket = StorageBucket.Images,
            clearImages = { imageClears++ },
            clearNovelCache = {},
            clearMangaCache = {},
            clearVideo = {},
            clearImageLoader = { loaderClears++ },
        )

        assertEquals(1, imageClears)
        assertEquals(1, loaderClears)
    }

    @Test
    fun `page path json is parsed without an android dependency`() {
        assertEquals(
            listOf("/a/1.jpg", "/a/2.jpg"),
            pagePaths("""["/a/1.jpg","/a/2.jpg"]"""),
        )
        assertEquals(0, pagePaths("not-json").size)
    }

    @Test
    fun `manga cache and manga translations are accounted and cleared separately`() = kotlinx.coroutines.runBlocking {
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 0,
                pageBytes = 1_000,
                coverBytes = 0,
                iconBytes = 0,
                novelBytes = 0,
                mangaBytes = 200,
                bodyFiles = emptyList(),
                pageFiles = emptyList(),
                coverFiles = emptyList(),
                iconFiles = emptyList(),
                novelFiles = emptyList(),
                mangaFiles = emptyList(),
                clearablePageFiles = listOf(ChapterPageFiles("""["/missing/manga-page.jpg"]""", 1_000)),
            ),
            databaseBytes = 500,
            videoBytes = 0,
            mangaTxBytes = 3_000,
            sizeOf = sizeOf,
        )

        assertEquals(1_200L, usage.mangaCacheBytes)
        assertEquals(3_000L, usage.mangaTxBytes)
        assertEquals(1_200L, usage.bytesFor(StorageBucket.MangaCache))
        assertEquals(3_000L, usage.bytesFor(StorageBucket.MangaTranslations))
        assertEquals(4_700L, usage.totalBytes)
        assertEquals(1_000L, usage.clearableBytesFor(StorageBucket.MangaCache))
        assertEquals(200L, usage.keptBytesFor(StorageBucket.MangaCache))
        assertTrue(usage.isClearable(StorageBucket.MangaCache))
        assertTrue(usage.isClearable(StorageBucket.MangaTranslations))
        assertFalse(
            StorageUsage(mangaCacheBytes = 0, mangaTxBytes = 3_000, clearableMangaCount = 0)
                .isClearable(StorageBucket.MangaCache),
        )

        var mangaClears = 0
        var txClears = 0
        clearStorageBucket(
            bucket = StorageBucket.MangaCache,
            clearImages = {},
            clearNovelCache = {},
            clearMangaCache = { mangaClears++ },
            clearMangaTranslations = { txClears++ },
            clearVideo = {},
        )
        assertEquals(1, mangaClears)
        assertEquals(0, txClears)

        clearStorageBucket(
            bucket = StorageBucket.MangaTranslations,
            clearImages = {},
            clearNovelCache = {},
            clearMangaCache = { mangaClears++ },
            clearMangaTranslations = { txClears++ },
            clearVideo = {},
        )
        assertEquals(1, mangaClears)
        assertEquals(1, txClears)
    }

    @Test
    fun `breakdown splits clearable and kept bytes for every bucket`() {
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 1_000,
                pageBytes = 2_000,
                coverBytes = 3_000,
                iconBytes = 400,
                novelBytes = 5_000,
                mangaBytes = 6_000,
                bodyFiles = emptyList(),
                pageFiles = emptyList(),
                coverFiles = emptyList(),
                iconFiles = emptyList(),
                novelFiles = emptyList(),
                mangaFiles = emptyList(),
                clearableBodyFiles = listOf(StoredFileBytes("/missing/clear-body", 700)),
                clearablePageFiles = listOf(ChapterPageFiles("""["/missing/clear-page"]""", 900)),
                clearableCoverFiles = listOf(StoredFileBytes("/missing/clear-cover", 2_000)),
                clearableIconFiles = listOf(StoredFileBytes("/missing/clear-icon", 400)),
            ),
            databaseBytes = 500,
            videoBytes = 300,
            imageCacheBytes = 250,
            mangaTxBytes = 600,
            sizeOf = sizeOf,
        )

        // Images: 3000 covers + 400 icons + 250 Coil cache = 3650; Clear removes
        // remote covers (2000) + all source icons (400) + Coil cache (250).
        assertEquals(3_650L, usage.bytesFor(StorageBucket.Images))
        assertEquals(2_650L, usage.clearableBytesFor(StorageBucket.Images))
        assertEquals(1_000L, usage.keptBytesFor(StorageBucket.Images))
        // Offline texts: 1000 bodies + 5000 imported EPUB; only 700 bodies clear.
        assertEquals(700L, usage.clearableBytesFor(StorageBucket.NovelCache))
        assertEquals(5_300L, usage.keptBytesFor(StorageBucket.NovelCache))
        // Offline manga: 2000 pages + 6000 imported CBZ; only 900 pages clear.
        assertEquals(900L, usage.clearableBytesFor(StorageBucket.MangaCache))
        assertEquals(7_100L, usage.keptBytesFor(StorageBucket.MangaCache))
        // Translations and video are fully clearable; database is fully kept.
        assertEquals(600L, usage.clearableBytesFor(StorageBucket.MangaTranslations))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.MangaTranslations))
        assertEquals(300L, usage.clearableBytesFor(StorageBucket.OfflineVideo))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.OfflineVideo))
        assertEquals(0L, usage.clearableBytesFor(StorageBucket.Database))
        assertEquals(500L, usage.keptBytesFor(StorageBucket.Database))
        // totalBytes remains the exact sum of the six buckets.
        assertEquals(
            500L + 3_650L + 6_000L + 8_000L + 600L + 300L,
            usage.totalBytes,
        )
    }

    @Test
    fun `breakdown helpers stay honest for manual usage fixtures`() {
        // Coil cache alone is clearable Images.
        val cacheOnly = StorageUsage(imageBytes = 512, imageCacheBytes = 512)
        assertEquals(512L, cacheOnly.clearableBytesFor(StorageBucket.Images))
        assertEquals(0L, cacheOnly.keptBytesFor(StorageBucket.Images))
        // Imported-only bucket has nothing clearable.
        val imported = StorageUsage(novelCacheBytes = 4_000, clearableNovelBytes = 0)
        assertEquals(0L, imported.clearableBytesFor(StorageBucket.NovelCache))
        assertEquals(4_000L, imported.keptBytesFor(StorageBucket.NovelCache))
        // Clearable bytes never exceed the bucket total.
        val clamped = StorageUsage(
            imageBytes = 100,
            clearableImageBytes = 500,
            mangaCacheBytes = 100,
            clearableMangaBytes = 500,
        )
        assertEquals(100L, clamped.clearableBytesFor(StorageBucket.Images))
        assertEquals(0L, clamped.keptBytesFor(StorageBucket.Images))
        assertEquals(100L, clamped.clearableBytesFor(StorageBucket.MangaCache))
        assertEquals(0L, clamped.keptBytesFor(StorageBucket.MangaCache))
    }

    @Test
    fun `clear all cache buckets skips database empty and kept-only buckets`() {
        val usage = StorageUsage(
            databaseBytes = 9_000,
            imageBytes = 3_000,
            imageCacheBytes = 500,
            clearableImageBytes = 1_000,
            // Kept-only: imported EPUB bytes, nothing clearable.
            novelCacheBytes = 4_000,
            mangaCacheBytes = 2_000,
            clearableMangaBytes = 700,
            mangaTxBytes = 800,
            videoBytes = 0,
        )

        assertEquals(
            listOf(StorageBucket.Images, StorageBucket.MangaCache, StorageBucket.MangaTranslations),
            clearAllCacheBuckets(usage, StorageBucket.entries),
        )
        // MangaTranslations only joins when its row is available (plain flavor).
        assertEquals(
            listOf(StorageBucket.Images, StorageBucket.MangaCache),
            clearAllCacheBuckets(usage, StorageBucket.entries - StorageBucket.MangaTranslations),
        )
        // A nonzero Database never joins even though its bytes exist.
        assertFalse(StorageBucket.Database in clearAllCacheBuckets(usage, StorageBucket.entries))
        assertEquals(
            emptyList<StorageBucket>(),
            clearAllCacheBuckets(StorageUsage(databaseBytes = 5_000), StorageBucket.entries),
        )
    }

    @Test
    fun `clear all caches continues after a failure and reports failed buckets`() = kotlinx.coroutines.runBlocking {
        val attempted = mutableListOf<StorageBucket>()
        val failed = clearAllCaches(
            listOf(
                StorageBucket.Images,
                StorageBucket.Database,
                StorageBucket.NovelCache,
                StorageBucket.OfflineVideo,
            ),
        ) { bucket ->
            attempted += bucket
            if (bucket == StorageBucket.NovelCache) error("disk busy")
        }

        // Database is never attempted; the bucket after a failure still runs.
        assertEquals(
            listOf(StorageBucket.Images, StorageBucket.NovelCache, StorageBucket.OfflineVideo),
            attempted,
        )
        assertEquals(listOf(StorageBucket.NovelCache), failed)

        val allOk = clearAllCaches(listOf(StorageBucket.MangaTranslations)) { attempted += it }
        assertEquals(emptyList<StorageBucket>(), allOk)
        assertEquals(StorageBucket.MangaTranslations, attempted.last())
    }

    @Test
    fun `clearable bytes use real files instead of db sizes`() {
        val cover = file("clear-cover.jpg", 40)
        val icon = file("clear-icon.png", 30)
        val body = file("clear-body.html", 20)
        val page = file("clear-page.jpg", 50)
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 100,
                pageBytes = 200,
                coverBytes = 300,
                iconBytes = 80,
                novelBytes = 0,
                mangaBytes = 0,
                bodyFiles = listOf(StoredFileBytes(body.absolutePath, 100)),
                pageFiles = listOf(ChapterPageFiles("""["${page.absolutePath}"]""", 200)),
                coverFiles = listOf(StoredFileBytes(cover.absolutePath, 300)),
                iconFiles = listOf(StoredFileBytes(icon.absolutePath, 80)),
                novelFiles = emptyList(),
                mangaFiles = emptyList(),
                clearableBodyFiles = listOf(StoredFileBytes(body.absolutePath, 100)),
                clearablePageFiles = listOf(ChapterPageFiles("""["${page.absolutePath}"]""", 200)),
                clearableCoverFiles = listOf(StoredFileBytes(cover.absolutePath, 300)),
                clearableIconFiles = listOf(StoredFileBytes(icon.absolutePath, 80)),
            ),
            databaseBytes = 0,
            videoBytes = 0,
            sizeOf = sizeOf,
        )

        assertEquals(70L, usage.imageBytes) // 40 cover + 30 icon
        assertEquals(70L, usage.clearableBytesFor(StorageBucket.Images))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.Images))
        // The bucket totals use the real files too, so the clearable rows are
        // everything that is left after Clear: no kept bytes here.
        assertEquals(20L, usage.novelCacheBytes)
        assertEquals(20L, usage.clearableBytesFor(StorageBucket.NovelCache))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.NovelCache))
        assertEquals(50L, usage.clearableBytesFor(StorageBucket.MangaCache))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.MangaCache))
    }

    @Test
    fun `clearable pages use found files and fall back only when none exist`() {
        val existing = file("page-existing.jpg", 60)
        val partial = ChapterPageFiles(
            """["${existing.absolutePath}","/missing/page-2.jpg"]""",
            500,
        )
        val missing = ChapterPageFiles("""["/missing/page-1.jpg"]""", 400)
        val usage = StorageUsageAggregator.aggregate(
            library = library(
                bodyBytes = 0,
                pageBytes = 900,
                coverBytes = 0,
                iconBytes = 0,
                novelBytes = 0,
                mangaBytes = 0,
                bodyFiles = emptyList(),
                pageFiles = listOf(partial, missing),
                coverFiles = emptyList(),
                iconFiles = emptyList(),
                novelFiles = emptyList(),
                mangaFiles = emptyList(),
                clearablePageFiles = listOf(partial, missing),
            ),
            databaseBytes = 0,
            videoBytes = 0,
            sizeOf = sizeOf,
        )

        // Partial row keeps its real 60 B (not totalBytes); the all-missing row
        // falls back to its stored 400 B.
        assertEquals(460L, usage.mangaCacheBytes)
        assertEquals(460L, usage.clearableBytesFor(StorageBucket.MangaCache))
        assertEquals(0L, usage.keptBytesFor(StorageBucket.MangaCache))
    }

    @Test
    fun `delete cache file throws only when an existing file cannot be removed`() {
        deleteCacheFileOrThrow(File(temp.root, "absent-cache.bin").absolutePath)

        val removable = file("removable-cache.bin", 16)
        deleteCacheFileOrThrow(removable.absolutePath)
        assertFalse(removable.exists())

        // A non-empty directory cannot be deleted as a file on JVM/Android.
        val blocked = temp.newFolder("blocked-cache-dir")
        File(blocked, "child.bin").writeBytes(ByteArray(4))
        val error = runCatching { deleteCacheFileOrThrow(blocked.absolutePath) }.exceptionOrNull()
        assertTrue(error is java.io.IOException)
        assertEquals("cache file could not be deleted", error?.message)
    }

    @Test
    fun `clear all caches rethrows cancellation and stops`() = kotlinx.coroutines.runBlocking {
        val attempted = mutableListOf<StorageBucket>()
        var cancelled = false
        try {
            clearAllCaches(listOf(StorageBucket.Images, StorageBucket.NovelCache)) { bucket ->
                attempted += bucket
                throw kotlinx.coroutines.CancellationException("stop")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelled = true
        }
        assertEquals(listOf(StorageBucket.Images), attempted)
        assertTrue(cancelled)
    }

    @Test
    fun `data load state separates loading unavailable and ready`() {
        assertEquals(DataLoadState.Loading, dataLoadState(loading = true, hasUsage = false, loadFailed = false))
        assertEquals(DataLoadState.Loading, dataLoadState(loading = true, hasUsage = true, loadFailed = true))
        assertEquals(DataLoadState.Loading, dataLoadState(loading = false, hasUsage = false, loadFailed = false))
        assertEquals(DataLoadState.Unavailable, dataLoadState(loading = false, hasUsage = false, loadFailed = true))
        assertEquals(DataLoadState.Ready, dataLoadState(loading = false, hasUsage = true, loadFailed = true))
        assertEquals(DataLoadState.Ready, dataLoadState(loading = false, hasUsage = true, loadFailed = false))
    }

    private fun file(name: String, bytes: Int): File =
        temp.newFile(name).apply { writeBytes(ByteArray(bytes)) }

    private fun library(
        bodyBytes: Long,
        pageBytes: Long,
        coverBytes: Long,
        iconBytes: Long,
        novelBytes: Long,
        mangaBytes: Long,
        bodyFiles: List<StoredFileBytes>,
        pageFiles: List<ChapterPageFiles>,
        coverFiles: List<StoredFileBytes>,
        iconFiles: List<StoredFileBytes>,
        novelFiles: List<StoredFileBytes>,
        mangaFiles: List<StoredFileBytes>,
        clearableBodyFiles: List<StoredFileBytes> = emptyList(),
        clearablePageFiles: List<ChapterPageFiles> = emptyList(),
        clearableCoverFiles: List<StoredFileBytes> = emptyList(),
        clearableIconFiles: List<StoredFileBytes> = emptyList(),
    ) = LibraryStorageUsage(
        chapterBodyBytes = bodyBytes,
        chapterPageBytes = pageBytes,
        coverBytes = coverBytes,
        sourceIconBytes = iconBytes,
        localNovelBytes = novelBytes,
        localMangaBytes = mangaBytes,
        chapterBodyFiles = bodyFiles,
        chapterPageFiles = pageFiles,
        coverFiles = coverFiles,
        sourceIconFiles = iconFiles,
        localNovelFiles = novelFiles,
        localMangaFiles = mangaFiles,
        bookCount = 8,
        chapterCount = 9,
        coverCount = 7,
        localFileCount = 10,
        clearableChapterBodyCount = 2,
        clearableChapterPageCount = 1,
        clearableCoverCount = 3,
        sourceIconCount = 1,
        clearableChapterBodyFiles = clearableBodyFiles,
        clearableChapterPageFiles = clearablePageFiles,
        clearableCoverFiles = clearableCoverFiles,
        clearableSourceIconFiles = clearableIconFiles,
    )
}
