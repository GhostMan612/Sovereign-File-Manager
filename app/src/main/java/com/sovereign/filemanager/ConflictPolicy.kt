package com.sovereign.filemanager

import java.io.File

/**
 * WO-002 file-conflict policy: the four outcomes + apply-to-all (spec
 * `docs/blueprint/wo-002-conflict-policy.md`, REA pass 2 worker D).
 *
 * Pure JVM — no Android imports — so the policy logic is covered by the
 * JVM gate. The dialog lives in `ui/FileBrowserScreen.kt`; the
 * pending-operation state (which file is in conflict, the remembered
 * apply-to-all decision) lives in [FileBrowserViewModel] as dialog state,
 * not as a blocking call — the pass-1 Material Files pattern (suspend the
 * job on a dialog) is explicitly rejected in favour of a coroutine job +
 * `StateFlow` progress + dialog state (pass 2 §3.1).
 *
 * The four outcomes (File Manager + pattern, REA pass 2 §3.11):
 * - [ConflictOutcome.OVERWRITE] — replace the destination entry.
 * - [ConflictOutcome.OVERWRITE_IF_NEWER] — replace only when the source is
 *   newer (by last-modified time); otherwise the file is skipped.
 * - [ConflictOutcome.RENAME] — keep both: copy/move under a free name
 *   derived from the source name (`buildUniqueFile` counter-suffix shape,
 *   e.g. `name (n).ext`). The generated name is shown to the user before
 *   the operation runs, not discovered afterwards.
 * - [ConflictOutcome.SKIP] — leave the destination untouched and continue.
 *
 * Plus the "Apply to all files" memory ([ConflictSession]): a decision
 * remembered for the duration of ONE operation only — it never persists
 * across operations or becomes a silent default.
 *
 * Fail-closed guards stay: never move a directory into itself or a
 * descendant; never accept a name with a separator; a refused overwrite
 * (no decision) still fails the single-file case with "Already exists"
 * rather than guessing. Unattended operations (background jobs, anything
 * without a user present to answer) stay fail-closed: they call
 * [copyEntry]/[moveEntry], not the `*WithConflict` engine below.
 *
 * Separator-rejection policy (ours, not upstream's): our blueprint rejects
 * separators (`isValidEntryName`); [buildUniqueFile] is only ever used for
 * the explicit user-chosen [ConflictOutcome.RENAME] outcome, never as a
 * silent default. AnExplorer's silent auto-rename on collision (REA pass 2
 * §3.4) is explicitly NOT adopted.
 *
 * OPEN DECISIONS (Glenn's call — not settled here, see spec §6):
 * 1. Directory conflicts: merge or replace? NOT decided — an
 *    Overwrite / Overwrite-if-newer decision on a *directory* conflict
 *    is refused ([ConflictApplyResult.Failed]) instead of guessing.
 *    Rename and Skip work for directories today.
 * 2. "Newer" by what clock? Last-modified time; a tie (same millisecond)
 *    counts as NOT newer, so the file is skipped. Clock skew across SAF
 *    providers and size tie-breaks are unspecified.
 * 3. Apply-to-all scope: per operation only (recommended). A remembered
 *    "overwrite all" never leaks into the next copy.
 * 4. Rename free-name scheme: counter suffix `name (n).ext`
 *    ([buildUniqueFile]) — shown in the dialog before execution.
 * 5. Trash interaction: no recycle bin exists today, so Overwrite
 *    destroys the replaced file — the dialog says so until a bin exists.
 * 6. Single-file operations: the dialog still offers all four outcomes;
 *    apply-to-all is hidden (nothing else to apply to).
 */

/** The four conflict outcomes (spec §2). */
enum class ConflictOutcome {
    OVERWRITE,
    OVERWRITE_IF_NEWER,
    RENAME,
    SKIP,
}

/**
 * One user decision: an outcome, whether it applies to every remaining
 * conflict in the same operation, and — for [ConflictOutcome.RENAME] —
 * the free name that was shown in the dialog before execution.
 */
data class ConflictDecision(
    val outcome: ConflictOutcome,
    /** Applies to every remaining conflict in this operation (spec §2). */
    val applyToAll: Boolean = false,
    /** Shown free name for RENAME; null means "compute one now". */
    val freeName: String? = null,
)

/**
 * The two sides of a conflict, for the New-vs-Existing comparison dialog
 * (FX pattern, spec §3): name, size, and last-modified time for each.
 * [proposedFreeName] is the Rename free name ([proposeFreeName]), computed
 * when the conflict is found so the dialog shows it before execution.
 */
data class ConflictInfo(
    val sourceName: String,
    val sourceSizeBytes: Long,
    val sourceLastModifiedEpochMs: Long,
    val destName: String,
    val destSizeBytes: Long,
    val destLastModifiedEpochMs: Long,
    /** True when the conflicting entry is a directory (see open decision 1). */
    val isDirectory: Boolean,
    /** True for a move conflict (a move destroys the source on success). */
    val isMove: Boolean,
    /** Absolute path of the existing destination entry. */
    val destPath: String,
    /** Free name the Rename outcome would use; null when not computed. */
    val proposedFreeName: String? = null,
)

/** Result of executing one decided outcome. */
sealed interface ConflictApplyResult {
    /** The entry was copied/moved (or overwritten) as decided. */
    data object Applied : ConflictApplyResult

    /** The entry was skipped: destination untouched, operation continues. */
    data object Skipped : ConflictApplyResult

    /** The decision could not be executed (reason is user-facing). */
    data class Failed(val reason: String) : ConflictApplyResult
}

/**
 * Apply-to-all memory for ONE operation (spec §2). A remembered outcome
 * applies to every remaining conflict in the same operation; the memory
 * is created per operation and discarded at its end — it never persists
 * across operations. A decision with `applyToAll = false` is never
 * remembered. Single-file operations never consult this (nothing else to
 * apply to); the multi-file paste engine will.
 */
class ConflictSession {
    private var remembered: ConflictOutcome? = null

    /** Records [decision] when it carries apply-to-all; otherwise a no-op. */
    fun remember(decision: ConflictDecision) {
        if (decision.applyToAll) remembered = decision.outcome
    }

    /** The remembered outcome for this operation, or null when none. */
    fun rememberedOutcome(): ConflictOutcome? = remembered

    /**
     * The outcome for [info]: the remembered one when this operation has
     * one, else null (the caller must ask the user).
     */
    fun decisionFor(@Suppress("UNUSED_PARAMETER") info: ConflictInfo): ConflictOutcome? =
        remembered

    /** Discards the memory (end of operation). */
    fun clear() {
        remembered = null
    }
}

/**
 * The conflict for copying/moving [source] into [destDir], or null when
 * the destination entry does not exist (no conflict). The Rename free
 * name is computed here so the dialog can show it before execution.
 * Returns null for a missing source / non-directory destination (those
 * fail in the copy/move guards, not here).
 */
fun conflictInfoFor(source: File, destDir: File, isMove: Boolean): ConflictInfo? {
    if (!source.exists() || !destDir.isDirectory) return null
    val target = File(destDir, source.name)
    if (!target.exists()) return null
    return ConflictInfo(
        sourceName = source.name,
        sourceSizeBytes = if (source.isDirectory) 0L else source.length(),
        sourceLastModifiedEpochMs = source.lastModified(),
        destName = target.name,
        destSizeBytes = if (target.isDirectory) 0L else target.length(),
        destLastModifiedEpochMs = target.lastModified(),
        isDirectory = source.isDirectory,
        isMove = isMove,
        destPath = target.absolutePath,
        proposedFreeName = proposeFreeName(destDir, source.name),
    )
}

/**
 * The free name a Rename outcome would use for [sourceName] under
 * [destDir] ([buildUniqueFile] counter-suffix shape). The name itself when
 * free, otherwise `name (n).ext` with `n` from 1.
 */
fun proposeFreeName(destDir: File, sourceName: String): String =
    buildUniqueFile(destDir, sourceName).name

/**
 * Copies [source] to a free name in its own parent directory (the
 * same-destination Duplicate path, FX pattern, spec §3): copying files
 * when source and destination are the same folder is not a conflict at
 * all — it is just the Rename outcome with the source folder as its own
 * destination, and it is NOT routed through the conflict dialog.
 */
fun duplicateEntry(source: File): FileOpResult {
    if (!source.exists()) return FileOpResult.Failure("Not found: ${source.path}")
    val parent = source.parentFile
        ?: return FileOpResult.Failure("No parent directory: ${source.path}")
    if (source.isDirectory && isPathWithin(parent.path, source.path)) {
        return FileOpResult.Failure("Cannot duplicate a directory into itself: ${source.path}")
    }
    val target = try {
        buildUniqueFile(parent, source.name)
    } catch (e: java.io.FileNotFoundException) {
        return FileOpResult.Failure("No free name for duplicate: ${source.path}")
    }
    // buildUniqueFile returns the source name itself when free — but this
    // path only runs when the name is taken, so the target always differs.
    if (target.absolutePath == source.absolutePath) {
        return FileOpResult.Failure("Already exists: ${target.path}")
    }
    return try {
        source.copyRecursively(target, overwrite = false)
        FileOpResult.Success
    } catch (e: Exception) {
        FileOpResult.Failure("Duplicate failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

private fun moveTo(source: File, target: File): FileOpResult {
    if (source.renameTo(target)) return FileOpResult.Success
    // Cross-volume fallback: copy, then delete only if the copy succeeded.
    return try {
        source.copyRecursively(target, overwrite = false)
        deleteEntry(source)
    } catch (e: Exception) {
        FileOpResult.Failure("Move failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

/**
 * Executes one decided outcome for [source] into [destDir]. The caller has
 * already established that the destination entry exists (see
 * [conflictInfoFor]) and that the user chose [decision].
 *
 * - OVERWRITE: deletes the destination entry, then copies/moves the source
 *   in. Destroys the replaced file — no recycle bin exists yet (spec §6.5).
 *   Refused for directory conflicts (open decision 1).
 * - OVERWRITE_IF_NEWER: as OVERWRITE when the source is newer by
 *   last-modified time (a tie counts as NOT newer); otherwise [Skipped].
 *   Refused for directory conflicts (open decision 1).
 * - RENAME: copies/moves under [ConflictDecision.freeName] (the name shown
 *   in the dialog), or a freshly computed free name when none was supplied.
 *   The name is validated (separator rejection) and must be free.
 * - SKIP: [Skipped]; the destination is untouched.
 */
fun executeConflictDecision(
    source: File,
    destDir: File,
    decision: ConflictDecision,
    isMove: Boolean,
): ConflictApplyResult {
    if (!source.exists()) return ConflictApplyResult.Failed("Not found: ${source.path}")
    if (!destDir.isDirectory) {
        return ConflictApplyResult.Failed("Destination is not a directory: ${destDir.path}")
    }
    val target = File(destDir, source.name)
    if (!target.exists()) {
        // No conflict any more (destination changed under us): plain copy/move.
        val done = if (isMove) moveEntry(source, destDir) else copyEntry(source, destDir)
        return when (done) {
            FileOpResult.Success -> ConflictApplyResult.Applied
            is FileOpResult.Failure -> ConflictApplyResult.Failed(done.reason)
        }
    }
    return when (decision.outcome) {
        ConflictOutcome.SKIP -> ConflictApplyResult.Skipped
        ConflictOutcome.OVERWRITE, ConflictOutcome.OVERWRITE_IF_NEWER -> {
            if (source.isDirectory) {
                // Open decision 1 (Glenn's call): directory merge-or-replace
                // is undecided — refuse instead of guessing.
                return ConflictApplyResult.Failed(
                    "Directory conflict: merge or replace is undecided " +
                        "(WO-002 open decision 1) — Rename or Skip for now.",
                )
            }
            if (decision.outcome == ConflictOutcome.OVERWRITE_IF_NEWER &&
                source.lastModified() <= target.lastModified()
            ) {
                return ConflictApplyResult.Skipped
            }
            when (val deleted = deleteEntry(target)) {
                is FileOpResult.Failure ->
                    ConflictApplyResult.Failed("Could not remove existing entry: ${deleted.reason}")
                FileOpResult.Success -> when (
                    val done = if (isMove) moveEntry(source, destDir) else copyEntry(source, destDir)
                ) {
                    FileOpResult.Success -> ConflictApplyResult.Applied
                    is FileOpResult.Failure -> ConflictApplyResult.Failed(done.reason)
                }
            }
        }
        ConflictOutcome.RENAME -> {
            val freeName = decision.freeName ?: proposeFreeName(destDir, source.name)
            if (!isValidEntryName(freeName)) {
                return ConflictApplyResult.Failed("Invalid name: \"$freeName\"")
            }
            val freeTarget = File(destDir, freeName)
            if (freeTarget.exists()) {
                return ConflictApplyResult.Failed("Already exists: ${freeTarget.path}")
            }
            if (source.isDirectory && isPathWithin(freeTarget.path, source.path)) {
                return ConflictApplyResult.Failed(
                    "Cannot copy a directory into itself: ${source.path}",
                )
            }
            when (val done = if (isMove) moveTo(source, freeTarget)
            else run {
                try {
                    source.copyRecursively(freeTarget, overwrite = false)
                    FileOpResult.Success
                } catch (e: Exception) {
                    FileOpResult.Failure(
                        "Copy failed: ${e.message ?: e.javaClass.simpleName}",
                    )
                }
            }) {
                FileOpResult.Success -> ConflictApplyResult.Applied
                is FileOpResult.Failure -> ConflictApplyResult.Failed(done.reason)
            }
        }
    }
}

/**
 * Copies [source] into [destDir], asking [resolve] when the destination
 * entry already exists. A null decision from [resolve] fails closed with
 * "Already exists" rather than guessing. Same-destination copies take the
 * Duplicate path ([duplicateEntry]) without consulting [resolve].
 * All [copyEntry] guards still apply (missing source, non-directory
 * destination, directory into itself).
 */
fun copyEntryWithConflict(
    source: File,
    destDir: File,
    resolve: (ConflictInfo) -> ConflictDecision?,
): FileOpResult {
    if (!source.exists()) return FileOpResult.Failure("Not found: ${source.path}")
    if (!destDir.isDirectory) {
        return FileOpResult.Failure("Destination is not a directory: ${destDir.path}")
    }
    if (source.isDirectory && isPathWithin(File(destDir, source.name).path, source.path)) {
        return FileOpResult.Failure("Cannot copy a directory into itself: ${source.path}")
    }
    // Same-destination Duplicate path (spec §3): not a conflict, no dialog.
    if (source.parentFile?.absolutePath == destDir.absolutePath) {
        return duplicateEntry(source)
    }
    val info = conflictInfoFor(source, destDir, isMove = false)
        ?: return copyEntry(source, destDir)
    val decision = resolve(info)
        ?: return FileOpResult.Failure("Already exists: ${info.destPath}")
    return when (val applied = executeConflictDecision(source, destDir, decision, isMove = false)) {
        ConflictApplyResult.Applied, ConflictApplyResult.Skipped -> FileOpResult.Success
        is ConflictApplyResult.Failed -> FileOpResult.Failure(applied.reason)
    }
}

/**
 * Moves [source] into [destDir], asking [resolve] on conflict — the move
 * half of [copyEntryWithConflict]. A null decision fails closed. Moving an
 * entry into the directory it already lives in is a no-op success.
 * All [moveEntry] guards still apply.
 */
fun moveEntryWithConflict(
    source: File,
    destDir: File,
    resolve: (ConflictInfo) -> ConflictDecision?,
): FileOpResult {
    if (!source.exists()) return FileOpResult.Failure("Not found: ${source.path}")
    if (!destDir.isDirectory) {
        return FileOpResult.Failure("Destination is not a directory: ${destDir.path}")
    }
    if (source.isDirectory && isPathWithin(File(destDir, source.name).path, source.path)) {
        return FileOpResult.Failure("Cannot move a directory into itself: ${source.path}")
    }
    if (source.parentFile?.absolutePath == destDir.absolutePath) {
        return FileOpResult.Success // already there: nothing to move
    }
    val info = conflictInfoFor(source, destDir, isMove = true)
        ?: return moveEntry(source, destDir)
    val decision = resolve(info)
        ?: return FileOpResult.Failure("Already exists: ${info.destPath}")
    return when (val applied = executeConflictDecision(source, destDir, decision, isMove = true)) {
        ConflictApplyResult.Applied, ConflictApplyResult.Skipped -> FileOpResult.Success
        is ConflictApplyResult.Failed -> FileOpResult.Failure(applied.reason)
    }
}
