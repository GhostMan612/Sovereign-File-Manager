<!-- Genesis: new file, 8 Dec 2026 — Sovereign-File-Manager repo-root cognitive file, 4-file protocol (Vision-Engine PR #47 pilot pattern). -->
# intent.md — Sovereign-File-Manager

**What this file is.** Sovereign-File-Manager's repo-root cognitive file under the
4-file Cognitive Root Protocol. The north star, the locked decisions, the
active milestone and its Work Orders, and the explicit non-goals. Updated
per milestone or decision lock; finished phases move to history, not to the
bin. Distinct from the Codex Brain skill and from the Drive "coding cheat
sheets" folder. If this file disagrees with the Phase 0 blueprint, the
blueprint wins — and Glenn's decisions win over both.

## North star

An overpowered Android file manager Glenn can verify end to end:
browse/sort/filter, safe copy-move with a conflict policy, SAF grants
that survive restarts, archives as folders, search that answers — all
offline-first. Nothing ships on a claim the gates did not prove.

## Where the product stands (verified live 8 Dec 2026 ~04:05 CST)

- Main: `5f15838` ("first commit", README title only, 7 Sep 2026).
  Nothing has ever merged.
- Open PRs: 27, all drafts, all mergeable/clean, 0 check runs, no CI
  workflow. Two stacks, both rebased during the 8 Dec reconciliation:
  - Code stack #1 → #5 → #9 → #13 → #3 → #4 → #2 → #6 → #7 → #8 →
    #10 → #11 → #12 → #14. Top #14 `ce9dee95` (splash Layers 1+2),
    16 commits ahead of main. JVM 174/174 at the top.
  - Handbook stack #15 → #17 → #20 → #23 → #27 → #16 → #19 → #22 →
    #26 → #18 → #21 → #24 → #25. Top #25 `dda6d337`, 13 commits ahead
    of main; 13 PDFs + cumulative README.
- Handbooks: 0 on main, 13 in draft PRs (#15–#27).
- Splash: Layers 1+2 built (PR #14); Layer 3 (logo + launch
  composable) specced only.
- JVM tests 174/174 at the code-stack top (VM). Android module has
  never compiled anywhere; device gate unrun.

## Locked decisions

- **D1 — free + 10-day Pro trial, paid Pro, two flavors.** Free
  `com.sovereign.filemanager` / pro `.pro` suffix. `TrialClock`
  pure-JVM (days remaining from first-run epoch); honest "Pro trial —
  N days left" indicator. Play Billing / license verification is NOT
  in scope — a later WO. Decided 6 Dec 2026.
- **D3 — GGUF store is a browse-only shortcut.** "AI model folder"
  entry jumps to `Documents/.Sovereign_GGUFs` when it exists. No model
  management (no listing/loading/deleting/verifying/downloading) —
  that is the AI apps' job. Decided 6 Dec 2026; re-pointed from root
  the same day.
- **D4 — target device is the Moto G (2025).** Decided 6 Dec 2026.
- **D5 — MANAGE_EXTERNAL_STORAGE Play policy, corrected.** File
  managers are a permitted use; Play requires the Permissions
  Declaration Form + approval, a justification for why SAF/MediaStore
  is insufficient, and core functionality in the listing. Source:
  Google's Play help page. The page does NOT require a video or
  privacy policy specifically for this declaration. Side-load/F-Droid
  first; declaration owed before any Play release. Decided 6 Dec 2026.
  The Pack 11 addendum (Play Billing v1.1, PR #16) carries the D5
  material. Closed by Glenn 8 Dec 2026 ~11:53 CST (fresh
  re-verification 4/4 checks PASS). Follow-ups: walkthrough video
  optional at submission time; manifest scoping (flavor-gate) owed
  before any Play submission.
- **D6 — package stays `com.sovereign.filemanager`; display name
  "Sovereign FileManager".** ("Sovereign-FileManager" is not a valid
  applicationId.) Decided 6 Dec 2026.
- **GGUF canonical — `Documents/.Sovereign_GGUFs` via SAF, never
  storage root.** Standing rule for ALL Sovereign Android apps
  (Glenn, 6 Dec 2026, re-confirmed 7 Dec 2026). Root is not to be
  re-proposed.
- **QA D15 — one JSON file per QA run** at
  `docs/qa/runs/<date>_<sha>.json`; status `pass | fail | flaky |
  quarantined`. Settled by Glenn, 6 Dec 2026. Not adopted in this repo
  yet — no `docs/qa/` exists (FM-9 open).
- **Auto-merge order (Glenn, 7 Dec 2026 ~17:17 CST):** merge only after
  CI is verified green on the PR head AND the PR is MERGEABLE/CLEAN;
  mark drafts ready first; squash-merge; prune the branch only after
  confirming the merge, as a separate step, never chained; red stays
  open. Applies to handbook and knowledge-base draft PRs too.

## Active milestone — reconciliation queue

Land the 27-PR queue, in order, with CI + laptop gates proving each
landing. The merge sequence is in the reconciliation spec pack (§4):
code stack bottom-up, then handbook stack bottom-up (the stacks touch
disjoint files, so the order between stacks is free; WITHIN each stack
the order is fixed). The single unblocker for all of it is the CI
workflow (§2 of the spec pack) — Glenn's browser step; this VM's token
cannot place workflow files. Until CI exists, zero PRs are green and
zero merges are legal.

## Work Orders (build instructions, not authorization)

- **WO-002 remainder** — SAF subfolder navigation, SAF rename/delete,
  conflict dialog UI per the FMP four-outcome spec
  (`rea-pass-2-work/specs/wo-002-conflict-policy-spec.md`, workspace).
  PR #3 (grant rehydration) is the built part.
- **WO-003** — FTS4 search index per the Files-by-Google spec
  (`rea-pass-2-work/specs/wo-003-fts4-index-spec.md`, workspace).
  PR #12 (recents, 45-day cutoff) is the built part.
- **WO-004** — archive-as-folder navigation (LRU cache, in-archive
  ids, lazy open). PR #4 (ZIP browse + guarded extract) is the built
  part.
- **WO-005 sharing** — share intents, SAF share-out. Not started.
- **WO-006** — duplicates finder from scratch (MD5 grouping per the
  FMP pattern) + storage analysis UI. PR #11 (opt-in per-row folder
  sizes) is the built part.
- **WO-007 bookmarks** — Room/DataStore store, drawer roots,
  move-on-rename. The GGUF shortcut is a hardcoded bookmark-root
  today. Not started.
- **WO-008 a11y/hardening** — TalkBack labels, large-text, hardening
  passes. Not started.
- **Splash Layer 3** — logo design + launch composable
  (`splash/logo-and-launch-composable-spec.md`, workspace). Lottie
  preferred; the Android Graphics book (PR #25) is the reference.
- **Reconciliation spec pack** —
  `reconciliation-spec-2026-12-08.md` (workspace only, do NOT open a
  PR for it). §2 CI workflow, §3 laptop/device gates, §4 merge
  sequence, §5 decisions owed, §6 laptop-only items.

## Explicit non-goals

- No root mode until D2 is decided. No trash until the trash call.
  No Shizuku until the Shizuku call.
- No Play Billing (later WO). No model management — GGUF is
  browse-only.
- No cloud sync. Offline-first, always.
- No search index until WO-003 is built; recursive walk stands until
  then.
- No iOS, no desktop. Android only, Moto G (2025) first.
- No Room media index until WO-003; no new dependencies for Layer 3
  until the logo exists.
