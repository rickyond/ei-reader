package dev.mirutime.app.features.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.data.library.LibraryRepository
import dev.mirutime.data.library.TranslationSearchHit
import dev.mirutime.uikit.LocalMiruExtraColors
import dev.mirutime.uikit.MiruCard
import dev.mirutime.uikit.MiruRowDivider
import dev.mirutime.uikit.MiruSearchBar
import dev.mirutime.uikit.MiruSpace
import dev.mirutime.uikit.SettingsPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Full-text search over the translated blocks the reader already cached (the
// translation memory screen only searches the recent-block cache). A hit is a
// chapter to jump to, so the scan runs on IO after a short debounce instead of
// per keystroke.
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
    val trimmed = query.trim()

    LaunchedEffect(trimmed) {
        if (trimmed.length < 2) {
            loading = false
            searched = false
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        loading = true
        // A newer keystroke cancels this effect; the cancelled query's result
        // never reaches the state below.
        hits = withContext(Dispatchers.IO) { library.searchTranslationBlocks(trimmed) }
        loading = false
        searched = true
    }

    SettingsPage(contentPadding) {
        item(key = "search") {
            MiruCard(contentPadding = PaddingValues(MiruSpace.S)) {
                MiruSearchBar(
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
            MiruCard(contentPadding = PaddingValues(0.dp)) {
                when {
                    loading -> ResultLabel(stringResource(R.string.st_ts_loading))
                    searched && hits.isEmpty() ->
                        ResultLabel(stringResource(R.string.st_ts_no_match))
                    hits.isEmpty() -> ResultLabel(stringResource(R.string.st_ts_hint))
                    else -> {
                        ResultLabel(stringResource(R.string.st_ts_count_fmt, hits.size))
                        hits.forEachIndexed { index, hit ->
                            if (index > 0) MiruRowDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenChapter(hit.bookUrl, hit.chapterIndex) }
                                    .padding(
                                        horizontal = MiruSpace.L,
                                        vertical = MiruSpace.S,
                                    ),
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.st_ts_hit_fmt,
                                        hit.bookTitle,
                                        hit.chapterTitle,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalMiruExtraColors.current.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = translationSnippet(hit.translatedText, trimmed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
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
        color = LocalMiruExtraColors.current.muted,
        modifier = Modifier.padding(MiruSpace.L),
    )
}

/**
 * A block can be long; show the match with context instead of its first line.
 * Falls back to the head when the match is not found (ASCII-only LIKE folds
 * case, so this repeats the search with ignoreCase).
 */
internal fun translationSnippet(text: String, query: String, radius: Int = 80): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    if (flat.length <= radius * 2) return flat
    val match = flat.indexOf(query, ignoreCase = true)
    if (match < 0) return flat.take(radius * 2) + "…"
    val start = (match - radius / 2).coerceIn(0, flat.length - radius * 2)
    val end = (start + radius * 2).coerceAtMost(flat.length)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < flat.length) "…" else ""
    return prefix + flat.substring(start, end) + suffix
}
