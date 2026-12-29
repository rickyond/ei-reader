package dev.eireader.feature.reader.api

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import dev.eireader.app.features.reader.document.ReaderBlock
import dev.eireader.core.log.EiLog
import dev.eireader.feature.reader.ChapterLoadStatus
import dev.eireader.feature.reader.R
import dev.eireader.feature.reader.session.ReaderSessionStore
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class ReaderTranslationLabels(
    val translationLabel: String?,
    val loadingSuffix: String,
    val failedSuffix: String,
    val hasPair: Boolean,
    val activeChapterUrl: String,
    val activeTranslating: Boolean,
    val chapterReady: Boolean,
    val labelFor: (Int) -> String?,
)

/**
 * Resolves the translation mode label and per-chapter suffix (loading, failed,
 * busy retranslate, original-unavailable) used by the header, dock and feed.
 */
@Composable
internal fun rememberReaderTranslationLabels(
    mode: ReaderTranslationMode?,
    activeChapterIndex: Int,
    documents: Map<Int, dev.eireader.app.features.reader.document.ReaderDocument>,
    statuses: Map<Int, ChapterLoadStatus>,
    translations: Map<String, ReaderChapterTranslation>,
    visibleTranslations: Map<String, ReaderChapterTranslation>,
    retranslatingChapters: Set<Int>,
    providerLabel: (String) -> String,
): ReaderTranslationLabels {
    // The badge states the configured mode plus the live status of the
    // chapter it sits above.
    val translationLabel = mode?.let { activeMode ->
        if (!activeMode.hasPair) {
            stringResource(R.string.rd_translation_on)
        } else {
            val pair = stringResource(
                R.string.st_pt_pair_fmt,
                activeMode.source.uppercase(Locale.ROOT),
                activeMode.target.uppercase(Locale.ROOT),
            )
            pair + " · " + providerLabel(activeMode.provider)
        }
    }
    val loadingSuffix = stringResource(R.string.rd_translation_loading)
    val activeChapterUrl = documents[activeChapterIndex]?.chapterUrl.orEmpty()
    val hasPair = mode?.hasPair == true
    val chapterReady = statuses[activeChapterIndex] is ChapterLoadStatus.Ready
    // Raw state, not the painted map: a running request with a config key the
    // page currently hides still blocks the retry, or the tap would cancel it.
    val activeTranslating =
        translations[activeChapterUrl]?.status == ReaderTranslationStatus.Loading
    val failedSuffix = stringResource(R.string.rd_translation_failed)
    val localNetworkSuffix = stringResource(R.string.rd_translation_local_network)
    val cleartextSuffix = stringResource(R.string.rd_translation_cleartext)
    val originalUnavailable = stringResource(R.string.rd_original_unavailable)
    val labelFor: (Int) -> String? = remember(
        translationLabel,
        documents,
        visibleTranslations,
        retranslatingChapters,
        loadingSuffix,
        failedSuffix,
        localNetworkSuffix,
        cleartextSuffix,
        originalUnavailable,
    ) {
        { chapterIndex ->
            translationLabel?.let { base ->
                val translation = documents[chapterIndex]?.chapterUrl
                    ?.let { visibleTranslations[it] }
                val status = when (translation?.status) {
                    ReaderTranslationStatus.Loading -> " · $loadingSuffix"
                    ReaderTranslationStatus.Failed -> " · " + when (translation.failure) {
                        ReaderTranslationFailure.LocalNetworkRequired -> localNetworkSuffix
                        ReaderTranslationFailure.CleartextNotAllowed -> cleartextSuffix
                        null -> failedSuffix
                    }
                    ReaderTranslationStatus.Ready, null -> ""
                }
                // A forced retry keeps the old text visible, so the status stays
                // Ready; the busy suffix is the only progress cue once the chrome
                // hides. A Loading status already shows it.
                val busy = if (chapterIndex in retranslatingChapters &&
                    translation?.status != ReaderTranslationStatus.Loading
                ) {
                    " · $loadingSuffix"
                } else {
                    ""
                }
                val notice = if (documents[chapterIndex]?.translationOnly == true) {
                    " · $originalUnavailable"
                } else {
                    ""
                }
                base + status + busy + notice
            }
        }
    }
    return ReaderTranslationLabels(
        translationLabel = translationLabel,
        loadingSuffix = loadingSuffix,
        failedSuffix = failedSuffix,
        hasPair = hasPair,
        activeChapterUrl = activeChapterUrl,
        activeTranslating = activeTranslating,
        chapterReady = chapterReady,
        labelFor = labelFor,
    )
}

/**
 * Forces a fresh translation of the active chapter (novel or manga lettering)
 * while guarding against a second tap in the same frame.
 */
internal fun retranslateChapterAction(
    scope: CoroutineScope,
    context: Context,
    graph: ReaderUiGraph,
    store: ReaderSessionStore,
    bookUrl: String,
    isManga: Boolean,
    activeIsTranslationOnly: Boolean,
    chapterUrl: String,
    mangaPages: List<ReaderBlock>,
    retranslatingChapters: MutableState<Set<Int>>,
    retranslateFailedMessage: String,
    originalReloadFailedMessage: String,
): () -> Unit = {
    val index = store.state.value.activeChapterIndex
    // Set synchronously so a second tap in the same frame sees
    // the button disabled, before any coroutine runs.
    if (index !in retranslatingChapters.value) {
        retranslatingChapters.value = retranslatingChapters.value + index
        EiLog.event(
            "reader",
            "retranslate-start",
            "chapter" to index,
        )
        scope.launch {
            try {
                val failure = try {
                    if (isManga) {
                        if (graph.retranslateMangaChapter(bookUrl, index, chapterUrl, mangaPages.map { it.imageRef.orEmpty() })) {
                            null
                        } else {
                            retranslateFailedMessage
                        }
                    } else {
                        // Cached-only chapter: the original has to be
                        // recovered first, and that failure is not a
                        // translation failure.
                        val originalReady = !activeIsTranslationOnly ||
                            store.reloadActiveChapter(allowTranslationOnly = false)
                        if (!originalReady) {
                            originalReloadFailedMessage
                        } else if (!graph.translation.retranslateChapter(bookUrl, index)) {
                            retranslateFailedMessage
                        } else {
                            null
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    EiLog.w(
                        "reader",
                        "retranslate failed chapter=$index " +
                            "error=${error::class.simpleName}",
                    )
                    retranslateFailedMessage
                }
                EiLog.event(
                    "reader",
                    "retranslate-done",
                    "chapter" to index,
                    "ok" to (failure == null),
                )
                failure?.let {
                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                }
            } finally {
                // Runs on the scope's main dispatcher for both normal
                // completion and cancellation (the old invokeOnCompletion
                // mutated Compose state outside main).
                retranslatingChapters.value = retranslatingChapters.value - index
            }
        }
    }
}
