# Katalog Fitur

Status per v1.2.10. Jika menambah/mengubah fitur, update bagian ini di commit yang sama. Implementasi utama di `app/src/main/java/dev/eireader/app/features/<area>/` kecuali disebut lain.

## Library & baca lokal

- Format: EPUB, FB2, TXT, PDF, CBZ; impor file lokal + folder (SAF), shelf, filter, sort, pencarian judul, grid/list, card style.
- `RoomLibraryDataProvider` + `LibraryRepository`; cover cache; progress baca; statistik; riwayat; `DownloadsScreen` untuk antrean/hasil.
- Layout `Library`: grid adaptif (preferensi 2-6 kolom jadi batas atas; di layar sempit diturunkan agar kartu tetap ≥104dp, teks besar tetap 2 kolom), list/grid, card style, pencarian, filter source/genre/type, sort, paging keyset; kartu menampilkan strip progres tipis + persen chapter terbaca di bawah cover; buku tanpa gambar (mis. impor lokal tanpa cover embedded) memakai cover tipografi `GeneratedBookCover` (gradien hue dari judul + judul + penulis) alih-alih monogram.
- Settings > Library: kartu "Layout & cards" (preset Compact/Comfortable/Large covers yang mengisi layout grid + kolom + card style sekaligus atau Custom, layout, kolom 2-6, card style + pratinjau grid langsung; saat layout List baris kolom dan card style disembunyikan dan diganti catatan `lib_list_note`), kartu "Continue reading" untuk menampilkan/menyembunyikan kartu lanjutkan baca, kartu "Card details" untuk toggle progres bacaan, badge sumber, dan label Downloaded tanpa mengganti card style (`LIBRARY_CARD_PROGRESS`/`LIBRARY_CARD_SOURCE`/`LIBRARY_CARD_DOWNLOADED`), kartu "Sort order" (urutan default + arah naik/turun, dipakai bersama rak Library lewat `LIBRARY_DEFAULT_SORT`/`LIBRARY_DEFAULT_SORT_DIR`), kartu "Chapters" untuk urutan bab default (toggle di BookScreen menyimpan override per buku lewat `BOOK_CHAPTER_ORDER` tanpa mengubah default global), kartu "Default shelf" (All/Reading/Unread/Updates via `LIBRARY_DEFAULT_SHELF`, hanya dipakai selama pilihan rak Library belum tersimpan), dan Reset dengan konfirmasi khusus Library yang mengembalikan semua field Library ke default. Ringkasan live di home Settings menampilkan `N columns · Grid · <card style> · <sort>` atau `List · <sort>`, dan pencariannya mencakup preset, card details, default shelf, layout, grid/list, card style, urutan default + arah, urutan bab, serta continue reading.
- Smart shelves `Updates`/`Unread`/`Finished`/`Downloaded` (chip di bawah tab rak, filter SQL + pencarian), saved searches (query + shelf/source/type/genre/smart/sort, tersimpan di view state, ketuk untuk terapkan), dan aksi "Continue reading" di long-press sheet untuk langsung membuka reader di chapter progres tersimpan (`reader/<key>/<chapter>?restore=true`).
- PDF dirender di proses terisolasi (`pdf/PdfPageRenderer` + `PdfRenderService`, `isolatedProcess=true`, exported=false).
- Dashboard: hero "Continue reading", action cepat header (cari global + impor lokal), tarik-untuk-refresh + label "Diperbarui X lalu", kartu Today yang membuka halaman statistik (panel waktu, rincian rentang 7 hari/30 hari/semua, heatmap kalender 30 hari yang bisa di-tap, insights), edit goal harian langsung lewat sheet dari baris goal (slider 5–120 menit), up-next rail, streak, estimasi waktu baca, insights (`features/dashboard`); kartu Updates kosong runtuh jadi header dengan status "dicek X lalu" atau peringatan bila cek terakhir gagal; label waktu relatif mengikuti locale aplikasi.

## Finder, plugin, OPDS

- Sumber plugin Lua (`:eireader-core` runtime + `PluginGraph`), katalog sumber, filter, search global, kelola ekstensi, pin/riwayat pencarian, health source; daftar sumber Finder punya pencarian teks (nama/id/bahasa/tipe), chip filter menampilkan jumlah pilihan aktif, dan chip Reset saat filter/query aktif; plugin aktif yang gagal dimuat tetap tampil di Finder dengan badge Error yang membuka health sheet (dan tidak ikut Global Search); Global search semua sumber punya chip "Not in library" untuk menyembunyikan judul yang sudah ada di pustaka dan caption "Found on N sources" pada tile yang judulnya ditemukan di lebih dari satu sumber; sheet Add by link punya tombol Paste dari clipboard (hanya token http(s) link, `LinkBatch.clipboardText`); setiap baris sumber punya long-press action sheet (pin/unpin, terjemahan bila aktif, pengaturan plugin, lupa katalog OPDS), ikon terjemahan hanya muncul saat aktif, sumber OPDS menampilkan gembok bila login tersimpan dan meta "OPDS · N in library"; sort "Most opened" + kartu quick action "Continue in <source>" (persistensi `FINDER_SOURCE_OPEN_COUNTS`/`FINDER_LAST_SOURCE_ID`); reorder pin lewat panah naik/turun di sheet Pins (urutan tersimpan); sheet folder lokal punya "Scan again" dengan hitungan file baru.
- OPDS: `OpdsControllerImpl`, katalog & kredensial terenkripsi, pencarian, unduh buku.
- Folder lokal & registry SAF (`LocalSourceFolders`, `LocalSafRegistry`).
- WebView in-app (login/localStorage bridge plugin, CF challenge terisolasi).

## Terjemahan

- Provider: Google PA/Free, Gemini, OpenAI, OpenAI-compatible (multi profil; hanya profil aktif yang dipakai, rotasi/failover kunci hanya di dalam profil itu), Anthropic, DeepL, Yandex Cloud/Free/PA. Key per provider, export/import terenkripsi (`ProviderKeysVault`), test koneksi.
- Cache chapter Room persisten lintas restart dan lintas provider: baris `COMPLETE` berblok dengan source/target/prompt/isi chapter (`sourceHash`)/pipeline yang sama dipakai ulang saat user mengganti provider (reader, preload, antrean unduh, dokumen translation-only) tanpa memanggil provider baru; lookup provider aktif tetap didahulukan dan baris tetap disimpan per provider sehingga kembali ke provider lama tetap hit. Jalur antrean unduh mencocokkan source/target/prompt/pipeline (revisi isi belum diketahui saat intent dibuat); dokumen translation-only (chapter asli gagal dimuat) mencocokkan prompt/pipeline dengan `sourceHash` tak diketahui. Baris `FAILED`/tanpa blok tidak menutupi fallback.
- Engine `:translator`: chunking, bisect saat timeout/truncated, concurrency, output token, kualitas terjemahan (skrip sumber), `Outcome`.
- Reader: mode terjemahan paralel/split, panel terjemahan, retranslate chapter, export EPUB terjemahan, regex rules, prompt novel/plugin per buku.
- Glossary per buku: default + custom term, harvest otomatis, switch per buku, drift check pasca-terjemah, compliance check bab usang, export/import glossary.
- Meter token per buku; cari di seluruh terjemahan; deteksi bahasa sumber; terjemahkan seluruh buku + resume; terjemahkan sinopsis/judul/metadata.
- Antrean: `TranslationWorker` (WorkManager), `TranslationQueueStore`, `DownloadTranslationQueue`/`Runner`, `BookTranslationJobs`. `TranslationController` punya dua jalur: chapter yang dibuka/di-prefetch reader didahulukan dari antrean `ChapterBulkTranslator` (chapter yang sudah terlanjur diantrekan bulk dipindah ke depan), retry manual tetap terdepan; jalur latar bisa menunggu selama reader terus meminta chapter baru.

## TTS & reader

- `:feature-tts`: pemutaran background + overlay, session, skip symbols, kecepatan/suara; `ReaderText.kt` menangani font/palette reader yang bisa diatur user.
- `:feature-reader`: model halaman, paging, mode scroll/split, terjemahan paralel; reader UI di `features/reader/ui`.

## Pengaturan

- Home Settings: pencarian yang menyaring section berdasarkan judul, deskripsi header, ringkasan live, dan kata kunci child (mis. "theme", "api key", "background", "dark", "gelap"); switch Glossary tetap di home.
- Reset per section (Library, Updates, Network, Appearance) dengan konfirmasi lewat `AppBottomSheet`; hanya field milik halaman itu yang kembali ke default `PersistedSettings` (Appearance juga membatalkan preset pending dan melepas background kustom aktif tanpa menghapus library).
- Appearance: bahasa aplikasi diterapkan oleh recreate tunggal di `MainActivity` (`LaunchedEffect(appLanguage)`); skala teks/UI 50–150% dalam langkah 5% (semantics `ProgressBarRangeInfo` membawa `steps`, plus tombol reset ke 100%); kartu Tema dan kartu Latar terpisah. Kartu Tema: rail diawali `System` lalu tema klasik dengan hint tema aktif dan filter chip Semua/System/Light/Dark/Colorful. Kartu Latar: background siap pakai dari GitHub (`Refresh all` memperbarui daftar dan seluruh gambar dengan progress + Cancel) serta background pribadi yang menampilkan nama dari file/tautan asli. Tile tema/background memakai `selectable`/`selectableGroup` agar status terpilih terbaca TalkBack, target hapus background 48dp; memilih tema/background lain membatalkan unduhan preset yang masih berjalan; tombol "Reset to defaults" mengembalikan bahasa ke System, skala ke 100%, tema ke Atelier dan melepas background kustom aktif tanpa menghapus file library; ringkasan live di home Settings ikut menampilkan skala teks/UI bila bukan 100%.

## Backup & data

- Backup/restore zip lokal/SAF/tree, auto-backup WorkManager, rotasi, notifikasi, restore dengan journal recovery, opsi sertakan kunci API (default off), import format NoveLA, export/import kredensial/glossary, export log support teredaksi, storage usage.
- Detail format: `docs/DATA_AND_STORAGE.md`.

## Update & notifikasi

- Cek rilis GitHub `rickyond/ei-reader` (`AppUpdateChecker`), notifikasi update (harian, wifi/charging), pembaruan library otomatis per sumber, halaman Updates + riwayat + antrean; scheduler WorkManager.

## Video & manga

- Video: player activity + media3 (HLS/DASH), gesture/kecepatan, unduhan offline (`VideoDownloadManager` + service + receiver), progress tercatat sebagai reading session. Flavor `plain` menyertakan fitur ini.
- Manga: modul `:manga-vision`, `:manga-engine`, `:manga-translate` hanya di flavor `manga` (APK terpisah, NCNN/ONNX). Lihat `ROADMAP.md` untuk status QA runtime.

## Migrasi & audit

- `MigrationScreen` (impor data sumber lain/backup asing), `migrationGraph`, `MigrationSourceGate`.
- Migration single/mass/history: auto-match hanya exact/contains; Cancel pada run aktif dengan rollback coordinator; salin highlights/tag/chapter order + merge metadata target; hapus buku lama membersihkan settings per-buku & filter bab; konfirmasi + peringatan untuk opsi hapus buku lama; error coordinator dipetakan ke string lokal; history berjudul (buka buku baru), rute asal-tujuan, load more, status `running` basi jadi cancelled; mass menampilkan semua hasil filter.
- Audit/riwayat keputusan: `docs/HISTORY.md`, backlog terbuka: `ROADMAP.md`.

## Di luar fokus fork

- Menambah fitur manga/video/plugin baru di luar perbaikan bug sebaiknya jangan diutamakan (fokus fork: EPUB/FB2, terjemahan LLM + glossary, TTS). Fitur upstream dipertahankan lewat `tools/upstream-sync.ps1`.
