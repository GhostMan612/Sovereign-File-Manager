<!-- Genesis: new file, 8 Dec 2026 — Sovereign-File-Manager repo-root cognitive file, 4-file protocol (Vision-Engine PR #47 pilot pattern). -->
# brain.md — Sovereign-File-Manager

**What this file is.** Sovereign-File-Manager's repo-root cognitive file under the
4-file Cognitive Root Protocol. A map, not an encyclopedia: directory /
module topology, entry points, commands, and typed links to external
knowledge. Pointers only — never inline full docs. Every path in the
on-main section was verified against main's tree (`5f15838`, 8 Dec 2026).
Paths in open PRs are marked as such and are NOT on main yet. Distinct
from the Codex Brain skill and from the Drive "coding cheat sheets"
folder. If this file disagrees with the Phase 0 blueprint, the blueprint
wins — and Glenn's decisions win over both.

## Read order

`soul.md` → `intent.md` → `memory.md` → `brain.md`, before touching
code.

## Topology (on main)

```
.                               # repo root — main is README-only
└── README.md                    # title only (single commit 5f15838, 7 Sep 2026)
```

## Topology (PR #1 branch — NOT on main)

Branch `wo-001-seed-vertical-slice`, head `b20ea449` (verified live
8 Dec 2026 ~04:05 CST). 36 files.

```
.                               # repo root (PR #1 branch)
├── LICENSE                      # MIT
├── README.md
├── build.gradle.kts / settings.gradle.kts / gradle.properties
├── gradle/                      # libs.versions.toml, wrapper/ (jar + properties)
├── gradlew / gradlew.bat
├── .gitignore
├── app/
│   ├── build.gradle.kts / proguard-rules.pro
│   ├── src/main/AndroidManifest.xml
│   ├── src/main/java/com/sovereign/filemanager/
│   │   ├── MainActivity.kt      # single-activity host
│   │   ├── FileBrowserViewModel.kt
│   │   ├── FileEntry.kt / FileOperations.kt / FileRepository.kt
│   │   ├── SafOperations.kt / SafRepository.kt
│   │   ├── TrialClock.kt        # pure-JVM trial clock (D1)
│   │   └── ui/FileBrowserScreen.kt
│   ├── src/main/res/
│   │   ├── drawable/            # ic_launcher_background/foreground (folder glyph)
│   │   ├── mipmap-anydpi-v26/   # adaptive launcher icon
│   │   └── values/              # colors.xml, strings.xml, themes.xml
│   └── src/test/java/com/sovereign/filemanager/
│       └── FileEntryTest.kt / FileSortingTest.kt /
│           FileOperationsTest.kt / TrialClockTest.kt
└── docs/blueprint/
    ├── phase-0-blueprint.md     # architecture, WO-002..WO-008, decisions D1–D6
    └── wo-001-seed.md           # scope, acceptance criteria, gates, JVM run
```

## Modules (PR #1 branch — NOT on main)

- `FileEntry.kt` — entry model (`FileEntry`) + sort (`sortedByOrder`:
  name/size/date, dirs-first).
- `FileRepository.kt` — local directory listing.
- `FileOperations.kt` — rename / delete (confirmed) / local copy-move;
  guards (refuse overwrite, move-into-itself).
- `SafOperations.kt` / `SafRepository.kt` — SAF copy-move-in + SAF
  tree state.
- `FileBrowserViewModel.kt` — browser state (directory, sort, filter,
  hidden toggle, pending ops).
- `FileBrowserScreen.kt` (`ui/`) — Compose browser UI.
- `TrialClock.kt` — pure-JVM days-remaining from first-run epoch (D1).
- `MainActivity.kt` — single-activity host; owns runtime-permission
  requests and the SAF tree picker (both need an Activity result
  launcher). First-run trial stamp.

## Entry points

- `MainActivity.kt` (`.../filemanager/MainActivity.kt`) — the only
  activity; `onCreate` → `setContent { FileBrowserScreen(...) }`.
  Splash (PR #14, not on main yet): `installSplashScreen()` →
  `setTheme(app theme)` → `setContent`.
- `FileBrowserViewModel.kt` — `loadDirectory(File)`,
  `loadSafTree(uri, name)`, `openGgufStore()`, `copyToSaf` /
  `moveToSaf`.
- `FileEntry.kt` — `sortedByOrder` is the sort entry point.
- `TrialClock.kt` — `TrialClock.daysRemaining(firstRunMs, nowMs)`.

## Commands (exact; laptop is the acceptance authority)

- JVM suite (VM, pure-JVM files only): the exact invocation is in
  `docs/blueprint/wo-001-seed.md`, section "JVM test run (VM)" —
  Temurin JDK 17.0.21+9 + Kotlin compiler toolchain at
  `~/workspace/tmp/ve-toolchain/`; `K2JVMCompiler` compiles the pure
  files, `JUnitCore` runs the test classes. Base result at PR #1: OK,
  36/36. The code stack grew the file list (174 tests at #14); the
  per-step file lists are in
  `reconciliation-2026-12-08/STACK-REPORT.md` (workspace). The suite
  never proves Android-side code.
- Laptop gate (PowerShell, repo root, from the PR #1 body):
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"  # JDK 17-21 only (JDK 25 unsupported)
  $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
  .\gradlew.bat testDebugUnitTest
  .\gradlew.bat assembleDebug
  ```
  Acceptance: both exit 0; `assembleDebug` produces `app-debug.apk`.
- Device: Moto G (2025). Install `app-debug.apk`; run the acceptance
  criteria in `docs/blueprint/wo-001-seed.md` (list/navigate,
  sort/filter, rename/delete-confirmed, SAF copy-move-in, trial
  indicator, GGUF shortcut, splash checks).

## Knowledge links (typed)

- **Handbooks** — 0 on main; 13 in draft PRs #15–#27
  (`docs/handbooks/`, one combined "00" PDF per set + cumulative
  README): Kotlin & Android; Jetpack Compose; Android Gradle
  KTS/NDK/16KB; Multimedia/MediaStore/FFmpeg/Whisper; SQL & SQLite;
  Google Play Billing v1.1 (D5 Pack 11 addendum); Metered AI
  Proxy/Trial Guardrails; Git & CI-CD v1.1; Testing & QA v1.2; Android
  Security Hardening; Offline Backup/Restore; On-Device AI & Local
  LLMs; Android Graphics (Filament/Lottie/Canvas).
- **Blueprints** (`docs/blueprint/`, PR #1 branch):
  `phase-0-blueprint.md` (architecture, WO-002..WO-008, decisions
  D1–D6), `wo-001-seed.md` (scope, acceptance criteria, gates, JVM
  run).
- **REA reports** (workspace): `rea-pass-1-2026-12-07.md`,
  `rea-pass-2-2026-12-07.md` (top 12, decomp ledger; AnExplorer
  Apache-2.0 is the only reusable-code candidate; GPL/proprietary
  ideas-only).
- **Clean-room specs** (workspace):
  `rea-pass-2-work/specs/wo-002-conflict-policy-spec.md` (FMP
  four-outcome policy),
  `rea-pass-2-work/specs/wo-003-fts4-index-spec.md` (Files-by-Google
  FTS4 design).
- **Splash Layer-3 spec** (workspace):
  `splash/logo-and-launch-composable-spec.md` (logo design + launch
  composable; Lottie preferred).
- **Reconciliation spec pack** (workspace only):
  `reconciliation-spec-2026-12-08.md` (§1 REPO_STATE snapshot, §2 CI
  workflow, §3 laptop/device gates, §4 merge sequence, §5 decisions
  owed, §6 laptop-only items).
- **Gap audit** (workspace): `masterbook-gap-2026-12-06.md` (12-set
  proposal + placement corrections).
- **Drive — "coding cheat sheets" folder** (Google Drive, link only —
  do not move; the Codex Brain skill inventories it; 64 sets as of
  8 Dec ~00:07 CST). PDFs are human reading; the canonical agent
  memory is Markdown.

## Pending — in open PRs, NOT on main (do not cite as on-main paths)

- **Code stack** (all drafts, mergeable/clean, 0 check runs): #1 → #5
  → #9 → #13 → #3 → #4 → #2 → #6 → #7 → #8 → #10 → #11 → #12 →
  #14. Top #14 `ce9dee95` (splash Layers 1+2), 16 commits ahead of
  main. JVM 174/174 at the top. Per-PR contents: spec pack §1.
- **Handbook stack** (all drafts, mergeable/clean, 0 check runs): #15
  → #17 → #20 → #23 → #27 → #16 → #19 → #22 → #26 → #18 → #21 →
  #24 → #25. Top #25 `dda6d337`, 13 PDFs + cumulative README.
  Per-PR contents: spec pack §1.
- **`docs/state/`** — no REPO_STATE file exists in this repo. The spec
  pack §1 is the snapshot (workspace only); placing a REPO_STATE is a
  laptop-step decision.
- **This foundation** — `soul.md` / `intent.md` / `memory.md` /
  `brain.md` at the repo root, in their own draft PR (this PR). They
  conflict with nothing in the scaffold (no root files of these names
  on main or on the PR #1 branch — verified live).
- **WO remainder** — WO-002–WO-008 specced-not-built (see `intent.md`).
