---
name: EI Reader Dev
description: Aturan kerja proyek ei-reader (Android Kotlin/Compose): dokumen wajib dibaca, invariant keras, gate verifikasi, dan checklist Definition of Done. Muat setiap kali mengubah kode di repo ei-reader.
---

# EI Reader - Dev Router

Sebelum mengubah kode di `ei-reader`, lakukan ini:

1. Baca `AGENTS.md` di root repo.
2. Baca dokumen area:
   - alur/startup/DI/navigasi -> `docs/ARCHITECTURE.md`
   - UI/token/komponen/string -> `docs/DESIGN_SYSTEM.md`
   - DB/prefs/backup/export -> `docs/DATA_AND_STORAGE.md`
   - fitur/route/status -> `docs/FEATURES.md`
   - gate/emulator/perf -> `docs/TESTING.md`
   - keputusan yang tidak boleh diubah -> `docs/DECISIONS.md`
3. Baca 2-3 file tetangga dan cari simbol dengan `rg`; jangan menebak nama API, key, route, atau string resource.
4. Implementasi diff terkecil yang konsisten dengan pola sekitar. Jangan tambah dependency/abstraksi yang tidak diminta.
5. Tambah/ubah tes regresi dan string di semua 11 locale bila relevan.
6. Update dokumen terkait di commit yang sama sesuai tabel Definition of Done di `AGENTS.md`.
7. Jalankan gate area (minimal `.\gradlew.bat :translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest :app:testPlainDebugUnitTest :app:assemblePlainDebug` untuk perubahan app). Untuk diff besar/keamanan minta `@reviewer`.

Invariant penting:
- Jangan rename `eireader.db`, nama prefs, format backup, package/modul, atau hapus atribusi GPL-3.0/HnDK0.
- Jangan baca/tulis/commit `.env`, `custom.properties`, `*.jks`, `*.key`, `*.pem`, `*.local.enc.txt`.
- Entry point non-UI (worker/service) wajib `awaitStartup()`; jangan menambah disk/SharedPreferences ke main thread atau graph eager di `EiShell`.
- Log via `EiLog` dengan `event=...`, tanpa data sensitif.

Jangan commit/push tanpa diminta; rilis mengikuti `RELEASE.md`.
