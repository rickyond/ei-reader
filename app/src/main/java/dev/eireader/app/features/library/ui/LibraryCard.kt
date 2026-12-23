package dev.eireader.app.features.library.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.design.components.toPreset
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.LibraryBook
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiBookCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiContentKind
import dev.eireader.uikit.EiMembershipBadge
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.ratingText

// One adapter over the shared EiBookCard renderer. The public signature is
// kept for every existing caller; compactInfo turns the card into the plugin
// catalog presentation (no type/source/chapters), membership adds the NoveLA
// bookmark. The cover's own retry tile is the only error affordance here.
@Composable
fun LibraryCard(
    book: LibraryBook,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    style: CardStyle = CardStyle.Mat,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onRetry: (suspend () -> String?)? = null,
    reloadKey: Any? = null,
    onLongPress: () -> Unit = {},
    badge: String? = null,
    showTypeChip: Boolean = true,
    compactInfo: Boolean = false,
    membership: EiMembershipBadge? = null,
    // Optional line under the card (e.g. dashboard history time-left estimate).
    footer: (@Composable () -> Unit)? = null,
) {
    val catalog = compactInfo
    val locale = LocalEiLocale.current
    val kind = if (showTypeChip && !catalog) book.contentType.toEiKind() else null
    // Card progress is the finished-chapter count, never the saved position.
    val showProgress = !catalog && AppSettings.libraryCardProgress
    val read = if (showProgress) book.readChapters else null
    val total = if (showProgress) book.totalChapters else null
    val downloadedLabel: (@Composable () -> Unit)? =
        if (AppSettings.libraryCardDownloaded && book.hasDownloaded) {
            {
                Text(
                    text = stringResource(R.string.lib_smart_downloaded),
                    maxLines = 1,
                    style = EiCardType.Meta,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        } else {
            null
        }
    val cardFooter: (@Composable () -> Unit)? = when {
        footer == null -> downloadedLabel
        downloadedLabel == null -> footer
        else -> {
            {
                Column {
                    footer()
                    downloadedLabel()
                }
            }
        }
    }
    val effectiveMembership = membership
        ?: if (!badge.isNullOrBlank()) EiMembershipBadge(sameSource = true, sourceCount = 1) else null
    val membershipDescription = effectiveMembership?.let {
        when {
            it.sourceCount > 1 -> stringResource(
                R.string.lib_membership_count_fmt,
                it.sourceCount,
            )
            it.sameSource -> stringResource(R.string.lib_membership_same)
            else -> stringResource(R.string.lib_membership_other)
        }
    }.orEmpty()
    EiBookCard(
        preset = style.toPreset(),
        title = book.displayTitle(),
        modifier = modifier,
        source = if (catalog || !AppSettings.libraryCardSource) null else book.sourceLabel,
        rating = ratingText(book.rating, locale),
        readChapters = read,
        totalChapters = total,
        newChapters = if (catalog) 0 else book.newChapters,
        progressDescription = if (read != null && total != null) {
            stringResource(R.string.card_progress_cd_fmt, read.coerceIn(0, total), total)
        } else {
            ""
        },
        kind = kind,
        membership = effectiveMembership,
        selected = selected,
        selectionMode = selectionMode,
        hasUpdate = book.hasUpdate,
        onClick = onOpen,
        onLongClick = onLongPress,
        membershipDescription = membershipDescription,
        contentTypeDescription = if (kind != null) {
            stringResource(book.contentType.labelRes())
        } else {
            ""
        },
        updateDescription = stringResource(R.string.lib_cd_updated),
        selectionDescription = stringResource(R.string.lib_cd_selected),
        footer = cardFooter,
        cover = {
            BookCover(
                title = book.displayTitle(),
                author = book.author,
                modifier = Modifier.fillMaxSize(),
                coverUrl = book.coverUrl,
                corner = EiRadius.Cover,
                // Remote art already carries the title; keep the initial
                // only for a genuinely empty cover, never over loaded art.
                showInitial = book.coverUrl.isNullOrBlank(),
                onRetry = onRetry,
                reloadKey = reloadKey,
            )
        },
    )
}

private fun ContentType.toEiKind(): EiContentKind = when (this) {
    ContentType.Novel -> EiContentKind.Novel
    ContentType.Manga -> EiContentKind.Manga
    ContentType.Video -> EiContentKind.Video
    ContentType.Audio -> EiContentKind.Audio
}

@StringRes
private fun ContentType.labelRes(): Int = when (this) {
    ContentType.Novel -> R.string.type_novel
    ContentType.Manga -> R.string.type_manga
    ContentType.Video -> R.string.type_video
    ContentType.Audio -> R.string.type_audio
}

private fun LibraryBook.displayTitle(): String =
    translatedTitle?.takeIf { it.isNotBlank() } ?: title
