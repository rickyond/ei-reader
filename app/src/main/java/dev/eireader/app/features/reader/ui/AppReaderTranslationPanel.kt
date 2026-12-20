package dev.eireader.app.features.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.NovelTranslation
import dev.eireader.app.features.settings.ui.TranslationConfigContent
import dev.eireader.app.features.settings.ui.TranslationProviderOption
import dev.eireader.app.features.settings.ui.TranslationProviderPage
import dev.eireader.app.features.settings.ui.isTranslationSaveEnabled
import dev.eireader.app.features.translation.data.TranslationUsageStore
import dev.eireader.app.features.translation.data.effectiveBookGlossary
import dev.eireader.app.features.translation.data.pluginIdOf
import dev.eireader.app.features.translation.ui.GlossaryEditorScreen
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.ChipRow
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SheetSection

/**
 * App-owned translation sheet content: the reader feature exposes the panel as
 * a slot, so per-book settings stay next to the settings screens that own them.
 */
@Composable
fun AppReaderTranslationPanel(
    bookUrl: String,
    onDismiss: () -> Unit,
    bookTitle: String = "",
) {
    val s = AppSettings
    var config by remember(bookUrl) {
        mutableStateOf(s.novelTranslation[bookUrl] ?: s.novelTranslation[dev.eireader.data.library.bookKeyUrl(bookUrl)] ?: NovelTranslation())
    }
    var showGlossary by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<TranslationProviderOption?>(null) }
    
    val sourceLanguage = config.source.ifBlank { s.globalSource }
    val plugin = s.pluginTranslation[dev.eireader.app.features.translation.data.translationSourceId(bookUrl)]
    val level = when {
        config.enabled -> R.string.rd_level_novel
        plugin?.enabled == true -> R.string.rd_level_plugin
        s.translationGlobalMode -> R.string.rd_level_global
        else -> R.string.rd_level_none
    }

    val providerToEdit = editingProvider
    if (providerToEdit != null) {
        TranslationProviderPage(
            providerKey = providerToEdit.key,
            onBack = { editingProvider = null },
        )
    } else if (showGlossary) {
        GlossaryEditorScreen(
            bookUrl = bookUrl,
            bookTitle = bookTitle,
            sourceLanguage = sourceLanguage,
            onBack = { showGlossary = false },
        )
    } else {
        AppBottomSheet(
            title = stringResource(R.string.rd_translation),
            description = stringResource(R.string.rd_translation_desc),
            onClose = onDismiss,
            doneLabel = stringResource(R.string.st_save),
            doneEnabled = isTranslationSaveEnabled(config),
            onDone = {
                s.novelTranslation[bookUrl] = config
                onDismiss()
            },
        ) {
            // Status block: level and usage share one muted rhythm and a single
            // divider before the editor, instead of a divider per short line.
            Column(
                modifier = Modifier.padding(vertical = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
            ) {
                Text(
                    text = stringResource(
                        R.string.rd_translation_level_fmt,
                        stringResource(level),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // Token meter: endpoints that report usage (OpenAI-compatible)
                // leave a row per book; the free providers leave none, so the
                // line is hidden instead of showing a fake zero. Read per
                // recomposition: a chapter finishing while the panel is open
                // must move the number.
                TranslationUsageStore.forBook(bookUrl)?.let { row ->
                    Text(
                        text = stringResource(
                            R.string.rd_translation_tokens_fmt,
                            String.format(LocalEiLocale.current, "%,d", row.total),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalEiExtraColors.current.muted,
                    )
                }
            }
            EiRowDivider()
            TranslationConfigContent(
                config = config,
                showScope = false,
                providerInitiallyExpanded = true,
                afterPair = { ParallelTranslationSection() },
                onEditProvider = { editingProvider = it },
            ) { config = it }
            
            EiRowDivider()
            GlossarySection(
                bookUrl = bookUrl,
                sourceLanguage = sourceLanguage,
                onClick = { showGlossary = true },
            )
        }
    }
}

// The reader keeps the global display mode here, next to the book's own
// translation settings. It applies immediately; Save stores only the book.
@Composable
private fun ParallelTranslationSection() {
    val s = AppSettings
    SheetSection(title = stringResource(R.string.st_tr_parallel_title)) {
        Text(
            text = stringResource(R.string.st_tr_parallel_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // One scrolling chip line: the standard for every chip group, never a
        // wrapping FlowRow that steals vertical space.
        ChipRow(
            options = listOf(
                ChipOption("off", stringResource(R.string.st_off)),
                ChipOption("translation", stringResource(R.string.st_tr_order_translation)),
                ChipOption("original", stringResource(R.string.st_tr_order_original)),
            ),
            selectedIds = setOf(
                when {
                    !s.parallelEnabled -> "off"
                    s.parallelOrder == "TRANSLATION_FIRST" -> "translation"
                    else -> "original"
                },
            ),
            onToggle = { id ->
                when (id) {
                    "off" -> s.parallelEnabled = false
                    "translation" -> {
                        s.parallelEnabled = true
                        s.parallelOrder = "TRANSLATION_FIRST"
                    }
                    else -> {
                        s.parallelEnabled = true
                        s.parallelOrder = "ORIGINAL_FIRST"
                    }
                }
            },
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.padding(top = EiSpace.S),
        )
        Text(
            text = stringResource(R.string.st_tr_parallel_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = EiSpace.Xs),
        )
    }
}

@Composable
private fun GlossarySection(
    bookUrl: String,
    sourceLanguage: String,
    onClick: () -> Unit,
) {
    val termCount = effectiveBookGlossary(bookUrl, sourceLanguage).size
    
    SheetSection(title = stringResource(R.string.glossary_title)) {
        EiActionRow(
            icon = Icons.Filled.Translate,
            title = stringResource(R.string.glossary_manage),
            subtitle = if (termCount > 0) {
                stringResource(R.string.glossary_terms_count_fmt, termCount)
            } else {
                stringResource(R.string.glossary_empty)
            },
            onClick = onClick,
        )
    }
}
