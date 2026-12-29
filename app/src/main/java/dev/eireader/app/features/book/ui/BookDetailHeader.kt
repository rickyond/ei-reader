package dev.eireader.app.features.book.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.library.domain.Shelf
import dev.eireader.app.features.library.ui.shelfLabel
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiDropdownMenu
import dev.eireader.uikit.EiDropdownMenuItem
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSourceChip
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTag
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.compactTouchTarget
import dev.eireader.uikit.isLargeText

// Book header card: cover left, texts right, the shelf chip pinned to the
// bottom of the text column, then a hairline and the genre/tag pool — one
// plate instead of three loose blocks (card + shelf row + chip strip). The
// title is tap → global search, long-press → copy to the clipboard.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AnnounceCard(
    book: BookDetails,
    title: String,
    translatedStatus: String? = null,
    // Genre chips to show; FULL mode swaps in its translated list.
    genres: List<String> = book.genres,
    shelves: List<Shelf>,
    shelvesLoading: Boolean,
    onShelfClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onCoverRetry: suspend () -> String?,
    onOpenSource: () -> Unit,
    onToggleLibrary: () -> Unit,
    membershipPending: Boolean,
    // An OPDS entry is not a library row yet: no shelf, no membership toggle,
    // and the chip names the catalogue instead of a plugin.
    catalogEntry: Boolean = false,
    onOpenCatalog: () -> Unit = {},
    hasCustomCover: Boolean = false,
    onChangeCover: () -> Unit = {},
    onResetCover: () -> Unit = {},
    onReloadChapters: () -> Unit = {},
) {
    val extra = LocalEiExtraColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val resources = LocalResources.current
    val largeText = isLargeText()
    val fontScale = LocalDensity.current.fontScale
    var titleExpanded by rememberSaveable(title, fontScale) { mutableStateOf(false) }
    var titleOverflow by remember(title, fontScale) { mutableStateOf(false) }
    val shelf = if (shelvesLoading) {
        stringResource(R.string.book_stat_unknown)
    } else {
        val known = shelves.firstOrNull { it.id == book.shelfId }
        if (known == null) shelfLabel(book.shelfId, shelves) else shelfLabel(known)
    }
    // Source text wins over any invented label; FULL mode swaps in its
    // translation. No status and no update date leaves the row hidden.
    val shownStatus = translatedStatus?.trim()?.takeIf { it.isNotEmpty() }
        ?: book.status?.trim()?.takeIf { it.isNotEmpty() }
    val status = listOfNotNull(
        shownStatus,
        book.updatedLabel.trim().takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
    val pluginLabel = stringResource(R.string.book_plugin)
    EiCard {
        Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.M)) {
            BookCover(
                title = title,
                coverUrl = book.coverUrl,
                hasUpdateDot = false,
                modifier = Modifier
                    .width(EiSize.DetailCoverWidth)
                    .height(EiSize.DetailCoverHeight),
                corner = EiRadius.Cover,
                onRetry = onCoverRetry,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EiSourceChip(
                        text = if (book.installId.startsWith("opds:") || book.originCatalogUrl != null) {
                            book.source
                        } else {
                            "${book.source} · $pluginLabel"
                        },
                        onClick = if (catalogEntry) onOpenCatalog else onOpenSource,
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.align(Alignment.Top)) {
                        // Default 48dp touch slot (40dp visual plate); never
                        // shrink the clickable box to the 32dp plate size.
                        EiIconButton(
                            icon = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.book_menu_more),
                            onClickLabel = stringResource(R.string.book_menu_open),
                            onClick = { menuExpanded = true },
                        )
                        EiDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            // A catalogue entry is not a library row yet: setting a
                            // cover would add it silently and hit the network.
                            if (!catalogEntry) {
                                EiDropdownMenuItem(
                                    text = { Text(stringResource(R.string.book_action_change_cover)) },
                                    onClick = {
                                        menuExpanded = false
                                        onChangeCover()
                                    },
                                )
                                if (hasCustomCover) {
                                    EiDropdownMenuItem(
                                        text = { Text(stringResource(R.string.book_action_reset_cover)) },
                                        onClick = {
                                            menuExpanded = false
                                            onResetCover()
                                        },
                                    )
                                }
                            }
                            if (book.sourceUrl.isNotBlank() &&
                                !book.bookUrl.startsWith("local")
                            ) {
                                EiDropdownMenuItem(
                                    text = { Text(stringResource(R.string.book_action_copy_link)) },
                                    onClick = {
                                        menuExpanded = false
                                        clipboard.setText(AnnotatedString(book.sourceUrl))
                                        bookToast(
                                            context,
                                            resources.getString(R.string.st_copied),
                                        )
                                    },
                                )
                            }
                            // The one explicit full reparse entry on the page; the
                            // chapter header refresh stays the normal path.
                            EiDropdownMenuItem(
                                text = { Text(stringResource(R.string.book_action_reload_chapters)) },
                                onClick = {
                                    menuExpanded = false
                                    onReloadChapters()
                                },
                            )
                        }
                    }
                }
                // Long-press copies the source title: with translation on, the
                // rendered one is the translation and is useless for searching
                // the source.
                val originalTitle = book.title.trim()
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (titleExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout ->
                        if (!titleExpanded && layout.hasVisualOverflow) titleOverflow = true
                    },
                    modifier = Modifier.combinedClickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.book_title_action_search),
                        onLongClickLabel = stringResource(R.string.book_title_action_copy),
                        onClick = { onOpenSearch() },
                        onLongClick = {
                            clipboard.setText(
                                AnnotatedString(originalTitle.ifEmpty { title.trim() }),
                            )
                            bookToast(
                                context,
                                resources.getString(R.string.book_title_copied),
                            )
                        },
                    ).defaultMinSize(minHeight = EiSize.Touch),
                )
                if (originalTitle.isNotEmpty() &&
                    !originalTitle.equals(title.trim(), ignoreCase = true)
                ) {
                    // The source title under the translation, the way readers
                    // show it when the metadata came from a translation.
                    Text(
                        text = originalTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (titleOverflow || titleExpanded) {
                    Text(
                        text = stringResource(
                            if (titleExpanded) {
                                R.string.book_title_collapse
                            } else {
                                R.string.book_title_show_full
                            },
                        ),
                        style = EiCardType.Meta,
                        color = extra.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(EiRadius.Split))
                            .clickable(
                                role = Role.Button,
                                onClick = { titleExpanded = !titleExpanded },
                            )
                            .compactTouchTarget(EiSize.Touch)
                            .padding(vertical = EiSpace.Xxs),
                    )
                }
                Spacer(modifier = Modifier.height(EiSpace.Xs))
                val author = book.author.trim()
                if (author.isNotEmpty() && !author.equals("Unknown", ignoreCase = true)) {
                    Text(
                        text = stringResource(R.string.book_by_author_fmt, author),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (status.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(extra.accent),
                        )
                        Text(
                            text = status,
                            style = EiCardType.Meta,
                            color = extra.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        val shownGenres = genres.distinct()
        if (shownGenres.isNotEmpty()) {
            Spacer(modifier = Modifier.height(EiSpace.M))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(EiSpace.S))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                // Translated names can collide even when the sources differ:
                // distinct keeps the LazyRow item keys unique.
                items(shownGenres, key = { it }) { genre -> EiTag(label = genre) }
            }
        }
        if (!catalogEntry) {
            Spacer(modifier = Modifier.height(EiSpace.M))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(EiSpace.S))
            val shelfButton: @Composable (Modifier) -> Unit = { modifier ->
                EiCompactButton(
                    icon = Icons.Filled.DriveFileMove,
                    label = shelf,
                    enabled = book.inLibrary,
                    onClick = onShelfClick,
                    onClickLabel = stringResource(R.string.book_shelf_action),
                    modifier = modifier,
                    trailing = {
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            tint = if (book.inLibrary) extra.accent else extra.muted,
                            modifier = Modifier.size(EiSize.IconSmall),
                        )
                    },
                )
            }
            val libraryButton: @Composable (Modifier) -> Unit = { modifier ->
                EiCompactButton(
                    icon = if (book.inLibrary) {
                        Icons.Filled.BookmarkAdded
                    } else {
                        Icons.Filled.BookmarkBorder
                    },
                    label = stringResource(
                        if (book.inLibrary) {
                            R.string.book_cd_in_library
                        } else {
                            R.string.book_cd_add_library
                        },
                    ),
                    selected = book.inLibrary,
                    busy = membershipPending,
                    busyDescription = stringResource(R.string.book_library_pending),
                    onClick = onToggleLibrary,
                    modifier = modifier,
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (largeText || maxWidth < EiSize.NarrowContent) {
                    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        shelfButton(Modifier.fillMaxWidth())
                        libraryButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        shelfButton(Modifier.weight(1f))
                        libraryButton(Modifier.weight(1f))
                    }
                }
            }
        }

    }
}

internal fun shelfLabel(shelfId: String, shelves: List<Shelf>): String =
    shelves.firstOrNull { it.id == shelfId }?.label ?: shelfId
