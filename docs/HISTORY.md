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
- Coordinator ikut menyalin `highlights`, `book_tags`, dan `book.chapter_order`; merge target memprioritaskan metadata/cover/genre target dengan fallback lama bila kosong; `deleteOldBook` membersihkan `book.chapter_order` dan `book.chapter_filter.<url>`; rollback menghapus highlight/tag baru.
- History: judul buku + rute asal Tujuan (`oldInstallId -> newInstallId`), tombol buka buku baru, load more 50 per halaman, record `running` basi (>10 menit) tampil cancelled, dan hapus record tanpa `batchId` memakai key `id:<rowId>`.
- Pilihan mass menampilkan semua buku hasil filter (tanpa cap 50) dan Select all memilih seluruh hasil filter; opsi hapus buku lama memunculkan konfirmasi sebelum migrate dan peringatan dekat CTA; error coordinator dipetakan ke string lokal lewat `migrationErrorKind`/`migrationErrorMessage`; sheet opsi memakai `MigrationOptionsEditor` yang sama.
- String baru di 11 locale; tes `MigrationStateHelpersTest`, `MigrationAdaptersTest`, `BookMigrationCoordinatorTest` (cancel rollback, highlights/tags, merge target) hijau.
