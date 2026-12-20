package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsHint

/** One provider's keys, stored as a newline-separated string. */
internal fun parseKeyLines(raw: String): List<String> =
    raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

/** Only the last four characters stay visible; the rest never reaches the screen. */
internal fun maskKey(key: String): String =
    if (key.length <= 4) "••••" else "••••••" + key.takeLast(4)

/**
 * Editor for a provider's API keys. Multiple keys live in one newline-separated
 * string (the vault/backup format); the UI shows one masked row per key with
 * add/remove instead of a raw text box. Adding accepts several lines at once
 * so pasting a list still works.
 */
@Composable
internal fun ProviderKeysEditor(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    tip: String? = null,
    placeholder: String? = null,
) {
    val keys = remember(value) { parseKeyLines(value) }
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (keys.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.st_tr_key_count_fmt, keys.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.accent,
                )
            }
        }
        if (keys.isNotEmpty()) EiRowDivider()
        keys.forEachIndexed { index, key ->
            if (index > 0) EiRowDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(start = EiSpace.L, end = EiSpace.Xs),
            ) {
                Text(
                    text = maskKey(key),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                EiIconButton(
                    icon = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.st_delete),
                    onClick = {
                        val next = keys.toMutableList().apply { removeAt(index) }
                        onChange(next.joinToString("\n"))
                    },
                    style = EiIconButtonStyle.Plate,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (keys.isNotEmpty()) EiRowDivider()
        if (adding) {
            // Inline editor: a key is never worth stacking another modal on
            // top of the page or sheet the field already lives in.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L)
                    .padding(bottom = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.S),
            ) {
                EiTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = label,
                    placeholder = placeholder,
                    supportingText = stringResource(R.string.st_tr_key_add_hint),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 6,
                    revealable = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                    EiButton(
                        style = EiButtonStyle.Primary,
                        enabled = parseKeyLines(draft).isNotEmpty(),
                        onClick = {
                            val merged = (keys + parseKeyLines(draft)).distinct()
                            onChange(merged.joinToString("\n"))
                            adding = false
                            draft = ""
                        },
                    ) { Text(stringResource(R.string.st_save)) }
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = {
                            adding = false
                            draft = ""
                        },
                    ) { Text(stringResource(R.string.st_cancel)) }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
            ) {
                EiButton(
                    style = EiButtonStyle.Secondary,
                    leadingIcon = Icons.Filled.Add,
                    onClick = {
                        draft = ""
                        adding = true
                    },
                ) { Text(stringResource(R.string.st_tr_key_add)) }
            }
        }
        if (tip != null) SettingsHint(tip)
    }
}
