package dev.eireader.feature.tts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eireader.feature.tts.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiIconButton

// Speed/pitch row with a 48dp tap-to-reset value label (same pattern as the
// reader's SettingsSliderRow): the draft slider lives in `content`.
@Composable
internal fun TtsSliderRow(
    label: String,
    valueText: String,
    resetDescription: String,
    enabled: Boolean,
    onReset: () -> Unit,
    content: @Composable () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = EiSize.Touch)
            .padding(vertical = EiSpace.Xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(min = EiSize.SliderLabelWidth),
        )
        Spacer(Modifier.width(EiSpace.M))
        Box(Modifier.weight(1f)) { content() }
        Spacer(Modifier.width(EiSpace.S))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = EiSize.Touch)
                .widthIn(min = EiSize.Touch)
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = resetDescription,
                    onClick = onReset,
                ),
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (enabled) extra.accent else extra.muted,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

// Inline preview toggle on each voice-slot row: starts the slot preview and
// turns into Stop so a running preview can always be stopped from here.
@Composable
internal fun VoicePreviewAction(
    previewing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    EiIconButton(
        icon = if (previewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
        contentDescription = stringResource(
            if (previewing) R.string.rd_tts_stop else R.string.rd_tts_voice_preview,
        ),
        onClick = onClick,
        enabled = enabled,
        tint = LocalEiExtraColors.current.muted,
    )
}


@Composable
internal fun TtsPlayPauseButton(
    playing: Boolean,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 56.dp,
    iconSize: androidx.compose.ui.unit.Dp = 28.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(maxOf(size, EiSize.Touch))
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        ) {
            Icon(
                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(
                    if (playing) R.string.rd_tts_action_pause else R.string.rd_tts_action_play,
                ),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}


@Composable
internal fun TtsInlineLoading(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = EiSpace.S),
    ) {
        EiSpinner(
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(EiSpace.S))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
