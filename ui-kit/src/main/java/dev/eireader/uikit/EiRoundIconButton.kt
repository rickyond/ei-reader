package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics

// THE single place for round icon buttons: 40dp visible plate inside a 48dp
// hit box (visual and touch sizes are separate by rule). Shape is a moderate
// 6dp radius — full ovals are banned app-wide. The disc is the plate with
// onSurface ink in every theme. A filter count rides as a badge; the count is
// exposed as the button's state description, not as a stray text node.
@Composable
fun EiRoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    busyDescription: String? = null,
    badgeCount: Int = 0,
    badgeContentDescription: String? = null,
) {
    val extra = LocalEiExtraColors.current
    Box(modifier) {
        EiIconButton(
            icon = icon,
            contentDescription = contentDescription,
            onClick = onClick,
            style = EiIconButtonStyle.Plate,
            enabled = enabled,
            busy = busy,
            busyDescription = busyDescription,
            stateDescription = badgeContentDescription
                ?: if (badgeCount > 0) {
                    if (badgeCount > 99) "99+" else badgeCount.toString()
                } else {
                    null
                },
        )
        if (badgeCount > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = EiSpace.S, end = EiSpace.Xxs)
                    .heightIn(min = EiSize.Indicator)
                    .widthIn(min = EiSize.Indicator)
                    .background(extra.accent, CircleShape)
                    .padding(horizontal = EiSpace.Xs)
                    .clearAndSetSemantics {},
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.onAccent,
                    maxLines = 1,
                )
            }
        }
    }
}
