# Roadmap & backlog — EI Reader

Catatan terbuka. Urut prioritas; centang saat selesai.

## Belum dikerjakan

- [ ] **Build release bertanda tangan.** `.github/workflows/release.yml` sudah membangun `assemblePlainRelease` + R8 saat tag `v*` di-push, tapi butuh secret `SIGNING_KEY`/`KEY_STORE_PASSWORD`/`ALIAS`/`KEY_PASSWORD` yang belum diisi. Yang dirilis manual masih `plainDebug`. Perlu: buat keystore, isi secret, dan jalur rilis lewat workflow (bukan `gh release create` APK debug).
- [ ] **Flavor `manga` belum pernah dibangun/dirilis.** `app/src/manga/`, `MangaModels/*.onnx` (~247 MB). Kode OCR/terjemahan manga sudah ada.
- [ ] **README masih "tahap rebranding"** (`README.md:12`); belum ada CHANGELOG di repo.
- [ ] **Nol verifikasi runtime di device.** Tidak ada device/emulator: TTS, OPDS, backup/restore, manga belum diuji fork ini.
- [ ] **Sinkronisasi upstream** (HnDK0/MiruTime) belum punya prosedur merge/triage.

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
