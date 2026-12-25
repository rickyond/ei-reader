package dev.eireader.app.features.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SheetSection
import dev.eireader.uikit.EiSelectionPlate
import dev.eireader.app.features.library.domain.Shelf
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpinner

// Bottom action bar shown while the library is in selection mode. Same
// EiSelectionPlate container as the chapter-list SelectionBar; busy shows a
// spinner next to the count and disables every submit action, while close
// stays live so the user can always leave selection mode.
@Composable
fun LibrarySelectionBar(
    selectedCount: Int,
    visibleCount: Int,
    busy: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onMove: () -> Unit,
    onMarkRead: () -> Unit,
    onMarkUnread: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    val allSelected = visibleCount > 0 && selectedCount >= visibleCount
    val actionsEnabled = !busy && selectedCount > 0
    EiSelectionPlate(
        modifier = modifier,
        header = {
            EiIconButton(
                icon = Icons.Filled.Close,
                contentDescription = stringResource(R.string.lib_selection_close),
                tint = MaterialTheme.colorScheme.onSurface,
                iconSize = EiSize.IconCompact,
                onClick = onClose,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.plural_selected_books,
                    selectedCount,
                    selectedCount,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (busy) {
                EiSpinner(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            EiButton(style = EiButtonStyle.Text, onClick = onSelectAll, enabled = !busy && !allSelected && visibleCount > 0) {
                Text(text = stringResource(R.string.lib_select_all))
            }
            EiButton(style = EiButtonStyle.Text, onClick = onClear, enabled = !busy && selectedCount > 0) {
                Text(text = stringResource(R.string.lib_clear_selection))
            }
        },
        actions = {
            EiCompactButton(
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                label = stringResource(R.string.lib_bulk_move),
                ink = extra.accent,
                enabled = actionsEnabled,
                onClick = onMove,
            )
            EiCompactButton(
                icon = Icons.Filled.Delete,
                label = stringResource(R.string.lib_bulk_delete),
                ink = MaterialTheme.colorScheme.error,
                enabled = actionsEnabled,
                onClick = onDelete,
            )
            EiCompactButton(
                icon = Icons.Filled.CheckCircle,
                label = stringResource(R.string.lib_bulk_mark_read),
                ink = extra.accent,
                enabled = actionsEnabled,
                onClick = onMarkRead,
            )
            EiCompactButton(
                icon = Icons.Filled.RemoveCircleOutline,
                label = stringResource(R.string.lib_bulk_mark_unread),
                ink = extra.accent,
                enabled = actionsEnabled,
                onClick = onMarkUnread,
            )
        },
    )
}

// Delete confirmation: the destructive semantics are explicit (app data and
// downloaded files go, the source document stays).
@Composable
fun BulkDeleteSheet(
    selectedCount: Int,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppBottomSheet(
        title = stringResource(
            if (selectedCount == 1) {
                R.string.lib_delete_book_title
            } else {
                R.string.lib_bulk_delete_title
            },
        ),
        description = pluralStringResource(
            R.plurals.plural_bulk_delete_desc,
            selectedCount,
            selectedCount,
        ),
        onClose = onClose,
        closeLabel = stringResource(R.string.lib_cancel),
        doneLabel = stringResource(R.string.lib_bulk_delete),
        doneDanger = true,
        onDone = onConfirm,
    ) {
        // The description carries the whole warning; keep the sheet glanceable.
    }
}

// Shelf picker for a bulk move. Every shelf stays available, including the
// system Reading/Completed rows; nothing here can delete a shelf.
@Composable
fun BulkMoveShelfSheet(
    shelves: List<Shelf>,
    selectedCount: Int,
    onClose: () -> Unit,
    onPick: (String) -> Unit,
) {
    AppBottomSheet(
        title = stringResource(R.string.lib_move_title),
        description = pluralStringResource(
            R.plurals.plural_bulk_move_desc,
            selectedCount,
            selectedCount,
        ),
        onClose = onClose,
        closeLabel = stringResource(R.string.lib_cancel),
    ) {
        SheetSection(title = stringResource(R.string.lib_move_title)) {
            shelves.forEach { shelf ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(shelf.id) }
                        .padding(vertical = EiSpace.M),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = shelfLabel(shelf),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (shelf.isSystemShelf()) {
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.lib_move_system),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalEiExtraColors.current.muted,
                        )
                    }
                }
            }
        }
    }
}

// Per-book quick actions, opened from a long-press outside selection mode.
// Selection mode stays one tap away through the Select row.
@Composable
fun LibraryBookActionsSheet(
    title: String,
    description: String,
    finished: Boolean,
    onClose: () -> Unit,
    onToggleRead: () -> Unit,
    onMove: () -> Unit,
    onRefreshCover: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onContinue: (() -> Unit)? = null,
    updatesMuted: Boolean = false,
    onToggleUpdatesMute: (() -> Unit)? = null,
) {
    AppBottomSheet(
        title = title,
        description = description,
        onClose = onClose,
        closeLabel = stringResource(R.string.lib_cancel),
    ) {
        if (onContinue != null) {
            BookActionRow(
                icon = Icons.Filled.PlayArrow,
                label = stringResource(R.string.lib_action_continue),
                onClick = onContinue,
            )
        }
        BookActionRow(
            icon = if (finished) Icons.Filled.RemoveCircleOutline else Icons.Filled.CheckCircle,
            label = stringResource(
                if (finished) R.string.lib_bulk_mark_unread else R.string.lib_bulk_mark_read,
            ),
            onClick = onToggleRead,
        )
        BookActionRow(
            icon = Icons.AutoMirrored.Filled.DriveFileMove,
            label = stringResource(R.string.lib_bulk_move),
            onClick = onMove,
        )
        BookActionRow(
            icon = Icons.Filled.Refresh,
            label = stringResource(R.string.lib_action_refresh_cover),
            onClick = onRefreshCover,
        )
        if (onToggleUpdatesMute != null) {
            BookActionRow(
                icon = if (updatesMuted) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                label = stringResource(
                    if (updatesMuted) {
                        R.string.lib_action_unmute_updates
                    } else {
                        R.string.lib_action_mute_updates
                    },
                ),
                onClick = onToggleUpdatesMute,
            )
        }
        BookActionRow(
            icon = Icons.Filled.SelectAll,
            label = stringResource(R.string.book_btn_select),
            onClick = onSelect,
        )
        BookActionRow(
            icon = Icons.Filled.Delete,
            label = stringResource(R.string.lib_bulk_delete),
            tint = MaterialTheme.colorScheme.error,
            onClick = onDelete,
        )
    }
}

@Composable
private fun BookActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = EiSpace.M),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(EiSize.IconCompact),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
