package dev.mirutime.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mirutime.app.MiruApp
import dev.mirutime.app.R
import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.CompatibleProfile
import dev.mirutime.app.features.settings.data.activeCompatibleProfile
import dev.mirutime.app.features.settings.data.newProfileId
import dev.mirutime.app.features.settings.data.removeProfile
import dev.mirutime.app.features.settings.data.upsertProfile
import dev.mirutime.app.features.translation.data.describeTranslationFailure
import dev.mirutime.core.api.MiruError
import dev.mirutime.core.api.Outcome
import dev.mirutime.uikit.MiruRowDivider
import dev.mirutime.uikit.MiruSectionCard
import dev.mirutime.uikit.MiruTextField
import dev.mirutime.uikit.SettingsValueRow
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
    // A probe result belongs to the endpoint it ran against; switching clears it.
    LaunchedEffect(active?.id) { probeResult = null }

    MiruSectionCard(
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
        }
        profiles.forEachIndexed { index, profile ->
            if (index > 0) MiruRowDivider()
            SettingsValueRow(
                title = profile.label,
                value = stringResource(
                    if (profile.id == active?.id) {
                        R.string.st_tr_compatible_active
                    } else {
                        R.string.st_tr_compatible_use
                    },
                ),
                subtitle = profileSubtitle(profile),
                onClick = { s.compatibleProfileId = profile.id },
                trailing = {
                    IconButton(onClick = { editing = profile }) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.st_edit),
                        )
                    }
                },
            )
        }
        MiruRowDivider()
        SettingsValueRow(
            title = stringResource(R.string.st_tr_compatible_add),
            value = "",
            onClick = { editing = newProfile(profiles) },
        )
        MiruRowDivider()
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
                    val started = System.currentTimeMillis()
                    val outcome = (context.applicationContext as MiruApp)
                        .translationGraph
                        .testCompatibleProfile(profile)
                    val elapsed = System.currentTimeMillis() - started
                    probeResult = when (outcome) {
                        is Outcome.Ok -> String.format(
                            okFormat,
                            outcome.value.model ?: profile.model,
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

    editing?.let { profile ->
        CompatibleProfileDialog(
            profile = profile,
            onDismiss = { editing = null },
            onSave = { saved ->
                s.compatibleProfiles = upsertProfile(s.compatibleProfiles, saved)
                s.compatibleProfileId = saved.id
                editing = null
            },
            onDelete = if (profiles.any { it.id == profile.id }) {
                {
                    s.compatibleProfiles = removeProfile(s.compatibleProfiles, profile.id)
                    if (s.compatibleProfileId == profile.id) {
                        s.compatibleProfileId = s.compatibleProfiles.firstOrNull()?.id.orEmpty()
                    }
                    editing = null
                }
            } else {
                null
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
private fun describeFailureForUi(error: MiruError?): String =
    describeTranslationFailure(error).take(120)

@Composable
private fun CompatibleProfileDialog(
    profile: CompatibleProfile,
    onDismiss: () -> Unit,
    onSave: (CompatibleProfile) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(profile.name) }
    var baseUrl by remember { mutableStateOf(profile.baseUrl) }
    var model by remember { mutableStateOf(profile.model) }
    var keys by remember { mutableStateOf(profile.keys) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.st_tr_compatible_edit_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MiruTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.st_tr_compatible_name),
                )
                MiruTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = stringResource(R.string.st_tr_openai_url),
                    placeholder = "https://host/v1",
                )
                MiruTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = stringResource(R.string.st_tr_model),
                    placeholder = "model-id",
                )
                MiruTextField(
                    value = keys,
                    onValueChange = { keys = it },
                    label = stringResource(R.string.st_tr_openai_keys),
                    placeholder = "sk-…",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    revealable = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        profile.copy(
                            name = name.trim(),
                            baseUrl = baseUrl.trim(),
                            model = model.trim(),
                            keys = keys.trim(),
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.st_save))
            }
        },
        dismissButton = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.st_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.st_cancel)) }
            }
        },
    )
}
