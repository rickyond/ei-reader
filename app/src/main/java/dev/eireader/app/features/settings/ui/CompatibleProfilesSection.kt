package dev.eireader.app.features.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.CompatibleProfile
import dev.eireader.app.features.settings.data.activeCompatibleProfile
import dev.eireader.app.features.settings.data.newProfileId
import dev.eireader.app.features.settings.data.removeProfile
import dev.eireader.app.features.settings.data.upsertProfile
import dev.eireader.app.features.translation.data.describeTranslationFailure
import dev.eireader.core.api.EiError
import dev.eireader.core.api.Outcome
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiIconButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsValueRow
import kotlinx.coroutines.launch

/**
 * Saved OpenAI-compatible endpoints (fork feature). Several stay stored and the
 * user switches the active one, so moving between a gateway, a local model and
 * a proxy never means retyping URL, model and key.
 */
@Composable
internal fun CompatibleProfilesSection() {
    val s = AppSettings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles = s.compatibleProfiles
    val active = activeCompatibleProfile(profiles, s.compatibleProfileId)
    var editing by remember { mutableStateOf<CompatibleProfile?>(null) }
    var testing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<String?>(null) }
    val okFormat = stringResource(R.string.st_tr_compatible_test_ok)
    val failedFormat = stringResource(R.string.st_tr_compatible_test_failed)
    val accent = LocalEiExtraColors.current.accent
    // A probe result belongs to the endpoint it ran against; switching clears it.
    LaunchedEffect(active?.id) { probeResult = null }

    val editingProfile = editing
    if (editingProfile != null) {
        // Endpoint editing replaces the list in place: a full page inside the
        // provider screen instead of stacking dialogs over the sheet.
        CompatibleProfileEditor(
            profile = editingProfile,
            canDelete = profiles.any { it.id == editingProfile.id },
            onBack = { editing = null },
            onSave = { saved ->
                s.compatibleProfiles = upsertProfile(s.compatibleProfiles, saved)
                s.compatibleProfileId = saved.id
                editing = null
            },
            onDelete = {
                s.compatibleProfiles = removeProfile(s.compatibleProfiles, editingProfile.id)
                if (s.compatibleProfileId == editingProfile.id) {
                    s.compatibleProfileId = s.compatibleProfiles.firstOrNull()?.id.orEmpty()
                }
                editing = null
            },
        )
        return
    }

    EiSectionCard(
        title = stringResource(R.string.st_tr_compatible_profiles_title),
        description = stringResource(R.string.st_tr_compatible_profiles_desc),
        contentPadding = PaddingValues(0.dp),
    ) {
        if (profiles.isEmpty()) {
            SettingsValueRow(
                title = stringResource(R.string.st_tr_compatible_empty),
                value = "",
                subtitle = stringResource(R.string.st_tr_compatible_empty_hint),
                onClick = { editing = newProfile(profiles) },
            )
        } else {
            profiles.forEachIndexed { index, profile ->
                if (index > 0) EiRowDivider()
                val isActive = profile.id == active?.id
                SettingsValueRow(
                    title = profile.label,
                    value = if (isActive) stringResource(R.string.st_tr_compatible_active) else "",
                    subtitle = profileSubtitle(profile),
                    onClick = { s.compatibleProfileId = profile.id },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                        ) {
                            if (!isActive) {
                                EiButton(
                                    style = EiButtonStyle.Secondary,
                                    onClick = { s.compatibleProfileId = profile.id },
                                ) { Text(stringResource(R.string.st_tr_compatible_use)) }
                            }
                            EiIconButton(
                                icon = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.st_edit),
                                style = EiIconButtonStyle.Plate,
                                tint = accent,
                                onClick = { editing = profile },
                            )
                        }
                    },
                )
            }
            EiRowDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
            ) {
                EiButton(
                    style = EiButtonStyle.Secondary,
                    leadingIcon = Icons.Filled.Add,
                    onClick = { editing = newProfile(profiles) },
                ) { Text(stringResource(R.string.st_tr_compatible_add)) }
            }
        }
        EiRowDivider()
        SettingsValueRow(
            title = stringResource(R.string.st_tr_compatible_test),
            value = if (testing) "…" else "",
            subtitle = probeResult,
            enabled = active != null && !testing,
            onClick = {
                val profile = active ?: return@SettingsValueRow
                testing = true
                probeResult = null
                scope.launch {
                    val started = System.nanoTime()
                    val outcome = (context.applicationContext as EiApp)
                        .translationGraph
                        .testCompatibleProfile(profile)
                    val elapsed = ((System.nanoTime() - started) / 1_000_000L).toInt()
                    probeResult = when (outcome) {
                        is Outcome.Ok -> String.format(
                            okFormat,
                            outcome.value,
                            elapsed,
                        )
                        is Outcome.Err -> String.format(
                            failedFormat,
                            describeFailureForUi(outcome.error),
                        )
                    }
                    testing = false
                }
            },
        )
    }
}

private fun newProfile(profiles: List<CompatibleProfile>) =
    CompatibleProfile(id = newProfileId(profiles), name = "Endpoint ${profiles.size + 1}")

private fun profileSubtitle(profile: CompatibleProfile): String =
    listOfNotNull(
        profile.model.trim().ifBlank { null },
        profile.baseUrl.trim().removePrefix("https://").removePrefix("http://").ifBlank { null },
    ).joinToString(" · ")

/** The failure line already names the reason; keep it short for one row. */
private fun describeFailureForUi(error: EiError?): String =
    describeTranslationFailure(error).take(120)

/** Blank means "inherit the global limit"; a stored 0 is the same thing. */
private fun Int.limitText(): String = if (this > 0) toString() else ""

private fun String.filterDigits(): String = filter(Char::isDigit).take(5)

private fun String.toLimit(max: Int): Int = toIntOrNull()?.coerceIn(0, max) ?: 0

@Composable
private fun CompatibleProfileEditor(
    profile: CompatibleProfile,
    canDelete: Boolean,
    onBack: () -> Unit,
    onSave: (CompatibleProfile) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(profile.id) { mutableStateOf(profile.name) }
    var baseUrl by remember(profile.id) { mutableStateOf(profile.baseUrl) }
    var model by remember(profile.id) { mutableStateOf(profile.model) }
    var keys by remember(profile.id) { mutableStateOf(profile.keys) }
    var timeoutSeconds by remember(profile.id) { mutableStateOf(profile.timeoutSeconds.limitText()) }
    var maxAttempts by remember(profile.id) { mutableStateOf(profile.maxAttempts.limitText()) }
    var maxCharsPerRequest by remember(profile.id) { mutableStateOf(profile.maxCharsPerRequest.limitText()) }
    var chunkConcurrency by remember(profile.id) { mutableStateOf(profile.chunkConcurrency.limitText()) }
    var maxOutputTokens by remember(profile.id) { mutableStateOf(profile.maxOutputTokens.limitText()) }
    BackHandler(onBack = onBack)

    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.M)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
        ) {
            EiIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.header_back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.st_tr_compatible_edit_title),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        EiSectionCard(
            title = stringResource(R.string.st_tr_service_settings),
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(EiSpace.L),
                verticalArrangement = Arrangement.spacedBy(EiSpace.M),
            ) {
                EiTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.st_tr_compatible_name),
                )
                EiTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = stringResource(R.string.st_tr_openai_url),
                    placeholder = stringResource(R.string.st_cp_url_hint),
                )
                EiTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = stringResource(R.string.st_tr_model),
                    placeholder = stringResource(R.string.st_cp_model_hint),
                )
            }
            EiRowDivider()
            ProviderKeysEditor(
                label = stringResource(R.string.st_tr_openai_keys),
                value = keys,
                onChange = { keys = it },
                placeholder = stringResource(R.string.st_cp_key_hint),
            )
            EiRowDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(EiSpace.L),
                verticalArrangement = Arrangement.spacedBy(EiSpace.M),
            ) {
                Text(
                    text = stringResource(R.string.st_tr_profile_limits),
                    style = MaterialTheme.typography.labelLarge,
                )
                EiTextField(
                    value = timeoutSeconds,
                    onValueChange = { timeoutSeconds = it.filterDigits() },
                    label = stringResource(R.string.st_tr_timeout),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                EiTextField(
                    value = maxAttempts,
                    onValueChange = { maxAttempts = it.filterDigits() },
                    label = stringResource(R.string.st_tr_attempts),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                EiTextField(
                    value = maxCharsPerRequest,
                    onValueChange = { maxCharsPerRequest = it.filterDigits() },
                    label = stringResource(R.string.st_tr_max_chars),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                EiTextField(
                    value = chunkConcurrency,
                    onValueChange = { chunkConcurrency = it.filterDigits() },
                    label = stringResource(R.string.st_tr_concurrency),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                EiTextField(
                    value = maxOutputTokens,
                    onValueChange = { maxOutputTokens = it.filterDigits() },
                    label = stringResource(R.string.st_tr_max_output),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text(
                    text = stringResource(R.string.st_tr_profile_limits_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        ) {
            if (canDelete) {
                EiButton(style = EiButtonStyle.Destructive, onClick = onDelete) {
                    Text(stringResource(R.string.st_delete))
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            EiButton(
                style = EiButtonStyle.Primary,
                onClick = {
                    onSave(
                        profile.copy(
                            name = name.trim(),
                            baseUrl = baseUrl.trim(),
                            model = model.trim(),
                            keys = keys.trim(),
                            timeoutSeconds = timeoutSeconds.toLimit(900),
                            maxAttempts = maxAttempts.toLimit(10),
                            maxCharsPerRequest = maxCharsPerRequest.toLimit(50_000),
                            chunkConcurrency = chunkConcurrency.toLimit(32),
                            maxOutputTokens = maxOutputTokens.toLimit(16_000),
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.st_save))
            }
        }
    }
}
