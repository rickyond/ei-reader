# Roadmap & backlog — EI Reader

Catatan terbuka. Urut prioritas; centang saat selesai.

## Belum dikerjakan

- [ ] **App version masih versi upstream.** `app/build.gradle.kts:27` `1.0.9`, padahal tag rilis `v0.1.x`. `AppUpdateChecker` (`:162`) membandingkan tag vs versi app, jadi notifikasi update tidak pernah muncul. Perlu: `appVersionName` = versi rilis + cek ulang perbandingan tag.
- [ ] **Build release bertanda tangan.** `signingConfigs.release` hanya aktif bila properti keystore tersedia; yang dirilis masih `plainDebug` (debuggable, tanpa R8). Perlu: keystore lokal + `assemblePlainRelease`, simpan APK di release.
- [ ] **Flavor `manga` belum pernah dibangun/dirilis.** `app/src/manga/`, `MangaModels/*.onnx` (~247 MB). Kode OCR/terjemahan manga sudah ada.
- [ ] **README masih "tahap rebranding"** (`README.md:12`); belum ada CHANGELOG di repo.
- [ ] **Glossary belum bisa export/import terpisah**, translation memory belum punya layar kelola (hanya ikut backup settings).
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
