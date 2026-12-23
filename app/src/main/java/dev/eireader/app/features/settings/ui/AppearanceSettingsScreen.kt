package dev.eireader.app.features.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.R as UiKitR
import dev.eireader.uikit.ThemeMode
import dev.eireader.uikit.ChoiceSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSlider
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.app.design.components.BackgroundPickerRails
import dev.eireader.app.design.components.ThemePickerRail
import dev.eireader.app.design.components.rememberThemePickerController
import dev.eireader.app.features.settings.data.AppLanguage
import dev.eireader.app.features.settings.data.AppSettings
import kotlin.math.roundToInt

// Appearance: app language + the theme picker rails (classic themes, ready
// made backgrounds from GitHub, the user's own backgrounds). The theme
// drives the real app theme; the language is applied by MainActivity's
// locale-wrapped base context and a recreate, so visible strings switch now.
@Composable
fun AppearanceSettingsScreen(
    contentPadding: PaddingValues,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    customBg: String?,
    bgLibrary: List<String>,
    onCustomBg: (String?) -> Unit,
    onRemoveBg: (String) -> Unit,
) {
    var languageSheet by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    val pickerController = rememberThemePickerController()

    SettingsPage(contentPadding) {
        item(key = "language") {
            EiSectionCard(
                title = stringResource(R.string.st_language),
                description = stringResource(R.string.st_language_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_language_app),
                    value = appLanguageLabel(AppSettings.appLanguage),
                    onClick = { languageSheet = true },
                )
            }
        }
        item(key = "scale") {
            EiSectionCard(
                title = stringResource(R.string.st_scale),
                description = stringResource(R.string.st_scale_desc),
                contentPadding = PaddingValues(horizontal = EiSpace.L, vertical = EiSpace.S),
            ) {
                ScaleSlider(
                    label = stringResource(R.string.st_text_scale),
                    value = AppSettings.textScale,
                    contentDescriptionRes = R.string.st_scale_a11y_fmt,
                    onChange = { AppSettings.textScale = it },
                )
                Spacer(modifier = Modifier.height(EiSpace.S))
                ScaleSlider(
                    label = stringResource(R.string.st_ui_scale),
                    value = AppSettings.uiScale,
                    contentDescriptionRes = R.string.st_ui_scale_a11y_fmt,
                    onChange = { AppSettings.uiScale = it },
                )
                if (AppSettings.textScale != 100 || AppSettings.uiScale != 100) {
                    EiButton(
                        style = EiButtonStyle.Text,
                        onClick = {
                            AppSettings.textScale = 100
                            AppSettings.uiScale = 100
                        },
                    ) {
                        Text(text = stringResource(R.string.st_scale_reset))
                    }
                }
            }
        }
        item(key = "theme") {
            EiSectionCard(
                title = stringResource(R.string.st_theme),
                description = stringResource(R.string.settings_appearance_desc),
                contentPadding = PaddingValues(EiSpace.L),
            ) {
                ThemePickerRail(
                    selected = themeMode,
                    controller = pickerController,
                    onSelect = onThemeMode,
                    modifier = Modifier.padding(0.dp),
                )
            }
        }
        item(key = "background") {
            EiSectionCard(
                title = stringResource(UiKitR.string.theme_section_backgrounds),
                description = stringResource(UiKitR.string.theme_section_backgrounds_desc),
                contentPadding = PaddingValues(EiSpace.L),
            ) {
                BackgroundPickerRails(
                    selected = themeMode,
                    customBg = customBg,
                    bgLibrary = bgLibrary,
                    controller = pickerController,
                    onSelect = onThemeMode,
                    onCustomBg = onCustomBg,
                    onRemoveBg = onRemoveBg,
                    modifier = Modifier.padding(0.dp),
                )
            }
        }
        item(key = "reset") {
            EiSectionCard(
                title = stringResource(R.string.st_reset),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_reset_defaults),
                    value = "",
                    onClick = { resetConfirm = true },
                )
            }
        }
    }

    if (languageSheet) {
        ChoiceSheet(
            title = stringResource(R.string.st_language_app),
            description = stringResource(R.string.st_language_sheet_desc),
            options = appLanguageOptions(),
            selected = AppSettings.appLanguage,
            onSelect = { code ->
                AppSettings.appLanguage = code
                languageSheet = false
                // MainActivity's LaunchedEffect(appLanguage) recreates once
                // when the attached resources still use the old language.
            },
            onClose = { languageSheet = false },
        )
    }
    if (resetConfirm) {
        AppBottomSheet(
            title = stringResource(R.string.st_reset_confirm_title),
            description = stringResource(R.string.st_reset_confirm_desc),
            onClose = { resetConfirm = false },
            doneLabel = stringResource(R.string.st_reset_defaults),
            doneDanger = true,
            closeLabel = stringResource(R.string.st_cancel),
            onDone = {
                resetConfirm = false
                pickerController.cancelPendingPreset()
                AppSettings.appLanguage = AppLanguage.System
                AppSettings.textScale = 100
                AppSettings.uiScale = 100
                // Library files stay; only the active custom background is cleared.
                onCustomBg(null)
                onThemeMode(ThemeMode.Atelier)
            },
            content = {},
        )
    }
}

@Composable
private fun ScaleSlider(
    label: String,
    value: Int,
    @StringRes contentDescriptionRes: Int,
    onChange: (Int) -> Unit,
) {
    val extra = LocalEiExtraColors.current
    // Moving the slider must not change LocalDensity mid-gesture: Compose
    // resets every pointerInput on a density change, so the thumb would stop
    // after the first 5% step. The draft is applied once, on release.
    var draft by remember { mutableStateOf<Int?>(null) }
    val shown = draft ?: value
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.st_scale_value_fmt, shown),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = extra.accent,
            )
        }
        EiSlider(
            value = shown.toFloat(),
            onValueChange = {
                draft = ((it / 5f).roundToInt() * 5).coerceIn(50, 150)
            },
            valueRange = 50f..150f,
            steps = 19,
            contentDescription = stringResource(contentDescriptionRes, shown),
            onValueChangeFinished = {
                draft?.let(onChange)
                draft = null
            },
        )
    }
}
