package dev.eireader.app.features.migration.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.design.components.CatalogTile
import dev.eireader.app.design.components.PluginAvatar
import dev.eireader.app.design.components.SelectionBadge
import dev.eireader.app.design.components.BookCover
import dev.eireader.app.design.components.toEiBadge
import dev.eireader.app.features.finder.domain.CatalogBook
import dev.eireader.app.features.finder.domain.CatalogSource
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.LibraryBook
import dev.eireader.app.features.library.ui.LibraryCard
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.migration.domain.MigrationCandidateBook
import dev.eireader.app.features.migration.domain.MigrationHistoryGroup
import dev.eireader.app.features.migration.domain.MigrationLibraryLayout
import dev.eireader.app.features.migration.domain.MigrationSearchHit
import dev.eireader.app.features.migration.domain.MigrationSearchResult
import dev.eireader.app.features.migration.domain.MigrationTargetDetails
import dev.eireader.app.features.migration.domain.groupMigrationHits
import dev.eireader.app.features.migration.domain.migrationDisplayStatus
import dev.eireader.app.features.migration.domain.migrationErrorMessage
import dev.eireader.app.features.migration.domain.migrationLanguageLabel
import dev.eireader.app.features.migration.domain.migrationLibraryLayout
import dev.eireader.data.library.BookMigrationEntity
import dev.eireader.data.library.migration.BookMigrationOptions
import dev.eireader.data.library.migration.BookMigrationPlan
import dev.eireader.data.library.migration.BookMigrationResult
import dev.eireader.uikit.CardProgressBar
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiRoundIconButton
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiIconButton

sealed interface MigrationSearchUi {
    data object Idle : MigrationSearchUi

    // Partial results: every source answer lands here as it arrives, so the
    // list grows while the rest of the sources are still searching.
    data class Searching(
        val hits: List<MigrationSearchHit> = emptyList(),
        val done: Int = 0,
        val total: Int = 0,
        val failedSources: List<String> = emptyList(),
    ) : MigrationSearchUi

    data class Ready(val result: MigrationSearchResult) : MigrationSearchUi
    data class Failed(val message: String) : MigrationSearchUi
}

sealed interface MigrationRunUi {
    data object Idle : MigrationRunUi
    data class Running(val current: Int, val total: Int, val title: String) : MigrationRunUi
    data class Success(val result: BookMigrationResult) : MigrationRunUi
    data class Failure(val message: String) : MigrationRunUi
    data object Cancelled : MigrationRunUi
}

@Composable
fun MigrationSectionLabel(text: String, preserveCase: Boolean = false) {
    Text(
        // Plugin names keep their own casing: uppercasing a source name reads
        // as shouting and is not a section label the app owns.
        text = if (preserveCase) text else text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalEiExtraColors.current.muted,
        modifier = Modifier.padding(top = EiSpace.M, bottom = EiSpace.Xs),
    )
}

// === Book cards ===
fun MigrationCandidateBook.asLibraryBook(): LibraryBook = LibraryBook(
    bookUrl = bookUrl,
    title = title,
    source = sourceName,
    author = author,
    rating = rating,
    contentType = runCatching { ContentType.valueOf(contentType) }
        .getOrDefault(ContentType.Novel),
    totalChapters = chapterCount,
    readChapters = readChapters.coerceIn(0, chapterCount),
    hasUpdate = hasUpdate,
    shelfId = shelfId,
    genres = emptyList(),
    lastReadRank = 0,
    lastUpdateRank = 0,
    addedRank = 0,
    lastReadLabel = "",
    continueLabel = "",
    coverUrl = coverUrl,
)

// Migration library surface follows the Library screen exactly: list -> C
// full-width rows; grid -> A/B/D in gridColumns (2..6); Horizontal in grid
// falls back to full-width rows too. No CatalogTile on library candidates.
@Composable
fun MigrationLibraryCards(
    books: List<MigrationCandidateBook>,
    selectedUrls: Set<String>,
    selectionMode: Boolean,
    onBook: (MigrationCandidateBook) -> Unit,
    onBookLongPress: ((MigrationCandidateBook) -> Unit)? = null,
) {
    // Reading the settings here makes both tabs re-layout the moment the
    // library filter sheet (or Settings -> Library) changes them.
    val fontScale = LocalDensity.current.fontScale
    val columns = if (fontScale >= 1.3f) 2 else AppSettings.gridColumns
    val layout: MigrationLibraryLayout = migrationLibraryLayout(
        listLayout = AppSettings.listLayout,
        gridColumns = columns,
        cardStyle = AppSettings.cardStyle,
    )
    val longPress = onBookLongPress ?: onBook
    if (layout.rows) {
        Column(verticalArrangement = Arrangement.spacedBy(EiSpace.CardGap)) {
            books.forEach { book ->
                MigrationBookCard(
                    book = book,
                    style = CardStyle.Horizontal,
                    selected = selectionMode && book.bookUrl in selectedUrls,
                    selectionMode = selectionMode,
                    onBook = onBook,
                    onLongPress = longPress,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(EiSpace.CardGap)) {
            books.chunked(layout.columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.CardGap),
                ) {
                    row.forEach { book ->
                        MigrationBookCard(
                            book = book,
                            style = layout.style,
                            selected = selectionMode && book.bookUrl in selectedUrls,
                            selectionMode = selectionMode,
                            onBook = onBook,
                            onLongPress = longPress,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(layout.columns - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// LibraryCard keeps its own selection overlay for the library's long-press
// mode. Migration uses the shared SelectionBadge instead so the checked state
// reads the same as source rows and result tiles.
@Composable
private fun MigrationBookCard(
    book: MigrationCandidateBook,
    style: CardStyle,
    selected: Boolean,
    selectionMode: Boolean,
    onBook: (MigrationCandidateBook) -> Unit,
    onLongPress: (MigrationCandidateBook) -> Unit = onBook,
    modifier: Modifier,
) {
    LibraryCard(
        book = book.asLibraryBook(),
        style = style,
        selected = selected,
        selectionMode = selectionMode,
        onOpen = { onBook(book) },
        onLongPress = { onLongPress(book) },
        modifier = modifier.fillMaxWidth(),
    )
}

// === Source rows ===
// One target source: accent icon tile, name, live library count, and the
// shared selection badge that decides whether the next search includes it.
@Composable
fun MigrationSourceRow(
    source: CatalogSource,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .defaultMinSize(minHeight = EiSize.Row)
            .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        PluginAvatar(name = source.name, iconUrl = source.iconUrl)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.migration_source_meta_fmt,
                    migrationLanguageLabel(source.language, LocalEiLocale.current),
                    source.libraryCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SelectionBadge(selected = selected)
    }
}

// === Search results (sheet) ===
// The book sheet keeps the flat source label + result grid of global search:
// no nested shadowed section card inside the sheet surface.
@Composable
fun MigrationGroupedResults(
    state: MigrationSearchUi,
    selectedBookUrl: String?,
    onSelect: (MigrationSearchHit) -> Unit,
    onRetry: () -> Unit,
) {
    when (state) {
        MigrationSearchUi.Idle -> Unit
        is MigrationSearchUi.Searching -> {
            MigrationLoadingRow(
                stringResource(
                    R.string.migration_search_progress_fmt,
                    state.done,
                    state.total,
                ),
            )
            MigrationFlatHitGroups(
                hits = state.hits,
                selectedBookUrl = selectedBookUrl,
                onSelect = onSelect,
            )
            MigrationFlatPartialNotice(state.failedSources)
        }
        is MigrationSearchUi.Failed -> MigrationErrorNotice(
            message = migrationErrorMessage(state.message),
            onRetry = onRetry,
        )
        is MigrationSearchUi.Ready -> {
            val groups = groupMigrationHits(state.result.hits)
            if (groups.isEmpty()) {
                MigrationEmptyState(stringResource(R.string.migration_search_empty))
                EiButton(style = EiButtonStyle.Text, onClick = onRetry) {
                    Text(stringResource(R.string.migration_retry))
                }
            } else {
                MigrationFlatHitGroups(
                    hits = state.result.hits,
                    selectedBookUrl = selectedBookUrl,
                    onSelect = onSelect,
                )
            }
            MigrationFlatPartialNotice(state.result.failedSources)
        }
    }
}

@Composable
private fun MigrationFlatHitGroups(
    hits: List<MigrationSearchHit>,
    selectedBookUrl: String?,
    onSelect: (MigrationSearchHit) -> Unit,
) {
    groupMigrationHits(hits).forEach { group ->
        MigrationSectionLabel(
            text = stringResource(R.string.source_count_fmt, group.sourceName, group.hits.size),
            preserveCase = true,
        )
        group.hits.forEach { hit ->
            MigrationResultRow(
                hit = hit,
                selected = hit.book.bookUrl == selectedBookUrl,
                onClick = { onSelect(hit) },
            )
        }
    }
}

// Sheet result: a list row, not a tile. Inside a 70% sheet a cover tile shows
// one book per screen band and its on-cover title is shredded; a row keeps the
// full title readable and fits several sources at once.
@Composable
fun MigrationResultRow(
    hit: MigrationSearchHit,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = selected,
                role = Role.RadioButton,
                onValueChange = { onClick() },
            )
            .defaultMinSize(minHeight = EiSize.Row)
            .padding(vertical = EiSpace.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        BookCover(
            title = hit.book.title,
            coverUrl = hit.book.coverUrl,
            corner = EiRadius.Cover,
            modifier = Modifier
                .width(EiSize.ControlCompactLarge)
                .aspectRatio(1f / 1.45f),
            showInitial = false,
            placeholderIcon = Icons.Filled.MenuBook,
        )
        Text(
            text = hit.book.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        SelectionBadge(selected = selected)
    }
}

@Composable
private fun MigrationFlatPartialNotice(failedSources: List<String>) {
    if (failedSources.isEmpty()) return
    Text(
        text = stringResource(
            R.string.migration_search_partial_fmt,
            failedSources.joinToString(", "),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = LocalEiExtraColors.current.muted,
        modifier = Modifier.padding(top = EiSpace.S),
    )
}

// === Target + options ===
// One compact row: the picked book, its verified chapter count and the match
// share on a single meta line, with the transfer options one tap away.
@Composable
fun MigrationTargetCompact(
    details: MigrationTargetDetails,
    plan: BookMigrationPlan,
    onOptions: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        BookCover(
            title = details.title,
            coverUrl = details.target.book.coverUrl,
            corner = EiRadius.Cover,
            modifier = Modifier
                .width(EiSize.ControlCompactLarge)
                .aspectRatio(1f / 1.45f),
            showInitial = false,
            placeholderIcon = Icons.Filled.MenuBook,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = details.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = migrationMatchMeta(details = details, plan = plan),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onOptions != null) {
            EiRoundIconButton(
                icon = Icons.Filled.Tune,
                contentDescription = stringResource(R.string.migration_options_action),
                onClick = onOptions,
            )
        }
    }
    if (plan.chaptersTotal > 0) {
        CardProgressBar(
            fraction = plan.chaptersMatched.toFloat() / plan.chaptersTotal,
            height = EiSpace.Xs,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
    }
}

// "FreeWebNovel · 1647/1647 · 100%": one line instead of a label and three rows.
@Composable
private fun migrationMatchMeta(
    details: MigrationTargetDetails,
    plan: BookMigrationPlan,
): String {
    if (plan.chaptersTotal <= 0) return details.sourceName
    val percent = String.format(
        LocalEiLocale.current,
        "%.1f",
        plan.chaptersMatched.toFloat() / plan.chaptersTotal * 100f,
    )
    return stringResource(
        R.string.migration_target_meta_fmt,
        details.sourceName,
        plan.chaptersMatched,
        plan.chaptersTotal,
        percent,
    )
}

// === Target + options ===
@Composable
fun MigrationTargetCard(
    details: MigrationTargetDetails,
    plan: BookMigrationPlan,
    onOptions: (() -> Unit)? = null,
    onChangeTarget: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    val book = details.target.book
    EiSectionCard(
        title = stringResource(R.string.migration_plan_title),
        description = stringResource(R.string.migration_target_desc),
        contentPadding = PaddingValues(
            start = EiSpace.L,
            end = EiSpace.L,
            top = EiSpace.L,
            bottom = EiSpace.M,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            BookCover(
                title = details.title,
                coverUrl = book.coverUrl,
                corner = EiRadius.Cover,
                modifier = Modifier
                    .width(EiSize.ButtonPrimary)
                    .aspectRatio(2f / 3f),
                showInitial = false,
                placeholderIcon = Icons.Filled.MenuBook,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = details.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.migration_plan_line_chapters,
                        details.chapters.size,
                        details.sourceName,
                        details.chapters.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (book.author.isNotBlank() && !book.author.equals("Unknown", ignoreCase = true)) {
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        MigrationMatchProgress(
            plan = plan,
            modifier = Modifier.padding(top = EiSpace.M),
        )
        // Same chip language as the step header; no text-link button next to
        // a chip, no action hidden in the section title.
        EiChipFlow(
            modifier = Modifier.padding(top = EiSpace.S),
        ) {
            if (onOptions != null) {
                EiFilterChip(
                    selected = false,
                    onClick = onOptions,
                    label = stringResource(R.string.migration_options_action),
                    leadingIcon = Icons.Filled.Tune,
                )
            }
            if (onChangeTarget != null) {
                EiFilterChip(
                    selected = false,
                    onClick = onChangeTarget,
                    label = stringResource(R.string.migration_change_target),
                    leadingIcon = Icons.Filled.SwapHoriz,
                )
            }
        }
    }
}

// Sheet-only flat target summary: still one source of truth for the target
// metadata, but it sits directly on the sheet surface.
@Composable
fun MigrationMatchProgress(
    plan: BookMigrationPlan,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    // A missing chapter list is unknown, not "0 of 0 matched": never print a
    // contradictory count when the target has no chapters to compare.
    if (plan.chaptersTotal <= 0) {
        Text(
            text = stringResource(R.string.migration_no_chapters_to_match),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
            modifier = modifier,
        )
        return
    }
    val fraction = plan.chaptersMatched.toFloat() / plan.chaptersTotal
    // One decimal: 3225/3227 is 99.9%, not a misleading 100%.
    val percent = String.format(LocalEiLocale.current, "%.1f", fraction * 100f)
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.migration_matched_fmt,
                    plan.chaptersMatched,
                    plan.chaptersTotal,
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.migration_percent_fmt, percent),
                style = MaterialTheme.typography.labelLarge,
                color = extra.accent,
            )
        }
        CardProgressBar(
            fraction = fraction,
            height = EiSpace.S,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            modifier = Modifier.padding(top = EiSpace.S),
        )
        Text(
            text = stringResource(
                R.string.migration_unmatched_fmt,
                plan.unmatchedOld.size,
                plan.unmatchedNew.size,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
    }
}

@Composable
fun MigrationOptionsEditor(
    options: BookMigrationOptions,
    onChange: (BookMigrationOptions) -> Unit,
    horizontalPadding: Dp = EiSpace.L,
) {
    Column {
        SettingsSwitchRow(
            title = stringResource(R.string.migration_option_progress),
            subtitle = stringResource(R.string.migration_option_progress_desc),
            checked = options.transferProgress,
            onChange = { onChange(options.copy(transferProgress = it)) },
            horizontalPadding = horizontalPadding,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.migration_option_body),
            subtitle = stringResource(R.string.migration_option_body_desc),
            checked = options.transferBodies,
            onChange = { onChange(options.copy(transferBodies = it)) },
            horizontalPadding = horizontalPadding,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.migration_option_translations),
            subtitle = stringResource(R.string.migration_option_translations_desc),
            checked = options.transferTranslations,
            onChange = { onChange(options.copy(transferTranslations = it)) },
            horizontalPadding = horizontalPadding,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.migration_option_delete_old),
            subtitle = stringResource(
                if (options.deleteOldBook) {
                    R.string.migration_delete_old_hint
                } else {
                    R.string.migration_keep_old_hint
                },
            ),
            checked = options.deleteOldBook,
            onChange = { onChange(options.copy(deleteOldBook = it)) },
            horizontalPadding = horizontalPadding,
        )
    }
}

@Composable
fun MigrationDeleteOldWarning(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .padding(top = EiSpace.Xxs)
                .size(EiSize.Touch / 3),
        )
        Text(
            text = stringResource(R.string.migration_delete_old_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

// === Actions and states ===
@Composable
fun MigrationActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    icon: ImageVector? = null,
    fillWidth: Boolean = true,
) {
    EiButton(
        onClick = onClick,
        enabled = enabled && !busy,
        busy = busy,
        style = EiButtonStyle.Primary,
        leadingIcon = icon,
        busyDescription = label,
        modifier = modifier.then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
    ) {
        Text(text = label)
    }
}

// The one floating primary action: the same 52dp action as a screen button on
// a card plate, so it lifts above the list instead of sitting inline at the
// bottom of the scroll. Callers own visibility/insets; this owns the look.
@Composable
fun MigrationFloatingAction(
    label: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    EiCard(
        modifier = modifier,
        shape = RoundedCornerShape(EiRadius.Plate),
        contentPadding = PaddingValues(EiSpace.Xs),
    ) {
        MigrationActionButton(
            label = label,
            onClick = onClick,
            enabled = enabled,
            busy = busy,
            icon = icon,
            fillWidth = false,
        )
    }
}

@Composable
fun MigrationStateCard(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    loading: Boolean = false,
    errorTone: Boolean = false,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    val tint = if (errorTone) MaterialTheme.colorScheme.error else extra.accent
    EiCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(EiSize.Touch)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
            ) {
                if (loading) {
                    EiSpinner(
                        strokeWidth = EiSpace.Xxs,
                        color = tint,
                        modifier = Modifier.size(EiSize.Touch / 3),
                    )
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(EiSize.Touch / 2),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = EiSpace.M),
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                )
            }
            if (actionLabel != null && onAction != null) {
                MigrationActionButton(
                    label = actionLabel,
                    onClick = onAction,
                    icon = actionIcon,
                    modifier = Modifier.padding(top = EiSpace.M),
                )
            }
        }
    }
}

@Composable
fun MigrationErrorCard(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    MigrationStateCard(
        title = stringResource(R.string.migration_error_title),
        description = message.ifBlank {
            stringResource(R.string.migration_unknown_error)
        },
        icon = Icons.Filled.Warning,
        errorTone = true,
        actionLabel = onRetry?.let { stringResource(R.string.migration_retry) },
        actionIcon = Icons.Filled.Refresh,
        onAction = onRetry,
        modifier = modifier,
    )
}

@Composable
fun MigrationErrorNotice(message: String, onRetry: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.S),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .padding(top = EiSpace.Xxs)
                .size(EiSize.Touch / 3),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.migration_error_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = message.ifBlank {
                    stringResource(R.string.migration_unknown_error)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            if (onRetry != null) {
                EiButton(style = EiButtonStyle.Text, onClick = onRetry) {
                    Text(stringResource(R.string.migration_retry))
                }
            }
        }
    }
}

@Composable
fun MigrationLoadingRow(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.M),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        EiSpinner(
            strokeWidth = EiSpace.Xxs,
            modifier = Modifier.size(EiSize.Touch / 3),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalEiExtraColors.current.muted,
        )
    }
}

@Composable
fun MigrationRunningRow(
    current: Int,
    total: Int,
    title: String,
    onCancel: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.M),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        EiSpinner(
            strokeWidth = EiSpace.Xxs,
            modifier = Modifier.size(EiSize.Touch / 3),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.migration_running_fmt, current, total),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        onCancel?.let { cancel ->
            EiButton(style = EiButtonStyle.Text, onClick = cancel) {
                Text(stringResource(R.string.migration_cancel))
            }
        }
    }
}

@Composable
fun MigrationRunCard(
    current: Int,
    total: Int,
    title: String,
    onCancel: (() -> Unit)? = null,
) {
    EiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            EiSpinner(
                strokeWidth = EiSpace.Xxs,
                modifier = Modifier.size(EiSize.Touch / 3),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.migration_running_fmt, current, total),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            onCancel?.let { cancel ->
                EiButton(style = EiButtonStyle.Text, onClick = cancel) {
                    Text(stringResource(R.string.migration_cancel))
                }
            }
        }
        CardProgressBar(
            fraction = if (total > 0) current.toFloat() / total else 0f,
            height = EiSpace.S,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
            modifier = Modifier.padding(top = EiSpace.M),
        )
    }
}

@Composable
fun MigrationSuccessCard(
    result: BookMigrationResult,
    onOpenTarget: (() -> Unit)? = null,
    onUndoDelete: (() -> Unit)? = null,
    undoDone: Boolean = false,
    undoError: String? = null,
) {
    val extra = LocalEiExtraColors.current
    EiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(EiSize.Touch)
                    .clip(CircleShape)
                    .background(extra.accent.copy(alpha = 0.14f)),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = extra.accent,
                    modifier = Modifier.size(EiSize.Touch / 2),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.migration_result_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (result.chaptersTotal > 0) {
                        stringResource(
                            R.string.migration_result_summary_fmt,
                            result.chaptersMatched,
                            result.chaptersTotal,
                            result.chaptersWithProgress,
                        )
                    } else {
                        stringResource(R.string.migration_no_chapter_data)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                )
                Text(
                    text = stringResource(
                        if (result.oldDeleted && !undoDone) {
                            R.string.migration_result_old_deleted
                        } else {
                            R.string.migration_result_old_kept
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
            }
        }
        if (onOpenTarget != null) {
            MigrationActionButton(
                label = stringResource(R.string.migration_open_target),
                onClick = onOpenTarget,
                modifier = Modifier.padding(top = EiSpace.M),
            )
        }
        if (result.oldDeleted && !undoDone && onUndoDelete != null) {
            MigrationActionButton(
                label = stringResource(R.string.migration_undo_delete_old),
                onClick = onUndoDelete,
                modifier = Modifier.padding(top = EiSpace.S),
            )
        }
        undoError?.let { error ->
            Text(
                text = stringResource(R.string.migration_error_fmt, migrationErrorMessage(error)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
        }
        Text(
            text = stringResource(R.string.migration_idempotent_hint),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
            modifier = Modifier.padding(top = EiSpace.S),
        )
    }
}

@Composable
fun MigrationSuccessNotice(
    result: BookMigrationResult,
    onUndoDelete: (() -> Unit)? = null,
    undoDone: Boolean = false,
    undoError: String? = null,
) {
    val extra = LocalEiExtraColors.current
    MigrationSectionLabel(stringResource(R.string.migration_result_title))
    Row(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = extra.accent,
            modifier = Modifier
                .padding(top = EiSpace.Xxs)
                .size(EiSize.Touch / 3),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (result.chaptersTotal > 0) {
                    stringResource(
                        R.string.migration_result_summary_fmt,
                        result.chaptersMatched,
                        result.chaptersTotal,
                        result.chaptersWithProgress,
                    )
                } else {
                    stringResource(R.string.migration_no_chapter_data)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    if (result.oldDeleted && !undoDone) {
                        R.string.migration_result_old_deleted
                    } else {
                        R.string.migration_result_old_kept
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )
            if (result.oldDeleted && !undoDone && onUndoDelete != null) {
                EiButton(
                    style = EiButtonStyle.Text,
                    onClick = onUndoDelete,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                ) {
                    Text(stringResource(R.string.migration_undo_delete_old))
                }
            }
            undoError?.let { error ->
                Text(
                    text = stringResource(R.string.migration_error_fmt, migrationErrorMessage(error)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = EiSpace.Xxs),
                )
            }
        }
    }
}

@Composable
fun MigrationHistoryCard(
    group: MigrationHistoryGroup,
    onDelete: () -> Unit,
    title: String? = null,
    oldSource: String? = null,
    newSource: String? = null,
    onOpenBook: (() -> Unit)? = null,
    onRestoreOld: (() -> Unit)? = null,
    restoreError: String? = null,
) {
    val extra = LocalEiExtraColors.current
    val latest = group.latest
    val fraction = if (latest.chaptersTotal > 0) {
        latest.chaptersMatched.toFloat() / latest.chaptersTotal
    } else {
        0f
    }
    EiCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                ) {
                    MigrationStatusPill(latest)
                    Text(
                        text = formatMigrationTime(latest.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                    )
                }
                Text(
                    text = title ?: stringResource(R.string.migration_history_removed_book),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = EiSpace.Xs),
                )
                if (oldSource != null || newSource != null) {
                    Text(
                        text = stringResource(
                            R.string.migration_history_route_fmt,
                            oldSource ?: stringResource(R.string.migration_unknown_source_bucket),
                            newSource ?: stringResource(R.string.migration_unknown_source_bucket),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (latest.chaptersTotal > 0) {
                    Text(
                        text = stringResource(
                            R.string.migration_history_row_fmt,
                            latest.chaptersMatched,
                            latest.chaptersTotal,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = EiSpace.Xs),
                    )
                    CardProgressBar(
                        fraction = fraction,
                        height = EiSpace.S,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                        modifier = Modifier.padding(top = EiSpace.S),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.migration_no_chapter_data),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.muted,
                        modifier = Modifier.padding(top = EiSpace.Xs),
                    )
                }
                latest.error?.takeIf { it.isNotBlank() }?.let { error ->
                    Text(
                        text = stringResource(R.string.migration_error_fmt, migrationErrorMessage(error)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = EiSpace.Xs),
                    )
                }
                onOpenBook?.let { open ->
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = open,
                        modifier = Modifier.padding(top = EiSpace.Xs),
                    ) {
                        Text(stringResource(R.string.migration_open_target))
                    }
                }
                onRestoreOld?.let { restore ->
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = restore,
                        modifier = Modifier.padding(top = if (onOpenBook == null) EiSpace.Xs else 0.dp),
                    ) {
                        Text(stringResource(R.string.migration_undo_delete_old))
                    }
                }
                restoreError?.let { error ->
                    Text(
                        text = stringResource(R.string.migration_error_fmt, migrationErrorMessage(error)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            EiIconButton(
                icon = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.migration_history_delete_cd),
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun MigrationStatusPill(row: BookMigrationEntity) {
    val extra = LocalEiExtraColors.current
    val status = migrationDisplayStatus(row, System.currentTimeMillis())
    val tint = when (status) {
        "completed" -> extra.accent
        "failed", "cancelled" -> MaterialTheme.colorScheme.error
        else -> extra.muted
    }
    Surface(
        shape = RoundedCornerShape(EiRadius.Badge),
        color = tint.copy(alpha = 0.14f),
    ) {
        Text(
            text = migrationStatusLabel(status),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = EiSpace.S, vertical = EiSpace.Xxs),
        )
    }
}

@Composable
fun migrationStatusLabel(row: BookMigrationEntity): String =
    migrationStatusLabel(migrationDisplayStatus(row, System.currentTimeMillis()))

@Composable
private fun migrationStatusLabel(status: String): String = stringResource(
    // Stored status values; the core constants are internal to :eireader-data.
    when (status) {
        "running" -> R.string.migration_status_running
        "completed" -> R.string.migration_status_completed
        "partial" -> R.string.migration_status_partial
        "failed" -> R.string.migration_status_failed
        "cancelled" -> R.string.migration_status_cancelled
        else -> R.string.migration_status_unknown
    },
)

@Composable
fun MigrationEmptyState(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalEiExtraColors.current.muted,
        modifier = Modifier.padding(vertical = EiSpace.L),
    )
}

fun formatMigrationTime(at: Long): String =
    java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(at))
