# Roadmap & backlog - EI Reader

Hanya berisi pekerjaan terbuka. Riwayat perubahan dan keputusan ada di `docs/HISTORY.md` dan `docs/DECISIONS.md`. Perbarui file ini saat item dimulai/selesai; detail kecil jangan ditumpuk di sini.

## Terbuka

- [ ] **Push tag `v*` belum memicu `release.yml`.** Sejak v0.1.18 rilis dibangun lewat `gh workflow run release.yml --repo rickyond/ei-reader --ref vX.Y.Z` (`workflow_dispatch`, guard tag vs `appVersionName`). Cek setelan Actions repo agar trigger tag bekerja otomatis.
- [ ] **Build manga belum diuji runtime di device.** APK flavor `manga` (ONNX/NCNN) belum pernah dijalankan di device/emulator fork ini; jadwalkan QA setelah build stabil.
- [ ] **Tes layar Provider API keys** baru sebatas unit test vault/editor; tambahkan instrumented/UI test alur buka layar, import/export, dan hapus semua kunci.
- [ ] **Audit dokumen berkala** setiap rilis: pastikan `AGENTS.md` + `docs/*` masih cocok dengan kode; update di commit yang sama bila ada aturan/komponen/route/key baru.
- [ ] **Restore: "Back up current state first" (snapshot otomatis sebelum restore).** Sempat direncanakan di Backup wave 2B tetapi di-skip; saat ini restore hanya bisa dibatalkan sebelum mulai dan tidak membuat backup pra-restore otomatis. Pertimbangkan snapshot `.part`/auto sebelum `BackupRestoreService` mengganti data bila user belum punya backup terbaru.

## Catatan

- Gate & QA: `docs/TESTING.md`. Rilis: `RELEASE.md`. Keputusan yang tidak boleh diubah: `docs/DECISIONS.md`.
- Backlog besar yang sudah selesai tetap terdokumentasi di `docs/HISTORY.md` + GitHub Releases.
