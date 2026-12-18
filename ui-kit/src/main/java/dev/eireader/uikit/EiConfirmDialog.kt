package dev.eireader.uikit

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

// One M3 confirmation dialog for destructive actions outside a sheet: title,
// one-line consequence, Cancel and a red confirm. Classic container role keeps
// the palette theme-safe (no default Material purple leak).
@Composable
fun EiConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    EiDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            EiButton(
                onClick = onConfirm,
                style = EiButtonStyle.Text,
                ink = if (destructive) MaterialTheme.colorScheme.error else null,
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            EiButton(onClick = onDismiss, style = EiButtonStyle.Text) {
                Text(text = cancelLabel)
            }
        },
    )
}
