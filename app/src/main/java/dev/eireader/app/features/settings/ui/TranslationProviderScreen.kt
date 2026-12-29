package dev.eireader.app.features.settings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.translator.ProviderId
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiPlateHeader
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsTextField
import dev.eireader.uikit.SettingsValueRow

private val GeminiModels = listOf(
    "gemini-3.5-flash-lite",
    "gemini-3.1-flash-lite",
    // Kept as a fallback: not deprecated, but limited to accounts that already
    // used it, so it is no longer the default.
    "gemini-2.5-flash-lite",
)
private val OpenAiModels = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini")

// One service's own settings: keys, endpoint, model, folder. The shell header
// names the service from the route arg; the page itself only holds the controls.
@Composable
fun TranslationProviderScreen(
    contentPadding: PaddingValues,
    providerKey: String? = null,
) {
    SettingsPage(contentPadding) {
        item(key = "service") {
            TranslationProviderSettings(providerKey)
        }
    }
}

// Full-screen provider page opened from the reader/translator sheets: the
// sheet is replaced (not stacked) and Back returns to it with its edits kept.
@Composable
internal fun TranslationProviderPage(
    providerKey: String,
    onBack: () -> Unit,
) {
    val option = TranslationProviderOption.from(providerKey)
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            EiPlateHeader(
                title = stringResource(option.label),
                subtitle = stringResource(option.description),
                navigation = {
                    EiIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.header_back),
                        onClick = onBack,
                    )
                },
                actions = {},
            )
        },
    ) { padding ->
        SettingsPage(padding) {
            item(key = "service") {
                TranslationProviderSettings(option.key)
            }
        }
    }
}

// The service controls shared by the Settings detail page and the provider
// page inside the reader/translator sheets.
@Composable
internal fun TranslationProviderSettings(providerKey: String? = null) {
    val s = AppSettings
    val option = TranslationProviderOption.from(
        providerKey?.takeIf { it.isNotBlank() } ?: s.provider,
    )
    val activeProviderKey = TranslationProviderOption.from(s.provider).key
    // Both editable OpenAI base URLs carry the key and chapter text, so the
    // shared endpoint policy guards them alike: a LAN host needs Android 17's
    // local-network grant, a public http host is rejected.
    val endpointProvider = when (option) {
        TranslationProviderOption.OpenAi -> ProviderId.OPENAI
        TranslationProviderOption.OpenAiCompatible -> ProviderId.OPENAI_COMPATIBLE
        else -> ProviderId.GOOGLE_PA
    }
    val endpointBaseUrl = when (option) {
        TranslationProviderOption.OpenAi -> s.openAiBaseUrl
        TranslationProviderOption.OpenAiCompatible ->
            s.compatibleProfiles.firstOrNull { it.id == s.compatibleProfileId }?.baseUrl
                ?: s.compatibleProfiles.firstOrNull()?.baseUrl
                ?: s.openAiCompatibleBaseUrl
        else -> ""
    }
    val localNetwork = rememberLocalNetworkPermission(
        provider = endpointProvider,
        baseUrl = endpointBaseUrl,
    )

    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.M)) {
        if (option == TranslationProviderOption.OpenAiCompatible) {
            CompatibleProfilesSection()
            if (localNetwork.required) {
                EiSectionCard(
                    title = stringResource(R.string.st_tr_local_network),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    LocalNetworkRow(localNetwork)
                }
            }
        } else {
            EiSectionCard(
                title = stringResource(R.string.st_tr_service_settings),
                contentPadding = PaddingValues(0.dp),
            ) {
                when (option) {
                        TranslationProviderOption.GooglePa -> ProviderKeysEditor(
                            label = stringResource(R.string.st_tr_keys_label),
                            value = s.googlePaKeys,
                            onChange = { s.googlePaKeys = it },
                            placeholder = stringResource(R.string.st_tr_key_hint_google),
                            tip = stringResource(R.string.st_tr_pa_keys_tip),
                        )
                        TranslationProviderOption.Gemini -> {
                            ProviderKeysEditor(
                                label = stringResource(R.string.st_tr_gemini_key),
                                value = s.geminiKeys,
                                onChange = { s.geminiKeys = it },
                                placeholder = stringResource(R.string.st_tr_key_hint_google),
                                tip = stringResource(R.string.st_tr_gemini_key_tip),
                            )
                            EiRowDivider()
                            ModelField(
                                value = s.geminiModel,
                                onChange = { s.geminiModel = it },
                                tip = stringResource(R.string.st_tr_gemini_model_tip),
                                models = GeminiModels,
                            )
                        }
                        TranslationProviderOption.OpenAi -> {
                            SettingsTextField(
                                label = stringResource(R.string.st_tr_openai_url),
                                value = s.openAiBaseUrl,
                                onChange = { s.openAiBaseUrl = it },
                                tip = stringResource(R.string.st_tr_openai_url_tip),
                                error = localNetwork.errorRes?.let { stringResource(it) },
                            )
                            if (localNetwork.required) {
                                EiRowDivider()
                                LocalNetworkRow(localNetwork)
                            }
                            EiRowDivider()
                            ProviderKeysEditor(
                                label = stringResource(R.string.st_tr_openai_keys),
                                value = s.openAiKeys,
                                onChange = { s.openAiKeys = it },
                                placeholder = stringResource(R.string.st_tr_key_hint_openai),
                                tip = stringResource(R.string.st_tr_openai_keys_tip),
                            )
                            EiRowDivider()
                            ModelField(
                                value = s.openAiModel,
                                onChange = { s.openAiModel = it },
                                tip = stringResource(R.string.st_tr_openai_model_tip),
                                models = OpenAiModels,
                            )
                        }
                        TranslationProviderOption.Anthropic -> {
                            ProviderKeysEditor(
                                label = stringResource(R.string.st_tr_anthropic_keys),
                                value = s.anthropicKeys,
                                onChange = { s.anthropicKeys = it },
                                placeholder = stringResource(R.string.st_tr_key_hint_anthropic),
                                tip = stringResource(R.string.st_tr_anthropic_keys_tip),
                            )
                            EiRowDivider()
                            SettingsTextField(
                                label = stringResource(R.string.st_tr_model),
                                value = s.anthropicModel,
                                onChange = { s.anthropicModel = it },
                                tip = stringResource(R.string.st_tr_anthropic_model_tip),
                            )
                        }
                        TranslationProviderOption.DeepL -> ProviderKeysEditor(
                            label = stringResource(R.string.st_tr_deepl_keys),
                            value = s.deeplKeys,
                            onChange = { s.deeplKeys = it },
                            placeholder = stringResource(R.string.st_tr_key_hint_deepl),
                            tip = stringResource(R.string.st_tr_deepl_keys_tip),
                        )
                        TranslationProviderOption.YandexCloud -> {
                            ProviderKeysEditor(
                                label = stringResource(R.string.st_tr_yandex_cloud_keys),
                                value = s.yandexCloudKeys,
                                onChange = { s.yandexCloudKeys = it },
                                placeholder = stringResource(R.string.st_tr_key_hint_yandex),
                                tip = stringResource(R.string.st_tr_yandex_cloud_keys_tip),
                            )
                            EiRowDivider()
                            SettingsTextField(
                                label = stringResource(R.string.st_tr_yandex_cloud_folder),
                                value = s.yandexCloudFolderId,
                                onChange = { s.yandexCloudFolderId = it },
                                tip = stringResource(R.string.st_tr_yandex_cloud_folder_tip),
                            )
                        }
                        TranslationProviderOption.GoogleFree,
                        TranslationProviderOption.YandexFree,
                        TranslationProviderOption.YandexPa -> Unit
                }
                // The probe runs the active provider, so only show it on that
                // provider's page. OpenAI-compatible already tests its active
                // profile inside CompatibleProfilesSection.
                if (
                    option.key == activeProviderKey &&
                    option != TranslationProviderOption.OpenAiCompatible
                ) {
                    if (option.hasSettings) EiRowDivider()
                    TranslationTestRow(providerKey = option.key)
                }
            }
        }
    }
}

@Composable
private fun ModelField(
    value: String,
    onChange: (String) -> Unit,
    tip: String,
    models: List<String>,
) {
    SettingsTextField(
        label = stringResource(R.string.st_tr_model),
        value = value,
        onChange = onChange,
        tip = tip,
    )
    EiChipFlow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EiSpace.L)
            .padding(bottom = EiSpace.M),
    ) {
        models.forEach { model ->
            EiFilterChip(selected = value == model, onClick = { onChange(model) }, label = model)
        }
    }
}

@Composable
private fun LocalNetworkRow(state: LocalNetworkPermissionState) {
    SettingsValueRow(
        title = stringResource(R.string.st_tr_local_network_allow),
        subtitle = stringResource(
            if (state.denied) {
                R.string.st_tr_local_network_denied
            } else {
                R.string.st_tr_local_network_allow_desc
            },
        ),
        value = stringResource(R.string.st_tr_local_network_grant),
        onClick = state.request,
    )
}
