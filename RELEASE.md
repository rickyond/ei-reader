# Release checklist

Tag `v*` runs `.github/workflows/release.yml` (signed, draft release in this repo).
Every step below assumes `main` is green in the manual CI workflow.

On this fork a tag push starts no run at all (see `ROADMAP.md`). The workflow also
accepts `workflow_dispatch`, so release with
`gh workflow run release.yml --repo rickyond/ei-reader --ref vX.Y.Z` after pushing
the tag. The version guard still refuses a tag that does not match
`appVersionName`.

## 1. Version

- Bump `val appVersionName` in `app/build.gradle.kts`; `versionCode` is derived, `appVersionCode` stays 6 digits (major*1_000_000 + minor*1_000 + patch).
- Commit as `chore(release): vX.Y.Z` so the generated changelog skips it.
- Update the "Status" line in `README.md` if the feature set changed.

## 2. Gate (same list as `release.yml`, run before tagging)

```
gradlew :core-reader-model:test :ui-kit:testDebugUnitTest :ui-kit:lintDebug \
  :core-log:testDebugUnitTest :core-log:lintDebug \
  :feature-tts:testDebugUnitTest :feature-tts:lintDebug \
  :feature-reader:testDebugUnitTest :feature-reader:lintDebug \
  :mirutime-core:jvmTest :mirutime-data:jvmTest :translator:jvmTest \
  :image-loader:testDebugUnitTest :image-loader:lintDebug \
  :app:testPlainDebugUnitTest :app:lintPlainDebug
```

Known on Windows only (21 tests, all path-separator fixtures, green on Ubuntu):
`ArchitectureBoundaryTest`, `BookCoverResolverTest`, `BookCoverStoreTest`,
`CoverRefreshTest`, `InlineChapterHtmlTest`, `PreparedChapterBodyTest`,
`PresetBackgroundsTest`, `ShelfSummaryCoverTest`, `LibraryBackupPathsTest` (in
`:mirutime-data`). Treat that exact set as the baseline; a new name is a regression.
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

Only if Actions cannot run. Requires `custom.properties` (gitignored) pointing at
`C:\Users\Sunless\WorkSpace AI\.keystores\ei-reader`.

```
gradlew :app:assemblePlainRelease :app:assembleMangaRelease \
  -PabiSplits=true -Pgroup=com.github.HnDK0.MiruTime -Pversion=X.Y.Z \
  -PlocalPropertiesFilePath=<abs path>/custom.properties
```

Artifacts: `app/build/outputs/apk/plain/release/app-plain-{arm64-v8a,universal}-release.apk`,
`app/build/outputs/apk/manga/release/app-manga-release.apk`, plus
`app/build/outputs/mapping/*/mapping.txt`.

## 5. Verify before publishing

- `apksigner verify --print-certs` on each APK shows SHA-256 `6ca0e1404859acdc1db82a82e8dd6f53cc961a41f4211bb86524551f948a9a99`.
- ABIs: arm64 APK = `arm64-v8a`; universal and manga = four ABIs.
- `sha256sum` every artifact and put the list in the release notes.
- Release notes: the workflow generates commits per language; add highlights and
  known issues, then publish the draft.

## 6. Publish

- `gh release edit vX.Y.Z --draft=false` (or the UI). `AppUpdateChecker` reads
  `releases/latest`, so the newest published tag is what users get — never publish
  an older tag afterwards.
- `gh release upload vX.Y.Z <files> --clobber` to replace an asset on the same tag.

## 7. Debug build (second repo)

- `gradlew :app:assemblePlainDebug`; output `app/build/outputs/apk/plain/debug/app-plain-debug.apk`.
- Check `aapt2 dump badging`: `dev.eireader.app.debug`, `versionName` = bumped version + `-debug`.
- Tag `vX.Y.Z-plain-debug` in `rickyond/ei-reader-builds`, asset named exactly
  `app-plain-debug.apk` (that is the name the earlier uploads used).
