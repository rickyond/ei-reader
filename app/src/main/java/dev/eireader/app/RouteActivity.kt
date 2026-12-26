package dev.eireader.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Route requested by a notification or an internal screen. */
data class AppRouteRequest(
    val openBookKey: String? = null,
    val openUpdates: Boolean = false,
    val openAppUpdate: Boolean = false,
    val openUrl: String? = null,
    val openTitle: String = "",
) {
    val isActionable: Boolean
        get() = !openBookKey.isNullOrBlank() ||
            openUpdates ||
            openAppUpdate ||
            !openUrl.isNullOrBlank()
}

/**
 * Hand-off between [RouteActivity] and [MainActivity]. The exported launcher
 * activity never reads intent extras, so other apps cannot forge these routes.
 * Routes are queued in memory and mirrored to private prefs so a process death
 * between trampoline and launcher (or two rapid routes) does not lose them.
 */
object AppRoutes {
    private const val PrefsName = "app_routes"
    private const val KeyPending = "pending_routes"
    private val pending = ArrayDeque<AppRouteRequest>()

    @Synchronized
    fun post(context: Context, request: AppRouteRequest) {
        if (!request.isActionable) return
        hydrate(context)
        pending.addLast(request)
        persist(context)
    }

    /** Next unhandled route; stays persisted until [acknowledge]. */
    @Synchronized
    fun peek(context: Context): AppRouteRequest? {
        hydrate(context)
        return pending.firstOrNull()
    }

    @Synchronized
    fun acknowledge(context: Context, request: AppRouteRequest) {
        hydrate(context)
        val next = acknowledgeRouteQueue(pending.toList(), request)
        pending.clear()
        pending.addAll(next)
        persist(context)
    }

    /** Reload persisted routes before mutating so a new post never drops them. */
    private fun hydrate(context: Context) {
        if (pending.isNotEmpty()) return
        val stored = runCatching {
            context.applicationContext
                .getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
                .getString(KeyPending, null)
        }.getOrNull()
        pending.addAll(decodeAppRoutes(stored))
    }

    // Callers dispatch off the main thread (RouteActivity/MainActivity use
    // Dispatchers.IO). commit() guarantees the queue survives process death.
    private fun persist(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PrefsName, Context.MODE_PRIVATE)
                .edit()
                .putString(KeyPending, encodeAppRoutes(pending.toList()))
                .commit()
        }
    }
}

private fun encodeField(value: String): String =
    Base64.getUrlEncoder().withoutPadding()
        .encodeToString(value.toByteArray(Charsets.UTF_8))

private fun decodeField(token: String): String? =
    if (token == "!") {
        null
    } else {
        runCatching {
            String(Base64.getUrlDecoder().decode(token), Charsets.UTF_8)
        }.getOrNull()
    }

/** Removes the handled head only; stale or out-of-order acks are ignored. */
internal fun acknowledgeRouteQueue(
    queue: List<AppRouteRequest>,
    request: AppRouteRequest,
): List<AppRouteRequest> {
    if (queue.firstOrNull() != request) return queue
    return queue.drop(1)
}

/** Length-safe wire format: one route per line, tab separated base64 fields. */
internal fun encodeAppRoutes(routes: List<AppRouteRequest>): String =
    routes.joinToString("\n") { route ->
        listOf(
            route.openBookKey?.let(::encodeField) ?: "!",
            if (route.openUpdates) "1" else "0",
            if (route.openAppUpdate) "1" else "0",
            route.openUrl?.let(::encodeField) ?: "!",
            encodeField(route.openTitle),
        ).joinToString("\t")
    }

internal fun decodeAppRoutes(raw: String?): List<AppRouteRequest> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 5) return@mapNotNull null
        val title = decodeField(parts[4]) ?: return@mapNotNull null
        val book = decodeField(parts[0])
        val url = decodeField(parts[3])
        if (parts[0] != "!" && book == null) return@mapNotNull null
        if (parts[3] != "!" && url == null) return@mapNotNull null
        AppRouteRequest(
            openBookKey = book,
            openUpdates = parts[1] == "1",
            openAppUpdate = parts[2] == "1",
            openUrl = url,
            openTitle = title,
        )
    }.filter { it.isActionable }.toList()
}

/**
 * Non-exported trampoline for notification and in-app intents. PendingIntents
 * and internal callers can start it; external apps cannot.
 */
class RouteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val openBook = intent.getStringExtra(MainActivity.EXTRA_OPEN_BOOK)
            ?.takeIf { it.isNotBlank() }
        val url = intent.getStringExtra(MainActivity.EXTRA_OPEN_URL)
            ?.takeIf { it.isNotBlank() }
        val request = AppRouteRequest(
            openBookKey = openBook,
            openUpdates = openBook == null &&
                intent.getBooleanExtra(MainActivity.EXTRA_OPEN_UPDATES, false),
            openAppUpdate = intent.getBooleanExtra(MainActivity.EXTRA_OPEN_APP_UPDATE, false),
            openUrl = url,
            openTitle = intent.getStringExtra(MainActivity.EXTRA_OPEN_TITLE).orEmpty(),
        )
        lifecycleScope.launch {
            // Prefs write is disk I/O; keep it off the main thread and finish
            // the hand-off before starting the launcher activity.
            try {
                if (request.isActionable) {
                    withContext(Dispatchers.IO) { AppRoutes.post(applicationContext, request) }
                }
                runCatching {
                    startActivity(
                        Intent(this@RouteActivity, MainActivity::class.java).addFlags(
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP,
                        ),
                    )
                }
            } finally {
                finish()
            }
        }
    }
}
