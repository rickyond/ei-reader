package dev.eireader.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import android.net.Uri
import android.content.Intent
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.eireader.app.R
import dev.eireader.core.host.CfChallenge
import dev.eireader.core.log.EiLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.LocalEiOnImage
import dev.eireader.uikit.EiMedia
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiTabItem
import dev.eireader.uikit.EiTabLibrary
import dev.eireader.uikit.ThemeMode
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.eiCardSurface
import dev.eireader.uikit.eiTopVeilBrush
import dev.eireader.uikit.title
import dev.eireader.app.features.book.data.PluginBookIndex
import dev.eireader.app.di.PluginGraph
import dev.eireader.app.features.network.cf.CfTarget
import dev.eireader.app.features.network.cf.cfTarget
import dev.eireader.app.features.book.ui.BookPageSnapshotStore
import dev.eireader.app.features.book.ui.bookHeaderTitle
import dev.eireader.app.features.book.ui.BookScreen
import dev.eireader.app.features.dashboard.data.RoomDashboardDataProvider
import dev.eireader.app.features.dashboard.ui.DashboardScreen
import dev.eireader.app.features.dashboard.ui.HistoryScreen
import dev.eireader.app.features.dashboard.ui.StatsScreen
import dev.eireader.app.features.dashboard.ui.UpdatesScreen
import dev.eireader.app.features.downloads.ui.DownloadsScreen
import dev.eireader.app.features.finder.data.FinderSearchCache
import dev.eireader.app.features.finder.domain.LocalSources
import dev.eireader.app.features.finder.ui.FinderScreen
import dev.eireader.app.features.finder.ui.GlobalSearchScreen
import dev.eireader.app.features.finder.ui.ManageExtensionsScreen
import dev.eireader.app.features.finder.ui.SourceCatalogScreen
import dev.eireader.app.features.library.data.PickedImportFile
import dev.eireader.app.features.library.data.RoomLibraryDataProvider
import dev.eireader.app.features.library.ui.LibraryScreen
import dev.eireader.app.features.migration.ui.MigrationRoutes
import dev.eireader.app.features.migration.ui.MigrationScreen
import dev.eireader.app.features.network.cf.CfSolveActivity
import dev.eireader.app.features.reader.ui.AppMangaTranslationPanel
import dev.eireader.app.features.reader.ui.AppReaderTranslationPanel
import dev.eireader.feature.reader.ReaderOpenResolver
import dev.eireader.feature.reader.api.ReaderScreen
import dev.eireader.app.features.settings.backup.BackupOperationKind
import dev.eireader.app.features.settings.backup.BackupOperationMonitor
import dev.eireader.app.features.settings.ui.AboutLicenseScreen
import dev.eireader.app.features.settings.ui.AboutSettingsScreen
import dev.eireader.app.features.settings.ui.AppearanceSettingsScreen
import dev.eireader.app.features.settings.ui.BackupSettingsScreen
import dev.eireader.app.features.settings.ui.DataSettingsScreen
import dev.eireader.app.features.settings.ui.LibrarySettingsScreen
import dev.eireader.app.features.settings.ui.NetworkSettingsScreen
import dev.eireader.app.features.settings.ui.NovelPromptsScreen
import dev.eireader.app.features.settings.ui.NovelTranslationScreen
import dev.eireader.app.features.settings.ui.PluginTranslationScreen
import dev.eireader.app.features.settings.ui.ProviderKeysScreen
import dev.eireader.app.features.settings.ui.ReaderSettingsScreen
import dev.eireader.app.features.settings.ui.RegexRulesScreen
import dev.eireader.app.features.settings.ui.SettingsRoutes
import dev.eireader.app.features.settings.ui.SettingsScreen
import dev.eireader.app.features.settings.ui.TranslationSearchScreen
import dev.eireader.app.features.settings.ui.TranslationProviderOption
import dev.eireader.app.features.settings.ui.TranslationProviderScreen
import dev.eireader.app.features.settings.ui.uiLocale
import dev.eireader.app.features.settings.ui.TranslationSettingsScreen
import dev.eireader.app.features.settings.ui.TerminologySettingsScreen
import dev.eireader.app.features.settings.ui.UpdatesSettingsScreen
import dev.eireader.app.features.settings.ui.settingsHeaderRes
import dev.eireader.app.features.translation.ui.GlossaryEditorRoute
import dev.eireader.app.features.translation.ui.GlossaryEditorScreen
import dev.eireader.app.features.translation.ui.translatedBookTitle
import dev.eireader.app.features.video.VideoPlayerActivity
import dev.eireader.app.features.video.data.VideoSourceRepository
import dev.eireader.app.features.video.domain.VideoRoutes
import dev.eireader.app.features.video.domain.chapterRoute
import dev.eireader.app.features.webview.data.WebViewLocalStorageSync
import dev.eireader.app.features.webview.ui.WebViewRoute
import dev.eireader.app.features.webview.ui.WebViewScreen

private data class NavTab(val destination: EiDestination, val icon: ImageVector)

private fun navigateFrom(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

private val Tabs = listOf(
    NavTab(EiDestination.Dashboard, Icons.Filled.Home),
    NavTab(EiDestination.Library, EiTabLibrary),
    NavTab(EiDestination.Finder, Icons.Filled.Explore),
    NavTab(EiDestination.Settings, Icons.Filled.Settings),
)

// Raw IME height captured above the NavHost's imePadding, so screens that own
// a nested scroll area can reserve room for results instead of only the field.
internal val LocalImeBottom = compositionLocalOf { 0.dp }

// Docked tab bar has no floating decoration above it any more; screens that
// float their own action bar above the bar subtract this (zero) offset.
internal val TabBarDecoration = 0.dp

// The one source-catalogue route; its screen hoists actions into the header.
private const val CatalogRoute = "finder/source/{sourceId}?q={q}"

// App shell: pinned header on top, four-tab bottom navigation, standard
// system-plus-header back behavior. Extra themes live behind the header
// palette button; extra screens behind the overflow button.
@Composable
fun EiShell(
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    customBg: String?,
    bgLibrary: List<String>,
    onCustomBg: (String?) -> Unit,
    onRemoveBg: (String) -> Unit,
    // Hoisted to MainActivity so the NavController (and its back stack) is
    // created before the DB gate and survives process death / restore.
    navController: NavHostController,
    // Route to start on when the back stack was not restored (process death).
    initialRoute: String? = null,
    // Notification "Open source": route straight to the in-app WebView so the
    // CF/login clearance lands in the same cookie store the solver uses.
    openWebViewUrl: String? = null,
    openWebViewTitle: String = "",
    // Changes on every queued route so identical consecutive routes still run.
    routeRequestId: Long = 0L,
    onOpenWebViewHandled: () -> Unit = {},
    // Library-update notification: open the Updates list.
    openUpdates: Boolean = false,
    onOpenUpdatesHandled: () -> Unit = {},
    // Library-update notification with a top book: open that book directly.
    openBookKey: String? = null,
    onOpenBookKeyHandled: () -> Unit = {},
    // App-update notification: open Settings -> Updates, not the dashboard list.
    openAppUpdate: Boolean = false,
    onOpenAppUpdateHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    // Only what the first frame and the header need is resolved here. Every
    // other graph (Finder plugins, media3 video stack, exporters, migration)
    // is looked up lazily inside its own destination so a cold start does not
    // pay their construction and disk reads on the dashboard frame.
    val app = remember(context) { context.applicationContext as dev.eireader.app.EiApp }
    val readerGraph = remember(context) { app.readerGraph }
    val localBooksName = stringResource(R.string.finder_local_books_title)
    val localMangaName = stringResource(R.string.finder_local_manga_title)
    // Names are cached, so the first frame already has them; collecting keeps
    // cards right after an install, uninstall or rename too.
    val pluginNames by app.pluginGraph.pluginNames.collectAsState()
    val dashboardProvider = remember(context, localBooksName, localMangaName, pluginNames) {
        RoomDashboardDataProvider(
            library = app.libraryRepository,
            coverStore = app.coverStore,
            sourceName = { id ->
                sourceDisplayName(
                    id = id,
                    pluginName = { pluginId -> pluginNames[pluginId] },
                    localBooks = localBooksName,
                    localManga = localMangaName,
                    opdsCatalogName = { catalogId ->
                        app.opdsController.catalogs.value
                            .firstOrNull { it.id == catalogId }
                            ?.name
                    },
                )
            },
            locale = { uiLocale() },
        )
    }
    val shellScope = rememberCoroutineScope()
    // Route transitions only: one line per committed back-stack entry.
    val navEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(navEntry) {
        navEntry?.destination?.route?.let { route ->
            EiLog.event("nav", "route", "route" to route)
        }
    }
    LaunchedEffect(routeRequestId, openWebViewUrl) {
        val url = openWebViewUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        EiLog.event(
            "nav",
            "open-webview",
            "host" to Uri.parse(url).host.orEmpty(),
            "source" to PluginBookIndex.sourceForBook(url).orEmpty(),
        )
        navController.navigate(
            WebViewRoute.build(
                url = url,
                title = openWebViewTitle.ifBlank { Uri.parse(url).host.orEmpty() },
                sourceId = PluginBookIndex.sourceForBook(url).orEmpty(),
            ),
        )
        // Consume the request so the same notification action can open it again.
        onOpenWebViewHandled()
    }
    LaunchedEffect(routeRequestId, openUpdates) {
        if (!openUpdates) return@LaunchedEffect
        if (navController.currentDestination?.route == "updates") {
            // A repeated notification tap must not stack a second Updates
            // screen. The screen consumes the flag itself and runs the check.
            EiLog.event("nav", "open-updates-skip")
            return@LaunchedEffect
        }
        EiLog.event("nav", "open-updates")
        navController.navigate("updates")
        // Consumed by UpdatesScreen once it has started the notification check.
    }
    LaunchedEffect(routeRequestId, openBookKey) {
        val key = openBookKey?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        EiLog.event("nav", "open-update-book")
        navController.navigate("book/${Uri.encode(key)}")
        onOpenBookKeyHandled()
    }
    LaunchedEffect(routeRequestId, openAppUpdate) {
        if (!openAppUpdate) return@LaunchedEffect
        if (navController.currentDestination?.route == SettingsRoutes.Updates) {
            EiLog.event("nav", "open-app-update-skip")
            onOpenAppUpdateHandled()
            return@LaunchedEffect
        }
        EiLog.event("nav", "open-app-update")
        navController.navigate(SettingsRoutes.Updates)
        onOpenAppUpdateHandled()
    }
    // Bumped after a live restore so the already-composed library/dashboard
    // screens reload their provider reads without a restart. The operation
    // service owns restore, so the shell observes its result instead of
    // relying on the settings screen still being on screen.
    var dataRevision by remember { mutableIntStateOf(0) }
    // Restore-only revision: an open book page reloads its row after a restore
    // without reloading on every membership tap or book-open notification.
    var restoreRevision by remember { mutableIntStateOf(0) }
    // Loaded catalogue pages carry inLibrary flags. They are only stale after a
    // committed membership write, so dropping them is the whole fix for a
    // screen that already reloads its own rows. Search snapshots are kept: the
    // search screen re-reads their badges instead of losing the results.
    val invalidateCatalogSessions: () -> Unit = {
        app.catalogSessions.invalidateAll()
    }
    // One invalidation path for every committed membership write: drop the
    // cached catalogue pages and let library/dashboard/Finder reload on the new
    // revision. Never called for a failed write.
    val onLibraryChanged: () -> Unit = {
        invalidateCatalogSessions()
        dataRevision++
        EiLog.event("nav", "data-revision", "rev" to dataRevision, "reason" to "library")
    }
    LaunchedEffect(Unit) {
        var handledRestoreAt = 0L
        BackupOperationMonitor.state.collect { state ->
            if (state.kind == BackupOperationKind.Restore &&
                state.success == true &&
                state.finishedAt > handledRestoreAt
            ) {
                handledRestoreAt = state.finishedAt
                // A restored library invalidates cached inLibrary flags.
                FinderSearchCache.clear()
                dataRevision++
                restoreRevision++
                (context.applicationContext as dev.eireader.app.EiApp)
                    .refreshCoversAfterRestore()
                EiLog.event("nav", "data-revision", "rev" to dataRevision, "reason" to "restore")
            }
        }
    }
    // Registered by the web screen so the shared header back button can walk
    // the WebView history before leaving the route.
    var webViewBackAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Catalogue screens with an internal stack (OPDS feeds) register here so the
    // header back pops the feed before it leaves the route.
    var catalogBackAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // The migration wizard registers its step-back here so the header arrow
    // and the system Back do the same thing.
    var migrationBackAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // A plugin catalogue registers its reload here; the header renders it.
    var catalogRefreshAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Live page URL for the header subtitle; the route argument is only the
    // starting point, in-page links and history move it.
    var webViewCurrentUrl by remember { mutableStateOf("") }
    // Dashboard header import shortcut: consumed by FinderScreen once it opens
    // the import sheet, same hand-off as the Updates notification flag.
    var openImport by remember { mutableStateOf(false) }
    // Standard docked chrome: flat header on classic themes, translucent
    // chrome over a custom photo where the screen behind stays transparent.
    val hasBg = themeMode == ThemeMode.Custom && customBg != null

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = if (hasBg) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        },
        topBar = {
            val entry by navController.currentBackStackEntryAsState()
            val route = entry?.destination?.route
            // The reader ships its own chrome so fullscreen can free the top.
            // The video route is only a hand-off to VideoPlayerActivity; the
            // shell drops its chrome while that hand-off is on screen too.
            // The per-book glossary editor has its own flat header as well.
            val onReader = route?.startsWith("reader/") == true ||
                route == GlossaryEditorRoute.Pattern ||
                VideoRoutes.isVideoRoute(route)
            // The book page's header is compact from the route itself so a
            // cold open never flashes the full header while its title resolves.
            val onBook = route == "book/{bookUrl}"
            val tab = Tabs.firstOrNull { it.destination.route == route }
            // The browser route carries its own source name and URL; the header
            // shows the name with the host underneath.
            val onWebView = route == WebViewRoute.Pattern
            val webViewTitle = if (onWebView) {
                entry?.arguments?.getString("title")?.let(Uri::decode).orEmpty()
            } else {
                ""
            }
            val webViewUrl = if (onWebView) {
                entry?.arguments?.getString("url")?.let(Uri::decode).orEmpty()
            } else {
                ""
            }
            val webViewDisplayUrl = webViewCurrentUrl.ifBlank { webViewUrl }
            val webViewHost = Uri.parse(webViewDisplayUrl).host.orEmpty()
            val webViewHeaderTitle = if (onWebView) {
                webViewTitle.ifBlank { webViewHost.ifBlank { webViewUrl } }
            } else {
                null
            }
            // The book route carries the encoded bookUrl; the header resolves
            // its display title through the shared catalog so every entry
            // point opens one book state.
            val bookUrl = entry?.arguments?.getString("bookUrl")?.let(Uri::decode)
            // FULL-scope translation owns the title below; the header must not
            // keep the original once that translation is on the page.
            val metadataTranslations by readerGraph.metadataTranslations.state.collectAsState()
            // Real plugin books cache their title when opened; a miss falls
            // back to a readable URL label, never a synthesized "Untitled".
            val bookTitle = bookUrl
                ?.takeIf { it.isNotBlank() }
                ?.let { key ->
                    translatedBookTitle(metadataTranslations, key)
                        ?: bookHeaderTitle(
                            snapshotTitle = BookPageSnapshotStore.titleFor(key),
                            indexTitle = PluginBookIndex.displayTitle(key),
                        )
                }
            // Source catalogue: header shows the source name.
            val sourceId = entry?.arguments?.getString("sourceId")?.let(Uri::decode)
            val sourceName = sourceId?.let { id ->
                // OPDS catalogs are app rows, not plugins: resolve the saved name.
                dev.eireader.app.features.finder.domain.OpdsSources.catalogIdOf(id)
                    ?.let { catalogId ->
                        val opdsCatalogs by app.opdsController.catalogs.collectAsState()
                        opdsCatalogs.firstOrNull { it.id == catalogId }?.name
                    }
                    ?: sourceDisplayName(
                        id = id,
                        pluginName = { pluginId -> pluginNames[pluginId] },
                        localBooks = stringResource(R.string.finder_local_books_title),
                        localManga = stringResource(R.string.finder_local_manga_title),
                    )
            }
            val onGlobalSearch = route?.startsWith("finder/search") == true
            val onCatalog = route == CatalogRoute
            val onManageExt = route == "finder/extensions"
            val settingsHeader = settingsHeaderRes(route)
            // Provider detail pages borrow their header from the route arg so
            // the page never repeats the service name in a second card.
            val providerHeader = if (route == SettingsRoutes.ProviderDetail) {
                entry?.arguments?.getString("provider")?.let(TranslationProviderOption::from)
            } else {
                null
            }
            val onUpdates = route == "updates"
            val onHistory = route == "history"
            val onStats = route == "stats"
            val onMigration = route == MigrationRoutes.Screen
            // A plugin catalogue registers its reload in the screen; the header
            // shows it only while that catalogue is the current route, so a
            // lambda left over from a screen in transition cannot fire.
            val catalogRefresh: (@Composable () -> Unit)? =
                catalogRefreshAction?.takeIf { onCatalog }?.let { reload ->
                    {
                        EiIconButton(
                            icon = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.finder_local_refresh_cd),
                            onClick = reload,
                        )
                    }
                }
            // Dashboard quick actions: global search and local import.
            val dashboardActions: (@Composable () -> Unit)? =
                if (route == EiDestination.Dashboard.route) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EiIconButton(
                                icon = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.finder_gs_title),
                                onClick = { navController.navigate("finder/search") },
                            )
                            EiIconButton(
                                icon = Icons.Filled.UploadFile,
                                contentDescription = stringResource(R.string.lib_cd_import),
                                onClick = {
                                    openImport = true
                                    // Fresh Finder root: a restored nested
                                    // Finder route would never compose the
                                    // screen that consumes openImport.
                                    navController.navigate(EiDestination.Finder.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = false
                                        }
                                        launchSingleTop = true
                                        restoreState = false
                                    }
                                },
                            )
                        }
                    }
                } else {
                    null
                }
            // Chrome layer: an eased veil under the floating plate so page
            // content sliding past the top fades out instead of reading raw
            // in the status-bar strip (photo and classic themes alike).
            if (!onReader) Box {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(eiTopVeilBrush(opaque = onMigration || bookTitle != null)),
                )
                AppHeader(
                    title = webViewHeaderTitle ?: bookTitle ?: sourceName ?: settingsHeader?.let { stringResource(it.first) } ?: providerHeader?.let { stringResource(it.label) } ?: if (onGlobalSearch) {
                        stringResource(R.string.finder_gs_title)
                    } else if (onManageExt) {
                        stringResource(R.string.finder_manage_extensions)
                    } else if (onUpdates) {
                        stringResource(R.string.header_updates)
                    } else if (onHistory) {
                        stringResource(R.string.header_history)
                    } else if (onStats) {
                        stringResource(R.string.header_stats)
                    } else if (onMigration) {
                        stringResource(R.string.migration_title)
                    } else {
                        tab?.destination?.let { stringResource(it.titleRes) }
                            ?: stringResource(EiDestination.Dashboard.titleRes)
                    },
                    // The book page repeats its title and source in the hero
                    // card, so the shell bar stays a compact back-only title
                    // without a second subtitle.
                    compact = onBook,
                    description = if (onWebView) {
                        webViewHost.ifBlank { webViewDisplayUrl }
                    } else if (onBook) {
                        ""
                    } else if (settingsHeader != null) {
                        stringResource(settingsHeader.second)
                    } else if (providerHeader != null) {
                        stringResource(providerHeader.description)
                    } else if (sourceName != null) {
                        stringResource(R.string.finder_catalog_desc)
                    } else if (onGlobalSearch) {
                        stringResource(R.string.finder_gs_desc)
                    } else if (onManageExt) {
                        stringResource(R.string.finder_manage_desc)
                    } else if (onUpdates) {
                        stringResource(R.string.header_updates_desc)
                    } else if (onHistory) {
                        stringResource(R.string.header_history_desc)
                    } else if (onStats) {
                        stringResource(R.string.header_stats_desc)
                    } else if (onMigration) {
                        stringResource(R.string.migration_desc)
                    } else {
                        tab?.destination?.let { stringResource(it.descriptionRes) }
                            ?: stringResource(EiDestination.Dashboard.descriptionRes)
                    },
                    isMainScreen = tab != null,
                    onBack = {
                        val internal = catalogBackAction ?: when {
                            onWebView -> webViewBackAction
                            onMigration -> migrationBackAction
                            else -> null
                        }
                        if (internal != null) internal() else navController.popBackStack()
                    },
                    opaque = onMigration,
                    action = catalogRefresh ?: dashboardActions,
                )
            }
        },
        bottomBar = {
            val entry by navController.currentBackStackEntryAsState()
            val currentRoute = entry?.destination?.route
            // The floating panel belongs to the four main tabs ONLY. Every
            // drill-in (book, updates, history, and any future one) is a
            // back-only flow and stays edge-to-edge: anything that is not a
            // main-tab route hides the panel by default, so new screens
            // inherit the rule automatically.
            val onMainTab = currentRoute == null ||
                Tabs.any { it.destination.route == currentRoute }
            AnimatedVisibility(
                visible = onMainTab,
                enter = fadeIn(animationSpec = tween(200)) +
                    expandVertically(animationSpec = tween(200)),
                exit = fadeOut(animationSpec = tween(150)) +
                    shrinkVertically(animationSpec = tween(150)),
            ) {
                Column(
                    modifier = if (hasBg) {
                        Modifier.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    EiMedia.Veil.copy(alpha = 0.50f),
                                    EiMedia.Veil.copy(alpha = 0.78f),
                                ),
                            ),
                        )
                    } else {
                        Modifier
                    },
                ) {
                    EiTabBar(
                        currentRoute = currentRoute,
                        navigate = { route -> navigateFrom(navController, route) },
                    )
                }
            }
        },
    ) { padding ->
        // The NavHost consumes the IME inset below; capture it here so a
        // focused chapter search can reserve scroll room and keep its results
        // above the keyboard instead of only keeping the field barely visible.
        val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        CompositionLocalProvider(LocalImeBottom provides imeBottom) {
        NavHost(
            navController = navController,
            startDestination = initialRoute ?: EiDestination.Dashboard.route,
            // Every destination (not only bottom sheets) lifts above the IME, so
            // full-screen text forms never have their fields/actions covered.
            modifier = Modifier.imePadding(),
            // Clean, non-distracting crossfade transitions without scale glitches
            // when returning from sub-screens.
            enterTransition = { fadeIn(animationSpec = tween(200)) },
            exitTransition = { fadeOut(animationSpec = tween(150)) },
            popEnterTransition = { fadeIn(animationSpec = tween(200)) },
            popExitTransition = { fadeOut(animationSpec = tween(150)) },
            // Navigation 2.10 defaults the predictive pop to scaleOut(0.7f), so a
            // back press shrinks the outgoing screen into a card. Keep the pop
            // crossfade for the predictive path too.
            predictivePopEnterTransition = { fadeIn(animationSpec = tween(200)) },
            predictivePopExitTransition = { fadeOut(animationSpec = tween(150)) },
        ) {
            composable(EiDestination.Dashboard.route) {
                DashboardScreen(
                    contentPadding = padding,
                    provider = dashboardProvider,
                    metadataTranslations = readerGraph.metadataTranslations,
                    refreshKey = dataRevision,
                    onBookOpen = { bookKey ->
                        navController.navigate("book/${Uri.encode(bookKey)}")
                    },
                    onUpdatesOpen = {
                        navController.navigate("updates")
                    },
                    onHistoryOpen = {
                        navController.navigate("history")
                    },
                    onStatsOpen = { navController.navigate("stats") },
                    onBrowseSources = {
                        navigateFrom(navController, EiDestination.Finder.route)
                    },
                    onListenBook = { bookKey, chapter ->
                        navController.navigate(
                            "reader/${Uri.encode(bookKey)}/$chapter?restore=true&tts=true",
                        )
                    },
                )
            }
            composable("stats") {
                StatsScreen(
                    contentPadding = padding,
                    provider = dashboardProvider,
                    refreshKey = dataRevision,
                )
            }
            composable(EiDestination.Library.route) {
                val libraryProvider = rememberLibraryProvider(
                    app = app,
                    localBooksName = localBooksName,
                    localMangaName = localMangaName,
                    pluginNames = pluginNames,
                )
                LibraryScreen(
                    contentPadding = padding,
                    readerGraph = readerGraph,
                    provider = libraryProvider,
                    refreshKey = dataRevision,
                    onBookOpen = { bookKey ->
                        navController.navigate("book/${Uri.encode(bookKey)}")
                    },
                    onBookContinue = { bookKey, chapter ->
                        navController.navigate(
                            "reader/${Uri.encode(bookKey)}/$chapter?restore=true",
                        )
                    },
                    // The screen reloads its own rows and meta after a delete;
                    // a revision bump would repeat that reload (a second
                    // skeleton and scroll reset), so only cached catalogue
                    // pages go.
                    onLibraryChanged = invalidateCatalogSessions,
                )
            }
            composable(EiDestination.Finder.route) {
                FinderScreen(
                    contentPadding = padding,
                    provider = app.finderProvider,
                    opdsController = app.opdsController,
                    refreshKey = dataRevision,
                    onSourceOpen = { id ->
                        navController.navigate("finder/source/${Uri.encode(id)}")
                    },
                    onLocalOpen = { kind ->
                        navController.navigate(
                            "finder/source/${Uri.encode(LocalSources.idOfKind(kind))}",
                        )
                    },
                    onSearchOpen = { navController.navigate("finder/search") },
                    onManageExtensions = { navController.navigate("finder/extensions") },
                    onOpenWebView = { url ->
                        navController.navigate(WebViewRoute.build(url, ""))
                    },
                    onLibraryOpen = { navigateFrom(navController, EiDestination.Library.route) },
                    onLibraryChanged = onLibraryChanged,
                    openImport = openImport,
                    onOpenImportHandled = { openImport = false },
                )
            }
            composable("finder/extensions") {
                ManageExtensionsScreen(
                    contentPadding = padding,
                    provider = app.finderProvider,
                    onSourceReset = { sourceId ->
                        app.catalogSessions.invalidateSource(sourceId)
                        // The global search keeps per-source cards with resolved covers and absolute
                        // book URLs; both were built against the old handle.
                        FinderSearchCache.clear()
                    },
                    onOpenWebView = { url ->
                        navController.navigate(WebViewRoute.build(url, ""))
                    },
                )
            }
            composable(EiDestination.Settings.route) {
                val readerConfig by readerGraph.config.config.collectAsState()
                SettingsScreen(
                    contentPadding = padding,
                    onOpen = { route -> navController.navigate(route) },
                    readerStyle = readerConfig.style,
                    themeMode = themeMode,
                )
            }
            composable(SettingsRoutes.Appearance) {
                AppearanceSettingsScreen(
                    contentPadding = padding,
                    themeMode = themeMode,
                    onThemeMode = onThemeMode,
                    customBg = customBg,
                    bgLibrary = bgLibrary,
                    onCustomBg = onCustomBg,
                    onRemoveBg = onRemoveBg,
                )
            }
            composable(SettingsRoutes.Library) { LibrarySettingsScreen(contentPadding = padding) }
            composable(SettingsRoutes.Updates) {
                UpdatesSettingsScreen(
                    contentPadding = padding,
                    onOpenUpdates = { navController.navigate("updates") },
                )
            }
            composable(SettingsRoutes.Downloads) {
                DownloadsScreen(
                    contentPadding = padding,
                    onOpenBook = { bookUrl -> navController.navigate("book/${Uri.encode(bookUrl)}") },
                    onOpenSource = { bookId, sourceUrl ->
                        // Same CF/login bridge as the notification action:
                        // solve in the shared WebView, store the clearance and
                        // re-arm this download. No second solver path.
                        context.startActivity(
                            Intent(context, CfSolveActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(CfSolveActivity.EXTRA_BOOK_ID, bookId)
                                putExtra(CfSolveActivity.EXTRA_SOURCE_URL, sourceUrl)
                            },
                        )
                    },
                    onOpenStorage = { navController.navigate(SettingsRoutes.Data) },
                    onOpenLibrary = { navigateFrom(navController, EiDestination.Library.route) },
                )
            }
            composable(SettingsRoutes.Reader) {
                ReaderSettingsScreen(
                    contentPadding = padding,
                    readerGraph = readerGraph,
                )
            }
            composable(SettingsRoutes.Translation) {
                TranslationSettingsScreen(
                    contentPadding = padding,
                    onOpen = { route -> navController.navigate(route) },
                    library = app.libraryRepository,
                )
            }
            composable(SettingsRoutes.NovelPrompts) { NovelPromptsScreen(contentPadding = padding) }
            composable(SettingsRoutes.TranslationSearch) {
                TranslationSearchScreen(
                    contentPadding = padding,
                    library = app.libraryRepository,
                    onOpenChapter = { bookUrl, chapterIndex ->
                        navController.navigate(
                            "reader/${Uri.encode(bookUrl)}/$chapterIndex?restore=false",
                        )
                    },
                )
            }
            composable(
                route = SettingsRoutes.ProviderDetail,
                arguments = listOf(
                    navArgument("provider") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                TranslationProviderScreen(
                    contentPadding = padding,
                    providerKey = entry.arguments?.getString("provider"),
                )
            }
            composable(SettingsRoutes.ProviderKeys) {
                ProviderKeysScreen(contentPadding = padding)
            }
            composable(SettingsRoutes.NovelTranslation) {
                val libraryProvider = rememberLibraryProvider(
                    app = app,
                    localBooksName = localBooksName,
                    localMangaName = localMangaName,
                    pluginNames = pluginNames,
                )
                NovelTranslationScreen(contentPadding = padding, provider = libraryProvider)
            }
            composable(SettingsRoutes.PluginTranslation) {
                PluginTranslationScreen(contentPadding = padding, provider = app.finderProvider)
            }
            composable(
                route = SettingsRoutes.RegexPattern,
                arguments = listOf(
                    navArgument("novel") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("find") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                RegexRulesScreen(
                    novelUrl = entry.arguments?.getString("novel")
                        ?.takeIf { it.isNotBlank() }
                        ?.let(Uri::decode),
                    initialFind = entry.arguments?.getString("find")
                        ?.takeIf { it.isNotBlank() }
                        ?.let(Uri::decode),
                    contentPadding = padding,
                )
            }
            composable(SettingsRoutes.Terminology) {
                TerminologySettingsScreen(
                    contentPadding = padding,
                    onOpen = { route -> navController.navigate(route) },
                )
            }
            composable(SettingsRoutes.Network) {
                NetworkSettingsScreen(
                    contentPadding = padding,
                    onOpenDownloads = { navController.navigate(SettingsRoutes.Downloads) },
                    onOpenUpdates = { navController.navigate(SettingsRoutes.Updates) },
                )
            }
            composable(SettingsRoutes.Data) { DataSettingsScreen(contentPadding = padding) }
            composable(SettingsRoutes.Backup) {
                BackupSettingsScreen(contentPadding = padding)
            }
            composable(SettingsRoutes.About) {
                AboutSettingsScreen(
                    contentPadding = padding,
                    onOpenLicense = { navController.navigate(SettingsRoutes.AboutLicense) },
                )
            }
            composable(SettingsRoutes.AboutLicense) {
                AboutLicenseScreen(contentPadding = padding)
            }
            composable(
                route = GlossaryEditorRoute.Pattern,
                arguments = listOf(
                    navArgument("novel") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("source") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                GlossaryEditorScreen(
                    bookUrl = entry.arguments?.getString("novel").orEmpty().let(Uri::decode),
                    bookTitle = entry.arguments?.getString("title").orEmpty().let(Uri::decode),
                    sourceLanguage = entry.arguments?.getString("source").orEmpty()
                        .let(Uri::decode)
                        .takeIf { it.isNotBlank() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                route = "finder/search?q={q}",
                arguments = listOf(
                    navArgument("q") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                GlobalSearchScreen(
                    contentPadding = padding,
                    provider = app.finderProvider,
                    metadataTranslations = readerGraph.metadataTranslations,
                    initialQuery = entry.arguments?.getString("q")?.let(Uri::decode).orEmpty(),
                    onBookOpen = { bookUrl ->
                        navController.navigate("book/${Uri.encode(bookUrl)}")
                    },
                    onOpenCatalogue = { id, query ->
                        navController.navigate(
                            "finder/source/${Uri.encode(id)}?q=${Uri.encode(query)}",
                        )
                    },
                    onOpenWebView = { url ->
                        navController.navigate(WebViewRoute.build(url, ""))
                    },
                    onSolveCf = { url ->
                        val graph = (context.applicationContext as dev.eireader.app.EiApp)
                            .pluginGraph
                        val target = cfTarget(url, null)
                        target != null && solveCfChallenge(
                            graph = graph,
                            target = target,
                            status = 0,
                        )
                    },
                    onLibraryChanged = onLibraryChanged,
                )
            }
            composable(
                route = CatalogRoute,
                arguments = listOf(
                    navArgument("sourceId") { type = NavType.StringType },
                    navArgument("q") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val sourceId = entry.arguments?.getString("sourceId")?.let(Uri::decode).orEmpty()
                val installed by (context.applicationContext as dev.eireader.app.EiApp)
                    .pluginGraph.installed.collectAsState()
                val sourceName = installed.firstOrNull { it.id == sourceId }?.name
                SourceCatalogScreen(
                    sourceId = sourceId,
                    sourceName = sourceName,
                    initialQuery = entry.arguments?.getString("q")?.let(Uri::decode).orEmpty(),
                    contentPadding = padding,
                    provider = app.finderProvider,
                    sessions = app.catalogSessions,
                    readerGraph = readerGraph,
                    onBookOpen = { bookUrl ->
                        navController.navigate("book/${Uri.encode(bookUrl)}")
                    },
                    onSiteOpen = { siteUrl ->
                        navController.navigate(
                            WebViewRoute.build(
                                siteUrl,
                                sourceName ?: sourceId,
                                sourceId = sourceId,
                            ),
                        )
                    },
                    onLibraryChanged = onLibraryChanged,
                    onBackAction = { catalogBackAction = it },
                    onRefreshAction = { catalogRefreshAction = it },
                    onSolveCf = { challenge ->
                        val graph = (context.applicationContext as dev.eireader.app.EiApp)
                            .pluginGraph
                        val target = cfTarget(
                            url = challenge.url ?: graph.baseUrlOverride(sourceId),
                            host = challenge.host,
                        )
                        target != null && solveCfChallenge(
                            graph = graph,
                            target = target,
                            status = challenge.status ?: 0,
                            referer = challenge.referer,
                            isXhr = challenge.isXhr,
                        )
                    },
                )
            }
            composable(
                route = WebViewRoute.Pattern,
                arguments = listOf(
                    navArgument("url") { type = NavType.StringType },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("bookUrl") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("sourceId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val startUrl = entry.arguments?.getString("url")?.let(Uri::decode).orEmpty()
                val bookUrl = entry.arguments?.getString("bookUrl")?.let(Uri::decode).orEmpty()
                val sourceId = entry.arguments?.getString("sourceId")?.let(Uri::decode).orEmpty()
                // Read the current manager on navigation: a provider or key
                // change rebuilds it and the next browser session picks it up.
                val translationManager = (context.applicationContext as dev.eireader.app.EiApp)
                    .translationGraph
                    .manager
                // Plugins read a localStorage sign-in from the same store the
                // in-app browser fills (get_localStorage).
                val localStorageSync = remember(context) {
                    WebViewLocalStorageSync(app.pluginGraph.keyValueStore)
                }
                WebViewScreen(
                    url = startUrl,
                    contentPadding = padding,
                    translationManager = translationManager,
                    bookUrl = bookUrl,
                    sourceId = sourceId,
                    onClose = {
                        webViewCurrentUrl = ""
                        navController.popBackStack()
                    },
                    onBackAction = { webViewBackAction = it },
                    onUrlChange = { webViewCurrentUrl = it },
                    localStorageSync = localStorageSync,
                )
            }
            composable(
                route = "book/{bookUrl}",
                arguments = listOf(navArgument("bookUrl") { type = NavType.StringType }),
            ) { entry ->
                val bookUrl = entry.arguments?.getString("bookUrl")?.let(Uri::decode).orEmpty()
                val libraryProvider = rememberLibraryProvider(
                    app = app,
                    localBooksName = localBooksName,
                    localMangaName = localMangaName,
                    pluginNames = pluginNames,
                )
                val videoRepository = remember(context) {
                    VideoSourceRepository(
                        provider = app.pluginBookProvider,
                        library = app.libraryRepository,
                        pluginHeaders = app.pluginGraph::streamHeadersFor,
                        offlineStream = app.videoDownloadManager::completedStream,
                    )
                }
                BookScreen(
                    bookUrl = bookUrl,
                    contentPadding = padding,
                    refreshKey = restoreRevision,
                    readerGraph = readerGraph,
                    provider = app.pluginBookProvider,
                    exporter = app.bookEpubExporter,
                    cbzExporter = app.bookCbzExporter,
                    downloadEngine = app.downloadEngine,
                    videoDownloads = app.videoDownloadManager,
                    videoRepository = videoRepository,
                    libraryProvider = libraryProvider,
                    onOpenRegex = { novelUrl ->
                        navController.navigate("${SettingsRoutes.Regex}?novel=${Uri.encode(novelUrl)}")
                    },
                    onOpenGlossary = { novelUrl, title, source ->
                        navController.navigate(GlossaryEditorRoute.build(novelUrl, title, source))
                    },
                    onOpenWebView = { url, title ->
                        navController.navigate(
                            WebViewRoute.build(
                                url,
                                title,
                                bookUrl = bookUrl,
                                sourceId = PluginBookIndex.sourceForBook(bookUrl).orEmpty(),
                            ),
                        )
                    },
                    onSolveCf = { url ->
                        val graph = (context.applicationContext as dev.eireader.app.EiApp)
                            .pluginGraph
                        val target = cfTarget(url, null)
                        target != null && solveCfChallenge(
                            graph = graph,
                            target = target,
                            status = 0,
                        )
                    },
                    // Tapping a book title searches its ORIGINAL name and starts
                    // immediately, even when the title is displayed translated.
                    onOpenSearch = { query ->
                        navController.navigate("finder/search?q=${Uri.encode(query)}")
                    },
                    migration = app.migrationGraph,
                    onOpenBook = { targetUrl ->
                        navController.navigate("book/${Uri.encode(targetUrl)}")
                    },
                    // OPDS entries without cached metadata fall back to the
                    // catalogue they came from.
                    onOpenCatalog = { catalogUrl ->
                        val wanted = dev.eireader.app.features.opds.data.canonicalCatalogUrl(catalogUrl)
                        val catalog = app.opdsController.catalogs.value.firstOrNull {
                            dev.eireader.app.features.opds.data.canonicalCatalogUrl(it.url) == wanted
                        }
                        if (catalog != null) {
                            navController.navigate(
                                "finder/source/${Uri.encode(
                                    dev.eireader.app.features.finder.domain.OpdsSources.idOf(catalog.id),
                                )}",
                            )
                        }
                    },
                    onOpenReader = { url, index, restore ->
                        // Translation was switched on for this book but no usable pair resolved:
                        // say why instead of silently serving the source text.
                        val mode = dev.eireader.app.features.translation.data.activeTranslationMode(url)
                        if (mode != null && !mode.hasPair) {
                            Toast.makeText(
                                context,
                                R.string.st_tr_pair_missing_toast,
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        EiLog.event(
                            "nav",
                            "open-reader",
                            "book" to EiLog.idHash(url),
                            "chapter" to index,
                            "restore" to restore,
                        )
                        navController.navigate("reader/${Uri.encode(url)}/$index?restore=$restore")
                    },
                    onOpenVideo = { url, index ->
                        EiLog.event(
                            "nav",
                            "open-video",
                            "book" to EiLog.idHash(url),
                            "chapter" to index,
                        )
                        navController.navigate(chapterRoute(url, index, isVideo = true))
                    },
                    // One bump per committed membership change; library and
                    // dashboard reload from their providers on this key.
                    // Catalogue/search snapshots carry inLibrary flags, so
                    // drop them rather than replay a stale badge.
                    onLibraryChanged = onLibraryChanged,
                    // A successful book open clears its new-chapter badge and
                    // refreshes the library/dashboard/updates views.
                    onBookOpened = { openedUrl ->
                        shellScope.launch {
                            app.libraryUpdateService.markSeen(openedUrl)
                            dataRevision++
                            EiLog.event(
                                "nav",
                                "data-revision",
                                "rev" to dataRevision,
                                "reason" to "book-opened",
                            )
                        }
                    },
                )
            }
            composable(
                route = VideoRoutes.Pattern,
                arguments = listOf(
                    navArgument("bookUrl") { type = NavType.StringType },
                    navArgument("chapterIndex") { type = NavType.IntType },
                ),
            ) { entry ->
                val bookUrl = entry.arguments?.getString("bookUrl")?.let(Uri::decode).orEmpty()
                val index = entry.arguments?.getInt("chapterIndex") ?: 1
                val videoContext = LocalContext.current
                // The route exists for navigation/back-stack semantics; the
                // actual playback lives in the configChanges activity. Pop the
                // route immediately so back from the player lands on the book
                // or dashboard that launched it.
                LaunchedEffect(bookUrl, index) {
                    runCatching {
                        videoContext.startActivity(
                            VideoPlayerActivity.intent(videoContext, bookUrl, index),
                        )
                    }
                    navController.popBackStack()
                }
                Box(modifier = Modifier.fillMaxSize())
            }
            composable(
                route = "reader/{bookUrl}/{chapterIndex}?restore={restore}&tts={tts}",
                arguments = listOf(
                    navArgument("bookUrl") { type = NavType.StringType },
                    navArgument("chapterIndex") { type = NavType.IntType },
                    navArgument("restore") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("tts") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val bookUrl = entry.arguments?.getString("bookUrl")?.let(Uri::decode).orEmpty()
                // rememberSaveable survives process death: on re-entry the flag
                // is already true, so the reader restores its saved anchor
                // instead of the chapter the route was first opened on.
                var openedBefore by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(Unit) { openedBefore = true }
                ReaderScreen(
                    bookUrl = bookUrl,
                    startChapterIndex = entry.arguments?.getInt("chapterIndex") ?: 1,
                    restoreSaved = entry.arguments?.getBoolean("restore") ?: false,
                    startTtsOnOpen = entry.arguments?.getBoolean("tts") ?: false,
                    reopened = openedBefore,
                    onBack = { navController.popBackStack() },
                    onOpenRegex = { novelUrl ->
                        navController.navigate("${SettingsRoutes.Regex}?novel=${Uri.encode(novelUrl)}")
                    },
                    onOpenTermReplace = { novelUrl, term ->
                        navController.navigate(
                            "${SettingsRoutes.Regex}?novel=${Uri.encode(novelUrl)}" +
                                "&find=${Uri.encode(term)}",
                        )
                    },
                    onOpenWebView = { url, title ->
                        navController.navigate(
                            WebViewRoute.build(
                                url,
                                title,
                                bookUrl = bookUrl,
                                sourceId = PluginBookIndex.sourceForBook(bookUrl).orEmpty(),
                            ),
                        )
                    },
                    onSolveChallenge = { url, host ->
                        val graph = (context.applicationContext as dev.eireader.app.EiApp)
                            .pluginGraph
                        val target = cfTarget(url, host)
                        target != null && solveCfChallenge(
                            graph = graph,
                            target = target,
                            status = 0,
                        )
                    },
                    graph = readerGraph,
                    translationPanel = { url, isManga, dismiss ->
                        if (isManga) {
                            AppMangaTranslationPanel(url, dismiss)
                        } else {
                            AppReaderTranslationPanel(url, dismiss)
                        }
                    },
                )
            }
            composable("updates") {
                UpdatesScreen(
                    contentPadding = padding,
                    provider = dashboardProvider,
                    metadataTranslations = readerGraph.metadataTranslations,
                    refreshKey = dataRevision,
                    onRefresh = { onProgress -> app.libraryUpdateService.checkAll(onProgress) },
                    onOpenSettings = { navController.navigate(SettingsRoutes.Updates) },
                    onBookOpen = { bookKey ->
                        navController.navigate("book/${Uri.encode(bookKey)}")
                    },
                    onOpenWebView = { url ->
                        navController.navigate(WebViewRoute.build(url, ""))
                    },
                    onSolveCf = { url ->
                        val graph = (context.applicationContext as dev.eireader.app.EiApp)
                            .pluginGraph
                        val target = cfTarget(url, null)
                        target != null && solveCfChallenge(
                            graph = graph,
                            target = target,
                            status = 0,
                        )
                    },
                    openFromNotification = openUpdates,
                    openFromNotificationRequestId = routeRequestId,
                    onOpenFromNotificationHandled = onOpenUpdatesHandled,
                )
            }
            composable(MigrationRoutes.Screen) {
                MigrationScreen(
                    contentPadding = padding,
                    graph = app.migrationGraph,
                    onLibraryChanged = onLibraryChanged,
                    onOpenBook = { targetUrl ->
                        navController.navigate("book/${Uri.encode(targetUrl)}")
                    },
                    onOpenCatalogue = { id, query ->
                        navController.navigate(
                            "finder/source/${Uri.encode(id)}?q=${Uri.encode(query)}",
                        )
                    },
                    onOpenFinder = { navigateFrom(navController, EiDestination.Finder.route) },
                    onOpenLibrary = { navigateFrom(navController, EiDestination.Library.route) },
                    onBackAction = { migrationBackAction = it },
                )
            }
            composable("history") {
                HistoryScreen(
                    contentPadding = padding,
                    provider = dashboardProvider,
                    metadataTranslations = readerGraph.metadataTranslations,
                    onBookOpen = { bookKey ->
                        navController.navigate("book/${Uri.encode(bookKey)}")
                    },
                )
            }
        }
        }
    }
    }

}

// Built only when a destination that lists library rows composes; the
// importer/pdf renderer behind it are never warmed on the dashboard frame.
@Composable
private fun rememberLibraryProvider(
    app: dev.eireader.app.EiApp,
    localBooksName: String,
    localMangaName: String,
    pluginNames: Map<String, String>,
) = remember(app, localBooksName, localMangaName, pluginNames) {
    RoomLibraryDataProvider(
        library = app.libraryRepository,
        coverStore = app.coverStore,
        importer = app.localBookImporter,
        localFiles = app.localBookProvider,
        onBooksDeleted = { bookUrls -> app.removeVideoDownloads(bookUrls) },
        coverRefresh = { bookUrl -> app.pluginBookProvider.refreshCover(bookUrl) },
        folderFiles = { treeUri ->
            withContext(Dispatchers.IO) {
                app.localSourceFolders.importableBookFiles(Uri.parse(treeUri)).map { file ->
                    PickedImportFile(
                        uri = file.uri.toString(),
                        fileName = file.name,
                        format = file.format,
                    )
                }
            }
        },
        sourceName = { id ->
            sourceDisplayName(
                id = id,
                pluginName = { pluginId -> pluginNames[pluginId] },
                localBooks = localBooksName,
                localManga = localMangaName,
                opdsCatalogName = { catalogId ->
                    app.opdsController.catalogs.value
                        .firstOrNull { it.id == catalogId }
                        ?.name
                },
            )
        },
        locale = { uiLocale() },
    )
}

// Docked Material 3 tonal bottom navigation: full-width surfaceContainerLow
// bar with a tonal indicator pill and label per destination. Over a custom
// photo it keeps the translucent plate so the art still shows through.
@Composable
private fun EiTabBar(
    currentRoute: String?,
    navigate: (String) -> Unit,
) {
    val barColor = if (LocalEiOnImage.current) {
        eiCardSurface().let { if (it.alpha < 1f) it.copy(alpha = 0.94f) else it }
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = barColor,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = EiSpace.Xs, vertical = EiSpace.Xs)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
        ) {
            Tabs.forEach { tab ->
                val selected = tab.destination.route == currentRoute
                EiTabItem(
                    label = stringResource(tab.destination.titleRes),
                    icon = tab.icon,
                    selected = selected,
                    onClick = { navigate(tab.destination.route) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// One visible-solve path for the catalogue and the reader: the target is
// already URL-validated, and the solver probes the clearance before it counts.
private suspend fun solveCfChallenge(
    graph: PluginGraph,
    target: CfTarget,
    status: Int,
    referer: String? = null,
    isXhr: Boolean = false,
): Boolean {
    val solution = graph.cfSolver.solveVisible(
        CfChallenge(
            host = target.host,
            url = target.url,
            status = status,
            markers = emptyList(),
            referer = referer,
            userAgent = graph.userAgentFor(target.url),
            isXhr = isXhr,
            cfMitigated = false,
        ),
    )
    return solution != null
}
