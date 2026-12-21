---
name: EI Reader Perf
description: Panduan perf/startup/threading/ANR ei-reader (cold start, lazy graph EiShell, awaitStartup, StrictMode, Compose jank, WorkManager). Muat sebelum mengubah startup, threading, graph/DI, layar berat, atau saat mengukur cold start/jank di emulator.
---

# EI Reader - Perf Router

Sumber kebenaran:
- `docs/ARCHITECTURE.md` bagian "Alur startup" dan "Threading dan performa".
- `docs/TESTING.md` bagian "QA emulator" dan "Protokol ukur startup / perf".

Langkah:
1. Baca kedua bagian itu dan `AGENTS.md`.
2. Ukur baseline sebelum mengubah: cold start `adb shell am start -W` 3x, cek `FATAL|strict-mode|Skipped|EIReader.` di logcat; untuk UI jank cek `Choreographer`.
3. Jaga invariant: worker/service/DB probe memanggil `awaitStartup()`; settings di-load di IO; `startupRecovery` selesai sebelum persistence; `EiShell` hanya resolve graph frame pertama (`readerGraph`, `dashboardProvider`); jangan tambah disk/SharedPreferences/graph berat ke main thread.
4. Untuk audit, pakai skill eksternal yang relevan: `jetpack-compose-performance` (recomposition/jank), `anr-audit-and-fix` (main thread/ANR), `kotlin-concurrency-expert` (coroutine/dispatcher/thread-safety). Saran yang bentrok dengan docs/contract repo diabaikan.
5. Instrumentasi timing hanya sementara (jangan commit log `EiStartup`); allowlist StrictMode hanya `MainActivity` dan `ImageLoaderFactoryKt.buildImageLoader`; violation baru diperbaiki.
6. Sebelum selesai: hapus instrumentasi, jalankan gate area (`docs/TESTING.md`), rebuild/install, ukur 3x cold start + navigasi tab, laporkan angka sebelum/sesudah dan status StrictMode/FATAL/Skipped.
