---
name: EI Reader Translation
description: Panduan fitur terjemahan ei-reader: provider/BYO key, prompt, chunking/bisect, queue worker, glossary per buku, translation memory, drift/compliance, dan export/import. Muat sebelum mengubah :translator atau app/features/translation.
---

# EI Reader - Translation Router

Baca `docs/FEATURES.md` bagian Terjemahan, `docs/PROVIDERS.md`, `docs/DATA_AND_STORAGE.md`, `docs/DECISIONS.md`, dan `docs/TESTING.md` sebelum mulai.

Lokasi:
- Provider/prompt/chunking/bisect/key rotation: `translator/src/commonMain/kotlin/dev/eireader/translator/`.
- Controller/queue/glossary/TM/vault/export: `app/src/main/java/dev/eireader/app/features/translation/data/` dan `app/src/main/java/dev/eireader/app/features/settings/data/`.
- UI terjemahan mengikuti aturan `docs/DESIGN_SYSTEM.md` (skill `ei-reader-ui`).

Invariant:
- Key API BYO. Jangan baca/cetak/commit `.env`, `custom.properties`, `*.key`, `*.pem`, `*.local.enc.txt`; key tidak masuk log, backup default, atau export tanpa enkripsi/passphrase.
- Jangan ubah semantik cache/TM: TM lintas provider tidak memuat provider; `promptHash` memuat gaya/glossary; glossary tidak masuk `translationConfigKey`; perubahan glossary memakai `glossaryEditAt`; drift/compliance dihitung seperti `GlossaryDrift`/`GlossaryCompliance`.
- Worker/service dan entry point non-UI wajib `app.awaitStartup()` sebelum baca settings/DB; tulis file lewat pola atomic/IO yang ada.
- Domain API baru `suspend`; log via `EiLog` dengan `event=<nama>`, tanpa body bab, query, URL penuh, key, atau path SAF.
- String UI baru wajib di semua 11 locale; perubahan perilaku update `docs/FEATURES.md` (dan `docs/DATA_AND_STORAGE.md`/`docs/DECISIONS.md`/`docs/PROVIDERS.md` bila relevan).

Verifikasi:
1. Baca tes tetangga di `translator/src/commonTest/...` dan `app/src/test/.../features/translation/data/` (mis. `ChunkingTest`, `KeyRotatorTest`, `PromptingTest`, `TranslationBudgetTest`, `Glossary*Test`, `ProviderKeysVaultTest`, `TranslationMemoryTest`, `BookTranslationJobsTest`).
2. Tambah tes regresi untuk bug fix/perilaku baru.
3. Jalankan gate area: `.\gradlew.bat :translator:jvmTest :eireader-core:jvmTest :eireader-data:jvmTest :app:testPlainDebugUnitTest`; tambah `:app:assemblePlainDebug` bila app berubah dan `:ui-kit:testDebugUnitTest` bila UI/komponen berubah.
