package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.di.ReaderGraph
import dev.eireader.feature.reader.ReaderMode
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.ui.MangaReadingControls
import dev.eireader.feature.reader.ui.ReaderReadingControls
import dev.eireader.feature.reader.ui.ReaderStyleAssetTracker
import dev.eireader.feature.reader.ui.ReaderStyleControls
import dev.eireader.feature.reader.ui.releaseReplacedStyleAssets
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsPage
import kotlinx.coroutines.delay

// Sliders fire on every tick; one short pause after the last tick is one
// SharedPreferences write instead of dozens per drag.
private const val StyleCommitDelayMs = 300L

// Reader: typography, layout, colors, reading switches, reading mode and
// manga. Edits stay in a local draft and commit to the shared config after a
// short pause; the reader's Style sheet keeps only visual style, while reading
// switches live in More. Daily goal lives on Dashboard/Stats, not here.
@Composable
fun ReaderSettingsScreen(
    contentPadding: PaddingValues,
    readerGraph: ReaderGraph,
) {
    val config by readerGraph.config.config.collectAsState()
    val styleAssets = remember { ReaderStyleAssetTracker() }
    val (style, updateStyle) = rememberDebouncedDraft(
        current = config.style,
        onCommit = { next ->
            val previous = readerGraph.config.config.value.style
            readerGraph.config.setStyle(next)
            releaseReplacedStyleAssets(previous, next, readerGraph.assets)
            styleAssets.releaseUnreferenced(next, readerGraph.assets)
        },
        // Reverting inside the debounce window or leaving without a pending
        // commit must still delete files imported by the abandoned draft.
        onDiscard = { styleAssets.releaseUnreferenced(it, readerGraph.assets) },
    )
    val (mangaStyle, updateMangaStyle) = rememberDebouncedDraft(
        current = config.mangaStyle,
        onCommit = readerGraph.config::setMangaStyle,
    )
    SettingsPage(contentPadding) {
        item(key = "reader-style") {
            ReaderStyleControls(
                style = style,
                onStyleChange = updateStyle,
                onReset = { updateStyle(ReaderStyle.Default) },
                assets = readerGraph.assets,
                // Files are removed only once the debounced draft is persisted,
                // so dying inside the 300 ms window cannot orphan the saved style.
                deferAssetDeletion = true,
                onFontImported = styleAssets::trackFont,
                onBackgroundImported = styleAssets::trackBackground,
            )
        }
        item(key = "reader-reading") {
            ReaderReadingControls(
                style = style,
                onStyleChange = updateStyle,
            )
        }
        item(key = "reader-mode") {
            EiSectionCard(
                title = stringResource(R.string.rd_mode),
                contentPadding = PaddingValues(EiSpace.L),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    EiFilterChip(
                        selected = config.mode == ReaderMode.Feed,
                        onClick = { readerGraph.config.setMode(ReaderMode.Feed) },
                        label = stringResource(R.string.rd_mode_feed),
                    )
                    EiFilterChip(
                        selected = config.mode == ReaderMode.Paged,
                        onClick = { readerGraph.config.setMode(ReaderMode.Paged) },
                        label = stringResource(R.string.rd_mode_paged),
                    )
                }
            }
        }
        item(key = "reader-manga") {
            MangaReadingControls(
                mangaStyle = mangaStyle,
                onMangaStyleChange = updateMangaStyle,
            )
        }
    }
}

private class SyncedValue<T>(var value: T)

// Draft state that follows external changes but debounces user edits before
// persisting them; disposing inside the debounce window flushes the last edit.
// Own commits are recognized via `synced` so they never reset a newer draft.
// `onDiscard` hands the persisted style back when an edit is reverted or the
// page leaves with nothing pending, so abandoned draft assets are cleaned up.
@Composable
private fun <T> rememberDebouncedDraft(
    current: T,
    onCommit: (T) -> Unit,
    onDiscard: (T) -> Unit = {},
): Pair<T, (T) -> Unit> {
    val commit by rememberUpdatedState(onCommit)
    val discard by rememberUpdatedState(onDiscard)
    var draft by remember { mutableStateOf(current) }
    var edited by remember { mutableStateOf(false) }
    val synced = remember { SyncedValue(current) }
    val editedNow by rememberUpdatedState(edited)
    LaunchedEffect(current) {
        val previous = synced.value
        if (current != previous) {
            synced.value = current
            if (!editedNow || draft == previous) {
                if (editedNow) discard(current)
                draft = current
                edited = false
            }
        }
    }
    LaunchedEffect(draft) {
        if (!editedNow) return@LaunchedEffect
        if (draft == synced.value) {
            edited = false
            discard(draft)
            return@LaunchedEffect
        }
        delay(StyleCommitDelayMs)
        val pending = draft
        synced.value = pending
        edited = false
        commit(pending)
    }
    DisposableEffect(Unit) {
        onDispose { if (edited) commit(draft) else discard(draft) }
    }
    return draft to { value ->
        if (value != draft) {
            draft = value
            edited = true
        }
    }
}
