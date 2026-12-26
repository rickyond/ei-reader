package dev.eireader.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dev.eireader.core.log.EiFileLogger
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSpinner
import dev.eireader.uikit.EiTheme
import dev.eireader.uikit.ThemeBackground
import dev.eireader.uikit.ThemeMode
import dev.eireader.app.design.deleteBackgroundFile
import dev.eireader.app.design.isPresetBackgroundPath
import dev.eireader.app.design.loadBgLibrary
import dev.eireader.app.design.loadThemePrefs
import dev.eireader.app.design.rememberBackgroundBitmap
import dev.eireader.app.design.saveBgLibrary
import dev.eireader.app.design.saveThemePrefs
import dev.eireader.app.design.themePrefsChanges
import dev.eireader.app.features.settings.data.AppLanguage
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.ui.uiLocale
import dev.eireader.app.features.webview.ui.LocalWebUserAgent
import dev.eireader.app.shell.EiShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Real entry: theme state hoisted here so the header sheet and the settings
// screen drive the same app theme. Mode + custom background URI persist in
// SharedPreferences (stdlib, no datastore dep); saved backgrounds are copied
// into app storage and listed in the same prefs. Portrait is locked.
class MainActivity : ComponentActivity() {
    // Notification "Open source" arrives as a new intent; Compose observes
    // this state and routes the in-app WebView once per value. The active
    // route stays persisted in AppRoutes until its callback acknowledges it so
    // process death before navigation resumes it, and queued routes (even two
    // identical URLs) are delivered one at a time in order.
    private val activeRoute = mutableStateOf<AppRouteRequest?>(null)
    private var routeGeneration by mutableStateOf(0L)
    private val routeMutex = Mutex()
    private val pendingOpenUrl = derivedStateOf {
        activeRoute.value?.openUrl?.takeIf { it.isNotBlank() }
    }
    private val pendingOpenTitle = derivedStateOf { activeRoute.value?.openTitle.orEmpty() }
    // Library-update notification: route to the Updates screen once per intent.
    private val pendingOpenUpdates = derivedStateOf {
        activeRoute.value?.let { it.openBookKey == null && it.openUpdates } ?: false
    }
    // Library-update notification with a top book: open its book page directly.
    private val pendingOpenBook = derivedStateOf {
        activeRoute.value?.openBookKey?.takeIf { it.isNotBlank() }
    }
    // App-update notification: route to Settings -> Updates once per intent.
    private val pendingOpenAppUpdate = derivedStateOf {
        activeRoute.value?.openAppUpdate == true
    }
    private var navController: androidx.navigation.NavHostController? = null

    // The app language is applied before the activity's resources are built,
    // so the first frame already uses the saved locale (no AppCompat).
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase, AppSettings.appLanguage))
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyPendingRoute()
    }

    override fun onSaveInstanceState(outState: android.os.Bundle) {
        super.onSaveInstanceState(outState)
        navController?.currentBackStackEntry?.destination?.route?.let { route ->
            outState.putString("saved_route", route)
        }
    }

    // Route prefs are disk I/O; call these only from Dispatchers.IO.
    private fun peekPendingRoute(): AppRouteRequest? = AppRoutes.peek(this)

    private fun consumeActiveRoute(current: AppRouteRequest): AppRouteRequest? {
        AppRoutes.acknowledge(this, current)
        return AppRoutes.peek(this)
    }

    private fun applyPendingRoute() {
        lifecycleScope.launch {
            routeMutex.withLock {
                if (activeRoute.value != null) return@withLock
                val next = withContext(Dispatchers.IO) { peekPendingRoute() }
                if (activeRoute.value == null) {
                    activeRoute.value = next
                    routeGeneration++
                }
            }
        }
    }

    /** Drops the handled route from the persisted queue and advances. */
    private fun acknowledgeActiveRoute(expectedGeneration: Long) {
        if (!isCurrentRouteGeneration(expectedGeneration, routeGeneration)) return
        lifecycleScope.launch {
            routeMutex.withLock {
                if (!isCurrentRouteGeneration(expectedGeneration, routeGeneration)) {
                    return@withLock
                }
                val current = activeRoute.value ?: return@withLock
                val next = withContext(Dispatchers.IO) { consumeActiveRoute(current) }
                activeRoute.value = next
                routeGeneration++
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge-to-edge: ПРОЗРАЧНЫЕ системные бары без окраски ОС (которая до
        // этого «накладывала цвет» поверх темы над навигацией Android) и без
        // 3-кнопочного контраст-скрима. Insets поглощают родительские панели
        // (AppHeader → statusBars, EiTabBar → navigationBars).
        WindowCompat.enableEdgeToEdge(window)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        applyPendingRoute()
        val initialRoute = savedInstanceState?.getString("saved_route")
        val (savedMode, savedBg) = loadThemePrefs(applicationContext)
        // Filtering the saved library stats each local file; keep it off the
        // frame thread (StrictMode flags disk reads from the main thread).
        val savedLibrary = runBlocking(Dispatchers.IO) {
            loadBgLibrary(applicationContext, savedBg)
        }
        setContent {
            // Hoisted so the NavController is created before the DB gate and
            // survives process death / restore (otherwise the back stack resets
            // to the start destination on restore).
            val navController = rememberNavController()
            this.navController = navController
            // Route persistence handled by onSaveInstanceState + initialRoute.
            // Release builds no longer have a destructive DB fallback. Probe on
            // IO so an incompatible file shows a blocking message instead of
            // crashing in composition (and without blocking onCreate).
            var databaseFailure by remember { mutableStateOf<Throwable?>(null) }
            var databaseChecked by remember { mutableStateOf(false) }
            var databaseAttempt by remember { mutableStateOf(0) }
            LaunchedEffect(databaseAttempt) {
                databaseChecked = false
                databaseFailure = withContext(Dispatchers.IO) {
                    runCatching {
                        (application as EiApp).probeLibraryDatabase()
                    }.exceptionOrNull()
                }
                databaseChecked = true
            }
            if (!databaseChecked) {
                DatabaseLoadingScreen()
                return@setContent
            }
            if (databaseFailure != null) {
                DatabaseUnavailableScreen(
                    error = databaseFailure!!,
                    onRetry = { databaseAttempt++ },
                )
                return@setContent
            }
            // Restore applies the saved language in memory only; a restart is
            // required for the wrapped resources to pick it up. Compare with
            // the locale actually applied so this never loops.
            val appLanguage = AppSettings.appLanguage
            LaunchedEffect(appLanguage) {
                val current = this@MainActivity.resources.configuration.locales[0]
                if (AppLanguage.needsRecreate(current, appLanguage)) recreate()
            }
            var themeMode by rememberSaveable {
                mutableStateOf(savedMode?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Atelier)
            }
            var customBg by rememberSaveable { mutableStateOf(savedBg) }
            // Saved backgrounds (local copies, see ThemeStorage.kt). The
            // active one is always a member; the order is the order of adding.
            var bgLibrary by remember { mutableStateOf(savedLibrary) }
            fun persist() = saveThemePrefs(applicationContext, themeMode.name, customBg)
            // Library membership is resolved off the frame thread (file stats).
            val uiScope = rememberCoroutineScope()
            // A live restore writes theme prefs outside this composition.
            val themeRevision by themePrefsChanges.collectAsState()
            LaunchedEffect(themeRevision) {
                if (themeRevision == 0L) return@LaunchedEffect
                val (mode, bg) = loadThemePrefs(applicationContext)
                themeMode = mode
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.Atelier
                customBg = bg
                bgLibrary = withContext(Dispatchers.IO) { loadBgLibrary(applicationContext, bg) }
            }
            val bgSource = if (themeMode == ThemeMode.Custom) customBg else null
            val bgBitmap = rememberBackgroundBitmap(bgSource)
            EiTheme(
                locale = uiLocale(),
                mode = themeMode,
                background = bgSource?.let { ThemeBackground.Image(it) } ?: ThemeBackground.None,
                backgroundBitmap = bgBitmap,
            ) {
                // Иконки системных баров следуют ЗА темой приложения (она
                // живёт здесь, минуя day/night флаги окна): светлый фон темы
                // → тёмные иконки баров, тёмный → светлые. Считаем от живой
                // схемы (внутри MaterialTheme), так верно для всех 24 тем
                // (вкл. Custom от фото), без поддержания ручных списков.
                val bgLum = MaterialTheme.colorScheme.background.luminance()
                val lightTheme = bgLum > 0.5f
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = lightTheme
                    controller.isAppearanceLightNavigationBars = lightTheme
                }
                // Covers resolve their own cookies/headers in the Coil
                // NetworkClient; only UI scale is provided here.
                val baseDensity = LocalDensity.current
                val textScale = AppSettings.textScale
                val uiScale = AppSettings.uiScale
                val scaledDensity = remember(baseDensity, textScale, uiScale) {
                    Density(
                        density = baseDensity.density * uiScale / 100f,
                        fontScale = baseDensity.fontScale * textScale / 100f,
                    )
                }
                // The in-app browser presents the same UA the plugin client
                // sends, or its cf_clearance is bound to a different fingerprint.
                val userAgentFor = remember {
                    val graph = (application as EiApp).pluginGraph
                    graph::userAgentFor
                }
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalWebUserAgent provides userAgentFor,
                ) {
                    val currentRouteGeneration = routeGeneration
                    EiShell(
                        navController = navController,
                        initialRoute = initialRoute,
                        themeMode = themeMode,
                        onThemeMode = {
                            themeMode = it
                            persist()
                        },
                        openWebViewUrl = pendingOpenUrl.value,
                        openWebViewTitle = pendingOpenTitle.value,
                        routeRequestId = currentRouteGeneration,
                        onOpenWebViewHandled = {
                            acknowledgeActiveRoute(currentRouteGeneration)
                        },
                        openUpdates = pendingOpenUpdates.value,
                        onOpenUpdatesHandled = {
                            acknowledgeActiveRoute(currentRouteGeneration)
                        },
                        openBookKey = pendingOpenBook.value,
                        onOpenBookKeyHandled = {
                            acknowledgeActiveRoute(currentRouteGeneration)
                        },
                        openAppUpdate = pendingOpenAppUpdate.value,
                        onOpenAppUpdateHandled = {
                            acknowledgeActiveRoute(currentRouteGeneration)
                        },
                        customBg = customBg,
                        bgLibrary = bgLibrary,
                        onCustomBg = { source ->
                            customBg = source
                            persist()
                            // Presets are applied in place and never join the
                            // library. The membership check stats the disk, so
                            // it runs off the frame thread.
                            if (source != null) {
                                uiScope.launch {
                                    val isPreset = withContext(Dispatchers.IO) {
                                        isPresetBackgroundPath(applicationContext, source)
                                    }
                                    if (!isPreset && source !in bgLibrary) {
                                        val updated = bgLibrary + source
                                        bgLibrary = updated
                                        withContext(Dispatchers.IO) {
                                            saveBgLibrary(applicationContext, updated)
                                        }
                                    }
                                }
                            }
                        },
                        onRemoveBg = { source ->
                            val remaining = bgLibrary - source
                            bgLibrary = remaining
                            // Both filtering the list and deleting the file
                            // touch the disk: keep them off the frame thread.
                            uiScope.launch {
                                withContext(Dispatchers.IO) {
                                    saveBgLibrary(applicationContext, remaining)
                                    deleteBackgroundFile(applicationContext, source)
                                }
                            }
                            if (customBg == source) {
                                customBg = null
                                // Only the active Custom theme loses its picture;
                                // any other theme the user is on stays.
                                if (themeMode == ThemeMode.Custom) themeMode = ThemeMode.Atelier
                                persist()
                            }
                        },
                    )
                }
            }
        }
    }

@Composable
private fun DatabaseLoadingScreen() {
    EiTheme(mode = ThemeMode.Atelier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            EiSpinner()
        }
    }
}

@Composable
private fun DatabaseUnavailableScreen(
    error: Throwable,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val logPath = remember {
        EiFileLogger.logFile()?.absolutePath
            ?: EiFileLogger.currentDirectory()?.absolutePath
    }
    EiTheme(mode = ThemeMode.Atelier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(EiSpace.L),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.db_error_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(EiSpace.S))
            Text(
                text = stringResource(R.string.db_error_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(EiSpace.S))
            Text(
                text = error.message ?: error::class.java.simpleName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (logPath != null) {
                Spacer(Modifier.height(EiSpace.S))
                Text(
                    text = logPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(EiSpace.S))
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.S)) {
                EiButton(
                    onClick = {
                        val text = runCatching {
                            EiFileLogger.logFile()?.readText()?.takeLast(64 * 1024)
                        }.getOrNull().orEmpty()
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text.ifBlank { logPath.orEmpty() })
                        }
                        context.startActivity(Intent.createChooser(share, null))
                    },
                    enabled = logPath != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.db_error_share_log))
                }
                EiButton(
                    onClick = onRetry,
                    style = EiButtonStyle.Secondary,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.db_error_retry))
                }
            }
        }
    }
}

    companion object {
        const val EXTRA_OPEN_URL = "dev.eireader.app.OPEN_URL"
        const val EXTRA_OPEN_TITLE = "dev.eireader.app.OPEN_TITLE"
        const val EXTRA_OPEN_UPDATES = "dev.eireader.app.OPEN_UPDATES"
        const val EXTRA_OPEN_BOOK = "dev.eireader.app.OPEN_BOOK"
        const val EXTRA_OPEN_APP_UPDATE = "dev.eireader.app.OPEN_APP_UPDATE"
    }
}

internal fun isCurrentRouteGeneration(expectedGeneration: Long, activeGeneration: Long): Boolean =
    expectedGeneration == activeGeneration
