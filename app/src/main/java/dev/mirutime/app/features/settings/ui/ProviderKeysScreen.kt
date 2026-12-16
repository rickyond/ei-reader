package dev.mirutime.app.features.settings.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.mirutime.app.R
import dev.mirutime.app.features.translation.data.applyProviderKeys
import dev.mirutime.app.features.translation.data.clearProviderKeys
import dev.mirutime.app.features.translation.data.collectProviderKeys
import dev.mirutime.app.features.translation.data.decryptProviderKeys
import dev.mirutime.app.features.translation.data.encryptProviderKeys
import dev.mirutime.app.features.translation.data.minProviderKeysPassphrase
import dev.mirutime.app.features.translation.data.readProviderKeysText
import dev.mirutime.uikit.MiruSpace
import dev.mirutime.uikit.MiruSectionCard
import dev.mirutime.uikit.SettingsPage
import dev.mirutime.uikit.SettingsValueRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Provider keys travel in their own encrypted file: the settings backup and the
// glossary export never carry secrets, so this screen is the only place where a
// passphrase is asked for. The passphrase is not stored; losing it loses the
// file, which the description says out loud.
@Composable
fun ProviderKeysScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val resources = context.resources
    val scope = rememberCoroutineScope()

    var exportDialog by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var exportRepeat by remember { mutableStateOf("") }
    var pendingExport by remember { mutableStateOf<CharArray?>(null) }

    var importDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf<String?>(null) }
    var importPass by remember { mutableStateOf("") }

    var clearDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val pass = pendingExport
        pendingExport = null
        if (uri == null || pass == null) {
            pass?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        val snapshot = collectProviderKeys()
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = encryptProviderKeys(snapshot, pass)
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(text.encodeToByteArray())
                    } ?: error("No output stream")
                }.isSuccess
            }
            pass.fill('\u0000')
            toast(
                context,
                resources.getString(if (ok) R.string.st_keys_exported else R.string.st_keys_export_failed),
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use(::readProviderKeysText)
                }.getOrNull()
            }
            if (text == null) {
                toast(context, resources.getString(R.string.st_keys_import_failed))
            } else {
                importText = text
                importPass = ""
                importDialog = true
            }
        }
    }

    SettingsPage(contentPadding) {
        item(key = "keys") {
            MiruSectionCard(
                title = stringResource(R.string.st_keys_title),
                description = stringResource(R.string.st_keys_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.st_keys_export),
                    subtitle = stringResource(R.string.st_keys_row_desc),
                    value = "",
                    trailing = {},
                    onClick = {
                        exportPass = ""
                        exportRepeat = ""
                        exportDialog = true
                    },
                )
                SettingsValueRow(
                    title = stringResource(R.string.st_keys_import),
                    subtitle = stringResource(R.string.st_keys_import_row_desc),
                    value = "",
                    trailing = {},
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
                SettingsValueRow(
                    title = stringResource(R.string.st_keys_clear),
                    subtitle = stringResource(R.string.st_keys_clear_row_desc),
                    value = "",
                    trailing = {},
                    onClick = { clearDialog = true },
                )
            }
        }
    }

    if (exportDialog) {
        val tooShort = exportPass.isNotEmpty() && exportPass.length < minProviderKeysPassphrase()
        val mismatch = exportRepeat.isNotEmpty() && exportPass != exportRepeat
        val ready = exportPass.length >= minProviderKeysPassphrase() && exportPass == exportRepeat
        AlertDialog(
            onDismissRequest = { exportDialog = false },
            title = { Text(stringResource(R.string.st_keys_export)) },
            text = {
                Column {
                    Text(stringResource(R.string.st_keys_export_dialog))
                    PassphraseField(
                        value = exportPass,
                        label = stringResource(R.string.st_keys_passphrase),
                        onValueChange = { exportPass = it },
                    )
                    PassphraseField(
                        value = exportRepeat,
                        label = stringResource(R.string.st_keys_passphrase_repeat),
                        onValueChange = { exportRepeat = it },
                    )
                    if (tooShort) {
                        Text(stringResource(R.string.st_keys_passphrase_short))
                    } else if (mismatch) {
                        Text(stringResource(R.string.st_keys_passphrase_mismatch))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = ready,
                    onClick = {
                        pendingExport = exportPass.toCharArray()
                        exportPass = ""
                        exportRepeat = ""
                        exportDialog = false
                        exportLauncher.launch("ei-reader-keys.json")
                    },
                ) { Text(stringResource(R.string.st_save)) }
            },
            dismissButton = {
                TextButton(onClick = { exportDialog = false }) {
                    Text(stringResource(R.string.st_cancel))
                }
            },
        )
    }

    if (clearDialog) {
        AlertDialog(
            onDismissRequest = { clearDialog = false },
            title = { Text(stringResource(R.string.st_keys_clear)) },
            text = { Text(stringResource(R.string.st_keys_clear_dialog)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clearDialog = false
                        val cleared = clearProviderKeys()
                        toast(context, resources.getString(R.string.st_keys_cleared_fmt, cleared))
                    },
                ) { Text(stringResource(R.string.st_keys_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { clearDialog = false }) {
                    Text(stringResource(R.string.st_cancel))
                }
            },
        )
    }

    if (importDialog) {
        AlertDialog(
            onDismissRequest = { importDialog = false },
            title = { Text(stringResource(R.string.st_keys_import)) },
            text = {
                Column {
                    Text(stringResource(R.string.st_keys_import_dialog))
                    PassphraseField(
                        value = importPass,
                        label = stringResource(R.string.st_keys_passphrase),
                        onValueChange = { importPass = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = importPass.length >= minProviderKeysPassphrase(),
                    onClick = {
                        val text = importText
                        val pass = importPass.toCharArray()
                        importDialog = false
                        importPass = ""
                        if (text == null) {
                            pass.fill('\u0000')
                            return@TextButton
                        }
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                decryptProviderKeys(text, pass)
                            }
                            pass.fill('\u0000')
                            importText = null
                            result.fold(
                                onSuccess = { file ->
                                    val applied = applyProviderKeys(file)
                                    toast(
                                        context,
                                        if (applied > 0) {
                                            resources.getString(R.string.st_keys_imported_fmt, applied)
                                        } else {
                                            resources.getString(R.string.st_keys_nothing_imported)
                                        },
                                    )
                                },
                                onFailure = {
                                    toast(context, resources.getString(R.string.st_keys_import_failed))
                                },
                            )
                        }
                    },
                ) { Text(stringResource(R.string.st_save)) }
            },
            dismissButton = {
                TextButton(onClick = { importDialog = false }) {
                    Text(stringResource(R.string.st_cancel))
                }
            },
        )
    }
}

@Composable
private fun PassphraseField(value: String, label: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.padding(top = MiruSpace.S),
    )
}

private fun toast(context: android.content.Context, text: String) {
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
}
