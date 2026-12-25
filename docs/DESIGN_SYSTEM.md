# Design System - EI Atelier

Sumber kebenaran visual ada di `:ui-kit` + contract test di `app/src/test/java/dev/eireader/app/architecture/` dan `app/src/test/java/dev/eireader/app/design/components/`. Jika menambah token/komponen/pola layar, update dokumen ini.

## Tema

- Tema rumah: **Atelier** (`ThemeMode.Atelier`) — light/dark parchment, ink, aksen emas, judul serif Alegreya, body Noto. Default aplikasi.
- Tema klasik tersedia di Settings > Appearance (rail diawali System, diikuti Atelier): Atelier, Paper, Night, Sepia, Nord, Catppuccin, Mocha, Tachiyomi, GreenApple, Lavender, MidnightDusk, StrawberryDaiquiri, Tako, TealTurquoise, TidalWave, Yotsuba, Monochrome, YinYang, Cloudflare, CottonCandy, Doom, Matrix, Sapphire. `System` mengikuti mode gelap perangkat dan dynamic color Android 12+; hint tema aktif tampil di bawah rail (`ThemeMode.hint()`, string hint 11 locale).
- Appearance memisahkan kartu Tema dan kartu Latar. Kartu Tema punya filter chip `ChipRow` (Semua/System/Light/Dark/Colorful) dan rail `ThemePickerRail`; kartu Latar memakai `BackgroundPickerRails` untuk preset GitHub (Refresh all dengan progress + Cancel) dan "Latar saya" (nilai dari nama file/tautan asli, fallback `Background N`).
- Jangan hardcode warna. Ambil dari `MaterialTheme.colorScheme`, `LocalEiExtraColors` (`dev.eireader.uikit.EiTheme.kt`), atau `EiMedia` untuk overlay media (Backdrop, Ink, MutedInk, Scrim, Veil). Scrim teks di atas gambar minimal alpha `0.66f` (dijaga `UiTokenContractTest`).
- Asset/tema disimpan di prefs `ei_theme` (`ThemeStorage`, `BackgroundPresets`).

## Token

Semua di `ui-kit/src/main/java/dev/eireader/uikit/`:

| File | Isi |
|---|---|
| `EiShapes.kt` | `EiRadius` (Badge 6, Split 4, Cover/Chip/Control/Inner 8, Card 12, Large/Plate 16, Sheet 24), `EiSpace` (Xxs 2, Xs 4, S 8, M 12, L 16, Xl 24, CardGap 3), `EiPad` peran padding, `CoverInset 3dp`, `EiSize` (Touch/Row 48, Control 40, Button 40, ButtonCompact 32, ButtonPrimary 48, RowDense 40, RowCompact 32, dll) |
| `EiType.kt` | `EiTypography` (Material typography), `EiSectionType` (judul seksi), `EiCardType`, `EiMonoType`; `EiSansFamily`/`EiSerifFamily` hanya di sini |
| `EiTheme.kt` | `ThemeMode`, skema warna light/dark Atelier + tema klasik, `LocalEiExtraColors`, `eiCardSurface`, `eiTopVeilBrush`, `PlateAlpha` |
| `EiDensity.kt` | `LargeTextScale = 1.3f`, `isLargeText()` |
| `EiMedia.kt` | Warna overlay media |
| `EiNumbers.kt` | Format angka/desimal lokal |

Aturan pakai:
- Radius: `EiRadius.*` atau `CircleShape`. Dilarang `RoundedCornerShape(...)`/`AbsoluteRoundedCornerShape`/`CutCornerShape` dengan argumen numerik di luar `:ui-kit`.
- Warna: `MaterialTheme`, `LocalEiExtraColors`, `EiMedia`; dilarang `Color(...)`, `Color.Black`-style (kecuali Transparent/Unspecified), `android.graphics.Color.*` di UI fitur.
- Tipografi: pakai `MaterialTheme.typography`/`EiSectionType`/`EiCardType`/`EiMonoType`; dilarang literal `fontSize = n.sp/em`; `FontFamily` hanya di `ReaderText.kt` (pilihan font reader milik user).
- Spacing mengikuti tangga `EiSpace`/`EiPad`; jangan mengarang 10/14/20 dp.

## Komponen bersama (`:ui-kit`)

Gunakan wrapper `Ei*`; cek signature di file sebelum memakai.

- Tombol/aksi: `EiButtons.kt`, `EiCompactButton.kt`, `EiPairButton.kt`, `EiRoundIconButton.kt`, `EiDockAction.kt`, `EiToolTile.kt`.
- Surface/kartu: `EiCard.kt` (`eiCardSurface`), `BookCard.kt`, `BookCardBadges.kt`, `SectionHeader.kt`, `CardProgressBar.kt`, `SplitProgress.kt`, `EiContinueCard.kt`. Kartu dan header kartu (`EiSectionCard`/`SectionHeader`) mem-pin `contentColor = onSurface` seperti `AppBottomSheet` agar teks tanpa warna di tema foto/custom tidak jatuh ke hitam.
- Input/pilihan: `EiTextField.kt` (`revealable`), `EiCompactTextField.kt`, `EiSearchBar.kt`, `EiSearchField.kt`, `EiInlineField.kt`, `EiFieldFrame.kt`, `EiSlider.kt` (`stateDescription` untuk nilai terformat ke TalkBack), `EiPickerRows.kt` (`EiPickerRow`/`SettingsRadioRow` menerima `titleStyle`/`metaStyle` opsional untuk specimen, mis. daftar font), `FilterChips.kt`, `FilterChipGroup.kt`, `EiSelection.kt`, `EiSelectionPlate.kt`. Swatch warna (`EiSwatchDot`) wajib `contentDescription` nama warna dari `labelRes` tiap entri palette (`ReaderBackground`/`ReaderTextColor`, tanpa fallback Auto); state `selected` diumumkan; swatch warna teks menampilkan huruf `A` dengan tinta kontras (`contrastInkFor`) agar seragam dengan swatch background.
- Dialog/sheet/overlay: `AppBottomSheet.kt` (Material `ModalBottomSheet` + guard; sheet 24dp; `SheetStandardTest`), `EiDialog.kt`, `EiConfirmDialog.kt`, `EiMenu.kt`, `EiPlateHeader.kt`, `ThemeBackground.kt`.
- Baris/feedback: `SettingsRows.kt`, `EiRows.kt`, `EiEmptyState.kt`, `EiProgress.kt`, `Skeleton.kt`, `EiPullToRefresh.kt` (`PullToRefreshBox` + indikator; dipakai dashboard), `EiTag.kt`, `EiSourceChip.kt`, `SourceLabel.kt`, `EiTabItem.kt`, `EiTabPill.kt`, `BookCard*.kt`.
- Komponen app yang belum di kit ada di `app/src/main/java/dev/eireader/app/design/components/` (`BookCover`, `BookTile`, `CatalogTile`, `PluginAvatar`, `PluginErrorState`, `CardStylePicker`, `SelectionBadge`, `SourceResultSection`, `ThemePicker`).

Aturan wajib:
- `MaterialControlContractTest` melarang kontrol Material mentah di fitur (`Button*`, `IconButton`, `Checkbox`, `Switch`, `RadioButton`, `Slider`, `CircularProgressIndicator`, `LinearProgressIndicator`, `DropdownMenu`, `ModalBottomSheet`, `AlertDialog`, `NavigationBar`, `Tab*`, `Card`, `TextField`, `OutlinedTextField`, `BasicTextField`, `ListItem`, `SegmentedButton`, `SearchBar`, dll). Pengecualian hanya di `:ui-kit` atau file yang di-allowlist test (WebView challenge, domain filter).
- `InputStandardContractTest`: semua field teks lewat wrapper `EiTextField`/`EiCompactTextField`/`EiSearchField`; jangan membangun `OutlinedTextField`/`BasicTextField` langsung di modul fitur. Debounce pencarian lokal memakai jendela bersama.
- Target sentuh: baris/tombol minimal 48dp untuk aksi nyaman; Label nilai yang bisa diketuk untuk reset (`SettingsSliderRow`/`SettingsStepperRow`), tombol stepper, dan aksi header kartu (`SectionHeader`/`EiSectionCard`/`SheetHeaderAction`) memakai minimal `EiSize.Touch` 48dp; sub-grup lipat mengirim `stateDescription` Expanded/Collapsed lewat `SettingsValueRow`. `EiTabItem` 64dp tinggi, `Role.Tab`, satu label (desc `contentDescription = null`, teks ellipsis maxLines 1); switch row dan term glossary minimal `EiSize.Row` 48dp.
- Large text: `isLargeText()` (fontScale > 1.3); header berganti ke baris wrap (`EiPlateHeader`), kartu/baris padat mengikuti `docs`/kontrak; uji juga teks panjang.
- Layout lokal tetap `private` di screen; kalau dipakai di ≥2 tempat pindahkan ke `:ui-kit`.
- `EiSectionCard` menerima `content = null` untuk kartu runtuh yang hanya menampilkan header + deskripsi + aksi (dipakai kartu Updates kosong di dashboard); mode runtuh memakai padding vertikal `EiSpace.S` agar teks tidak mepet ke tepi kartu.
- `EiBookCard` `StatusRow` menumpuk source chip di atas split-progress saat lebar konten < 150dp (rail dashboard 140dp) supaya nama sumber tidak terpotong `...`.
- Kartu buku (`EiBookCard`) menampilkan strip progres tipis 3dp + persen bulat di bawah cover untuk preset grid non-`ProgressAbove` (hanya bila sudah ada chapter terbaca; track/fill memakai `CardProgressBar`, strip dekoratif untuk TalkBack karena pill split-progress tetap membawa hitungan).
- `EiPullToRefreshBox` membungkus `PullToRefreshBox` Material agar refresh tarik tetap lewat layer `Ei*`; dashboard memakainya tanpa mengosongkan kartu yang sudah tampil.
- Cover tanpa gambar (`BookCover` dengan `showInitial`) memakai `GeneratedBookCover` di `:ui-kit`: gradien hue deterministik dari judul + judul + penulis (mode ringkas di slot < 64dp / < 150dp, dekoratif untuk TalkBack); `MigrationComponents` tetap memakai `placeholderIcon`.
- Sheet edit goal (`GoalEditSheet`) memakai `AppBottomSheet` + `SettingsSliderRow` yang sama dengan Settings > Reader; rentang 5–120 menit, langkah 5 menit. Rentang statistik memakai `EiFilterChip` dalam `EiChipFlow`; heatmap 30 hari memakai sel persegi minimal `EiSize.Touch` 48dp (scroll horizontal bila 7 kolom tidak muat) dengan `contentDescription` per tanggal; baris breakdown berupa kartu lazy dengan judul rentang.

## Pola layar

- **Bukan modal-in-modal.** Alur bertingkat (provider detail, prompt, regex, picker) memakai route/halaman/sub-halaman penuh. Modal hanya satu lapis di akar layar; konfirmasi aksi destruktif memakai `EiConfirmDialog`.
- Header datar action-only; tab bar docked; bottom sheet 24dp; daftar memakai `EiRows`/`SettingsRows`; empty state memakai `EiEmptyState` (judul + deskripsi opsional + aksi opsional).
- `EiShell` memegang padding, header, dan tab bar; screen menerima `contentPadding` dan menghormati safe area/IME.
- Tema/background: `ThemeBackground` + `LocalEiExtraColors`; jangan membuat latar sendiri di screen.
- Ikon memakai icon set yang sudah ada (Material icons/core/extended) dan konsisten `tint` dari tema; ikon tab Library kustom `EiTabLibrary` (`EiTabIcons.kt`, buku berdiri di rak) karena set Material tidak punya glyph rak buku.

## String & lokalisasi

- Semua string UI di resource string XML, bukan hardcode:
  - `app/src/main/res/values/strings.xml`, `strings_book_ux.xml`, `strings_loading_a.xml`, `strings_loading_b.xml`
  - `feature-reader/src/main/res/values/strings.xml`
  - `feature-tts/src/main/res/values/strings.xml`
  - `ui-kit/src/main/res/values/strings.xml`
- Locale: `values` (default) + `ru`, `es`, `pt`, `in`, `vi`, `fr`, `de`, `it`, `tr`, `ar` = 11 total. Setiap key baru/ubah wajib di semua 10 folder terjemahan; plural harus punya quantity CLDR locale. `StringResourceParityTest` akan gagal jika tidak.
- Akses string dari Composable lewat `stringResource`/`LocalResources`; jangan `context.resources` (warning lint `LocalContextResourcesRead`).

## Cara verifikasi UI

```powershell
.\gradlew.bat :app:testPlainDebugUnitTest --tests '*UiTokenContractTest' --tests '*MaterialControlContractTest' --tests '*InputStandardContractTest' --tests '*ReleaseQaContractTest' --tests '*StringResourceParityTest'
.\gradlew.bat :ui-kit:testDebugUnitTest
```

Screenshot/QA emulator untuk perubahan visual; sebut tema yang diuji (Atelier light/dark + tema klasik yang relevan).
