package dev.eireader.app.features.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.eireader.app.EiApp
import dev.eireader.app.R
import dev.eireader.app.features.translation.data.describeTranslationFailure
import dev.eireader.core.api.Outcome
import dev.eireader.uikit.SettingsValueRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Fixed probe text, not localized: testActiveProvider always sends source "en",
// so a UI-locale sample would be mislabelled as English.
internal const val TRANSLATION_TEST_SAMPLE = "Hello"

// One short translation through testActiveProvider (no cache writes, no provider
// switch). Used in the Global translation provider card and on the active
// provider's detail page. Never logs key or body.
@Composable
internal fun TranslationTestRow(
    providerKey: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // State belongs to one provider: switching provider resets the row and
    // cancels the in-flight probe so an old result can never land on the new
    // provider or leave the row stuck testing.
    var testing by remember(providerKey) { mutableStateOf(false) }
    var result by remember(providerKey) { mutableStateOf<String?>(null) }
    var probeJob by remember(providerKey) { mutableStateOf<Job?>(null) }
    val okFormat = stringResource(R.string.st_tr_compatible_test_ok)
    val failedFormat = stringResource(R.string.st_tr_compatible_test_failed)
    DisposableEffect(providerKey) {
        onDispose { probeJob?.cancel() }
    }

    SettingsValueRow(
        title = stringResource(R.string.st_tr_test_translation),
        subtitle = result,
        value = if (testing) "…" else "",
        enabled = !testing,
        modifier = modifier,
        onClick = {
            if (testing) return@SettingsValueRow
            testing = true
            result = null
            probeJob?.cancel()
            probeJob = scope.launch {
                try {
                    val started = System.nanoTime()
                    val outcome = (context.applicationContext as EiApp)
                        .translationGraph
                        .testActiveProvider(sample = TRANSLATION_TEST_SAMPLE)
                    coroutineContext.ensureActive()
                    val elapsed = ((System.nanoTime() - started) / 1_000_000L).toInt()
                    result = when (outcome) {
                        is Outcome.Ok -> String.format(okFormat, outcome.value.take(60), elapsed)
                        is Outcome.Err -> String.format(
                            failedFormat,
                            describeTranslationFailure(outcome.error).take(120),
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (isActive) {
                        result = String.format(
                            failedFormat,
                            describeTranslationFailure(null).take(120),
                        )
                    }
                } finally {
                    if (isActive) testing = false
                }
            }
        },
    )
}
