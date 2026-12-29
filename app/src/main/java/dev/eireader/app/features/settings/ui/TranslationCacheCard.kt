package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.data.library.LibraryRepository
import dev.eireader.data.library.TranslationCacheStats
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsInfoRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Clear and reload are separate steps: a failed reload after a successful
// clear must not read as a failed clear, so the card falls back to zero counts
// and only reports the load error.
internal data class CacheClearOutcome(
    val clearFailed: Boolean,
    val reloadFailed: Boolean,
    val stats: TranslationCacheStats,
)

internal suspend fun clearCacheThenReload(
    clear: suspend () -> Unit,
    reload: suspend () -> TranslationCacheStats,
): CacheClearOutcome {
    try {
        clear()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        return CacheClearOutcome(
            clearFailed = true,
            reloadFailed = false,
            stats = TranslationCacheStats(0, 0),
        )
    }
    return try {
        CacheClearOutcome(clearFailed = false, reloadFailed = false, stats = reload())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        CacheClearOutcome(
            clearFailed = false,
            reloadFailed = true,
            stats = TranslationCacheStats(0, 0),
        )
    }
}

// Inline confirm panel state: reopening or cancelling a confirmation clears
// the previous failure so "Nothing was deleted" never shows before a new
// attempt. A failed clear keeps the panel open with the error; success closes.
internal data class CacheConfirmUiState(
    val confirming: Boolean = false,
    val clearFailed: Boolean = false,
) {
    fun open(): CacheConfirmUiState = CacheConfirmUiState(confirming = true, clearFailed = false)
    fun cancel(): CacheConfirmUiState = CacheConfirmUiState(confirming = false, clearFailed = false)
    fun startClear(): CacheConfirmUiState = copy(clearFailed = false)
    fun clearResult(failed: Boolean): CacheConfirmUiState =
        if (failed) copy(confirming = true, clearFailed = true)
        else CacheConfirmUiState(confirming = false, clearFailed = false)
}

// Persisted chapter translation cache: stats + clear with an inline confirm
// (no dialog, so this card never stacks a modal over the settings screen).
// Only non-removed chapters are counted/cleared by the repository.
@Composable
internal fun TranslationCacheCard(
    library: LibraryRepository,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    val scope = rememberCoroutineScope()
    var stats by remember { mutableStateOf<TranslationCacheStats?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf(CacheConfirmUiState()) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(library, reloadToken) {
        loading = true
        loadFailed = false
        try {
            stats = withContext(Dispatchers.IO) { library.translationCacheStats() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            loadFailed = true
        }
        loading = false
    }

    EiSectionCard(
        title = stringResource(R.string.st_tr_cache_title),
        description = stringResource(R.string.st_tr_cache_desc),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier,
    ) {
        val current = stats
        if (loading && current == null) {
            Text(
                text = stringResource(R.string.st_tr_cache_loading),
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
                modifier = Modifier.padding(horizontal = EiSpace.L, vertical = EiSpace.M),
            )
        }
        if (current != null) {
            SettingsInfoRow(
                title = stringResource(R.string.st_tr_cache_chapters),
                value = current.chapters.toString(),
            )
            EiRowDivider()
            SettingsInfoRow(
                title = stringResource(R.string.st_tr_cache_blocks),
                value = current.blocks.toString(),
            )
        }
        if (loadFailed) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
            ) {
                Text(
                    text = stringResource(R.string.st_tr_cache_load_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                EiButton(
                    style = EiButtonStyle.Secondary,
                    enabled = !loading,
                    onClick = { reloadToken += 1 },
                ) {
                    Text(stringResource(R.string.st_tr_cache_retry))
                }
            }
        }
        EiRowDivider()
        if (!panel.confirming) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
            ) {
                EiButton(
                    style = EiButtonStyle.Destructive,
                    enabled = current != null &&
                        (current.chapters > 0 || current.blocks > 0) &&
                        !clearing,
                    onClick = { panel = panel.open() },
                ) {
                    Text(stringResource(R.string.st_tr_cache_clear))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
            ) {
                Text(
                    text = stringResource(R.string.st_tr_cache_clear_confirm_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = stringResource(R.string.st_tr_cache_clear_confirm_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                )
                if (panel.clearFailed) {
                    Text(
                        text = stringResource(R.string.st_tr_cache_clear_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                    EiButton(
                        style = EiButtonStyle.Text,
                        enabled = !clearing,
                        onClick = { panel = panel.cancel() },
                    ) {
                        Text(stringResource(R.string.st_cancel))
                    }
                    EiButton(
                        style = EiButtonStyle.Destructive,
                        busy = clearing,
                        onClick = {
                            if (clearing) return@EiButton
                            clearing = true
                            panel = panel.startClear()
                            scope.launch {
                                val outcome = clearCacheThenReload(
                                    clear = {
                                        withContext(Dispatchers.IO) { library.clearTranslationCache() }
                                    },
                                    reload = {
                                        withContext(Dispatchers.IO) { library.translationCacheStats() }
                                    },
                                )
                                panel = panel.clearResult(outcome.clearFailed)
                                if (!outcome.clearFailed) {
                                    stats = outcome.stats
                                    loadFailed = outcome.reloadFailed
                                }
                                clearing = false
                            }
                        },
                    ) {
                        Text(stringResource(R.string.st_tr_cache_clear))
                    }
                }
            }
        }
    }
}
