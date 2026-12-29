package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.data.setMasterGlossaryEnabled
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.uikit.EiActionRow
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSwitchRow

// Hub for the two text-level helpers: the per-book Glossary (prompt hints)
// and Term replacement (global + per-book literal rules). Per-book glossaries
// live behind Book tools / the translation panel, not in Settings.
@Composable
fun TerminologySettingsScreen(
    contentPadding: PaddingValues,
    onOpen: (String) -> Unit,
) {
    val s = AppSettings
    val enabledRules = s.globalRegexRules.count { it.enabled }
    val totalRules = s.globalRegexRules.size
    val applyLabel = stringResource(
        when (s.regexApplyTo(null)) {
            RegexRuleScope.Both -> R.string.st_rx_scope_both
            RegexRuleScope.Original -> R.string.st_rx_scope_original
            RegexRuleScope.Translation -> R.string.st_rx_scope_translation
        },
    )
    SettingsPage(contentPadding) {
        item(key = "glossary") {
            EiSectionCard(
                title = stringResource(R.string.st_glossary),
                description = stringResource(R.string.st_terms_glossary_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.st_terms_glossary_switch),
                    subtitle = stringResource(
                        if (s.glossaryEnabled) {
                            R.string.st_glossary_summary_on
                        } else {
                            R.string.st_glossary_summary_off
                        },
                    ),
                    checked = s.glossaryEnabled,
                    onChange = { setMasterGlossaryEnabled(it) },
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.glossary_auto_enable_title),
                    subtitle = stringResource(R.string.glossary_auto_enable_summary),
                    checked = AppSettings.autoEnableGlossaryTerms,
                    onChange = { AppSettings.autoEnableGlossaryTerms = it },
                )
                EiRowDivider()
                SettingsHint(stringResource(R.string.st_terms_glossary_books_hint))
            }
        }
        item(key = "replace") {
            EiSectionCard(
                title = stringResource(R.string.st_regex),
                description = stringResource(R.string.st_terms_replace_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                EiActionRow(
                    icon = Icons.Filled.FindReplace,
                    title = stringResource(R.string.st_terms_global_rules),
                    subtitle = stringResource(
                        R.string.st_terms_global_rules_fmt,
                        enabledRules,
                        totalRules,
                        applyLabel,
                    ),
                    onClick = { onOpen(SettingsRoutes.Regex) },
                )
                EiRowDivider()
                SettingsHint(stringResource(R.string.st_terms_replace_languages_hint))
            }
        }
    }
}
