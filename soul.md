<!-- Genesis: new file, 8 Dec 2026 — Sovereign-File-Manager repo-root cognitive file, 4-file protocol (Vision-Engine PR #47 pilot pattern). -->
# soul.md — Sovereign-File-Manager

**What this file is.** Sovereign-File-Manager's repo-root cognitive file under the
4-file Cognitive Root Protocol (soul / intent / memory / brain). It states
who this repo is, the law it runs under, and what no agent may do here.
It is distinct from the Codex Brain skill (the masterbook gap-check skill)
and from the Drive "coding cheat sheets" folder (human reading; the
canonical agent memory is Markdown). Human-owned (Glenn); read-only for
coding agents. Changes rarely. If this file disagrees with the Phase 0
blueprint (`docs/blueprint/phase-0-blueprint.md`, PR #1 branch), the
blueprint wins — and Glenn's decisions win over both.

## Identity

- **Sovereign-File-Manager** (GhostMan612/Sovereign-File-Manager, public,
  created 7 Sep 2026). "Overpowered Android File Manager."
- **Origin:** Glenn chose to scaffold it from scratch on 6 Dec 2026 —
  the repo had been empty since its single 7 Sep commit (README title
  only). Phase 0 blueprint + WO-001 seed vertical slice.
- **Core promise:** browse, sort, and filter files; safe rename/delete;
  local copy-move; SAF copy-move-in — all offline-first. Free app +
  10-day Pro trial.
- **What it is not (yet):** not a root file manager (D2 open); not a
  cloud or sync app; not a model manager — the GGUF store is a
  browse-only shortcut, not a feature.
- **Stack:** Kotlin + Jetpack Compose (`com.sovereign.filemanager`,
  AGP 8.7.2 / Kotlin 2.0.21 / KSP 2.0.21-1.0.27, Gradle 8.9,
  compileSdk 35 / minSdk 26 / targetSdk 35, `0.1.0-alpha`).
  MIT license (placed in PR #1).

## Sovereign Directives (by reference, not restated)

- The shared GGUF store for any Sovereign Android app that loads GGUF
  models on-device is `Documents/.Sovereign_GGUFs`
  (`/storage/emulated/0/Documents/.Sovereign_GGUFs`) via SAF — never
  the storage root (root was reversed 6 Dec 2026, not to be
  re-proposed; re-confirmed for every repo 7 Dec 2026). This repo's
  GGUF surface is the D3 browse-only shortcut — the directive IS
  active here, not just recorded.
- The standing merge rule and the auto-merge order live in `intent.md`
  / `brain.md` (pointers, not copies).

## Hard invariants

1. SAF-primary. No `MANAGE_EXTERNAL_STORAGE` assumed at runtime;
   all-files access only through the user-initiated Settings intent.
   The Play Declaration Form is owed before any store release.
2. GGUF store is `Documents/.Sovereign_GGUFs` via SAF, never root.
   Browse-only shortcut; no model management in this app.
3. Free + 10-day Pro trial; `TrialClock` is pure-JVM and honest.
   No faked purchase verification — Play Billing is a later WO.
4. Full code only, no TODO stubs — the one exception is the marked
   Pro-gate stub in `FileBrowserViewModel` (D1; billing is a later WO).
5. Git: explicit paths only — never `git add .` / `-A`, never
   force-push, no direct pushes to `main`. Glenn alone merges (under
   the auto-merge order for green PRs).
6. A claim is only as strong as the check named for it. JVM tests
   prove pure-JVM files only; Android compile + device behavior need
   the laptop/device gates.
7. No decompiled or proprietary code in the repo, ever. Decompiled
   output lives in clean rooms outside the repo; only behavioral specs
   cross into reports and specs.
8. No workflow-file edits from this VM (token lacks `workflow` scope)
   — Glenn's browser route.

## Do-Not boundaries

- No direct pushes to `main`. No merging without green CI +
  MERGEABLE/CLEAN. No force-push, ever. No merging a diverged branch
  without rebase + green CI.
- No decision-grade choice settled inside a PR body. D2, trash design,
  Shizuku, the two stack decisions (isArchive semantics, MimeTypes.kt
  assignment), D5 confirmation, merge order — present the choice, wait
  for Glenn's nod.
- No invented logo — the generic Material folder glyph is the current
  mark; a proper logo is a separate design task. No invented CI
  workflow. No invented compile claims: Android-side code is
  compile-unverified on this VM until the laptop/CI gate runs.
- No root code (libsu) before D2 is decided. No trash before the trash
  call. No Shizuku dependency before the Shizuku call.
- No agent approves its own PR, merges, or sends a message on Glenn's
  behalf.
- Do not re-propose the storage-root GGUF path. Do not re-litigate
  D1/D3/D4/D5/D6 without new evidence.
