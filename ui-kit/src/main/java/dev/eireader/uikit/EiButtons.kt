package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp

enum class EiButtonStyle { Primary, InversePrimary, Secondary, Destructive, Text }

enum class EiIconButtonStyle { Bare, Plate }

internal fun EiButtonStyle.minVisualHeight(): Dp =
    if (this == EiButtonStyle.Primary || this == EiButtonStyle.InversePrimary) {
        EiSize.ButtonPrimary
    } else {
        EiSize.Button
    }

/** Visual/interaction only. Busy describes the caller's operation; it never changes enabled. */
@Composable
fun EiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EiButtonStyle = EiButtonStyle.Secondary,
    enabled: Boolean = true,
    busy: Boolean = false,
    contentDescription: String? = null,
    busyDescription: String? = null,
    leadingIcon: ImageVector? = null,
    ink: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = EiSpace.L, vertical = EiSpace.S),
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalEiExtraColors.current
    val shape = MaterialTheme.shapes.small
    val backing = when (style) {
        EiButtonStyle.Primary -> scheme.primary
        EiButtonStyle.InversePrimary -> scheme.onBackground
        EiButtonStyle.Secondary -> scheme.surfaceContainerLow
        EiButtonStyle.Destructive -> scheme.error
        EiButtonStyle.Text -> Color.Transparent
    }
    val baseInk = ink ?: when (style) {
        EiButtonStyle.Primary -> scheme.onPrimary
        EiButtonStyle.InversePrimary -> scheme.background
        EiButtonStyle.Secondary -> scheme.onSurface
        EiButtonStyle.Destructive -> scheme.onError
        EiButtonStyle.Text -> extra.accent
    }
    // A busy button keeps the active fill and ink even when the caller also
    // disables it: the spinner must read as progress, not as an idle disabled
    // control.
    val contentInk = if (enabled || busy) baseInk else scheme.onSurface.copy(alpha = 0.38f)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides EiSize.Touch) {
        Row(
            modifier = modifier
                .semantics(mergeDescendants = true) {
                    contentDescription?.let { this.contentDescription = it }
                    if (busy) {
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                        busyDescription?.let { stateDescription = it }
                    }
                }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .minimumInteractiveComponentSize()
                .heightIn(min = style.minVisualHeight())
                .defaultMinSize(minWidth = EiSize.Touch)
                .clip(shape)
                .background(
                    when {
                        enabled || busy -> backing
                        style == EiButtonStyle.Text -> Color.Transparent
                        else -> scheme.onSurface.copy(alpha = 0.12f)
                    },
                )
                .then(
                    if (style == EiButtonStyle.Secondary && (enabled || busy)) {
                        Modifier.border(EiSize.Stroke, scheme.outlineVariant, shape)
                    } else {
                        Modifier
                    },
                )
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S, Alignment.CenterHorizontally),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides contentInk,
                LocalTextStyle provides MaterialTheme.typography.labelLarge,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(EiSize.Indicator),
                        // A busy CTA is often disabled; keep the only activity
                        // cue above the 3:1 non-text contrast floor.
                        color = contentInk,
                        strokeWidth = EiSpace.Xxs,
                    )
                } else if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(EiSize.Icon))
                }
                content()
            }
        }
    }
}

@Composable
fun EiIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickLabel: String? = null,
    style: EiIconButtonStyle = EiIconButtonStyle.Bare,
    selected: Boolean? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyDescription: String? = null,
    stateDescription: String? = null,
    tint: Color? = null,
    iconSize: Dp = EiSize.Icon,
    contentAlignment: Alignment = Alignment.Center,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalEiExtraColors.current
    val shape = MaterialTheme.shapes.small
    val touchSize = if (compact) compactTouchTarget(EiSize.ControlCompact) else EiSize.Touch
    val visualSize = if (compact) EiSize.ControlCompact else EiSize.Control
    val ink = when {
        !busy && !enabled -> extra.muted.copy(alpha = 0.38f)
        tint != null -> tint
        selected == true && style == EiIconButtonStyle.Plate -> extra.onAccent
        selected == true -> extra.accent
        else -> scheme.onSurface
    }
    Box(
        modifier = modifier
            .size(touchSize)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                selected?.let { this.selected = it }
                if (busy) {
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }
                (stateDescription ?: if (busy) busyDescription else null)?.let {
                    this.stateDescription = it
                }
            }
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick),
        contentAlignment = contentAlignment,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .then(
                    if (style == EiIconButtonStyle.Plate) {
                        Modifier.background(if (selected == true) extra.accent else scheme.surfaceContainerLow, shape)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(EiSize.Indicator),
                    color = ink,
                    strokeWidth = EiSpace.Xxs,
                )
            } else {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(iconSize))
            }
        }
    }
}

// One accent plate for the single loud "create" action of an editor screen.
@Composable
fun EiFloatingActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalEiExtraColors.current
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        containerColor = extra.accent,
        contentColor = extra.onAccent,
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}
