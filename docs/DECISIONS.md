# Keputusan & Invariant (ADR ringkas)

Keputusan di bawah sudah diambil dengan alasan. Jangan diubah tanpa analisis dampak + update tes/dokumen. Format: keputusan — alasan — file rujukan.

- **Fork, bukan app baru** - memanfaatkan engine terjemahan/queue/reader upstream yang sudah matang; fokus diferensiasi glossary per-buku + backup sadar key. Fork tetap GPL-3.0.
- **Nama lama dipertahankan di data** — `eireader.db`, nama prefs, format backup, nama key settings tidak di-rename karena backup/restore lama harus tetap terbaca. Identifier `mirutime` hanya di konstanta migrasi (`LegacyStorageMigration`, `LEGACY_DATABASE_ENTRY`).
- **Flavor `plain` dan `manga` berbagi `applicationId`** — pindah edisi tidak menghapus library; suffix versi (`-manga`, `-debug`) dibuang sebelum membandingkan tag update (`AppVersion.buildSuffixes`). Manga hanya dibangun di flavor `manga` karena engine NCNN/ONNX besar.
- **Tema rumah EI Atelier** — Material 3 dengan parchment/ink/emas + Alegreya/Noto; tema klasik tetap tersedia. Semua UI fitur memakai token `:ui-kit` dan wrapper `Ei*` (dijaga contract test).
- **Tanpa modal-in-modal** — alur bertingkat memakai route/sub-halaman; modal hanya satu lapis di akar layar. Menghindari bug tombol mati/back stack/IME.
- **Cleartext global diizinkan (sengaja)** — server LLM lokal (Ollama/LM Studio) dan plugin HTTP pengguna tidak punya TLS; `network_security_config.xml` mengizinkan cleartext, manifest tidak mengeset `usesCleartextTraffic` (satu sumber kebenaran).
- **Key API = BYO key** — kunci bawaan provider yang di-obfuscate upstream dihapus; pengguna memakai key sendiri atau provider gratis. Key tidak masuk log/backup default; export terenkripsi passphrase.
- **Backup default tanpa kunci API** — `includeApiKeys = false`; restore tanpa kunci tidak menghapus kunci device; path backup dibatasi ke data app.
- **OPDS credential disegel Android Keystore** — `ei1:` di `noBackupFilesDir/opds_credentials.json`; di JVM test memakai codec plaintext, berkas lama plaintext dimigrasi saat tulis.
- **Translation memory dihapus** - pemakaian ulang lintas chapter jarang terjadi (banyak entri hanya terpakai di 1 chapter); cache Room per chapter tetap, layar kelola/export/import dan `filesDir/translation-memory.tsv` dibuang.
- **Glossary tidak masuk `translationConfigKey`** — harvest term tiap chapter tidak boleh membatalkan cache; perubahan glossary memakai clock edit (`glossaryEditAt`) + `promptHash` untuk retranslate manual/compliance.
- **Glossary pasca-terjemah (`glossaryDrift`)** — prompt tidak menjamin istilah; drift diukur saat chapter diterjemahkan dan dilaporkan lewat toast/log.
- **Startup async (v1.2.10)** — recovery DB/file tidak boleh block `Application.onCreate`; `startupRecovery` di `appScope` ditunggu `awaitStartup()` oleh DB probe, worker, dan `BackupOperationService`. Settings di-load di IO; plugin bootstrap dan persistence setelah recovery.
- **Graph lazy di `EiShell`** — hanya graph dashboard yang di-resolve di frame pertama; graph Finder/video/exporter/migration/library dicari di destination masing-masing untuk menghindari main-thread disk/prefs.
- **Log via `EiLog`** — event stabil `event=<nama>`, tanpa data sensitif (body bab, query, URL penuh, cookie, token, key, path SAF); verbose hanya di debug.
- **Publish update lewat `releases/latest` repo `rickyond/ei-reader`** — draft release tidak boleh dipublikasikan sebelum diverifikasi; tag harus sama dengan `appVersionName`.
- **Docs kanonik di-track** — `AGENTS.md` + `docs/*.md` (kecuali riset pribadi) masuk repo agar AI/CI/kontributor melihat aturan yang sama; `ROADMAP.md` hanya backlog terbuka, `docs/HISTORY.md` menyimpan riwayat.
- **Verifikasi lokal Windows** — gate wajib jalan di Windows dan Linux/CI; path/URI di tes dihitung dari `File` yang sama, bukan literal `/data/...`.
