package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

// One proportional slice of [EiStorageBar]. Labels and the formatted
// contentDescription are assembled by the screen (localized there).
data class EiStorageSlice(
    val label: String,
    val bytes: Long,
    val color: Color,
)

internal fun visibleStorageSlices(slices: List<EiStorageSlice>): List<EiStorageSlice> =
    slices.filter { it.bytes > 0L }

// Proportional storage bar shared by Downloads and Settings > Data: a rounded
// track split into one segment per non-empty slice. Decorative; TalkBack reads
// the summary passed in [contentDescription].
@Composable
fun EiStorageBar(
    slices: List<EiStorageSlice>,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val visible = remember(slices) { visibleStorageSlices(slices) }
    if (visible.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
        modifier = modifier
            .fillMaxWidth()
            .height(EiSize.StorageBarHeight)
            .clip(RoundedCornerShape(EiRadius.Split))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
            .clearAndSetSemantics { this.contentDescription = contentDescription },
    ) {
        visible.forEach { slice ->
            Box(
                modifier = Modifier
                    .weight(slice.bytes.toFloat())
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(EiRadius.Split))
                    .background(slice.color),
            )
        }
    }
}
