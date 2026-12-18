package dev.eireader.uikit

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// THE empty state for a list or a page: one title, one optional line of
// guidance, one optional action. Before this existed every screen invented its
// own (bare muted line, title + hint, title + button), so identical "nothing
// here" messages rendered at three different hierarchies.
//
// Layout only; caller owns the strings. The plate is the normal EiCard so an
// empty page still reads as part of the same surface system.
@Composable
fun EiEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    EiCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(top = EiSpace.Xs),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(EiSpace.M))
            EiButton(
                onClick = onAction,
                style = EiButtonStyle.Primary,
            ) {
                Text(text = actionLabel)
            }
        }
    }
}
