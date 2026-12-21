---
name: EI Reader Reader TTS
description: Panduan fitur baca dan TTS ei-reader: reader UI/paging/mode scroll-split/terjemahan paralel, ReaderText, config/posisi baca, serta TTS background/overlay. Muat sebelum mengubah :feature-reader, :feature-tts, atau app/features/reader.
---

# EI Reader - Reader & TTS Router

Baca `docs/ARCHITECTURE.md` (alur Reader/TTS), `docs/DESIGN_SYSTEM.md`, `docs/FEATURES.md` bagian TTS & reader, `docs/TESTING.md`, dan `docs/DATA_AND_STORAGE.md` sebelum mulai.

Lokasi:
- Reader UI/paging/state/render: `feature-reader/src/main/java/dev/eireader/feature/reader/`; font/palette milik user hanya lewat `ui/ReaderText.kt`.
- TTS engine/chunker/session/overlay/service: `feature-tts/src/main/java/dev/eireader/feature/tts/`; UI app terkait di `app/src/main/java/dev/eireader/app/features/reader/`.
- Model dokumen murni: `core-reader-model/`.

Aturan:
- UI fitur wajib wrapper `Ei*` dari `:ui-kit`; tanpa kontrol Material mentah/literal token; tanpa modal-in-modal; target sentuh 48dp dan dukung `isLargeText()`.
- Jangan hardcode string; key baru masuk 11 locale (`StringResourceParityTest`); akses lewat `stringResource`/`LocalResources`, bukan `context.resources`.
- Jangan rename prefs/format session yang sudah ada; jangan tambah disk/SharedPreferences di main thread; ikuti pola store/IO sekitar.
- Callback hanya untuk event platform (TTS/progress); API domain baru `suspend`; log via `EiLog` dengan `event=<nama>`, tanpa body bab/teks sensitif.
- Service/worker non-UI wajib `app.awaitStartup()` bila menyentuh DB/settings; TTS background ikut aturan foreground service/notifikasi yang ada.

Verifikasi:
1. Baca tes tetangga di `feature-reader/src/test/...`, `feature-tts/src/test/...`, dan `app/src/test/.../features/reader/` (mis. `ReaderSessionStoreTest`, `ReaderTtsHandoffTest`, `TtsControllerTest`, `TtsOverlayVisibilityTest`).
2. Tambah tes regresi; cover mode split/paralel/TTS sesuai area.
3. Jalankan `.\gradlew.bat :feature-reader:testDebugUnitTest :feature-tts:testDebugUnitTest :core-reader-model:test :app:testPlainDebugUnitTest`; tambah `:app:assemblePlainDebug` untuk perubahan app dan `:ui-kit:testDebugUnitTest` untuk UI/komponen.
4. Update `docs/FEATURES.md`/`docs/ARCHITECTURE.md`/`docs/TESTING.md` bila perilaku, alur, atau protokol berubah.
