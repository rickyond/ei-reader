# Roadmap & backlog — EI Reader

Catatan terbuka. Urut prioritas; centang saat selesai.

## Belum dikerjakan

- [ ] **Push tag `v*` belum memicu `release.yml`.** Tag `v0.1.17` dan `v0.1.18` di-push tapi nol run Actions; push ke `main` juga tidak memicu CI (memang disengaja di `ci.yml`). Sejak v0.1.18 rilis dibangun lewat `gh workflow run release.yml --ref vX.Y.Z` (`workflow_dispatch` ditambahkan, guard tag vs `appVersionName` tetap jalan). Akar masalah trigger tag masih perlu dicek di setelan Actions repo.
- [ ] **Build manga belum diuji runtime.** Rilis v0.1.18 menyertakan `EIReader-v0.1.18-experimental-manga-universal.apk` dari CI (ONNX/NCNN ikut), tapi belum pernah dijalankan di device.
- [x] ~~README masih "tahap rebranding"~~ — bagian Status sekarang menyebut rilis bertanda tangan (Releases sebagai changelog), repo build debug, dan `RELEASE.md`; tidak ada file CHANGELOG terpisah karena catatan rilis GitHub sudah memuat per versi.
- [ ] **Nol verifikasi runtime di device.** Tidak ada device/emulator: TTS, OPDS, backup/restore, manga belum diuji fork ini.
- [ ] **Sinkronisasi upstream** (HnDK0/MiruTime) belum punya prosedur merge/triage.

### Belum tercatat sebelumnya (ditemukan 2026-12-16)

- [ ] **Tidak ada test layar Provider API keys** (hanya unit test vault).

### Temuan audit 2026-12-17

Audit sebelum rilis v0.1.18: gate modul + lint + suite app hijau (1905 tes; 21 gagal baseline
Windows saat itu, semuanya fixture separator path, ditutup di v0.1.24). Enam defect nyata diperbaiki, masing-masing dengan tes regresi.

- [x] ~~Import kunci API bisa menaruh kunci gateway lain ke profil lokal~~ — peta `profiles`
  (id→kunci) tidak lagi dipakai saat berkas punya `profileDetails` untuk id itu; kunci gateway B
  tidak lagi terkirim ke host A.
- [x] ~~Switch "Sertakan kunci API" tidak sampai ke service backup~~ — `backupIntent()` dan
  `fromIntent()` tidak membawa `includeApiKeys`, jadi opt-in user hilang dan arsip selalu tanpa
  kunci.
- [x] ~~`resolve()` backup berakar di direktori data app, bukan `filesDir`~~ — baris DB crafted
  bisa mengemas `shared_prefs/mirutime_settings.xml` (kunci API plaintext) dan
  `no_backup/opds_credentials.json`. Sekarang hanya isi `filesDir` yang boleh masuk arsip.
- [x] ~~Restore arsip tanpa kunci menghapus kunci yang masih ada di device~~ — `withApiKeysFrom()`:
  slot kosong di arsip berarti "tidak dikemas", bukan "dikosongkan"; kunci yang dibawa arsip tetap
  menang.
- [x] ~~Timeout per profil tidak pernah berlaku~~ — budget chapter memakai
  `effectiveRequestTimeoutSeconds()` (profil aktif menang atas global), bukan `AppSettings.timeoutSeconds`.
- [x] ~~Tulis translation memory masih memegang monitor saat I/O file~~ — baris di-snapshot di
  bawah lock lalu ditulis di thread writer; append yang kalah balapan dengan `clearAll()` menghapus
  berkas yang baru dibuatnya, tidak menghidupkannya kembali.

Masih terbuka (bukan defect, butuh infra): tes `KeystoreCodec` (butuh instrumented test), tes
round-trip intent backup (butuh `Context`), dan tes yang membuktikan arsip default tanpa kunci.

#### Putaran kedua (area yang belum diaudit)

- [x] ~~Intent terjemahan hilang saat provider/target/prompt berubah~~ — runner menulis baris lama
  `CANCELLED` dan tidak ada yang meng-enqueue ulang, jadi chapter terunduh berhenti permanen. Kini
  baris di-arm ulang ke config aktif (`PENDING`, sourceHash `PENDING_SOURCE_HASH`) sebelum yang lama
  dibatalkan, kecuali chapter itu sudah page-chapter atau sudah COMPLETE untuk config baru.
- [x] ~~Prerelease dibandingkan leksikografis~~ — `"rc10" < "rc2"`. `comparePrerelease` memecah
  identifier per `.`/`-`, angka dibandingkan sebagai angka (semver precedence).
- [x] ~~Tag rilis tak terbaca dianggap "sudah terbaru"~~ — `isNewerOrNull` membedakan "tidak bisa
  dibandingkan" (kini `AppUpdateResult.Error`) dari "tidak lebih baru".
- [x] ~~`cardStyle` menumpang key legacy `LIBRARY_SOURCE_STRIP_POSITION`~~ — key sendiri
  `LIBRARY_CARD_STYLE`, nilai key lama tetap dibaca sekali lalu ditulis ulang di key baru.
- [ ] `sourceStrip` masih field mati di `PersistedSettings`/`AppSettings` (ditulis, tidak dipakai
  renderer). Bukan crash; hapus saat menyentuh layar library berikutnya.

Area yang diperiksa dan bersih: `translator/` chunking/bisect/cooldown, `KeyedHttpExecutor` 429,
EPUB export + retranslate, `DownloadEngine`/`DownloadWorker` state machine, manifest
(`exported` hanya `MainActivity`), flavor manga (resource + manifest), logging kunci/body.

### Temuan audit 2026-12-16

Semua butir sudah ditutup: diperbaiki, atau terbukti sengaja dengan bukti di kode (lihat bagian Selesai). Tidak ada butir terbuka.

- [x] ~~Glossary tidak masuk `translationConfigKey`~~ — sengaja: harvest menambah term tiap chapter, dan kunci yang ikut glossary membuat chapter selesai kembali ke teks original (Loading kosong) plus satu panggilan API per edit. Yang sudah ada: `promptContentHash` (translation memory) ikut glossary, jadi retranslate manual langsung memakai term baru. Kalau nanti perlu auto-refresh: tandai chapter stale, jangan ubah kunci.

## Selesai

- [x] Ikon launcher adaptive (v0.1.12).
- [x] Glossary per-buku + translation memory + harvest.
- [x] Log penyebab kegagalan chapter (v0.1.13).
- [x] Perbaikan timeout/cooldown/bisect chunk (v0.1.14).
- [x] Profil OpenAI-compatible ganda + tombol test provider (v0.1.15).
- [x] Logo dalam app (header) memakai mark yang sama dengan ikon launcher.
- [x] Toggle master glossary di Settings → Reading (v0.1.16).
- [x] Auto-detect istilah masuk Term replacement sebagai rule nonaktif (v0.1.16).
- [x] Alasan gagal chapter tampil di reader (toast sekali per chapter) + retry lewat tombol retranslate.
- [x] Versi app selaras tag rilis: `appVersionName` 0.1.17, `versionCode` di-offset di atas 1.0.9 upstream, dan perbandingan tag mengabaikan suffix build (`-plain-debug`, `-debug`, `-manga`).
- [x] Quality gate hasil terjemahan: blok yang masih beraksara sumber (mayoritas) menggagalkan chapter dengan alasan jelas, bukan menyimpan teks sumber sebagai terjemahan. Sisa minoritas dicatat di log (`quality=passed/total`).
- [x] Failover antar profil OpenAI-compatible: endpoint aktif dulu, lalu profil tersimpan lain; auth/quota/rate-limit/network pindah ke profil berikutnya, error konten berhenti langsung.
- [x] Backup bisa tanpa API key: switch "Sertakan kunci API" di Settings → Backup + `PersistedSettings.withoutApiKeys()` (field legacy dan `compatibleProfiles[].keys`) benar-benar mengosongkan kredensial di zip.
- [x] Export/import glossary per buku (JSON, additive, dedupe case-insensitive) lewat menu di layar glossary.
- [x] Switch glossary per buku: matikan pemakaian term untuk satu buku tanpa menghapusnya; flag tersimpan di settings dan ikut backup.
- [x] Layar kelola translation memory: jumlah entri, cari teks terjemahan, hapus per entri, dan "Hapus semua" dengan konfirmasi (route Settings → Translation → Translation memory).
- [x] Rilis bertanda tangan `v0.1.18` (CI, `workflow_dispatch` pada tag): tiga APK diverifikasi sertifikat `6ca0e140…a9a99` + ABI, mapping R8 dan core Maven ikut, release dipublikasikan di `rickyond/ei-reader` dengan daftar sha256. Build debug `v0.1.18-plain-debug` di `rickyond/ei-reader-builds`.
- [x] Rilis bertanda tangan `v0.1.17`: keystore RSA 4096 + secret repo, `assemblePlainRelease` (R8), APK `dev.eireader.app` universal ditandatangani fingerprint `6ca0e140…a9a99`, dipublikasikan di `rickyond/ei-reader` (release non-draft supaya cek update melihatnya).
- [x] Audit keamanan/CI: action dipin ke commit SHA, `persist-credentials: false`, guard tag vs `appVersionName`, kunci Google PA bawaan dihapus (BYO key), import glossary dibatasi ukurannya, `custom.properties`/`*.jks` di-gitignore.
- [x] Export/import kunci API provider sebagai berkas terpisah: `ProviderKeysVault.kt` (AES-256-GCM + PBKDF2-HMAC-SHA256 210k iterasi, salt/IV acak, isi tidak memuat nama provider atau potongan kunci), layar `Settings → Translation → Provider API keys`, passphrase tidak disimpan, import hanya menimpa slot yang ada di berkas (tidak menghapus kunci lain).
- [x] Rilis build debug `v0.1.17-plain-debug` ke repo private `rickyond/ei-reader-builds`.
- [x] Berkas kunci API ikut membawa endpoint dan model: `profileDetails` (nama/baseUrl/model/kunci per profil) + `endpoints` (model & baseUrl provider tunggal), supaya restore di HP baru tidak perlu mengetik ulang; import membuat profil yang belum ada.
- [x] Batas waktu chapter mengikuti slider timeout (`chapterBudget` = maks 300 s atau 2× timeout): sebelumnya cap tetap 300 s membuat timeout di atas ~150 s tidak pernah berlaku.
- [x] Limit per profil OpenAI-compatible: `timeoutSeconds`, `maxAttempts`, `maxCharsPerRequest`, `chunkConcurrency` di `CompatibleProfile` (0 = ikut global), diatur di dialog profil, dipakai resolver + tombol test provider, ikut tersimpan di settings dan berkas kunci; record lama tetap terbaca.
- [x] `maxOutputTokens` bisa diatur: slider baru di Advanced limits (0 = Auto) plus override per profil; auto budget `llmMaxChars` dibatasi 4.000 karakter (sebelumnya ≈8.800) supaya provider context 4k–8k token tidak kena 504; batas eksplisit pengguna tetap dihormati.
- [x] Timeout chunk di-bisect: `withProviderTimeout` menandai `TranslationFailure.timedOut`, executor LLM tidak mengulang body yang sama, dan `OpenAiCompatibleProvider` membelah chunk maksimal 3 level sebelum menyerah. Truncated tetap seperti sebelumnya.
- [x] Import kunci tidak lagi menimpa profil yang id-nya sama tapi endpoint-nya beda: record dicocokkan lewat baseUrl (abaikan kapital/spasi), endpoint berbeda dibuat sebagai profil baru dengan `newProfileId`; record lama tanpa baseUrl tetap menimpa slot seperti dulu.
- [x] "Hapus semua kunci" di layar Provider API keys: `clearProviderKeys()` mengosongkan 7 slot provider dan kunci tiap profil (profil, endpoint, model tetap), dengan dialog konfirmasi + toast jumlah slot yang dihapus.
- [x] Export/import translation memory (JSON, `ei-reader-memory.json`): `exportTranslationMemory`/`importTranslationMemory` + dua baris di layar Translation memory. Import menggabungkan per key (nilai dari berkas menang, owner chapter digabung), idempoten, batas 5.000 entri dan 10 juta karakter; pembacaan berkas dibatasi agar tidak OOM.
- [x] Migrasi versi berkas kunci: `decryptProviderKeys` memanggil `migrateProviderKeysFile` yang menaikkan versi ke format sekarang, membuang id kosong/duplikat, merapikan spasi nama/baseUrl/model, dan menjepit limit ke rentang UI (timeout 900, attempts 10, chars 50k, concurrency 32, output 8192). Versi lebih baru tetap ditolak sebelum migrasi.
- [x] Panduan angka setting untuk provider lambat/gratis di README (tabel timeout/attempts/chars/concurrency) dan catatan tuning yang sama di `docs/PROVIDERS.md`.
- [x] Checklist rilis di `RELEASE.md`: bump versi, gate lengkap, push tag, fallback build lokal bertanda tangan, verifikasi sertifikat/ABI/sha256, publikasi draft, build debug ke repo kedua. Termasuk error lint `PropertyEscape` dari `local.properties` yang gitignored.
- [x] Audit 2026-12-16 (lanjutan): `ProviderKeysScreen` memakai `OutlinedTextField` mentah (melanggar `InputStandardContractTest`) → diganti `MiruTextField(revealable = true)`; dua layar memakai `context.resources` → `LocalResources` (warning lint `LocalContextResourcesRead` hilang); `distributionSha256Sum` Gradle 9.6.0 dipin di `gradle-wrapper.properties`.
- [x] Batas translation memory per buku: tiap entri menyimpan `book`, `MAX_PER_BOOK` 3.000, buku yang lewat batas kehilangan barisnya sendiri (LRU) bukan baris buku lain; `put()` menerima `bookUrl` dari `TranslationRequest`, format berkas dapat field ke-4 (berkas lama tetap terbaca dengan book kosong), dan export/import ikut membawa book.
- [x] Containment backup: `BackupService.resolve()` mengembalikan `null` untuk path yang (setelah `canonicalFile`) keluar dari direktori data app, jadi `copyPath`/cover/body aneh dari DB tidak lagi menarik file luar ke zip; restore tetap memakai `_external/<bookId>/<kind>` untuk file di dalam data app tapi di luar `filesDir`. Tes baru: path di luar data app tidak masuk arsip.
- [x] Backup default tidak membawa kunci API: `BackupOptions.includeApiKeys`, `PersistedSettings.backupIncludeApiKeys`, dan `AppSettings` sekarang `false` (pengguna lama tetap memakai pilihan tersimpan; restore tanpa kunci membiarkan kosong). Tes: default `false` + arsip tanpa kunci, sedangkan `includeApiKeys = true` masih menulis kunci.
- [x] Tulis translation memory pindah ke thread sendiri: `TranslationMemory` memakai satu `newSingleThreadExecutor` (daemon `translation-memory-writer`) untuk append/rewrite, jadi `get`/`put` dari main thread hanya menyentuh map. `writeEpoch` membuat `clearAll()` tidak dihidupkan lagi oleh tulis yang tertunda; `flushWrites()` dipakai `clearForTests()` supaya tes reload tetap deterministik.
- [x] Glossary editor pakai posisi baris, bukan `indexOf`: dua term identik (harvest + ketik manual) dulu saling menimpa, jadi edit/hapus/toggle baris kedua mengubah baris pertama. `updateTermAt`/`removeTermAt` menerima index dari `items(withIndex)`, dengan cek batas kalau daftar berubah saat dialog terbuka.
- [x] OPDS credential tidak lagi plaintext: berkas `opds_credentials.json` di `noBackupFilesDir` ditulis sebagai `ei1:` + base64(IV||ciphertext) hasil AES-256-GCM dengan kunci Android Keystore yang tidak bisa diekspor dan ikut hilang saat reinstall, jadi salinan berkas tidak berguna di perangkat lain. Berkas plaintext dari versi lama tetap terbaca dan langsung disegel saat tulis berikutnya; kunci yang hilang/diganti membuat berkas dibaca sebagai kosong (bukan crash). Codec di-inject supaya tes JVM memakai plaintext; tes baru: round-trip tersegel + migrasi berkas lama, dan berkas yang tidak bisa didekripsi terbaca kosong.
- [x] Cleartext global di `network_security_config.xml` ditutup sebagai sengaja: server terjemahan lokal (Ollama/LM Studio) dan sumber plugin HTTP pengguna tidak punya TLS, dan `domain-config` tidak bisa menyatakan rentang IP LAN. Manifest tidak mengeset `usesCleartextTraffic` (satu sumber kebenaran).
- [x] Nama folder cover NoveLA ditutup dengan bukti: `novelaCoverFolderName` memakai Base64 hanya sampai 200 karakter lalu `h_<sha256 32>` (batas nama file 255 byte), dan `novelaCoverFolderCandidates` mencoba bentuk pra-`1263574c` yang tidak terpotong. Flavor plain/manga tetap berbagi `applicationId` secara sengaja: pindah edisi tidak menghapus library, dan `AppVersion.buildSuffixes` sudah membuang `-manga`/`-plain`/`-debug` sebelum membandingkan tag rilis.
- [x] Meter token per buku (v0.1.19): `OpenAiCompatibleProvider` mem-parse `usage` dari respons dan menjumlahkannya lintas chunk (chunk yang di-bisect karena timeout/truncated tetap dihitung), lalu `BatchTranslationResult.usage` → `ChapterTranslationResult.usage` → `TranslationUsageStore` (`filesDir/translation-usage.tsv`, 200 buku, LRU). Panel terjemahan reader menampilkan token buku itu; layar Translation memory menampilkan total semua buku. Provider tanpa laporan usage (Google/Yandex/DeepL) menyembunyikan baris itu, bukan menebak.
- [x] Ekspor log support diawali header environment teredaksi (`DiagnosticsSummary.kt`): versi/build/commit, device + API level, locale, provider dan pasangan bahasa, limit global, toggle glossary, serta tiap profil (id, nama, host saja, model, timeout/attempts/chars/concurrency/output). Tes memastikan kunci API di settings dan kredensial yang tertanam di `baseUrl` tidak ikut tertulis.
- [x] Cari di seluruh terjemahan (v0.1.20): `LibraryDao.searchTranslationBlocks` memindai `translation_blocks` dan join ke chapter + book, lalu hasilnya tampil di Settings → Translation dengan potongan teks di sekitar kata yang cocok; mengetuk hasil membuka chapter itu di reader. `%`, `_`, `\` di query dianggap teks (bukan wildcard), blok yang sama untuk dua provider dihitung satu, dan query dijalankan di IO setelah debounce 350 ms. Tes `TranslationSearchTest` (DB sungguhan) + `TranslationSnippetTest`.
- [x] Terjemahkan seluruh buku + resume (v0.1.21): tile "Terjemahkan semua" di bagian Tools menyimpan permintaan ke `filesDir/book-translations.txt` (URL Base64 per baris) sebelum pass mulai, lalu `ChapterBulkTranslator` menyerahkan tiap bab ke antrean FIFO yang sama. Kalau app ditutup di tengah pass, permintaan diputar ulang saat boot setelah plugin graph siap. Tombol yang sama menghentikan pass (job dibatalkan, permintaan dihapus); bab yang sudah masuk antrean tetap selesai, dan pesan toast menyebut itu. Permintaan dibersihkan saat tidak ada config atau semua bab termuat; bab yang gagal dimuat dicoba lagi pada peluncuran berikutnya. Tanpa kursor per bab: bab yang sudah diterjemahkan diserahkan ulang dan dilewati cache, jadi tidak ada bab yang terlewat. Tes `BookTranslationJobsTest`.
- [x] Cek kepatuhan glossary (v0.1.22, diperbaiki v0.1.24): tile "Pemeriksaan glosarium" di Tools membandingkan identitas cache tiap bab COMPLETE (`source`, `target`, `provider`, `promptHash`, `pipelineVersion`) dengan identitas yang akan dipakai sekarang, lalu mendaftar bab yang teksnya lebih tua dari edit glossary terakhir (`AppSettings.glossaryEditAt`, diisi `updateBookGlossary`/switch per buku hanya saat term benar-benar berubah). Hash prompt sengaja tidak memuat glossary - itu yang menjaga hasil harvest tidak membatalkan semua teks - jadi waktu edit adalah satu-satunya sinyal yang jujur. Tombol "Terjemahkan ulang bab usang" memakai `submitForced`: cache akan melewati bab itu karena identitasnya sama. Query `chapterTranslationIdentityRows(bookUrl)` memakai URL dari route (kunci library didekode di repository); baris FAILED dan chapter yang dihapus tidak dihitung. Tes `GlossaryComplianceTest` + `GlossaryComplianceQueryTest`.
- [x] Deteksi bahasa sumber per buku (v0.1.23): sheet Translator buku punya aksi "Deteksi bahasa sumber" yang membaca bab pertama lewat `documentForTranslation` lalu menebak bahasa dari skripnya (`detectSourceLanguage`: kana→ja, Han tanpa kana→zh, Hangul→ko, lalu Kiril/Arab/Thai/Devanagari/Ibrani/Yunani); hasilnya mengisi sisi source config buku itu dan langsung terlihat di pasangan bahasa. Teks Latin sengaja tidak ditebak (histogram huruf tidak memisahkan Inggris/Indonesia) dan hasil null menampilkan pesan untuk memilih manual, bukan menulis bahasa yang salah. Tes `SourceLanguageDetectorTest`.
- [x] Audit 2026-12-17 atas fitur meter token, diagnostics, cari terjemahan, terjemahkan seluruh buku, cek glossary, dan deteksi bahasa (v0.1.24): cek glossary sebelumnya tidak pernah menandai apa pun karena `promptHash` membuang glossary → sekarang memakai clock edit per buku + `submitForced` untuk retranslate; satu bab gagal tidak lagi menghentikan seluruh pass (per-bab `try/catch`, dicatat `unloaded`); `book-translations.txt` ditulis atomic (tmp + rename); daftar bab kosong menghapus permintaan yatim (exception listing tetap disimpan untuk resume); meter token menormalkan library key vs URL mentah lewat `bookKeyUrl` dan dibaca ulang tiap recomposition; `hostOf` memakai `java.net.URI` sehingga query string/kredensial tidak ikut di header log; pencarian memakai `SELECT DISTINCT` sebelum `LIMIT`; `BookTranslationJobs.isRequested` (dead code) dihapus. Diterima: usage dari percobaan timeout/truncated tidak dijumlah karena provider tidak mengirim laporan.
- [x] Gate hijau di Windows (v0.1.24): 22 tes yang dulu gagal hanya karena separator path kini lulus. Tiga defect portabilitas ditutup di kode, bukan dengan melonggarkan tes: `BookCoverStore.coverUri` menormalkan path sebelum `java.net.URI` (drive `C:\...` bukan path absolut bagi URI, jadi seluruh `BookCoverStoreTest`/`BookCoverResolverTest`/`CoverRefreshTest`/`ShelfSummaryCoverTest` melempar `URISyntaxException`), `BackgroundPresets` mengganti file preset lewat `moveIntoPlace` (rename di Windows menolak target yang sudah ada), dan tes fixture (`ArchitectureBoundaryTest`, `InlineChapterHtmlTest`, `PreparedChapterBodyTest`, `LibraryBackupPathsTest`) menghitung URI/path harapan dari `File` yang sama, bukan menuliskan `/data/...`. Gate sekarang: `:app` 1933 tes, `:mirutime-data:jvmTest` 206 tes, lint 0 error.
- [x] Translation memory lintas provider (v0.1.25): `translationMemoryKey` tidak lagi memuat `provider`, jadi berganti endpoint gratis memakai ulang teks yang sudah divalidasi, bukan membayar chapter yang sama dua kali. `promptHash` tetap ada karena di situlah gaya dan glossary yang menghasilkan teks ikut terbawa; `bookUrl`/`source`/`target` tetap memisahkan buku dan arah bahasa. Baris lama masih terbaca lewat `legacyTranslationMemoryKey` (hash format lama, dicoba sekali saat lookup) sehingga upgrade tidak mengosongkan memory. Tes: `TranslationMemoryTest` (identitas tanpa provider, key lama berbeda) + `TranslationControllerTest` (chapter kedua dengan provider lain selesai dari memory, engine tidak dipanggil).
- [x] Enforce glossary pasca-terjemah (v0.1.26): prompt hanya bisa meminta, bukan menjamin. Setelah chapter lolos quality gate, `glossaryDrift` membandingkan term glossary yang muncul di teks sumber dengan target wajibnya di hasil terjemahan (whole-word, case-insensitive). Pasangan dibaca dari prompt yang benar-benar dikirim (`glossaryPairsFromPrompt`), jadi switch per buku atau term nonaktif tidak memunculkan peringatan palsu. Hasilnya masuk `ChapterTranslation.glossaryDrift`, log `glossary-drift`, dan toast sekali per chapter di reader (`rd_glossary_drift_toast`, 11 locale). Batas: drift hanya terukur saat chapter diterjemahkan; chapter yang dimuat dari cache setelah restart tidak membawanya (butuh kolom DB, belum perlu). Tes `GlossaryDriftTest` + tes controller.
- [x] Tombol terjemahkan sinopsis di kartu About (v0.1.27): di Cakupan `Bab` sinopsis dulu selalu asli karena seluruh jalur metadata dijaga gerbang FULL. Sekarang `descriptionConfigFor` hanya melonggarkan gerbang itu untuk lane sinopsis (identitas kunci sama, jadi sinopsis yang sudah dibayar di FULL dipakai ulang), dan `submitDescription` mengirim satu unit (`DESCRIPTION_ID`) dengan kind `Description` sehingga `detailsLoaded` tetap false dan batch FULL berikutnya tetap jalan. Kartu About menampilkan sinopsis terjemahan dengan tautan `book_synopsis_original`/`book_synopsis_translation` untuk kembali ke aslinya, plus `book_translate_synopsis` selama belum ada (11 locale). Tombol manual disembunyikan di FULL karena jalur otomatis sudah menanganinya. Tes: `MetadataConfigTest` (lane sinopsis hidup di scope standar) + dua tes controller (hanya deskripsi yang dikirim, tap kedua tidak memanggil provider, batch FULL setelahnya tetap menerjemahkan judul).
- [x] Buang UI review mati (v0.1.28): `PluginBookDataProvider` selalu mengirim `reviews = emptyList()` dan tombol terjemah review hanya toast stub, jadi seksi READER NOTES, tab catatan di kartu bab (`BookChapterTabs`/`MiruTabPill`), model `BookReview`, fixture review di `FakeBookData`, dan delapan string review/notes di 11 locale dihapus. Header bab kembali satu baris; `notesCount`/`notesContent` hilang dari `ChaptersSection`, dan `formatRating` tetap dipakai strip statistik. Gate: `:app:compilePlainDebugKotlin`, `:app:testPlainDebugUnitTest`, `:app:lintPlainDebug` hijau.
- [x] Konsistensi empty state, pass 1 dari audit UI/UX (v0.1.29): `MiruEmptyState` baru di `ui-kit` (judul + deskripsi opsional + aksi opsional dalam satu `MiruCard`) menggantikan delapan varian tulis-sendiri. Dipakai di library (kini ber-CTA "Import local books"; sebelumnya buntu tanpa jalan masuk), dashboard, riwayat, update (dulu kartu berjudul dengan garis lalu ruang kosong), katalog sumber, dan katalog lokal. Dua label kosong identik di `DownloadsScreen`/`ManageExtensionsScreen` (`SectionMessage`) memakai `SettingsHint` supaya satu peran teks punya satu ukuran. Tanpa logika baru; verifikasi `:app:testPlainDebugUnitTest` + `:app:lintPlainDebug`.
- [x] Rilis stabil 1.0.0 (v1.0.0): garis 0.1.x ditutup sebagai rilis bertanda tangan pertama di `rickyond/ei-reader`; `versionCode` 1_010_000 tetap di atas 0.1.29 (1_000_129) sehingga update bisa dipasang. Gate penuh `release.yml` dijalankan ulang sebelum tag. Isi rilis: 0.1.19-0.1.29 (meter token, cari terjemahan, terjemahkan seluruh buku + resume, cek glossary, deteksi bahasa, audit 2026-12-17, translation memory lintas provider, enforce glossary, sinopsis, pembersihan UI mati, konsistensi empty state).
