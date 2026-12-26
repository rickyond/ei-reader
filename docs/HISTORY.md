# Riwayat Perubahan

Ringkasan kronologis. Detail per rilis juga ada di GitHub Releases `rickyond/ei-reader`; build debug private di `rickyond/ei-reader-builds` (`vX.Y.Z-plain-debug`, asset `app-plain-debug.apk`).

## 2026-12-14 — Fork & rebrand

- Keputusan: fork MiruTime (GPL-3.0), bukan app baru; fokus glossary per-buku + translation memory.
- Rebranding: `app_name` EI Reader, `applicationId dev.eireader.app`, package/modul/simbol `Ei*` (commit `2ccc2a6`), updater ke `rickyond/ei-reader`, URL preset/background ke fork.
- Data lama tetap kompatibel lewat `LegacyStorageMigration` dan format backup lama; identifier lama hanya di konstanta migrasi.

## v0.1.17–v0.1.18 — Fondasi fitur & audit keamanan

- Engine terjemahan: chunking, bisect saat timeout, batas output token, meter token per buku, failover multi profil OpenAI-compatible, limit per profil (timeout/attempts/chars/concurrency/output).
- Glossary per-buku + harvest + switch per buku; translation memory + layar kelola + export/import; export/import kunci API terenkripsi passphrase (`ProviderKeysVault`); export/import glossary.
- Backup: opsi tanpa kunci API (default tanpa kunci), containment path, restore tahan putus (`recoverInterruptedRestore`), kredensial OPDS disegel Android Keystore.
- Keamanan/CI: action dipin ke SHA, `persist-credentials: false`, guard tag vs `appVersionName`, hapus kunci Google PA bawaan, batas baca file SAF, `custom.properties`/`*.jks` di-ignore.
- Fitur: terjemahkan seluruh buku + resume, cek kepatuhan glossary, deteksi bahasa sumber, cari di seluruh terjemahan, sinopsis terjemahan, meter token, diagnostics redacted, bersihkan UI review mati, konsistensi empty state (`EiEmptyState`).
- Gate Windows hijau: path/URI dinormalkan di kode/tes; test gate 1900+ tes app.

## v1.0.0 — Rilis stabil pertama

- Garis 0.1.x ditutup; `versionCode` 1_010_000; rilis bertanda tangan di `rickyond/ei-reader`, build debug private di `rickyond/ei-reader-builds`.

## v1.1.0 — Redesign "EI Atelier"

- Tema Material 3 rumah: light/dark parchment-ink-gold, Alegreya/Noto, token radius/spacing/size/type, sheet 24dp, dialog konfirmasi.
- Shell: header datar action-only, tab bar docked tonal, bottom sheet dengan guard, tema pindah ke Settings > Appearance.
- Layar: dashboard hero Continue reading, glossary editor, panel glossary, reader heading mengikuti skala teks, TTS token muted.
- QA: kontras semua tema, TalkBack tab satu label, large-text wrap, guard touch 48dp/tab 64dp.

## v1.2.0–v1.2.8

- v1.2.0: lock konsistensi Atelier (token/font/shape/parity + overlay contrast) dan polish lintas layar.
- v1.2.1: perbaikan dashboard continue-reading, perf low-end, sheet terjemahan.
- v1.2.2: section header compact & endpoint picker panel terjemahan.
- v1.2.3–v1.2.5: label Continue reading di hero, goal harian/streak/estimasi, up-next rail.
- v1.2.6–v1.2.8: insight baca, estimate, hero long-press, folder import, book actions, ikon ContinueCard, fix Listen TTS, plural streak.

## v1.2.9

- Fix timeout terjemahan (socket), halaman settings provider (tanpa modal bertingkat), rotasi/failover key API, connection ping, polish UI, kunci dismissal import sheet, tes kontrak polish.

## v1.2.10

- Perf startup: recovery crash dipindah dari `Application.onCreate` ke `startupRecovery` async di `appScope`; settings di-load di IO; plugin bootstrap dan settings persistence setelah recovery; worker/service menunggu `awaitStartup()`.
- `EiShell` hanya resolve graph dashboard di frame pertama; graph Finder/video/exporter/migration/library dicari lazy di destination + pre-warm off-main.
- Dokumentasi kanonik (`AGENTS.md`, `docs/*.md`) dan project skill `.opencode/skills/ei-reader-*` ditambahkan; riwayat lama dipindahkan dari ROADMAP ke file ini.

## v1.2.11

- Finder: pencarian daftar sumber, chip jumlah filter aktif + Reset, Paste link dari clipboard, chip Not in library, hint judul lintas sumber, dan plugin gagal dimuat tampil dengan badge Error + health sheet.
- Dashboard/Library: edit goal harian, status cek Updates, halaman statistik (rentang + heatmap 30 hari), tarik-untuk-refresh, ikon tab Library baru, grid adaptif, strip progres kartu, cover generated dari judul.
- Audit @reviewer ditindaklanjuti (Updates check, layout stats, kartu seragam, GeneratedBookCover di :ui-kit, isolasi plugin rusak, validasi clipboard).

## 2026-12-21 - Audit dashboard

- Perbaikan UI: tab bar melukis di belakang inset navigasi; cover rail History sejajar atas; estimasi sisa waktu > 200 jam disembunyikan; "Today" reload saat tengah malam lokal; bar minggu punya contentDescription per hari; label waktu relatif memakai locale aplikasi (`relativeTimeLabel` di dashboard, library, updates, backup).
- Tindak lanjut brainstorming: kartu Today membuka halaman statistik (`StatsScreen`, route `stats`); aksi cepat header dashboard (cari global, impor lokal lewat Finder); kartu Updates kosong runtuh jadi header; `StatusRow` kartu sempit menumpuk sumber di atas progress; insight "Best streak" diganti "This week" agar tidak duplikat dengan streak di goal row.
- Saran dashboard lanjutan: edit goal harian dari baris goal lewat sheet (5–120 menit); kartu Updates kosong menampilkan status "dicek X lalu" atau peringatan cek gagal; `StatsScreen` punya toggle rentang 7 hari/30 hari/semua + heatmap kalender 30 hari yang bisa di-tap; dashboard mendukung tarik-untuk-refresh dan label "Diperbarui X lalu".

## 2026-12-22 - Ikon tab Library, grid adaptif & progres kartu

- `EiBookCard` menampilkan strip progres 3dp + persen bulat di bawah cover untuk kartu yang sudah dibaca (bukan preset `ProgressAbove`); `cardProgressPercent` di `BookCard.kt` + `BookCardProgressTest`.
- Ikon tab Library kustom `EiTabLibrary` (buku berdiri di rak, satu miring) menggantikan ikon buku terbuka `MenuBook`; `TabIconContractTest` menjaga pemakaiannya.
- Grid Library adaptif: preferensi kolom tersimpan (2-6) jadi batas atas, lebar layar menurunkan jumlah kolom bila kartu akan < 104dp (mis. 4 → 3 di ponsel); `LibraryGridColumnsTest`.
- Cover generated untuk buku tanpa gambar (`GeneratedBookCover` di `:ui-kit`): gradien hue deterministik dari judul + judul + penulis, mode ringkas untuk slot kecil, dekoratif untuk TalkBack; `GeneratedBookCoverTest`.
- Tindak lanjut audit: cek manual Updates menangkap exception + mencatat `LibraryUpdateScheduler.recordRun`; sel heatmap minimal 48dp; chip rentang membungkus via `EiChipFlow`; baris breakdown kembali berkartu dengan judul rentang; strip progres kartu selalu tampil (tinggi baris seragam), persen mengikuti locale (`NumberFormat`), dan menjadi label progres saat kartu tanpa baris sumber.

## 2026-12-22 - Finder: pencarian sumber & reset filter

- Daftar sumber Finder kini bisa dicari (nama, id, bahasa, tipe) via `applySourceQuery`; chip Type/Language menampilkan jumlah pilihan aktif (`source_count_fmt`) dan chip Reset muncul saat filter atau query aktif; `SourceQueryTest`.
- Global Search: chip "Not in library" menyaring hasil lintas sumber secara lokal (section sumber tanpa sisa judul disembunyikan); string `finder_gs_not_in_library` di 11 locale.
- Finder: plugin aktif yang gagal dimuat tidak lagi hilang dari Browse; barisnya membawa badge Error (`finder_ext_status_error`), tap membuka `PluginHealthSheet`, dan sumber rusak dilewati Global Search; `PluginFinderMappingTest`.
- Global Search: tile dengan judul sama di beberapa sumber menampilkan caption "Found on N sources" (`sourceCountByTitle`, case/whitespace-insensitive); string `finder_gs_also_on_fmt` di 11 locale; `CatalogGlobalDedupeTest`.
- Tindak lanjut @reviewer: plugin rusak hanya tampil di Browse Finder (tidak masuk target migrasi, daftar terjemahan plugin, atau Global Search); hint duplikat memakai total sumber dan tetap dihitung sebelum filter Not in library; empty state khusus saat semua hasil sudah di pustaka; clipboard hanya menerima token http(s) utuh dengan pesan `finder_link_no_link`; health sheet dari Finder memakai WebView in-app dan menolak plugin tanpa error; `MigrationStateHelpersTest`.
- Sheet Add by link punya tombol Paste: clipboard hanya dipakai bila berisi link (`LinkBatch.clipboardText`), clipboard kosong memunculkan toast; string `finder_link_paste` di 11 locale; `LinkBatchTest`.

## 2026-12-22 - Finder: aksi sumber, sort & pin

- Long-press baris sumber membuka bottom sheet aksi (Pin/Unpin, terjemahan bila aktif, plugin settings, delete OPDS); ikon terjemahan hanya tampil saat terjemahan aktif.
- Folder lokal: "Scan again" dengan spinner + catatan jumlah file baru (`finder_local_rescan`).
- Sort "Most opened" (counter buka per sumber + `lastSourceId` tersimpan) dan kartu quick action "Continue in <source>" di atas daftar; reorder pin dengan panah naik/turun di sheet Pins; `FinderPinsTest` + `SettingsStoreTest`.
- Sumber OPDS: ikon gembok untuk kredensial tersimpan (`OpdsController.hasCredentials`) dan meta `OPDS · N in library · type`.
- String baru di 11 locale; tes Finder, settings, OPDS dan parity string hijau.

## 2026-12-22 - Library: smart shelves & saved searches

- Smart shelves `Updates`, `Unread`, `Finished`, `Downloaded` sebagai chip filter lintas rak; SQL `LibrarySmartShelf` (`newChapters > 0`, `UnreadExpr`, EXISTS chapter `downloaded = 1`), search path Room memfilter id terunduh via `downloadedBookIdsFor`, fake provider memakai `hasDownloaded`; `LibraryPagingTest` (data) + `FakeLibraryPagingTest`.
- Saved searches: query + shelf/source/type/genre/smart/sort disimpan sebagai string view-state (`LibrarySavedSearches.kt`), dibuka lewat chip "Saved" (simpan saat ini, terapkan, hapus); `LibrarySavedSearchTest`.
- Long-press sheet buku punya aksi "Continue reading" (langsung ke reader di chapter progres tersimpan dengan `restore=true`, bukan selalu chapter 1), tombol lama tetap; `LibraryBookActionsContractTest` tetap hijau.
- Tindak lanjut @reviewer: `movePinnedSource` melewati pin lokal (pin lokal selalu di atas, jadi panah tidak lagi jadi tekan mati) dengan `FinderPinsTest`; saved search meng-escape ketiga separator + id diturunkan dari record kanonik (`LibrarySavedSearchTest`); OPDS `hasCredentials` memakai cache id dari `refresh()` (bukan satu dekripsi per katalog), kredensial kosong menghapus baris sehingga ikon gembok hilang (`OpdsCredentialStoreTest`, `OpdsControllerTest`).
- String baru di 11 locale; parity dan tes Library/data/OPDS hijau.

## 2026-12-22 - Translation: rotasi kunci per provider

- Kunci yang balas kuota habis (`isQuotaBody` pada 401/403/429) sekarang di-cooldown 1 jam dan request langsung lanjut ke kunci sehat berikutnya; `Quota` hanya dilempar saat kunci terakhir. Sebelumnya satu kunci habis kuota menggagalkan seluruh provider.
- Profil OpenAI-compatible lain tidak lagi dipakai sebagai fallback lintas provider: `resolveProviderConfigs` hanya mengeluarkan profil aktif dan `TranslationManagerImpl` hanya memakai kandidat pertama. Round-robin/failover kunci hanya dalam satu profil/provider.
- `TranslationManagerTest` diperluas (kuota multi-kunci rotasi, profil cadangan tidak dipanggil); `TranslationConfigResolverTest` disesuaikan.
- Tindak lanjut reviewer: kunci kuota yang di-park tidak memakan jatah `maxAttempts` (dan cek kunci lain atomik via `KeyRotator.hasOtherAvailable`), urutan pin Finder ikut ter-refresh di daftar Browse, shelf "Finished" tidak memasukkan buku 0 bab, fallback hardcoded "All books" dihapus.

## 2026-12-22 - Translation: chapter aktif didahulukan dari antrean bulk

- Keluhan "translasi lama padahal provider dashboard sudah selesai": `ChapterBulkTranslator` (terjemahkan seluruh buku/seleksi) mengisi antrean FIFO `TranslationController`; chapter yang dibuka user di reader mengantre di belakang semua chapter bulk. Sekarang `submit` (tanpa `background`) masuk jalur depan dan bulk memakai `submit(request, background = true)`; kalau chapter sudah terlanjur diantrekan bulk, submit reader memindahkannya ke jalur depan. Worker mengambil jalur depan dulu, FIFO di masing-masing jalur; retry manual (`submitForced`) tetap paling depan.
- Tes regresi `TranslationControllerTest.reader chapter jumps ahead of queued bulk chapters` dan `reader submit promotes a chapter already queued by bulk`; toggle round-robin global sudah ada di Settings → Translation → Advanced ("Round-robin keys", default on) dan tetap teruji; `docs/PROVIDERS.md` diperbarui (rotasi kunci dalam satu profil, bukan failover profil).

## 2026-12-22 - Terjemahan: hapus translation memory

- Fitur translation memory dihapus karena reuse lintas chapter jarang terpakai: `TranslationMemory`, `TranslationMemoryTransfer`, layar `TranslationMemoryScreen`, route `settings/translation/memory`, string `st_tm_*` di 11 locale, dan lookup/promosi TM di `TranslationController`; antrean prioritas chapter reader tetap.
- Sisa `filesDir/translation-memory.tsv` dihapus saat startup (`EiApp.kt`); cache Room per chapter, cari terjemahan, dan meter token tetap.

## 2026-12-23 - Terjemahan: cache chapter dipakai ulang lintas provider

- Mengganti provider tidak lagi memaksa terjemahan baru untuk chapter yang sudah selesai: `RoomTranslationCache.load`/`loadLatest`/`loadSameConfig` mencari baris `COMPLETE` berblok provider aktif lebih dulu, lalu fallback ke baris `COMPLETE` berblok provider lain dengan source/target/prompt/isi chapter (`sourceHash`)/pipeline yang sama; baris `FAILED` atau tanpa blok tidak menutupi, dan baris tetap disimpan per provider sehingga kembali ke provider lama tetap exact-hit.
- Query baru `LibraryDao.chapterTranslationAnyProvider`, `chapterTranslationAnyProviderAnySource`, `latestCompleteChapterTranslationForProvider`, `latestCompleteChapterTranslationAnyProvider` + wrapper `LibraryRepository`, semuanya dengan filter `EXISTS` blok; lookup provider aktif pada `RoomTranslationCache.loadLatest` dan `TranslationOnlyDocuments` kini memakai `latestCompleteChapterTranslationForProvider` yang memfilter prompt/pipeline/`sourceHash` (nullable khusus translation-only), sedangkan legacy `latestCompleteChapterTranslation` tetap mengabaikan source/prompt/pipeline tetapi melewati baris tanpa blok dan tidak dipakai jalur reader. Jalur antrean unduh (`DownloadTranslationQueue`, `DownloadTranslationRunner`) memakai fallback any-source, dokumen translation-only (`TranslationOnlyDocuments`) memakai prompt/pipeline dengan `sourceHash = null` karena chapter asli gagal dimuat; runner menghapus row antrean secara kondisional (`deleteIfNotComplete`) agar row yang selesai di reader tidak terhapus. Bab yang belum pernah diterjemahkan tetap diterjemahkan provider aktif; translation memory lama tetap tidak dicek/dikembalikan.
- Tes regresi: `RoomTranslationCacheTest`, `TranslationControllerTest`, `DownloadTranslationQueueTest`, `TranslationOnlyDocumentsTest`, `LatestChapterTranslationTest` dan `TranslationQueueRowsTest` (query Room nyata).

## 2026-12-24 - Migration: auto-match, cancel, cleanup & history

- Auto-match mass hanya menerima judul exact/contains (`bestMigrationHit` tanpa fallback `hits.first()`), jadi buku dengan hasil pencarian tak terkait ditandai NotFound alih-alih dimigrasikan ke buku salah.
- Cancel berjalan untuk single dan mass: `MigrationSingleState.cancelRun`/`MassMigrationState.cancelRun` membatalkan job, coordinator rollback di `NonCancellable` lalu mencatat status `cancelled`; UI menampilkan state Cancelled dan CTA berubah jadi Cancel selama Running.
- Coordinator ikut menyalin `highlights`, `book_tags`, dan `book.chapter_order`; merge target memprioritaskan metadata/cover/genre target dengan fallback lama bila kosong; `deleteOldBook` membersihkan `book.chapter_order` dan `book.chapter_filter.<url>` (kemudian diganti soft-hide, lihat butir undo di bawah); rollback menghapus highlight/tag baru.
- History: judul buku + rute asal Tujuan (`oldInstallId -> newInstallId`), tombol buka buku baru, load more 50 per halaman, record `running` basi (>10 menit) tampil cancelled, dan hapus record tanpa `batchId` memakai key `id:<rowId>`.
- Pilihan mass menampilkan semua buku hasil filter (tanpa cap 50) dan Select all memilih seluruh hasil filter; opsi hapus buku lama memunculkan konfirmasi sebelum migrate dan peringatan dekat CTA; error coordinator dipetakan ke string lokal lewat `migrationErrorKind`/`migrationErrorMessage`; sheet opsi memakai `MigrationOptionsEditor` yang sama.
- String baru di 11 locale; tes `MigrationStateHelpersTest`, `MigrationAdaptersTest`, `BookMigrationCoordinatorTest` (cancel rollback, highlights/tags, merge target) hijau.
- Tindak lanjut temuan visual/UX: tab segmented `EiTabPill` di plate (bukan chip), label tab `Single book/Bulk/History`, bahasa sumber dilokalkan (`migrationLanguageLabel`), pill jumlah buku berplurar, wording plugin → sumber/ekstensi, kartu panduan langkah + catatan buku lama, empty state sumber/target dengan tombol Buka Perpustakaan/Finder.
- Undo hapus buku lama: `BookMigrationCoordinator.deleteOldBook` kini soft-hide (`setInLibrary(false)` + hapus baris FTS dan riwayat dashboard) dan mempertahankan baris, file, highlight, tag, serta settings; `restoreOldBook` mengembalikan ke rak dan selalu meng-index ulang (aman diulang). Tombol pulihkan buku lama tampil di kartu sukses single, sheet buku, dan kartu History (hanya jika record punya opsi `deleteOld`); purge buku di luar pustaka mengecualikan buku yang masih punya record `deleteOld`; re-run idempotent tidak menyembunyikan lagi buku yang sudah dipulihkan.
- Retry per buku di mass: `MassMigrationState.retryBook` mengulang satu hasil NotFound/NoChapters/Failed tanpa mengulang batch; tombol Retry per baris dengan guard saat run/search aktif.
- Kandidat mirip manual: `similarMigrationHits` menyarankan judul dengan overlap kata (auto-match tetap exact/contains); `MassBookOutcome.Similar` tampil di seksi Judul mirip dan baru menjadi Matched setelah user menekan Pakai ini (`confirmSimilar`).
- Tes baru: `similarMigrationHits` di `MigrationStateHelpersTest`, retry per buku + konfirmasi kandidat mirip di `MigrationFlowCancellationTest`, soft-delete/restore + preservasi highlight/tag di `BookMigrationCoordinatorTest`.

## 2026-12-24 - Reader: format inline EPUB dipertahankan

- Impor EPUB kini menyimpan tag inline ringan (`<b>/<strong>`, `<i>/<em>`/`<cite>`, plus inline style `font-weight`/`font-style`) di body chapter; teks sumber di-escape (`&`, `<`, `>`) sehingga tulisan yang menyebut `<b>` tetap literal. `localTextToParagraphHtml(preserveInline)` hanya dipakai untuk body EPUB (`LocalChapter.hasInlineMarkup`), format lain tetap di-escape penuh.
- `ReaderHtmlParser.parseDocument` memetakan tag inline menjadi `ReaderBlock.inlineSpans` (offset tetap sinkron saat paragraf dipecah/di-hard-wrap, gaya tetap melewati `<img>`, `<br>`/spasi mengikuti aturan `clean()`; blok >200k char memakai teks polos; regex rule yang mengubah teks membuang span) dan `ReaderStyle.paragraphText` merender bold/italic di scroll, paged, parallel, dan feed. Teks terjemahan tetap plain.
- Buku EPUB yang sudah diimpor sebelum perubahan ini perlu diimpor ulang untuk mendapat format; tes `EpubInlineTextTest`, `ReaderHtmlParserDocumentTest`, `ParagraphHtmlTest`, `ReaderTextHighlightTest` diperbarui.

## 2026-12-24 - Settings > Updates: temuan ditindaklanjuti

- Kartu App updates menampilkan versi terpasang (`BuildConfig.VERSION_NAME`) dan sheet cek update menampilkan catatan rilis (`AppUpdateResult.Available.body`).
- Kartu Library updates mendapat tombol "Check for new chapters" dengan progress per buku; status terakhir/berikutnya kini dihitung dari `AppSettings` dan helper yang sama dengan dashboard (`relativeTimeLabel`, `showWaitingForCharging`, `isCharging`, `formatRemaining`) sehingga tidak lagi menampilkan "Background updates are scheduled" basi setelah restart; hint error memakai `libraryLastRunFailed` tersimpan.
- Kartu Notifications menampilkan status izin `POST_NOTIFICATIONS` (refresh saat ON_RESUME) dan membuka dialog izin Android 13+ atau pengaturan notifikasi; `openNotificationSettings` dipakai bersama dengan layar Backup.
- Copy diperbaiki: "Only while charging" menjelaskan syarat charging + baterai tidak lemah (sesuai `LibraryUpdateSchedule`), "Wi-Fi only" menjelaskan dampak saat off (data seluler ikut dipakai), hint interval diperjelas, ditambah label "Release notes" dan "Notifications" di 11 locale; tes kontrak di `LibraryUpdatesSettingsScreensTest`.
- Brainstorm #1: ringkasan run terakhir library (`checked/updated/failed/skipped`) disimpan sebagai settings (`GLOBAL_APP_LIBRARY_LAST_CHECKED`/`_UPDATED`/`_FAILED`/`_SKIPPED`) lewat `LibraryUpdateScheduler.recordRun`, ditampilkan di kartu Library updates, dan baris "View update results" membuka halaman Updates dashboard (`onOpenUpdates` dari `EiShell`); `resetUpdatesDefaults` ikut membersihkan ringkasan + timestamp; tes roundtrip di `SettingsStoreTest`.
- Brainstorm Menengah (#6–#10): grup "When to run" di Settings > Updates memakai satu constraint Wi-Fi/charging untuk `LibraryUpdateScheduler` dan `AppUpdateScheduler` (app check kini memakai `LibraryUpdateSchedule.spec` yang sama, switch tetap aktif selama salah satu auto-update menyala); cek app menyimpan `appUpdateLastCheckedAt` + pilihan "Skip this version"/"Remind me later" (72 jam) yang ditegakkan `AppUpdateScheduler.shouldNotify` di worker harian dan manual check menampilkan "Last checked"; interval library ditambah opsi 6 jam berlabel best effort (`MinIntervalHours = 6`); cakupan update `LibraryUpdateScope` All/Reading memfilter `checkAll`/`checkBook`; kesehatan sumber per run diekspos lewat `LibraryUpdateScheduler.sourceHealth` dengan aksi retry satu sumber `LibraryUpdateService.checkSource`; string baru di 11 locale, tes `SettingsStoreTest`, `AppUpdateCheckerTest`, `LibraryUpdateSchedulerTest`, `LibraryUpdateServiceShelfTest`, `LibraryUpdatesSettingsScreensTest`.

## 2026-12-25 - Updates: Ide produk lebih besar (#11-#16)

- #11 auto-download: `libraryAutoDownload` + `LibraryUpdateService.autoDownload`; `EiApp.autoDownloadNewChapters` hanya memanggil `enqueueNow` untuk chapter baru (enqueue-only), sedangkan constraint Wi-Fi tidak berbayar dan charging dipegang WorkManager.
- #12 riwayat run: `LibraryRunRecord` disimpan di `libraryRunHistory` (maks 10, `appendRunHistory`), halaman Updates menampilkan `RunHistoryCard` + `ChipRail` filter All/Updated/Failed.
- #13 jam tenang: `LibraryNotificationPolicy` (suppress di jam tenang, error-only, digest harian via `DigestHour = 8`) dipakai `LibraryUpdateNotifications` untuk result/failure/challenge + digest.
- #14 deep link: `UpdateCheckSummary.targets` + `libraryUpdateTopTarget`; notifikasi membawa `EXTRA_OPEN_BOOK`, `MainActivity`/`EiShell` membuka buku langsung.
- #15 mute per buku: `libraryMutedBooks` + aksi "Don't check for updates"/"Check for updates" di `LibraryBookActionsSheet`; `checkAll`/`checkBook` melewati buku di-mute.
- #16 aksesibilitas/skala: teks progres tidak lagi `maxLines = 1` dan blok status dibungkus satu `clearAndSetSemantics` berisi status + alasan menunggu charger di halaman Updates dan Settings > Updates.
- String baru di 11 locale; tes `LibraryNotificationPolicyTest`, `UpdatesHistoryContractTest`, `LibraryUpdateSchedulerTest`, `LibraryUpdateServiceShelfTest`, `SettingsStoreTest`, `LibraryUpdatesSettingsScreensTest`, `LibraryBookActionsContractTest`.
- Tindak lanjut @reviewer: digest harian kini di-flush terjadwal oleh one-shot `LibraryUpdateWorker` (`KEY_FLUSH_DIGEST`, `scheduleDigestFlush`, `nextDigestDelayMillis`) sehingga tetap terkirim walau run periodik selalu sebelum jam 08.00; state digest baru ditandai terkirim setelah `post()` sukses; run campuran chapter baru + gagal ikut digest (errors-only tetap memunculkan kegagalan); chapter baru dari challenge CF masuk akumulasi digest; `sourceHealth` dibersihkan walau tidak ada buku yang dicek; rute notifikasi/in-app lewat `RouteActivity` (`exported=false`) + `AppRoutes` sehingga `MainActivity` exported tidak lagi membaca extra intent dari aplikasi lain.
- Tindak lanjut @reviewer putaran 3: digest memakai slot notifikasi sendiri (`DigestNotificationId = 7303`) sehingga challenge/result tidak menimpa digest; chapter baru saat jam tenang dialihkan ke akumulasi digest (tidak hilang), mode errors-only tetap menahan digest; `flushDigest` menghormati errors-only dan worker flush `Result.retry()` saat digest belum bisa dikirim; `scheduleDigestFlush` memakai `ExistingWorkPolicy.REPLACE` (bukan `KEEP`) agar penjadwalan ulang tidak no-op saat worker sedang berjalan; `digestFlushDelayMillis` menangani digest jatuh tempo (0 ms), jam tenang (bangun di akhir jam tenang), dan retry dekat saat post gagal; mutasi state digest disinkronkan satu lock; rute `AppRoutes` kini antrean yang dipersist ke prefs privat tahan process death dan drain di `MainActivity`; tes `LibraryNotificationPolicyTest`, `AppRoutesTest`, `LibraryUpdateSchedulerTest`, `UpdatesHistoryContractTest`.
- Tindak lanjut @reviewer putaran 3 (revisi): `digestFlushDelayMillis` melewati jam tenang per jam juga saat jadwal dibuat sebelum `DigestHour` dan untuk jadwal hari berikutnya; errors-only pada challenge memakai teks generik dan run campuran hanya memunculkan kegagalan (bukan judul "New chapters"); `AppRoutes.post` memuat antrean tersimpan sebelum menambah rute sehingga rute lama tidak tertimpa saat process death, dan `MainActivity` memakai antrean per jenis (buku/URL) agar dua rute beruntun tetap dibuka berurutan; watermark digest dipersist langsung lewat `settingsStore.save` setelah post sukses. Rute aktif kini tetap di antrean tersimpan sampai callback `acknowledgeActiveRoute()` (tidak hilang saat process death sebelum navigasi), dan `routeRequestId` di `EiShell`/`UpdatesScreen` memicu ulang rute identik beruntun; `acknowledgeRouteQueue` diuji di `AppRoutesTest`.

## 2026-12-25 - Downloads: klasifikasi tab Downloaded/Queue

- Temuan audit halaman Settings > Downloads: buku parsial dengan chapter terunduh muncul di tab Queue dan Downloaded sekaligus karena Downloaded memfilter `COMPLETED || downloaded > 0` sementara Queue mencakup state belum selesai.
- Perbaikan: `queueTabRows()` dan `downloadedTabRows()` di `DownloadUiModels.kt` menjadi satu-satunya aturan klasifikasi (Queue = aktif/paused/failed/blocked; Downloaded = baris non-Queue yang `COMPLETED` atau dibatalkan dengan chapter terunduh); `DownloadsScreen` memakai keduanya sehingga setiap buku hanya tampil di satu tab dan chapter yang sudah terunduh tetap terlihat setelah cancel.
- Tes regresi: `DownloadUiMapperTest` (buku parsial failed/running/paused/waiting/source-action hanya di Queue; completed di Downloaded; cancelled dengan chapter terunduh tetap di Downloaded; cancelled tanpa chapter tidak tampil).
- Konsolidasi cleanup/storage: `DownloadSettingsSheet` dan `CleanupKind` dihapus dari `DownloadsScreen`; baris "Storage & cleanup" (`dl_storage_manage`/`dl_storage_manage_sub`) membuka Settings > Data lewat `onOpenStorage`, sehingga tidak ada lagi dua label cleanup untuk `StorageBucket.MangaCache`. String cleanup lama dihapus dari 11 locale; `DataSettingsScreen` menampilkan toast `st_data_clear_failed` saat `storage.clear` gagal. Tes kontrak: `DownloadsStorageContractTest`.
- Copy & aksesibilitas storage: judul kartu "App storage" (`dl_storage_title`), label bucket memakai resource `st_data_*` yang sama dengan Settings > Data sehingga string label `dl_storage_*` lama dihapus dari 11 locale; baris 0 B disembunyikan dan diganti `dl_storage_empty` bila tidak ada data; bar segmen memakai `clearAndSetSemantics` dengan ringkasan `dl_storage_bar_cd`, setiap baris legenda memakai `semantics(mergeDescendants = true)`. Tes kontrak diperbarui (`SettingsPolishContractTest`, `DownloadsStorageContractTest`).
- QA/string yatim Downloads: 14 string antrean lama yang tidak dipakai lagi (`dl_in_progress_fmt`, `dl_completed_fmt`, `dl_delete_cd`, `dl_source_summary_fmt`, `dl_work_translations_fmt`, `dl_action_*`, `dl_toast_translated`, `dl_queue_paused`, `dl_job_*`, `dl_error_fmt`) dihapus dari 11 locale dan dijaga tes `removed download queue strings stay out of every locale` di `DownloadsStorageContractTest`.
- Preferensi unduhan nyata + otomasi: `downloadWifiOnly`/`downloadChargingOnly` (`GLOBAL_APP_DOWNLOAD_WIFI_ONLY`/`_CHARGING_ONLY`) di `AppSettings`/`PersistedSettings`, switch di kartu Preferensi Downloads; `WorkManagerDownloadScheduler` memetakan `downloadConstraintsSpec` ke `NetworkType.UNMETERED`/`setRequiresCharging` dan `updateConstraints()` memperbarui work ENQUEUED via `updateWork`; `EiApp.autoDownloadNewChapters` kini hanya antrekan (`enqueueNow`) tanpa cek jaringan/charger agar WorkManager yang menunda sesuai preferensi. Tes: `SettingsStoreTest`, `DownloadUiMapperTest`, `DownloadsStorageContractTest`, `LibraryUpdatesSettingsScreensTest`.
- Kelola chapter per buku Downloads: `ChapterManagerRow` + `chapterManagerRows` di `DownloadUiModels.kt`; aksi "Manage chapters" di menu More membuka `ManageChaptersSheet` (status bab + unduh via `enqueueNow` atau hapus via `deleteChaptersNow` per indeks). Tes: `DownloadUiMapperTest` + `DownloadsStorageContractTest`.
- Ergonomi queue + aksi massal Downloads: helper `bulkPauseIds`/`bulkResumeIds`/`bulkRetryIds` di `DownloadUiModels.kt`; baris `EiCompactButton` di tab Queue menjalankan `pauseNow`/`resumeNow`/`retryNow` per id, dan "Cancel all" lewat konfirmasi `AppBottomSheet` memanggil `cancelNow` untuk semua baris antrean; baris QueueRow bisa diketuk untuk membuka buku. Tes: `DownloadUiMapperTest` + `DownloadsStorageContractTest`.
- Pencarian/filter/urutan Downloads: `EiSearchBar` di atas tab, chip filter jenis (`DownloadFilter` All/Text/Manga) dan urutan (`DownloadSort` Recent/Title/Size) di `ChipRail` yang tersimpan via `rememberPersistedEnum`; helper murni `filterRows`/`sortRows` di `DownloadUiModels.kt`; kondisi tanpa hasil memakai `dl_filter_empty` + `dl_filter_clear`. Tes: `DownloadUiMapperTest` + `DownloadsStorageContractTest`.
- Ukuran per buku Downloads: `DownloadBookUi.sizeBytes` (default 0) diisi `DownloadUiMapper.map` dari jumlah `ChapterStatusSnapshot.sizeBytes` untuk chapter di `downloadedIndexes`; baris tab Downloaded menampilkan `dl_work_chapters_size_fmt` bila > 0, fallback `dl_work_chapters_fmt`. Tes: `DownloadUiMapperTest` + `DownloadsStorageContractTest`.
- Empty state + ringkasan status Downloads: `SectionMessage` diganti `EiEmptyState` dengan deskripsi (`dl_empty_done_desc`/`dl_empty_active_desc`) dan CTA "Browse library" (`dl_browse_library`) yang lewat `onOpenLibrary` membuka tab Library; `queueSummary()` di `DownloadUiModels.kt` menghitung baris aktif/dijeda/terhambat/gagal untuk ringkasan status di atas daftar (`dl_summary_*_fmt`). Tes: `DownloadUiMapperTest` + `DownloadsStorageContractTest`.

## 2026-12-25 - Settings > Reader: copy, string yatim, satuan terformat

- 17 string `st_reader_*` yatim (sisa desain lama: typography/layout/margins/align/theme/font serif-sans-system) dihapus dari 11 locale app.
- Header halaman (`st_reader_header_desc`) jadi "Typography, layout, colors and reading" di 11 locale; konfirmasi reset (`rd_reset_confirm_desc`) di 11 locale feature-reader kini menyebut cakupan nyata: style + reading switch kembali ke default, pengaturan manga dan mode baca tidak berubah.
- Satuan nilai slider reader (`sp`, `dp`, `em`, `×` line height) pindah dari hardcode Kotlin ke format resource `rd_unit_sp_fmt`/`rd_unit_dp_fmt`/`rd_unit_em_fmt`/`rd_unit_line_height_fmt` di 11 locale; margin memakai `eiDecimal` agar digit mengikuti locale.
- Tes kontrak: `ReaderSettingsCopyContractTest` (string yatim, copy, placeholder satuan, tidak ada hardcode satuan di `ReaderStyleControls`).
- Preview live: `ReaderStylePreview` di `ReaderStyleControls` merender dua paragraf contoh (`rd_preview_sample`, `rd_preview` di 11 locale) dengan `toTextStyle()`/`paragraphText()` reader, background palette/gambar kustom, batas tinggi 132–220 dp; margin vertikal dibatasi 24/16 dp di preview (komentar `ponytail:`). Tampil di Settings (kartu) dan sheet Style reader (inline); hiphenasi/split kalimat belum direplikasi di preview.
- Stepper font size & tap-to-reset: `SettingsStepperRow` ditambah di ui-kit (`− / nilai / +`, nilai bisa diketuk untuk reset); `SettingsSliderRow(onReset, resetDescription)` membuat label nilai berfungsi reset. `SettingsStepperRow` dipakai untuk font size (bounds `ReaderStyle.MinFontSizeSp`/`MaxFontSizeSp`), sedangkan `SettingsSliderRow(onReset)` dipakai untuk line spacing, paragraph spacing, letter spacing, 4 margin, brightness manga, dan autoscroll. String `rd_decrease`/`rd_increase`/`rd_reset_default` di 11 locale. Tes: `ReaderSettingsCopyContractTest`, `ReaderStyleTest`.
- Daily goal dipindah keluar dari Settings > Reader: kartu `reader-goal` dan import `AppSettings`/`SettingsSliderRow` dihapus dari `ReaderSettingsScreen.kt`; keyword `st_goal_title`/`st_goal_desc` dikeluarkan dari pencarian Reader (blob `st_reader_search_keywords` tanpa goal). Editor tetap di Dashboard/Stats via `GoalEditSheet` (`TimeStatsPanel.kt`). QA emulator + tes kontrak (`ReaderSettingsCopyContractTest`).
- Pencarian Settings home kini juga mencocokkan kontrol anak Reader (`rd_typography`, `rd_layout`, `rd_colors`, `rd_reading`, `rd_preview`, `rd_text_color`, `rd_background`, `rd_advanced`, `rd_margins`, `rd_keep_screen_on`, `rd_fullscreen`, `rd_autoscroll`, `rd_mode`, `rd_mode_feed`, `rd_mode_paged`, `rd_manga_*`) plus kata kunci sinonim `st_reader_search_keywords` (default-locale, `translatable="false"`), dan Translation ikut mencocokkan `st_manga_title`/`st_manga_desc`.
- Mode & manga lengkap di Settings > Reader: kartu "Reading mode" (`rd_mode`/`rd_mode_feed`/`rd_mode_paged`) memanggil `ReaderConfigStore.setMode`; `MangaReaderSettingsControls` menerima `hostedInSheet` (default `true` untuk sheet reader) dan `MangaSection` merender `SheetSection` atau `EiSectionCard`; `MangaReadingControls` kini menampilkan semua grup manga plus kartu autoscroll terpisah. Tes kontrak di `ReaderSettingsCopyContractTest`.
- Preset & reset ter-scope: `ReaderStylePreset`/`ReaderStylePresets` di `ReaderStyle.kt` (5 preset, hanya visual, `matches` untuk chip terpilih), `ReaderPresetRow` di kartu Preview, `ReaderStyleSection(onReset)` memberi aksi Reset di header `EiSectionCard`/`SheetSection` (`actionLabel`/`onAction` di ui-kit); reset per kartu menghapus file font/background yang ditinggalkan. Tes: `ReaderStyleTest` + kontrak `ReaderSettingsCopyContractTest`.
- A11y Reader: `EiSwatchDot` kini wajib `contentDescription` + menandai `selected` (`clearAndSetSemantics` pada huruf "A"); nama 12 warna teks, 14 background (`rd_color_*`, `rd_bg_*` di feature-reader) dan 12 warna highlight TTS (`tts_hl_*` di feature-tts) ada di 11 locale; `EiSlider` menerima `stateDescription` dan `SettingsSliderRow` mengirim `valueText`. Tes kontrak di `ReaderSettingsCopyContractTest`.
- Debounce tulis style: `ReaderSettingsScreen.kt` memakai `rememberDebouncedDraft` (300 ms `LaunchedEffect(draft)` + flush via `DisposableEffect` saat dispose) untuk `ReaderStyleControls`, `ReaderReadingControls`, dan `MangaReadingControls`; `setStyle`/`setMangaStyle` tidak lagi dipanggil per tick slider. Tes kontrak di `ReaderSettingsCopyContractTest`.
- Restrukturisasi Settings > Reader: sheet Font tunggal berisi impor kustom (`rd_font_import`), pencarian, dan specimen per font (`rd_font_sample`, `readerFontSampleStyle` di `ReaderText.kt`); baris custom font di Typography hanya tampil saat aktif; `EiPickerRow`/`SettingsRadioRow` menerima `titleStyle`/`metaStyle` opsional; grup Advanced (`rd_advanced`) dan Margins (`rd_margins`) terlipat lewat `ReaderStyleExpandable` (`AnimatedVisibility` + `rememberSaveable`). Di panel Style reader, impor dari sheet font memakai launcher di `ReaderPanels.kt` agar sheet tidak bertumpuk. Tes: `ReaderSettingsCopyContractTest`.
- Review fixes item 1-10: `ReaderStyleAssetTracker` + `releaseReplacedStyleAssets` (`ReaderStyleAssets.kt`) melacak file hasil impor draft; Settings memakai `deferAssetDeletion = true` dan menghapus aset hanya di dalam `onCommit` debounce (`releaseReplacedStyleAssets` + `releaseUnreferenced`), `rememberDebouncedDraft` tidak lagi key `remember(current)` (punya `synced`/`edited` agar commit sendiri tidak me-reset draft); sheet Style reader melacak impor font/background dan membersihkan file yatim saat Save/Cancel (`ReaderScreen.kt`/`ReaderPanels.kt`), fallback nama font kosong dibuang; picker font/background bawaan dan tombol hapus lewat `applyStyle`, reset kartu (Typography/Layout/Colors) lewat `applyStyle`, sedangkan reset style global memanggil `onReset` host (`updateStyle`/`onStylePreview`). A11y: label reset `SettingsSliderRow` 48dp, `SettingsValueRow(stateDescription)` + `ReaderStyleExpandable` mengumumkan Expanded/Collapsed (`rd_expanded`/`rd_collapsed` 11 locale), tes swatch diperketat. Tes: `ReaderStyleAssetTrackerTest`, `ReaderSettingsCopyContractTest`.
- UI review Settings > Reader: kartu manga di Settings (`MangaReaderSettingsControls`, `hostedInSheet = false`) kembali memakai jarak `EiSize.Gap` (sheet tetap 0 karena `SheetSection` punya ritme sendiri) sehingga kartu tidak lagi menempel; `EiSectionCard`/`SectionHeader` mem-pin `contentColor = onSurface` agar label `Text color`/`Background` di kartu Colors tidak hitam di tema custom; swatch warna teks memakai `letterColor = contrastInkFor(fill)` sehingga semua swatch menampilkan huruf "A" seperti baris background. Tes: `ReaderSettingsCopyContractTest` + `SettingsDesignContractTest`.
- Review fixes lanjutan Settings > Reader: `ReaderStylePreview` memakai scrim `ReaderBackgroundScrimAlpha` 0.64 yang sama dengan halaman reader di atas gambar kustom; tombol stepper `SettingsStepperRow` dan aksi header `SectionHeader` memakai target sentuh 48dp (`EiSize.Touch`); `rememberDebouncedDraft` memanggil `onDiscard` saat draft kembali ke nilai tersimpan atau ditutup tanpa commit sehingga `ReaderStyleAssetTracker` menghapus file impor yatim; label swatch dibaca dari `labelRes` per entri `ReaderPalette` (`ReaderBackground`/`ReaderTextColor`) tanpa fallback Auto; tes kontrak anti-format rapuh (`SettingsDesignContractTest`, `ReaderSettingsCopyContractTest`, `ReaderStyleTest`, `ReaderStyleAssetTrackerTest`).

## 2026-12-26 - Tindak lanjut audit @reviewer (16 temuan)

- Migrasi: `finished` ditulis setelah soft-delete buku lama (`NonCancellable`), `finishIdempotent` memperbaiki record lama, restore memulihkan riwayat baca via `backfillHistoryFromBooks` dan menandai `restored:true`; EPUB inline markup diteruskan ke `ParagraphHtml` sehingga `&amp;` tidak ter-escape ganda; chunk HTML oversized tetap memperbarui `boldDepth/italicDepth`.
- Reader: copy font/background kooperatif (`ensureActive()` per chunk) dan file target dibersihkan saat batal; logika debounce diekstrak ke `DebouncedDraft` dengan tes perilaku.
- Library/Updates: auto-download memakai `maxChapterIndex`, digest tertunda dijadwalkan ulang saat izin granted/startup, `retrySource` menandai gagal, challenge tidak menghitung chapter ganda, tab Recent memakai timestamp aktivitas; klaim gate auto-download di docs disamakan dengan kode (enqueue-only).
- Route/notifikasi: rute non-actionable tidak diantrekan, ack hanya head dengan identitas generasi, prefs dipindah ke IO dengan `commit()`, `startActivity` di-guard dan activity selesai di `finally`.
- Tes baru/regresi di seluruh modul terkait; gate penuh hijau.
