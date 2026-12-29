package dev.eireader.feature.reader.api

import dev.eireader.app.features.reader.document.ReaderDocument
import dev.eireader.feature.reader.inlinePlainText
import dev.eireader.feature.reader.SavedReading
import dev.eireader.feature.reader.session.ReaderSessionStore
import dev.eireader.feature.reader.session.RestorePhase
import dev.eireader.feature.tts.TtsLanguage
import dev.eireader.feature.tts.TtsSession
import dev.eireader.feature.tts.TtsStatus

/**
 * Chapters the feed can show and therefore needs translated: the active one
 * first, then the prefetch window, then every previous chapter loaded behind
 * the anchor (nearest first). Translation state is per chapter, so submitting
 * the backlog cannot overwrite the active chapter.
 */
internal fun translationEnsureTargets(
    activeChapterIndex: Int,
    loadedChapterIndices: Collection<Int>,
    nextChapterIndex: Int? = activeChapterIndex + 1,
): List<Int> = buildList {
    add(activeChapterIndex)
    nextChapterIndex?.let(::add)
    addAll(loadedChapterIndices.filter { it < activeChapterIndex }.sortedDescending())
}.distinct()

/**
 * Re-parses the active chapter after original-rule edits and re-requests its
 * translation: the new parse changes the config key, so the cached entry is
 * hidden and nothing else queues the new request.
 */
internal suspend fun reloadActiveChapterForRules(
    store: ReaderSessionStore,
    translation: ReaderTranslationPort,
    bookUrl: String,
): Boolean {
    if (!store.reloadActiveChapter()) return false
    val state = store.state.value
    val document = state.documents[state.activeChapterIndex] ?: return true
    translation.ensureChapter(bookUrl, state.activeChapterIndex, document)
    return true
}

/**
 * Memoizes [ReaderTranslationPort.chapterConfigKey] per chapter URL. The key
 * hashes the whole block text, so recomputing every loaded chapter whenever
 * the document map changed was O(everything read so far). A different document
 * instance, mode or prompt invalidates the entry.
 */
internal class ChapterConfigKeyCache {
    private data class Entry(
        val document: ReaderDocument,
        val mode: ReaderTranslationMode?,
        val promptKey: String,
        val key: String?,
    )

    private val entries = HashMap<String, Entry>()

    fun keyFor(
        document: ReaderDocument,
        mode: ReaderTranslationMode?,
        promptKey: String,
        compute: (ReaderDocument) -> String?,
    ): String? {
        val cached = entries[document.chapterUrl]
        if (cached != null && cached.document === document &&
            cached.mode == mode && cached.promptKey == promptKey
        ) {
            return cached.key
        }
        val key = compute(document)
        entries[document.chapterUrl] = Entry(document, mode, promptKey, key)
        return key
    }

    /** Drops chapters that are no longer loaded. */
    fun retain(chapterUrls: Set<String>) {
        entries.keys.retainAll(chapterUrls)
    }
}

/**
 * Text the TTS should speak for a parallel layout. ORIGINAL_FIRST reads the
 * original, so translations must be withheld; TRANSLATION_FIRST reads the
 * translation when the chapter has one and falls back to the original (text and
 * voice) when it does not. Without the parallel layout the language follows the
 * translation map. Either way the voice follows the text that is spoken.
 */
internal data class TtsTextSource(val translations: Map<Int, String>, val language: TtsLanguage)

internal fun ttsTextSource(
    parallelEnabled: Boolean,
    parallelOrder: String,
    translations: Map<Int, String>?,
): TtsTextSource {
    val map = translations.orEmpty()
    // The voice follows the text that is actually spoken: a language with no
    // translated text (translation off, no pair, this chapter not translated)
    // is spoken as the original, whatever the parallel layout asks for.
    val language = when {
        parallelEnabled && parallelOrder == "ORIGINAL_FIRST" -> TtsLanguage.Original
        parallelEnabled && map.isEmpty() -> TtsLanguage.Original
        parallelEnabled -> TtsLanguage.Translation
        else -> TtsLanguage.from(map)
    }
    return TtsTextSource(
        if (language == TtsLanguage.Original) {
            emptyMap()
        } else {
            map.mapValues { (_, text) -> inlinePlainText(text) }
        },
        language,
    )
}

/**
 * Translations stay hidden unless the active mode has a complete pair.
 * Disabling translation leaves the controller cache intact, so the reader must
 * filter it out instead of showing translated text after the switch is off.
 */
fun visibleTranslations(
    mode: ReaderTranslationMode?,
    bookUrl: String,
    translations: Map<String, ReaderChapterTranslation>,
    expectedConfigKeys: Map<String, String> = emptyMap(),
): Map<String, ReaderChapterTranslation> {
    if (mode?.hasPair != true) return emptyMap()
    // Entries carry their owning book now; an entry from another book (or a
    // stale one with no owner) is never painted.
    return translations.filter { (chapterUrl, value) ->
        value.bookUrl == bookUrl &&
            (expectedConfigKeys[chapterUrl]?.let { it == value.configKey } ?: true)
    }
}

/**
 * A TTS session older than manual reading is stale. Same-spot sessions win
 * regardless of timestamp because TTS itself saves the reading anchor, so the
 * debounced position write is normally a few hundred ms newer than the cursor.
 */
internal fun isFreshTtsSession(session: TtsSession, progress: SavedReading?): Boolean {
    val anchor = progress?.anchor ?: return true
    val sameSpot = anchor.chapterUrl == session.chapterUrl &&
        anchor.blockId.index == session.blockIndex &&
        (anchor.sentenceIndex ?: session.sentenceIndex) == session.sentenceIndex
    return sameSpot || session.updatedAt >= progress.updatedAt
}

/** True while a chapter hand-off still targets the chapter the reader shows. */
internal fun ttsHandoffApplies(activeChapterIndex: Int, target: Int): Boolean =
    activeChapterIndex == target

/**
 * While TTS owns a cursor, a feed anchor from another chapter is a stale scroll
 * position (the list has not reached the spoken chapter yet) and must not pull
 * the session back. Within-chapter offsets always apply.
 */
internal fun shouldApplyReaderAnchor(
    ttsOwnsCursor: Boolean,
    handoffInProgress: Boolean,
    spokenChapterUrl: String?,
    anchorChapterUrl: String,
): Boolean = !handoffInProgress &&
    (!ttsOwnsCursor || spokenChapterUrl == null || anchorChapterUrl == spokenChapterUrl)

/**
 * Only speech that is actually moving owns the cursor. A paused session follows
 * the reader instead, so its anchor must be applied: dropping it froze the
 * active chapter, which in turn stopped the translation of the visible chapter.
 */
internal fun ttsGuardsReaderAnchor(status: TtsStatus): Boolean =
    status == TtsStatus.Playing || status == TtsStatus.Loading

/**
 * What a chapter change does to the TTS session: [Seek] moves a paused cursor
 * into the newly visible chapter, [Stop] ends running speech, [None] leaves
 * the session alone.
 */
internal enum class PausedFollow { None, Seek, Stop }

/**
 * A paused session follows the reader inside its own book. A session that
 * belongs to another book is left untouched: the controller is app-scoped and
 * outlives Back, so opening another book must not move its cursor.
 */
internal fun pausedFollowAction(
    status: TtsStatus,
    spokenChapterUrl: String?,
    visibleChapterUrl: String?,
    bookChapterUrls: Collection<String>,
): PausedFollow = when {
    spokenChapterUrl == null || visibleChapterUrl == null -> PausedFollow.None
    spokenChapterUrl == visibleChapterUrl -> PausedFollow.None
    status == TtsStatus.Paused -> {
        if (spokenChapterUrl in bookChapterUrls) PausedFollow.Seek else PausedFollow.None
    }
    else -> PausedFollow.Stop
}

/** Leaving the reader keeps a paused session alive; running audio must stop. */
internal fun shouldStopTtsOnExit(status: TtsStatus): Boolean = status != TtsStatus.Paused

/**
 * A "Listen" open starts TTS once the restored chapter is on screen. The
 * current status is deliberately not consulted: a previous paused or running
 * session must be taken over, not silently kept paused.
 */
internal fun shouldAutoStartTts(
    startTtsOnOpen: Boolean,
    alreadyStarted: Boolean,
    hasDocument: Boolean,
    restorePhase: RestorePhase,
): Boolean = startTtsOnOpen && !alreadyStarted && hasDocument && restorePhase == RestorePhase.Ready

/**
 * The button is available with an active language pair on a loaded chapter,
 * and stays disabled while that chapter's translation is already running, so
 * a second tap can never queue a duplicate request.
 */
internal fun retranslateAvailability(
    hasPair: Boolean,
    chapterReady: Boolean,
    translationLoading: Boolean,
): Boolean = hasPair && chapterReady && !translationLoading

/**
 * 1-based ordinal shown by the floating TTS player, matching the chrome. The
 * stored chapter index can have holes, so callers pass the list position; an
 * unknown position or empty chapter list renders no number (0).
 */
internal fun floatingChapterOrdinal(chapterPosition: Int, chapterCount: Int): Int =
    if (chapterCount > 0) chapterPosition + 1 else 0
