package dev.eireader.app.features.dashboard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.dashboard.data.DashboardDataProvider
import dev.eireader.app.features.dashboard.domain.ReadingStats
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SkeletonBar
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// Focused stats drill-in from the dashboard Today card: full time panel (goal,
// streak, week chart), per-day breakdown and the reading insights.
@Composable
fun StatsScreen(
    contentPadding: PaddingValues,
    provider: DashboardDataProvider,
    refreshKey: Int = 0,
) {
    var stats by remember { mutableStateOf<ReadingStats?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retryTick by remember { mutableStateOf(0) }

    LaunchedEffect(provider, refreshKey, retryTick) {
        failed = false
        try {
            stats = provider.readingStats()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            failed = true
        }
    }
    // Same local-midnight rollover as the dashboard.
    LaunchedEffect(provider) {
        while (true) {
            delay(msUntilNextLocalMidnight(ZonedDateTime.now()))
            retryTick++
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(EiSize.Gap),
        contentPadding = PaddingValues(
            start = EiSize.ScreenPad,
            end = EiSize.ScreenPad,
            top = contentPadding.calculateTopPadding() + EiSpace.S,
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        when {
            failed -> item(key = "error") {
                EiCard {
                    Text(
                        text = stringResource(R.string.dash_load_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(EiSpace.M))
                    EiButton(
                        onClick = { retryTick++ },
                        style = EiButtonStyle.Primary,
                    ) {
                        Text(text = stringResource(R.string.dash_retry))
                    }
                }
            }
            stats == null -> item(key = "loading") {
                EiCard(
                    contentPadding = PaddingValues(
                        horizontal = EiSpace.M,
                        vertical = EiSpace.S,
                    ),
                ) {
                    SkeletonBar(
                        modifier = Modifier.fillMaxWidth(),
                        height = 240.dp,
                        corner = EiRadius.Card,
                    )
                }
            }
            else -> {
                val current = stats!!
                item(key = "today") {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.M,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        TimeStatsPanel(
                            stats = current,
                            dailyGoalMinutes = AppSettings.dailyGoalMinutes,
                        )
                    }
                }
                item(key = "week") {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.M,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        WeekBreakdown(current.weekMs)
                    }
                }
                item(key = "insights") {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.M,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        ReadingInsights(stats = current)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekBreakdown(weekMs: List<Long>) {
    if (weekMs.isEmpty()) return
    val locale = LocalLocale.current.platformLocale
    val today = rememberLocalDate()
    val days = remember(weekMs, locale, today) { weekDayLabels(weekMs, locale, today) }
    val extra = LocalEiExtraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
        Text(
            text = stringResource(R.string.dash_insight_this_week),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        weekMs.forEachIndexed { index, ms ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = days[index],
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatDurationLocalized(ms),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
