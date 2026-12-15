package dev.mirutime.app.features.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.app.features.translation.data.TranslationMemory
import dev.mirutime.uikit.LocalMiruExtraColors
import dev.mirutime.uikit.MiruCard
import dev.mirutime.uikit.MiruRowDivider
import dev.mirutime.uikit.MiruSearchBar
import dev.mirutime.uikit.MiruSectionCard
import dev.mirutime.uikit.MiruSpace
import dev.mirutime.uikit.SettingsPage

// Translation memory: the bounded block cache chapters of one book share.
// Keys are hashes, so only the stored translation is shown; search filters it
// and any row can be dropped. Clearing everything is confirmed first.
@Composable
fun TranslationMemoryScreen(contentPadding: PaddingValues) {
    var query by remember { mutableStateOf("") }
    // Bumped after every mutation so the list is re-read from the store.
    var version by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val records = remember(version) { TranslationMemory.records() }
    val trimmedQuery = query.trim()
    val shown = remember(records, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            records
        } else {
            records.filter { it.value.contains(trimmedQuery, ignoreCase = true) }
        }
    }

    SettingsPage(contentPadding) {
        item(key = "search") {
            MiruCard(contentPadding = PaddingValues(MiruSpace.S)) {
                MiruSearchBar(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.st_tm_search),
                    onClear = { query = "" },
                    modifier = Modifier.fillMaxWidth(),
                    plate = false,
                )
            }
        }
        item(key = "memory") {
            MiruSectionCard(
                title = stringResource(R.string.st_tm_title),
                description = stringResource(R.string.st_tm_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MiruSpace.L, vertical = MiruSpace.Xs),
                ) {
                    Text(
                        text = stringResource(R.string.st_tm_count_fmt, records.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalMiruExtraColors.current.muted,
                    )
                    Spacer(Modifier.weight(1f))
                    if (records.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }) {
                            Text(stringResource(R.string.st_tm_clear))
                        }
                    }
                }
                if (shown.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (records.isEmpty()) R.string.st_tm_empty else R.string.st_tm_no_match,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalMiruExtraColors.current.muted,
                        modifier = Modifier.padding(
                            start = MiruSpace.L,
                            end = MiruSpace.L,
                            bottom = MiruSpace.L,
                        ),
                    )
                }
                shown.forEachIndexed { index, record ->
                    if (index > 0) MiruRowDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = MiruSpace.L, end = MiruSpace.S, top = MiruSpace.S, bottom = MiruSpace.S),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = record.value,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (record.chapters.isNotEmpty()) {
                                Text(
                                    text = stringResource(
                                        R.string.st_tm_chapters_fmt,
                                        record.chapters.size,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalMiruExtraColors.current.muted,
                                )
                            }
                        }
                        IconButton(onClick = {
                            TranslationMemory.remove(record.key)
                            version++
                        }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.st_delete),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.st_tm_clear_title)) },
            text = { Text(stringResource(R.string.st_tm_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    TranslationMemory.clearAll()
                    confirmClear = false
                    version++
                }) {
                    Text(stringResource(R.string.st_tm_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.st_cancel))
                }
            },
        )
    }
}
