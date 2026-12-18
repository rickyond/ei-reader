package dev.eireader.uikit

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

// One progress language: a thin accent ring/bar on the Atelier track. Media
// overlays and the reader pass their own ink because they sit on a fixed
// backdrop instead of a theme surface.
@Composable
fun EiSpinner(
    modifier: Modifier = Modifier,
    color: Color = LocalEiExtraColors.current.accent,
    strokeWidth: Dp = EiSpace.Xxs,
    trackColor: Color = Color.Transparent,
    progress: (() -> Float)? = null,
) {
    if (progress == null) {
        CircularProgressIndicator(
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth,
            trackColor = trackColor,
        )
    } else {
        CircularProgressIndicator(
            progress = { progress().coerceIn(0f, 1f) },
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth,
            trackColor = trackColor,
        )
    }
}

@Composable
fun EiLinearProgress(
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    color: Color = LocalEiExtraColors.current.accent,
    trackColor: Color = color.copy(alpha = 0.16f),
) {
    if (progress == null) {
        LinearProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor,
        )
    } else {
        LinearProgressIndicator(
            progress = { progress().coerceIn(0f, 1f) },
            modifier = modifier,
            color = color,
            trackColor = trackColor,
        )
    }
}
