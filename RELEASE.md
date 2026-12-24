# Release checklist

Tag `v*` runs `.github/workflows/release.yml` (signed, draft release in this repo).
Every step below assumes `main` is green in the manual CI workflow.

On this fork a tag push starts no run at all (see `ROADMAP.md`). The workflow also
accepts `workflow_dispatch`, so release with
`gh workflow run release.yml --repo rickyond/ei-reader --ref vX.Y.Z` after pushing
the tag. The version guard still refuses a tag that does not match
`appVersionName`.

## 1. Version

- Bump `val appVersionName` in `app/build.gradle.kts`; `versionCode` is derived, `appVersionCode` stays 7 digits (`1_000_000 + major*10_000 + minor*100 + patch`).
- Commit as `chore(release): vX.Y.Z` so the generated changelog skips it.
- Update the "Status" line in `README.md` if the feature set changed.
- Update docs: `docs/FEATURES.md`, `docs/HISTORY.md`, `docs/TESTING.md`/`docs/DESIGN_SYSTEM.md` if rules changed. Keep docs commits with the related feature/bump.

## 2. Gate (same list as `release.yml`, run before tagging)

```
gradlew :core-reader-model:test :ui-kit:testDebugUnitTest :ui-kit:lintDebug \
  :core-log:testDebugUnitTest :core-log:lintDebug \
  :feature-tts:testDebugUnitTest :feature-tts:lintDebug \
  :feature-reader:testDebugUnitTest :feature-reader:lintDebug \
  :eireader-core:jvmTest :eireader-data:jvmTest :translator:jvmTest \
  :image-loader:testDebugUnitTest :image-loader:lintDebug \
  :app:testPlainDebugUnitTest :app:lintPlainDebug
```

Windows used to fail nine path-separator fixtures here; since v0.1.24 all of
them are green on Windows too (the fixtures now derive their expected URI/path
from the same `File`), so any failure name is a regression.
`lintPlainDebug` also fails locally on the gitignored `local.properties`
(`PropertyEscape`); CI has no such file, so run lint with
`-P...` unset / `ANDROID_HOME` or ignore that one error.

## 3. Push the tag

```
git push origin main
git tag -a vX.Y.Z -m "EI Reader vX.Y.Z"
git push origin vX.Y.Z
```

The workflow refuses a tag whose version differs from `appVersionName`, verifies the
release certificate `6ca0e140…a9a99`, and creates a **draft** release with APKs,
R8 mappings and the core Maven zip. If no run appears, Actions for the fork still
needs enabling/approval in the GitHub UI.

## 4. Fallback: signed build locally

Only if Actions cannot run. Requires `custom.properties` (gitignored) pointing at a
local keystore folder outside the repo (e.g. `<keystore-dir>/ei-reader`).

```
gradlew :app:assemblePlainRelease :app:assembleMangaRelease \
  -PabiSplits=true -Pgroup=com.github.rickyond.ei-reader -Pversion=X.Y.Z \
  -PlocalPropertiesFilePath=<abs path>/custom.properties
```

Artifacts: `app/build/outputs/apk/plain/release/app-plain-{arm64-v8a,universal}-release.apk`,
`app/build/outputs/apk/manga/release/app-manga-release.apk`, plus
`app/build/outputs/mapping/*/mapping.txt`.

## 5. Verify before publishing

- `apksigner verify --print-certs` on each APK shows SHA-256 `6ca0e1404859acdc1db82a82e8dd6f53cc961a41f4211bb86524551f948a9a99`.
- ABIs: arm64 APK = `arm64-v8a`; universal and manga = four ABIs.
- `sha256sum` every artifact and put the list in the release notes.
- Release notes: the workflow generates the changelog in English and Indonesian
  (no other languages); add highlights, checksums and known issues, then publish
  the draft.

## 6. Publish

- `gh release edit vX.Y.Z --draft=false` (or the UI). `AppUpdateChecker` reads
  `releases/latest`, so the newest published tag is what users get — never publish
  an older tag afterwards.
- `gh release upload vX.Y.Z <files> --clobber` to replace an asset on the same tag.

## 7. Debug build (second repo)

- `gradlew :app:assemblePlainDebug`; output `app/build/outputs/apk/plain/debug/app-plain-debug.apk`.
- Check `aapt2 dump badging`: `dev.eireader.app.debug`, `versionName` = bumped version + `-debug`.
- Publish to `rickyond/ei-reader-builds`; tag `vX.Y.Z-plain-debug`, asset named exactly
  `app-plain-debug.apk` (that is the name the earlier uploads used):

```powershell
gh release create vX.Y.Z-plain-debug app/build/outputs/apk/plain/debug/app-plain-debug.apk `
  --repo rickyond/ei-reader-builds --title "vX.Y.Z plain debug" `
  --notes "Private debug build vX.Y.Z. sha256: <hash>"
```

- Optional QA: install on emulator, restart app, measure cold start (`docs/TESTING.md`).
