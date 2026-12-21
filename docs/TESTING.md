# Testing & QA

Gunakan perintah Windows `.\gradlew.bat` (Linux/macOS/CI: `./gradlew`). Pilih gate sesuai area; gate rilis penuh ada di `RELEASE.md`.

## Gate per area

| Area | Perintah minimal |
|---|---|
| Perubahan app umum | `:translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest :app:testPlainDebugUnitTest :app:assemblePlainDebug` |
| UI/style/komponen/string | Tambah `:ui-kit:testDebugUnitTest`; contract test app sudah termasuk di `:app:testPlainDebugUnitTest` (`UiTokenContractTest`, `MaterialControlContractTest`, `InputStandardContractTest`, `ReleaseQaContractTest`, `StringResourceParityTest`, `ArchitectureBoundaryTest`, `DependencyBoundaryTest`) |
| Data/backup/storage | `:eireader-data:jvmTest` + tes app `features/settings/data` dan `ProviderKeysVaultTest`/`TranslationMemoryTest`/`Glossary*` |
| Reader/TTS | `:feature-reader:testDebugUnitTest :feature-tts:testDebugUnitTest :core-reader-model:test` |
| Lint modul | `:<module>:lintDebug` atau `:app:lintPlainDebug` |
| Flavor manga | `:manga-engine:testDebugUnitTest :manga-translate:testDebugUnitTest :manga-vision:testDebugUnitTest :app:assembleMangaDebug` (lihat CI) |

Catatan CI (`.github/workflows/ci.yml`): CI hanya jalan untuk PR + `workflow_dispatch`, tidak untuk push ke `main`. Gate lengkap + lint + debug build ada di CI; release di `release.yml`.

Contract test penting:
- `ArchitectureBoundaryTest` / `DependencyBoundaryTest`: batas impor dan dependency.
- `UiTokenContractTest`: larangan literal radius/warna/fontSize/fontFamily di UI fitur.
- `MaterialControlContractTest`: larangan kontrol Material mentah di UI fitur.
- `InputStandardContractTest`: field teks wajib wrapper `Ei*`.
- `ReleaseQaContractTest`: target sentuh 48dp, tab 64dp, header wrap large-text.
- `StringResourceParityTest`: semua 11 locale + plural CLDR harus sama key-nya.
- `ui-kit` test: `ThemeContrastTest`, `EiControlsContractTest`, `SheetStandardTest`, `SettingsDesignContractTest`, dll.

Setiap bug fix wajib tes regresi; test kosong/skip semua tidak dihitung lulus.

## QA emulator (AVD `ei-reader`)

Lingkungan ini: emulator `emulator-5554`, AVD `ei-reader`; gunakan `adb` dari `$env:ANDROID_HOME\platform-tools` atau PATH (helper UI lokal opsional di luar repo).

```powershell
$adb = if ($env:ANDROID_HOME) { Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe' } else { 'adb' }
& $adb install -r app/build/outputs/apk/plain/debug/app-plain-debug.apk
& $adb logcat -c
& $adb shell am force-stop dev.eireader.app.debug
& $adb shell am start -W -n dev.eireader.app.debug/dev.eireader.app.MainActivity
& $adb logcat -d -v time | Select-String 'FATAL|strict-mode|Skipped|EIReader.'
```

- Package debug: `dev.eireader.app.debug`, versionName `<versi>-debug`.
- Cold start: ukur `TotalTime` dari `am start -W` (3x setelah install untuk angka stabil; hitungan pertama setelah install lebih lambat).
- StrictMode debug: log tag `EIReader.strict-mode`; `allowed policy violation` hanya untuk allowlist di `EiApp.STRICT_MODE_ALLOWLIST` (`MainActivity`, `ImageLoaderFactoryKt.buildImageLoader`). Violation baru harus diperbaiki, bukan di-allowlist tanpa alasan.
- Jank: cek `Choreographer` `Skipped N frames` di logcat; navigasi tab (Dashboard/Library/Finder/Settings) dan buka buku untuk smoke.

## Protokol ukur startup / perf

1. Instrumentasi sementara hanya di worktree, jangan commit log timing (`EiStartup`) atau stack StrictMode.
2. Ukur baseline sebelum perubahan (cold start `am start -W`, `Application.onCreate`, frame pertama, DB probe, komposisi shell/dashboard) lalu bandingkan sesudah perubahan.
3. Perubahan startup harus mempertahankan urutan di `docs/ARCHITECTURE.md`: recovery async ditunggu DB probe + worker/service, settings dibaca di IO, plugin bootstrap setelah recovery, persistence setelah settings restore.
4. Untuk perubahan UI berat, cek StrictMode main-thread disk/SharedPreferences; pindahkan konstruksi graph/IO ke `appScope`/destination lazy, bukan allowlist baru.
5. Sebelum selesai: hapus instrumentasi sementara, rebuild, install, uji 3x cold start + navigasi tab, catat hasil di laporan.

## Workflow rilis & debug private

Ikuti `RELEASE.md`:
- Rilis publik: bump `appVersionName`, commit `chore(release): vX.Y.Z`, push main + tag `vX.Y.Z`, jalankan `gh workflow run release.yml --repo rickyond/ei-reader --ref vX.Y.Z` (draft release → verifikasi → publish).
- Build debug private: `.\gradlew.bat :app:assemblePlainDebug`, verifikasi `aapt2 dump badging` (`dev.eireader.app.debug`, `<versi>-debug`), buat release `vX.Y.Z-plain-debug` di `rickyond/ei-reader-builds` dengan asset `app-plain-debug.apk`.
- Jangan publikasikan rilis publik tanpa permintaan eksplisit.
