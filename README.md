<div align="center">

# EI Reader

Reader EPUB/FB2 Android dengan terjemahan LLM di dalam reader dan TTS offline.
Fork dari [MiruTime](https://github.com/HnDK0/MiruTime).

</div>

## Status

Fork pribadi, tahap rebranding. Basis kode, arsitektur, dan fitur berasal dari MiruTime v1.0.9.
Fokus fork ini: konsistensi terjemahan per-buku (glossary + translation memory) yang belum ada di upstream.

## Fitur (dari upstream)

- Library EPUB, FB2, TXT, PDF, CBZ + OPDS + sumber plugin Lua
- Terjemahan LLM di dalam reader, mode paralel (asli + terjemahan)
- Konfigurasi translate per-buku, queue batch tahan background, cache Room ber-hash
- Retranslate chapter, export EPUB terjemahan, regex cleanup
- TTS background playback dengan kontrol player
- Backup/restore, 11 bahasa UI

Provider translate: OpenAI-compatible (OpenRouter, DeepSeek, Mistral, Ollama, endpoint lokal), Gemini, Anthropic, DeepL, Yandex, Google Translate.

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

Release signing lewat `-PlocalPropertiesFilePath=...`; tanpa itu build tetap unsigned.

## Test

```
./gradlew :translator:jvmTest :core-reader-model:test :mirutime-core:jvmTest
./gradlew :ui-kit:testDebugUnitTest :feature-reader:testDebugUnitTest
```

Lint per modul: `./gradlew :<module>:lintDebug`.

## Troubleshooting

- `SDK location not found` → isi `local.properties` dengan `sdk.dir=<path>` atau set `ANDROID_HOME`.
- Platform terinstal sebagai `platforms/android-37.0`; AGP 9.4 memetakan `compileSdk = 37` ke situ, tidak perlu symlink.
- Build pertama lama karena Gradle 9.6, NDK, CMake dan cache kosong. Setelah itu pakai daemon dan configuration cache.
- `:app:assembleDebug` tanpa device hanya menghasilkan APK; `installDebug` butuh `adb devices` tidak kosong.

## Struktur

- `app/` — aplikasi, DI graph, fitur (library, reader, translation, settings, updates)
- `feature-reader/`, `feature-tts/`, `ui-kit/`, `translator/` — modul
- `mirutime-core/`, `mirutime-data/` — core dan persistensi (nama modul dipertahankan)
- `docs/` — riset pasar dan panduan provider (lokal, di-ignore upstream, tidak ikut build)

## Lisensi

GPL-3.0, sama seperti upstream. Kode asli © HnDK0 dan kontributor MiruTime.
Modifikasi fork ini juga GPL-3.0. Sumber lengkap tersedia di repo ini.

## Dukungan

Fork ini tidak beriklan dan tidak menjual fitur. Donasi dipakai untuk biaya pengembangan dan Play Console.
Donasi ke upstream juga dianjurkan: [MiruTime](https://github.com/HnDK0/MiruTime).
