package com.sovereign.filemanager

/**
 * Pending copy/move operation + paste-bar state (REA pass 2, AnExplorer
 * `1hakr/AnExplorer` @ `e856926`, Apache-2.0).
 *
 * Upstream shape, ported from `fragment/MoveFragment.java` (Apache-2.0,
 * AOSP 2013 / Hari Krishna Dulipudi 2014) + `DocumentsActivity.MoveTask`:
 * - `MoveFragment` is a bar with a save button, a cancel button, an
 *   indeterminate progress bar, and a `deleteAfter` flag carried in its
 *   arguments: save executes the staged docs into the current directory
 *   (`onMoveRequested(docs, target, deleteAfter)`), cancel dismisses the
 *   bar, and `setPending(true)` swaps the save button for the progress
 *   bar while the task runs.
 * - `MoveTask` copies each doc, or moves it when `deleteAfter` is set
 *   (copy-then-delete via `DocumentsContract`).
 *
 * Ours is the same shape over a single staged entry: [PendingOp] holds
 * the entry + the move flag (`deleteAfter`) + whether the run is in
 * progress. The transitions are pure functions so they are covered by
 * the JVM gate; the ViewModel owns one instance and the UI renders the
 * paste bar from it.
 *
 * Upstream gap, NOT copied and NOT claimed: AnExplorer has no conflict
 * dialog, no per-file progress, and no cancellation of a running task —
 * this copy has the same limits on progress/cancellation (a running paste
 * cannot be cancelled). The conflict half is now OURS, not upstream's:
 * WO-002 wires the four-outcome policy ([ConflictPolicy]) into the paste
 * flow — a paste that hits an existing destination entry posts a
 * conflict dialog ([FileBrowserViewModel.pendingConflict]) instead of
 * failing with "Already exists", and a staged copy pasted into its own
 * folder duplicates under a free name ([duplicateEntry]).
 * The existing [copyEntry]/[moveEntry] guards still apply: no
 * overwrite, no moving a directory into itself.
 */
data class PendingOp(
    val entry: FileEntry,
    /** True = move (upstream `deleteAfter`); false = copy. */
    val move: Boolean,
    val inProgress: Boolean = false,
)

/** Stages [entry] for a paste into the directory the user navigates to. */
fun stagePendingOp(entry: FileEntry, move: Boolean): PendingOp =
    PendingOp(entry = entry, move = move)

/** Marks a staged op as running (paste bar shows progress, not Paste). */
fun PendingOp.markInProgress(): PendingOp = copy(inProgress = true)

/** Marks a running op as finished-but-failed: kept, so the user can retry or cancel. */
fun PendingOp.markFailed(): PendingOp = copy(inProgress = false)
