package dev.eireader.feature.tts.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eireader.feature.tts.R
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.feature.tts.TtsStatus
import dev.eireader.uikit.EiIconButton

internal enum class TtsMiniPlayerAction { PlayPause, PrevParagraph, NextParagraph, StartHere, Settings, Stop }

internal const val TtsMiniPlayerActionDp = 48
// Dock row width left on a 360dp phone after screen/dock/sheet padding.
internal const val TtsMiniPlayerAvailableWidthDp = 304

// At most five 48dp slots fit the dock row on a 360dp phone. Idle keeps the
// start entry; a live session swaps it for paragraph skips and Stop.
internal fun ttsMiniPlayerActions(session: Boolean, hasSettings: Boolean): List<TtsMiniPlayerAction> =
    buildList {
        add(TtsMiniPlayerAction.PlayPause)
        if (session) {
            add(TtsMiniPlayerAction.PrevParagraph)
            add(TtsMiniPlayerAction.NextParagraph)
        } else {
            add(TtsMiniPlayerAction.StartHere)
        }
        if (hasSettings) add(TtsMiniPlayerAction.Settings)
        if (session) add(TtsMiniPlayerAction.Stop)
    }

internal fun ttsMiniPlayerFits(session: Boolean, hasSettings: Boolean): Boolean =
    ttsMiniPlayerActions(session, hasSettings).size * TtsMiniPlayerActionDp <=
        TtsMiniPlayerAvailableWidthDp

/**
 * Compact player hosted by the reader's bottom dock. Every action uses a real
 * 48dp slot so the bar never overflows a 360dp phone; the idle row keeps the
 * visible-paragraph Start here shortcut. Stop clears the TTS session.
 */
@Composable
fun TtsMiniPlayer(
    status: TtsStatus,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onStartHere: () -> Unit,
    onPrevParagraph: () -> Unit,
    onNextParagraph: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    val playing = status == TtsStatus.Playing || status == TtsStatus.Loading
    val session = playing || status == TtsStatus.Paused
    val actions = ttsMiniPlayerActions(session = session, hasSettings = onOpenSettings != null)
    val shape = RoundedCornerShape(EiRadius.Large)
    val accent = MaterialTheme.colorScheme.primary
    val stopDescription = stringResource(R.string.rd_tts_stop)

    // Thin bar: at most five 48dp slots. Chapter number and progress live in
    // the reader chrome, not here (FR-054/FR-055).
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.16f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            actions.forEach { action ->
                when (action) {
                    TtsMiniPlayerAction.PlayPause -> TtsPlayPauseButton(
                        playing = playing,
                        onClick = onToggle,
                        size = 40.dp,
                        iconSize = 22.dp,
                    )
                    TtsMiniPlayerAction.PrevParagraph -> MiniIconAction(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        description = stringResource(R.string.rd_tts_prev_paragraph),
                        onClick = onPrevParagraph,
                    )
                    TtsMiniPlayerAction.NextParagraph -> MiniIconAction(
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        description = stringResource(R.string.rd_tts_next_paragraph),
                        onClick = onNextParagraph,
                    )
                    TtsMiniPlayerAction.StartHere -> MiniIconAction(
                        icon = Icons.Filled.TouchApp,
                        description = stringResource(R.string.rd_tts_start_here),
                        onClick = onStartHere,
                    )
                    TtsMiniPlayerAction.Settings -> onOpenSettings?.let { openSettings ->
                        MiniIconAction(
                            icon = Icons.Filled.Settings,
                            description = stringResource(R.string.rd_tts_floating_settings),
                            onClick = openSettings,
                        )
                    }
                    TtsMiniPlayerAction.Stop -> MiniStopButton(
                        stopDescription = stopDescription,
                        onStop = onStop,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    EiIconButton(
        icon = icon,
        contentDescription = description,
        onClick = onClick,
        enabled = enabled,
        tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
        iconSize = 20.dp,
    )
}

@Composable
private fun MiniStopButton(
    stopDescription: String,
    onStop: () -> Unit,
) {
    // Closes the TTS session: a larger red circle with a cross inside a 48dp
    // touch slot so the button is comfortable to hit in the thin bar.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(EiSize.Touch)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onStop)
            .semantics { contentDescription = stopDescription },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.error),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
