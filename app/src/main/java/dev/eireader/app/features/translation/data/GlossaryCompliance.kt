package dev.eireader.app.features.translation.data

import dev.eireader.data.library.ChapterTranslationIdentityRow
import dev.eireader.translator.LanguageCode
import dev.eireader.translator.ProviderId

/** Cache identity the reader uses; a stored row must match all of it to count. */
data class TranslationCacheIdentity(
    val source: String,
    val target: String,
    val provider: String,
    val promptHash: String,
    val pipelineVersion: String,
)

/** One chapter whose every COMPLETE translation predates the current glossary. */
data class StaleTranslationChapter(val index: Int, val title: String)

/** What the book's stored translations look like against the current identity. */
data class GlossaryCheckResult(
    val translatedChapters: Int,
    val stale: List<StaleTranslationChapter>,
)

/** The identity a new request would persist now, or null when the mode is unusable. */
fun translationCacheIdentity(config: ChapterTranslationConfig): TranslationCacheIdentity? {
    val mode = config.mode
    if (!mode.hasPair) return null
    val source = runCatching { LanguageCode.parse(mode.source) }.getOrNull() ?: return null
    val target = runCatching { LanguageCode.parse(mode.target) }.getOrNull() ?: return null
    val provider = ProviderId.from(mode.provider) ?: return null
    return TranslationCacheIdentity(
        source = source.value,
        target = target.value,
        provider = provider.name,
        promptHash = ChapterTranslationPlanner.promptHash(config.prompt),
        pipelineVersion = ChapterTranslationPlanner.PIPELINE_VERSION,
    )
}

/**
 * Chapters whose stored text is no longer what the current config would produce.
 *
 * A chapter counts as current when one of its rows matches [identity] AND was
 * written at or after [glossaryEditedAt]. The prompt hash cannot carry the
 * glossary - it is excluded on purpose so harvesting a term does not invalidate
 * finished text - so "translated before the last glossary edit" is the signal
 * the reader cannot derive from the row itself.
 */
fun staleTranslationChapters(
    rows: List<ChapterTranslationIdentityRow>,
    identity: TranslationCacheIdentity,
    glossaryEditedAt: Long = 0,
): List<StaleTranslationChapter> {
    val current = rows
        .filter { it.matches(identity) && it.updatedAt >= glossaryEditedAt }
        .mapTo(HashSet()) { it.chapterIndex }
    return rows
        .filter { it.chapterIndex !in current }
        .distinctBy { it.chapterIndex }
        .map { StaleTranslationChapter(it.chapterIndex, it.chapterTitle) }
        .sortedBy { it.index }
}

private fun ChapterTranslationIdentityRow.matches(identity: TranslationCacheIdentity): Boolean =
    source == identity.source &&
        target == identity.target &&
        provider == identity.provider &&
        promptHash == identity.promptHash &&
        pipelineVersion == identity.pipelineVersion
