---
name: EI Reader UI
description: Panduan UI ei-reader (EI Atelier): token warna/tipografi/radius/spacing, pemilihan komponen Ei* di ui-kit, aturan kontrol (tanpa Material mentah, tanpa modal-in-modal), 11 locale, dan contract test. Muat sebelum mengubah layar, komponen, atau string UI.
---

# EI Reader - UI Router

Baca dulu `docs/DESIGN_SYSTEM.md` dan buka file komponen `:ui-kit` yang akan dipakai untuk melihat signature.

Aturan cepat:
- Semua kontrol UI fitur memakai wrapper `Ei*` dari `ui-kit` (mis. `EiButton`/`EiIconButton`/`EiFloatingActionButton` dari `EiButtons.kt`, `EiTextField`/`EiCompactTextField`/`EiSearchField`, `EiCard`, `EiConfirmDialog`/`EiDialog`, `AppBottomSheet`, `SettingsPage`/`SettingsSwitchRow`/`SettingsValueRow` dari `SettingsRows.kt`, `EiActionRow`/`EiRowDivider` dari `EiRows.kt`, `EiEmptyState`, `EiTabItem`). Kontrol Material mentah dilarang di fitur (`MaterialControlContractTest`).
- Tanpa angka literal: radius pakai `EiRadius.*`/`CircleShape`; spacing `EiSpace`/`EiPad`; size `EiSize`; warna `MaterialTheme`/`LocalEiExtraColors`/`EiMedia`; teks `MaterialTheme.typography`/`EiSectionType`/`EiCardType`/`EiMonoType`. Jangan `Color(...)`, `fontSize = n.sp`, atau `FontFamily` di fitur (hanya `ReaderText.kt`).
- Tanpa modal di dalam modal: gunakan route/sub-halaman penuh; modal satu lapis di akar layar; aksi destruktif lewat `EiConfirmDialog`.
- Target sentuh 48dp (baris/tombol), tab 64dp satu label; dukung `isLargeText()` dan teks panjang.
- Layout yang dipakai sekali tetap `private` di screen; dipakai ≥2 tempat pindah ke `:ui-kit`.
- String UI di resource XML, bukan hardcode; key baru wajib di `values`, `ru`, `es`, `pt`, `in`, `vi`, `fr`, `de`, `it`, `tr`, `ar` (`StringResourceParityTest`). Akses via `stringResource`/`LocalResources`.
- Untuk audit UX/aksesibilitas, gunakan skill eksternal `android-ux`/`android-accessibility`; rekomendasinya tetap harus tunduk pada `docs/DESIGN_SYSTEM.md`, wrapper `Ei*`, dan contract test.

Verifikasi:

```powershell
.\gradlew.bat :app:testPlainDebugUnitTest --tests '*UiTokenContractTest' --tests '*MaterialControlContractTest' --tests '*InputStandardContractTest' --tests '*ReleaseQaContractTest' --tests '*StringResourceParityTest'
.\gradlew.bat :ui-kit:testDebugUnitTest
```

Perubahan visual: smoke di emulator + screenshot; sebut tema yang dicek (Atelier light/dark minimal).
