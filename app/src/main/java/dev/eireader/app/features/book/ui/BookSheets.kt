package dev.eireader.app.features.book.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eireader.uikit.EiSpace
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.SheetSection
import dev.eireader.app.features.book.data.EpubTranslationMode
import dev.eireader.app.features.book.domain.BookDetails
import dev.eireader.app.features.library.domain.Shelf
import dev.eireader.app.features.library.ui.isSystemShelf
import dev.eireader.app.features.library.ui.shelfLabel
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.ui.TranslationConfigContent
import dev.eireader.app.features.reader.ui.existingReaderTranslation
import dev.eireader.app.features.reader.ui.saveReaderTranslation
import dev.eireader.app.features.settings.ui.TranslationProviderOption
import dev.eireader.app.features.settings.ui.TranslationProviderPage
import dev.eireader.app.features.settings.ui.isTranslationSaveEnabled
import dev.eireader.app.features.translation.data.GlossaryCheckResult
import dev.eireader.uikit.EiTextField
import kotlinx.coroutines.launch

// === All book-page bottom sheets (one AppBottomSheet language) ===========

// Shelf move: single-select rows over the real library shelves, tap moves the
// book and closes. The caller loads them from LibraryDataProvider.
@Composable
fun ShelfMoveSheet(
    shelves: List<Shelf>,
    currentId: String,
    onSelect: (Shelf) -> Unit,
    onClose: () -> Unit,
) {
    val current = shelves.firstOrNull { it.id == currentId }
    AppBottomSheet(
        title = stringResource(R.string.book_move_shelf),
        description = stringResource(
            R.string.book_move_shelf_desc,
            current?.label ?: currentId,
        ),
        onClose = onClose,
    ) {
        if (shelves.isEmpty()) {
            Text(
                text = stringResource(R.string.book_move_shelf_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalEiExtraColors.current.muted,
            )
        }
        shelves.forEach { shelf ->
            val selected = shelf.id == currentId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = { onSelect(shelf) })
                    .padding(vertical = EiSpace.M),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (shelf.isSystemShelf()) {
                        stringResource(R.string.shelf_system) + shelfLabel(shelf)
                    } else {
                        shelfLabel(shelf)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Text(
                        text = "\u2713",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

// Per-novel translator: the same editor as Settings → Novels. It stores the
// novel's translation config; the reader picks it up on the next chapter
// request. Changes are saved only on Save.
@Composable
fun TranslatorSheet(
    bookUrl: String,
    bookTitle: String,
    onClose: () -> Unit,
    // Manga lettering reads a fixed set of scripts, so its source list is narrowed.
    manga: Boolean = false,
    // Samples the book's text so the source can be guessed; null in hosts that
    // have no chapter to read. Runs on the caller's scope.
    detectSource: (suspend () -> String?)? = null,
) {
    val s = AppSettings
    val existing = existingReaderTranslation(s.novelTranslation, bookUrl)
    var config by remember { mutableStateOf(existing ?: TranslationConfig()) }
    val dirty = config != (existing ?: TranslationConfig())
    val scope = rememberCoroutineScope()
    var detectingSource by remember { mutableStateOf(false) }
    var detectFailed by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<TranslationProviderOption?>(null) }
    val providerToEdit = editingProvider
    if (providerToEdit != null) {
        TranslationProviderPage(
            providerKey = providerToEdit.key,
            onBack = { editingProvider = null },
        )
        return
    }
    AppBottomSheet(
        title = stringResource(R.string.tool_translator),
        description = stringResource(R.string.tool_translator_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.st_save),
        doneEnabled = dirty && isTranslationSaveEnabled(config),
        onDone = {
            saveReaderTranslation(s.novelTranslation, bookUrl, config)
            onClose()
        },
    ) {
        TranslationConfigContent(
            config = config,
            afterPair = if (manga) {
                {
                    SheetSection(
                        title = stringResource(R.string.st_manga_title),
                        initiallyExpanded = false,
                    ) {
                        dev.eireader.app.features.settings.ui.MangaTranslationSection(
                            showPerformance = true,
                        )
                    }
                }
            } else {
                null
            },
            onDetectSource = detectSource?.let { detect ->
                {
                    scope.launch {
                        detectingSource = true
                        detectFailed = false
                        val code = runCatching { detect() }.getOrNull()
                        detectingSource = false
                        if (code.isNullOrBlank()) {
                            detectFailed = true
                        } else {
                            config = config.copy(source = code)
                        }
                    }
                }
            },
            detectingSource = detectingSource,
            sourceFilter = if (manga) {
                dev.eireader.app.features.manga.MangaFeature
                    .supportedSources(androidx.compose.ui.platform.LocalContext.current)
                    .toSet()
            } else {
                null
            },
            onEditProvider = { editingProvider = it },
        ) { config = it }
        if (detectFailed) {
            Text(
                text = stringResource(R.string.st_tr_detect_failed),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
        }
    }
}

// EPUB export: Original / Translated / Bilingual (single mode) + export action.
@Composable
fun EpubSheet(
    onClose: () -> Unit,
    onRun: (EpubTranslationMode) -> Unit,
) {
    // Saved as the enum name so process death behind the SAF picker keeps it.
    var modeName by rememberSaveable { mutableStateOf(EpubTranslationMode.Translated.name) }
    val mode = EpubTranslationMode.entries.firstOrNull { it.name == modeName }
        ?: EpubTranslationMode.Translated
    AppBottomSheet(
        title = stringResource(R.string.tool_epub),
        description = stringResource(R.string.tool_epub_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.tool_epub_export),
        onDone = { onRun(mode) },
    ) {
        EiChipFlow {
            EpubTranslationMode.entries.forEach { option ->
                EiFilterChip(
                    selected = option == mode,
                    onClick = { modeName = option.name },
                    label = stringResource(
                        when (option) {
                            EpubTranslationMode.Original -> R.string.tool_epub_mode_original
                            EpubTranslationMode.Translated -> R.string.tool_epub_mode_translated
                            EpubTranslationMode.Bilingual -> R.string.tool_epub_mode_bilingual
                        },
                    ),
                )
            }
        }
        when (mode) {
            EpubTranslationMode.Original -> Unit
            EpubTranslationMode.Translated -> Text(
                text = stringResource(R.string.tool_epub_translation_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
            EpubTranslationMode.Bilingual -> Text(
                text = stringResource(R.string.tool_epub_bilingual_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
        }
    }
}

// CBZ export: one option (lettered translated pages) + the export action, mirroring EPUB.
@Composable
fun CbzSheet(
    onClose: () -> Unit,
    onRun: (includeTranslation: Boolean) -> Unit,
) {
    var includeTranslation by rememberSaveable { mutableStateOf(true) }
    AppBottomSheet(
        title = stringResource(R.string.tool_cbz),
        description = stringResource(R.string.tool_cbz_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.tool_epub_export),
        onDone = { onRun(includeTranslation) },
    ) {
        EiFilterChip(
            selected = includeTranslation,
            onClick = { includeTranslation = !includeTranslation },
            label = stringResource(R.string.tool_epub_include_translation),
        )
        if (includeTranslation) {
            Text(
                text = stringResource(R.string.tool_epub_translation_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
        }
    }
}

// The range sheet owns the same bulk actions as the long-press selection
// bar. It returns the chosen action; the book screen executes it.
enum class ChapterRangeAction {
    MarkRead,
    MarkUnread,
    Translate,
    Download,
    DeleteTranslations,
    DeleteDownloads,
}

// Select chapters: range from–to + bulk action, applied on Done. Range errors
// show inline the moment they matter.
@Composable
fun SelectChaptersSheet(
    book: BookDetails,
    onClose: () -> Unit,
    // Audio has nothing to download; the range sheet must not offer it.
    showDownload: Boolean = true,
    onApply: (IntRange, ChapterRangeAction) -> Unit,
) {
    val total = book.totalChapters
    var fromText by rememberSaveable { mutableStateOf("1") }
    var toText by rememberSaveable { mutableStateOf(total.toString()) }
    var action by rememberSaveable { mutableStateOf(ChapterRangeAction.MarkRead) }

    val from = fromText.toIntOrNull()
    val to = toText.toIntOrNull()
    val validRange = from != null && to != null &&
        from in 1..total && to >= from && to <= total

    AppBottomSheet(
        title = stringResource(R.string.book_select_title),
        description = stringResource(R.string.book_select_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.book_select_apply),
        doneEnabled = validRange,
        onDone = {
            if (from != null && to != null && validRange) {
                onApply(from..to, action)
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EiTextField(
                value = fromText,
                onValueChange = { text -> fromText = text.filter { it.isDigit() } },
                label = stringResource(R.string.book_select_from),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            EiTextField(
                value = toText,
                onValueChange = { text -> toText = text.filter { it.isDigit() } },
                label = stringResource(R.string.book_select_to),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        if (!validRange && (from != null || to != null)) {
            Text(
                text = stringResource(R.string.book_select_empty_range),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = EiSpace.S),
            )
        }
        Text(
            text = stringResource(R.string.book_select_action),
            style = MaterialTheme.typography.labelSmall,
            color = LocalEiExtraColors.current.muted,
            modifier = Modifier.padding(top = EiSpace.L, bottom = 8.dp),
        )
        EiChipFlow {
            RangeActionChip(
                action = ChapterRangeAction.Translate,
                selected = action,
                onSelect = { action = it },
                label = stringResource(R.string.book_sel_action_translate),
            )
            RangeActionChip(
                action = ChapterRangeAction.DeleteTranslations,
                selected = action,
                onSelect = { action = it },
                label = stringResource(R.string.book_sel_action_delete_translations),
            )
            if (showDownload) {
                RangeActionChip(
                    action = ChapterRangeAction.Download,
                    selected = action,
                    onSelect = { action = it },
                    label = stringResource(R.string.book_sel_action_download),
                )
                RangeActionChip(
                    action = ChapterRangeAction.DeleteDownloads,
                    selected = action,
                    onSelect = { action = it },
                    label = stringResource(R.string.book_sel_action_delete_downloads),
                )
            }
            RangeActionChip(
                action = ChapterRangeAction.MarkRead,
                selected = action,
                onSelect = { action = it },
                label = stringResource(R.string.book_select_read),
            )
            RangeActionChip(
                action = ChapterRangeAction.MarkUnread,
                selected = action,
                onSelect = { action = it },
                label = stringResource(R.string.book_select_unread),
            )
        }
    }
}

@Composable
private fun RangeActionChip(
    action: ChapterRangeAction,
    selected: ChapterRangeAction,
    onSelect: (ChapterRangeAction) -> Unit,
    label: String,
) {
    EiFilterChip(
        selected = selected == action,
        onClick = { onSelect(action) },
        label = label,
    )
}

// Destructive confirm on the sheet language (the old AlertDialog sat flat
// against the bottom edge). Close reads "Cancel" because this is a decision,
// not a browsing sheet; the filled Done button goes error-red.
@Composable
fun StopDownloadsSheet(
    onClose: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppBottomSheet(
        title = stringResource(R.string.book_dl_stop_title),
        description = stringResource(R.string.book_dl_stop_desc),
        onClose = onClose,
        closeLabel = stringResource(R.string.book_sel_cancel),
        doneLabel = stringResource(R.string.book_dl_stop_confirm),
        doneDanger = true,
        onDone = onConfirm,
    ) {
        // The description carries the destructive consequence.
    }
}

@Composable
fun DeleteTranslationsSheet(
    count: Int,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppBottomSheet(
        title = stringResource(R.string.book_sel_delete_translations_title),
        description = pluralStringResource(
            R.plurals.book_sel_delete_translations_desc_plural,
            count,
            count,
        ),
        onClose = onClose,
        closeLabel = stringResource(R.string.book_sel_cancel),
        doneLabel = stringResource(R.string.book_sel_delete_translations_confirm),
        doneDanger = true,
        onDone = onConfirm,
    ) {
        // No extra content: the description carries the whole warning.
    }
}

// Chapters whose stored translation predates the current glossary/prompt. The
// scan runs once when the sheet opens; a null result is the running state.
@Composable
fun GlossaryCheckSheet(
    result: GlossaryCheckResult?,
    canRetranslate: Boolean,
    onRetranslate: () -> Unit,
    onClose: () -> Unit,
) {
    val stale = result?.stale.orEmpty()
    val retranslate = stale.isNotEmpty() && canRetranslate
    val muted = LocalEiExtraColors.current.muted
    AppBottomSheet(
        title = stringResource(R.string.book_tool_glossary_check),
        description = stringResource(R.string.book_tool_glossary_check_desc),
        onClose = onClose,
        doneLabel = if (retranslate) stringResource(R.string.book_gc_retranslate) else null,
        onDone = if (retranslate) onRetranslate else null,
    ) {
        Text(
            text = when {
                result == null -> stringResource(R.string.book_gc_checking)
                result.translatedChapters == 0 -> stringResource(R.string.book_gc_none)
                stale.isEmpty() -> stringResource(R.string.book_gc_all_current)
                else -> stringResource(R.string.book_gc_stale_fmt, stale.size)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        // The count line above states the total; a very long list is only a
        // sample so the sheet stays responsive.
        stale.take(100).forEach { chapter ->
            Text(
                text = stringResource(R.string.book_gc_row_fmt, chapter.index, chapter.title),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
        }
    }
}
