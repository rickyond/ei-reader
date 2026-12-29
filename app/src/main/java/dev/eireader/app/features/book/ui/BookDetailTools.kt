package dev.eireader.app.features.book.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiToolTile
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SkeletonBar
import dev.eireader.uikit.isLargeText
import dev.eireader.uikit.R as UiKitR
import java.util.Locale

@Composable
internal fun BookErrorCard(message: String?, onRetry: () -> Unit) {
    EiCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.book_load_failed),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = message?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.book_load_failed_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
        Spacer(modifier = Modifier.height(EiSpace.M))
        EiButton(
            onClick = onRetry,
            style = EiButtonStyle.Primary,
        ) {
            Text(text = stringResource(UiKitR.string.theme_presets_retry))
        }
    }
}

// Loading skeleton in the final geometry: the header card (cover + text +
// tag block), the stat strip, the action rows and the about card — first
// paint never jumps.
@Composable
internal fun BookSkeleton() {
    val loadingLabel = stringResource(R.string.book_loading)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EiSpace.M),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        ) {
            EiSpinner(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(16.dp)
                    .semantics { contentDescription = loadingLabel },
            )
            Text(
                text = loadingLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 176.dp, corner = EiRadius.Card)
        SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 64.dp, corner = EiRadius.Card)
        SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 92.dp, corner = EiRadius.Card)
        SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 190.dp, corner = EiRadius.Card)
    }
}

// Chapters arrive after the metadata; keep the section's slot stable with a
// strip plate + list-shaped bars instead of flashing an empty section.
@Composable
internal fun ChaptersSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 44.dp, corner = EiRadius.Card)
        repeat(4) {
            SkeletonBar(modifier = Modifier.fillMaxWidth(), height = 40.dp, corner = EiRadius.Card)
        }
    }
}

// BOOK-SPECIFIC TOOLS: four rows, each opens its own AppBottomSheet — the
// sheets live in BookSheets.kt, one visual language app-wide.
@Composable
internal fun ToolsSection(
    translatorOn: Boolean,
    regexCount: Int,
    epubChapters: Int,
    epubEnabled: Boolean,
    epubBusy: Boolean,
    epubProgress: String?,
    manga: Boolean,
    video: Boolean,
    cbzChapters: Int,
    cbzEnabled: Boolean,
    cbzBusy: Boolean,
    cbzProgress: String?,
    migrateEnabled: Boolean,
    translateAllActive: Boolean,
    translateAllEnabled: Boolean,
    onTranslateAll: () -> Unit,
    glossaryTerms: Int,
    onOpenGlossary: () -> Unit,
    onGlossaryCheck: () -> Unit,
    onTranslator: () -> Unit,
    onEpub: () -> Unit,
    onCbz: () -> Unit,
    onVideoSource: () -> Unit,
    onRegex: () -> Unit,
    onMigrate: () -> Unit,
) {
    val largeText = isLargeText()
    val translatorTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            glyph = "文A",
            title = stringResource(if (manga) R.string.tool_translator_manga else R.string.tool_translator),
            subtitle = stringResource(
                if (manga) R.string.tool_translator_desc_manga else R.string.tool_translator_desc,
            ),
            badge = stringResource(
                if (translatorOn) R.string.book_tool_on else R.string.book_tool_off,
            ),
            badgeHighlighted = translatorOn,
            onClick = onTranslator,
            modifier = modifier,
        )
    }
    // Whole-book pass: every chapter once. The request file keeps it alive, so
    // a kill mid-pass resumes on the next launch.
    val translateAllTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.Translate,
            title = stringResource(R.string.book_tool_translate_all),
            subtitle = stringResource(R.string.book_tool_translate_all_desc),
            badge = stringResource(
                if (translateAllActive) {
                    R.string.book_tool_translate_all_on
                } else {
                    R.string.book_tool_off
                },
            ),
            badgeHighlighted = translateAllActive,
            enabled = translateAllEnabled || translateAllActive,
            onClick = onTranslateAll,
            modifier = modifier,
        )
    }
    val glossaryTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.Bookmarks,
            title = stringResource(R.string.book_tool_glossary),
            subtitle = stringResource(R.string.book_tool_glossary_desc),
            badge = stringResource(R.string.book_gc_terms_fmt, glossaryTerms),
            badgeHighlighted = glossaryTerms > 0,
            onClick = onOpenGlossary,
            modifier = modifier,
        )
    }
    // Glossary compliance: stored translations built before the current terms.
    // Enabled with translation since the check compares the two directly.
    val glossaryCheckTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.CheckCircle,
            title = stringResource(R.string.book_tool_glossary_check),
            subtitle = stringResource(R.string.book_tool_glossary_check_desc),
            badge = stringResource(R.string.book_gc_terms_fmt, glossaryTerms),
            badgeHighlighted = glossaryTerms > 0,
            enabled = translateAllEnabled,
            onClick = onGlossaryCheck,
            modifier = modifier,
        )
    }
    val epubTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.Download,
            title = stringResource(R.string.tool_epub),
            subtitle = when {
                epubBusy -> epubProgress ?: stringResource(R.string.loading_exporting)
                epubChapters == 0 -> stringResource(R.string.book_tool_epub_no_chapters)
                else -> stringResource(R.string.tool_epub_desc)
            },
            badge = stringResource(R.string.book_tool_chapters_fmt, epubChapters),
            badgeHighlighted = epubChapters > 0,
            enabled = epubEnabled && epubChapters > 0,
            onClick = onEpub,
            modifier = modifier,
        )
    }
    val cbzTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.Download,
            title = stringResource(R.string.tool_cbz),
            subtitle = when {
                cbzBusy -> cbzProgress ?: stringResource(R.string.loading_exporting)
                cbzChapters == 0 -> stringResource(R.string.tool_cbz_no_chapters)
                else -> stringResource(R.string.tool_cbz_desc)
            },
            badge = stringResource(R.string.book_tool_chapters_fmt, cbzChapters),
            badgeHighlighted = cbzChapters > 0,
            enabled = cbzEnabled && cbzChapters > 0,
            onClick = onCbz,
            modifier = modifier,
        )
    }
    // Manga is exported as CBZ (one archive per chapter); text keeps EPUB.
    // A video book has no export: its tool is the source picker with a probe.
    val videoSourceTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.PlayArrow,
            title = stringResource(R.string.book_tool_video_source),
            subtitle = stringResource(R.string.book_tool_video_source_desc),
            onClick = onVideoSource,
            modifier = modifier,
        )
    }
    val exportTile = when {
        video -> videoSourceTile
        manga -> cbzTile
        else -> epubTile
    }
    val regexTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            glyph = "=×",
            title = stringResource(R.string.tool_regex),
            subtitle = stringResource(R.string.tool_regex_desc),
            badge = stringResource(R.string.book_tool_rules_fmt, regexCount),
            badgeHighlighted = regexCount > 0,
            onClick = onRegex,
            modifier = modifier,
        )
    }
    val migrateTile: @Composable (Modifier) -> Unit = { modifier ->
        EiToolTile(
            icon = Icons.Filled.DriveFileMove,
            title = stringResource(R.string.tool_migrate),
            subtitle = stringResource(
                if (migrateEnabled) R.string.tool_migrate_desc else R.string.migration_needs_library,
            ),
            badge = stringResource(
                if (migrateEnabled) R.string.book_tool_source else R.string.book_tool_migrate_needs_library,
            ),
            enabled = migrateEnabled,
            onClick = onMigrate,
            modifier = modifier,
        )
    }
    // Translation exists for text books and (in the manga build) for manga pages, which are
    // lettered on the device. Text cleanup stays text-only: there are no blocks to clean in an image.
    val toolsContext = LocalContext.current
    val mangaTranslation = manga && MangaFeature.available(toolsContext)
    val translatorTool = !video && (!manga || mangaTranslation)
    val textTools = !manga && !video
    val toolsTitle = stringResource(R.string.book_section_tools)
    // Grouped by purpose: Translate / Export / More (migrate stays in More).
    val translateTiles: List<@Composable (Modifier) -> Unit> = buildList {
        if (translatorTool) add { modifier -> translatorTile(modifier) }
        if (textTools) {
            add { modifier -> translateAllTile(modifier) }
            add { modifier -> glossaryTile(modifier) }
            add { modifier -> glossaryCheckTile(modifier) }
            add { modifier -> regexTile(modifier) }
        }
    }
    val exportTiles: List<@Composable (Modifier) -> Unit> = listOf(exportTile)
    val moreTiles: List<@Composable (Modifier) -> Unit> = listOf(migrateTile)
    val renderGroup: @Composable (Int, List<@Composable (Modifier) -> Unit>) -> Unit = { labelRes, tiles ->
        if (tiles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                )
                if (largeText || tiles.size == 1) {
                    tiles.forEach { tile -> tile(Modifier.fillMaxWidth()) }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                        tiles.chunked(2).forEach { rowTiles ->
                            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                                rowTiles.forEach { tile -> tile(Modifier.weight(1f)) }
                                if (rowTiles.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    EiCard(contentPadding = PaddingValues(EiSpace.M)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = remember(toolsTitle) { toolsTitle.uppercase(Locale.ROOT) },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.book_tools_scope),
                style = EiCardType.Meta,
                color = LocalEiExtraColors.current.muted,
            )
        }
        Spacer(modifier = Modifier.height(EiSpace.S))
        Column(verticalArrangement = Arrangement.spacedBy(EiSpace.M)) {
            renderGroup(R.string.book_tools_group_translate, translateTiles)
            renderGroup(R.string.book_tools_group_export, exportTiles)
            renderGroup(R.string.book_tools_group_more, moreTiles)
        }
    }
}

// Source-page block: the same one-card construction and the same row
// language as the tools — the globe row opens the source page in the in-app
// WebView; when the plugin advertises auth, a login row follows. A failed
// open is silently ignored (pure UI, no Toast Leak).
@Composable
internal fun SourcePanel(
    book: BookDetails,
    onClose: () -> Unit,
    onOpenWebView: (url: String, title: String) -> Unit,
) {
    val host = remember(book.sourceUrl) {
        runCatching { Uri.parse(book.sourceUrl).host }.getOrNull().orEmpty().ifBlank { book.source }
    }
    AppBottomSheet(
        title = stringResource(R.string.book_source_title_fmt, book.source),
        description = stringResource(R.string.book_source_panel_desc_fmt, host),
        onClose = onClose,
        compact = true,
    ) {
        EiActionRow(
            icon = Icons.Filled.Public,
            title = stringResource(R.string.book_source_open_page),
            subtitle = host,
            onClick = {
                onClose()
                if (book.sourceUrl.isNotBlank()) onOpenWebView(book.sourceUrl, book.source)
            },
        )
        if (book.authUrl != null) {
            EiRowDivider()
            EiActionRow(
                icon = Icons.Filled.Login,
                title = stringResource(R.string.book_source_login_webview),
                subtitle = stringResource(R.string.book_source_login_desc),
                onClick = {
                    onClose()
                    book.authUrl?.let { onOpenWebView(it, book.source) }
                },
            )
        }
    }
}

@Composable
internal fun DownloadPanel(
    busy: Boolean,
    onClose: () -> Unit,
    onNext: (Int) -> Unit,
    onAllUnread: () -> Unit,
) {
    // House standard: header + action rows, no compact chip grid.
    AppBottomSheet(
        title = stringResource(R.string.book_action_download),
        description = stringResource(R.string.book_download_panel_desc),
        onClose = onClose,
    ) {
        listOf(10, 50, 100).forEachIndexed { index, count ->
            if (index > 0) EiRowDivider()
            EiActionRow(
                icon = Icons.Filled.Download,
                title = stringResource(R.string.book_download_next_fmt, count),
                subtitle = stringResource(R.string.book_download_next_desc),
                enabled = !busy,
                trailing = {},
                onClick = { onNext(count) },
            )
        }
        EiRowDivider()
        EiActionRow(
            icon = Icons.Filled.Download,
            title = stringResource(R.string.book_download_all_unread),
            subtitle = stringResource(R.string.book_download_all_unread_desc),
            enabled = !busy,
            trailing = {},
            onClick = onAllUnread,
        )
    }
}
