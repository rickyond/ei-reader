package dev.eireader.app.features.library.ui

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.SheetSection
import dev.eireader.app.features.library.data.PickedImportFile
import dev.eireader.app.features.library.data.ImportFailureReason
import dev.eireader.app.features.library.data.ImportProgress
import dev.eireader.uikit.CardProgressBar
import dev.eireader.uikit.EiSpinner
import kotlin.math.roundToInt

// Picked-file handoff: the real SAF Uri plus the display name/format. The
// importer copies the bytes by sha; the Uri is only stored for diagnostics.
fun formatForFileName(fileName: String): String = when (
    fileName.substringAfterLast(".", "").lowercase()
) {
    "fb2" -> "FB2"
    "txt" -> "TXT"
    "cbz", "cbr", "zip" -> "CBZ"
    "pdf" -> "PDF"
    else -> "EPUB"
}

fun displayNameOf(context: Context, uri: Uri): String? {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            return cursor.getString(0)
        }
    }
    return null
}

private const val BYTES_PER_MB = 1024L * 1024L

// Ceiling so a file just over a limit never rounds down to the limit itself.
private fun megabytes(bytes: Long): Long = (bytes + BYTES_PER_MB - 1) / BYTES_PER_MB

/** "N added, M failed" for a batch that did both. */
internal fun mixedImportText(resources: Resources, added: Int, failed: Int): String =
    resources.getString(
        R.string.import_result_mixed_fmt,
        resources.getString(R.string.import_added_count_fmt, added),
        resources.getString(R.string.import_failed_count_fmt, failed),
    )

/** One mapping for every surface that reports an import failure. */
internal fun importFailureText(resources: Resources, reason: ImportFailureReason): String =
    when (reason) {
        is ImportFailureReason.SizeLimit -> resources.getString(
            R.string.import_err_too_large_fmt,
            megabytes(reason.actualBytes),
            megabytes(reason.limitBytes),
        )
        is ImportFailureReason.InsufficientSpace -> resources.getString(
            R.string.import_err_no_space_fmt,
            megabytes(reason.requiredBytes),
        )
        ImportFailureReason.Drm -> resources.getString(R.string.import_err_drm)
        ImportFailureReason.BadArchive -> resources.getString(R.string.import_err_bad_archive)
    }

// Import flow: one SAF picker, single or multi. One picked file goes to the
// single callback; several go to the batch callback. The importer itself
// decides the local source by extension.
@Composable
fun ImportSheet(
    onClose: () -> Unit,
    onImport: (PickedImportFile) -> Unit,
    onImportUris: (List<PickedImportFile>) -> Unit,
    // The caller owns the import coroutine; while it runs the sheet shows a
    // blocking progress state, cannot be dismissed and the picker is inert.
    busy: Boolean = false,
    // Determinate bar for multi-book imports; single files keep the spinner.
    progress: ImportProgress? = null,
    // Library passes this to offer a one-shot folder scan; Finder keeps its
    // own managed folders and leaves it null.
    onFolderPicked: ((String) -> Unit)? = null,
    folderBusy: Boolean = false,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        val picked = uris.mapNotNull { uri ->
            val name = displayNameOf(context, uri) ?: uri.lastPathSegment ?: uri.toString()
            PickedImportFile(
                uri = uri.toString(),
                fileName = name,
                format = formatForFileName(name),
            )
        }
        when {
            picked.size == 1 -> onImport(picked.single())
            picked.isNotEmpty() -> onImportUris(picked)
        }
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) onFolderPicked?.invoke(uri.toString())
    }

    // The scan runs inside this sheet too: Back/scrim/swipe and the footer
    // Close must not hide it mid-scan, or the finished scan would pop the
    // folder sheet the user already closed.
    val locked = busy || folderBusy
    AppBottomSheet(
        title = stringResource(R.string.import_title),
        description = stringResource(R.string.import_desc),
        onClose = { if (!locked) onClose() },
        onDismissAttempt = { locked },
        closeEnabled = !busy && !folderBusy,
    ) {
        SheetSection(title = stringResource(R.string.import_from_storage), collapsible = false) {
            val multiProgress = progress?.takeIf { busy && it.total > 1 }
            if (busy) {
                if (multiProgress != null) {
                    ImportProgressBlock(multiProgress)
                } else Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = EiSpace.Xl),
                ) {
                    EiSpinner(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.loading_importing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                EiActionRow(
                    icon = Icons.Filled.Upload,
                    title = stringResource(R.string.import_choose),
                    subtitle = stringResource(R.string.import_multi),
                    onClick = {
                        picker.launch(
                            arrayOf(
                                "application/epub+zip",
                                "text/plain",
                                "text/xml",
                                "application/x-fictionbook+xml",
                                "application/x-cbz",
                                "application/pdf",
                                "application/x-pdf",
                                "application/zip",
                            ),
                        )
                    },
                )
                if (onFolderPicked != null) {
                    EiRowDivider()
                    EiActionRow(
                        icon = Icons.Filled.FolderOpen,
                        title = stringResource(
                            if (folderBusy) {
                                R.string.import_folder_scanning
                            } else {
                                R.string.import_folder_choose
                            },
                        ),
                        subtitle = stringResource(R.string.import_folder_hint),
                        onClick = { folderPicker.launch(null) },
                        enabled = !folderBusy,
                        trailing = if (folderBusy) {
                            {
                                EiSpinner(
                                    strokeWidth = 2.dp,
                                    color = LocalEiExtraColors.current.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

// Shared determinate progress row for multi-book imports (picker and folder
// sheets): "Importing 2 of 5…" + percentage above the accent bar.
@Composable
internal fun ImportProgressBlock(
    progress: ImportProgress,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.import_progress_fmt, progress.done, progress.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(progress.fraction * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = extra.muted,
            )
        }
        CardProgressBar(fraction = progress.fraction, height = 6.dp)
    }
}
