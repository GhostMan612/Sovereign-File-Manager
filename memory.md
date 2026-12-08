<!-- Genesis: new file, 8 Dec 2026 — Sovereign-File-Manager repo-root cognitive file, 4-file protocol (Vision-Engine PR #47 pilot pattern). -->
# memory.md — Sovereign-File-Manager

**What this file is.** Sovereign-File-Manager's repo-root cognitive file under the
4-file Cognitive Root Protocol. A compact snapshot of verified state:
main SHA, test counts, open items, hardware quirks, post-mortems.
Updated post-merge or on a milestone — not on every PR. Distinct from
the Codex Brain skill and from the Drive "coding cheat sheets" folder.
If this file disagrees with the Phase 0 blueprint, the blueprint wins —
and Glenn's decisions win over both.

**Snapshot date:** 8 Dec 2026. Main + PR inventory verified live ~04:05 CST.

**For changing state, read the reconciliation spec pack**
(`reconciliation-spec-2026-12-08.md`, workspace only) **and the live
API.** Open-PR states, CI results, and the decision list go stale within
hours; they live there, not here. No REPO_STATE file exists in this repo
— this file carries only the slow-moving facts, and §1 of the spec pack
is the snapshot until one is placed.

## Verified main

- Main: `5f15838` — "first commit", README title only, 7 Sep 2026.
  Nothing has ever merged.
- 0 of 27 PRs merged; 27 open, all drafts. 0 standalone issues (all
  open items are PRs).
- CI: none. `.github/workflows` 404. 0 check runs on every head.
- Branches: 28 total — `main` + 27 PR branches, one per open PR. No
  orphan branches, no stale branches.

## Test counts (verified)

- JVM suite at the top of the code stack (#14 `ce9dee95`): **174/174,
  OK** (coordinator-run on this VM during the 8 Dec reconciliation;
  log at `reconciliation-2026-12-08/jvm-pr14-run.log`). Only warnings:
  `createTempDir` deprecations in PR #11's `DirectorySizeTest`.
- Per-PR cumulative counts (36 at PR #1 → 174 at #14) are in §1 of the
  reconciliation spec pack. Pure-JVM files only — the suite never
  proves Android-side code.
- Android module compile: **UNTESTED everywhere** (no Android SDK on
  this VM). Device gate: **UNTESTED** (no device on this VM). The
  laptop/CI gates are the acceptance authority for Android-side code.

## Open items (no PR covers these)

- WO-002 remainder (SAF subfolder nav, SAF rename/delete, conflict
  dialog UI); WO-003 FTS4 index; WO-004 archive-as-folder navigation;
  WO-005 sharing; WO-006 duplicates finder; WO-007 bookmarks; WO-008
  a11y/hardening. All specced-not-built in
  `docs/blueprint/phase-0-blueprint.md` (PR #1 branch).
- No `docs/qa/` anywhere (QA D15 not adopted — FM-9 open).
- No REPO_STATE file in the repo.

## Hardware quirks

- **Moto G (2025)** — the target device (D4). Zero device evidence on
  it yet. Do not claim Moto G coverage.
- **This VM has no Android SDK, no system Java, and no device.**
  Pure-JVM tests run via Temurin JDK 17.0.21+9 at
  `~/workspace/tmp/ve-toolchain/` (Kotlin compiler toolchain beside
  it). Android compile + device gates run on Glenn's laptop.
- `/tmp` on this VM is wiped mid-task and nearly full — keep working
  files under `~/workspace/`, never `/tmp`.

## Post-mortems (durable lessons, earned the hard way)

1. **The GGUF root lock was reversed within the hour.** 6 Dec 2026:
   root locked 21:14, Glenn reversed it 22:13 ("Stop, keep
   Documents"). The D3 shortcut was re-pointed the same night (commit
   `b20ea44`). Never re-propose the root path.
2. **Never chain a branch delete after a merge.** 4 Dec 2026 (fleet
   lesson): a failed draft-PR merge was followed by the chained delete,
   which removed the PR's head branch and auto-closed the PR. Prune
   only after confirming the merge succeeded, as a separate step.
3. **The list endpoint returns `mergeable: null` while GitHub
   computes.** Always use the per-PR endpoint before claiming
   mergeable/clean.
4. **The raw REST merge and `ready_for_review` endpoints 404 on this
   token.** Use `gh pr merge --squash` and `gh pr ready` (verified
   8 Dec 2026, Atlas PR #60).
5. **Handbook PRs collide on `docs/handbooks/README.md`.** Only the
   first merges cleanly; the rest need rebase + a cumulative README.
   The 13 handbook PRs were stacked in set order (#15→#25) during
   reconciliation for exactly this reason.
6. **Draft PRs cannot merge via the API.** Mark ready first.
7. **No workflow files from this VM.** The token 403s on
   `.github/workflows/*` — CI workflow is Glenn's browser step.

## Decisions still Glenn's (do not settle in a PR body)

- **D2 — root access** (open since 6 Dec 2026). Whether the app gets
  root (libsu) support.
- **Trash design** — default-on size-capped bin vs 30-day DB-backed
  trash vs none (pass-2 findings).
- **Shizuku as a third access path** — adopt or not.
- **D5 — confirm closed via the Pack 11 addendum.** The v1.1 master
  in PR #16 contains the D5 material; two deltas are NOT decided:
  (i) the book lists a walkthrough video, the blueprint says Google's
  page does not require one; (ii) the book says declare the permission
  only in submitting flavors, the manifest declares it in the base
  manifest. Glenn has NOT confirmed D5 closed.
- **Stack decision A — `FileEntry.isArchive` semantics.** The stack
  defines the union (`!isDirectory && (extension == "zip" ||
  FLAG_ARCHIVE set)`); needs Glenn's confirmation (flag-only vs
  extension-only vs union).
- **Stack decision B — `MimeTypes.kt` collision.** The pure-JVM table
  keeps the name; #6's `MimeTypeMap` wrappers moved to
  `MimeTypeMapLookup.kt`. Needs Glenn's confirmation (or the opposite
  assignment).
- **Merge order** — the stacks as built ARE the proposed order (spec
  pack §4); any reorder is Glenn's call.
- Full list with options: reconciliation spec pack §5.

## Standing rules (pointers, not copies)

- Shared GGUF store: `Documents/.Sovereign_GGUFs` via SAF, never
  storage root.
- Merge rule: green CI on the head + MERGEABLE/CLEAN, drafts ready
  first, squash-merge, prune after confirming, red stays open.
- SAF-primary; free + 10-day Pro trial; TrialClock pure-JVM, no faked
  purchase verification.
- Blueprint wins on conflict; Glenn's decisions win over both.
