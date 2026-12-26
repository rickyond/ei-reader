# Arsitektur

Dokumen ini menjelaskan struktur nyata repo. Jika mengubah alur/startup/DI/batas modul, perbarui file ini di commit yang sama.

## Modul dan dependensi

| Modul | Isi utama | Dependensi utama |
|---|---|---|
| `:app` | `EiApp`, `MainActivity`, `EiShell`, `di/*`, `features/*`, `design/*`, `pdf/*`, `core/*` | `:ui-kit`, `:feature-reader`, `:feature-tts`, `:eireader-core`, `:eireader-data`, `:translator`, `:core-reader-model`, `:core-log`, `:image-loader`, `:manga-translate` (hanya flavor `manga`) |
| `:ui-kit` | Token desain + komponen `Ei*`, `BookCard`, `AppBottomSheet`, `ThemeBackground` | Compose, Coil, Palette |
| `:feature-reader` | Reader UI, paging, state, render teks | `:core-reader-model`, `:core-log`, `:ui-kit`, `:feature-tts` |
| `:feature-tts` | Pemutaran TTS, overlay, session | `:core-reader-model`, `:core-log`, `:ui-kit` |
| `:core-reader-model` | Model dokumen reader murni | kotlinx.serialization |
| `:eireader-core` | Kontrak domain, plugin runtime Lua, storage contract, `Outcome` | Ktor, coroutines, serialization, LuaJ, brotli, snakeyaml, okio |
| `:eireader-data` | Room KMP `eireader.db` (Android + JVM), DAO, skema | Room, sqlite bundled, `:core-reader-model` |
| `:translator` | Provider terjemahan, prompt, chunking/bisect, queue | `:eireader-core`, Ktor, coroutines, serialization |
| `:core-log` | `EiLog` | - |
| `:image-loader` | `ImageLoaderFactory` (Coil) | Coil |
| `:manga-vision`, `:manga-engine`, `:manga-translate` | Visi OCR/engine/terjemahan manga | NCNN/ONNX, hanya flavor `manga` |

Aturan impor dijaga `ArchitectureBoundaryTest`: `:eireader-core`, `:eireader-data`, `:translator`, `:ui-kit`, `:core-log`, `:image-loader`, `:feature-reader`, dan `:feature-tts` tidak boleh impor `dev.eireader.app.*`/`dev.eireader.feature.*` (dengan pengecualian paket warisan yang tercatat di tes); hanya `:core-reader-model` yang wajib bebas impor `android.*`/`androidx.*`. `DependencyBoundaryTest` melarang dependency terlarang di build.

## Lapisan app

- `app/src/main/java/dev/eireader/app/EiApp.kt`: `Application`, singleton graph lazy (`readerGraph`, `pluginGraph`, `translationGraph`, `migrationGraph`, `opdsController`, `libraryRepository`, `coverStore`, `localBookProvider`, `localBookImporter`, `downloadEngine`, `videoDownloadManager`, `bookEpubExporter`, `bookCbzExporter`, dll), startup, settings, backup scheduler.
- `app/src/main/java/dev/eireader/app/di/`: graph per area (`ReaderGraph`, `PluginGraph`, `TranslationGraph`, `MigrationGraph`, `PluginNameCache`, `RepoCatalogStore`).
- `app/src/main/java/dev/eireader/app/shell/EiShell.kt`: satu composable besar untuk header, tab bar, dan `NavHost` semua route.
- `app/src/main/java/dev/eireader/app/features/<area>/{data,domain,ui}`: fitur per area (`book`, `dashboard`, `downloads`, `finder`, `library`, `local`, `manga`, `migration`, `network`, `opds`, `reader`, `settings`, `translation`, `updates`, `video`, `webview`).
- `app/src/main/java/dev/eireader/app/design/`: state UI lokal (`PersistedState`, `ThemeStorage`, `BackgroundPresets`, `RangeSelection`) dan komponen app (`design/components/*`) yang belum/tidak masuk `:ui-kit`.

## Alur startup (v1.2.10)

Urutan aktual di `EiApp.onCreate`:

1. `installStrictMode()` dan set `EiLog.debugEnabled = BuildConfig.DEBUG`.
2. `runBlocking(Dispatchers.IO)`: install `EiFileLogger`, `MangaFeature.installTrace`, `PluginBookIndex.attach`, `ViewStateStore.init`, `presetBgDir`, `settingsStore.load()`.
3. `AppSettings.applyPersisted(initialSettings)` di main; `CrashReporter.install()`; `EiLog.i("app", startupMarker())`.
4. Buat lazy `startupRecovery: Deferred<RestoreApplyResult?>` di `appScope` (IO): `restoreService.recoverInterruptedRestore()`, refresh repo URL bila restore diterapkan, terapkan `recovered.settings` di `Dispatchers.Main.immediate`, `pluginGraph.bootstrap()`, lalu `startSettingsPersistence()`.
5. `runBlocking(Dispatchers.IO)`: hapus `translation-memory.tsv` lama, `TranslationUsageStore.initialize`, `BookTranslationJobs.initialize`.
6. `registerNetworkRetry()`; `appScope.launch`: `startupRecovery.await()`, lalu `BookTranslationJobs.books().forEach(::startWholeBookTranslation)`, `MangaFeature.warmUp`, `readerGraph.warmMangaArtifacts`, lalu langkah-langkah `step(...)` (warm `finderProvider`, `coverStore`/`localBookProvider`/`localBookImporter`, recovery sweeper, repair key buku, default shelves, backfill search index, refresh OPDS catalog, sync scheduler auto-backup/library-update/app-update, backfill cover, rekonsiliasi download, re-arm terjemahan tertunda, ensure plugin libraries).
7. `MainActivity`: baca theme prefs, background library off-main, lalu Compose `probeLibraryDatabase()` di `LaunchedEffect` sebelum `EiShell`.
8. `probeLibraryDatabase()` memanggil `awaitStartup()` lalu `libraryRepository.bookCount()`; UI baru tampil setelah probe selesai.

Konsekuensi yang harus dijaga:

- Worker/service/secondary entry point (`LibraryUpdateWorker`, `AutoBackupWorker`, `AppUpdateWorker`, `BackupOperationService`) wajib memanggil `app.awaitStartup()` sebelum membaca settings/DB/plugin.
- Jangan menambah I/O berat atau SharedPreferences ke constructor graph yang dipanggil di main. `EiShell` hanya me-resolve graph yang dibutuhkan frame pertama (`readerGraph`, `dashboardProvider`); graph lain dicari lazy di dalam lambda destination. Jangan kembalikan lookup eager ke atas `EiShell`.
- `startSettingsPersistence()` hanya boleh mulai setelah recovery selesai; menulis prefs sebelum recovery selesai bisa menimpa settings hasil restore.

## Navigasi (`EiShell.kt`)

Tab utama: `dashboard`, `library`, `finder`, `settings`.

Route lain di `NavHost`:
- `updates`, `history`, `migration` (`MigrationRoutes.Screen`)
- Finder: `finder/search?q={q}`, `finder/extensions`, `finder/source/{sourceId}?q={q}`
- `webview?url={url}&title={title}&bookUrl={bookUrl}&sourceId={sourceId}` (`WebViewRoute.Pattern`)
- `book/{bookUrl}`, `reader/{bookUrl}/{chapterIndex}?restore={restore}&tts={tts}`
- `video/{bookUrl}/{chapterIndex}` (`VideoRoutes.Pattern`)
- Settings (`SettingsRoutes`): `settings/section/appearance`, `library`, `updates`, `reader`, `translation`, `network`, `data`, `backup`, `about`; `settings/downloads`, `settings/translation/novels`, `search`, `keys`, `provider/{provider}`, `books`, `plugins`, `settings/regex?novel={novel}&find={find}`.

Aturan: string route konstan dideklarasikan di objek route masing-masing; destination memakai `padding` dari shell; sub-halaman setting selalu `contentPadding = padding`; jangan menambah modal di dalam modal.

## Alur fitur utama

- **Library**: `RoomLibraryDataProvider` + `LibraryRepository` (Room `eireader.db`), `BookCoverStore`, importer lokal (EPUB/FB2/TXT/PDF/CBZ), shelf, search index FTS. `PluginBookDataProvider` menangani buku plugin/OPDS/video.
- **Translation**: `TranslationController` (queue, state, cache lookup) → `TranslationEngine` di `:translator` (provider HTTP, chunking, bisect, failover) → `RoomTranslationCache` + `TranslationUsageStore` (`filesDir/translation-usage.tsv`). Whole-book pass: `BookTranslationJobs` (`filesDir/book-translations.txt`) + `ChapterBulkTranslator` → antrean latar `TranslationController` (chapter yang diminta reader didahulukan, termasuk chapter bulk yang sudah terlanjur antre). Glossary per buku, `GlossaryDrift`, `GlossaryCompliance`, `SourceLanguageDetector`, `MetadataTranslationController` untuk sinopsis/judul.
- **Provider**: `TranslationProviderOption`/`SettingsPersistence` menyimpan key & profil; `ProviderKeysVault` export/import terenkripsi AES-256-GCM + PBKDF2; `TranslationEndpointPolicy`/`TranslationConfigResolver` menentukan timeout/attempts/chars/concurrency/output per profil atau global.
- **Reader/TTS**: `feature-reader` + `feature-tts`; panel terjemahan ada di `app/.../features/reader/ui/`; penyimpanan posisi baca `ReadingPositionRepository`; konfigurasi reader `PrefsReaderConfigStore`.
- **Finder/OPDS/plugin**: `PluginGraph` (runtime Lua via `:eireader-core`, plugin root `eireader_plugins`, kv `eireader_kv`), `PluginFinderDataProvider`, `OpdsControllerImpl` + `OpdsCredentialStore` terenkripsi Android Keystore di `noBackupFilesDir/opds_credentials.json`, `LocalSourceFolders`, `LocalSafRegistry`.
- **Backup**: `BackupService` (zip) + `BackupRestoreService` (restore dengan journal recovery), `AutoBackupWorker` (WorkManager), `BackupOperationService` foreground service, `NovelaBackupStager` untuk impor format NoveLA; opsi `includeApiKeys` default `false`.
- **Updates**: `AppUpdateChecker` membaca GitHub Releases `rickyond/ei-reader`; `AppUpdateScheduler`/`Worker`; `LibraryUpdateService`/`Worker`; notifikasi hasil di `UpdatesScreen`. `LibraryNotificationPolicy` memutuskan post/suppress/accumulate/digest (jam tenang, error-only, digest harian; pending digest di-flush one-shot `LibraryUpdateWorker` pada `DigestHour`, penjadwalan ulang `REPLACE`) dan memilih target deep link `EXTRA_OPEN_BOOK`. Notifikasi/in-app memakai trampoline `RouteActivity` (`exported=false`) yang menaruh rute di antrean `AppRoutes` (dicerminkan ke prefs privat `app_routes` agar tahan process death); rute aktif tetap tersimpan sampai callback menandai selesai, lalu `MainActivity` memuat rute berikutnya (`peek`/`acknowledge`) dan meneruskan `EiShell.openBookKey` ke rute `book/<key>` (dengan `routeRequestId` agar rute identik beruntun tetap dijalankan); `MainActivity` exported tidak membaca extra intent langsung. `EiApp.autoDownloadNewChapters` menjadi callback `LibraryUpdateService.autoDownload`; callback hanya memeriksa `libraryAutoDownload` lalu `enqueueNow` (enqueue-only), sedangkan constraint Wi-Fi unmetered + charging dipegang WorkManager.
- **Video**: `VideoPlayerActivity` (activity terpisah) + `VideoDownloadManager` (media3) + `VideoDownloadService` + `VideoSourceRepository`; flavor `plain` tetap membawa fitur video existing.
- **Manga**: hanya flavor `manga`, bergantung pada modul `manga-*`; jangan menambah ketergantungan manga ke flavor `plain`.

## Threading dan performa

- UI/Compose state hanya di main; file, SharedPreferences, Room, jaringan di `Dispatchers.IO`/`appScope`/`viewModelScope` sesuai pola sekitar.
- `runBlocking(Dispatchers.IO)` hanya untuk init startup yang wajib sebelum frame pertama (lihat alur startup).
- Baca `docs/TESTING.md` untuk protokol ukur cold start dan cek StrictMode/Choreographer.
- Hindari membuat graph berat di constructor atau top-level composable; gunakan `lazy` di `EiApp` dan lookup di destination.
- `docs/DECISIONS.md` mencatat keputusan yang tidak boleh diubah tanpa alasan kuat (nama lama, shared applicationId, cleartext, dll).
