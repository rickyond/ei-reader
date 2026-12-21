package dev.eireader.app.features.dashboard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.SettingsSliderRow
import dev.eireader.uikit.isLargeText
import dev.eireader.app.features.dashboard.domain.ReadingStats
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.format.TextStyle
import dev.eireader.uikit.LocalEiLocale
import dev.eireader.uikit.eiDecimal
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlinx.coroutines.delay

// Big durations (>= 10 h) lose their minutes: "≈ 74 h" reads better than
// "73 h 48 min" on cards and rails. Null keeps the exact h/min format.
internal fun approxHours(ms: Long): Int? {
    val minutes = ms / 60_000L
    if (minutes < 600L) return null
    return ((minutes + 30L) / 60L).toInt()
}

// Duration with localized units (shared by the dashboard panels).
@Composable
internal fun formatDurationLocalized(ms: Long): String {
    val locale = LocalEiLocale.current
    val minutes = (ms / 60_000).toInt()
    val min = stringResource(R.string.dash_unit_min)
    val h = stringResource(R.string.dash_unit_h)
    approxHours(ms)?.let { hours ->
        return stringResource(
            R.string.dash_duration_approx_fmt,
            eiDecimal(hours, 0, locale),
            h,
        )
    }
    if (minutes < 60) return "${eiDecimal(minutes, 0, locale)} $min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) {
        "${eiDecimal(hours, 0, locale)} $h"
    } else {
        "${eiDecimal(hours, 0, locale)} $h ${eiDecimal(rest, 0, locale)} $min"
    }
}

// "About 2 h 9 min left" for normal estimates, "≈ 74 h left" for big ones
// (avoids "About ≈ 74 h left").
@Composable
internal fun formatTimeLeftLocalized(ms: Long): String {
    val duration = formatDurationLocalized(ms)
    return if (approxHours(ms) != null) {
        stringResource(R.string.dash_time_left_approx_fmt, duration)
    } else {
        stringResource(R.string.dash_time_left_fmt, duration)
    }
}

// Time until the next local midnight; the dashboard uses it to roll "today"
// over while it stays open across midnight.
internal fun msUntilNextLocalMidnight(now: ZonedDateTime): Long {
    val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return Duration.between(now, next).toMillis().coerceAtLeast(1_000L)
}

private val WeekBarArea = 24.dp
private val WeekBarMax = 12.dp

// Compact "Today" Bento stats block (no standalone outer plate; hosted inside a
// EiCard at the top of Dashboard):
//   1. TODAY eyebrow + delta alongside total time and compact read/TTS legend,
//   2. 5dp split bar,
//   3. 7-day spark-chart (32dp bars) with daily mean.
@Composable
fun TimeStatsPanel(
    stats: ReadingStats,
    modifier: Modifier = Modifier,
    dailyGoalMinutes: Int = 20,
    // Opens the goal editor sheet from the goal row; null keeps the row inert.
    onGoalEdit: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    val total = stats.today.totalMs
    val largeText = isLargeText()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        if (largeText) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs)) {
                Text(
                    text = stringResource(R.string.dash_today),
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.accent,
                )
                DeltaLabel(todayMs = total, yesterdayMs = stats.yesterdayMs)
            }
            Spacer(modifier = Modifier.height(EiSpace.Xxs))
            Text(
                text = formatDurationLocalized(total),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs)) {
                LegendItem(
                    color = extra.accent,
                    value = formatDurationLocalized(stats.today.readMs),
                    label = stringResource(R.string.dash_stat_read),
                )
                LegendItem(
                    color = extra.muted,
                    value = formatDurationLocalized(stats.today.listenMs),
                    label = stringResource(R.string.dash_stat_listened),
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val maxLegendWidth = maxWidth * 0.48f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                        ) {
                            Text(
                                text = stringResource(R.string.dash_today),
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.accent,
                                maxLines = 1,
                            )
                            DeltaLabel(todayMs = total, yesterdayMs = stats.yesterdayMs)
                        }
                        Spacer(modifier = Modifier.height(EiSpace.Xxs))
                        Text(
                            text = formatDurationLocalized(total),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
                        modifier = Modifier
                            .widthIn(max = maxLegendWidth)
                            .width(IntrinsicSize.Max)
                            .padding(start = EiSpace.S),
                    ) {
                        LegendItem(
                            color = extra.accent,
                            value = formatDurationLocalized(stats.today.readMs),
                            label = stringResource(R.string.dash_stat_read),
                            modifier = Modifier.fillMaxWidth(),
                            spread = true,
                        )
                        LegendItem(
                            color = extra.muted,
                            value = formatDurationLocalized(stats.today.listenMs),
                            label = stringResource(R.string.dash_stat_listened),
                            modifier = Modifier.fillMaxWidth(),
                            spread = true,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(EiSpace.Xs))
        SplitBar(readMs = stats.today.readMs, listenMs = stats.today.listenMs)

        if (dailyGoalMinutes > 0) {
            Spacer(modifier = Modifier.height(EiSpace.S))
            GoalStreakRow(
                todayMs = total,
                goalMinutes = dailyGoalMinutes,
                streakDays = stats.streakDays,
                onGoalEdit = onGoalEdit,
            )
        }

        Spacer(modifier = Modifier.height(EiSpace.S))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Spacer(modifier = Modifier.height(EiSpace.S))
        WeekChart(weekMs = stats.weekMs)
    }
}

// Own sheet/card on the dashboard: lifetime-ish snapshot from the same
// bounded session range; finished books come from the library counter, the
// rest from the range read.
@Composable
internal fun ReadingInsights(
    stats: ReadingStats,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    val numberLocale = LocalEiLocale.current
    val none = stringResource(R.string.dash_insight_none)
    val booksFinished = eiDecimal(stats.booksFinished, 0, numberLocale)
    val weekTotal = formatDurationLocalized(stats.weekMs.sum())
    val avgChapter = stats.avgChapterMs
        ?.takeIf { it >= 60_000L }
        ?.let { formatDurationLocalized(it) }
        ?: none
    val hour = stats.peakHour
    val peakHour = if (hour != null) {
        remember(hour, locale) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(locale)
                .format(LocalTime.of(hour, 0))
        }
    } else {
        none
    }
    val cells = listOf(
        stringResource(R.string.dash_insight_books_finished) to booksFinished,
        stringResource(R.string.dash_insight_this_week) to weekTotal,
        stringResource(R.string.dash_insight_avg_chapter) to avgChapter,
        stringResource(R.string.dash_insight_peak_hour) to peakHour,
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(EiSpace.S),
    ) {
        Text(
            text = stringResource(R.string.dash_insights_title),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (isLargeText()) {
            cells.forEach { (label, value) ->
                InsightCell(label = label, value = value)
            }
        } else {
            cells.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                ) {
                    row.forEach { (label, value) ->
                        InsightCell(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalEiExtraColors.current.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Daily target progress ring + streak count. Both numbers come from the same
// reading_sessions range as the week chart, so this row costs no extra query.
@Composable
private fun GoalStreakRow(
    todayMs: Long,
    goalMinutes: Int,
    streakDays: Int,
    onGoalEdit: (() -> Unit)? = null,
) {
    val extra = LocalEiExtraColors.current
    val goalMs = goalMinutes * 60_000L
    if (goalMs <= 0L) return
    val fraction = (todayMs.toFloat() / goalMs).coerceIn(0f, 1f)
    val reached = todayMs >= goalMs
    val title = stringResource(
        if (reached) R.string.dash_goal_reached else R.string.dash_goal_title,
    )
    val progress = stringResource(
        R.string.dash_goal_progress_fmt,
        formatDurationLocalized(todayMs),
        formatDurationLocalized(goalMs),
    )
    val streakText = if (streakDays > 0) {
        stringResource(R.string.dash_streak_days_fmt, streakDays)
    } else {
        stringResource(R.string.dash_streak_none)
    }
    val streakColor = if (streakDays > 0) extra.accent else extra.muted
    val titleColor = if (reached) extra.accent else extra.muted
    val ring = @Composable {
        GoalRing(
            fraction = fraction,
            accent = extra.accent,
            track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
        )
    }
    val clickableModifier = if (onGoalEdit != null) {
        Modifier
            .heightIn(min = EiSize.Touch)
            .clip(RoundedCornerShape(EiRadius.Control))
            .clickable(role = Role.Button, onClick = onGoalEdit)
    } else {
        Modifier
    }
    if (isLargeText()) {
        Column(
            modifier = clickableModifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
            ) {
                ring()
                GoalProgressCopy(title = title, progress = progress, titleColor = titleColor)
            }
            Text(
                text = streakText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = streakColor,
            )
        }
    } else {
        Row(
            modifier = clickableModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ring()
            Spacer(modifier = Modifier.width(EiSpace.M))
            GoalProgressCopy(
                title = title,
                progress = progress,
                titleColor = titleColor,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = streakText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = streakColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = EiSpace.S),
            )
        }
    }
}

// Inline daily-goal editor: the same 5..120 step-5 slider as Settings >
// Reader, reachable from the dashboard/stats goal row without leaving the
// screen. AppSettings debounces the durable write.
@Composable
internal fun GoalEditSheet(onClose: () -> Unit) {
    AppBottomSheet(
        title = stringResource(R.string.st_goal_title),
        description = stringResource(R.string.st_goal_desc),
        onClose = onClose,
        doneLabel = stringResource(R.string.lib_done),
        onDone = onClose,
    ) {
        SettingsSliderRow(
            title = stringResource(R.string.dash_goal_title),
            valueText = stringResource(R.string.st_goal_value_fmt, AppSettings.dailyGoalMinutes),
            value = AppSettings.dailyGoalMinutes.toFloat(),
            range = 5f..120f,
            steps = 22,
            onChange = { value ->
                AppSettings.dailyGoalMinutes = (value / 5f).roundToInt().coerceIn(1, 24) * 5
            },
            horizontalPadding = 0.dp,
        )
    }
}

@Composable
private fun GoalProgressCopy(
    title: String,
    progress: String,
    titleColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = progress,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GoalRing(
    fraction: Float,
    accent: androidx.compose.ui.graphics.Color,
    track: androidx.compose.ui.graphics.Color,
) {
    Canvas(modifier = Modifier.size(34.dp)) {
        val stroke = 3.dp.toPx()
        drawArc(
            color = track,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        if (fraction > 0f) {
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

// "+29 min vs yesterday": accent when up, muted when down or equal. Hidden
// when there is no yesterday to compare with.
@Composable
private fun DeltaLabel(todayMs: Long, yesterdayMs: Long) {
    if (yesterdayMs <= 0L) return
    val delta = todayMs - yesterdayMs
    val sign = when {
        delta > 0 -> "+"
        delta < 0 -> "−"
        else -> "±"
    }
    val value = if (delta == 0L) formatDurationLocalized(0) else formatDurationLocalized(abs(delta))
    Text(
        text = stringResource(R.string.dash_stat_vs_yesterday_fmt, sign + value),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = if (delta > 0) LocalEiExtraColors.current.accent else LocalEiExtraColors.current.muted,
        maxLines = if (isLargeText()) 2 else 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// One slim bar, two segments sized by share. With nothing logged yet it is just
// the empty track.
@Composable
private fun SplitBar(readMs: Long, listenMs: Long) {
    val extra = LocalEiExtraColors.current
    val total = readMs + listenMs
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(EiRadius.Split))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
    ) {
        if (total > 0) {
            if (readMs > 0) {
                Box(
                    modifier = Modifier
                        .weight(readMs.toFloat())
                        .height(5.dp)
                        .background(extra.accent),
                )
            }
            if (listenMs > 0) {
                if (readMs > 0) Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .weight(listenMs.toFloat())
                        .height(5.dp)
                        .background(extra.muted),
                )
            }
        }
    }
}

@Composable
private fun LegendItem(
    color: androidx.compose.ui.graphics.Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    spread: Boolean = false,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Spacer(modifier = Modifier.width(EiSpace.Xs))
        if (spread) {
            // Column is IntrinsicSize.Max, so the dots line up on the left
            // while each value+label pair stays flush right.
            Spacer(modifier = Modifier.weight(1f))
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(EiSpace.Xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalEiExtraColors.current.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Short localized day names ending today, oldest first. Shared by the week
// chart and the full stats breakdown so both use the same labels.
internal fun weekDayLabels(
    weekMs: List<Long>,
    locale: java.util.Locale,
    today: LocalDate = LocalDate.now(),
): List<String> {
    if (weekMs.isEmpty()) return emptyList()
    return List(weekMs.size) { i ->
        today.minusDays((weekMs.size - 1 - i).toLong())
            .dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    }
}

// Local date that flips at midnight even when the reloaded week values are
// identical (an all-zero week would otherwise keep yesterday's day labels).
@Composable
internal fun rememberLocalDate(): LocalDate {
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(msUntilNextLocalMidnight(ZonedDateTime.now()))
            today = LocalDate.now()
        }
    }
    return today
}

@Composable
private fun WeekChart(weekMs: List<Long>) {
    if (weekMs.isEmpty()) return
    val extra = LocalEiExtraColors.current
    val max = weekMs.max().coerceAtLeast(1L)
    val average = weekMs.sum() / weekMs.size
    // Day names ending today; recomputed when the week reloads, the locale
    // changes, or the date rolls over.
    val locale = LocalLocale.current.platformLocale
    val today = rememberLocalDate()
    val days = remember(weekMs, locale, today) { weekDayLabels(weekMs, locale, today) }

    val avgText = stringResource(R.string.dash_week_avg_fmt, formatDurationLocalized(average))
    if (isLargeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs)) {
            Text(
                text = stringResource(R.string.dash_week_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = avgText,
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxAvgWidth = maxWidth / 2
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.dash_week_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = avgText,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = maxAvgWidth)
                        .padding(start = EiSpace.S),
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(EiSpace.Xs))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        weekMs.forEachIndexed { index, ms ->
            val isToday = index == weekMs.lastIndex
            val dayLabel = days[index]
            val dayValue = formatDurationLocalized(ms)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics {
                        contentDescription = "$dayLabel, $dayValue"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WeekBarArea),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // Empty day = a short neutral stub, never an invisible bar.
                    val barHeight = if (ms <= 0L) {
                        3.dp
                    } else {
                        (WeekBarArea * (ms.toFloat() / max)).coerceAtLeast(5.dp)
                    }
                    Box(
                        modifier = Modifier
                            .width(WeekBarMax)
                            .height(barHeight)
                            .clip(RoundedCornerShape(EiRadius.Split))
                            .background(
                                when {
                                    ms <= 0L -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                    isToday -> extra.accent
                                    else -> extra.muted.copy(alpha = 0.55f)
                                },
                            ),
                    )
                }
                Spacer(modifier = Modifier.height(EiSpace.Xxs))
                Text(
                    text = days[index],
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (isToday) extra.accent else extra.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
