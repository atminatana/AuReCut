# AuReCut — Agent Instructions

## Quick Commands

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests (JUnit 4, core/ audio logic)
./gradlew lintDebug              # Android lint
./gradlew assembleRelease        # unsigned APK unless KEYSTORE_* env vars set
./release.sh [version]           # signed release APK (needs keystore, ANDROID_HOME)
```

## Project Layout

```
app/src/main/java/org/aurecut/app/
  core/    pure Kotlin: PCM, resampling, normalization, peak pyramid,
           FLAC/WAV writers, time format, effects, undo/redo, WorkDir
  audio/   Android audio: AudioRecord service, decoder, AAC/Opus encoder,
           exporter, range player, RecordingController
  ui/      Jetpack Compose screens: start, record, editor, save sheet
  AppViewModel.kt, MainActivity.kt, AuReCutApp.kt
app/src/test/                   JUnit tests for core/
```

## Design documents

- `docs/editor-ui-rework.md` — plan of the editor UI rework: three transport buttons (Play / Pause / Reset) above the waveform, four zoom buttons to the right, remove Start/End/Length fields and normalization checkbox, Save button at the bottom, normalize dialog (-1 dBFS default), language picker on the start screen, strings audit across all 8 locales.

### New files in `core/` (editing rework)

- `Effect.kt` — `Effect.TrimEdges(startFrame, endFrame)` and `Effect.Normalize(targetDb)`
- `EffectProcessor.kt` — applies an `Effect` to a `PcmClip`, writes result to `WorkDir`
- `EditorDoc.kt` — `EditorState` data class + `EditorDoc` with undo/redo stacks (max 20)
- `OperationCancelled.kt` — cancellation exception (moved here from `audio`)
- `WorkDir.kt` — temp file management (moved here from `audio`)

## Architecture Notes

- **core/** = no Android deps, pure Kotlin. Safe to unit-test on JVM.
- **audio/** = Android MediaRecorder/MediaCodec/MediaMuxer, foreground service for background recording.
- **AppViewModel** = single source of truth for UI state (screen, selection, playback, export, undo/redo).
- **EditorDoc** = holds current `EditorState` + past/future stacks. `applyEffect()` pushes to past, clears future. `undo()`/`redo()` move between stacks.
- **Playback** = `RangePlayer` supports `play()`/`pause()`/`resume()`/`seekTo()`/`stop()`. State: `PlaybackState.Idle/Playing/Paused`.
- **Effects** = non-destructive: produce a new `PcmClip` in `WorkDir`. Original clip preserved on undo stack.
- **WorkDir** = private cache for decoded PCM work files and effect results; cleaned on editor exit or app start.
- **RecordingController** = foreground service, communicates via Kotlin Flow (`RecState`).

## Key Conventions

- **No Internet permission** — privacy by design. No analytics, ads, or network calls.
- **Signing** — release build reads `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` from env. CI uses GitHub secrets.
- **Version code** = `major*10000 + minor*100 + patch` (e.g., 1.2.3 → 10203).
- **Minor/patch ≤ 99** enforced by release workflow and `release.sh`.
- **Translations** — copy `values/strings.xml` → `values-<lang>/strings.xml`, add locale to `locales_config.xml`.
- **Code style** — Kotlin official (`kotlin.code.style=official` in gradle.properties).

## Playback Commands (AppViewModel)

| Method | Behavior |
|--------|----------|
| `playPauseOrReset()` | Idle→play from `selStart`; Playing→pause; Paused→resume |
| `pausePlay()` | Pause playback (track stays alive) |
| `resumePlay()` | Resume after pause |
| `resetPlay()` | Stop and reset play position to `selStart` |
| `stopPlay()` | Full stop, release track |

## Effect Commands (AppViewModel)

| Method | Behavior |
|--------|----------|
| `applyEffect(Effect)` | Apply `TrimEdges` or `Normalize` to selection; push to undo stack |
| `undo()` | Restore previous `EditorState`; returns `true` if undone |
| `redo()` | Restore next `EditorState`; returns `true` if redone |

## Testing

- Unit tests only (`testDebugUnitTest`), no instrumented tests.
- Run single test: `./gradlew testDebugUnitTest --tests "org.aurecut.app.ResamplerTest.upsample44100To48000KeepsTheSine"`
- Tests cover: `TimeFormat`, `ViewWindow`, `Resampler`, `PcmPipeline`, `PeakPyramid`, `Normalizer`, `FlacEncoder`.

## CI / Release

- **CI** (`.github/workflows/ci.yml`): runs on push to `main` and PRs — `testDebugUnitTest lintDebug assembleDebug`, uploads debug APK.
- **Release** (`.github/workflows/release.yml`): triggered by tag `v*` — builds signed APK, verifies signature, publishes GitHub Release with notes and SHA-256.

## Local Prerequisites

- JDK 17 (`java -version` → 17.x)
- Android SDK platform 35 (`ANDROID_HOME` or `local.properties` with `sdk.dir=`)
- `gradlew` executable (already in repo)

## Gotchas

- `assembleRelease` without env vars → **unsigned** APK. Use `release.sh` or set env vars.
- `release.sh` defaults keystore to `~/projects/AuReCutKeys/aurecut-release.jks`; override via `KEYSTORE_PATH`.
- Opus only supports 8/12/16/24/48 kHz; other rates are resampled to 48 kHz automatically.
- WAV files > 4 GB rejected (WAV format limit).
- `lint { abortOnError = false }` — lint failures don't break the build.
- `saveName` is publicly settable (SaveSheet edits it directly).
- `doc` is now `EditorDoc` (core package); use `state` property for `EditorState?` access (`state?.clip`, `state?.clip.frames`, etc.).