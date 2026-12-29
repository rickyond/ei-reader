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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.NovelTranslation
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.ui.DiscardChangesInline
import dev.eireader.app.features.settings.ui.ResetOverrideInline
import dev.eireader.app.features.settings.ui.TranslationConfigContent
import dev.eireader.app.features.settings.ui.TranslationConfigSaver
import dev.eireader.app.features.settings.ui.TranslationProviderOption
import dev.eireader.app.features.settings.ui.TranslationProviderPage
import dev.eireader.app.features.settings.ui.isTranslationSaveEnabled
import dev.eireader.app.features.settings.ui.keyMissing
import dev.eireader.app.features.settings.ui.promptDismissDecision
import dev.eireader.app.features.translation.data.TranslationUsageStore
import dev.eireader.app.features.translation.data.effectiveBookGlossary
import dev.eireader.app.features.translation.data.resolveTranslationEnabled
import dev.eireader.app.features.translation.data.resolveTranslationProvider
import dev.eireader.app.features.translation.data.translationSourceId
import dev.eireader.app.features.translation.ui.GlossaryEditorScreen
import dev.eireader.data.library.bookKeyUrl
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.ChipRow
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.SheetHeaderAction
import dev.eireader.uikit.SheetSection

internal enum class ReaderTranslationLevel { Off, Book, Plugin, Global }

internal fun readerTranslationLevel(
    bookEnabled: Boolean,
    pluginEnabled: Boolean,
    globalEnabled: Boolean,
): ReaderTranslationLevel = when {
    bookEnabled -> ReaderTranslationLevel.Book
    pluginEnabled -> ReaderTranslationLevel.Plugin
    globalEnabled -> ReaderTranslationLevel.Global
    else -> ReaderTranslationLevel.Off
}

internal fun readerTranslationOffHint(level: ReaderTranslationLevel): Boolean =
    level == ReaderTranslationLevel.Plugin || level == ReaderTranslationLevel.Global

internal data class ReaderEffectiveTranslation(
    val level: ReaderTranslationLevel,
    val effectiveEnabled: Boolean,
    val providerKey: String,
)

internal fun readerEffectiveTranslation(
    novel: TranslationConfig,
    plugin: TranslationConfig?,
    globalEnabled: Boolean,
    globalProvider: String,
): ReaderEffectiveTranslation {
    val effectiveEnabled = resolveTranslationEnabled(
        novel = novel,
        plugin = plugin,
        globalEnabled = globalEnabled,
    )
    val level = if (effectiveEnabled) {
        readerTranslationLevel(
            bookEnabled = novel.enabled,
            pluginEnabled = plugin?.enabled == true,
            globalEnabled = globalEnabled,
        )
    } else {
        ReaderTranslationLevel.Off
    }
    return ReaderEffectiveTranslation(
        level = level,
        effectiveEnabled = effectiveEnabled,
        providerKey = resolveTranslationProvider(
            novel = novel,
            plugin = plugin,
            globalProvider = globalProvider,
        ),
    )
}

internal fun readerTranslationSaveEnabled(config: TranslationConfig, dirty: Boolean): Boolean =
    dirty && isTranslationSaveEnabled(config)

internal fun readerTranslationKeyWarning(effectiveEnabled: Boolean, providerMissingKey: Boolean): Boolean =
    effectiveEnabled && providerMissingKey

internal data class ReaderTranslationKeys(
    // Novel overrides are stored under the decoded book URL.
    val primary: String,
    val storedKeys: List<String>,
)

internal fun readerTranslationKeys(bookUrl: String): ReaderTranslationKeys {
    val urlKey = bookKeyUrl(bookUrl)
    // Older builds stored the opaque library key under bookUrl; purge it on
    // save and reset once the URL-keyed entry is written.
    val legacyKey = bookUrl.takeIf { it != urlKey }
    return ReaderTranslationKeys(
        primary = urlKey,
        storedKeys = listOf(bookUrl, urlKey, legacyKey).filterNotNull().distinct(),
    )
}

internal fun existingReaderTranslation(
    stored: Map<String, TranslationConfig>,
    bookUrl: String,
): TranslationConfig? = readerTranslationKeys(bookUrl).storedKeys.firstNotNullOfOrNull { stored[it] }

internal fun saveReaderTranslation(
    stored: MutableMap<String, TranslationConfig>,
    bookUrl: String,
    config: TranslationConfig,
) {
    val keys = readerTranslationKeys(bookUrl)
    stored[keys.primary] = config
    keys.storedKeys.filter { it != keys.primary }.forEach { stored.remove(it) }
}

internal fun resetReaderTranslation(
    stored: MutableMap<String, TranslationConfig>,
    bookUrl: String,
) {
    readerTranslationKeys(bookUrl).storedKeys.forEach { stored.remove(it) }
}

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
    val existing = existingReaderTranslation(s.novelTranslation, bookUrl)
    var config by rememberSaveable(bookUrl, stateSaver = TranslationConfigSaver) {
        mutableStateOf(existing ?: NovelTranslation())
    }
    var showGlossary by rememberSaveable(bookUrl) { mutableStateOf(false) }
    var editingProviderKey by rememberSaveable(bookUrl) { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable(bookUrl) { mutableStateOf(false) }
    var pendingDiscard by rememberSaveable(bookUrl) { mutableStateOf(false) }
    val dirty = config != (existing ?: NovelTranslation())
    // A saved/no-longer-dirty panel must not surface a stale discard panel the
    // next time it becomes dirty again.
    LaunchedEffect(dirty) { if (!dirty) pendingDiscard = false }

    val sourceLanguage = config.source.ifBlank { s.globalSource }
    val plugin = s.pluginTranslation[translationSourceId(bookUrl)]
    val effective = readerEffectiveTranslation(
        novel = config,
        plugin = plugin,
        globalEnabled = s.translationGlobalMode,
        globalProvider = s.provider,
    )
    val level = effective.level
    val effectiveProvider = TranslationProviderOption.from(effective.providerKey)
    val showKeyWarning = readerTranslationKeyWarning(effective.effectiveEnabled, effectiveProvider.keyMissing())
    val statusRes = when (level) {
        ReaderTranslationLevel.Book -> R.string.rd_translation_status_book
        ReaderTranslationLevel.Plugin -> R.string.rd_translation_status_plugin
        ReaderTranslationLevel.Global -> R.string.rd_translation_status_global
        ReaderTranslationLevel.Off -> R.string.rd_translation_status_off
    }

    val providerToEditKey = editingProviderKey
    if (providerToEditKey != null) {
        // Editing a service only changes its global page; the draft stays in
        // the saved state above and is still here when Back returns.
        TranslationProviderPage(
            providerKey = providerToEditKey,
            onBack = { editingProviderKey = null },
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
            onClose = {
                val decision = promptDismissDecision(dirty)
                if (decision.showDiscard) pendingDiscard = true else onDismiss()
            },
            onDismissAttempt = {
                val decision = promptDismissDecision(dirty)
                if (decision.showDiscard) pendingDiscard = true
                decision.blocked
            },
            doneLabel = stringResource(R.string.st_save),
            doneEnabled = readerTranslationSaveEnabled(config, dirty),
            onDone = {
                saveReaderTranslation(s.novelTranslation, bookUrl, config)
                onDismiss()
            },
            headerAction = {
                SheetHeaderAction(
                    label = stringResource(R.string.st_reset),
                    enabled = existing != null,
                    onClick = { confirmReset = true },
                )
            },
            stickyHeader = when {
                confirmReset -> {
                    {
                        ResetOverrideInline(
                            onCancel = { confirmReset = false },
                            onConfirm = {
                                resetReaderTranslation(s.novelTranslation, bookUrl)
                                onDismiss()
                            },
                        )
                    }
                }
                dirty && pendingDiscard -> {
                    {
                        DiscardChangesInline(
                            descriptionRes = R.string.st_tr_override_discard_desc,
                            onDiscard = onDismiss,
                            onKeepEditing = { pendingDiscard = false },
                        )
                    }
                }
                else -> null
            },
        ) {
            // Status block: effective level, warnings and usage share one muted
            // rhythm and a single divider before the editor.
            Column(
                modifier = Modifier.padding(vertical = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
            ) {
                Text(
                    text = stringResource(statusRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (readerTranslationOffHint(level)) {
                    Text(
                        text = stringResource(R.string.rd_translation_switch_off_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalEiExtraColors.current.muted,
                    )
                }
                if (showKeyWarning) {
                    Text(
                        text = stringResource(
                            R.string.st_tr_provider_key_missing_hint,
                            stringResource(effectiveProvider.label),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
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
                providerInitiallyExpanded = false,
                afterPair = { ParallelTranslationSection() },
                onEditProvider = { editingProviderKey = it.key },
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
