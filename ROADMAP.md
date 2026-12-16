# Roadmap & backlog — EI Reader

Catatan terbuka. Urut prioritas; centang saat selesai.

## Belum dikerjakan

- [ ] **Push tag `v*` belum memicu `release.yml`.** Tag `v0.1.17` di-push tapi nol run Actions (workflow aktif, CI manual jalan). Rilis v0.1.17 dibangun lokal dengan keystore `C:\Users\Sunless\WorkSpace AI\.keystores\ei-reader`. Perlu dicek di tab Actions apakah perlu approve/enable workflow fork, lalu uji dengan tag percobaan (guard versi menolak tag yang tidak cocok, jadi aman).
- [ ] **Flavor `manga` belum pernah dibangun/dirilis.** `app/src/manga/`, `MangaModels/*.onnx` (~247 MB). Kode OCR/terjemahan manga sudah ada.
- [ ] **README masih "tahap rebranding"** (`README.md:12`); belum ada CHANGELOG di repo.
- [ ] **Nol verifikasi runtime di device.** Tidak ada device/emulator: TTS, OPDS, backup/restore, manga belum diuji fork ini.
- [ ] **Sinkronisasi upstream** (HnDK0/MiruTime) belum punya prosedur merge/triage.

### Belum tercatat sebelumnya (ditemukan 2026-12-16)

- [ ] **Limit masih global, bukan per profil.** `timeoutSeconds`/`maxAttempts`/`maxCharsPerRequest`/`chunkConcurrency` satu set untuk semua provider: gateway gratis (600 s, 1500 char, concurrency 1) dan OpenRouter berbayar (180 s, 6000 char, 8) tidak bisa dipakai bergantian tanpa mengubah setting tiap kali. Pindahkan ke `CompatibleProfile`.
- [ ] **`maxOutputTokens` tidak ada di UI.** Hanya bisa lewat prefs; padahal nilai ini menentukan ukuran output yang dikirim balik model, dan auto budget `llmMaxChars` (≈8.800 char untuk 4096 token) terlalu besar untuk provider context 4k–8k token — penyebab utama 504/timeout di gateway gratis.
- [ ] **Timeout chunk tidak di-bisect.** `KeyedHttpExecutor` mengulang body yang sama sampai `maxAttempts`; untuk gateway lambat, memotong chunk (seperti `Truncated`) lebih masuk akal daripada mengulang 8.800 karakter.
- [ ] **Import kunci memakai `id` profil dari berkas apa adanya.** Id `p2` di berkas akan menimpa `p2` lokal meski baseUrl-nya beda, sehingga nama/model/kunci tercampur. Cocokkan baseUrl atau alokasikan `newProfileId` baru.
- [ ] **Tidak ada cara menghapus kunci.** Import tidak pernah mengosongkan slot (sengaja), dan layar Provider API keys belum punya "hapus semua kunci"; pengguna hanya bisa menimpa manual per provider.
- [ ] **Translation memory belum bisa export/import** (glossary sudah): pindah HP kehilangan cache 5.000 blok. Juga belum ada batas per buku.
- [ ] **`ProviderKeysFile.version` belum dipakai untuk migrasi.** Decode menerima versi ≤ sekarang, tapi belum ada jalur upgrade/tes untuk format lama.
- [ ] **Tidak ada test layar Provider API keys** (hanya unit test vault) dan belum ada panduan angka setting provider gratis di README/docs.
- [ ] **Belum ada checklist rilis berikutnya**: naikkan `appVersionName`/`versionCode`, CHANGELOG, tag, build lokal, sha256, aset + catatan rilis di dua repo.

### Sisa temuan audit 2026-12-16 (belum dikerjakan, urut risiko)

- [ ] `network_security_config.xml` mengizinkan cleartext global (sengaja: Ollama/LM Studio HTTP + sumber plugin HTTP). Batasi ke `domain-config` localhost/LAN kalau bukan lagi syarat.
- [ ] Backup manual default `includeApiKeys = true` (keputusan awal: jaga perilaku lama). Zip berisi kunci API polos — pertimbangkan default `false`.
- [ ] `BackupService.resolve()` memakai path absolut dari DB apa adanya: plugin yang menulis `copyPath` aneh bisa menarik file di luar `filesDir` ke zip. Perlu containment + test.
- [ ] `TranslationController.lookupTranslationMemory` jalan di thread pemanggil (main saat reader); TM 5k entri bisa jank/ANR. Pindah ke `Dispatchers.IO`.
- [ ] Glossary editor: row di-key pakai index dan term dicari via `indexOf` (data class equality) — dua term identik saling menimpa. Perlu id stabil.
- [ ] Glossary tidak masuk `translationConfigKey`: edit/import term tidak menyegarkan chapter yang sudah diterjemahkan.
- [ ] OPDS credential plaintext JSON; nama folder cover NoveLA tidak dibatasi panjang; flavor plain/manga berbagi `applicationId` + `versionCode`.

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
- [x] Rilis bertanda tangan `v0.1.17`: keystore RSA 4096 + secret repo, `assemblePlainRelease` (R8), APK `dev.eireader.app` universal ditandatangani fingerprint `6ca0e140…a9a99`, dipublikasikan di `rickyond/ei-reader` (release non-draft supaya cek update melihatnya).
- [x] Audit keamanan/CI: action dipin ke commit SHA, `persist-credentials: false`, guard tag vs `appVersionName`, kunci Google PA bawaan dihapus (BYO key), import glossary dibatasi ukurannya, `custom.properties`/`*.jks` di-gitignore.
- [x] Export/import kunci API provider sebagai berkas terpisah: `ProviderKeysVault.kt` (AES-256-GCM + PBKDF2-HMAC-SHA256 210k iterasi, salt/IV acak, isi tidak memuat nama provider atau potongan kunci), layar `Settings → Translation → Provider API keys`, passphrase tidak disimpan, import hanya menimpa slot yang ada di berkas (tidak menghapus kunci lain).
- [x] Rilis build debug `v0.1.17-plain-debug` ke repo private `rickyond/ei-reader-builds`.
- [x] Berkas kunci API ikut membawa endpoint dan model: `profileDetails` (nama/baseUrl/model/kunci per profil) + `endpoints` (model & baseUrl provider tunggal), supaya restore di HP baru tidak perlu mengetik ulang; import membuat profil yang belum ada.
- [x] Batas waktu chapter mengikuti slider timeout (`chapterBudget` = maks 300 s atau 2× timeout): sebelumnya cap tetap 300 s membuat timeout di atas ~150 s tidak pernah berlaku.
