package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.TranslationSearchHit
import dev.eireader.data.library.normalizeTranslationSearchQuery
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

internal const val TranslationSearchPageSize = 30

// Full-text search over the translated blocks the reader already cached. A hit
// is a chapter to jump to, so the scan runs on IO after a short debounce
// instead of per keystroke.
@Composable
fun TranslationSearchScreen(
    contentPadding: PaddingValues,
    library: LibraryRepository,
    onOpenChapter: (bookUrl: String, chapterIndex: Int) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<TranslationSearchHit>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var visibleCount by remember { mutableIntStateOf(TranslationSearchPageSize) }
    val trimmed = normalizeTranslationSearchQuery(query)

    LaunchedEffect(trimmed) {
        // Never highlight a new query against stale hits while the debounce runs.
        hits = emptyList()
        visibleCount = TranslationSearchPageSize
        searched = false
        if (trimmed.length < 2) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        delay(350)
        // A newer keystroke cancels this effect; the cancelled query's result
        // never reaches the state below.
        try {
            hits = withContext(Dispatchers.IO) { library.searchTranslationBlocks(trimmed) }
            searched = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // A failed scan reads as no results instead of crashing the screen.
            hits = emptyList()
            searched = true
        } finally {
            if (isActive) loading = false
        }
    }

    SettingsPage(contentPadding) {
        item(key = "search") {
            EiCard(contentPadding = PaddingValues(EiSpace.S)) {
                EiSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.st_ts_search),
                    onClear = { query = "" },
                    modifier = Modifier.fillMaxWidth(),
                    plate = false,
                )
            }
        }
        item(key = "results") {
            EiCard(contentPadding = PaddingValues(0.dp)) {
                when {
                    loading -> ResultLabel(stringResource(R.string.st_ts_loading))
                    searched && hits.isEmpty() -> EiEmptyState(
                        title = stringResource(R.string.st_ts_no_match),
                        actionLabel = stringResource(R.string.st_ts_clear_search),
                        onAction = { query = "" },
                        modifier = Modifier.padding(EiSpace.L),
                    )
                    hits.isEmpty() -> ResultLabel(stringResource(R.string.st_ts_hint))
                    else -> {
                        ResultLabel(stringResource(R.string.st_ts_count_fmt, hits.size))
                        val shown = hits.take(visibleCount)
                        shown.forEachIndexed { index, hit ->
                            if (index > 0) EiRowDivider()
                            val accent = LocalEiExtraColors.current.accent
                            val snippet = translationSnippet(hit.translatedText, trimmed)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = EiSize.Row)
                                    .clickable(role = Role.Button) { onOpenChapter(hit.bookUrl, hit.chapterIndex) }
                                    .padding(
                                        horizontal = EiSpace.L,
                                        vertical = EiSpace.S,
                                    ),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.st_ts_hit_fmt,
                                        hit.bookTitle,
                                        hit.chapterTitle,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalEiExtraColors.current.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = remember(snippet, trimmed, accent) {
                                        highlightMatches(
                                            snippet,
                                            trimmed,
                                            SpanStyle(color = accent, fontWeight = FontWeight.SemiBold),
                                        )
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (hits.size > shown.size) {
                            EiRowDivider()
                            EiButton(
                                style = EiButtonStyle.Secondary,
                                onClick = {
                                    visibleCount = (visibleCount + TranslationSearchPageSize)
                                        .coerceAtMost(hits.size)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(EiSpace.M),
                            ) {
                                Text(text = stringResource(R.string.st_ts_show_more))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalEiExtraColors.current.muted,
        modifier = Modifier.padding(EiSpace.L),
    )
}

/**
 * A block can be long; show the match with context instead of its first line.
 * Falls back to the head when the match is not found (ASCII-only LIKE folds
 * case, so this repeats the search with ignoreCase).
 */
internal fun translationSnippet(text: String, query: String, radius: Int = 80): String {
    val flat = normalizeTranslationSearchQuery(InlineMarkup.parse(text).text)
    if (flat.length <= radius * 2) return flat
    val match = flat.indexOf(normalizeTranslationSearchQuery(query), ignoreCase = true)
    if (match < 0) return flat.take(radius * 2) + "…"
    val start = (match - radius / 2).coerceIn(0, flat.length - radius * 2)
    val end = (start + radius * 2).coerceAtMost(flat.length)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < flat.length) "…" else ""
    return prefix + flat.substring(start, end) + suffix
}

/** Highlights every case-insensitive occurrence of [query] inside a snippet. */
internal fun highlightMatches(text: String, query: String, style: SpanStyle): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var from = 0
        while (from <= text.length - q.length) {
            val index = text.indexOf(q, from, ignoreCase = true)
            if (index < 0) break
            addStyle(style, index, index + q.length)
            from = index + q.length
        }
    }
}
