package dev.eireader.app.features.updates.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.eireader.app.BuildConfig
import dev.eireader.app.EiApp
import dev.eireader.app.features.settings.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One daily check; only a genuinely available release produces a notification. */
class AppUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as EiApp
        app.awaitStartup()
        if (!AppSettings.persistedSnapshot().appUpdateCheck) return Result.success()
        return withContext(Dispatchers.IO) {
            val graph = app.pluginGraph
            val fetch = AppReleaseFetch { url, headers, timeoutMs ->
                graph.fetchRemote(url, headers, timeoutMs, followRedirects = true)
            }
            val result = AppUpdateChecker(fetch).check(BuildConfig.VERSION_NAME)
            val now = System.currentTimeMillis()
            AppSettings.appUpdateLastCheckedAt = now
            if (result is AppUpdateResult.Available &&
                AppUpdateScheduler.shouldNotify(
                    version = result.version,
                    settings = AppSettings.persistedSnapshot(),
                    now = now,
                )
            ) {
                AppUpdateScheduler.notifyAvailable(
                    context = applicationContext,
                    release = result,
                    currentVersion = BuildConfig.VERSION_NAME,
                )
            }
            // Up-to-date, no releases and errors are not worth a daily
            // notification. Errors are deliberately never reported as
            // success.
            Result.success()
        }
    }
}
