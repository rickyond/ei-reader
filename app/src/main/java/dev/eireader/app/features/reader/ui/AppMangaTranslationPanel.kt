package dev.eireader.app.features.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.TranslationConfig
import dev.eireader.app.features.settings.ui.MangaTranslationSection
import dev.eireader.app.features.settings.ui.TranslationConfigContent
import dev.eireader.app.features.settings.ui.TranslationProviderOption
import dev.eireader.app.features.settings.ui.TranslationProviderPage
import dev.eireader.app.features.settings.ui.isTranslationSaveEnabled
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.SheetSection

/**
 * Manga translation panel: the same per-book pair/provider editor novels use, plus the manga-only
 * mode/lookahead controls. The global artifact wipe lives in Settings, not here.
 */
@Composable
fun AppMangaTranslationPanel(
    bookUrl: String,
    onDismiss: () -> Unit,
) {
    val s = AppSettings
    val context = LocalContext.current
    var sources by remember(bookUrl) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(bookUrl) {
        sources = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            MangaFeature.supportedSources(context).toSet()
        }
    }
    val existing = existingReaderTranslation(s.novelTranslation, bookUrl)
    var config by remember(bookUrl) {
        mutableStateOf(existing ?: TranslationConfig())
    }
    val dirty = config != (existing ?: TranslationConfig())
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
        title = stringResource(R.string.rd_translation),
        description = stringResource(R.string.st_manga_desc),
        onClose = onDismiss,
        doneLabel = stringResource(R.string.st_save),
        doneEnabled = dirty && isTranslationSaveEnabled(config),
        onDone = {
            saveReaderTranslation(s.novelTranslation, bookUrl, config)
            onDismiss()
        },
    ) {
        TranslationConfigContent(
            config = config,
            showScope = false,
            sourceFilter = sources,
            afterPair = {
                SheetSection(
                    title = stringResource(R.string.st_manga_title),
                    initiallyExpanded = false,
                ) {
                    MangaTranslationSection(showPerformance = true)
                }
            },
            onEditProvider = { editingProvider = it },
        ) { config = it }
    }
}