package dev.eireader.app.features.downloads.data

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.eireader.core.log.EiLog
import java.util.concurrent.TimeUnit

/** WorkManager constraints derived from the persisted download preferences. */
internal data class DownloadConstraintsSpec(
    val networkType: NetworkType,
    val requiresCharging: Boolean,
)

internal fun downloadConstraintsSpec(
    wifiOnly: Boolean,
    chargingOnly: Boolean,
): DownloadConstraintsSpec = DownloadConstraintsSpec(
    networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
    requiresCharging = chargingOnly,
)

/** One unique WorkManager chain per book; Room rows decide what is left. */
class WorkManagerDownloadScheduler(
    context: Context,
    private val wifiOnly: () -> Boolean = { false },
    private val chargingOnly: () -> Boolean = { false },
) : DownloadScheduler {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    private fun constraints(): Constraints = downloadConstraintsSpec(wifiOnly(), chargingOnly()).let { spec ->
        Constraints.Builder()
            .setRequiredNetworkType(spec.networkType)
            .setRequiresCharging(spec.requiresCharging)
            .build()
    }

    override fun enqueue(bookId: Long) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_BOOK_ID to bookId))
            .setConstraints(constraints())
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                DownloadRetryPolicy.INITIAL_BACKOFF_MS,
                TimeUnit.MILLISECONDS,
            )
            // WorkInfo does not expose inputData, so the book id tag lets
            // updateConstraints rebuild the same request.
            .addTag(TAG)
            .addTag(bookTag(bookId))
            .build()
        workManager.enqueueUniqueWork(
            workName(bookId),
            // Appends when a worker is already running; a finished chain is
            // replaced so a later "+100" starts fresh work.
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    override fun cancel(bookId: Long) {
        workManager.cancelUniqueWork(workName(bookId))
    }

    /**
     * Re-applies the preference constraints to queued (ENQUEUED) book chains.
     * ponytail: BLOCKED children of an APPEND_OR_REPLACE chain keep their
     * enqueue-time constraints; update if chains ever need live resync.
     */
    fun updateConstraints() {
        val constraints = constraints()
        val infos = workManager.getWorkInfosByTag(TAG)
        infos.addListener(
            {
                runCatching { infos.get() }
                    .onFailure { EiLog.w("downloads", "event=download-constraints-failed", it) }
                    .getOrNull()
                    ?.filter { it.state == WorkInfo.State.ENQUEUED }
                    ?.forEach { info ->
                        val bookId = info.tags
                            .firstOrNull { it.startsWith("$TAG-") }
                            ?.removePrefix("$TAG-")
                            ?.toLongOrNull()
                        // Legacy work without a book tag cannot be rebuilt
                        // safely; leave it queued with its old constraints.
                        if (bookId == null) return@forEach
                        runCatching {
                            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                                .setId(info.id)
                                .setInputData(workDataOf(DownloadWorker.KEY_BOOK_ID to bookId))
                                .setConstraints(constraints)
                                .setBackoffCriteria(
                                    BackoffPolicy.EXPONENTIAL,
                                    DownloadRetryPolicy.INITIAL_BACKOFF_MS,
                                    TimeUnit.MILLISECONDS,
                                )
                                .addTag(TAG)
                                .addTag(bookTag(bookId))
                                .build()
                            workManager.updateWork(request)
                        }.onFailure {
                            EiLog.w("downloads", "event=download-constraints-failed", it)
                        }
                    }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun workName(bookId: Long): String = "download-book-$bookId"

    private fun bookTag(bookId: Long): String = "$TAG-$bookId"

    private companion object {
        const val TAG = "download-book"
    }
}
