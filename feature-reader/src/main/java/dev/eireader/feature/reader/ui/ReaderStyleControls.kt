package dev.eireader.feature.reader.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.eireader.feature.reader.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRowDivider
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSwatchDot
import dev.eireader.uikit.SettingsHint
import dev.eireader.uikit.SettingsRadioRow
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsStepperRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SettingsValueRow
import dev.eireader.uikit.SheetSection
import dev.eireader.uikit.contrastInkFor
import dev.eireader.uikit.eiDecimal
import dev.eireader.feature.reader.api.ReaderAssetPort
import dev.eireader.feature.reader.Autoscroll
import dev.eireader.feature.reader.MangaReaderStyle
import dev.eireader.feature.reader.ReaderBackgroundScrimAlpha
import dev.eireader.feature.reader.ReaderPalette
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.ReaderStylePreset
import dev.eireader.feature.reader.ReaderStylePresets
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiRadius
import java.io.File

// Shared Style sections: the Settings → Reader page and the reader Style
// sheet edit the same ReaderStyle through the same controls. On the settings
// page they sit in cards; hosted in a sheet they become flat SheetSections so
// the sheet never nests a shadowed card inside its own surface.
@Composable
fun ReaderStyleControls(
    style: ReaderStyle,
    onStyleChange: (ReaderStyle) -> Unit,
    onReset: () -> Unit,
    assets: ReaderAssetPort,
    modifier: Modifier = Modifier,
    hostedInSheet: Boolean = false,
    /** Keep the old asset until Save; Cancel deletes only the new preview asset. */
    deferAssetDeletion: Boolean = false,
    // The reader hosts the font sheet itself so two sheets never stack.
    onOpenFontPicker: (() -> Unit)? = null,
    /** Reports a successful picker import so the host owns draft cleanup. */
    onFontImported: ((String) -> Unit)? = null,
    onBackgroundImported: ((String) -> Unit)? = null,
) {
    var fontSheet by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }
    val update: (ReaderStyle) -> Unit = { onStyleChange(it.sanitized()) }
    // Presets, card resets and asset pickers can drop a custom font/background;
    // delete the old file once it leaves the style (hosts that debounce or
    // preview pass deferAssetDeletion and clean up when the draft settles).
    val applyStyle: (ReaderStyle) -> Unit = { next ->
        val sanitized = next.sanitized()
        if (!deferAssetDeletion) {
            if (style.customFontPath != null && sanitized.customFontPath == null) {
                assets.deleteFont(style.customFontPath)
            }
            if (style.backgroundImagePath != null && sanitized.backgroundImagePath == null) {
                assets.deleteBackground(style.backgroundImagePath)
            }
        }
        update(sanitized)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentStyle by rememberUpdatedState(style)
    val currentUpdate by rememberUpdatedState(update)
    val backgroundImportFailed = stringResource(R.string.rd_background_import_failed)
    val fontImportFailed = stringResource(R.string.rd_font_import_failed)
    val resetDefault = stringResource(R.string.rd_reset_default)
    val decrease = stringResource(R.string.rd_decrease)
    val increase = stringResource(R.string.rd_increase)
    val locale = LocalEiLocale.current

    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val asset = importReaderAsset(
                    import = {
                        assets.importBackground(
                            uri,
                            previousPath = if (deferAssetDeletion) {
                                null
                            } else {
                                currentStyle.backgroundImagePath
                            },
                        )
                    },
                    pathOf = { it.path },
                    onImported = { onBackgroundImported?.invoke(it) },
                    delete = assets::deleteBackground,
                )
                if (asset != null) {
                    currentUpdate(
                        currentStyle.copy(
                            backgroundImagePath = asset.path,
                            backgroundImageName = asset.displayName,
                        ),
                    )
                } else {
                    Toast.makeText(context, backgroundImportFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val asset = importReaderAsset(
                    import = {
                        assets.importFont(
                            uri,
                            previousPath = if (deferAssetDeletion) {
                                null
                            } else {
                                currentStyle.customFontPath
                            },
                        )
                    },
                    pathOf = { it.path },
                    onImported = { onFontImported?.invoke(it) },
                    delete = assets::deleteFont,
                )
                if (asset != null) {
                    currentUpdate(
                        currentStyle.copy(
                            customFontPath = asset.path,
                            customFontName = asset.displayName,
                        ),
                    )
                } else {
                    Toast.makeText(context, fontImportFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(
        modifier = modifier,
        // SheetSections carry their own vertical rhythm, so the sheet drops
        // the card gap; the settings page keeps the standard gap.
        verticalArrangement = Arrangement.spacedBy(if (hostedInSheet) 0.dp else EiSize.Gap),
    ) {
        val rowPad = if (hostedInSheet) 0.dp else EiSpace.L
        val onPreset: (ReaderStylePreset) -> Unit = { preset -> applyStyle(preset.apply(style)) }
        if (hostedInSheet) {
            Column(Modifier.padding(bottom = EiSpace.S)) {
                ReaderStylePreview(style)
                ReaderPresetRow(
                    style = style,
                    onSelect = onPreset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.M),
                )
            }
        } else {
            EiSectionCard(
                title = stringResource(R.string.rd_preview),
                contentPadding = PaddingValues(EiSpace.L),
            ) {
                ReaderStylePreview(style)
                ReaderPresetRow(
                    style = style,
                    onSelect = onPreset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = EiSpace.M),
                )
            }
        }
        ReaderStyleSection(
            title = stringResource(R.string.rd_typography),
            inSheet = hostedInSheet,
            onReset = {
                applyStyle(
                    style.copy(
                        fontFamily = ReaderStyle.Default.fontFamily,
                        customFontPath = null,
                        customFontName = null,
                        fontSizeSp = ReaderStyle.Default.fontSizeSp,
                        lineHeight = ReaderStyle.Default.lineHeight,
                        paragraphSpacingDp = ReaderStyle.Default.paragraphSpacingDp,
                        letterSpacingEm = ReaderStyle.Default.letterSpacingEm,
                        bold = ReaderStyle.Default.bold,
                        italic = ReaderStyle.Default.italic,
                        underline = ReaderStyle.Default.underline,
                        shadow = ReaderStyle.Default.shadow,
                    ),
                )
            },
        ) {
            SettingsValueRow(
                title = stringResource(R.string.rd_font),
                value = fontLabel(style.fontFamily),
                onClick = {
                    if (onOpenFontPicker != null) {
                        onOpenFontPicker()
                    } else {
                        fontSheet = true
                    }
                },
                horizontalPadding = rowPad,
            )
            // Only surface the custom font row once a file is active; importing
            // lives inside the font picker sheet, so an empty asset never adds
            // a "Not selected" row to the page.
            if (style.customFontPath != null) {
                EiRowDivider()
                SettingsValueRow(
                    title = stringResource(R.string.rd_custom_font),
                    subtitle = stringResource(R.string.rd_custom_font_active),
                    value = style.customFontName.orEmpty(),
                    onClick = { fontPicker.launch(FontMimeTypes) },
                    horizontalPadding = rowPad,
                    trailing = {
                        RemoveAssetButton(
                            contentDescription = stringResource(R.string.rd_custom_font_remove),
                            onClick = {
                                applyStyle(
                                    style.copy(
                                        customFontPath = null,
                                        customFontName = null,
                                    ),
                                )
                            },
                        )
                    },
                )
            }
            EiRowDivider()
            SettingsStepperRow(
                title = stringResource(R.string.rd_font_size),
                valueText = stringResource(
                    R.string.rd_unit_sp_fmt,
                    eiDecimal(style.fontSizeSp, 0, locale),
                ),
                onDecrement = {
                    update(
                        style.copy(
                            fontSizeSp = (style.fontSizeSp - 1).coerceAtLeast(ReaderStyle.MinFontSizeSp),
                        ),
                    )
                },
                onIncrement = {
                    update(
                        style.copy(
                            fontSizeSp = (style.fontSizeSp + 1).coerceAtMost(ReaderStyle.MaxFontSizeSp),
                        ),
                    )
                },
                canDecrement = style.fontSizeSp > ReaderStyle.MinFontSizeSp,
                canIncrement = style.fontSizeSp < ReaderStyle.MaxFontSizeSp,
                onReset = { update(style.copy(fontSizeSp = ReaderStyle.Default.fontSizeSp)) },
                resetDescription = resetDefault,
                decrementDescription = decrease,
                incrementDescription = increase,
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsSliderRow(
                title = stringResource(R.string.rd_line_spacing),
                valueText = stringResource(
                    R.string.rd_unit_line_height_fmt,
                    String.format(locale, "%.2f", style.lineHeight),
                ),
                value = style.lineHeight,
                range = 1.0f..2.5f,
                steps = 14,
                onChange = { update(style.copy(lineHeight = it)) },
                horizontalPadding = rowPad,
                onReset = { update(style.copy(lineHeight = ReaderStyle.Default.lineHeight)) },
                resetDescription = resetDefault,
            )
            EiRowDivider()
            SettingsSliderRow(
                title = stringResource(R.string.rd_paragraph_spacing),
                valueText = stringResource(
                    R.string.rd_unit_dp_fmt,
                    eiDecimal(style.paragraphSpacingDp, 0, locale),
                ),
                value = style.paragraphSpacingDp.toFloat(),
                range = 0f..40f,
                steps = 39,
                onChange = { update(style.copy(paragraphSpacingDp = it.toInt())) },
                horizontalPadding = rowPad,
                onReset = {
                    update(style.copy(paragraphSpacingDp = ReaderStyle.Default.paragraphSpacingDp))
                },
                resetDescription = resetDefault,
            )
            EiRowDivider()
            ReaderStyleExpandable(
                title = stringResource(R.string.rd_advanced),
                horizontalPadding = rowPad,
            ) {
                SettingsSliderRow(
                    title = stringResource(R.string.rd_letter_spacing),
                    valueText = stringResource(
                        R.string.rd_unit_em_fmt,
                        String.format(locale, "%.2f", style.letterSpacingEm),
                    ),
                    value = style.letterSpacingEm,
                    range = 0f..0.3f,
                    steps = 29,
                    onChange = { update(style.copy(letterSpacingEm = it)) },
                    horizontalPadding = rowPad,
                    onReset = { update(style.copy(letterSpacingEm = ReaderStyle.Default.letterSpacingEm)) },
                    resetDescription = resetDefault,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.rd_bold),
                    checked = style.bold,
                    onChange = { update(style.copy(bold = it)) },
                    horizontalPadding = rowPad,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.rd_italic),
                    checked = style.italic,
                    onChange = { update(style.copy(italic = it)) },
                    horizontalPadding = rowPad,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.rd_underline),
                    checked = style.underline,
                    onChange = { update(style.copy(underline = it)) },
                    horizontalPadding = rowPad,
                )
                EiRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.rd_shadow),
                    checked = style.shadow,
                    onChange = { update(style.copy(shadow = it)) },
                    horizontalPadding = rowPad,
                )
            }
        }

        ReaderStyleSection(
            title = stringResource(R.string.rd_layout),
            inSheet = hostedInSheet,
            onReset = {
                applyStyle(
                    style.copy(
                        marginStartDp = ReaderStyle.Default.marginStartDp,
                        marginEndDp = ReaderStyle.Default.marginEndDp,
                        marginTopDp = ReaderStyle.Default.marginTopDp,
                        marginBottomDp = ReaderStyle.Default.marginBottomDp,
                        justify = ReaderStyle.Default.justify,
                        hyphenation = ReaderStyle.Default.hyphenation,
                        paragraphIndent = ReaderStyle.Default.paragraphIndent,
                        firstLetterBold = ReaderStyle.Default.firstLetterBold,
                        splitSentences = ReaderStyle.Default.splitSentences,
                    ),
                )
            },
        ) {
            ReaderStyleExpandable(
                title = stringResource(R.string.rd_margins),
                horizontalPadding = rowPad,
            ) {
                SettingsSliderRow(
                    title = stringResource(R.string.rd_margin_start),
                    valueText = stringResource(
                        R.string.rd_unit_dp_fmt,
                        eiDecimal(style.marginStartDp, 0, locale),
                    ),
                    value = style.marginStartDp.toFloat(),
                    range = 0f..100f,
                    steps = 99,
                    onChange = { update(style.copy(marginStartDp = it.toInt())) },
                    horizontalPadding = rowPad,
                    onReset = { update(style.copy(marginStartDp = ReaderStyle.Default.marginStartDp)) },
                    resetDescription = resetDefault,
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.rd_margin_end),
                    valueText = stringResource(
                        R.string.rd_unit_dp_fmt,
                        eiDecimal(style.marginEndDp, 0, locale),
                    ),
                    value = style.marginEndDp.toFloat(),
                    range = 0f..100f,
                    steps = 99,
                    onChange = { update(style.copy(marginEndDp = it.toInt())) },
                    horizontalPadding = rowPad,
                    onReset = { update(style.copy(marginEndDp = ReaderStyle.Default.marginEndDp)) },
                    resetDescription = resetDefault,
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.rd_margin_top),
                    valueText = stringResource(
                        R.string.rd_unit_dp_fmt,
                        eiDecimal(style.marginTopDp, 0, locale),
                    ),
                    value = style.marginTopDp.toFloat(),
                    range = 0f..100f,
                    steps = 99,
                    onChange = { update(style.copy(marginTopDp = it.toInt())) },
                    horizontalPadding = rowPad,
                    onReset = { update(style.copy(marginTopDp = ReaderStyle.Default.marginTopDp)) },
                    resetDescription = resetDefault,
                )
                EiRowDivider()
                SettingsSliderRow(
                    title = stringResource(R.string.rd_margin_bottom),
                    valueText = stringResource(
                        R.string.rd_unit_dp_fmt,
                        eiDecimal(style.marginBottomDp, 0, locale),
                    ),
                    value = style.marginBottomDp.toFloat(),
                    range = 0f..100f,
                    steps = 99,
                    onChange = { update(style.copy(marginBottomDp = it.toInt())) },
                    horizontalPadding = rowPad,
                    onReset = { update(style.copy(marginBottomDp = ReaderStyle.Default.marginBottomDp)) },
                    resetDescription = resetDefault,
                )
            }
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_justify),
                checked = style.justify,
                onChange = { update(style.copy(justify = it)) },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_hyphenation),
                checked = style.hyphenation,
                onChange = { update(style.copy(hyphenation = it)) },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_paragraph_indent),
                checked = style.paragraphIndent,
                onChange = { update(style.copy(paragraphIndent = it)) },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_first_letter),
                checked = style.firstLetterBold,
                onChange = { update(style.copy(firstLetterBold = it)) },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.rd_split_sentences),
                checked = style.splitSentences,
                onChange = { update(style.copy(splitSentences = it)) },
                horizontalPadding = rowPad,
            )
        }

        ReaderStyleSection(
            title = stringResource(R.string.rd_colors),
            inSheet = hostedInSheet,
            onReset = {
                applyStyle(
                    style.copy(
                        textColor = null,
                        backgroundId = ReaderStyle.Default.backgroundId,
                        backgroundImagePath = null,
                        backgroundImageName = null,
                    ),
                )
            },
        ) {
            TextColorSection(
                selected = style.textColor,
                onSelect = { update(style.copy(textColor = it)) },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            BackgroundSection(
                selectedId = style.backgroundId,
                onSelect = { id ->
                    applyStyle(
                        style.copy(
                            backgroundId = id,
                            textColor = null,
                            backgroundImagePath = null,
                            backgroundImageName = null,
                        ),
                    )
                },
                horizontalPadding = rowPad,
            )
            EiRowDivider()
            SettingsValueRow(
                title = stringResource(R.string.rd_custom_background),
                subtitle = if (style.backgroundImagePath != null) {
                    stringResource(R.string.rd_custom_background_active)
                } else {
                    null
                },
                value = style.backgroundImageName
                    ?: stringResource(R.string.rd_custom_asset_none),
                onClick = { backgroundPicker.launch(arrayOf("image/*")) },
                horizontalPadding = rowPad,
                trailing = if (style.backgroundImagePath != null) {
                    {
                        RemoveAssetButton(
                            contentDescription = stringResource(
                                R.string.rd_custom_background_remove,
                            ),
                            onClick = {
                                applyStyle(
                                    style.copy(
                                        backgroundImagePath = null,
                                        backgroundImageName = null,
                                    ),
                                )
                            },
                        )
                    }
                } else {
                    null
                },
            )
        }

        // Inside a sheet Reset lives in the header (see ReaderStylePanel); the
        // Settings page keeps its row because it is not a sheet.
        if (!hostedInSheet) {
            ReaderStyleSection(
                title = stringResource(R.string.rd_reset),
                inSheet = false,
            ) {
                SettingsValueRow(
                    title = stringResource(R.string.rd_reset_style),
                    value = "",
                    onClick = { resetConfirm = true },
                    horizontalPadding = rowPad,
                )
            }
        }
    }

    if (fontSheet && onOpenFontPicker == null) {
        ReaderFontChoiceSheet(
            selectedFontFamily = style.fontFamily,
            customFontName = style.customFontName?.takeIf { it.isNotBlank() },
            onSelect = {
                applyStyle(
                    style.copy(
                        fontFamily = it,
                        customFontPath = null,
                        customFontName = null,
                    ),
                )
            },
            onImport = {
                fontSheet = false
                fontPicker.launch(FontMimeTypes)
            },
            onClose = { fontSheet = false },
        )
    }
    if (resetConfirm && !hostedInSheet) {
        AppBottomSheet(
            title = stringResource(R.string.rd_reset_confirm_title),
            description = stringResource(R.string.rd_reset_confirm_desc),
            onClose = { resetConfirm = false },
            doneLabel = stringResource(R.string.rd_reset_style),
            doneDanger = true,
            closeLabel = stringResource(R.string.lib_cancel),
            onDone = {
                resetConfirm = false
                onReset()
            },
            content = {},
        )
    }
}

// Live sample of the current style. Uses the same text style, palette, scrim
// and custom font/background as the reader page so changes are visible before
// opening a book; "auto" follows the app theme like the reader does.
@Composable
fun ReaderStylePreview(style: ReaderStyle, modifier: Modifier = Modifier) {
    val auto = style.backgroundId == "auto"
    val palette = ReaderPalette.background(style.backgroundId)
    val pageBackground =
        if (auto) MaterialTheme.colorScheme.background else Color(palette.backgroundArgb)
    val displayStyle = if (auto && style.textColor == null) {
        style.copy(
            textColor = MaterialTheme.colorScheme.onBackground.toArgb().toLong() and 0xFFFFFFFFL,
        )
    } else {
        style
    }
    val textStyle = displayStyle.toTextStyle()
    val paragraphs = stringResource(R.string.rd_preview_sample).split("\n\n")
    val image = remember(style.backgroundImagePath) {
        style.backgroundImagePath?.let(::File)?.takeIf { it.isFile }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp, max = 220.dp)
            .clip(RoundedCornerShape(EiRadius.Card))
            .background(pageBackground),
    ) {
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            // Same palette-tinted scrim as the reader page so text contrast
            // over a custom photo matches what the reader will show.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(pageBackground.copy(alpha = ReaderBackgroundScrimAlpha)),
            )
        }
        // ponytail: preview caps vertical margins at 24/16dp so the sample
        // stays visible; lift the caps if the preview grows scrollable.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = style.marginStartDp.dp,
                    end = style.marginEndDp.dp,
                    top = minOf(style.marginTopDp, 24).dp,
                    bottom = minOf(style.marginBottomDp, 16).dp,
                ),
            verticalArrangement = Arrangement.spacedBy(style.paragraphSpacingDp.dp),
        ) {
            paragraphs.forEach { paragraph ->
                Text(
                    text = displayStyle.paragraphText(paragraph),
                    style = textStyle,
                )
            }
        }
    }
}

// Reading controls are shared by the reader More sheet and Settings → Reader.
// The reader hides the speed row: it runs autoscroll from the header toggle and
// its floating pill, so a second slider there would only duplicate it.
@Composable
fun ReaderReadingControls(
    style: ReaderStyle,
    onStyleChange: (ReaderStyle) -> Unit,
    hostedInSheet: Boolean = false,
    showAutoScrollSpeed: Boolean = true,
) {
    val update: (ReaderStyle) -> Unit = { onStyleChange(it.sanitized()) }
    val rowPad = if (hostedInSheet) 0.dp else EiSpace.L
    ReaderStyleSection(
        title = stringResource(R.string.rd_reading),
        inSheet = hostedInSheet,
    ) {
        SettingsSwitchRow(
            title = stringResource(R.string.rd_keep_screen_on),
            checked = style.keepScreenOn,
            onChange = { update(style.copy(keepScreenOn = it)) },
            horizontalPadding = rowPad,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.rd_fullscreen),
            subtitle = stringResource(R.string.rd_fullscreen_desc),
            checked = style.fullscreen,
            onChange = { update(style.copy(fullscreen = it)) },
            horizontalPadding = rowPad,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.rd_selectable_text),
            subtitle = stringResource(R.string.rd_selectable_text_desc),
            checked = style.selectableText,
            onChange = { update(style.copy(selectableText = it)) },
            horizontalPadding = rowPad,
        )
        EiRowDivider()
        SettingsSwitchRow(
            title = stringResource(R.string.rd_manual_highlight),
            checked = style.manualHighlight,
            onChange = { update(style.copy(manualHighlight = it)) },
            horizontalPadding = rowPad,
        )
        EiRowDivider()
        // Shared reading controls: rendered inline in the reader's More sheet
        // and as its own card in Settings > Reader.
        Text(
            text = stringResource(R.string.rd_menu_opens_with),
            style = MaterialTheme.typography.labelSmall,
            color = LocalEiExtraColors.current.muted,
            modifier = Modifier.padding(start = rowPad, top = EiSpace.S),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            modifier = Modifier.padding(horizontal = rowPad, vertical = EiSpace.S),
        ) {
            EiFilterChip(
                selected = !style.doubleTapMenu,
                onClick = { update(style.copy(doubleTapMenu = false)) },
                label = stringResource(R.string.rd_tap_one),
            )
            EiFilterChip(
                selected = style.doubleTapMenu,
                onClick = { update(style.copy(doubleTapMenu = true)) },
                label = stringResource(R.string.rd_tap_two),
            )
        }
        if (showAutoScrollSpeed) {
            EiRowDivider()
            AutoScrollSpeedRow(
                speed = style.autoScrollSpeed,
                onChange = { update(style.copy(autoScrollSpeed = it)) },
                horizontalPadding = rowPad,
            )
        }
    }
}

// Manga stores its autoscroll speed apart from the novel one. Settings shows
// the full manga controls plus the speed card; the reader sheet keeps them all
// in its own MangaStylePanel and the header pill drives the speed there.
@Composable
fun MangaReadingControls(
    mangaStyle: MangaReaderStyle,
    onMangaStyleChange: (MangaReaderStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(EiSize.Gap)) {
        MangaReaderSettingsControls(
            style = mangaStyle,
            onStyleChange = onMangaStyleChange,
            hostedInSheet = false,
        )
        ReaderStyleSection(
            title = stringResource(R.string.rd_autoscroll),
            inSheet = false,
        ) {
            AutoScrollSpeedRow(
                speed = mangaStyle.autoScrollSpeed,
                onChange = {
                    onMangaStyleChange(mangaStyle.copy(autoScrollSpeed = it).sanitized())
                },
                horizontalPadding = EiSpace.L,
            )
        }
    }
}

@Composable
private fun AutoScrollSpeedRow(
    speed: Int,
    onChange: (Int) -> Unit,
    horizontalPadding: Dp,
) {
    SettingsSliderRow(
        title = stringResource(R.string.rd_autoscroll_speed),
        valueText = stringResource(R.string.rd_autoscroll_speed_value, speed),
        value = speed.toFloat(),
        range = Autoscroll.MinSpeed.toFloat()..Autoscroll.MaxSpeed.toFloat(),
        steps = Autoscroll.SliderSteps,
        onChange = { onChange(it.roundToInt()) },
        horizontalPadding = horizontalPadding,
        onReset = { onChange(Autoscroll.DefaultSpeed) },
        resetDescription = stringResource(R.string.rd_reset_default),
    )
}

// One Style block in both hosts: a titled card on the Settings page, a flat
// collapsible SheetSection inside the reader Style sheet.
@Composable
private fun ReaderStyleSection(
    title: String,
    inSheet: Boolean,
    onReset: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Per-section reset restores only the rows inside that card; the global
    // reset keeps its confirm sheet and covers reading switches too.
    val resetLabel = stringResource(R.string.rd_reset)
    if (inSheet) {
        SheetSection(
            title = title,
            actionLabel = if (onReset != null) resetLabel else null,
            onAction = onReset,
            content = content,
        )
    } else {
        EiSectionCard(
            title = title,
            actionLabel = if (onReset != null) resetLabel else null,
            onAction = onReset,
            contentPadding = PaddingValues(0.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderPresetRow(
    style: ReaderStyle,
    onSelect: (ReaderStylePreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        ReaderStylePresets.all.forEach { preset ->
            EiFilterChip(
                selected = ReaderStylePresets.matches(style, preset),
                onClick = { onSelect(preset) },
                label = stringResource(preset.labelRes),
            )
        }
    }
}

// Collapsible sub-group inside a card/section: less-used controls fold away
// without leaving the page, and the choice survives scrolling via saveable.
@Composable
private fun ReaderStyleExpandable(
    title: String,
    horizontalPadding: Dp,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth()) {
        SettingsValueRow(
            title = title,
            value = "",
            onClick = { expanded = !expanded },
            horizontalPadding = horizontalPadding,
            stateDescription = stringResource(
                if (expanded) R.string.rd_expanded else R.string.rd_collapsed,
            ),
            trailing = {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = LocalEiExtraColors.current.muted,
                    modifier = Modifier.size(EiSize.Indicator),
                )
            },
        )
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextColorSection(
    selected: Long?,
    onSelect: (Long?) -> Unit,
    horizontalPadding: Dp,
) {
    val autoLabel = stringResource(R.string.rd_color_auto)
    Text(
        text = stringResource(R.string.rd_text_color),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = horizontalPadding,
            top = EiSpace.M,
            end = horizontalPadding,
        ),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = EiSpace.S),
    ) {
        EiSwatchDot(
            fill = MaterialTheme.colorScheme.surfaceContainerHighest,
            letterColor = MaterialTheme.colorScheme.onSurface,
            selected = selected == null,
            onClick = { onSelect(null) },
            contentDescription = autoLabel,
        )
        ReaderPalette.textColors.forEach { entry ->
            val fill = Color(entry.argb)
            EiSwatchDot(
                fill = fill,
                // Contrasting "A" matches the background swatches and keeps
                // both light and dark ink chips legible on the card.
                letterColor = contrastInkFor(fill),
                selected = selected == entry.argb,
                onClick = { onSelect(entry.argb) },
                contentDescription = stringResource(entry.labelRes),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackgroundSection(
    selectedId: String,
    onSelect: (String) -> Unit,
    horizontalPadding: Dp,
) {
    Text(
        text = stringResource(R.string.rd_background),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = horizontalPadding,
            top = EiSpace.M,
            end = horizontalPadding,
        ),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = EiSpace.S),
    ) {
        ReaderPalette.backgrounds.forEach { background ->
            val auto = background.id == "auto"
            EiSwatchDot(
                fill = if (auto) MaterialTheme.colorScheme.background else Color(background.backgroundArgb),
                letterColor = if (auto) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    Color(background.textArgb)
                },
                selected = selectedId == background.id,
                onClick = { onSelect(background.id) },
                contentDescription = stringResource(background.labelRes),
            )
        }
    }
}

// One font sheet for both hosts: import a custom TTF/OTF at the top, search
// the catalog, and judge each family by its own letters.
@Composable
internal fun ReaderFontChoiceSheet(
    selectedFontFamily: String,
    customFontName: String?,
    onSelect: (String) -> Unit,
    onImport: () -> Unit,
    onClose: () -> Unit,
) {
    var fontOptions by remember { mutableStateOf(ReaderFontCatalog.legacyOptions()) }
    LaunchedEffect(Unit) {
        fontOptions = ReaderFontCatalog.load()
    }
    var query by remember { mutableStateOf("") }
    val needle = query.trim()
    val genericLabels = mapOf(
        "alegreya" to stringResource(R.string.rd_font_alegreya),
        "serif" to stringResource(R.string.rd_font_serif),
        "sans-serif" to stringResource(R.string.rd_font_sans),
        "monospace" to stringResource(R.string.rd_font_mono),
    )
    val labelOf: (String) -> String = { key ->
        genericLabels[ReaderFontCatalog.canonicalKey(key)] ?: ReaderFontCatalog.displayName(key)
    }
    val filtered = if (needle.isEmpty()) {
        fontOptions
    } else {
        fontOptions.filter { key -> labelOf(key).contains(needle, ignoreCase = true) }
    }
    val selected = ReaderFontCatalog.canonicalKey(selectedFontFamily)
    val sample = stringResource(R.string.rd_font_sample)
    AppBottomSheet(
        title = stringResource(R.string.rd_font),
        description = stringResource(R.string.rd_typography),
        onClose = onClose,
        contentScrollable = false,
    ) {
        SettingsValueRow(
            title = stringResource(R.string.rd_custom_font),
            subtitle = if (customFontName != null) {
                stringResource(R.string.rd_custom_font_active)
            } else {
                null
            },
            value = customFontName?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.rd_font_import),
            onClick = onImport,
            horizontalPadding = 0.dp,
        )
        EiRowDivider()
        if (fontOptions.size > 15) {
            EiSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.rd_font_search),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(EiSpace.S))
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (filtered.isEmpty()) {
                item {
                    SettingsHint(stringResource(R.string.rd_font_search_empty))
                }
            } else {
                items(count = filtered.size, key = { filtered[it] }) { index ->
                    val key = filtered[index]
                    val specimen = readerFontSampleStyle(key)
                    SettingsRadioRow(
                        title = labelOf(key),
                        subtitle = sample,
                        selected = customFontName == null && key == selected,
                        onClick = { onSelect(key) },
                        titleStyle = specimen,
                        subtitleStyle = specimen,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoveAssetButton(
    contentDescription: String,
    onClick: () -> Unit,
) {
    EiIconButton(
        icon = Icons.Outlined.Delete,
        contentDescription = contentDescription,
        onClick = onClick,
        tint = LocalEiExtraColors.current.muted,
        iconSize = 18.dp,
    )
}

@Composable
private fun fontLabel(key: String): String = when (ReaderFontCatalog.canonicalKey(key)) {
    "alegreya" -> stringResource(R.string.rd_font_alegreya)
    "serif" -> stringResource(R.string.rd_font_serif)
    "sans-serif" -> stringResource(R.string.rd_font_sans)
    "monospace" -> stringResource(R.string.rd_font_mono)
    else -> ReaderFontCatalog.displayName(key)
}

internal val FontMimeTypes = arrayOf(
    "font/ttf",
    "font/otf",
    "application/x-font-ttf",
    "application/x-font-otf",
    "application/vnd.ms-opentype",
    "application/font-sfnt",
    "application/octet-stream",
)
