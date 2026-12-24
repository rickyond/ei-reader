<div align="center">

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

Fork aktif dari MiruTime v1.0.9; paket, modul, simbol, dan berkas data sudah memakai nama EI Reader
(`dev.eireader.*`, `:eireader-core`, `:eireader-data`). Update upstream diambil manual lewat
`tools/upstream-sync.ps1` (lihat `CONTRIBUTING.md`). Rilis bertanda tangan ada di
[halaman Releases](https://github.com/rickyond/ei-reader/releases) (catatan rilis per versi
berfungsi sebagai changelog); build debug di
[ei-reader-builds](https://github.com/rickyond/ei-reader-builds/releases). Prosedur rilis: `RELEASE.md`.
Sejak v1.1.0 dan disempurnakan di v1.2.0, tampilan memakai Material 3 dengan tema rumah "EI Atelier"
(parchment, ink, aksen emas, judul serif Alegreya), kontrol bersama, header datar, tab bar docked,
overlay media, dan bottom sheet 24dp; tema lama tetap tersedia di Settings > Appearance.

Fokus fork ini: konsistensi terjemahan per-buku (glossary) yang belum ada di upstream,
ditambah backup yang sadar kunci API dan kredensial OPDS terenkripsi.
Sejak v1.2.11 Finder punya pencarian sumber, Paste link, filter "Not in library", hint lintas sumber,
dan badge plugin gagal dimuat; Library memakai grid adaptif, strip progres kartu, serta cover generated.
Sejak v1.2.12 Finder menambah aksi long-press sumber, rescan folder, sort "Most opened", reorder pin, dan
meta OPDS; Library menambah smart shelves, saved searches, dan "Continue reading"; terjemahan merotasi
kunci yang kuota habis di dalam satu provider tanpa meminjam kunci profil lain.
Sejak v1.2.14 translation memory dihapus (reuse lintas chapter jarang terpakai); cache Room per chapter, cari terjemahan, dan meter token tetap.
Sejak v1.2.15 mengganti provider memakai ulang cache chapter `COMPLETE` berblok yang identitasnya sama (prompt, revisi isi, pipeline) tanpa memanggil provider baru.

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

## Struktur

- `app/` — aplikasi, DI graph, fitur (library, reader, translation, settings, updates)
- `feature-reader/`, `feature-tts/`, `ui-kit/`, `translator/` — modul
- `eireader-core/`, `eireader-data/` - core dan persistensi
- `docs/` - dokumentasi kanonik (arsitektur, design system, data/storage, fitur, testing, keputusan, riwayat) + panduan provider; `AGENTS.md` aturan kerja agent; `.opencode/skills/` skill proyek. `docs/DEVLOG.md` dan `docs/RESEARCH.md` tetap catatan lokal.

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
