---
name: EI Reader Data Release
description: Panduan perubahan data/backup/storage dan proses rilis/build debug private ei-reader. Muat saat mengubah DB, prefs, backup/restore, export kunci/glossary/memory, atau saat bump versi, rilis, dan publish build private.
---

# EI Reader - Data & Release Router

Baca `docs/DATA_AND_STORAGE.md`, `docs/TESTING.md`, `RELEASE.md`, dan `docs/DECISIONS.md` sebelum mulai.

Data:
- Jangan rename `eireader.db`, nama prefs, key settings, atau format backup yang sudah dirilis; data lama harus tetap terbaca (`database/mirutime.db`, key legacy, arsip lama).
- Perubahan skema Room wajib migrasi + tes round-trip; `:eireader-data:jvmTest`.
- Jangan baca/tulis/cetak/commit `.env`, `custom.properties`, `*.jks`, `*.key`, `*.pem`, `*.local.enc.txt`; jangan taruh key/kredensial di log, backup default, atau export tanpa enkripsi/passphrase.
- `includeApiKeys` default `false`; restore tanpa kunci tidak menghapus kunci device; path backup dibatasi ke data app.
- `awaitStartup()` wajib di entry point non-UI sebelum akses DB/settings/plugin.

Gate data: `.\gradlew.bat :eireader-data:jvmTest :app:testPlainDebugUnitTest` (+ tes `features/settings/data`, `ProviderKeysVaultTest`, `TranslationMemoryTest`, `Glossary*`).

Rilis:
1. Update dokumen (`docs/FEATURES.md`, `docs/HISTORY.md`, `docs/TESTING.md` bila perlu) + gate rilis di `RELEASE.md`.
2. Bump `appVersionName` di `app/build.gradle.kts`; commit `chore(release): vX.Y.Z` terpisah; push `origin main`.
3. Rilis publik HANYA jika diminta: push tag `vX.Y.Z`, `gh workflow run release.yml --repo rickyond/ei-reader --ref vX.Y.Z`, verifikasi draft, publish.
4. Build debug private: `.\gradlew.bat :app:assemblePlainDebug`, verifikasi `aapt2 dump badging` = `dev.eireader.app.debug` + `versionName <versi>-debug`, buat release `vX.Y.Z-plain-debug` di `rickyond/ei-reader-builds` dengan asset bernama tepat `app-plain-debug.apk` (sertakan sha256 di catatan).
5. Install ke emulator (AVD `ei-reader`) lalu restart app; ukur cold start sesuai `docs/TESTING.md`.

Jangan publish rilis publik tanpa permintaan eksplisit.
