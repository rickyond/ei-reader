package dev.eireader.app.core

import android.icu.text.RelativeDateTimeFormatter
import java.util.Locale
import kotlin.math.abs

internal enum class RelativeUnitKind { NOW, MINUTE, HOUR, DAY, WEEK, MONTH, YEAR }

internal data class RelativeTimeParts(
    val quantity: Long,
    val future: Boolean,
    val unit: RelativeUnitKind,
)

private const val MinuteMs = 60_000L
private const val HourMs = 60 * MinuteMs
private const val DayMs = 24 * HourMs
private const val WeekMs = 7 * DayMs
private const val MonthMs = 30 * DayMs
private const val YearMs = 365 * DayMs

internal fun relativeTimeParts(at: Long, now: Long): RelativeTimeParts {
    val delta = at - now
    val future = delta > 0
    val span = if (delta == Long.MIN_VALUE) Long.MAX_VALUE else abs(delta)
    return when {
        span < MinuteMs -> RelativeTimeParts(0, future, RelativeUnitKind.NOW)
        span < HourMs -> RelativeTimeParts(span / MinuteMs, future, RelativeUnitKind.MINUTE)
        span < DayMs -> RelativeTimeParts(span / HourMs, future, RelativeUnitKind.HOUR)
        span < WeekMs -> RelativeTimeParts(span / DayMs, future, RelativeUnitKind.DAY)
        span < MonthMs -> RelativeTimeParts(span / WeekMs, future, RelativeUnitKind.WEEK)
        span < YearMs -> RelativeTimeParts(span / MonthMs, future, RelativeUnitKind.MONTH)
        else -> RelativeTimeParts(span / YearMs, future, RelativeUnitKind.YEAR)
    }
}

// Relative time ("5 minutes ago", "in 2 days") in the app's own locale.
// DateUtils follows the device locale, ignoring the in-app language override.
internal fun relativeTimeLabel(at: Long, now: Long, locale: Locale): String {
    val parts = relativeTimeParts(at, now)
    return runCatching {
        val formatter = RelativeDateTimeFormatter.getInstance(locale)
        if (parts.unit == RelativeUnitKind.NOW) {
            formatter.format(
                RelativeDateTimeFormatter.Direction.PLAIN,
                RelativeDateTimeFormatter.AbsoluteUnit.NOW,
            )
        } else {
            val direction = if (parts.future) {
                RelativeDateTimeFormatter.Direction.NEXT
            } else {
                RelativeDateTimeFormatter.Direction.LAST
            }
            val unit = when (parts.unit) {
                RelativeUnitKind.MINUTE -> RelativeDateTimeFormatter.RelativeUnit.MINUTES
                RelativeUnitKind.HOUR -> RelativeDateTimeFormatter.RelativeUnit.HOURS
                RelativeUnitKind.DAY -> RelativeDateTimeFormatter.RelativeUnit.DAYS
                RelativeUnitKind.WEEK -> RelativeDateTimeFormatter.RelativeUnit.WEEKS
                RelativeUnitKind.MONTH -> RelativeDateTimeFormatter.RelativeUnit.MONTHS
                RelativeUnitKind.YEAR -> RelativeDateTimeFormatter.RelativeUnit.YEARS
                RelativeUnitKind.NOW -> error("handled above")
            }
            formatter.format(parts.quantity.toDouble(), direction, unit)
        }
    }.getOrDefault("")
}
