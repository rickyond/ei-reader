package dev.eireader.app.features.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.dashboard.data.DashboardDataProvider
import dev.eireader.app.features.dashboard.domain.ReadingRangeStats
import dev.eireader.app.features.dashboard.domain.ReadingStats
import dev.eireader.app.features.dashboard.domain.StatsRange
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SkeletonBar
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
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
    var goalEditOpen by remember { mutableStateOf(false) }
    var statsRange by remember { mutableStateOf(StatsRange.WEEK) }
    // Tag the buckets with the range that produced them: right after a chip
    // switch the previous bucket count must not render under the new labels.
    var rangeResult by remember { mutableStateOf<Pair<StatsRange, ReadingRangeStats>?>(null) }
    var rangeFailed by remember { mutableStateOf(false) }
    var rangeRetryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(provider, refreshKey, retryTick, rangeRetryTick, statsRange) {
        rangeResult = null
        rangeFailed = false
        try {
            rangeResult = statsRange to provider.readingRange(statsRange)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            rangeFailed = true
        }
    }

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

    val rangeLocale = LocalLocale.current.platformLocale
    val rangeToday = rememberLocalDate()
    val rangeData = rangeResult?.takeIf { it.first == statsRange }?.second?.takeIf { !rangeFailed }
    val rangeBucketLabels = remember(statsRange, rangeData, rangeLocale, rangeToday) {
        rangeData?.let { rangeLabels(statsRange, it.buckets, rangeLocale, rangeToday) } ?: emptyList()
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
                            onGoalEdit = { goalEditOpen = true },
                        )
                    }
                }
                item(key = "range") {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.M,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                            EiChipFlow {
                                EiFilterChip(
                                    selected = statsRange == StatsRange.WEEK,
                                    onClick = { statsRange = StatsRange.WEEK },
                                    label = stringResource(R.string.dash_range_week),
                                )
                                EiFilterChip(
                                    selected = statsRange == StatsRange.MONTH,
                                    onClick = { statsRange = StatsRange.MONTH },
                                    label = stringResource(R.string.dash_range_month),
                                )
                                EiFilterChip(
                                    selected = statsRange == StatsRange.ALL,
                                    onClick = { statsRange = StatsRange.ALL },
                                    label = stringResource(R.string.dash_range_all),
                                )
                            }
                            val data = rangeResult?.takeIf { it.first == statsRange }?.second
                            when {
                                rangeFailed -> Column(
                                    verticalArrangement = Arrangement.spacedBy(EiSpace.S),
                                ) {
                                    Text(
                                        text = stringResource(R.string.dash_load_error),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalEiExtraColors.current.muted,
                                    )
                                    EiButton(
                                        onClick = { rangeRetryTick++ },
                                        style = EiButtonStyle.Primary,
                                    ) {
                                        Text(text = stringResource(R.string.dash_retry))
                                    }
                                }
                                data == null -> SkeletonBar(
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 120.dp,
                                    corner = EiRadius.Card,
                                )
                                else -> {
                                    val average = data.totalMs / data.buckets.size.coerceAtLeast(1)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = formatDurationLocalized(data.totalMs),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (statsRange == StatsRange.ALL) {
                                                stringResource(
                                                    R.string.dash_range_avg_month_fmt,
                                                    formatDurationLocalized(average),
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.dash_week_avg_fmt,
                                                    formatDurationLocalized(average),
                                                )
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalEiExtraColors.current.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (rangeData != null && rangeBucketLabels.size == rangeData.buckets.size) {
                    // Rows stay separate lazy cards so an all-time list with
                    // many months never composes in one shot.
                    item(key = "range_breakdown_header") {
                        Text(
                            text = stringResource(
                                when (statsRange) {
                                    StatsRange.WEEK -> R.string.dash_range_week
                                    StatsRange.MONTH -> R.string.dash_range_month
                                    StatsRange.ALL -> R.string.dash_range_all
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    itemsIndexed(
                        items = rangeData.buckets,
                        key = { index, _ -> "range_row_$index" },
                    ) { index, ms ->
                        EiCard(
                            contentPadding = PaddingValues(
                                horizontal = EiSpace.M,
                                vertical = EiSpace.Xs,
                            ),
                        ) {
                            RangeBreakdownRow(label = rangeBucketLabels[index], ms = ms)
                        }
                    }
                }
                item(key = "heatmap") {
                    EiCard(
                        contentPadding = PaddingValues(
                            horizontal = EiSpace.M,
                            vertical = EiSpace.S,
                        ),
                    ) {
                        StreakHeatmap(
                            monthMs = current.monthMs,
                            goalMinutes = AppSettings.dailyGoalMinutes,
                        )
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
    if (goalEditOpen) {
        GoalEditSheet(onClose = { goalEditOpen = false })
    }
}

private fun rangeLabels(
    range: StatsRange,
    buckets: List<Long>,
    locale: Locale,
    today: LocalDate,
): List<String> = when (range) {
    StatsRange.WEEK -> weekDayLabels(buckets, locale, today)
    StatsRange.MONTH -> {
        val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
        List(buckets.size) { index ->
            formatter.format(today.minusDays((buckets.size - 1 - index).toLong()))
        }
    }
    StatsRange.ALL -> List(buckets.size) { index ->
        val month = YearMonth.from(today).minusMonths((buckets.size - 1 - index).toLong())
        "${month.month.getDisplayName(TextStyle.SHORT, locale)} ${month.year}"
    }
}

// Heatmap intensity from the daily goal: 0 = no time, 4 = goal reached.
internal fun heatmapLevel(ms: Long, goalMs: Long): Int = when {
    ms <= 0L -> 0
    goalMs <= 0L -> 4
    ms >= goalMs -> 4
    ms * 3 >= goalMs * 2 -> 3
    ms * 3 >= goalMs -> 2
    else -> 1
}

// 30-day calendar heatmap: five intensity steps over the daily goal, Monday
// first, tap a cell to see its date and duration.
@Composable
private fun StreakHeatmap(monthMs: List<Long>, goalMinutes: Int) {
    if (monthMs.isEmpty()) return
    val locale = LocalLocale.current.platformLocale
    val today = rememberLocalDate()
    val extra = LocalEiExtraColors.current
    val goalMs = goalMinutes * 60_000L
    var selectedDay by remember(monthMs) { mutableIntStateOf(monthMs.lastIndex) }
    val selectedIndex = selectedDay.coerceIn(0, monthMs.lastIndex)
    val dateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val shape = RoundedCornerShape(EiRadius.Badge)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val accent = extra.accent
    val selectedOutline = MaterialTheme.colorScheme.onSurface
    val leading = today.minusDays((monthMs.size - 1).toLong()).dayOfWeek.value - 1
    val cells: List<Int?> = List(leading) { null } + monthMs.indices.toList()
    val selectedDate = today.minusDays((monthMs.size - 1 - selectedIndex).toLong())
    Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
        Text(
            text = stringResource(R.string.dash_heatmap_title),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val gap = EiSpace.Xxs
            val fit = ((maxWidth - gap * 6) / 7f).coerceAtLeast(0.dp)
            val cellSize = maxOf(fit, EiSize.Touch)
            val scroll = rememberScrollState()
            Column(
                modifier = if (cellSize > fit) {
                    Modifier.horizontalScroll(scroll)
                } else {
                    Modifier
                },
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                cells.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { index ->
                            if (index == null) {
                                Spacer(modifier = Modifier.size(cellSize))
                            } else {
                                val date = today.minusDays((monthMs.size - 1 - index).toLong())
                                val duration = formatDurationLocalized(monthMs[index])
                                val description = stringResource(
                                    R.string.dash_heatmap_cell_cd,
                                    dateFormatter.format(date),
                                    duration,
                                )
                                val level = heatmapLevel(monthMs[index], goalMs)
                                val fill = when (level) {
                                    0 -> track
                                    1 -> accent.copy(alpha = 0.25f)
                                    2 -> accent.copy(alpha = 0.45f)
                                    3 -> accent.copy(alpha = 0.70f)
                                    else -> accent
                                }
                                Box(
                                    modifier = Modifier
                                        .size(cellSize)
                                        .clip(shape)
                                        .background(fill)
                                        .then(
                                            if (index == selectedIndex) {
                                                Modifier.border(1.5.dp, selectedOutline, shape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable(role = Role.Button) { selectedDay = index }
                                        .semantics {
                                            contentDescription = description
                                            selected = index == selectedIndex
                                        },
                                )
                            }
                        }
                        repeat(7 - row.size) {
                            Spacer(modifier = Modifier.size(cellSize))
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(
                R.string.dash_heatmap_selected_fmt,
                dateFormatter.format(selectedDate),
                formatDurationLocalized(monthMs[selectedIndex]),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
            modifier = Modifier.padding(top = EiSpace.Xxs),
        )
    }
}

@Composable
private fun RangeBreakdownRow(label: String, ms: Long) {
    val extra = LocalEiExtraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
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
