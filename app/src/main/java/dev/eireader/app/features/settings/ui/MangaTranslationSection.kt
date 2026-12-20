package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsInfoRow
import dev.eireader.uikit.SettingsRadioRow
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsValueRow
import kotlinx.coroutines.launch

/**
 * Rows for the manga lettering controls. The host supplies the section wrapper
 * (`SheetSection` in every sheet, `EiSectionCard` on the settings screen), so
 * this block folds and looks exactly like the sections beside it instead of
 * inventing its own header.
 *
 * Models are never fetched automatically: the row asks, then downloads on confirm.
 * Renders nothing in the plain build (no engine, no models).
 */
@Composable
fun MangaTranslationSection(showPerformance: Boolean = false) {
    val context = LocalContext.current
    if (!MangaFeature.available(context)) {
        // The plain APK has no engine on purpose: it must not claim the device is too weak.
        if (!MangaFeature.compiledIn()) return
        SettingsInfoRow(
            title = stringResource(R.string.st_manga_title),
            subtitle = stringResource(R.string.st_manga_not_supported),
            value = "",
        )
        return
    }
    val am = context.getSystemService(android.app.ActivityManager::class.java)
    val memoryInfo = android.app.ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
    // Physical RAM, not the Java heap class: a 4 GB device reports memoryClass 192 and would be
    // treated as 2 GB here (clamping the lookahead to 4 and hiding the top of the range).
    val lowRam = dev.eireader.feature.reader.MangaReaderLimits.isLowRam(memoryInfo.totalMem)
    // "Several pages ahead" is the requirement; 0/1 made every turn wait for the engine.
    // One window for translation and page preload: at least two, five by default.
    val minAhead = dev.eireader.feature.reader.MangaReaderLimits.AheadMin
    val maxAhead = if (lowRam) {
        dev.eireader.feature.reader.MangaReaderLimits.LowRamAheadMax
    } else {
        dev.eireader.feature.reader.MangaReaderLimits.AheadMax
    }
    val s = AppSettings
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf(MangaFeature.UiState(false, 0L, MangaFeature.knownSources())) }
    var downloading by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf(0) }
    var downloadName by remember { mutableStateOf("") }
    var downloadError by remember { mutableStateOf(false) }
    var confirmDownload by remember { mutableStateOf(false) }
    suspend fun refresh() { ui = withContext(Dispatchers.IO) { MangaFeature.uiState(context) } }
    LaunchedEffect(Unit) { refresh() }

    if (showPerformance) {
        SettingsRadioRow(
            title = stringResource(R.string.st_manga_mode_page),
            subtitle = stringResource(R.string.st_manga_mode_page_desc),
            selected = s.mangaTranslationMode == "page",
            onClick = { s.mangaTranslationMode = "page" },
        )
        EiRowDivider()
        SettingsRadioRow(
            title = stringResource(R.string.st_manga_mode_chapter),
            subtitle = stringResource(R.string.st_manga_mode_chapter_desc),
            selected = s.mangaTranslationMode == "chapter",
            onClick = { s.mangaTranslationMode = "chapter" },
        )
        EiRowDivider()
        val ahead = s.mangaTranslationAhead.coerceIn(minAhead, maxAhead)
        SettingsSliderRow(
            title = stringResource(R.string.st_manga_ahead),
            valueText = ahead.toString(),
            value = ahead.toFloat(),
            range = minAhead.toFloat()..maxAhead.toFloat(),
            steps = (maxAhead - minAhead - 1).coerceAtLeast(0),
            onChange = { s.mangaTranslationAhead = it.toInt().coerceIn(minAhead, maxAhead) },
            subtitle = stringResource(R.string.st_manga_ahead_desc) + " " +
                stringResource(R.string.st_manga_ahead_safe),
        )
        EiRowDivider()
    }
    SettingsInfoRow(
        title = stringResource(R.string.st_manga_ocr_models),
        subtitle = stringResource(R.string.st_manga_ocr_models_desc),
        value = MangaFeature.knownSources()
            .joinToString(" · ") { tag -> if (tag in ui.sources) "$tag ✓" else "$tag —" },
    )
    EiRowDivider()
    val modelsTitle = stringResource(R.string.st_manga_models_title)
    val modelsSubtitle = when {
        downloading -> downloadName
        downloadError -> stringResource(R.string.st_manga_models_failed)
        ui.modelsPresent -> null
        else -> stringResource(R.string.st_manga_models_missing)
    }
    val modelsValue = when {
        downloading -> stringResource(R.string.st_manga_models_progress, percent)
        ui.modelsPresent -> stringResource(R.string.st_manga_models_ready)
        else -> stringResource(R.string.st_manga_models_download)
    }
    if (ui.modelsPresent && !downloading) {
        // Ready is a status, not an action: no arrow or ripple.
        SettingsInfoRow(
            title = modelsTitle,
            subtitle = modelsSubtitle,
            value = modelsValue,
        )
    } else {
        SettingsValueRow(
            title = modelsTitle,
            subtitle = modelsSubtitle,
            value = modelsValue,
            enabled = !downloading,
            onClick = { if (!ui.modelsPresent) confirmDownload = true },
        )
    }

    if (confirmDownload) {
        // Inline confirm: this section also lives inside the translator sheet,
        // so a bottom sheet here would stack one modal on another.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
            verticalArrangement = Arrangement.spacedBy(EiSpace.S),
        ) {
            Text(
                text = stringResource(R.string.st_manga_models_confirm),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                EiButton(
                    style = EiButtonStyle.Text,
                    onClick = { confirmDownload = false },
                ) { Text(stringResource(R.string.st_cancel)) }
                EiButton(
                    style = EiButtonStyle.Primary,
                    onClick = {
                        confirmDownload = false
                        downloading = true
                        downloadError = false
                        percent = 0
                        scope.launch {
                            MangaFeature.downloadModels(
                                context,
                                onProgress = { p, name -> percent = p; downloadName = name },
                                onDone = { ok ->
                                    downloading = false
                                    if (!ok) { percent = 0; downloadError = true }
                                    scope.launch { refresh() }
                                },
                            )
                        }
                    },
                ) { Text(stringResource(R.string.st_manga_models_download)) }
            }
        }
    }
}
