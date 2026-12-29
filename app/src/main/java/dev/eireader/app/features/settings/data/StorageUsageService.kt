package dev.eireader.app.features.settings.data

import dev.eireader.app.core.jsonStringArray
import dev.eireader.data.library.ChapterPageFiles
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.LibraryStorageUsage
import dev.eireader.data.library.StoredFileBytes
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Real device storage as shown by Settings -> Data. Only the six buckets the
// screen has rows for are exposed; `totalBytes` is exactly their sum.
data class StorageUsage(
    val databaseBytes: Long = 0,
    val imageBytes: Long = 0,
    // Only the disposable image_cache directory (Coil journals excluded):
    // `imageBytes` also contains user/imported covers that Clear never deletes.
    val imageCacheBytes: Long = 0,
    val novelCacheBytes: Long = 0,
    val mangaCacheBytes: Long = 0,
    /** Translated-page store (`manga_tx`); counted and cleared separately in [StorageBucket.MangaTranslations]. */
    val mangaTxBytes: Long = 0,
    val videoBytes: Long = 0,
    val clearableNovelCount: Int = 0,
    val clearableMangaCount: Int = 0,
    val clearableImageCount: Int = 0,
    // Disposable bytes behind the active Clear buckets: remote-clearable
    // covers + all source icons, clearable chapter bodies, clearable pages.
    // Coil image cache is added from `imageCacheBytes` in clearableBytesFor.
    val clearableImageBytes: Long = 0,
    val clearableNovelBytes: Long = 0,
    val clearableMangaBytes: Long = 0,
    val coverCount: Int = 0,
    val bookCount: Int = 0,
    val chapterCount: Int = 0,
    val localFileCount: Int = 0,
    val outOfLibraryBookCount: Int = 0,
    val orphanBookDirCount: Int = 0,
    val orphanBookBytes: Long = 0,
) {
    val totalBytes: Long
        get() = databaseBytes + imageBytes + novelCacheBytes + mangaCacheBytes + mangaTxBytes + videoBytes

    fun bytesFor(bucket: StorageBucket): Long = when (bucket) {
        StorageBucket.Database -> databaseBytes
        StorageBucket.Images -> imageBytes
        StorageBucket.NovelCache -> novelCacheBytes
        StorageBucket.MangaCache -> mangaCacheBytes
        StorageBucket.MangaTranslations -> mangaTxBytes
        StorageBucket.OfflineVideo -> videoBytes
    }

    // False means the Data screen shows "kept" instead of a Clear button that
    // would silently do nothing. Byte-based: counts are observability only.
    fun isClearable(bucket: StorageBucket): Boolean = when (bucket) {
        StorageBucket.Database -> false
        StorageBucket.Images -> clearableBytesFor(bucket) > 0L
        StorageBucket.NovelCache -> clearableBytesFor(bucket) > 0L
        StorageBucket.MangaCache -> clearableBytesFor(bucket) > 0L
        StorageBucket.MangaTranslations -> mangaTxBytes > 0
        StorageBucket.OfflineVideo -> videoBytes > 0
    }

    /** Bytes Clear can remove for [bucket]; never more than [bytesFor]. */
    fun clearableBytesFor(bucket: StorageBucket): Long = when (bucket) {
        StorageBucket.Database -> 0L
        StorageBucket.Images -> (clearableImageBytes + imageCacheBytes).coerceIn(0L, imageBytes)
        StorageBucket.NovelCache -> clearableNovelBytes.coerceIn(0L, novelCacheBytes)
        StorageBucket.MangaCache -> clearableMangaBytes.coerceIn(0L, mangaCacheBytes)
        StorageBucket.MangaTranslations -> mangaTxBytes
        StorageBucket.OfflineVideo -> videoBytes
    }

    /** Bytes that stay after Clear (imported files, overrides, database). */
    fun keptBytesFor(bucket: StorageBucket): Long =
        (bytesFor(bucket) - clearableBytesFor(bucket)).coerceAtLeast(0L)

    companion object {
        val Empty = StorageUsage()
    }
}

/**
 * Non-database buckets Clear all caches would empty right now, keeping the
 * caller's order (available buckets minus Database, with bytes to free).
 */
fun clearAllCacheBuckets(
    usage: StorageUsage,
    available: List<StorageBucket> = StorageBucket.entries,
): List<StorageBucket> = available.filter { bucket ->
    bucket != StorageBucket.Database &&
        usage.isClearable(bucket) &&
        usage.clearableBytesFor(bucket) > 0L
}

/**
 * Runs [clear] for each bucket best-effort: a failing bucket never blocks the
 * rest. Returns the buckets that failed, in the order they were attempted.
 */
suspend fun clearAllCaches(
    buckets: List<StorageBucket>,
    clear: suspend (StorageBucket) -> Unit,
): List<StorageBucket> {
    val failed = mutableListOf<StorageBucket>()
    for (bucket in buckets) {
        if (bucket == StorageBucket.Database) continue
        try {
            clear(bucket)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed += bucket
        }
    }
    return failed
}

/**
 * Categories:
 * - Images: cover files plus source icons, with the DB sizes as fallback.
 * - Offline texts: chapter bodies plus imported novel copies.
 * - Offline manga: manga pages plus imported CBZ/folder copies.
 * Imported copies are library content and are never deleted by a Clear action.
 */
internal object StorageUsageAggregator {
    fun aggregate(
        library: LibraryStorageUsage,
        databaseBytes: Long,
        videoBytes: Long,
        imageCacheBytes: Long = 0,
        mangaTxBytes: Long = 0,
        outOfLibraryBookCount: Int = 0,
        orphanBookDirCount: Int = 0,
        orphanBookBytes: Long = 0,
        sizeOf: (String) -> Long?,
    ): StorageUsage {
        val coverBytes = fileBytes(library.coverFiles, library.coverBytes, sizeOf)
        val iconBytes = fileBytes(library.sourceIconFiles, library.sourceIconBytes, sizeOf)
        val bodyBytes = fileBytes(library.chapterBodyFiles, library.chapterBodyBytes, sizeOf)
        val pageBytes = pageBytes(library.chapterPageFiles, library.chapterPageBytes, sizeOf)
        val localNovelBytes = fileBytes(library.localNovelFiles, library.localNovelBytes, sizeOf)
        val localMangaBytes = fileBytes(library.localMangaFiles, library.localMangaBytes, sizeOf)
        val clearableCovers = clearableFileBytes(library.clearableCoverFiles, sizeOf)
            .coerceIn(0L, coverBytes)
        val clearableIcons = clearableFileBytes(library.clearableSourceIconFiles, sizeOf)
            .coerceIn(0L, iconBytes)
        val clearableBodies = clearableFileBytes(library.clearableChapterBodyFiles, sizeOf)
            .coerceIn(0L, bodyBytes)
        val clearablePages = clearablePageBytes(library.clearableChapterPageFiles, sizeOf)
            .coerceIn(0L, pageBytes)
        return StorageUsage(
            databaseBytes = databaseBytes,
            imageBytes = coverBytes + iconBytes + imageCacheBytes,
            imageCacheBytes = imageCacheBytes,
            novelCacheBytes = bodyBytes + localNovelBytes,
            mangaCacheBytes = pageBytes + localMangaBytes,
            mangaTxBytes = mangaTxBytes,
            videoBytes = videoBytes,
            clearableNovelCount = library.clearableChapterBodyCount,
            clearableMangaCount = library.clearableChapterPageCount,
            clearableImageCount = library.clearableImageCount,
            // Source icons are always removed by clearImageCache(), so all of
            // their bytes are clearable; Coil cache joins via imageCacheBytes.
            clearableImageBytes = clearableCovers + clearableIcons,
            clearableNovelBytes = clearableBodies,
            clearableMangaBytes = clearablePages,
            coverCount = library.coverCount,
            bookCount = library.bookCount,
            chapterCount = library.chapterCount,
            localFileCount = library.localFileCount,
            outOfLibraryBookCount = outOfLibraryBookCount,
            orphanBookDirCount = orphanBookDirCount,
            orphanBookBytes = orphanBookBytes,
        )
    }

    private fun fileBytes(
        files: List<StoredFileBytes>,
        fallback: Long,
        sizeOf: (String) -> Long?,
    ): Long {
        if (files.isEmpty()) return fallback
        return files.sumOf { file -> sizeOf(file.path) ?: file.bytes }
    }

    private fun clearableFileBytes(
        files: List<StoredFileBytes>,
        sizeOf: (String) -> Long?,
    ): Long = files.sumOf { file -> sizeOf(file.path) ?: file.bytes }

    private fun pageBytes(
        pages: List<ChapterPageFiles>,
        fallback: Long,
        sizeOf: (String) -> Long?,
    ): Long {
        if (pages.isEmpty()) return fallback
        val actual = pages.sumOf { page ->
            val found = pagePaths(page.pathsJson).sumOf { sizeOf(it) ?: 0L }
            if (found > 0L) found else page.totalBytes
        }
        return if (actual > 0L) actual else fallback
    }

    private fun clearablePageBytes(
        pages: List<ChapterPageFiles>,
        sizeOf: (String) -> Long?,
    ): Long = pages.sumOf { page ->
        val found = pagePaths(page.pathsJson).sumOf { sizeOf(it) ?: 0L }
        if (found > 0L) found else page.totalBytes
    }
}

/** Extracts the strings of a JSON array produced for chapter_pages. */
internal fun pagePaths(raw: String): List<String> = jsonStringArray(raw)

/**
 * Reads real file sizes and deletes only regenerable caches. The Room side is
 * a [LibraryRepository]; everything filesystem-related is passed in, so the
 * aggregation can be tested on a plain JVM.
 */
class StorageUsageService(
    private val repository: LibraryRepository,
    private val databaseFiles: List<File>,
    private val videoDirs: List<File> = emptyList(),
    // Coil's durable image cache; images are covers + icons + this directory.
    private val imageCacheDir: File? = null,
    // The dir belongs to a live Coil DiskCache: it is emptied through
    // DiskCache.clear(), never by deleting files under it.
    private val clearImageLoader: (() -> Unit)? = null,
    private val sizeOf: (String) -> Long? = ::fileSizeOrNull,
    private val deleteFile: (String) -> Unit = ::deleteCacheFileOrThrow,
    // Video cache is owned by media3; clearing goes through its manager so
    // its database and cache index stay consistent.
    private val clearVideo: (suspend () -> Unit)? = null,
    private val purgeOutOfLibraryAction: suspend () -> Unit = {},
    private val filesDir: File? = null,
    // Translated-page store written by the manga flavor (files/manga_tx), counted and cleared
    // in its own bucket. Absent in the plain flavor, where the directory never exists.
    private val mangaTxDir: File? = null,
    private val onClearMangaTranslations: suspend () -> Unit = {},
) {
    private suspend fun localBookNames(): Map<String, Set<String>> =
        localValidNames(
            repository.localBookCopyPaths() +
                repository.localBookBodyPaths() +
                repository.localBookPagePaths().flatMap(::pagePaths),
        )

    suspend fun refresh(): StorageUsage = withContext(Dispatchers.IO) {
        val library = repository.storageUsage()
        val orphans = filesDir?.let { dir ->
            inspectOrphanBookData(
                filesDir = dir,
                validBookIds = repository.bookIds().toSet(),
                validCoverIds = repository.bookCoverIds().toSet(),
                validLocalNames = localBookNames(),
            )
        } ?: OrphanBookData.Empty
        StorageUsageAggregator.aggregate(
            library = library,
            databaseBytes = databaseFiles.sumOf(::fileBytes),
            // SimpleCache keeps media spans as *.exo; its uid/index files are
            // bookkeeping, not offline video the user can reclaim.
            videoBytes = videoDirs.sumOf(::videoCacheBytes),
            imageCacheBytes = directoryBytes(imageCacheDir),
            mangaTxBytes = directoryBytes(mangaTxDir),
            outOfLibraryBookCount = repository.outOfLibraryBookCount(),
            orphanBookDirCount = orphans.dirCount,
            orphanBookBytes = orphans.bytes,
            sizeOf = sizeOf,
        )
    }

    /** Deletes out-of-library books and their owned rows/files. */
    suspend fun purgeOutOfLibrary(): Unit = withContext(Dispatchers.IO) {
        purgeOutOfLibraryAction()
        val dir = filesDir
        if (dir != null) {
            sweepOrphanBookData(
                filesDir = dir,
                validBookIds = repository.bookIds().toSet(),
                validCoverIds = repository.bookCoverIds().toSet(),
                validLocalNames = localBookNames(),
            )
        }
    }

    /**
     * Deletes only cache that the app can regenerate. The database bucket and
     * imported chapter bodies/pages are intentionally left untouched.
     */
    suspend fun clear(bucket: StorageBucket) = withContext(Dispatchers.IO) {
        clearStorageBucket(
            bucket = bucket,
            clearImages = {
                repository.clearImageCache().forEach(deleteFile)
            },
            clearNovelCache = {
                repository.clearRemovableChapterBodies().forEach(deleteFile)
            },
            clearMangaCache = {
                repository.clearRemovableChapterPages()
                    .flatMap(::pagePaths)
                    .forEach(deleteFile)
            },
            clearMangaTranslations = {
                withContext(Dispatchers.Main.immediate) { onClearMangaTranslations() }
                mangaTxDir?.listFiles()?.forEach { it.deleteRecursively() }
            },
            clearVideo = clearVideo ?: {},
            clearImageLoader = { clearImageLoader?.invoke() },
        )
    }
}

/**
 * One branch per bucket, so the video path is testable without a Room
 * database. [StorageBucket.Database] and imported local content stay.
 */
internal suspend fun clearStorageBucket(
    bucket: StorageBucket,
    clearImages: suspend () -> Unit,
    clearNovelCache: suspend () -> Unit,
    clearMangaCache: suspend () -> Unit,
    clearMangaTranslations: suspend () -> Unit = {},
    clearVideo: suspend () -> Unit,
    clearImageLoader: suspend () -> Unit = {},
) {
    when (bucket) {
        StorageBucket.Images -> {
            clearImages()
            clearImageLoader()
        }
        StorageBucket.NovelCache -> clearNovelCache()
        StorageBucket.MangaCache -> clearMangaCache()
        StorageBucket.MangaTranslations -> clearMangaTranslations()
        StorageBucket.OfflineVideo -> clearVideo()
        StorageBucket.Database -> Unit
    }
}

/** Missing cache files are a no-op; an existing file that refuses to go is an error. */
internal fun deleteCacheFileOrThrow(path: String) {
    val file = File(path)
    if (file.exists() && !file.delete()) {
        throw IOException("cache file could not be deleted")
    }
}

private fun fileSizeOrNull(path: String): Long? =
    runCatching { File(path).takeIf { it.isFile }?.length() }.getOrNull()

/**
 * Sum of the real files under a cache directory; a missing dir counts as 0.
 * Coil's journal/bookkeeping files stay out: after DiskCache.clear() only the
 * journal remains, and it must not keep Images clearable with nothing to free.
 */
internal fun directoryBytes(dir: File?): Long = runCatching {
    if (dir == null || !dir.isDirectory) return@runCatching 0L
    dir.walkTopDown()
        .filter { it.isFile && it.name !in ImageCacheJournalFiles }
        .sumOf { it.length() }
}.getOrDefault(0L)

private val ImageCacheJournalFiles = setOf("journal", "journal.tmp", "journal.bkp")

private fun fileBytes(file: File): Long =
    runCatching { if (file.isFile) file.length() else 0L }.getOrDefault(0L)

/** Media3 cache spans only; the db index and uid marker are not content. */
private fun videoCacheBytes(file: File): Long = runCatching {
    if (!file.exists()) return@runCatching 0L
    file.walkTopDown()
        .filter { it.isFile && it.extension.equals("exo", ignoreCase = true) }
        .sumOf { it.length() }
}.getOrDefault(0L)
