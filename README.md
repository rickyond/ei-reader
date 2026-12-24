<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="EI Reader"/>

# EI Reader

[![Release](https://img.shields.io/github/v/release/rickyond/ei-reader?label=release)](https://github.com/rickyond/ei-reader/releases)
[![Downloads](https://img.shields.io/github/downloads/rickyond/ei-reader/total?label=downloads)](https://github.com/rickyond/ei-reader/releases)
[![CI](https://img.shields.io/github/actions/workflow/status/rickyond/ei-reader/ci.yml?label=CI)](https://github.com/rickyond/ei-reader/actions/workflows/ci.yml)
[![License](https://img.shields.io/github/license/rickyond/ei-reader?label=license)](LICENSE)
[![Issues](https://img.shields.io/github/issues/rickyond/ei-reader?label=issues)](https://github.com/rickyond/ei-reader/issues)

Reader EPUB/FB2 Android dengan terjemahan LLM di dalam reader dan TTS offline.
Fork dari [MiruTime](https://github.com/HnDK0/MiruTime).

</div>

## Status

Fork aktif dari MiruTime v1.0.9. Paket, modul, simbol, dan berkas data memakai nama EI Reader
(`dev.eireader.*`, `:eireader-core`, `:eireader-data`). Rilis bertanda tangan ada di
[halaman Releases](https://github.com/rickyond/ei-reader/releases); build debug di
[ei-reader-builds](https://github.com/rickyond/ei-reader-builds/releases).
Update upstream diambil manual lewat `tools/upstream-sync.ps1` (lihat `CONTRIBUTING.md`);
prosedur rilis ada di `RELEASE.md`.

Rilis terbaru adalah `v1.2.15`, rilis gabungan yang memuat seluruh perubahan sejak `v1.0.0`
(termasuk redesign "EI Atelier", Finder/Library baru, dan reuse cache terjemahan lintas provider).
Fokus fork: konsistensi terjemahan per-buku (glossary), backup yang sadar kunci API, dan
kredensial OPDS terenkripsi. Tema Material 3 "EI Atelier" (parchment, ink, aksen emas,
Alegreya/Noto) bisa diganti ke tema lama di Settings > Appearance.

## Fitur (dari upstream)

- Library EPUB, FB2, TXT, PDF, CBZ + OPDS + sumber plugin Lua
- Terjemahan LLM di dalam reader, mode paralel (asli + terjemahan)
- Konfigurasi translate per-buku, queue batch tahan background, cache Room ber-hash
- Retranslate chapter, export EPUB terjemahan, regex cleanup
- TTS background playback dengan kontrol player
- Backup/restore, 11 bahasa UI

Provider translate: OpenAI-compatible (OpenRouter, DeepSeek, Mistral, Ollama, endpoint lokal), Gemini, Anthropic, DeepL, Yandex, Google Translate.

### Setting untuk provider lambat / gratis

Angka default aman untuk API berbayar. Gateway gratis yang lambat (tokenharbour, commandcode, modeluxai, OpenRouter `:free`) sering kena 504 dengan nilai default: turunkan karakter per request dan pakai konkurensi 1. Angka ini bisa diatur global di Settings → Translation → Advanced limits, atau per endpoint di dialog edit profil (kosong = ikut global).

| Jenis endpoint | Timeout | Attempts | Karakter/request | Konkurensi |
|---|---|---|---|---|
| Gateway gratis lambat | 600 s | 4–6 | 1500–2000 | 1 |
| OpenRouter model `:free` | 300–600 s | 4 | 1500–2500 | 1–2 |
| API berbayar | 120–180 s | 6 | 4000–6000 | 4–6 |
| Gemini free / Google Translate | 180 s | 4 | 3000–4000 | 2–4 |
| Ollama / LM Studio lokal | 600 s | 3 | 3000–4000 | 1 |

Max output tokens `Auto` = 4096 dan chunk otomatis dibatasi 4000 karakter supaya muat di context 4k–8k token. Kalau masih 504/timeout, turunkan karakter per request atau max output tokens dulu, baru naikkan timeout. Beberapa kunci untuk provider yang sama dipisah baris baru agar dirotasi.

## Build

Butuh JDK 21 dan Android SDK 37 (compile/target). minSdk 26. Android Studio atau `sdkmanager` sama-sama jalan.

```
git clone https://github.com/rickyond/ei-reader && cd ei-reader
git remote add upstream https://github.com/HnDK0/MiruTime
./gradlew :app:assembleDebug          # pertama kali ~25 menit
./gradlew :app:installDebug           # device/emulator terhubung
```

AGP mengunduh NDK 28.2 dan CMake sendiri saat build pertama. Dua flavor: `plain` (default) dan `manga` (APK terpisah, butuh NDK).

Output: `app/build/outputs/apk/plain/debug/` dan `app/build/outputs/apk/manga/debug/`.

Release signing lewat `-PlocalPropertiesFilePath=...`; tanpa itu build tetap unsigned. Langkah lengkap rilis (versi, tag, verifikasi APK, dua repo): `RELEASE.md`.

## Test

```
./gradlew :translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest
./gradlew :core-reader-model:test :ui-kit:testDebugUnitTest :feature-reader:testDebugUnitTest :feature-tts:testDebugUnitTest
./gradlew :app:testPlainDebugUnitTest :app:assemblePlainDebug
```

Lint per modul: `./gradlew :<module>:lintDebug`. Detail gate, QA emulator, dan protokol perf: `docs/TESTING.md`.

## Troubleshooting

- `SDK location not found` → isi `local.properties` dengan `sdk.dir=<path>` atau set `ANDROID_HOME`.
- `:app:lintPlainDebug` gagal `PropertyEscape` karena `local.properties` (gitignored) berisi path Windows; CI tidak punya file itu. Untuk gate lint lokal, set `ANDROID_HOME` dan jalankan tanpa `local.properties`.
- Platform terinstal sebagai `platforms/android-37.0`; AGP 9.4 memetakan `compileSdk = 37` ke situ, tidak perlu symlink.
- Build pertama lama karena Gradle 9.6, NDK, CMake dan cache kosong. Setelah itu pakai daemon dan configuration cache.
- `:app:assembleDebug` tanpa device hanya menghasilkan APK; `installDebug` butuh `adb devices` tidak kosong.

## Struktur repo

| Path | Isi |
|---|---|
| `app/` | Aplikasi Android: `MainActivity`, graph DI (`EiApp.kt`, `di/`), shell (`shell/EiShell.kt`), fitur (`features/*`), resource 11 locale, flavor `plain` dan `manga` |
| `ui-kit/` | Token desain EI Atelier + komponen bersama `Ei*` (satu-satunya tempat literal warna/bentuk/font) |
| `feature-reader/` | UI, paging, dan state reader (`ReaderText.kt`) |
| `feature-tts/` | Pemutaran TTS dan overlay player |
| `core-reader-model/` | Model dokumen reader murni |
| `eireader-core/` | Kontrak domain, runtime plugin Lua, kontrak storage, `Outcome`, keamanan jaringan |
| `eireader-data/` | Room KMP (`eireader.db`), DAO, skema, migrasi |
| `translator/` | Provider LLM/MT, prompt, antrean/chunking, cache terjemahan |
| `core-log/` | Fasad log `EiLog` |
| `image-loader/` | Fetch/cache gambar (Coil) |
| `manga-vision/`, `manga-engine/`, `manga-translate/` | Fitur manga flavor `manga`: inferensi on-device (JNI C++ + ncnn), OCR/engine, dan pipeline terjemahan; tidak ikut build `plain` |
| `MangaModels/` | Model ONNX (`manga_*`, `en_rec`, `ko_rec`, `aot_folded`) + kamus OCR untuk flavor manga |
| `docs/` | Dokumentasi kanonik: `ARCHITECTURE`, `DATA_AND_STORAGE`, `DESIGN_SYSTEM`, `FEATURES`, `PROVIDERS`, `TESTING`, `DECISIONS`, `HISTORY`; `DEVLOG.md` dan `RESEARCH.md` catatan lokal |
| `.opencode/skills/` | 6 skill proyek `ei-reader-*` untuk agent |
| `.github/` | Workflow `ci.yml`, `manual-build.yml`, `release.yml`; template issue dan PR |
| `tools/upstream-sync.ps1` | Skrip PowerShell sinkronisasi manual dari upstream MiruTime |
| `screenshots/`, `testBackgrounds/` | Aset screenshot dan background uji reader |
| `gradle/`, `gradlew`, `gradlew.bat`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties` | Build Gradle 9.6 / AGP 9.4 |
| `AGENTS.md`, `CONTRIBUTING.md`, `RELEASE.md`, `ROADMAP.md`, `SECURITY.md`, `LICENSE` | Aturan agent, panduan kontribusi, checklist rilis, backlog, kebijakan keamanan, lisensi GPL-3.0 |

### Bahasa di GitHub

- **Kotlin (96%)** — seluruh aplikasi dan modul.
- **C, C++ & CMake (~3.7%)** — `manga-vision/src/main/cpp/` (`ncnn_jni.cpp`, `CMakeLists.txt`, header ncnn, dan `libncnn.a` statis untuk flavor manga).
- **HTML & PowerShell (~0.1%)** — `app/src/debug/assets/translator_debug.html` (alat debug terjemahan) dan `tools/upstream-sync.ps1` (sinkronisasi upstream).

## Lisensi

GPL-3.0, sama seperti upstream. Kode asli © HnDK0 dan kontributor MiruTime.
Modifikasi fork ini juga GPL-3.0. Sumber lengkap tersedia di repo ini.

## Laporan & usulan

Bug dan usulan fitur lewat [Issues](https://github.com/rickyond/ei-reader/issues/new/choose)
(template bug report / feature request tersedia). Masalah keamanan: buka
[security advisory](https://github.com/rickyond/ei-reader/security/advisories/new) privat, jangan di issue publik.

## Dukungan

Fork ini tidak beriklan dan tidak menjual fitur. Donasi dipakai untuk biaya pengembangan dan Play Console.
Donasi ke upstream juga dianjurkan: [MiruTime](https://github.com/HnDK0/MiruTime).
