# Contributing to EI Reader

Thanks for taking the time to help. The project is an Android app written in Kotlin with Jetpack Compose.

EI Reader is a GPL-3.0 fork of [MiruTime](https://github.com/HnDK0/MiruTime). Everything below applies to work in this repo.

## Before you start

- **Fork scope** is decided here: EPUB/FB2 reading, in-reader LLM translation, per-book glossary consistency, and TTS. Existing manga, video and plugin-source features are maintained for compatibility, not expanded as new focus areas.
- **Upstream features** (screens, options, defaults, new modules) are decided by the MiruTime maintainer. If the change belongs upstream, open an issue at [HnDK0/MiruTime](https://github.com/HnDK0/MiruTime) first and send the PR there.
- **Security issues** must be reported privately — see [SECURITY.md](SECURITY.md).

## Requirements

- JDK 21
- Android SDK 37 (compile/target), minSdk 26
- Android Studio with the bundled Kotlin/AGP toolchain

## Build and run

```bash
git clone https://github.com/rickyond/ei-reader
cd ei-reader
git remote add upstream https://github.com/HnDK0/MiruTime
./gradlew :app:assembleDebug
./gradlew :app:installDebug   # device or emulator connected
```

AGP installs the matching NDK and CMake on the first build. Point Gradle at the SDK with `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`.

## Fork specifics

- Branding lives in `app/src/main/res/values*/strings.xml` (`app_name`, `header_app_icon`) and in `app/build.gradle.kts` (`applicationId = dev.eireader.app`, debug label).
- Kotlin packages (`dev.eireader.*`), Gradle modules (`:eireader-core`, `:eireader-data`), `Ei*` symbols, log tags, storage names and backup names use the EI Reader names. `LegacyStorageMigration` moves pre-rename install data (`eireader.db`, preferences, plugin folder) on first start, and restore still accepts old archives. Do not add new `mirutime` identifiers outside those migration/back-compat constants.
- Updates from upstream are a manual cherry-pick/merge step: `pwsh tools/upstream-sync.ps1` fetches `upstream` and creates a branch with the upstream tree mapped to the EI Reader names (`dev.mirutime` -> `dev.eireader`, `:mirutime-*` -> `:eireader-*`, `Miru*` -> `Ei*`). Merge that branch; conflicts only show in files this fork already customised. The `upstream` remote stays read-only.
- `eireader-core` is published for the plugin tester under the fork's `com.github.rickyond.ei-reader` Maven group in the release workflows.
- Canonical docs are tracked: `AGENTS.md` and `docs/*.md` (except local `docs/DEVLOG.md`/`docs/RESEARCH.md`). Read the area doc before editing and update it in the same commit. `local.properties`, `custom.properties` and keystores stay local/ignored.
- Project skills for OpenCode live in `.opencode/skills/ei-reader-*`; they route to the docs and keep only a short invariant summary, not full duplicates.

## Tests

Run only the modules you touched; the full suite runs in CI.

```bash
./gradlew :eireader-core:jvmTest :eireader-data:jvmTest :translator:jvmTest
./gradlew :core-reader-model:test
./gradlew :ui-kit:testDebugUnitTest :feature-reader:testDebugUnitTest :feature-tts:testDebugUnitTest
./gradlew :<module>:lintDebug
./gradlew :app:testPlainDebugUnitTest --tests '*ArchitectureBoundaryTest'   # import/boundary changes
./gradlew :app:testPlainDebugUnitTest :app:assemblePlainDebug             # full app unit suite + debug build
```

A bug fix needs a regression test. Empty or fully skipped test runs do not count as passing.

## Modules

| Module | Responsibility |
|---|---|
| `:app` | UI, navigation, platform integration, feature wiring |
| `:ui-kit` | Shared design tokens and components |
| `:feature-reader` | Reader UI, paging and reader state |
| `:feature-tts` | Text-to-speech playback and overlay |
| `:core-reader-model` | Pure reader document model |
| `:eireader-core` | Domain contracts, plugin runtime, storage contracts |
| `:eireader-data` | Room KMP persistence (`eireader.db`) |
| `:translator` | Translation providers and queue |
| `:core-log` | `EiLog` logging facade |
| `:image-loader` | Image fetching and caching |
| `:manga-vision`, `:manga-engine`, `:manga-translate` | Manga flavor only (plain build does not compile them) |

Module boundaries are enforced by `ArchitectureBoundaryTest` and dependency tests. Do not add a dependency that crosses them without updating the test.

## Code guidelines

- Kotlin and Compose conventions of the surrounding code; no new dependencies without a clear need.
- Do not silence a diagnostic that points to a real problem. Platform-required annotations (for example `@SuppressLint("SetJavaScriptEnabled")` with its comment) are fine; `@Suppress` to hide a warning you did not fix is not.
- All user-facing strings live in the default `values/strings*.xml` (app) and module string files, and must be added to all 10 translated locales (`ru`, `es`, `pt`, `in`, `vi`, `fr`, `de`, `it`, `tr`, `ar`) - `StringResourceParityTest` guards this.
- UI rules are in `docs/DESIGN_SYSTEM.md`: use `Ei*` wrappers from `:ui-kit`, no raw Material controls, no numeric shape/color/font literals outside `:ui-kit`, no modal-in-modal.
- Logs go through `EiLog` only, with a stable `event=<name>`. Never log chapter bodies, queries, full URLs, cookies, tokens, keys or SAF paths.
- New domain APIs are `suspend`; callbacks are for platform events only (TTS, progress).
- New code should follow the existing patterns for chunked reads (`LIMIT`, keyset), prefs stores and error handling (`Outcome` in `:eireader-core` and `:translator`).
- Local UI layout stays `private` in its screen; a second use moves it to `:ui-kit`.
- Read `AGENTS.md` and the relevant `docs/*.md` before coding; update the matching doc in the same commit (Definition of Done table in `AGENTS.md`).

## Pull requests

- One logical change per PR; keep unrelated formatting out of the diff.
- Describe what changed and why, link the issue, list the gate commands you ran.
- UI changes: attach a screenshot or a short recording.
- Add a regression test for every bug fix and cover the affected modes (split, parallel, TTS).
- Update the affected `docs/*.md` (and `ROADMAP.md` if it closes/opens backlog) in the same change.
- Do not commit secrets, keystores, `local.properties` or generated build output.

## Commits

Use Conventional Commits, English, imperative, lowercase after the prefix, up to 72 characters:

```
feat(reader): translate chapters loaded ahead of the active one
fix(updates): wait for charging before showing next run
```

Scope is the affected area (`reader`, `library`, `finder`, `settings`, `download`, `backup`, `tts`, `video`, `app`, …). Explain what and why in the subject; put details in the body when needed.
