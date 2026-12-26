package dev.eireader.app.features.reader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Keeps picked reader art inside app storage so a revoked picker grant or a
// restart cannot break it. Both folders are flat and private to the app.
class ReaderAssetStore(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val backgroundDir = File(context.applicationContext.filesDir, "reader/backgrounds")
    private val fontDir = File(context.applicationContext.filesDir, "reader/fonts")

    data class StoredAsset(val path: String, val displayName: String)

    suspend fun importBackground(uri: Uri, previousPath: String? = null): StoredAsset? =
        importPicked(uri, backgroundDir, "background", previousPath) { backgroundExtension(uri) }

    suspend fun importFont(uri: Uri, previousPath: String? = null): StoredAsset? =
        importPicked(uri, fontDir, "font", previousPath) { fontExtension(uri) }

    fun deleteBackground(path: String?) {
        deleteOwned(backgroundDir, path)
    }

    fun deleteFont(path: String?) {
        deleteOwned(fontDir, path)
    }

    private suspend fun importPicked(
        uri: Uri,
        directory: File,
        prefix: String,
        previousPath: String?,
        extension: () -> String?,
    ): StoredAsset? {
        var created: StoredAsset? = null
        val asset = try {
            withContext(Dispatchers.IO) {
                val ext = extension() ?: return@withContext null
                val displayName = queryDisplayName(uri)
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "asset"
                copyPickedAsset(directory, prefix, displayName, ext) {
                    resolver.openInputStream(uri)
                }?.also {
                    created = it
                    deleteOwned(directory, previousPath)
                }
            }
        } catch (e: CancellationException) {
            // withContext drops the result if the caller was cancelled after
            // the rename; delete the new file so no untracked asset leaks.
            created?.let { asset ->
                withContext(NonCancellable + Dispatchers.IO) {
                    deleteOwned(directory, asset.path)
                }
            }
            throw e
        }
        return asset
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()

    private fun backgroundExtension(uri: Uri): String? {
        val nameExtension = extensionOf(queryDisplayName(uri))
        if (nameExtension in ImageExtensions) return nameExtension
        return when (resolver.getType(uri).orEmpty().lowercase(Locale.US)) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/bmp" -> "bmp"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            else -> null
        }
    }

    private fun fontExtension(uri: Uri): String? {
        val nameExtension = extensionOf(queryDisplayName(uri))
        if (nameExtension == "ttf" || nameExtension == "otf") return nameExtension
        val mime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
        return when {
            "otf" in mime || "opentype" in mime -> "otf"
            "ttf" in mime || "sfnt" in mime -> "ttf"
            else -> null
        }
    }

    private fun extensionOf(name: String?): String? =
        name?.substringAfterLast('.', "")?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }

    private fun deleteOwned(directory: File, path: String?) {
        val file = path?.let(::File) ?: return
        runCatching {
            if (file.canonicalFile.parentFile == directory.canonicalFile) file.delete()
        }
    }

    private companion object {
        val ImageExtensions = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif",
        )
    }
}

private const val AssetCopyBufferBytes = 64 * 1024

// Copies one picked URI into a private file. Each chunk checks cancellation so
// leaving the screen aborts a large copy; the temp/target files are removed
// unless the copy finished and can be handed back to the caller.
internal suspend fun copyPickedAsset(
    directory: File,
    prefix: String,
    displayName: String,
    extension: String,
    openInput: () -> InputStream?,
): ReaderAssetStore.StoredAsset? {
    var temp: File? = null
    var target: File? = null
    var completed = false
    return try {
        if (!directory.exists() && !directory.mkdirs()) return null
        val targetFile = File(
            directory,
            "$prefix-${UUID.randomUUID().toString().take(8)}-${safeBaseName(displayName)}.$extension",
        )
        target = targetFile
        val tempFile = File(directory, "${targetFile.name}.tmp")
        temp = tempFile
        val input = openInput() ?: return null
        input.use { source ->
            tempFile.outputStream().use { output ->
                val buffer = ByteArray(AssetCopyBufferBytes)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = source.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
            }
        }
        if (tempFile.length() == 0L || !tempFile.renameTo(targetFile)) {
            return null
        }
        completed = true
        ReaderAssetStore.StoredAsset(targetFile.absolutePath, displayName)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    } finally {
        temp?.takeIf { it.exists() }?.delete()
        if (!completed) target?.takeIf { it.exists() }?.delete()
    }
}

private fun safeBaseName(displayName: String): String =
    displayName
        .substringBeforeLast('.', displayName)
        .replace(Regex("[^A-Za-z0-9_-]+"), "_")
        .trim('_')
        .take(48)
        .ifBlank { "asset" }
