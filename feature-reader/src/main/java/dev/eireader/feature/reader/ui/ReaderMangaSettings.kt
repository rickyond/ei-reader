package dev.eireader.feature.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.feature.reader.MangaColorFilter
import dev.eireader.feature.reader.MangaPagedNavigation
import dev.eireader.feature.reader.MangaReaderStyle
import dev.eireader.feature.reader.MangaReadingDirection
import dev.eireader.feature.reader.MangaReadingMode
import dev.eireader.feature.reader.MangaWebtoonPadding
import dev.eireader.feature.reader.R
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.ChipRow
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.SettingsSwitchRow
import dev.eireader.uikit.SheetSection
import kotlin.math.roundToInt

// Manga-only settings. Every control here maps to a viewer behavior; text
// typography and TTS never appear in this sheet. Reset lives in the sheet
// header, never as a section at the bottom.
@Composable
fun MangaReaderSettingsControls(
    style: MangaReaderStyle,
    onStyleChange: (MangaReaderStyle) -> Unit,
    modifier: Modifier = Modifier,
    // Settings renders the same groups as cards; the reader sheet keeps
    // collapsible sheet sections so Save/Cancel stay a draft.
    hostedInSheet: Boolean = true,
) {
    val update: (MangaReaderStyle) -> Unit = { onStyleChange(it.sanitized()) }
    val modeLabel = stringResource(
        if (style.mode == MangaReadingMode.Paged) R.string.rd_manga_paged else R.string.rd_manga_webtoon,
    )

    // SheetSections carry their own rhythm; Settings cards keep the standard gap.
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (hostedInSheet) 0.dp else EiSize.Gap),
    ) {
        MangaSection(hostedInSheet = hostedInSheet, title = stringResource(R.string.rd_manga_mode), summary = modeLabel) {
            ChipRow(
                options = listOf(
                    ChipOption(
                        MangaReadingMode.Paged.name,
                        stringResource(R.string.rd_manga_paged),
                    ),
                    ChipOption(
                        MangaReadingMode.Webtoon.name,
                        stringResource(R.string.rd_manga_webtoon),
                    ),
                ),
                selectedIds = setOf(style.mode.name),
                onToggle = { update(style.copy(mode = MangaReadingMode.valueOf(it))) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.padding(vertical = EiSpace.S),
            )
        }

        if (style.mode == MangaReadingMode.Paged) {
            MangaSection(
                hostedInSheet = hostedInSheet,
                title = stringResource(R.string.rd_manga_navigation),
                summary = navigationLabel(style.pagedNavigation),
            ) {
                ChipRow(
                    options = MangaPagedNavigation.entries.map {
                        ChipOption(it.name, navigationLabel(it))
                    },
                    selectedIds = setOf(style.pagedNavigation.name),
                    onToggle = {
                        update(style.copy(pagedNavigation = MangaPagedNavigation.valueOf(it)))
                    },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.padding(vertical = EiSpace.S),
                )
            }
        }

        MangaSection(hostedInSheet = hostedInSheet, title = stringResource(R.string.rd_manga_display)) {
            if (style.mode == MangaReadingMode.Paged) {
                ChipRow(
                    options = listOf(
                        ChipOption(
                            MangaReadingDirection.Ltr.name,
                            stringResource(R.string.rd_manga_ltr),
                        ),
                        ChipOption(
                            MangaReadingDirection.Rtl.name,
                            stringResource(R.string.rd_manga_rtl),
                        ),
                    ),
                    selectedIds = setOf(style.direction.name),
                    onToggle = {
                        update(style.copy(direction = MangaReadingDirection.valueOf(it)))
                    },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.padding(vertical = EiSpace.S),
                )
                if (style.pagedNavigation != MangaPagedNavigation.Swipe) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.rd_manga_invert_taps),
                        checked = style.tapZoneInvert,
                        onChange = { update(style.copy(tapZoneInvert = it)) },
                        horizontalPadding = 0.dp,
                    )
                }
            }
            Text(
                text = stringResource(R.string.rd_manga_double_tap),
                style = MaterialTheme.typography.labelSmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(top = EiSpace.S),
            )
            ChipRow(
                options = listOf(
                    ChipOption("none", stringResource(R.string.rd_manga_double_tap_none)),
                    ChipOption("menu", stringResource(R.string.rd_manga_double_tap_menu)),
                ),
                selectedIds = setOf(if (style.doubleTapMenu) "menu" else "none"),
                onToggle = { choice ->
                    update(style.copy(doubleTapMenu = choice == "menu"))
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.padding(bottom = EiSpace.S),
            )
            if (style.mode == MangaReadingMode.Paged) {
                SettingsSwitchRow(
                    title = stringResource(R.string.rd_manga_page_transition),
                    checked = style.pageTransition,
                    onChange = { update(style.copy(pageTransition = it)) },
                    horizontalPadding = 0.dp,
                )
            }
        }

        if (style.mode == MangaReadingMode.Webtoon) {
            MangaSection(
                hostedInSheet = hostedInSheet,
                title = stringResource(R.string.rd_manga_padding_title),
                summary = webtoonPaddingLabel(style.webtoonPadding),
            ) {
                Text(
                    text = stringResource(R.string.rd_manga_padding_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.padding(bottom = EiSpace.S),
                )
                ChipRow(
                    options = MangaWebtoonPadding.entries.map {
                        ChipOption(it.name, webtoonPaddingLabel(it))
                    },
                    selectedIds = setOf(style.webtoonPadding.name),
                    onToggle = {
                        update(style.copy(webtoonPadding = MangaWebtoonPadding.valueOf(it)))
                    },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.padding(bottom = EiSpace.S),
                )
            }
        }

        MangaSection(
            hostedInSheet = hostedInSheet,
            title = stringResource(R.string.rd_manga_page_counter),
            summary = stringResource(if (style.showPageCounter) R.string.rd_on else R.string.rd_off),
        ) {
            Text(
                text = stringResource(R.string.rd_manga_counter_desc),
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
                modifier = Modifier.padding(bottom = EiSpace.Xs),
            )
            SettingsSwitchRow(
                title = stringResource(R.string.rd_manga_counter_show),
                checked = style.showPageCounter,
                onChange = { update(style.copy(showPageCounter = it)) },
                horizontalPadding = 0.dp,
            )
        }

        MangaSection(
            hostedInSheet = hostedInSheet,
            title = stringResource(R.string.rd_manga_image),
            summary = "${(style.brightness * 100).roundToInt()}%",
        ) {
            SettingsSliderRow(
                title = stringResource(R.string.rd_manga_brightness),
                valueText = "${(style.brightness * 100).roundToInt()}%",
                value = style.brightness,
                range = MangaReaderStyle.MinBrightness..MangaReaderStyle.MaxBrightness,
                steps = 7,
                onChange = { update(style.copy(brightness = it)) },
                horizontalPadding = 0.dp,
                onReset = { update(style.copy(brightness = 1f)) },
                resetDescription = stringResource(R.string.rd_reset_default),
            )
            ChipRow(
                options = MangaColorFilter.entries.map {
                    ChipOption(it.name, colorFilterLabel(it))
                },
                selectedIds = setOf(style.colorFilter.name),
                onToggle = { update(style.copy(colorFilter = MangaColorFilter.valueOf(it))) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.padding(vertical = EiSpace.S),
            )
        }
    }
}

// One manga group in both hosts: a collapsible SheetSection inside the reader
// sheet, a titled card on the Settings page.
@Composable
private fun MangaSection(
    title: String,
    hostedInSheet: Boolean,
    summary: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (hostedInSheet) {
        SheetSection(title = title, summary = summary, content = content)
    } else {
        EiSectionCard(
            title = title,
            description = summary,
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = EiSpace.L, vertical = EiSpace.S),
                verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                content = content,
            )
        }
    }
}

@Composable
private fun navigationLabel(navigation: MangaPagedNavigation): String = stringResource(
    when (navigation) {
        MangaPagedNavigation.Swipe -> R.string.rd_manga_nav_swipe
        MangaPagedNavigation.TapEdges -> R.string.rd_manga_nav_tap
        MangaPagedNavigation.Both -> R.string.rd_manga_nav_both
    },
)

@Composable
private fun webtoonPaddingLabel(padding: MangaWebtoonPadding): String = stringResource(
    when (padding) {
        MangaWebtoonPadding.None -> R.string.rd_manga_padding_none
        MangaWebtoonPadding.Small -> R.string.rd_manga_padding_small
        MangaWebtoonPadding.Medium -> R.string.rd_manga_padding_medium
        MangaWebtoonPadding.Large -> R.string.rd_manga_padding_large
    },
)

@Composable
private fun colorFilterLabel(filter: MangaColorFilter): String = stringResource(
    when (filter) {
        MangaColorFilter.None -> R.string.rd_manga_filter_none
        MangaColorFilter.Grayscale -> R.string.rd_manga_filter_gray
        MangaColorFilter.Sepia -> R.string.rd_manga_filter_sepia
        MangaColorFilter.Invert -> R.string.rd_manga_filter_invert
    },
)
