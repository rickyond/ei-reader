package dev.eireader.uikit

import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// Selection controls share one pair of token colours everywhere: accent /
// onAccent when on, muted ink with a visible border when off. M3 defaults fall
// back to primary/outline which drift on the photo palettes.
@Composable
fun EiSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extra = LocalEiExtraColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = extra.onAccent,
            checkedTrackColor = extra.accent,
            checkedBorderColor = extra.accent,
            checkedIconColor = extra.onAccent,
            uncheckedThumbColor = extra.muted,
            uncheckedTrackColor = extra.muted.copy(alpha = 0.32f),
            uncheckedBorderColor = extra.muted.copy(alpha = 0.55f),
            uncheckedIconColor = extra.muted,
            disabledCheckedThumbColor = extra.onAccent.copy(alpha = 0.70f),
            disabledCheckedTrackColor = extra.accent.copy(alpha = 0.40f),
            disabledCheckedBorderColor = extra.accent.copy(alpha = 0.40f),
            disabledCheckedIconColor = extra.onAccent.copy(alpha = 0.50f),
            disabledUncheckedThumbColor = extra.muted.copy(alpha = 0.60f),
            disabledUncheckedTrackColor = extra.muted.copy(alpha = 0.22f),
            disabledUncheckedBorderColor = extra.muted.copy(alpha = 0.40f),
        ),
    )
}

@Composable
fun EiCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extra = LocalEiExtraColors.current
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = CheckboxDefaults.colors(
            checkedColor = extra.accent,
            uncheckedColor = extra.muted,
            checkmarkColor = extra.onAccent,
            disabledCheckedColor = extra.accent.copy(alpha = 0.40f),
            disabledUncheckedColor = extra.muted.copy(alpha = 0.40f),
            disabledIndeterminateColor = extra.accent.copy(alpha = 0.40f),
        ),
    )
}

@Composable
fun EiRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val extra = LocalEiExtraColors.current
    RadioButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = RadioButtonDefaults.colors(
            selectedColor = extra.accent,
            unselectedColor = extra.muted,
            disabledSelectedColor = extra.accent.copy(alpha = 0.40f),
            disabledUnselectedColor = extra.muted.copy(alpha = 0.40f),
        ),
    )
}
