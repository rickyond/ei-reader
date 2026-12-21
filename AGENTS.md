# AGENTS.md - ei-reader

Pintu masuk untuk AI/agent. Baca file ini dulu, lalu dokumen area yang relevan sebelum mengubah kode.

## Fakta proyek

- Android app, Kotlin 2.4.20, Jetpack Compose, AGP 9.4, Gradle 9.6, JDK 21, compileSdk/targetSdk 37, minSdk 26.
- Fork GPL-3.0 dari [MiruTime](https://github.com/HnDK0/MiruTime). Repo `rickyond/ei-reader`; `origin` = fork, `upstream` = HnDK0/MiruTime.
- Versi sekarang ada di `app/build.gradle.kts` (`appVersionName`, `appVersionCode` turunan otomatis).
- Package `dev.eireader.*`, modul `:eireader-*`, DB `eireader.db`, nama folder/backup memakai nama EI Reader. Identifier `mirutime` hanya boleh muncul di konstanta kompatibilitas/migrasi.
- Dokumen ini dan `docs/*.md` disimpan di repo sebagai sumber kebenaran. Jangan biarkan dokumen bertentangan dengan kode; perbarui di commit yang sama.

## Urutan baca

1. `AGENTS.md` (aturan keras, gate, Definition of Done).
2. Dokumen area: `docs/ARCHITECTURE.md`, `docs/DESIGN_SYSTEM.md`, `docs/DATA_AND_STORAGE.md`, `docs/FEATURES.md`, `docs/TESTING.md`, `docs/DECISIONS.md`.
3. `docs/HISTORY.md` untuk latar keputusan lama; `ROADMAP.md` hanya backlog terbuka.
4. Sebelum menulis API/komponen/string baru: baca 2-3 file tetangga dan cari dengan `rg`. Jangan menebak nama simbol, route, key, atau string resource.

## Skill

- Skill proyek (tracked di repo): `.opencode/skills/ei-reader-{dev,ui,data-release,perf,translation,reader-tts}/SKILL.md`; isinya router tipis + ringkasan invariant, detail di `docs/*.md` dan `RELEASE.md`.
- Skill eksternal global (`~/.config/opencode/skills/`, pin commit; provenance + lisensi disalin di tiap folder):

| Sumber | Commit | Skill terpasang |
|---|---|---|
| `android/skills` | `8e780adf75c24cefcd8d0f239c4b9cd0a4227724` | `jetpack-compose-performance`, `anr-audit-and-fix`, `r8-analyzer`, `android-intent-security`, `android-permissions-security` |
| `new-silvermoon/awesome-android-agent-skills` | `82900eacc8dbe13de93c6310af27b9df4b2bd2f6` | `kotlin-concurrency-expert`, `android-accessibility`, `coil-compose` |
| `rcosteira79/android-skills` | `fa39ae26f224fac45b32280f66ac839ae57b4c64` | `android-ux` |
| `obra/superpowers` | `522986dabe61efd8bee711a6ffe30df679cf6195` | `verification-before-completion`, `test-driven-development` |
| `mattpocock/skills` | `6634aff3416b6cd9cc6ac825ab68349096ff35eb` | `writing-for-agents` |
| `openai/skills` | `49f948faa9258a0c61caceaf225e179651397431` | `security-threat-model` |

Prioritas: `AGENTS.md`, `docs/*.md`, contract test, dan project skill menang atas skill eksternal. Abaikan saran eksternal yang menambah Hilt/Koin/Retrofit/ViewModel/Navigation 3, kontrol Material mentah, token literal, atau DI baru di luar graph `EiApp.kt`/`di/` dan wrapper `Ei*`. Install/update skill eksternal: pilih per skill, pin commit, review script, lalu perbarui tabel ini.

## Aturan keras

- Jangan rename package `dev.eireader.*` (kecuali `dev.eireader.app`/modul yang sudah ada), nama modul, nama DB `eireader.db`, nama tag log, atau format backup lama; backup/migrasi lama harus tetap terbaca.
- Jangan baca/tulis/cetak/commit `.env`, `*.local.enc.txt`, `custom.properties`, `*.jks`, `*.pem`, `*.key`, atau isi keystore. Jangan menaruh kredensial di kode/log/commit.
- Lisensi GPL-3.0 dan atribusi HnDK0/MiruTime tidak boleh dihapus.
- Fitur baru dan bug fix wajib punya tes regresi; string UI wajib masuk semua 11 locale, bukan hardcode.
- UI fitur wajib memakai wrapper `Ei*` dari `:ui-kit`; jangan pakai kontrol Material mentah. Jangan pakai `RoundedCornerShape`/`CutCornerShape` numerik, `Color(...)` literal, `fontSize = n.sp`, atau `FontFamily` di luar `:ui-kit` (kecuali `ReaderText.kt`).
- Hindari modal di dalam modal; gunakan halaman/sub-halaman penuh atau `AppBottomSheet` sesuai `docs/DESIGN_SYSTEM.md`.
- Jangan tambah dependency baru tanpa kebutuhan jelas; jangan melemahkan `strict`/menambah `@Suppress` untuk menyembunyikan masalah nyata.
- Domain API baru `suspend`; callback hanya untuk event platform. Log lewat `EiLog` dengan `event=<nama>`, tanpa body bab, query, URL penuh, cookie, token, key, atau path SAF.
- Jangan commit/push tanpa diminta. Rilis mengikuti `RELEASE.md`.

## Peta modul

| Modul | Tanggung jawab |
|---|---|
| `:app` | UI, navigasi (`shell/EiShell.kt`), DI (`EiApp.kt`, `di/`), fitur (`features/*`), platform integration |
| `:ui-kit` | Token desain EI Atelier + komponen bersama `Ei*` (satu-satunya tempat literal warna/bentuk/font) |
| `:feature-reader` | UI/paging/state reader, `ReaderText.kt` |
| `:feature-tts` | Pemutaran TTS + overlay |
| `:core-reader-model` | Model dokumen reader murni |
| `:eireader-core` | Kontrak domain, runtime plugin Lua, kontrak storage, `Outcome` |
| `:eireader-data` | Room KMP (`eireader.db`), DAO, skema |
| `:translator` | Provider LLM/MT, prompt, queue/chunking, `TranslationEngine` |
| `:core-log` | Fasad log `EiLog` |
| `:image-loader` | Fetch/cache gambar (Coil) |
| `:manga-vision`, `:manga-engine`, `:manga-translate` | Fitur manga flavor `manga` (tidak ikut build `plain`) |

Detail batas dependensi dan aliran startup: `docs/ARCHITECTURE.md`. Batas modul dijaga `ArchitectureBoundaryTest` dan `DependencyBoundaryTest`.

## Perintah

Windows (lingkungan ini):

```powershell
.\gradlew.bat :app:assemblePlainDebug
.\gradlew.bat :translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest :app:testPlainDebugUnitTest
.\gradlew.bat :app:lintPlainDebug
```

Linux/macOS/CI: ganti `.\gradlew.bat` dengan `./gradlew`.

Gate penuh sebelum rilis ada di `RELEASE.md`; gate CI ada di `.github/workflows/ci.yml`. Modul yang disentuh wajib dites; untuk perubahan app, minimal:

```powershell
.\gradlew.bat :translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest :app:testPlainDebugUnitTest :app:assemblePlainDebug
```

Emulator QA (AVD `ei-reader`, `adb` dari `$env:ANDROID_HOME\platform-tools` atau PATH):

```powershell
adb install -r app/build/outputs/apk/plain/debug/app-plain-debug.apk
adb shell am force-stop dev.eireader.app.debug
adb shell am start -W -n dev.eireader.app.debug/dev.eireader.app.MainActivity
adb logcat -d -v time | Select-String 'FATAL|strict-mode|Skipped'
```

## Definition of Done

Sebelum bilang selesai, untuk setiap perubahan:

| Jenis perubahan | Dokumen yang diupdate | Cek wajib |
|---|---|---|
| Fitur baru / ubah perilaku | `docs/FEATURES.md`, `docs/ARCHITECTURE.md` bila alur berubah, `ROADMAP.md` bila menyentuh backlog | tes regresi + gate modul + `StringResourceParityTest` bila ada string |
| UI / style / komponen | `docs/DESIGN_SYSTEM.md` bila aturan/komponen/token berubah | `UiTokenContractTest`, `MaterialControlContractTest`, `InputStandardContractTest`, `ReleaseQaContractTest`, screenshot/QA emulator |
| Data / storage / backup / keamanan | `docs/DATA_AND_STORAGE.md`, `docs/DECISIONS.md` bila keputusan berubah | tes migrasi/round-trip + gate `:eireader-data:jvmTest` |
| Perf / startup / threading | `docs/ARCHITECTURE.md` bagian threading + `docs/TESTING.md` bila protokol berubah | ukur emulator sebelum/sesudah + cek StrictMode/FATAL |
| Rilis / build / CI | `RELEASE.md`, `docs/TESTING.md`, `docs/HISTORY.md` | gate rilis penuh di `RELEASE.md` |
| Audit / perbaikan bug | catat di `docs/HISTORY.md` bila keputusan penting | tes regresi + `@reviewer` untuk diff besar |

Aturan: satu perubahan logis = kode + tes + update dokumen terkait dalam commit yang sama; commit rilis (`chore(release): vX.Y.Z`) dipisah.
