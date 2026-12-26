package dev.eireader.app.features.library.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import dev.eireader.app.EiApp
import dev.eireader.app.MainActivity
import dev.eireader.app.R
import dev.eireader.app.RouteActivity
import dev.eireader.app.features.settings.data.AppLanguage
import dev.eireader.app.features.settings.data.AppSettings

/**
 * One result notification per update run, never one per book. Errors are also
 * surfaced, because a silent failure is indistinguishable from "no new
 * chapters".
 */
object LibraryUpdateNotifications {
    const val ChannelId = "library_updates"
    /** Daily digest never posts before this local hour. */
    const val DigestHour = 8
    private const val NotificationId = 7301
    private const val RequestCode = 7302
    /** Updates-only intents use another slot so they do not rewrite book links. */
    private const val UpdatesRequestCode = 7304
    /** Digest uses its own slot so a challenge/result can never overwrite it. */
    private const val DigestNotificationId = 7303
    private const val DigestRetryMillis = 30L * 60L * 1000L
    private val digestLock = Any()

    fun ensureChannel(context: Context) {
        val localized = AppLanguage.wrap(context, AppSettings.appLanguage)
        val manager = localized.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                ChannelId,
                localized.getString(R.string.st_updates_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = localized.getString(R.string.st_updates_notif_channel_desc)
                setShowBadge(false)
            },
        )
    }

    fun notifyResult(
        context: Context,
        newChapters: Int,
        checked: Int,
        updatedBooks: Int,
        failedBooks: Int,
        lines: List<Pair<String, Int>>,
        skipped: Int = 0,
        targets: List<UpdatedBook> = emptyList(),
    ) {
        val localized = AppLanguage.wrap(context, AppSettings.appLanguage)
        val now = System.currentTimeMillis()
        val hour = localHour(now)
        if (newChapters > 0) {
            var postNow = false
            synchronized(digestLock) {
                val action = decideUpdateNotification(
                    // A run that found chapters is a result even when some
                    // books failed; daily digest must still collect those
                    // chapters. Under errors-only mode a mixed run still
                    // surfaces its failures.
                    kind = if (
                        newChapters > 0 &&
                        !(AppSettings.libraryErrorsOnly && failedBooks > 0)
                    ) {
                        UpdateNotificationKind.Result
                    } else {
                        UpdateNotificationKind.Failure
                    },
                    hour = hour,
                    errorsOnly = AppSettings.libraryErrorsOnly,
                    quietHours = AppSettings.libraryQuietHours,
                    quietStart = AppSettings.libraryQuietStartHour,
                    quietEnd = AppSettings.libraryQuietEndHour,
                    dailyDigest = AppSettings.libraryDailyDigest,
                    digestAlreadyPostedToday =
                        AppSettings.libraryDigestLastDay == digestDay(now),
                )
                when (action) {
                    UpdateNotificationAction.Suppress -> Unit
                    UpdateNotificationAction.Post -> postNow = true
                    UpdateNotificationAction.Accumulate -> {
                        accumulateDigest(checked, updatedBooks, failedBooks, newChapters)
                        LibraryUpdateScheduler.scheduleDigestFlush(
                            context,
                            digestScheduleDelay(
                                now = now,
                                hour = hour,
                                postedToday =
                                    AppSettings.libraryDigestLastDay == digestDay(now),
                            ),
                        )
                    }
                    UpdateNotificationAction.PostDigest -> {
                        val posted = postDigest(
                            context = context,
                            localized = localized,
                            checked = AppSettings.libraryDigestChecked + checked,
                            updated = AppSettings.libraryDigestUpdated + updatedBooks,
                            failed = AppSettings.libraryDigestFailed + failedBooks,
                            newChapters = AppSettings.libraryDigestNewChapters + newChapters,
                        )
                        if (posted) {
                            markDigestPosted(context, now)
                        } else {
                            // Keep totals pending and retry soon, not tomorrow.
                            accumulateDigest(checked, updatedBooks, failedBooks, newChapters)
                            LibraryUpdateScheduler.scheduleDigestFlush(
                                context,
                                DigestRetryMillis,
                            )
                        }
                    }
                }
            }
            if (!postNow) return
            if (AppSettings.libraryErrorsOnly) {
                // Errors-only run with both chapters and failures surfaces the
                // failure, never the success "New chapters" title/body.
                if (failedBooks > 0) {
                    postFailure(
                        context = context,
                        title = localized.getString(R.string.st_updates_notif_failed_title),
                        text = localized.getString(R.string.st_updates_notif_failed_fmt, failedBooks),
                    )
                }
                return
            }
            val title = localized.getString(R.string.st_updates_notif_new_title)
            val text = if (failedBooks > 0) {
                localized.getString(
                    R.string.st_updates_notif_new_failed_fmt,
                    newChapters,
                    updatedBooks,
                    failedBooks,
                )
            } else {
                localized.getString(R.string.st_updates_notif_new_fmt, newChapters, updatedBooks)
            }
            val top = libraryUpdateTopTarget(targets)
            postSuccess(
                context = context,
                localized = localized,
                title = title,
                text = text,
                checked = checked,
                updatedBooks = updatedBooks,
                failedBooks = failedBooks,
                lines = lines,
                skipped = skipped,
                openBookKey = top?.bookKey,
            )
            return
        }
        val action = decideUpdateNotification(
            kind = UpdateNotificationKind.Failure,
            hour = hour,
            errorsOnly = AppSettings.libraryErrorsOnly,
            quietHours = AppSettings.libraryQuietHours,
            quietStart = AppSettings.libraryQuietStartHour,
            quietEnd = AppSettings.libraryQuietEndHour,
            dailyDigest = AppSettings.libraryDailyDigest,
            digestAlreadyPostedToday = AppSettings.libraryDigestLastDay == digestDay(now),
        )
        if (action == UpdateNotificationAction.Suppress) return
        if (failedBooks > 0) {
            postFailure(
                context = context,
                title = localized.getString(R.string.st_updates_notif_failed_title),
                text = localized.getString(R.string.st_updates_notif_failed_fmt, failedBooks),
            )
        }
    }

    fun notifyFailure(context: Context, message: String?) {
        val now = System.currentTimeMillis()
        if (decideUpdateNotification(
                kind = UpdateNotificationKind.Failure,
                hour = localHour(now),
                errorsOnly = AppSettings.libraryErrorsOnly,
                quietHours = AppSettings.libraryQuietHours,
                quietStart = AppSettings.libraryQuietStartHour,
                quietEnd = AppSettings.libraryQuietEndHour,
                dailyDigest = AppSettings.libraryDailyDigest,
                digestAlreadyPostedToday = false,
            ) == UpdateNotificationAction.Suppress
        ) {
            return
        }
        val localized = AppLanguage.wrap(context, AppSettings.appLanguage)
        val text = message?.takeIf { it.isNotBlank() }
            ?: localized.getString(R.string.st_updates_notif_failed_generic)
        postFailure(
            context = context,
            title = localized.getString(R.string.st_updates_notif_failed_title),
            text = text,
        )
    }

    /**
     * A source hit a Cloudflare challenge in the background. The solve needs a
     * visible WebView, so the notification only routes the user to Updates
     * where the existing failure card offers Solve. New chapters found before
     * the challenge are still announced, so the run does not lose them.
     */
    fun notifyChallenge(
        context: Context,
        sourceLabel: String,
        newChapters: Int = 0,
        checked: Int = 0,
        updatedBooks: Int = 0,
        failedBooks: Int = 0,
    ) {
        val now = System.currentTimeMillis()
        val hour = localHour(now)
        // Decide the challenge alert first so a posted alert never also
        // accumulates the same new chapters into the digest (double count).
        val action = decideUpdateNotification(
            kind = UpdateNotificationKind.Challenge,
            hour = hour,
            errorsOnly = AppSettings.libraryErrorsOnly,
            quietHours = AppSettings.libraryQuietHours,
            quietStart = AppSettings.libraryQuietStartHour,
            quietEnd = AppSettings.libraryQuietEndHour,
            dailyDigest = AppSettings.libraryDailyDigest,
            digestAlreadyPostedToday = AppSettings.libraryDigestLastDay == digestDay(now),
        )
        val digestChapters = shouldAccumulateChallengeDigest(
            action = action,
            newChapters = newChapters,
            dailyDigest = AppSettings.libraryDailyDigest,
            errorsOnly = AppSettings.libraryErrorsOnly,
        )
        if (digestChapters) {
            synchronized(digestLock) {
                accumulateDigest(checked, updatedBooks, failedBooks, newChapters)
                LibraryUpdateScheduler.scheduleDigestFlush(
                    context,
                    digestScheduleDelay(
                        now = now,
                        hour = hour,
                        postedToday = AppSettings.libraryDigestLastDay == digestDay(now),
                    ),
                )
            }
        }
        // Quiet hours suppress the challenge alert itself; chapters already
        // went to the digest above when enabled.
        if (action != UpdateNotificationAction.Post) return
        val localized = AppLanguage.wrap(context, AppSettings.appLanguage)
        val text = if (
            newChapters > 0 && !digestChapters && !AppSettings.libraryErrorsOnly
        ) {
            localized.getString(R.string.st_updates_notif_cf_new_fmt, newChapters, sourceLabel)
        } else {
            localized.getString(R.string.st_updates_notif_cf_fmt, sourceLabel)
        }
        post(
            context = context,
            title = localized.getString(R.string.st_updates_notif_cf_title),
            text = text,
            style = null,
            subText = null,
            actionLabel = localized.getString(R.string.st_updates_notif_cf_action),
        )
    }

    /**
     * Posts the accumulated daily digest if its hour has arrived. Returns false
     * when the queued worker should retry through WorkManager backoff (too
     * early, quiet hours, or delivery failure); missing notification permission
     * keeps the totals pending without a tight retry loop.
     */
    fun flushDigest(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!AppSettings.libraryDailyDigest) return true
        // Errors-only means successful runs stay silent, including the digest.
        if (AppSettings.libraryErrorsOnly) return true
        synchronized(digestLock) {
            if (AppSettings.libraryDigestLastDay == digestDay(now)) return true
            val pendingNew = AppSettings.libraryDigestNewChapters
            if (pendingNew <= 0) return true
            val hour = localHour(now)
            if (hour < DigestHour) return false
            if (
                AppSettings.libraryQuietHours &&
                isQuietHour(
                    hour,
                    AppSettings.libraryQuietStartHour,
                    AppSettings.libraryQuietEndHour,
                )
            ) {
                return false
            }
            if (!canPost(context)) return true
            val localized = AppLanguage.wrap(context, AppSettings.appLanguage)
            val posted = postDigest(
                context = context,
                localized = localized,
                checked = AppSettings.libraryDigestChecked,
                updated = AppSettings.libraryDigestUpdated,
                failed = AppSettings.libraryDigestFailed,
                newChapters = pendingNew,
            )
            if (posted) markDigestPosted(context, now)
            return posted
        }
    }

    /**
     * Re-arms the pending digest after notification permission is granted or at
     * startup. A flush that ran without permission keeps totals pending and
     * returns success, so without this nudge the digest would never be posted.
     */
    fun reschedulePendingDigest(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ) {
        val today = digestDay(now)
        if (!shouldSchedulePendingDigest(
                dailyDigest = AppSettings.libraryDailyDigest,
                errorsOnly = AppSettings.libraryErrorsOnly,
                pendingChapters = AppSettings.libraryDigestNewChapters,
                lastDigestDay = AppSettings.libraryDigestLastDay,
                today = today,
                canPost = canPost(context),
            )
        ) {
            return
        }
        LibraryUpdateScheduler.scheduleDigestFlush(
            context,
            digestScheduleDelay(now = now, hour = localHour(now), postedToday = false),
        )
    }

    /** Delay before the one-shot digest flush; 0 posts it as soon as possible. */
    private fun digestScheduleDelay(now: Long, hour: Int, postedToday: Boolean): Long =
        digestFlushDelayMillis(
            now = now,
            hour = hour,
            postedToday = postedToday,
            quietHours = AppSettings.libraryQuietHours,
            quietStart = AppSettings.libraryQuietStartHour,
            quietEnd = AppSettings.libraryQuietEndHour,
        )

    private fun accumulateDigest(
        checked: Int,
        updated: Int,
        failed: Int,
        newChapters: Int,
    ) {
        AppSettings.libraryDigestChecked += checked
        AppSettings.libraryDigestUpdated += updated
        AppSettings.libraryDigestFailed += failed
        AppSettings.libraryDigestNewChapters += newChapters
    }

    private fun markDigestPosted(context: Context, now: Long) {
        AppSettings.libraryDigestLastDay = digestDay(now)
        AppSettings.libraryDigestChecked = 0
        AppSettings.libraryDigestUpdated = 0
        AppSettings.libraryDigestFailed = 0
        AppSettings.libraryDigestNewChapters = 0
        // Persist right away (worker is on IO): the app's debounced settings
        // writer could lose the watermark on process death and replay a digest.
        runCatching {
            (context.applicationContext as? EiApp)?.settingsStore
                ?.save(AppSettings.persistedSnapshot())
        }
    }

    private fun postDigest(
        context: Context,
        localized: Context,
        checked: Int,
        updated: Int,
        failed: Int,
        newChapters: Int,
    ): Boolean {
        val text = if (failed > 0) {
            localized.getString(
                R.string.st_updates_notif_new_failed_fmt,
                newChapters,
                updated,
                failed,
            )
        } else {
            localized.getString(
                R.string.st_updates_notif_new_fmt,
                newChapters,
                updated,
            )
        }
        return post(
            context = context,
            title = localized.getString(R.string.st_updates_notif_digest_title),
            text = text,
            style = null,
            subText = localized.getString(
                R.string.st_updates_notif_summary_fmt,
                checked,
                updated,
                failed,
            ),
            notificationId = DigestNotificationId,
        )
    }

    private fun postSuccess(
        context: Context,
        localized: Context,
        title: String,
        text: String,
        checked: Int,
        updatedBooks: Int,
        failedBooks: Int,
        lines: List<Pair<String, Int>>,
        skipped: Int,
        openBookKey: String?,
    ) {
        if (!canPost(context)) return
        ensureChannel(context)
        val style = Notification.InboxStyle().setBigContentTitle(title)
        libraryUpdateInboxLines(
            books = lines,
            skipped = skipped,
            format = { bookTitle, count ->
                localized.getString(R.string.st_updates_notif_book_line_fmt, bookTitle, count)
            },
            more = { remaining ->
                localized.getString(R.string.st_updates_notif_more_fmt, remaining)
            },
            skippedFormat = { count ->
                localized.getString(R.string.st_updates_notif_skipped_fmt, count)
            },
        ).forEach(style::addLine)
        post(
            context = context,
            title = title,
            text = text,
            style = style,
            subText = localized.getString(
                R.string.st_updates_notif_summary_fmt,
                checked,
                updatedBooks,
                failedBooks,
            ),
            actionLabel = if (openBookKey != null) {
                localized.getString(R.string.st_updates_notif_open_book)
            } else {
                null
            },
            openBookKey = openBookKey,
        )
    }

    private fun postFailure(context: Context, title: String, text: String) {
        post(context = context, title = title, text = text, style = null, subText = null)
    }

    private fun post(
        context: Context,
        title: String,
        text: String,
        style: Notification.Style?,
        subText: String?,
        actionLabel: String? = null,
        openBookKey: String? = null,
        notificationId: Int = NotificationId,
    ): Boolean {
        if (!canPost(context)) return false
        ensureChannel(context)
        val openUpdates = PendingIntent.getActivity(
            context,
            if (openBookKey != null) RequestCode else UpdatesRequestCode,
            Intent(context, RouteActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (openBookKey != null) {
                    putExtra(MainActivity.EXTRA_OPEN_BOOK, openBookKey)
                } else {
                    putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(context, ChannelId)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setLargeIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openUpdates)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
        if (actionLabel != null) {
            builder.addAction(
                Notification.Action.Builder(null, actionLabel, openUpdates).build(),
            )
        }
        if (subText != null) builder.setSubText(subText)
        if (style != null) builder.setStyle(style)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return runCatching { manager.notify(notificationId, builder.build()) }.isSuccess
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}

/** A posted challenge alert claims new chapters itself; only a suppressed one defers them to digest. */
internal fun shouldAccumulateChallengeDigest(
    action: UpdateNotificationAction,
    newChapters: Int,
    dailyDigest: Boolean,
    errorsOnly: Boolean,
): Boolean = action != UpdateNotificationAction.Post &&
    dailyDigest &&
    !errorsOnly &&
    newChapters > 0

/** Pending digest needs re-arming only when enabled, unposted, non-empty and permitted. */
internal fun shouldSchedulePendingDigest(
    dailyDigest: Boolean,
    errorsOnly: Boolean,
    pendingChapters: Int,
    lastDigestDay: String,
    today: String,
    canPost: Boolean,
): Boolean = dailyDigest &&
    !errorsOnly &&
    pendingChapters > 0 &&
    lastDigestDay != today &&
    canPost

/**
 * Inbox lines for the library notification. Keeps the first [limit] books and
 * collapses the rest into one "and N more" line.
 */
internal fun libraryUpdateLines(
    books: List<Pair<String, Int>>,
    limit: Int = 5,
    format: (String, Int) -> String,
    more: (Int) -> String,
): List<String> {
    val valid = books
        .filter { it.first.isNotBlank() && it.second > 0 }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    val shown = valid.take(limit).map { (title, count) -> format(title, count) }
    val remaining = valid.size - shown.size
    return if (remaining > 0) shown + more(remaining) else shown
}

/** Same lines, plus one "N skipped" line when a source was cooling down. */
internal fun libraryUpdateInboxLines(
    books: List<Pair<String, Int>>,
    skipped: Int,
    format: (String, Int) -> String,
    more: (Int) -> String,
    skippedFormat: (Int) -> String,
): List<String> {
    if (skipped <= 0) return libraryUpdateLines(books, format = format, more = more)
    // The skipped line takes the last slot: three book lines plus the "more"
    // summary keep the inbox at five lines together with it.
    return libraryUpdateLines(books, limit = 3, format = format, more = more) +
        skippedFormat(skipped)
}
