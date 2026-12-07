# Sovereign-File-Manager

Overpowered Android File Manager — offline-first, local-only, no network calls.

> **Status: Phase 0 blueprint + WO-001 seed vertical slice (draft).**
> Main was a title-only README (`5f15838`, 7 Sep 2026) until this scaffold.
> See [`docs/blueprint/phase-0-blueprint.md`](docs/blueprint/phase-0-blueprint.md) for the full plan
> and [`docs/blueprint/wo-001-seed.md`](docs/blueprint/wo-001-seed.md) for what this slice does
> and does not do.

## What it is

A native Android file manager (Kotlin + Jetpack Compose, package
`com.sovereign.filemanager`) that treats the user's own storage as theirs:
browse, search, sort, rename, copy, move and delete files and folders on
device, with full-folder access through the Storage Access Framework (SAF)
tree picker where scoped storage otherwise blocks it. No account, no cloud,
no telemetry, no ads.

WO-001 ships the smallest real vertical slice: a Gradle project, a Compose
file browser (list / navigate / sort / filter / details / rename / delete /
copy / move), storage-permission handling, and pure-JVM unit tests for the
file model, sorting, path handling and file operations.

## Build

Requires JDK 17–21 and the Android SDK (compileSdk 35). This VM has neither
— the Gradle gate runs on Glenn's laptop or CI.

```powershell
# Windows laptop (PowerShell, from the repo root)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"  # adjust to your install
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest
```

Pure-logic JVM tests (no Android SDK needed) can also be run with the
Temurin JDK 17 + kotlin-compiler-embeddable toolchain — see
`docs/blueprint/wo-001-seed.md` § "JVM test run (VM)".

## Layout

```text
app/                  Android app module (Compose UI, ViewModel, SAF)
  src/main/java/com/sovereign/filemanager/
    FileEntry.kt        Pure file model, sorting, filtering, path helpers
    FileOperations.kt   Pure java.io.File ops: rename / copy / move / delete
    FileRepository.kt   Directory listing (java.io.File)
    SafRepository.kt    SAF tree listing (DocumentFile)
    SafOperations.kt    SAF tree copy/move via ContentResolver streams
    FileBrowserViewModel.kt
    MainActivity.kt     Permission + SAF launcher wiring
    TrialClock.kt       Pure-JVM 10-day Pro-trial clock (D1)
    ui/FileBrowserScreen.kt
  src/test/java/com/sovereign/filemanager/
    FileEntryTest.kt  FileSortingTest.kt  FileOperationsTest.kt  TrialClockTest.kt
docs/blueprint/
  phase-0-blueprint.md  What the app is, architecture, phased plan, decisions
  wo-001-seed.md        This slice: scope, acceptance criteria, gates
```

## Decisions resolved (Glenn, 6 Dec 2026 ~21:48 CST)

- **D1** Free + 10-day trial of Pro, paid Pro version, two flavors (`free`
  `com.sovereign.filemanager` / `pro` `com.sovereign.filemanager.pro`).
  Pure-JVM `TrialClock` + unit tests; honest trial indicator in the UI.
  Play Billing / license verification is a later WO.
- **D3** Shared GGUF store (`/storage/emulated/0/.Sovereign_GGUFs`) gets a
  browse-only "AI model folder" shortcut, visible without hidden files on.
  No model management — that is the AI apps' job.
- **D4** Target device confirmed: Moto G (2025).
- **D5** Play policy for `MANAGE_EXTERNAL_STORAGE` verified against
  Google's policy page — file managers are a permitted use; Play Console
  Permissions Declaration Form + approval owed before any store release.
  Side-load/F-Droid first.
- **D6** Package kept as `com.sovereign.filemanager` ("Sovereign-FileManager"
  is not a valid applicationId); display name is "Sovereign FileManager".

Still open: **D2** root access. Full list + wording:
`docs/blueprint/phase-0-blueprint.md` § "Decisions".

## License

MIT — see [LICENSE](LICENSE).
