package dev.eireader.app.features.book.ui

import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.app.design.components.BookCover
import dev.eireader.uikit.EiCardType
import dev.eireader.uikit.EiConfirmDialog
import dev.eireader.core.log.EiLog
import dev.eireader.app.di.MigrationGraph
import dev.eireader.app.di.ReaderGraph
import dev.eireader.app.core.buildPluginErrorReport
import dev.eireader.app.core.PluginErrorReport
import dev.eireader.app.design.components.PluginErrorState
import dev.eireader.app.features.book.data.BookDataProvider
import dev.eireader.app.features.book.data.MembershipResult
import dev.eireader.app.features.book.data.PluginBookIndex
import dev.eireader.app.shell.LocalImeBottom
import dev.eireader.app.features.book.data.BookEpubExporter
import dev.eireader.app.features.book.data.BookExportKind
import dev.eireader.app.features.book.data.BookExportMonitor
import dev.eireader.app.features.book.data.BookExportService
import dev.eireader.app.features.book.data.BookCbzExporter
import dev.eireader.app.features.book.data.EpubTranslationMode
import dev.eireader.app.features.finder.data.isLocalFileBook
import dev.eireader.app.features.library.data.LocalBookProvider
import dev.eireader.app.features.book.data.epubDisplayTitle
import dev.eireader.app.features.book.data.epubFileName
import dev.eireader.app.features.book.data.languageTag
import dev.eireader.app.features.book.domain.BookActionKind
import dev.eireader.app.features.book.domain.continueChapterTitle
import dev.eireader.app.features.book.domain.membershipRemoveNeedsConfirm
import dev.eireader.app.features.downloads.data.DownloadEngine
import dev.eireader.app.features.downloads.data.DownloadState
import dev.eireader.app.features.downloads.data.EnqueueFailure
import dev.eireader.app.features.downloads.data.EnqueueResult
import dev.eireader.app.features.library.data.LibraryDataProvider
import dev.eireader.app.features.library.data.MAX_COVER_BYTES
import dev.eireader.app.features.library.domain.ContentType
import dev.eireader.app.features.library.domain.Shelf
import dev.eireader.app.features.library.ui.shelfLabel
import dev.eireader.app.features.migration.ui.MigrationBookSheet
import dev.eireader.app.features.opds.domain.OpdsFailure
import dev.eireader.app.features.opds.ui.opdsFailureText
import dev.eireader.app.features.reader.data.toReaderBook
import dev.eireader.app.features.reader.document.chapterKey
import dev.eireader.app.features.reader.document.BlockKind
import dev.eireader.feature.reader.ReaderOpenResolver
import dev.eireader.app.features.manga.MangaFeature
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.translation.data.BookMetadataJob
import dev.eireader.app.features.translation.data.BookTranslationJobs
import dev.eireader.app.features.translation.data.ChapterBulkTranslator
import dev.eireader.app.features.translation.data.ChapterTranslation
import dev.eireader.app.features.translation.data.GlossaryCheckResult
import dev.eireader.app.features.translation.data.MetadataTranslationStatus
import dev.eireader.app.features.translation.data.ChapterTranslationPlanner
import dev.eireader.app.features.translation.data.ChapterTranslationStatus
import dev.eireader.app.features.translation.data.activeTranslationMode
import dev.eireader.app.features.translation.data.detectSourceLanguage
import dev.eireader.app.features.translation.data.effectiveBookGlossary
import dev.eireader.data.library.DownloadTaskEntity
import dev.eireader.app.features.translation.data.descriptionConfigFor
import dev.eireader.app.features.translation.data.metadataConfigFor
import dev.eireader.app.features.translation.data.normalizedGenres
import dev.eireader.app.features.translation.data.translationPresentationFor
import dev.eireader.app.features.video.data.VideoDownloadAction
import dev.eireader.app.features.video.data.VideoDownloadItem
import dev.eireader.app.features.video.data.VideoDownloadManager
import dev.eireader.app.features.video.data.VideoDownloadState
import dev.eireader.app.features.video.data.VideoSourceRepository
import dev.eireader.app.features.video.data.VideoVariantProbe
import dev.eireader.app.features.video.data.videoDownloadsForBook
import dev.eireader.app.features.video.domain.VideoDownloadDecision
import dev.eireader.app.features.video.domain.VideoVariantStatus
import dev.eireader.app.features.video.domain.initialVideoStreamIndex
import dev.eireader.app.features.video.domain.isDownloadableStream
import dev.eireader.app.features.video.domain.pendingVariantProbes
import dev.eireader.app.features.video.domain.videoDownloadDecision
import dev.eireader.app.features.video.domain.videoVariantKey
import dev.eireader.app.features.video.ui.VideoVariantSheet
import dev.eireader.core.api.ChapterListProgress
import dev.eireader.core.api.EiError
import dev.eireader.core.api.Outcome
import dev.eireader.core.api.PluginError
import dev.eireader.core.api.VideoStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

// The floating tab panel is hidden on drill-in routes (the shell shows it
// only on the four main tabs), so the page keeps a small gap above the
// system navigation bar — enough to clear the gesture handle.
private val BottomClearance = 16.dp

// The provider keeps metadata in memory but the rendered page also holds the
// chapter list. A tiny bounded snapshot lets a reader return paint the page
// immediately; the provider/DB answer then revalidates it in place.
// Characters stays dropped — no plugin character data confirmed yet, and the
// review section went with it: plugins serve no reviews.

// One toast language: short toasts on every long or invisible action.
internal fun bookToast(context: Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}

// One honest message per enqueue: queued/skipped count or the real reason.
private fun enqueueMessage(context: Context, result: EnqueueResult): String = when {
    result.queued > 0 && result.translationRequested && !result.translationConfigured ->
        context.getString(R.string.book_dl_queued_translate_unconfigured_fmt, result.queued)
    result.queued > 0 && result.translationsQueued > 0 ->
        context.getString(
            R.string.book_dl_queued_translate_fmt,
            result.queued,
            result.translationsQueued,
        )
    result.queued > 0 && result.translationsAlreadyQueued > 0 ->
        context.getString(
            R.string.book_dl_queued_translate_pending_fmt,
            result.queued,
            result.translationsAlreadyQueued,
        )
    result.queued > 0 -> context.getString(R.string.book_dl_queued_fmt, result.queued)
    result.translationsQueued > 0 ->
        context.getString(R.string.book_dl_translate_queued_fmt, result.translationsQueued)
    result.translationsAlreadyQueued > 0 ->
        context.getString(
            R.string.book_dl_translate_pending_fmt,
            result.translationsAlreadyQueued,
        )
    result.translationRequested && !result.translationConfigured ->
        context.getString(R.string.book_translate_not_configured)
    result.reason == EnqueueFailure.LOCAL_BOOK -> context.getString(R.string.book_dl_local_offline)
    result.reason == EnqueueFailure.NO_CHAPTERS -> context.getString(R.string.book_dl_no_chapters)
    result.reason == EnqueueFailure.BOOK_NOT_SAVED -> context.getString(R.string.book_dl_add_first)
    result.reason == EnqueueFailure.NOT_CONFIGURED ->
        context.getString(R.string.book_dl_engine_unavailable)
    result.reason == EnqueueFailure.UNSUPPORTED_CONTENT ->
        context.getString(R.string.book_dl_unsupported)
    result.adopted > 0 -> context.getString(R.string.book_dl_adopted_fmt, result.adopted)
    result.cached > 0 -> context.getString(R.string.book_dl_cached_fmt, result.cached)
    else -> context.getString(R.string.book_dl_nothing_new)
}

/**
 * The download queue needs a stored book row, not library membership. Create
 * the history row only when it is missing; a failure leaves the queue untouched.
 */
private suspend fun ensureDownloadBook(
    provider: BookDataProvider,
    engine: DownloadEngine,
    bookUrl: String,
): Long? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    engine.bookId(bookUrl)?.let { return@withContext it }
    try {
        provider.ensureHistoryBook(bookUrl)
        engine.bookId(bookUrl)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        EiLog.w("book", "download book resolve failed ${failure.javaClass.simpleName}")
        null
    }
}

// Book page: header card (cover left, shelf chip, genre
// tags), 4-cell stat strip, continue/library/download actions, about, tools
// rows, source page, chapters (count + order toggle in one header) window.
@Composable
internal fun BookScreen(
    bookUrl: String,
    contentPadding: PaddingValues,
    // Restore-only revision: reload the row when a live restore replaced it.
    refreshKey: Int = 0,
    readerGraph: ReaderGraph,
    provider: BookDataProvider,
    // Null in previews/tests: the EPUB row then reports "unavailable".
    exporter: BookEpubExporter? = null,
    // Null in previews/tests: the CBZ row then reports "unavailable".
    cbzExporter: BookCbzExporter? = null,
    // Real queue; null keeps previews/tests on honest "unavailable" toasts.
    downloadEngine: DownloadEngine? = null,
    // Video books use the media3 download manager, not the text engine.
    videoDownloads: VideoDownloadManager? = null,
    videoRepository: VideoSourceRepository? = null,
    // Real shelves when the shell has the library provider; null keeps
    // previews/tests on the fixture shelf list.
    libraryProvider: LibraryDataProvider? = null,
    // Opens the per-novel regex rules screen (Settings -> Regex, novel scope).
    onOpenRegex: (bookUrl: String) -> Unit = {},
    // Opens the per-book glossary editor from Book tools.
    onOpenGlossary: (bookUrl: String, title: String, sourceLanguage: String?) -> Unit = { _, _, _ -> },
    // In-app WebView for source-owned flows such as login.
    onOpenWebView: (url: String, title: String) -> Unit = { _, _ -> },
    // Visible solver for a typed challenge; true = solved, reload the screen.
    onSolveCf: (suspend (url: String) -> Boolean)? = null,
    // Global search screen (Finder tab), opened from the book title.
    onOpenSearch: (String) -> Unit = {},
    // Opens the novel reader at a chapter (Continue or a chapter row).
    onOpenReader: (bookUrl: String, chapterIndex: Int, restoreSaved: Boolean) -> Unit = { _, _, _ -> },
    // Video books never open the text reader: the shell routes them to the
    // player activity instead.
    onOpenVideo: (bookUrl: String, chapterIndex: Int) -> Unit = { _, _ -> },
    // One library/dashboard revision bump per committed membership change.
    onLibraryChanged: () -> Unit = {},
    // A real metadata load succeeded: the shell may clear this book's
    // new-chapter badge. Never called for a failed open.
    onBookOpened: (bookUrl: String) -> Unit = {},
    // Unknown for previews/fakes: the migration row stays unavailable rather
    // than promising a write path that does not exist.
    migration: MigrationGraph? = null,
    // Opens a migrated target book from the sheet.
    onOpenBook: (bookUrl: String) -> Unit = {},
    // OPDS: opens the catalogue that owns the entry (catalog URL from the feed).
    onOpenCatalog: (catalogUrl: String) -> Unit = {},
) {
    val seededBook = remember(bookUrl) { BookPageSnapshotStore.get(bookUrl) }
    var book by remember(bookUrl) { mutableStateOf(seededBook) }
    // The saved reader position is the same source the tap uses; the CTA
    // label must not fall back to "Start · Chapter 1" while it is non-zero.
    var savedContinue by remember(bookUrl) { mutableStateOf<Int?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
    // Chapter the saved reading position belongs to; opening exactly this row
    // restores its saved offset instead of starting at the chapter top.
    var savedChapterIndex by remember(bookUrl) { mutableStateOf<Int?>(null) }
    var hasSavedProgress by remember(bookUrl) { mutableStateOf(false) }
    var savedLoaded by remember(bookUrl) { mutableStateOf(false) }
    LaunchedEffect(bookUrl, book) {
        val readerBook = book?.toReaderBook() ?: return@LaunchedEffect
        val saved = runCatching { readerGraph.positions.load(bookUrl) }.getOrNull()
        hasSavedProgress = saved != null
        savedContinue = if (readerBook.chapters.isEmpty()) {
            null
        } else {
            ReaderOpenResolver.continueChapter(readerBook, saved)
        }
        savedChapterIndex = saved?.anchor?.chapterUrl?.let { url ->
            readerBook.chapters.firstOrNull { it.chapterUrl == url }?.index
        }
        savedLoaded = true
    }
    // Both scroll positions live at the page level so they restore from the
    // nav entry even while the cached book/chapters are being re-read. The
    // loading list gets its own state: feeding the saved page index to the
    // one-item skeleton would clamp it to the top.
    val pageListState = rememberLazyListState()
    val chapterListState = rememberLazyListState()
    val loadingListState = rememberLazyListState()
    // Survives the reader round-trip (nav saveable state). On return the
    // provider cache answers immediately, so no skeleton/source refresh.
    var loadedOnce by rememberSaveable(bookUrl) { mutableStateOf(false) }
    // One "page really opened" notification per open, never per retry.
    var openedNotified by rememberSaveable(bookUrl) { mutableStateOf(false) }
    SideEffect {
        book?.let { current ->
            if (BookPageSnapshotStore.get(bookUrl) != current) {
                BookPageSnapshotStore.put(bookUrl, current)
            }
        }
    }
    var shelves by remember { mutableStateOf<List<Shelf>>(emptyList()) }
    var shelvesLoading by remember { mutableStateOf(true) }
    var shelfSheetOpen by rememberSaveable { mutableStateOf(false) }
    var sourcePanelOpen by rememberSaveable { mutableStateOf(false) }
    var downloadPanelOpen by rememberSaveable { mutableStateOf(false) }
    var toolsExpanded by rememberSaveable { mutableStateOf(false) }
    var translatorSheetOpen by rememberSaveable { mutableStateOf(false) }
    var glossaryCheckOpen by rememberSaveable { mutableStateOf(false) }
    // Null while the scan runs; the sheet reads it as the loading state.
    var glossaryCheck by remember { mutableStateOf<GlossaryCheckResult?>(null) }
    var migrationSheetOpen by rememberSaveable { mutableStateOf(false) }
    var epubSheetOpen by rememberSaveable { mutableStateOf(false) }
    var selectSheetOpen by rememberSaveable { mutableStateOf(false) }
    var epubModeName by rememberSaveable { mutableStateOf(EpubTranslationMode.Translated.name) }
    val epubMode = EpubTranslationMode.entries.firstOrNull { it.name == epubModeName }
        ?: EpubTranslationMode.Translated
    var cbzSheetOpen by rememberSaveable { mutableStateOf(false) }
    var cbzIncludeTranslation by rememberSaveable { mutableStateOf(true) }
    // Export state lives in the service, not this composition, so the tiles and
    // the notification report the same real progress after a navigation.
    val bookExport by BookExportMonitor.progress.collectAsState()
    val epubExporting = bookExport?.let { it.kind == BookExportKind.Epub && it.bookUrl == bookUrl } == true
    val cbzExporting = bookExport?.let { it.kind == BookExportKind.Cbz && it.bookUrl == bookUrl } == true
    val exportBusy = bookExport != null
    val mangaBook = book?.contentType == ContentType.Manga
    // Audio rides the video player but exposes no reader/download actions.
    val isAudioBook = book?.contentType == ContentType.Audio
    val isLocalBook = remember(bookUrl) {
        isLocalFileBook(bookUrl) || LocalBookProvider.isLocalBook(bookUrl)
    }
    // Bulk passes: the bar/plate shows a spinner and rejects a second tap
    // until the enqueue/translate call returns.
    var bulkBusy by remember { mutableStateOf<BulkAction?>(null) }
    var downloadAllBusy by remember { mutableStateOf(false) }
    // READING ORDER: follows the global CHAPTERS_SORT_ASCENDING default, but a
    // bookmark that toggles in this book stores its own override (BOOK_CHAPTER_ORDER).
    var newestFirst by remember(bookUrl) {
        mutableStateOf(AppSettings.bookChapterOrder[bookUrl] ?: AppSettings.newestFirst)
    }
    var downloadTasks by remember(bookUrl) { mutableStateOf<List<DownloadTaskEntity>>(emptyList()) }
    var lastDownloadTaskSignature by remember(bookUrl) { mutableStateOf<String?>(null) }
    val isVideoBook = book?.contentType == ContentType.Video
    val videoDownloadFlow = remember(videoDownloads) {
        videoDownloads?.downloads ?: MutableStateFlow(emptyList<VideoDownloadItem>())
    }
    val videoDownloadItems by videoDownloadFlow.collectAsState()
    // Only this book's episodes; completed counts feed the summary badges.
    val videoDownloadsByIndex = remember(videoDownloadItems, bookUrl, isVideoBook) {
        if (isVideoBook) {
            videoDownloadsForBook(videoDownloadItems, bookUrl)
        } else {
            emptyMap()
        }
    }
    val videoCompletedCount = remember(videoDownloadsByIndex) {
        videoDownloadsByIndex.values.count { it.state == VideoDownloadState.Completed }
    }
    val videoPausedCount = remember(videoDownloadsByIndex) {
        videoDownloadsByIndex.values.count { it.state == VideoDownloadState.Paused }
    }
    val videoPausedFlow = remember(videoDownloads) {
        videoDownloads?.pausedAll ?: MutableStateFlow(false)
    }
    val videoPausedAll by videoPausedFlow.collectAsState()
    var videoSourceSheetOpen by rememberSaveable { mutableStateOf(false) }
    var videoSourceStreams by remember(bookUrl) { mutableStateOf<List<VideoStream>>(emptyList()) }
    var videoSourceStatuses by remember(bookUrl) {
        mutableStateOf<Map<String, VideoVariantStatus>>(emptyMap())
    }
    var videoSourceProbing by remember(bookUrl) { mutableIntStateOf(0) }
    var videoSourceHandledRefresh by remember(bookUrl) { mutableIntStateOf(0) }
    var videoSourceRefresh by remember(bookUrl) { mutableStateOf(0) }
    // No "download + translate" switch: a download translates when the book
    // already has an active translation pair/config, otherwise it stays a
    // plain download. The choice follows `translationConfigured` below.
    // Plugin metadata lands before the chapter list; the section shows a
    // skeleton until that second call answers (empty state on failure).
    // A seeded snapshot already carries a real chapter list: show it while the
    // fresh rows are read instead of dropping to the chapter skeleton.
    var chaptersLoading by remember(bookUrl) { mutableStateOf(seededBook == null) }
    // Set only by the explicit Refresh action; opening a cached book is local.
    var chaptersRefreshing by remember { mutableStateOf(false) }
    // Typed chapter-refresh failure (op=chapters): shown above the rows that
    // stay on screen, or alone when the store has none. Cleared by a success.
    var chaptersFailure by remember(bookUrl) { mutableStateOf<PluginErrorReport?>(null) }
    // Page progress of the plugin's chapter-list drain. "N/M pages" tells a
    // resumed retry (early pages come from the plugin cache) from a restart.
    val chapterListProgress by produceState<ChapterListProgress?>(null, bookUrl, provider) {
        val flow = try {
            provider.chaptersProgress(bookUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return@produceState
        flow.collect { value = it }
    }
    // A direct SAF file can fail before any metadata exists (revoked grant,
    // moved file). Keep a real error state instead of an infinite skeleton.
    var loadError by remember(bookUrl) { mutableStateOf<String?>(null) }
    // Typed plugin failure for the same state: shown through PluginErrorState
    // when the source is identifiable, generic card otherwise.
    var loadFailure by remember(bookUrl) { mutableStateOf<PluginError?>(null) }
    // Cover repair failure. The cover owns the retry tile; this holds the
    // typed report so the page can show the shared error state (op=cover).
    var coverFailure by remember(bookUrl) { mutableStateOf<PluginErrorReport?>(null) }
    var retryTick by remember(bookUrl) { mutableIntStateOf(0) }
    // The video player is a separate activity: BookScreen is not re-entered
    // when it finishes, so resume must re-read the session-backed totals.
    var statsTick by remember(bookUrl) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, bookUrl) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) statsTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(bookUrl, statsTick) {
        if (statsTick == 0) return@LaunchedEffect
        val fresh = try {
            provider.book(bookUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return@LaunchedEffect
        book = book?.copy(
            readMinutes = fresh.readMinutes,
            ttsMinutes = fresh.ttsMinutes,
            readCount = fresh.readCount,
            totalChapters = maxOf(book?.totalChapters ?: 0, fresh.totalChapters),
        )
    }
    // Membership is optimistic and explicit-target. The channel conflates
    // rapid taps; only the newest target inside the debounce window runs.
    var membershipPending by remember { mutableStateOf(false) }
    var membershipTarget by remember { mutableStateOf<Boolean?>(null) }
    var confirmedInLibrary by remember { mutableStateOf<Boolean?>(null) }
    val membershipIntents = remember(bookUrl) { Channel<Boolean>(Channel.CONFLATED) }

    // OPDS catalogue entry: adding downloads one file and imports it, which is
    // a single cancellable job — there is no membership toggle and no download
    // queue here. The chosen format survives a step out of the page.
    var opdsAdding by remember(bookUrl) { mutableStateOf(false) }
    var opdsAddJob by remember(bookUrl) { mutableStateOf<Job?>(null) }
    var opdsAddFailure by remember(bookUrl) { mutableStateOf<EiError?>(null) }
    var opdsOptionKey by rememberSaveable(bookUrl) { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val resources = LocalResources.current
    val ioScope = rememberCoroutineScope()
    val epubProgressLabel = bookExport
        ?.takeIf { it.kind == BookExportKind.Epub && it.bookUrl == bookUrl && it.total > 0 }
        ?.let { resources.getString(R.string.book_export_progress_fmt, it.done, it.total) }
    val cbzProgressLabel = bookExport
        ?.takeIf { it.kind == BookExportKind.Cbz && it.bookUrl == bookUrl && it.total > 0 }
        ?.let { resources.getString(R.string.book_export_progress_fmt, it.done, it.total) }
    LaunchedEffect(videoSourceSheetOpen, videoSourceRefresh) {
        if (!videoSourceSheetOpen) return@LaunchedEffect
        val target = book ?: return@LaunchedEffect
        val repository = videoRepository ?: return@LaunchedEffect
        val chapter = target.chapters.firstOrNull()
        if (chapter == null) {
            videoSourceSheetOpen = false
            bookToast(context, resources.getString(R.string.book_dl_no_chapters))
            return@LaunchedEffect
        }
        val streams = (provider.videoStreams(target.bookUrl, chapter.index) as? Outcome.Ok)
            ?.value.orEmpty()
            .filter { it.isDownloadableStream() }
        if (streams.isEmpty()) {
            videoSourceSheetOpen = false
            bookToast(context, resources.getString(R.string.book_download_unavailable))
            return@LaunchedEffect
        }
        videoSourceStreams = streams
        // "Check again" is an explicit user request: re-probe every stream, not
        // only the ones missing a status. The first open warms pending URLs.
        val forceProbe = videoSourceRefresh != videoSourceHandledRefresh
        videoSourceHandledRefresh = videoSourceRefresh
        val toProbe = if (forceProbe) {
            streams.distinctBy { it.url }
        } else {
            pendingVariantProbes(streams, videoSourceStatuses, includeDead = false)
        }
        // One probe per stream, each row flips as soon as its own probe answers.
        toProbe.forEach { stream ->
            launch {
                // Count only a coroutine that actually starts, so a cancelled
                // effect cannot leave the spinner stuck on.
                videoSourceProbing++
                try {
                    val status = VideoVariantProbe.probe(stream.url, repository.headersFor(stream), mime = stream.mime)
                    // A late UNKNOWN must not overwrite an earlier DEAD.
                    if (status != VideoVariantStatus.UNKNOWN || videoSourceStatuses[stream.url] == null) {
                        videoSourceStatuses = videoSourceStatuses + (stream.url to status)
                    }
                } finally {
                    videoSourceProbing = (videoSourceProbing - 1).coerceAtLeast(0)
                }
            }
        }
    }
    // One cover-repair path: the retry tile, the error card and the automatic
    // remote failure all ask the provider for a fresh URI. The caller (this
    // screen) keeps the typed failure; BookCover carries no error type.
    val retryCover: suspend () -> String? = {
        when (val result = provider.refreshCover(bookUrl)) {
            is Outcome.Ok -> {
                coverFailure = null
                result.value
            }
            is Outcome.Err -> {
                coverFailure = buildPluginErrorReport(
                    error = result.error as? PluginError
                        ?: PluginError.ScriptError(result.error::class.simpleName ?: "cover"),
                    sourceId = PluginBookIndex.sourceForBook(bookUrl),
                    sourceName = book?.source,
                    operation = "cover",
                    identity = bookUrl,
                )
                null
            }
        }
    }
    val novelTranslationStates by readerGraph.translations.state.collectAsState()
    val mangaChapterStates by MangaFeature.chapterStates(context).collectAsState()
    // Manga lettering keeps its own per-chapter job; the chapter list shows the same status shape
    // it already knows, so badges and the selection bar work without a second UI path.
    val translationStates: Map<String, ChapterTranslation> = if (mangaBook) {
        mangaChapterStates.mapValues { (_, state) ->
            ChapterTranslation(
                status = when (state.status) {
                    dev.eireader.app.features.manga.MangaChapterStatus.Queued,
                    dev.eireader.app.features.manga.MangaChapterStatus.Running,
                    -> ChapterTranslationStatus.Loading
                    dev.eireader.app.features.manga.MangaChapterStatus.Ready -> ChapterTranslationStatus.Ready
                    dev.eireader.app.features.manga.MangaChapterStatus.Partial -> ChapterTranslationStatus.Ready
                    dev.eireader.app.features.manga.MangaChapterStatus.Failed -> ChapterTranslationStatus.Failed
                },
                translations = emptyMap(),
                configKey = "manga",
            )
        }
    } else {
        novelTranslationStates
    }
    val translationMode = activeTranslationMode(bookUrl)
    val translationPresentation = translationPresentationFor(bookUrl)
    val translationConfigured = ChapterTranslationPlanner.config(bookUrl, translationMode) != null
    val glossaryTermCount = effectiveBookGlossary(bookUrl, translationMode?.source).size
    val wholeBookActive by BookTranslationJobs.active.collectAsState()
    val bulkTranslator = remember(provider, readerGraph) {
        ChapterBulkTranslator(
            provider = provider,
            controller = readerGraph.translations,
            loadDocument = readerGraph.repository::documentForTranslation,
        )
    }
    var pendingTranslationDelete by remember { mutableStateOf<Set<Int>?>(null) }
    // Selection cleanup for the browser is only run once the confirmed
    // delete actually succeeds; cancel and failure leave the selection.
    var pendingTranslationDeleteDone by remember { mutableStateOf<(() -> Unit)?>(null) }
    var seenReadyTranslations by remember(bookUrl) { mutableStateOf(0) }

    // The export reports progress in a notification; ask once, never block the
    // export on the answer (the tiles show the same progress in-app).
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val ensureExportNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Built by the sheet (it owns the language/translated decision) and read by
    // the picker callback: the EPUB metadata must say the same as the file name.
    // Saveable, so a process death behind the system picker cannot drop the tag.
    var epubDisplayName by rememberSaveable(bookUrl) { mutableStateOf<String?>(null) }
    var epubDisplayLanguage by rememberSaveable(bookUrl) { mutableStateOf<String?>(null) }

    // Both SAF destinations start the export service, which owns the write:
    // leaving the page must not cancel it and leave a 0-byte file behind.
    val epubLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/epub+zip"),
    ) { uri ->
        val targetBook = book
        if (uri == null) return@rememberLauncherForActivityResult
        if (targetBook == null || exporter == null) {
            bookToast(context, resources.getString(R.string.tool_epub_unavailable))
            return@rememberLauncherForActivityResult
        }
        ensureExportNotifications()
        EiLog.event(
            "book",
            "export-launch",
            "kind" to "epub",
            "book" to EiLog.idHash(targetBook.bookUrl),
            "mode" to epubMode.name,
        )
        BookExportService.startEpub(
            context = context,
            bookUrl = targetBook.bookUrl,
            uri = uri,
            mode = epubMode,
            title = epubDisplayName ?: targetBook.title,
            language = epubDisplayLanguage,
        )
    }

    // SAF destination for a CBZ export: a folder, not a file, because one
    // chapter is one archive under a shared manga folder.
    val cbzLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val targetBook = book
        if (uri == null) return@rememberLauncherForActivityResult
        if (targetBook == null || cbzExporter == null) {
            bookToast(context, resources.getString(R.string.tool_cbz_unavailable))
            return@rememberLauncherForActivityResult
        }
        ensureExportNotifications()
        EiLog.event(
            "book",
            "export-launch",
            "kind" to "cbz",
            "book" to EiLog.idHash(targetBook.bookUrl),
            "translated" to cbzIncludeTranslation,
        )
        BookExportService.startCbz(
            context,
            targetBook.bookUrl,
            uri,
            includeTranslation = cbzIncludeTranslation,
        )
    }

    // Snapshot loader: the current content stays on screen during a reload
    // (state mutations must never flash the skeleton again). One 120ms
    // fake beat, same as the library and dashboard fakes.
    suspend fun reload() {
        val loaded = provider.book(bookUrl) ?: return
        // Plugin metadata has no chapter list; keep the one already shown.
        val chapters = loaded.chapters.ifEmpty { book?.chapters.orEmpty() }
        book = loaded.copy(chapters = chapters, totalChapters = chapters.size)
    }

    suspend fun reloadChapters() {
        val loaded = runCatching { provider.chapters(bookUrl) }.getOrNull() ?: return
        book = book?.copy(chapters = loaded, totalChapters = loaded.size)
    }

    // Members that landed in the latest successful chapter refresh, for the
    // "New" row badge and header summary. Session state only: no schema write.
    var newChapters by remember(bookUrl) { mutableStateOf(emptySet<Int>()) }
    // Removing a book with local files/translations confirms first.
    var removeConfirmOpen by remember(bookUrl) { mutableStateOf(false) }
    var hasCustomCover by remember(bookUrl) { mutableStateOf(false) }
    LaunchedEffect(bookUrl, retryTick) {
        hasCustomCover = provider.hasUserCover(bookUrl)
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                if (out.size() > MAX_COVER_BYTES) return@use null
                            }
                            out.toByteArray()
                        }
                    }.getOrNull()
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    when (val res = provider.setUserCover(bookUrl, bytes)) {
                        is Outcome.Ok -> {
                            val newCover = res.value
                            if (newCover != null) {
                                book = book?.copy(coverUrl = newCover)
                                hasCustomCover = true
                                // A new picture replaces the failed-cover card.
                                coverFailure = null
                                bookToast(context, resources.getString(R.string.book_cover_updated))
                            } else {
                                bookToast(context, resources.getString(R.string.book_cover_failed))
                            }
                        }
                        is Outcome.Err -> {
                            bookToast(context, resources.getString(R.string.book_cover_failed))
                        }
                    }
                } else {
                    bookToast(context, resources.getString(R.string.book_cover_failed))
                }
            }
        }
    }

    val onResetCover: () -> Unit = {
        ioScope.launch {
            when (val res = provider.clearUserCover(bookUrl)) {
                is Outcome.Ok -> {
                    book = book?.copy(coverUrl = res.value)
                    hasCustomCover = false
                    bookToast(context, resources.getString(R.string.book_cover_reset))
                }
                is Outcome.Err -> {
                    bookToast(context, resources.getString(R.string.book_cover_failed))
                }
            }
        }
    }

    // A live restore replaces rows behind this page. Reload only then; the
    // membership/open revisions must not re-run the chapter window.
    val seenRefreshKey = remember(bookUrl) { mutableIntStateOf(refreshKey) }
    LaunchedEffect(refreshKey) {
        if (refreshKey == seenRefreshKey.intValue) return@LaunchedEffect
        provider.invalidateBookCache(bookUrl)
        reload()
        reloadChapters()
        // Mark the revision only after both reads completed; a cancelled
        // effect retries on the next composition instead of losing the reload.
        seenRefreshKey.intValue = refreshKey
    }

    // One report shape for both the initial chapter load and an explicit
    // refresh, so every chapter failure names the same source/operation.
    fun chapterReport(error: PluginError): PluginErrorReport = buildPluginErrorReport(
        error = error,
        sourceId = PluginBookIndex.sourceForBook(bookUrl),
        sourceName = book?.source,
        operation = "chapters",
        identity = bookUrl,
    )

    // The only per-screen network refresh: opening a cached book never calls
    // the source. The scheduled worker keeps updating the DB in the background.
    fun refreshChapters(forceFull: Boolean = false, metadata: Boolean = true) {
        if (chaptersRefreshing) return
        chaptersRefreshing = true
        if (forceFull) {
            bookToast(context, resources.getString(R.string.book_chapters_full_reparse))
        }
        ioScope.launch {
            try {
                // An explicit screen refresh is a fresh try: replace a source
                // that died on its wall-clock timeout, or Retry meets the same
                // dead Lua state forever (catalogue already does this).
                provider.restartSource(bookUrl)
                if (metadata) {
                    // Metadata first so a stored-missing rating/description/cover can
                    // be restored: the chapter refresh alone never wrote them back.
                    val metaResult = runCatching { provider.refreshMetadata(bookUrl) }.getOrNull()
                    if (metaResult is Outcome.Ok) {
                        val refreshed = try {
                            provider.book(bookUrl)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                        val currentBook = book
                        if (refreshed != null && currentBook != null &&
                            currentBook.bookUrl == bookUrl
                        ) {
                            book = currentBook.copy(
                                title = refreshed.title,
                                author = refreshed.author,
                                rating = refreshed.rating,
                                description = refreshed.description,
                                coverUrl = refreshed.coverUrl,
                                genres = refreshed.genres,
                                ongoing = refreshed.ongoing,
                                status = refreshed.status,
                                updatedLabel = refreshed.updatedLabel,
                            )
                        }
                    }
                }
                val result = try {
                    withContext(Dispatchers.IO) { provider.refreshChaptersOutcome(bookUrl, forceFull) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Outcome.Err(
                        PluginError.ScriptError(e::class.simpleName ?: "chapters-refresh"),
                    )
                }
                val current = book
                if (current == null || current.bookUrl != bookUrl) return@launch
                val view = chapterRefreshView(current.chapters, result)
                // A failure keeps the stored rows; only a success replaces them.
                if (view.ok) {
                    newChapters = newChapterIndexes(current.chapters, view.rows)
                    book = current.copy(chapters = view.rows, totalChapters = view.rows.size)
                }
                chaptersFailure = view.failure?.let { error -> chapterReport(error) }
                EiLog.event(
                    "book",
                    "chapters-refresh",
                    "book" to EiLog.idHash(bookUrl),
                    "ok" to view.ok,
                    "count" to view.rows.size,
                    "error" to view.errorClass,
                )
            } finally {
                chaptersRefreshing = false
            }
        }
    }

    // Explicit target, optimistic UI: the button flips immediately and only
    // this action is pending. Rapid taps are conflated to the newest target.
    fun requestMembership(target: Boolean) {
        val current = book ?: return
        if (!membershipPending && current.inLibrary == target) return
        membershipTarget = target
        membershipPending = true
        book = current.copy(inLibrary = target)
        membershipIntents.trySend(target)
    }

    DisposableEffect(bookUrl) {
        onDispose { membershipIntents.close() }
    }

    LaunchedEffect(bookUrl, provider) {
        consumeMembershipIntents(membershipIntents) { target ->
            val result = try {
                provider.setInLibrary(bookUrl, target, book?.installId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EiLog.w("book", "Library membership failed for $bookUrl", e)
                MembershipResult(success = false)
            }
            // A newer tap arrived while this call ran: its pass owns the UI.
            if (membershipTarget != target) return@consumeMembershipIntents
            EiLog.event(
                "book",
                "library",
                "action" to if (target) "add" else "remove",
                "ok" to result.success,
                "cleanupFailed" to result.fileCleanupFailed,
                "book" to EiLog.idHash(bookUrl),
            )
            if (result.success) {
                confirmedInLibrary = target
                book = book?.copy(inLibrary = target)
                membershipPending = false
                onLibraryChanged()
                val message = when {
                    result.fileCleanupFailed -> R.string.book_library_cleanup_failed
                    target -> R.string.book_added_toast
                    else -> R.string.book_removed_toast
                }
                bookToast(context, resources.getString(message))
            } else {
                // Revert to the last committed value, not the failed target.
                book = book?.copy(inLibrary = confirmedInLibrary ?: !target)
                membershipPending = false
                bookToast(context, resources.getString(R.string.book_library_update_failed))
            }
        }
    }

    // Metadata and chapters load independently: the header, stats and actions
    // paint as soon as the plugin's book() answers instead of waiting for a
    // potentially slow chapters() call.
    LaunchedEffect(bookUrl, retryTick) {
        // Saveable state can outlive the process; only a real seeded snapshot
        // proves the page is being reopened rather than cold-started.
        val reopened = loadedOnce && seededBook != null
        // A seeded snapshot already carries a real chapter list: keep it on
        // screen while the fresh rows are read instead of dropping to the
        // chapter skeleton.
        chaptersLoading = book?.chapters.isNullOrEmpty()
        chaptersRefreshing = false
        loadError = null
        loadFailure = null
        chaptersFailure = null
        try {
            val metadata = try {
                provider.book(bookUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: dev.eireader.app.core.PluginRequestException) {
                loadError = ""
                loadFailure = e.error
                null
            } catch (e: Exception) {
                loadError = e.message.orEmpty()
                null
            }
            if (metadata == null) {
                if (loadError == null) loadError = ""
                if (loadFailure == null) loadFailure = provider.lastPluginError(bookUrl)
                EiLog.event(
                    "book",
                    "load",
                    "book" to EiLog.idHash(bookUrl),
                    "ok" to false,
                    "reason" to "metadata",
                )
                return@LaunchedEffect
            }
            if (reopened) {
                // Reader return: provider.book() answered from its memory
                // cache. Re-read only the persisted rows so read state and
                // progress are fresh, then stop. No skeleton, no source
                // refresh, no jump back to the top of the chapter window.
                val cached = try {
                    provider.cachedChapters(bookUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val fresh = cached ?: try {
                    provider.chapters(bookUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val loaded = fresh.ifEmpty { book?.chapters.orEmpty() }
                book = metadata.copy(chapters = loaded, totalChapters = loaded.size)
                loadedOnce = true
                confirmedInLibrary = metadata.inLibrary
                if (!openedNotified) {
                    openedNotified = true
                    onBookOpened(bookUrl)
                }
                EiLog.event(
                    "book",
                    "load",
                    "book" to EiLog.idHash(bookUrl),
                    "ok" to true,
                    "chapters" to loaded.size,
                    "inLibrary" to metadata.inLibrary,
                )
                return@LaunchedEffect
            }
            // Keep a seeded chapter list visible while the persisted rows are
            // read; only an empty page shows the chapter skeleton.
            val seededChapters = book?.chapters.orEmpty()
            book = if (seededChapters.isEmpty()) {
                metadata
            } else {
                metadata.copy(chapters = seededChapters, totalChapters = seededChapters.size)
            }
            EiLog.event(
                "book",
                "load",
                "book" to EiLog.idHash(bookUrl),
                "ok" to true,
                "chapters" to metadata.totalChapters,
                "inLibrary" to metadata.inLibrary,
            )
            confirmedInLibrary = metadata.inLibrary
            // The page really opened: the shell can clear its new-chapter
            // badge after this point (never for a failed metadata load).
            if (!openedNotified) {
                openedNotified = true
                onBookOpened(bookUrl)
            }
            // Persisted rows open the book immediately; only an empty store
            // pays for the plugin call here. A typed failure keeps the rows
            // already shown and reaches the error card instead of being
            // rendered as the empty "No chapters" state.
            val result = loadInitialChapters(
                bookUrl = bookUrl,
                cached = provider::cachedChapters,
                remote = provider::chaptersOutcome,
            )
            val base = book ?: return@LaunchedEffect
            val view = chapterRefreshView(base.chapters, result)
            if (view.ok) {
                book = base.copy(chapters = view.rows, totalChapters = view.rows.size)
                EiLog.event(
                    "book",
                    "chapters",
                    "book" to EiLog.idHash(bookUrl),
                    "count" to view.rows.size,
                    "downloaded" to view.rows.count { it.downloaded },
                    "translated" to view.rows.count { it.translationState?.isNotBlank() == true },
                )
            }
            chaptersFailure = view.failure?.let { error -> chapterReport(error) }
            loadedOnce = true
            // Opening a cached book is DB-only. A source refresh (and the
            // possible CF challenge behind it) only runs from the explicit
            // Refresh action or the scheduled library update.
        } finally {
            chaptersLoading = false
        }
    }

    LaunchedEffect(libraryProvider) {
        // Real shelves only; an unavailable provider leaves the list empty so
        // the chip falls back to the ID instead of a fabricated fixture label.
        shelvesLoading = true
        shelves = runCatching { libraryProvider?.shelves().orEmpty() }
            .getOrDefault(emptyList())
        shelvesLoading = false
    }

    // The controller turns a chapter Ready only after the cache save attempt;
    // refresh the DB-backed flags shortly after so the list tells the truth.
    val readyTranslationCount = remember(book?.chapters, translationStates) {
        book?.chapters?.count { chapter ->
            val chapterUrl = chapter.url ?: chapterKey(bookUrl, chapter.index)
            translationStates[chapterUrl]?.status == ChapterTranslationStatus.Ready
        } ?: 0
    }
    LaunchedEffect(readyTranslationCount) {
        if (readyTranslationCount <= seenReadyTranslations) return@LaunchedEffect
        seenReadyTranslations = readyTranslationCount
        delay(150)
        reloadChapters()
    }

    // A row may be created by the first download (history-only book), so the
    // observer must re-key once the id exists.
    var resolvedDownloadBookId by remember(bookUrl) { mutableStateOf<Long?>(null) }
    LaunchedEffect(
        bookUrl,
        downloadEngine,
        book?.inLibrary,
        isVideoBook,
        resolvedDownloadBookId,
    ) {
        if (isVideoBook) {
            downloadTasks = emptyList()
            return@LaunchedEffect
        }
        val engine = downloadEngine ?: return@LaunchedEffect
        val bookId = resolvedDownloadBookId ?: engine.bookId(bookUrl) ?: return@LaunchedEffect
        lastDownloadTaskSignature = null
        engine.observeBook(bookId).collect { tasks ->
            val signature = tasks.joinToString(",") { "${it.id}:${it.state}" }
            downloadTasks = tasks
            if (signature != lastDownloadTaskSignature) {
                lastDownloadTaskSignature = signature
                provider.invalidateBookCache(bookUrl)
                reloadChapters()
            }
        }
    }
    LaunchedEffect(bookUrl, downloadEngine) {
        if (downloadEngine == null) return@LaunchedEffect
        while (true) {
            // A blocked queue cannot progress on its own; skip the 3000-row
            // re-read but keep a short tick so an unblock is picked up quickly.
            delay(5_000)
            if (downloadTasks.any { DownloadState.from(it.state)?.isBlocked == true }) continue
            val translating = book?.chapters?.any {
                it.translationState.equals("PENDING", ignoreCase = true)
            } == true
            if (translating ||
                downloadTasks.any { DownloadState.from(it.state)?.isActive == true }
            ) {
                reloadChapters()
            }
        }
    }
    val downloadProgress = if (isVideoBook) {
        val total = book?.chapters?.size ?: 0
        val active = videoDownloadsByIndex.values.any {
            it.state == VideoDownloadState.Queued ||
                it.state == VideoDownloadState.Downloading
        }
        val activeFraction = videoDownloadsByIndex.values
            .filter { it.state == VideoDownloadState.Downloading }
            .sumOf { it.progress.toDouble() }
        if (active && total > 0) {
            ((videoCompletedCount + activeFraction) / total).toFloat()
        } else {
            null
        }
    } else {
        downloadTasks
            .takeIf { tasks -> tasks.any { DownloadState.from(it.state)?.isActive == true } }
            ?.let { tasks ->
                tasks.count { it.state == DownloadState.COMPLETED.wire }.toFloat() /
                    tasks.size.coerceAtLeast(1)
            }
    }
    // A blocked book must say why on the book page too, not only in Downloads.
    val downloadQueueState = if (isVideoBook) {
        null
    } else {
        run {
            val states = downloadTasks.mapNotNull { DownloadState.from(it.state) }
            when {
                states.any { it == DownloadState.NEEDS_SOURCE_ACTION } ->
                    DownloadState.NEEDS_SOURCE_ACTION
                states.any { it == DownloadState.WAITING_NETWORK } -> DownloadState.WAITING_NETWORK
                states.any { it == DownloadState.PAUSED } -> DownloadState.PAUSED
                states.any { it == DownloadState.FAILED } -> DownloadState.FAILED
                else -> null
            }
        }
    }
    val downloadQueueError = downloadTasks.firstOrNull {
        DownloadState.from(it.state) == downloadQueueState
    }?.error
    val downloadBookId = downloadTasks.firstOrNull()?.bookId
    val downloadRunState = when {
        isVideoBook -> null
        downloadTasks.any { it.state == DownloadState.RUNNING.wire } -> DownloadState.RUNNING
        downloadTasks.any { it.state == DownloadState.QUEUED.wire } -> DownloadState.QUEUED
        else -> null
    }
    val videoDownloadActive = isVideoBook && videoDownloadsByIndex.values.any {
        it.state == VideoDownloadState.Queued || it.state == VideoDownloadState.Downloading
    }
    val downloadActive = downloadRunState != null || videoDownloadActive
    val downloadQueued = downloadRunState == DownloadState.QUEUED
    var stopDownloadsConfirm by remember(bookUrl) { mutableStateOf(false) }

    val current = book
    // One count per chapter-list change, shared by the actions and tools blocks.
    val downloadedCount = remember(current?.chapters, isVideoBook, videoCompletedCount) {
        current?.let { downloadedChapterCount(it, isVideoBook, videoCompletedCount) } ?: 0
    }
    // A failed destructive chapter action stays visible with a retry: a toast
    // cannot offer retry, so a swallowed failure made the button look dead.
    // Selection is cleared by onDone only on a real success.
    var chapterDeleteFailure by remember(bookUrl) {
        mutableStateOf<ChapterDeleteFailure?>(null)
    }

    // The format the CTA sends: the user's pick, else the feed's default
    // acquisition, else the first option the server will actually hand over.
    val opdsOptions = current?.downloadOptions.orEmpty()
    val opdsSelected = opdsSelectedOption(opdsOptions, opdsOptionKey)
    // OPDS: the feed decides what the page's primary action is. Every other
    // book keeps the chapter/continue page untouched.
    // An added audiobook keeps its OpenLibrary action but is a real library
    // row: it must render the track list and the play CTA, not the catalogue
    // block.
    val catalogEntry = current?.action != null && !(isAudioBook && current.inLibrary)

    // One add at a time: the same slot turns into progress, Cancel stops it and
    // a late answer from a cancelled job cannot open a book.
    fun addOpdsBook() {
        if (opdsAdding) return
        val optionKey = opdsSelected?.key
        opdsAddFailure = null
        opdsAdding = true
        opdsAddJob = ioScope.launch {
            try {
                when (val result = provider.addOpdsBook(bookUrl, optionKey)) {
                    is Outcome.Ok -> {
                        EiLog.event(
                            "book",
                            "opds-add",
                            "book" to EiLog.idHash(bookUrl),
                            "ok" to true,
                        )
                        onOpenBook(result.value)
                    }
                    is Outcome.Err -> {
                        EiLog.event(
                            "book",
                            "opds-add",
                            "book" to EiLog.idHash(bookUrl),
                            "ok" to false,
                            "error" to result.error::class.simpleName,
                        )
                        opdsAddFailure = result.error
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                EiLog.event(
                    "book",
                    "opds-add",
                    "book" to EiLog.idHash(bookUrl),
                    "ok" to false,
                    "error" to failure.javaClass.simpleName,
                )
                opdsAddFailure = OpdsFailure.Unknown(failure.javaClass.simpleName)
            } finally {
                opdsAdding = false
                opdsAddJob = null
            }
        }
    }

    fun enqueueVideoChapters(indexes: Set<Int>, onDone: (() -> Unit)? = null) {
        val manager = videoDownloads
        val repository = videoRepository
        val target = book
        EiLog.event(
            "video",
            "enqueue-ui-start",
            "chapters" to indexes.size,
            "manager" to (manager != null),
            "repository" to (repository != null),
            "book" to (target != null),
        )
        when {
            manager == null || repository == null -> bookToast(
                context,
                resources.getString(R.string.book_download_unavailable),
            )
            target == null -> Unit
            indexes.isEmpty() -> Unit
            else -> ioScope.launch {
                try {
                    var queued = 0
                    var needsSource = false
                    val savedKey = AppSettings.videoVariantForBook(bookUrl)
                    val probed = mutableMapOf<String, VideoVariantStatus>()
                    for (chapter in target.chapters.filter { it.index in indexes }) {
                        val streams = try {
                            provider.videoStreams(target.bookUrl, chapter.index)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            EiLog.w("video", "enqueue-streams failed ch=${chapter.index}", e)
                            null
                        }
                        val available = (streams as? Outcome.Ok)?.value.orEmpty()
                            .filter { it.isDownloadableStream() }
                        EiLog.event(
                            "video",
                            "enqueue-streams",
                            "chapter" to chapter.index,
                            "count" to available.size,
                        )
                        if (available.isEmpty()) continue
                        val chosen = available.firstOrNull {
                            videoVariantKey(it) == savedKey?.trim()
                        } ?: available.first()
                        val status = probed[chosen.url] ?: VideoVariantProbe.probe(
                            chosen.url,
                            repository.headersFor(chosen),
                            mime = chosen.mime,
                        ).also { probed[chosen.url] = it }
                        EiLog.event(
                            "video",
                            "enqueue-probe",
                            "chapter" to chapter.index,
                            "status" to status.name,
                            "chosen" to videoVariantKey(chosen),
                        )
                        when (val decision = videoDownloadDecision(
                            available,
                            savedKey,
                            mapOf(chosen.url to status),
                        )) {
                            VideoDownloadDecision.NoStreams -> continue
                            VideoDownloadDecision.OpenSheet -> {
                                EiLog.event("video", "enqueue-needs-source", "chapter" to chapter.index)
                                needsSource = true
                                videoSourceSheetOpen = true
                                break
                            }
                            is VideoDownloadDecision.Download -> {
                                val headers = repository.headersFor(decision.stream)
                                val added = manager.enqueue(
                                    target.bookUrl,
                                    chapter.index,
                                    decision.stream,
                                    headers,
                                )
                                EiLog.event(
                                    "video",
                                    "enqueue-result",
                                    "chapter" to chapter.index,
                                    "added" to added,
                                )
                                if (added) queued++
                            }
                        }
                    }
                    EiLog.event(
                        "video",
                        "enqueue-ui-done",
                        "queued" to queued,
                        "needsSource" to needsSource,
                    )
                    val message = when {
                        needsSource ->
                            resources.getString(R.string.book_dl_video_source_needed)
                        queued == 0 && videoPausedAll ->
                            resources.getString(R.string.book_dl_video_paused)
                        else -> resources.getString(R.string.book_dl_queued_fmt, queued)
                    }
                    bookToast(context, message)
                } finally {
                    onDone?.invoke()
                }
            }
        }
    }

    fun applyVideoDownloadAction(index: Int, action: VideoDownloadAction) {
        val manager = videoDownloads ?: return
        val item = videoDownloadsByIndex[index] ?: return
        ioScope.launch {
            when (action) {
                VideoDownloadAction.Pause -> manager.pause(item.bookUrl, item.chapterIndex)
                VideoDownloadAction.Resume -> manager.resume(item.bookUrl, item.chapterIndex)
                VideoDownloadAction.Cancel -> manager.cancel(item.bookUrl, item.chapterIndex)
            }
        }
    }

    fun stopDownloadsNow() {
        if (isVideoBook) {
            videoDownloadsByIndex.values
                .filter {
                    it.state == VideoDownloadState.Queued ||
                        it.state == VideoDownloadState.Downloading ||
                        it.state == VideoDownloadState.Paused
                }
                .forEach { item ->
                    applyVideoDownloadAction(item.chapterIndex, VideoDownloadAction.Cancel)
                }
        } else {
            val id = resolvedDownloadBookId ?: downloadBookId
            if (id != null) {
                ioScope.launch { downloadEngine?.cancelNow(id) }
            }
        }
    }

    fun resumeVideoDownloads() {
        val manager = videoDownloads ?: return
        ioScope.launch {
            if (videoPausedAll) manager.resumeAll() else manager.resumeBook(bookUrl)
        }
    }

    fun deleteDownloadsNow(indexes: Set<Int>, onDone: (() -> Unit)?) {
        if (isVideoBook) {
            val manager = videoDownloads
            when {
                manager == null -> bookToast(
                    context,
                    resources.getString(R.string.book_download_unavailable),
                )
                indexes.isEmpty() -> bookToast(
                    context,
                    resources.getString(R.string.book_dl_no_downloads_selected),
                )
                else -> ioScope.launch {
                    manager.removeChapters(bookUrl, indexes)
                    bookToast(
                        context,
                        resources.getString(R.string.book_download_deleted_fmt, indexes.size),
                    )
                    onDone?.invoke()
                }
            }
            return
        }
        val engine = downloadEngine
        when {
            engine == null -> bookToast(
                context,
                resources.getString(R.string.book_download_unavailable),
            )
            indexes.isEmpty() -> bookToast(
                context,
                resources.getString(R.string.book_dl_no_downloads_selected),
            )
            else -> ioScope.launch {
                val result = try {
                    engine.deleteChaptersNow(bookUrl, indexes)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    EiLog.w("book", "Delete downloads failed", e)
                    null
                }
                // Reload even on failure: partial deletes invalidate the
                // cached chapter status, so old flags must not linger.
                reloadChapters()
                when (chapterDeleteOutcome(result?.deleted, result?.failed ?: 0)) {
                    ChapterDeleteOutcome.Success -> {
                        chapterDeleteFailure = null
                        bookToast(
                            context,
                            resources.getString(
                                R.string.book_download_deleted_fmt,
                                result?.deleted ?: 0,
                            ),
                        )
                        onDone?.invoke()
                    }
                    ChapterDeleteOutcome.Failed -> {
                        chapterDeleteFailure = ChapterDeleteFailure(
                            message = resources.getString(
                                R.string.book_delete_downloads_failed,
                            ),
                            retry = { deleteDownloadsNow(indexes, onDone) },
                        )
                    }
                    ChapterDeleteOutcome.Nothing -> bookToast(
                        context,
                        resources.getString(R.string.book_dl_no_downloads_selected),
                    )
                }
            }
        }
    }

    fun deleteTranslationsNow(indexes: Set<Int>, onDone: (() -> Unit)?) {
        val urls = book?.chapters.orEmpty()
            .filter { it.index in indexes }
            .map { it.url ?: chapterKey(bookUrl, it.index) }
        ioScope.launch {
            if (mangaBook) {
                // Manga keeps only lettered page artifacts, not text rows: clear them
                // and drop the badge instead of asking the novel translation store.
                val chapters = book?.chapters.orEmpty().filter { it.index in indexes }
                chapters.forEach { chapter ->
                    MangaFeature.clearChapter(
                        context,
                        bookUrl,
                        chapter.index,
                        chapter.url ?: chapterKey(bookUrl, chapter.index),
                    )
                }
                EiLog.event(
                    "book",
                    "delete-manga-translations",
                    "book" to EiLog.idHash(bookUrl),
                    "chapters" to chapters.size,
                )
                bookToast(
                    context,
                    resources.getString(
                        R.string.book_chapters_translations_deleted_fmt,
                        chapters.size,
                    ),
                )
                onDone?.invoke()
                return@launch
            }
            provider.ensureHistoryBook(bookUrl)
            val removed = try {
                provider.deleteChapterTranslations(bookUrl, indexes)
            } catch (e: CancellationException) {
                // Nothing was removed: drop only volatile reader state that
                // may still point at the old text and re-read what persisted.
                withContext(NonCancellable) { reloadChapters() }
                throw e
            } catch (e: Exception) {
                EiLog.w("book", "Delete translations failed", e)
                null
            }
            // The reader cache may only be dropped once the database actually
            // forgot these chapters.
            if (removed != null) readerGraph.translations.forget(urls)
            EiLog.event(
                "book",
                "delete-translations",
                "book" to EiLog.idHash(bookUrl),
                "chapters" to indexes.size,
                "removed" to (removed ?: 0),
            )
            reloadChapters()
            when (chapterDeleteOutcome(removed)) {
                ChapterDeleteOutcome.Success -> {
                    chapterDeleteFailure = null
                    bookToast(
                        context,
                        resources.getString(
                            R.string.book_chapters_translations_deleted_fmt,
                            removed ?: 0,
                        ),
                    )
                    onDone?.invoke()
                }
                ChapterDeleteOutcome.Failed -> {
                    chapterDeleteFailure = ChapterDeleteFailure(
                        message = resources.getString(
                            R.string.book_delete_translations_failed,
                        ),
                        retry = { deleteTranslationsNow(indexes, onDone) },
                    )
                }
                ChapterDeleteOutcome.Nothing -> bookToast(
                    context,
                    resources.getString(R.string.book_sel_no_translations_selected),
                )
            }
        }
    }

    // FULL scope: title, synopsis and chapter titles arrive from the shared
    // metadata controller; the page itself keeps the originals.
    val metadata by readerGraph.metadataTranslations.state.collectAsState()
    val metadataConfig = metadataConfigFor(bookUrl)
    // The synopsis has its own lane: standard scope translates chapters only,
    // but the About card can still ask for the description on demand.
    val descriptionConfig = descriptionConfigFor(bookUrl)
    LaunchedEffect(current?.bookUrl, metadataConfig, descriptionConfig) {
        val loaded = current ?: return@LaunchedEffect
        val config = descriptionConfig ?: return@LaunchedEffect
        // FULL already hydrates the same row; a standard scope would otherwise
        // show the original synopsis even when a translation is on disk.
        if (metadataConfig != null) return@LaunchedEffect
        readerGraph.metadataTranslations.hydrate(loaded.bookUrl, config)
    }
    // Wait for the chapter list: submitting an empty list here would stick
    // until an unrelated metadata change, so chapter titles stay untranslated.
    LaunchedEffect(current, metadataConfig, chaptersLoading, translationPresentation.chapterTitles) {
        if (chaptersLoading) return@LaunchedEffect
        val loaded = current ?: return@LaunchedEffect
        val config = metadataConfig ?: return@LaunchedEffect
        readerGraph.metadataTranslations.hydrate(loaded.bookUrl, config)
        readerGraph.metadataTranslations.submitBook(
            BookMetadataJob(
                bookUrl = loaded.bookUrl,
                title = loaded.title,
                description = loaded.description,
                chapters = loaded.chapters.map { it.index to it.title },
                config = config,
                includeChapterTitles = translationPresentation.chapterTitles,
                status = loaded.status,
                genres = loaded.genres,
            ),
        )
    }
    val metadataEntry = metadata[bookUrl]?.takeIf { it.config == metadataConfig }
    val descriptionEntry = metadata[bookUrl]?.takeIf { it.config == descriptionConfig }
    val imeBottom = LocalImeBottom.current
    LazyColumn(
        state = if (current == null) loadingListState else pageListState,
        modifier = Modifier.fillMaxSize(),
        // The book page keeps a compact 8dp edge and gap rhythm so Chapters stays above the fold.
        verticalArrangement = Arrangement.spacedBy(EiSize.Gap),
        contentPadding = PaddingValues(
            start = EiSize.ScreenPad,
            end = EiSize.ScreenPad,
            top = contentPadding.calculateTopPadding() + EiSpace.S,
            bottom = contentPadding.calculateBottomPadding() + BottomClearance +
                if (searchFocused) imeBottom else 0.dp,
        ),
    ) {
        if (current == null) {
            item {
                val failure = loadFailure
                if (failure != null) {
                    val report = buildPluginErrorReport(
                        error = failure,
                        sourceId = PluginBookIndex.sourceForBook(bookUrl),
                        sourceName = book?.source,
                        operation = "details",
                        identity = bookUrl,
                    )
                    val solve = onSolveCf
                    val challengeUrl = report.cfUrl
                    PluginErrorState(
                        title = report.title ?: stringResource(R.string.book_load_failed),
                        message = report.message
                            ?: stringResource(R.string.book_load_failed_desc),
                        detailText = report.detailText,
                        reportText = report.reportText,
                        authUrl = report.authUrl,
                        authLabel = report.text.authHostPath,
                        onRetry = {
                            loadFailure = null
                            retryTick++
                        },
                        onOpenAuth = { url -> onOpenWebView(url, "") },
                        onSolveCf = if (solve != null && challengeUrl != null) {
                            {
                                ioScope.launch {
                                    if (solve(challengeUrl)) {
                                        loadFailure = null
                                        retryTick++
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    )
                } else if (loadError != null) {
                    BookErrorCard(
                        message = loadError,
                        onRetry = { retryTick++ },
                    )
                } else {
                    BookSkeleton()
                }
            }
        } else {
            item {
                AnnounceCard(
                    book = current,
                    title = metadataEntry?.title ?: current.title,
                    // Only a translation of the status currently on screen.
                    translatedStatus = metadataEntry?.translatedStatus?.takeIf {
                        metadataEntry.translatedStatusSource == current.status?.trim()
                    },
                    // Only genre chips translated from the list currently on
                    // screen; a changed source falls back to the originals.
                    genres = metadataEntry
                        ?.takeIf { it.translatedGenresSource == normalizedGenres(current.genres) }
                        ?.genres
                        ?.takeIf { it.isNotEmpty() }
                        ?: current.genres,
                    shelves = shelves,
                    shelvesLoading = shelvesLoading,
                    onShelfClick = { shelfSheetOpen = true },
                    onOpenSearch = { onOpenSearch(current.title) },
                    onCoverRetry = retryCover,
                    onOpenSource = { sourcePanelOpen = true },
                    onToggleLibrary = {
                        if (current.inLibrary &&
                            membershipRemoveNeedsConfirm(current, readyTranslationCount)
                        ) {
                            removeConfirmOpen = true
                        } else {
                            requestMembership(!current.inLibrary)
                        }
                    },
                    membershipPending = membershipPending,
                    // A catalogue entry has no shelf and no membership write:
                    // its only action is the one the feed advertises.
                    catalogEntry = catalogEntry,
                    onOpenCatalog = { current.originCatalogUrl?.let(onOpenCatalog) },
                    hasCustomCover = hasCustomCover,
                    onChangeCover = {
                        coverPickerLauncher.launch(arrayOf("image/*"))
                    },
                    onResetCover = onResetCover,
                    onReloadChapters = {
                        refreshChapters(forceFull = true)
                    },
                )
            }
            coverFailure?.let { report ->
                item(key = "cover-error") {
                    PluginErrorState(
                        title = report.title ?: stringResource(R.string.book_cover_failed),
                        message = report.message.orEmpty(),
                        detailText = report.detailText,
                        reportText = report.reportText,
                        authUrl = report.authUrl,
                        authLabel = report.text.authHostPath,
                        onRetry = {
                            ioScope.launch {
                                retryCover()?.let { fresh ->
                                    book = book?.copy(coverUrl = fresh)
                                }
                            }
                        },
                        onOpenAuth = { url -> onOpenWebView(url, "") },
                    )
                }
            }
            // Statistics, shelf, chapters and downloads all describe a library
            // row: a catalogue entry has none of them.
            if (!catalogEntry) {
                item {
                    StatStrip(
                        book = current,
                        chaptersLoading = chaptersLoading,
                        downloadedOverride = if (isVideoBook) videoCompletedCount else null,
                    )
                }
            }
            item {
                val opdsAction = current.action
                if (opdsAction != null && !(isAudioBook && current.inLibrary)) {
                    OpdsActions(
                        action = opdsAction,
                        options = opdsOptions,
                        selected = opdsSelected,
                        adding = opdsAdding,
                        onSelect = { option -> opdsOptionKey = option.key },
                        onAdd = ::addOpdsBook,
                        onOpenLibrary = { current.libraryBookKey?.let(onOpenBook) },
                        onOpenCatalog = { current.originCatalogUrl?.let(onOpenCatalog) },
                        onCancel = { opdsAddJob?.cancel() },
                    )
                    return@item
                }
                // The CTA label must use the same saved position as the tap.
                // `book.continueChapter` is null until chapters/progress
                // settle, so a saved index is the source of truth here.
                val savedIndex = savedContinue
                val continueChapter = current.continueChapter
                val continueIndex = savedIndex ?: continueChapter?.index
                val continueTitle = continueChapterTitle(
                    savedIndex = savedIndex,
                    continueChapter = continueChapter,
                    chapters = current.chapters,
                    translatedTitles = if (translationPresentation.chapterTitles) {
                        metadataEntry?.chapterTitles.orEmpty()
                    } else {
                        emptyMap()
                    },
                )
                ActionRow(
                    book = current,
                    continueIndexOverride = continueIndex,
                    continueTitleOverride = continueTitle,
                    hasSavedProgress = hasSavedProgress,
                    chaptersLoading = chaptersLoading || !savedLoaded,
                    // No stored rows plus a typed failure is not a real
                    // "No chapters" answer: the CTA names the failure instead.
                    chaptersFailed = chaptersFailure != null && current.chapters.isEmpty(),
                    continueTitle = continueTitle,
                    downloadEnabled = if (isVideoBook) {
                        videoDownloads != null && videoRepository != null
                    } else {
                        downloadEngine != null
                    },
                    showDownload = !isAudioBook,
                    showTools = !isAudioBook,
                    downloadRunning = downloadActive,
                    downloadQueued = downloadQueued,
                    downloadPercent = downloadProgress,
                    onStopDownload = { stopDownloadsConfirm = true },
                    showSource = !current.bookUrl.startsWith("local") &&
                        current.sourceUrl.isNotBlank(),
                    // ToolsSection always paints Migrate, even when disabled: text books show
                    // translator/export/regex + migrate, manga adds the translator in the manga
                    // build (export + migrate otherwise), video shows source + migrate.
                    toolCount = when {
                        isVideoBook -> 2
                        mangaBook && MangaFeature.available(context) -> 3
                        mangaBook -> 2
                        else -> 6
                    },
                    toolsExpanded = toolsExpanded,
                    onContinue = {
                        // Same stored target as the label: one resolver result,
                        // never a second lookup that can disagree with it.
                        val target = savedContinue ?: current.continueChapter?.index
                        if (target != null) {
                            if (isVideoBook) {
                                onOpenVideo(bookUrl, target)
                            } else {
                                onOpenReader(bookUrl, target, true)
                            }
                        }
                    },
                    onOpenDownloadPanel = { downloadPanelOpen = true },
                    onOpenSourcePanel = { sourcePanelOpen = true },
                    onToggleTools = { toolsExpanded = !toolsExpanded },
                )
            }
            if (!catalogEntry && downloadQueueState != null && downloadBookId != null) {
                item {
                    DownloadQueueNotice(
                        state = downloadQueueState,
                        error = downloadQueueError,
                        progress = downloadProgress,
                        sourceUrl = current.sourceUrl,
                        onOpenSource = { onOpenWebView(current.sourceUrl, current.source) },
                        onRetry = { downloadEngine?.retry(downloadBookId) },
                        onPause = { downloadEngine?.pause(downloadBookId) },
                        onResume = { downloadEngine?.resume(downloadBookId) },
                        onCancel = { downloadEngine?.cancel(downloadBookId) },
                    )
                }
            }
            // A paused queue is state, not a toast: Resume stays on the page
            // after the notification is gone or the process was restarted.
            if (isVideoBook && (videoPausedAll || videoPausedCount > 0)) {
                item {
                    VideoDownloadPausedNotice(onResume = ::resumeVideoDownloads)
                }
            }
            if (toolsExpanded && !catalogEntry && !isAudioBook) {
                item {
                    ToolsSection(
                        translatorOn = AppSettings.novelTranslation[current.bookUrl]?.enabled == true,
                        regexCount = AppSettings.novelRegexRules[current.bookUrl]
                            .orEmpty()
                            .count { it.enabled },
                        epubChapters = downloadedCount,
                        epubEnabled = exporter != null && !exportBusy && downloadedCount > 0,
                        epubBusy = epubExporting,
                        epubProgress = epubProgressLabel,
                        manga = mangaBook,
                        video = isVideoBook,
                        cbzChapters = downloadedCount,
                        cbzEnabled = cbzExporter != null && !exportBusy && !isLocalBook,
                        cbzBusy = cbzExporting,
                        cbzProgress = cbzProgressLabel,
                        migrateEnabled = migration != null && current.inLibrary &&
                            !current.bookUrl.startsWith("local"),
                        translateAllActive = current.bookUrl in wholeBookActive,
                        translateAllEnabled = translationConfigured,
                        onTranslateAll = {
                            val app = context.applicationContext
                                as dev.eireader.app.EiApp
                            if (current.bookUrl in wholeBookActive) {
                                app.stopWholeBookTranslation(current.bookUrl)
                                bookToast(
                                    context,
                                    resources.getString(R.string.book_translate_all_stopped),
                                )
                            } else {
                                app.startWholeBookTranslation(current.bookUrl)
                                bookToast(
                                    context,
                                    resources.getString(R.string.book_translate_all_started),
                                )
                            }
                        },
                        onGlossaryCheck = {
                            glossaryCheckOpen = true
                            glossaryCheck = null
                            ioScope.launch {
                                val app = context.applicationContext
                                    as dev.eireader.app.EiApp
                                glossaryCheck = app.glossaryCheck(current.bookUrl)
                            }
                        },
                        glossaryTerms = glossaryTermCount,
                        onOpenGlossary = {
                            onOpenGlossary(current.bookUrl, current.title, translationMode?.source)
                        },
                        onTranslator = { translatorSheetOpen = true },
                        onEpub = { if (!exportBusy) epubSheetOpen = true },
                        onCbz = { if (!exportBusy) cbzSheetOpen = true },
                        onVideoSource = { videoSourceSheetOpen = true },
                        onRegex = { onOpenRegex(bookUrl) },
                        onMigrate = { migrationSheetOpen = true },
                    )
                }
            }
            if (current.action == BookActionKind.OpenCatalog) {
                // The catalogue only lists the entry: there is nothing to
                // describe, and the catalogue itself is one tap away.
                item(key = "opds-no-details") {
                    Text(
                        text = stringResource(R.string.opds_no_details),
                        style = EiCardType.Meta,
                        color = LocalEiExtraColors.current.muted,
                    )
                }
            } else {
                item {
                    AboutSection(
                        description = current.description,
                        translated = descriptionEntry?.description,
                        translating = descriptionEntry?.status ==
                            MetadataTranslationStatus.Loading,
                        onTranslate = descriptionConfig?.let { config ->
                            {
                                readerGraph.metadataTranslations.submitDescription(
                                    current.bookUrl,
                                    current.description,
                                    config,
                                )
                            }
                        },
                    )
                }
            }
            if (!catalogEntry) chaptersFailure?.let { report ->
                item(key = "chapters-error") {
                    val solve = onSolveCf
                    val challengeUrl = report.cfUrl
                    PluginErrorState(
                        title = report.title
                            ?: stringResource(R.string.book_chapters_refresh_failed),
                        message = report.message
                            ?: stringResource(R.string.book_chapters_refresh_failed_desc),
                        detailText = report.detailText,
                        reportText = report.reportText,
                        authUrl = report.authUrl,
                        authLabel = report.text.authHostPath,
                        // A chapters retry must not re-fetch metadata: that
                        // is a separate request and a second chance to meet the
                        // same challenge before the list even starts.
                        onRetry = { refreshChapters(forceFull = true, metadata = false) },
                        onOpenAuth = { url -> onOpenWebView(url, "") },
                        onSolveCf = if (solve != null && challengeUrl != null) {
                            {
                                ioScope.launch {
                                    if (solve(challengeUrl)) {
                                        refreshChapters(forceFull = true, metadata = false)
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
            if (!catalogEntry) item {
                if (chaptersLoading && current.chapters.isEmpty()) {
                    val progress = chapterListProgress?.takeIf {
                        it.bookUrl == current.bookUrl || it.bookUrl == bookUrl
                    }
                    Column {
                        if (progress != null) {
                            Text(
                                text = stringResource(
                                    R.string.book_chapters_pages_fmt,
                                    progress.fetchedPages,
                                    progress.totalPages,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalEiExtraColors.current.muted,
                            )
                        }
                        ChaptersSkeleton()
                    }
                } else if (showChaptersSection(current.chapters, chaptersFailure)) {
                    ChaptersSection(
                        book = current,
                        newestFirst = newestFirst,
                        refreshing = chaptersRefreshing,
                        onRefresh = { refreshChapters() },
                        newCount = current.chapters.count { it.index in newChapters },
                        onToggleOrder = {
                            newestFirst = !newestFirst
                            AppSettings.setBookChapterOrder(bookUrl, newestFirst)
                        },
                        content = {
                        chapterDeleteFailure?.let { failure ->
                            ChapterDeleteErrorNotice(
                                message = failure.message,
                                onRetry = failure.retry,
                                onDismiss = { chapterDeleteFailure = null },
                            )
                            Spacer(modifier = Modifier.height(EiSpace.S))
                        }
                        ChapterBrowser(
                            book = current,
                            listState = chapterListState,
                            pageListState = pageListState,
                            searchFocused = searchFocused,
                            onSearchFocusChanged = { searchFocused = it },
                            translatedTitles = if (translationPresentation.chapterTitles) {
                                metadataEntry?.chapterTitles.orEmpty()
                            } else {
                                emptyMap()
                            },
                            newestFirst = newestFirst,
                            bulkBusy = bulkBusy,
                            isVideoBook = isVideoBook,
                            videoDownloads = videoDownloadsByIndex,
                            newChapters = newChapters,
                            onVideoDownloadAction = ::applyVideoDownloadAction,
                            downloadRunning = downloadActive,
                            downloadQueued = downloadQueued,
                            downloadPercent = downloadProgress,
                            onStopDownload = { stopDownloadsConfirm = true },
                            onOpenChapter = { index ->
                                if (current.contentType == ContentType.Video ||
                                    current.contentType == ContentType.Audio
                                ) {
                                    onOpenVideo(bookUrl, index)
                                } else {
                                    // Opening the saved chapter resumes its saved
                                    // offset; any other row starts at the top.
                                    onOpenReader(
                                        current.bookUrl,
                                        index,
                                        index == savedChapterIndex,
                                    )
                                }
                            },
                            onDownloadNext100 = {
                                if (isVideoBook) {
                                    EiLog.event(
                                        "video",
                                        "download-tap-100",
                                        "chapters" to current.chapters.size,
                                    )
                                    enqueueVideoChapters(
                                        current.chapters.map { it.index }.toSet(),
                                    )
                                    return@ChapterBrowser
                                }
                                val engine = downloadEngine
                                if (engine == null) {
                                    bookToast(
                                        context,
                                        resources.getString(R.string.book_download_unavailable),
                                    )
                                } else {
                                    ioScope.launch {
                                        resolvedDownloadBookId = ensureDownloadBook(provider, engine, current.bookUrl)
                                        if (resolvedDownloadBookId == null) {
                                            bookToast(
                                                context,
                                                resources.getString(R.string.book_dl_book_unavailable),
                                            )
                                            return@launch
                                        }
                                        val result = engine.enqueueNext100Now(
                                            current.bookUrl,
                                            translationConfigured,
                                        )
                                        bookToast(context, enqueueMessage(context, result))
                                        reloadChapters()
                                    }
                                }
                            },
                            onSelectChapters = { selectSheetOpen = true },
                            downloadAvailable = if (isVideoBook) {
                                videoDownloads != null && videoRepository != null
                            } else if (isAudioBook) {
                                false
                            } else {
                                downloadEngine != null
                            },
                            showDownload = !isAudioBook,
                            translationStates = translationStates,
                            translationConfigured = translationConfigured,
                            onTranslate = { indexes, onDone ->
                                if (mangaBook) {
                                    EiLog.event("manga", "chapter-submit", "chapters" to indexes.size)
                                    indexes.forEach { index ->
                                        val chapterUrl = book?.chapters
                                            ?.firstOrNull { it.index == index }?.url
                                            ?: chapterKey(current.bookUrl, index)
                                        MangaFeature.translateChapter(context, current.bookUrl, index, chapterUrl)
                                    }
                                    onDone()
                                } else if (bulkBusy == null) {
                                    bulkBusy = BulkAction.Translate
                                    ioScope.launch {
                                        try {
                                            val result = bulkTranslator.translate(
                                                current.bookUrl,
                                                indexes,
                                            )
                                            EiLog.event(
                                                "translation",
                                                "bulk-submit",
                                                "book" to EiLog.idHash(current.bookUrl),
                                                "chapters" to indexes.size,
                                                "configured" to result.configured,
                                                "enqueued" to result.enqueued,
                                                "already" to result.alreadyCurrent,
                                            )
                                            val message = when {
                                                !result.configured ->
                                                    resources.getString(R.string.book_translate_not_configured)
                                                result.enqueued > 0 -> resources.getString(
                                                    R.string.book_chapters_translating_fmt,
                                                    result.enqueued,
                                                )
                                                result.alreadyCurrent > 0 -> resources.getString(
                                                    R.string.book_chapters_translation_current_fmt,
                                                    result.alreadyCurrent,
                                                )
                                                else -> resources.getString(
                                                    R.string.book_chapters_translation_no_text,
                                                )
                                            }
                                            bookToast(context, message)
                                        } finally {
                                            bulkBusy = null
                                            onDone()
                                        }
                                    }
                                }
                            },
                            onMarkRead = { indexes, read, onDone ->
                                ioScope.launch {
                                    provider.ensureHistoryBook(current.bookUrl)
                                    provider.markChaptersRead(current.bookUrl, indexes, read)
                                    // Stats/Continue/last-read live on the book
                                    // object, not the chapter list: reload both.
                                    reload()
                                    reloadChapters()
                                    bookToast(
                                        context,
                                        resources.getString(
                                            if (read) {
                                                R.string.book_chapters_marked_read_fmt
                                            } else {
                                                R.string.book_chapters_marked_unread_fmt
                                            },
                                            indexes.size,
                                        ),
                                    )
                                    onDone()
                                }
                            },
                            onDeleteTranslations = { indexes, onDone ->
                                pendingTranslationDelete = indexes
                                pendingTranslationDeleteDone = onDone
                            },
                            onDownloadSelected = { indexes ->
                                if (isVideoBook) {
                                    if (bulkBusy == null) {
                                        bulkBusy = BulkAction.Download
                                        enqueueVideoChapters(indexes) { bulkBusy = null }
                                    }
                                    return@ChapterBrowser
                                }
                                val engine = downloadEngine
                                if (bulkBusy != null) {
                                    // Pass already running; the bar is disabled.
                                } else if (engine == null) {
                                    bookToast(
                                        context,
                                        resources.getString(R.string.book_download_unavailable),
                                    )
                                } else {
                                    bulkBusy = BulkAction.Download
                                    ioScope.launch {
                                        try {
                                            resolvedDownloadBookId = ensureDownloadBook(provider, engine, current.bookUrl)
                                            if (resolvedDownloadBookId == null) {
                                                bookToast(
                                                    context,
                                                    resources.getString(R.string.book_dl_book_unavailable),
                                                )
                                                return@launch
                                            }
                                            val result = engine.enqueueNow(
                                                current.bookUrl,
                                                indexes,
                                                translationConfigured,
                                            )
                                            bookToast(context, enqueueMessage(context, result))
                                            reloadChapters()
                                        } finally {
                                            bulkBusy = null
                                        }
                                    }
                                }
                            },
                            onDeleteDownloads = { indexes, onDone ->
                                deleteDownloadsNow(indexes, onDone)
                            },
                            onRetryTranslation = { index ->
                                if (mangaBook) {
                                    val chapterUrl = current.chapters
                                        .firstOrNull { it.index == index }?.url
                                        ?: chapterKey(current.bookUrl, index)
                                    MangaFeature.translateChapter(
                                        context,
                                        current.bookUrl,
                                        index,
                                        chapterUrl,
                                    )
                                } else ioScope.launch {
                                    val result = bulkTranslator.translate(
                                        current.bookUrl,
                                        listOf(index),
                                    )
                                    if (!result.configured) {
                                        bookToast(
                                            context,
                                            resources.getString(
                                                R.string.book_translate_not_configured,
                                            ),
                                        )
                                    }
                                }
                            },
                        )
                        },
                    )
                }
            }
        }
    }

    if (current != null) {
        fun launchDownload(indexes: Set<Int>?, nextCount: Int? = null) {
            EiLog.event(
                "video",
                "download-tap",
                "video" to isVideoBook,
                "busy" to downloadAllBusy,
                "chapters" to (indexes?.size ?: -1),
                "next" to (nextCount ?: -1),
                "running" to videoDownloadsByIndex.values.count {
                    it.state == VideoDownloadState.Downloading
                },
                "queued" to videoDownloadsByIndex.values.count {
                    it.state == VideoDownloadState.Queued
                },
            )
            if (downloadAllBusy) return
            if (isVideoBook) {
                val pending = current.chapters.asSequence()
                    .filter { !it.isRead }
                    .filter { chapter ->
                        val state = videoDownloadsByIndex[chapter.index]?.state
                        state != VideoDownloadState.Completed &&
                            state != VideoDownloadState.Queued &&
                            state != VideoDownloadState.Downloading &&
                            state != VideoDownloadState.Paused
                    }
                    .map { it.index }
                    .toSet()
                val target = when {
                    indexes != null -> indexes.intersect(pending)
                    nextCount != null -> pending.toList().take(nextCount).toSet()
                    else -> pending
                }
                if (target.isEmpty()) {
                    bookToast(context, resources.getString(R.string.book_dl_nothing_new))
                    return
                }
                downloadAllBusy = true
                enqueueVideoChapters(target) { downloadAllBusy = false }
                return
            }
            val engine = downloadEngine
            if (engine == null) {
                bookToast(context, resources.getString(R.string.book_download_unavailable))
            } else {
                ioScope.launch {
                    downloadAllBusy = true
                    try {
                        resolvedDownloadBookId = ensureDownloadBook(provider, engine, current.bookUrl)
                        if (resolvedDownloadBookId == null) {
                            bookToast(
                                context,
                                resources.getString(R.string.book_dl_book_unavailable),
                            )
                            return@launch
                        }
                        val result = if (nextCount != null) {
                            engine.enqueueNextNow(
                                current.bookUrl,
                                nextCount,
                                translationConfigured,
                                fromIndex = savedChapterIndex ?: 0,
                            )
                        } else {
                            engine.enqueueNow(
                                current.bookUrl,
                                indexes,
                                translationConfigured,
                            )
                        }
                        EiLog.event(
                            "downloads",
                            "enqueue",
                            "book" to EiLog.idHash(current.bookUrl),
                            "queued" to result.queued,
                            "skipped" to result.skipped,
                            "unknown" to result.unknown,
                            "translate" to result.translationRequested,
                            "adopted" to result.adopted,
                            "cached" to result.cached,
                        )
                        bookToast(context, enqueueMessage(context, result))
                        reloadChapters()
                    } finally {
                        downloadAllBusy = false
                    }
                }
            }
        }

        // A failed add is not a toast: the reason and Retry stay on the page
        // and the chosen format is still there to retry with.
        opdsAddFailure?.let { failure ->
            AppBottomSheet(
                title = stringResource(R.string.opds_open_failed),
                description = current.title,
                onClose = { opdsAddFailure = null },
                closeLabel = stringResource(R.string.st_cancel),
            ) {
                PluginErrorState(
                    title = "",
                    message = opdsFailureText(failure, R.string.opds_open_failed),
                    onRetry = {
                        opdsAddFailure = null
                        addOpdsBook()
                    },
                )
            }
        }
        if (sourcePanelOpen) {
            SourcePanel(
                book = current,
                onClose = { sourcePanelOpen = false },
                onOpenWebView = onOpenWebView,
            )
        }
        if (downloadPanelOpen) {
            DownloadPanel(
                busy = downloadAllBusy,
                onClose = { downloadPanelOpen = false },
                onNext = { count ->
                    downloadPanelOpen = false
                    launchDownload(indexes = null, nextCount = count)
                },
                onAllUnread = {
                    downloadPanelOpen = false
                    launchDownload(
                        current.chapters
                            .filter { !it.isRead }
                            .map { it.index }
                            .toSet(),
                    )
                },
            )
        }
        if (shelfSheetOpen) {
            ShelfMoveSheet(
                shelves = shelves,
                currentId = current.shelfId,
                onSelect = { shelf ->
                    shelfSheetOpen = false
                    ioScope.launch {
                        provider.moveShelf(current.bookUrl, shelf.id)
                        shelves = runCatching { libraryProvider?.shelves().orEmpty() }
                            .getOrDefault(emptyList())
                        reload()
                        bookToast(
                            context,
                            resources.getString(R.string.book_moved_fmt, shelfLabel(shelf, resources)),
                        )
                    }
                },
                onClose = { shelfSheetOpen = false },
            )
        }
        if (translatorSheetOpen) {
            TranslatorSheet(
                bookUrl = current.bookUrl,
                bookTitle = current.title,
                onClose = { translatorSheetOpen = false },
                manga = mangaBook,
                detectSource = {
                    val index = book?.chapters?.firstOrNull()?.index
                    if (index == null) {
                        null
                    } else {
                        val document = readerGraph.repository
                            .documentForTranslation(current.bookUrl, index)
                        document?.blocks
                            ?.asSequence()
                            ?.filter {
                                it.kind == BlockKind.Heading || it.kind == BlockKind.Paragraph
                            }
                            ?.joinToString("\n") { it.original }
                            ?.let(::detectSourceLanguage)
                    }
                },
            )
        }
        if (glossaryCheckOpen) {
            GlossaryCheckSheet(
                result = glossaryCheck,
                canRetranslate = translationConfigured,
                onRetranslate = {
                    val indexes = glossaryCheck?.stale.orEmpty().map { it.index }
                    glossaryCheckOpen = false
                    ioScope.launch {
                        val result = bulkTranslator.translate(current.bookUrl, indexes, force = true)
                        if (result.configured) {
                            bookToast(
                                context,
                                resources.getString(
                                    R.string.book_chapters_translating_fmt,
                                    result.enqueued,
                                ),
                            )
                        } else {
                            bookToast(
                                context,
                                resources.getString(R.string.book_translate_not_configured),
                            )
                        }
                    }
                },
                onClose = { glossaryCheckOpen = false },
            )
        }
        if (videoSourceSheetOpen) {
            VideoVariantSheet(
                streams = videoSourceStreams,
                selectedStreamIndex = initialVideoStreamIndex(
                    videoSourceStreams,
                    AppSettings.videoVariantForBook(bookUrl),
                ),
                probeStatuses = videoSourceStatuses,
                checking = videoSourceProbing > 0,
                deadDisabled = true,
                onRefresh = { videoSourceRefresh++ },
                onSelect = { index ->
                    videoSourceStreams.getOrNull(index)?.let { stream ->
                        AppSettings.setVideoVariantForBook(
                            bookUrl,
                            videoVariantKey(stream),
                        )
                    }
                    videoSourceSheetOpen = false
                },
                onClose = { videoSourceSheetOpen = false },
            )
        }
        if (epubSheetOpen) {
            EpubSheet(
                onClose = { epubSheetOpen = false },
                onRun = { mode ->
                    epubSheetOpen = false
                    epubModeName = mode.name
                    if (exporter == null) {
                        bookToast(context, resources.getString(R.string.tool_epub_unavailable))
                    } else if (!exportBusy) {
                        // The tag keeps the Original/Translated/Bilingual exports
                        // of the same book apart. Translated/Bilingual tag with
                        // the target language, Original with the source language;
                        // the tag is dropped when no language is known.
                        val languageCode = if (mode != EpubTranslationMode.Original) {
                            translationMode?.target
                        } else {
                            languageTag(current.originLanguage)
                                ?: languageTag(translationMode?.source)
                        }
                        epubDisplayName =
                            epubDisplayTitle(current.title, languageCode, mode)
                        epubDisplayLanguage = languageCode
                        epubLauncher.launch(
                            epubFileName(current.title, languageCode, mode),
                        )
                    }
                },
            )
        }
        if (cbzSheetOpen) {
            CbzSheet(
                onClose = { cbzSheetOpen = false },
                onRun = { includeTranslation ->
                    cbzSheetOpen = false
                    cbzIncludeTranslation = includeTranslation
                    if (cbzExporter == null) {
                        bookToast(context, resources.getString(R.string.tool_cbz_unavailable))
                    } else if (!exportBusy) {
                        cbzLauncher.launch(null)
                    }
                },
            )
        }
        if (migrationSheetOpen && migration != null) {
            MigrationBookSheet(
                bookUrl = current.bookUrl,
                bookSource = current.source,
                graph = migration,
                onClose = { migrationSheetOpen = false },
                onLibraryChanged = onLibraryChanged,
                onOpenBook = { targetUrl ->
                    migrationSheetOpen = false
                    onOpenBook(targetUrl)
                },
            )
        }
        if (selectSheetOpen) {
            SelectChaptersSheet(
                book = current,
                onClose = { selectSheetOpen = false },
                showDownload = !isAudioBook,
                onApply = { range, action ->
                    selectSheetOpen = false
                    val indexes = range.toSet()
                    val count = indexes.size
                    EiLog.event(
                        "book",
                        "select-range",
                        "book" to EiLog.idHash(current.bookUrl),
                        "from" to range.first,
                        "to" to range.last,
                        "count" to count,
                        "action" to action.name,
                    )
                    when (action) {
                        ChapterRangeAction.MarkRead,
                        ChapterRangeAction.MarkUnread,
                        -> {
                            val read = action == ChapterRangeAction.MarkRead
                            ioScope.launch {
                                provider.ensureHistoryBook(current.bookUrl)
                                provider.markChaptersRead(current.bookUrl, indexes, read)
                                reload()
                                reloadChapters()
                                bookToast(
                                    context,
                                    resources.getString(
                                        if (read) {
                                            R.string.book_chapters_marked_read_fmt
                                        } else {
                                            R.string.book_chapters_marked_unread_fmt
                                        },
                                        count,
                                    ),
                                )
                            }
                        }
                        ChapterRangeAction.Translate -> {
                            if (mangaBook) {
                                EiLog.event("manga", "chapter-submit", "chapters" to count)
                                indexes.forEach { index ->
                                    val chapterUrl = current.chapters
                                        .firstOrNull { it.index == index }?.url
                                        ?: chapterKey(current.bookUrl, index)
                                    MangaFeature.translateChapter(context, current.bookUrl, index, chapterUrl)
                                }
                                return@SelectChaptersSheet
                            }
                            if (bulkBusy != null) return@SelectChaptersSheet
                            bulkBusy = BulkAction.Translate
                            ioScope.launch {
                                try {
                                    val result = bulkTranslator.translate(
                                        current.bookUrl,
                                        indexes,
                                    )
                                    EiLog.event(
                                        "translation",
                                        "bulk-submit",
                                        "book" to EiLog.idHash(current.bookUrl),
                                        "chapters" to indexes.size,
                                        "configured" to result.configured,
                                        "enqueued" to result.enqueued,
                                        "already" to result.alreadyCurrent,
                                    )
                                    val message = when {
                                        !result.configured -> resources.getString(
                                            R.string.book_translate_not_configured,
                                        )
                                        result.enqueued > 0 -> resources.getString(
                                            R.string.book_chapters_translating_fmt,
                                            result.enqueued,
                                        )
                                        result.alreadyCurrent > 0 -> resources.getString(
                                            R.string.book_chapters_translation_current_fmt,
                                            result.alreadyCurrent,
                                        )
                                        else -> resources.getString(
                                            R.string.book_chapters_translation_no_text,
                                        )
                                    }
                                    bookToast(context, message)
                                } finally {
                                    bulkBusy = null
                                }
                            }
                        }
                        ChapterRangeAction.Download -> {
                            if (isVideoBook) {
                                if (bulkBusy == null) {
                                    bulkBusy = BulkAction.Download
                                    enqueueVideoChapters(indexes) { bulkBusy = null }
                                }
                            } else {
                                val engine = downloadEngine
                                when {
                                    bulkBusy != null -> Unit
                                    engine == null -> bookToast(
                                        context,
                                        resources.getString(R.string.book_download_unavailable),
                                    )
                                    else -> {
                                        bulkBusy = BulkAction.Download
                                        ioScope.launch {
                                            try {
                                                resolvedDownloadBookId = ensureDownloadBook(provider, engine, current.bookUrl)
                                                if (resolvedDownloadBookId == null) {
                                                    bookToast(
                                                        context,
                                                        resources.getString(R.string.book_dl_book_unavailable),
                                                    )
                                                    return@launch
                                                }
                                                val result = engine.enqueueNow(
                                                    current.bookUrl,
                                                    indexes,
                                                    translationConfigured,
                                                )
                                                bookToast(context, enqueueMessage(context, result))
                                                reloadChapters()
                                            } finally {
                                                bulkBusy = null
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        ChapterRangeAction.DeleteTranslations -> {
                            pendingTranslationDelete = indexes
                            pendingTranslationDeleteDone = null
                        }
                        ChapterRangeAction.DeleteDownloads -> {
                            deleteDownloadsNow(indexes, null)
                        }
                    }
                },
            )
        }
        pendingTranslationDelete?.let { indexes ->
            DeleteTranslationsSheet(
                count = indexes.size,
                onClose = {
                    pendingTranslationDelete = null
                    pendingTranslationDeleteDone = null
                },
                onConfirm = {
                    val onDone = pendingTranslationDeleteDone
                    pendingTranslationDelete = null
                    pendingTranslationDeleteDone = null
                    deleteTranslationsNow(indexes, onDone)
                },
            )
        }
        if (stopDownloadsConfirm) {
            StopDownloadsSheet(
                onClose = { stopDownloadsConfirm = false },
                onConfirm = {
                    stopDownloadsConfirm = false
                    stopDownloadsNow()
                },
            )
        }
        if (removeConfirmOpen) {
            // One confirmation layer: removing a book deletes its files and
            // translations, so say so before the optimistic membership write.
            EiConfirmDialog(
                title = stringResource(R.string.book_remove_confirm_title),
                message = stringResource(R.string.book_remove_confirm_desc),
                confirmLabel = stringResource(R.string.book_remove_confirm_action),
                cancelLabel = stringResource(R.string.book_sel_cancel),
                onConfirm = {
                    removeConfirmOpen = false
                    requestMembership(false)
                },
                onDismiss = { removeConfirmOpen = false },
            )
        }
    }
}

