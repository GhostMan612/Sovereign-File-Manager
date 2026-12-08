# WO-002 spec: file-conflict policy (four outcomes + apply-to-all)

- **Status:** spec-only design document. No code, no PR. Written 7 Dec 2026
  as part of REA pass 2, worker D.
- **Sources (behavioral only — no upstream source is reproduced here):**
  REA pass 2 §3.11 (File Manager +, proprietary — IDEAS-ONLY),
  §3.10 (FX File Explorer, proprietary — IDEAS-ONLY), §3.7 (Total
  Commander, proprietary — IDEAS-ONLY), §3.4 (AnExplorer, Apache-2.0).
  All patterns below are described in words from observed behavior;
  nothing is copied from any implementation.
- **Target files when built:** `FileOperations.kt`, `SafOperations.kt`
  (conflict outcome type + per-outcome execution),
  `ui/FileBrowserScreen.kt` (dialog), `FileBrowserViewModel.kt`
  (pending-operation state + apply-to-all memory).

## 1. Current state (the outlier)

Our copy/move today is fail-closed: any existing destination entry makes
the whole operation fail with "Already exists" (`FileOperations.kt`,
`SafOperations.kt`). That is the honest, safe default — but it is the
outlier in this REA batch. Every surveyed manager offers the user a
choice at conflict time instead of failing:

- File Manager + (§3.11): the most complete policy in the batch.
- FX (§3.10): a New-vs-Existing comparison dialog, plus a separate
  Duplicate path for same-destination copies.
- Total Commander (§3.7): overwrite-all and overwrite-all-older.
- Solid Explorer (§3.5), MiXplorer (§3.6): keep-both / overwrite /
  auto-rename variants.
- AnExplorer (§3.4): silent auto-rename — explicitly NOT adopted
  (silence is the wrong default; auto-rename is fine only as an
  explicit user-chosen outcome, "Rename").

Fail-closed stays the correct behavior for *unattended* operations
(background jobs, anything without a user present to answer). The
change is: when a user is present and a copy/move hits an existing
entry, ask instead of failing.

## 2. The four outcomes (File Manager + pattern, §3.11)

On a per-file conflict the dialog offers exactly four outcomes:

1. **Overwrite** — replace the destination entry with the source entry.
2. **Overwrite only if newer** — replace the destination only when the
   source is newer (by last-modified time); otherwise treat the file
   as skipped. This is the "merge a newer tree over an older tree"
   outcome, and the one our current fail-closed behavior cannot express
   at all.
3. **Rename** — keep both: copy/move under a free name derived from the
   source name (the `buildUniqueFile` counter-suffix shape, e.g.
   `name (n).ext`, already identified as liftable in §3.4 — the helper
   is the liftable piece, the silent default is not). The generated
   name must be shown to the user before the operation runs, not
   discovered afterwards.
4. **Skip** — leave the destination untouched and continue with the
   remaining files.

Plus the **"Apply to all files"** memory: a checkbox (or equivalent)
on the dialog that applies the chosen outcome to every remaining
conflict in the same operation, so a 50-file copy does not ask 50
times. The memory lives only for the duration of one operation —
it must never persist across operations or become a silent default.

## 3. Dialog detail to carry over (FX pattern, §3.10)

- **New vs Existing comparison.** The dialog shows the two sides side
  by side — the incoming file and the existing file — with the facts
  that let a user decide: name, size, and last-modified time for each.
  A bare "an item already exists" error (which FX also has, on its
  rename-class paths) is not a substitute for the comparison.
- **Separate copy vs move wording.** The dialog's description differs
  for copy and for move: a move conflict destroys the source on
  success, a copy does not, and the user must be able to tell which
  one they are confirming.
- **"Overwrite / Merge" for directories.** When the conflict is a
  directory, the action is a merge (contents combined, per-file
  conflicts inside handled by the same four outcomes), not a wholesale
  replace of the directory. Whether FMP merges or replaces directories
  was NOT verified — see open decisions (§6).
- **Same-destination Duplicate path (FX).** Copying files when source
  and destination are the same folder is not a conflict at all: it
  opens a dedicated "Duplicate" flow ("the source and destination are
  the same — select OK to duplicate the files"), which is just the
  Rename outcome with the source folder as its own destination. Do not
  route this through the conflict dialog; it has no "existing" side to
  compare against.

## 4. Total Commander detail to carry over (§3.7)

- **Overwrite all older.** TC's per-file dialog offers "Overwrite all"
  and "Overwrite all older" alongside plain "Overwrite". "Overwrite
  all older" is the apply-to-all form of outcome 2: every remaining
  conflict in this operation is resolved as overwrite-only-if-newer.
  This is the natural fifth button once outcomes 1–4 + apply-to-all
  exist: apply-to-all is a modifier, and "older" is one of the values
  it can carry. Spec the dialog as: four outcome buttons × an
  apply-to-all toggle, with "overwrite older" expressible as
  (Overwrite-only-if-newer + apply-to-all).

## 5. Proposed shape (for the WO-002 build)

```text
ConflictOutcome = Overwrite | OverwriteIfNewer | Rename(freeName) | Skip
ConflictDecision = outcome + applyToAll: Boolean

copy/move engine:
  for each entry:
    if destination entry exists:
      decision = applyToAll memory, else ask user (dialog)
      execute decision; on Skip, continue; on Rename, use the shown free name
    else:
      copy/move normally
  fail-closed guards stay: never move a directory into itself or a
  descendant; never accept a name with a separator; a refused
  overwrite (no decision) still fails the single-file case with
  "Already exists" rather than guessing.
```

- The outcome type belongs in the pure-JVM layer (`FileOperations.kt`
  / `SafOperations.kt`) so it is unit-testable without Android.
- The dialog belongs in `FileBrowserScreen.kt`; the pending-operation
  state (which file is in conflict, the remembered apply-to-all
  decision) belongs in `FileBrowserViewModel.kt` as dialog state, not
  as a blocking call — the pass-1 Material Files pattern (suspend the
  job on a dialog) is explicitly rejected in favor of a coroutine job
  + `StateFlow` progress + dialog state (pass 2 §3.1).
- SAF and local go through the same outcome type: a SAF destination
  conflict is the same user decision, executed through
  `ContentResolver` streams instead of `java.io.File`.
- Progress + cancellation come from the pass-1 Amaze / Material Files
  designs (foreground op engine with speed + cancel), not from
  AnExplorer (which has no conflict dialog, no progress, no
  cancellation — §3.4).

## 6. Decisions left open (Glenn's call — do not guess)

1. **Directory conflicts: merge or replace?** FMP's behavior for a
   conflicting *directory* was not verified (decomp did not reach the
   code). FX says "Overwrite / Merge" for directories, which reads as
   merge. Recommendation: merge, with per-file outcomes inside — but
   this needs Glenn's explicit call before building.
2. **"Newer" by what clock?** Last-modified time is the observed
   basis for overwrite-if-newer. Same-second ties, clock skew across
   SAF providers, and whether size also breaks ties are unspecified.
3. **Apply-to-all scope:** per operation (recommended) vs per session.
   Per operation only, unless Glenn says otherwise — a remembered
   "overwrite all" must never leak into the next copy.
4. **Rename free-name scheme:** counter suffix `name (n).ext` (AnExplorer
   `buildUniqueFile`, liftable) vs `name - copy.ext` vs timestamp. The
   scheme must be shown in the dialog before execution, whichever is
   chosen.
5. **Trash interaction:** if a recycle bin ever lands (FMP §3.11 has a
   default-on size-capped bin; FX has none; TC explicitly has none),
   does Overwrite send the replaced file to the bin or destroy it?
   No bin exists today, so Overwrite destroys — say so in the dialog
   until a bin exists.
6. **Single-file operations:** with no other files to apply to, the
   dialog still offers all four outcomes (apply-to-all hidden or
   disabled, not silently assumed).

## 7. What NOT to adopt

- AnExplorer's **silent** auto-rename on collision (§3.4) — renaming
  without asking is the one behavior in this batch that contradicts
  our fail-closed posture.
- Any dialog that blocks a background job thread waiting for a user
  (Material Files' `runBlocking` dialog suspension, §3.1) — dialog
  state + coroutine job instead.
- FMP's exact strings or layout — behavior only; our strings and
  Material 3 dialog are our own.

## 8. Trial note (recorded, not implemented)

AnExplorer has **no time-limited trial** (verified by absence in REA
pass 2 §3.4) — our `TrialClock` (10-day Pro trial, D1) stays as-is.
FX's 7-day Plus trial (§3.10) and Solid Explorer's 14-day trial (§3.5)
are spec-only references for trial UX, not changes to this spec.
