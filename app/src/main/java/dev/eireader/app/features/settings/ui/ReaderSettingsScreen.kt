package dev.eireader.app.features.settings.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiSectionCard
import dev.eireader.uikit.SettingsPage
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.app.di.ReaderGraph
import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.ui.MangaReadingControls
import dev.eireader.feature.reader.ui.ReaderReadingControls
import dev.eireader.feature.reader.ui.ReaderStyleControls
import kotlin.math.roundToInt

// Reader: typography, layout, colors, reading switches and reset. Changes go
// straight to the same config the reader renders; the reader's Style sheet
// keeps only visual style, while reading switches live in More.
@Composable
fun ReaderSettingsScreen(
    contentPadding: PaddingValues,
    readerGraph: ReaderGraph,
) {
    val config by readerGraph.config.config.collectAsState()
    SettingsPage(contentPadding) {
        item(key = "reader-style") {
            ReaderStyleControls(
                style = config.style,
                onStyleChange = readerGraph.config::setStyle,
                onReset = { readerGraph.config.setStyle(ReaderStyle.Default) },
                assets = readerGraph.assets,
            )
        }
        item(key = "reader-reading") {
            ReaderReadingControls(
                style = config.style,
                onStyleChange = readerGraph.config::setStyle,
            )
        }
        item(key = "reader-goal") {
            EiSectionCard(
                title = stringResource(R.string.st_goal_title),
                description = stringResource(R.string.st_goal_desc),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsSliderRow(
                    title = stringResource(R.string.dash_goal_title),
                    valueText = stringResource(
                        R.string.st_goal_value_fmt,
                        AppSettings.dailyGoalMinutes,
                    ),
                    value = AppSettings.dailyGoalMinutes.toFloat(),
                    range = 5f..120f,
                    steps = 22,
                    onChange = {
                        AppSettings.dailyGoalMinutes =
                            (it / 5f).roundToInt().coerceIn(1, 24) * 5
                    },
                )
            }
        }
        item(key = "reader-manga") {
            MangaReadingControls(
                mangaStyle = config.mangaStyle,
                onMangaStyleChange = readerGraph.config::setMangaStyle,
            )
        }
    }
}
