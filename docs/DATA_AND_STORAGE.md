# Data dan Storage

Sumber kebenaran skema/format ada di kode: `:eireader-data` (Room), `app/.../features/settings/data/` (settings, backup, restore), `app/.../features/translation/data/` (vault, queue, cache, usage). Update dokumen ini bila menambah prefs/file/tabel/format backup.

## Database

- Nama DB: `eireader.db` (jangan di-rename; `LegacyStorageMigration` memindahkan data lama dari `mirutime.db`/nama pra-rebrand dan restore masih menerima `database/mirutime.db`).
- Akses Android: `Room.databaseBuilder` di `eireader-data/src/androidMain/.../LibraryDatabaseAndroid.kt`; JVM untuk tes: `LibraryDatabaseJvm.kt`.
- Isi utama: `books`, chapter, `translation_blocks` (cache terjemahan ber-hash), reading sessions/statistik, shelves, riwayat, metadata terjemahan, FTS search index (`books.genresJson` ikut di-index, ada `SearchIndexVersion` backfill).
- `book_migrations`: riwayat migrasi; opsi hapus buku lama tidak hard-delete buku - `books.inLibrary = false` + baris `book_search` dihapus (riwayat dashboard ikut dihapus), baris chapter/file/highlight/tag/settings tetap ada, dan restore memakai `setInLibrary(true)` + `backfillHistoryFromBooks` + `indexBookWithTags` (`BookMigrationCoordinator.restoreOldBook`) serta menandai record `deleteOld` dengan `restored:true` agar re-run tidak menyembunyikan lagi. Penanda `finished` ditulis setelah soft-delete lama (dalam `NonCancellable`), dan `finishIdempotent` mengulang soft-delete untuk record lama yang belum terhapus. Buku yang disembunyikan lewat migrasi dikecualikan dari hitungan/purge buku di luar pustaka sampai record migrasinya dihapus.
- `chapter_translations` unik per `(chapterId, source, target, provider, promptHash, pipelineVersion)`; tidak ada TTL dan cache bertahan lintas restart. Lookup provider aktif (`latestCompleteChapterTranslationForProvider` untuk reader, `latestChapterTranslation` untuk antrean unduh) didahulukan dengan prompt/pipeline/`sourceHash` (nullable di dokumen translation-only); bila tidak ada baris `COMPLETE` berblok untuk provider aktif, baris `COMPLETE` provider lain dipakai ulang lewat `chapterTranslationAnyProvider` / `latestCompleteChapterTranslationAnyProvider` (source, target, promptHash, sourceHash, pipelineVersion sama) atau `chapterTranslationAnyProviderAnySource` (source/target/prompt/pipeline sama; dipakai jalur antrean unduh saat revisi isi belum diketahui). Dokumen translation-only (chapter asli gagal dimuat sehingga `sourceHash` tidak bisa dihitung) memanggil `latestCompleteChapterTranslationForProvider` dan `latestCompleteChapterTranslationAnyProvider` dengan `sourceHash = null` sehingga hanya terikat source/target/prompt/pipeline. Semua query tersebut mensyaratkan `EXISTS` blok di `translation_blocks`; baris `FAILED`/`PENDING` atau `COMPLETE` tanpa blok tidak pernah menutupi terjemahan provider lain. Legacy `latestCompleteChapterTranslation` (abaikan source/prompt/pipeline, tetap syarat blok) dipertahankan untuk kompatibilitas dan tidak dipakai jalur reader. Baris tetap disimpan per provider sehingga kembali ke provider lama tetap exact-hit. Hapus baris antrean oleh runner memakai `deleteChapterTranslationIfNotComplete` (`UPPER(status) != 'COMPLETE'`) agar row yang baru diselesaikan reader tidak ikut terhapus.
- Semua query baru lewat DAO/repository; jangan akses DB dari main thread. Panggil `app.awaitStartup()` di entry point non-UI sebelum membaca DB.

## SharedPreferences / file kecil

| Nama | Isi | Pemilik |
|---|---|---|
| `eireader_settings` | Semua settings aplikasi (JSON value per key via `SettingsStore`) | `SettingsPersistence.kt` |
| `ei_theme` | Tema (`ThemeMode`), background kustom + `bg_library`, label `bg_names` (path → nama asli), preset background | `ThemeStorage.kt`, `BackgroundPresets.kt` |
| `eireader_view_state` | State UI ringan (mis. first-launch, exit reason log) | `PersistedState.kt` (`ViewStateStore`) |
| `reader_config` | Konfigurasi reader per buku/global (JSON) | `PrefsReaderConfigStore.kt` |
| `reader_positions` | Posisi baca terakhir | `ReadingPositionRepository.kt` |
| `local_source_folders` | Folder lokal (SAF tree) | `LocalSourceFolders.kt` |
| `local_saf_registry` | Registry SAF | `LocalSafRegistry.kt` |
| `eireader_kv` | Key-value plugin (localStorage) | `AndroidHosts.kt` |
| `plugin_book_index` | Index cache buku plugin | `PluginBookIndex.kt` |
| `noBackupFilesDir/opds_credentials.json` | Kredensial OPDS; di device disegel `ei1:` + base64(IV||ciphertext||tag) AES-256-GCM Android Keystore (alias `opds_credentials`); berkas plaintext lama dibaca lalu disegel saat tulis berikutnya | `OpdsCredentialStore.kt` |
| `filesDir/translation-usage.tsv` | Meter token per buku (LRU 200 buku) | `TranslationUsageStore.kt` |
| `filesDir/book-translations.txt` | Permintaan terjemahkan seluruh buku untuk resume boot (URL Base64 per baris, tulis atomic tmp+rename) | `BookTranslationJobs.kt` |
| `eireader_plugins/` | Folder plugin Lua + aset | `PluginGraph.kt` |
| `filesDir/` lainnya | Cover, body bab, cache reader, page manga, PDF | `BookCoverStore`, `ReaderAssetStore`, dll |

Catatan: `SettingsStore` menulis lewat `SharedPreferencesKeyValueStore`; `applyPersisted` hanya di main thread, load/save di IO. Persistence di-start setelah `startupRecovery` selesai (`EiApp.kt`). Sisa `filesDir/translation-memory.tsv` dari versi lama dihapus saat startup setelah fitur translation memory dihapus.

## Settings

- Field `AppSettings` + key `KEY_*` + mapping `PersistedSettings` ada di `app/.../features/settings/data/AppSettings.kt` dan `SettingsPersistence.kt`.
- Key settings Library terbaru: `LIBRARY_CARD_PROGRESS`, `LIBRARY_CARD_SOURCE`, `LIBRARY_CARD_DOWNLOADED` (toggle badge kartu, default true), `LIBRARY_DEFAULT_SHELF` (`LibraryDefaultShelf`, fallback `All`), `BOOK_CHAPTER_ORDER` (map `bookUrl -> newestFirst` per buku, disimpan sebagai records encoding, fallback ke `newestFirst` global). View state `library.shelves`/`library.smartShelf` memakai default shelf hanya saat key belum tersimpan; pilihan user (termasuk All) tetap menang.
- Key settings Updates: `GLOBAL_APP_LIBRARY_LAST_RUN_AT`/`_FAILED`, ringkasan run terakhir `GLOBAL_APP_LIBRARY_LAST_CHECKED`/`_UPDATED`/`_FAILED`/`_SKIPPED` (int, default 0; diisi `LibraryUpdateScheduler.recordRun`), cakupan update `GLOBAL_APP_LIBRARY_UPDATE_SCOPE` (`LibraryUpdateScope`: `All`/`Reading`, fallback `All`), dan app updater `GLOBAL_APP_UPDATER_LAST_CHECKED_AT` (long), `GLOBAL_APP_UPDATER_SKIPPED_VERSION` (string, tag yang di-skip), `GLOBAL_APP_UPDATER_REMIND_AT` (long, snooze "Remind me later" 72 jam); riwayat run `GLOBAL_APP_LIBRARY_RUN_HISTORY` (maks 10 record `LibraryRunRecord`), buku di-mute `GLOBAL_APP_LIBRARY_MUTED_BOOKS` (list bookKey), auto-download `GLOBAL_APP_LIBRARY_AUTO_DOWNLOAD`, jam tenang `GLOBAL_APP_LIBRARY_QUIET_HOURS`/`_QUIET_START_HOUR`/`_QUIET_END_HOUR`, `GLOBAL_APP_LIBRARY_ERRORS_ONLY`, digest `GLOBAL_APP_LIBRARY_DAILY_DIGEST`/`_DIGEST_LAST_DAY`/`_DIGEST_CHECKED`/`_DIGEST_UPDATED`/`_DIGEST_FAILED`/`_DIGEST_NEW_CHAPTERS`; semua direset `resetUpdatesDefaults` dan ikut `settings.json` backup. Preferensi unduhan `GLOBAL_APP_DOWNLOAD_WIFI_ONLY`/`GLOBAL_APP_DOWNLOAD_CHARGING_ONLY` (default false; mengatur constraint WorkManager `NetworkType.UNMETERED` dan `setRequiresCharging`; ikut `settings.json` backup, tidak direset `resetUpdatesDefaults`). Interval library minimal 6 jam (best effort, WorkManager/Doze bisa menunda). Kesehatan sumber (`LibraryUpdateScheduler.sourceHealth`) hanya in-memory per run, tidak dipersist. Rute notifikasi/in-app diantrekan di SharedPreferences privat `app_routes` (`pending_routes`, wire format base64 per field) oleh `RouteActivity` (ditulis `commit()` di IO; rute tanpa aksi tidak diantrekan) lalu dikonsumsi/dihapus `MainActivity` di IO; ack hanya memajukan head yang cocok dengan identitas generasi; bukan data user dan tidak ikut backup. Digest harian tertunda dijadwalkan ulang saat izin notifikasi diberikan, `ON_RESUME`, dan startup.
- Key lama `DOWNLOAD_KEEP_MANGA_CACHE`, `DOWNLOAD_PAGES_AFTER_VIEW`, `LIBRARY_SOURCE_STRIP`, `MASS_ADD_DELAY_MS` tidak lagi dibaca/ditulis; store lama dan `settings.json` backup lama yang memuatnya tetap aman (diabaikan).
- Settings ikut backup (`settings.json`), termasuk pilihan user; kunci API hanya ikut bila `backupIncludeApiKeys = true` (default `false`).
- `CompatibleProfile` menyimpan endpoint OpenAI-compatible (nama, baseUrl, model, key, override timeout/attempts/chars/concurrency/output).
- String JSON untuk backup/ekspor memakai `BackupJson`; jangan ganti nama field tanpa migrasi/kompatibilitas baca lama.

## Backup, restore, export

- Backup zip (`BackupService.kt`): entri pertama wajib `manifest.json` (`EIReader` backup manifest), lalu `settings.json`, `reader.json`, `settings/plugin-kv.json`, `settings/local-sources.json`, `database/eireader.db`, `files/...`, `plugins/...`. Arsip lama dengan `database/mirutime.db` tetap didukung.
- Containment: `BackupService.resolve()` menolak path yang keluar dari `filesDir` (bukan seluruh direktori data app; `shared_prefs/` dan `no_backup/` sengaja tidak ikut); `files/_external/<bookId>/<kind>/<file>` hanya untuk arsip lama.
- Restore (`BackupRestoreService.kt`) memakai journal/staging dan `recoverInterruptedRestore()` saat startup; restore live tetap lewat `BackupOperationService`/Settings dan memanggil `app.awaitStartup()` agar tidak recovery ganda.
- `BackupOptions.includeApiKeys` default `false`; restore tanpa kunci tidak menghapus kunci yang ada di device (`withApiKeysFrom()`).
- Export portable terpisah:
  - Kunci API: `ProviderKeysVault.kt`, format `ei-reader/provider-keys` v1, AES-256-GCM + PBKDF2-HMAC-SHA256 210.000 iterasi, passphrase ≥8 karakter tidak disimpan, import hanya menimpa slot yang ada, batas ukuran 1.000.000 karakter.
  - Glossary: `GlossaryTransfer.kt`, `version = 1`, batas 1.000 term/1.000.000 karakter, dedupe case-insensitive.
  - Log support: `DiagnosticsSummary.kt` + redaksi di `ErrorReportRedactionTest`; header environment tanpa key/cookie/URL penuh.

## Aturan perubahan data

- Perubahan skema Room wajib migrasi + tes round-trip; jangan hapus kolom/rename tabel tanpa migrasi.
- Jangan rename `eireader.db`, nama prefs, key settings, atau format backup yang sudah dirilis.
- Data sensitif (key API, kredensial OPDS, cookie) tidak boleh masuk log, backup default, atau export tanpa enkripsi/passphrase.
- Jangan menaruh file di luar `filesDir`/`noBackupFilesDir` tanpa alasan; hapus data user lewat fitur Data/Storage yang ada.
- Tes relevan: `:eireader-data:jvmTest`, `app/src/test/.../features/settings/data/*`, `app/src/androidTest/.../backup/*` (instrumented), `ProviderKeysVaultTest`, `GlossaryTransfer*`, `Backup*Test`.
