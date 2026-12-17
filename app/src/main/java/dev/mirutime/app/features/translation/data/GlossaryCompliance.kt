package dev.mirutime.app.features.translation.data

import dev.mirutime.data.library.ChapterTranslationIdentityRow
import dev.mirutime.translator.LanguageCode
import dev.mirutime.translator.ProviderId

/** Cache identity the reader uses; a stored row must match all of it to count. */
data class TranslationCacheIdentity(
    val source: String,
    val target: String,
    val provider: String,
    val promptHash: String,
    val pipelineVersion: String,
)

/** One chapter whose every COMPLETE translation was made with an older identity. */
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
 * Chapters that have at least one COMPLETE translation but none matching
 * [identity]: the reader would translate them again, so the stored text
 * predates the current glossary/prompt. Rows of one chapter collapse to its
 * lowest index; [ChapterTranslationIdentityRow] already carries the title.
 */
fun staleTranslationChapters(
    rows: List<ChapterTranslationIdentityRow>,
    identity: TranslationCacheIdentity,
): List<StaleTranslationChapter> {
    val current = rows
        .filter { it.matches(identity) }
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
