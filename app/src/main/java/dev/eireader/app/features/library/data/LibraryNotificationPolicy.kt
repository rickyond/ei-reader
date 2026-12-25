package dev.eireader.app.features.library.data

import java.time.Instant
import java.time.ZoneId

/** What a notification call should do for the current run. */
enum class UpdateNotificationAction {
    Post,
    Suppress,
    Accumulate,
    PostDigest,
}

enum class UpdateNotificationKind { Result, Failure, Challenge }

/**
 * Quiet window [start, end) local hours. When start > end it wraps midnight
 * (22..7 = 22:00-06:59); equal bounds mean disabled.
 */
fun isQuietHour(hour: Int, start: Int, end: Int): Boolean {
    if (start == end) return false
    val h = ((hour % 24) + 24) % 24
    return if (start < end) {
        h in start until end
    } else {
        h >= start || h < end
    }
}

/**
 * One decision point for update notifications:
 * - errors-only drops successful results but keeps failures/challenges;
 * - daily digest accumulates successes and posts one summary a day at/after
 *   [digestHour]; during quiet hours successes are still accumulated for the
 *   digest instead of being dropped;
 * - quiet hours suppress everything else (failures/challenges, non-digest results).
 */
fun decideUpdateNotification(
    kind: UpdateNotificationKind,
    hour: Int,
    errorsOnly: Boolean,
    quietHours: Boolean,
    quietStart: Int,
    quietEnd: Int,
    dailyDigest: Boolean,
    digestAlreadyPostedToday: Boolean,
    digestHour: Int = LibraryUpdateNotifications.DigestHour,
): UpdateNotificationAction {
    val quiet = quietHours && isQuietHour(hour, quietStart, quietEnd)
    if (errorsOnly && kind == UpdateNotificationKind.Result) {
        return UpdateNotificationAction.Suppress
    }
    if (dailyDigest && kind == UpdateNotificationKind.Result) {
        if (quiet) return UpdateNotificationAction.Accumulate
        return if (!digestAlreadyPostedToday && hour >= digestHour) {
            UpdateNotificationAction.PostDigest
        } else {
            UpdateNotificationAction.Accumulate
        }
    }
    if (quiet) return UpdateNotificationAction.Suppress
    return UpdateNotificationAction.Post
}

/** Local calendar day key ("2026-12-25") for the digest watermark. */
fun digestDay(at: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toString()

/** Local hour (0..23) for quiet-hours and digest checks. */
fun localHour(at: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
    Instant.ofEpochMilli(at).atZone(zone).hour

/**
 * Delay for the digest flush worker. Zero means a digest is due right now.
 * Quiet hours are skipped hour by hour (both for a digest due later today and
 * one due tomorrow), so the worker wakes at the first allowed hour at/after
 * [digestHour] instead of hitting backoff retries.
 */
fun digestFlushDelayMillis(
    now: Long,
    hour: Int,
    postedToday: Boolean,
    quietHours: Boolean,
    quietStart: Int,
    quietEnd: Int,
    digestHour: Int = LibraryUpdateNotifications.DigestHour,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val current = Instant.ofEpochMilli(now).atZone(zone)
    fun quiet(atHour: Int): Boolean =
        quietHours && isQuietHour(atHour, quietStart, quietEnd)
    val due = !postedToday && hour >= digestHour && !quiet(hour)
    if (due) return 0L
    var target = if (!postedToday && hour >= digestHour) {
        current.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
    } else {
        var next = current.toLocalDate().atTime(digestHour, 0).atZone(zone)
        if (!next.isAfter(current)) {
            next = current.toLocalDate().plusDays(1).atTime(digestHour, 0).atZone(zone)
        }
        next
    }
    var guard = 0
    while (guard < 24 * 7 && (target.hour < digestHour || quiet(target.hour))) {
        target = target.plusHours(1)
        guard++
    }
    return (target.toInstant().toEpochMilli() - now).coerceAtLeast(0L)
}

/** Milliseconds until the next local [digestHour]:00, today or tomorrow. */
fun nextDigestDelayMillis(
    now: Long,
    digestHour: Int = LibraryUpdateNotifications.DigestHour,
    zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val current = Instant.ofEpochMilli(now).atZone(zone)
    var target = current.toLocalDate().atTime(digestHour, 0).atZone(zone)
    if (!target.isAfter(current)) {
        target = current.toLocalDate().plusDays(1).atTime(digestHour, 0).atZone(zone)
    }
    return (target.toInstant().toEpochMilli() - now).coerceAtLeast(0L)
}

/** Book with the most new chapters; ties break by title, same as the inbox. */
fun libraryUpdateTopTarget(targets: List<UpdatedBook>): UpdatedBook? =
    targets
        .filter { it.bookKey.isNotBlank() && it.newChapters > 0 }
        .sortedWith(compareByDescending<UpdatedBook> { it.newChapters }.thenBy { it.title })
        .firstOrNull()

/** Filter applied to the Updates run history chips. */
fun filterRunHistory(
    history: List<dev.eireader.app.features.library.domain.LibraryRunRecord>,
    filter: dev.eireader.app.features.library.domain.LibraryRunFilter,
): List<dev.eireader.app.features.library.domain.LibraryRunRecord> = when (filter) {
    dev.eireader.app.features.library.domain.LibraryRunFilter.All -> history
    dev.eireader.app.features.library.domain.LibraryRunFilter.Updated ->
        history.filter { it.updated > 0 || it.newChapters > 0 }
    dev.eireader.app.features.library.domain.LibraryRunFilter.Failed ->
        history.filter { it.failed > 0 }
}
