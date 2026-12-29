package dev.eireader.uikit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

// One dock item: icon over a one-line label, 72dp wide on a 48dp touch box.
// Active reads from the accent; disabled dims both the icon and the label.
@Composable
fun EiDockAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    contentColor: Color? = null,
    labelColor: Color? = null,
    activeColor: Color? = null,
    stateDescription: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val restingInk = contentColor ?: scheme.onSurface
    val restingLabel = labelColor ?: scheme.onSurfaceVariant
    val activeInk = activeColor ?: scheme.primary
    val iconColor = when {
        !enabled -> restingInk.copy(alpha = 0.35f)
        active -> activeInk
        else -> restingInk
    }
    val textColor = when {
        !enabled -> restingLabel.copy(alpha = 0.35f)
        active -> activeInk
        else -> restingLabel
    }
    Column(
        modifier = modifier
            .width(72.dp)
            .heightIn(min = EiSize.Touch)
            .clip(RoundedCornerShape(EiRadius.Large))
            .semantics {
                selected = active
                stateDescription?.let { this.stateDescription = it }
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = EiSpace.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(EiSize.Icon),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
        )
    }
}
