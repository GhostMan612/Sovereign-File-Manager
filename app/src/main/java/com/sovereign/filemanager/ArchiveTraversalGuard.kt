package com.sovereign.filemanager

import java.io.File

/**
 * Zip-slip traversal guard (WO-004) — the anti-pattern we did NOT copy.
 *
 * Upstream `misc/FileUtils.java#uncompress` (AnExplorer `1hakr/AnExplorer`,
 * `master` @ `e856926`, Apache-2.0) extracts with
 * `new File(destFolder, entry.getName())` and no containment check, so a
 * crafted entry named `../evil.txt` (or an absolute path) escapes the
 * destination. Pass 2 §3.4 records that as a hazard; this file is our own
 * guard design, written from scratch, with unit tests as a first-class
 * item ([ArchiveTraversalGuardTest]).
 *
 * The rule is canonical-path containment: resolve the destination and the
 * candidate target to canonical paths (resolving `.`, `..`, and symlinks),
 * then require the target to be the destination itself or live under it.
 * Canonical resolution matters twice: `..` segments are folded by
 * [File.getCanonicalFile], and a symlink planted inside the destination
 * pointing outside is resolved through, so it cannot smuggle an escape
 * either. Absolute entry names are rejected by the same check — `new
 * File(parent, child)` with an absolute child ignores the parent, and
 * the canonical target then falls outside the destination.
 *
 * Two deliberate choices, recorded:
 * - Backslashes are NOT treated as separators. On Android/Linux `\` is a
 *   legal filename character, so `..\evil` cannot escape here; treating
 *   it as a separator would wrongly reject legitimate filenames. (If
 *   extracted trees are later synced to Windows, the consumer there must
 *   apply its own guard.)
 * - Absolute entry names are refused outright, even though on Unix
 *   `new File(parent, "/etc/passwd")` merely appends (yielding
 *   `parent/etc/passwd`) rather than escaping: the refusal is
 *   defense-in-depth and platform-independent — with a destination of
 *   `/` the append WOULD escape, and on Windows a drive-letter entry
 *   escapes outright. A well-formed zip never carries absolute names.
 * - A zip entry that is a symlink (Unix mode) is extracted as a regular
 *   file containing the link text — the extractor never creates symlinks,
 *   so a link entry cannot become an escape vector on disk.
 *
 * Pure JVM; no Android imports.
 */

/**
 * Resolves [entryName] inside [destDir] for extraction, or returns null
 * when the entry would escape [destDir]. Null also covers blank names,
 * names containing NUL, and absolute names (`/...` or a Windows
 * drive-letter prefix like `C:/...` / `C:\...`). Callers treat null as
 * "refuse this entry".
 */
fun resolveExtractionTarget(destDir: File, entryName: String): File? {
    if (entryName.isEmpty() || '\u0000' in entryName) return null
    if (entryName.startsWith("/")) return null
    if (entryName.length >= 2 && entryName[0].isLetter() && entryName[1] == ':' &&
        (entryName.length == 2 || entryName[2] == '/' || entryName[2] == '\\')
    ) return null
    val destCanonical = destDir.canonicalFile
    val target = File(destCanonical, entryName).canonicalFile
    return if (isPathWithin(target.path, destCanonical.path)) target else null
}

/** True when [entryName] is safe to extract into [destDir]. */
fun isSafeExtractionEntry(destDir: File, entryName: String): Boolean =
    resolveExtractionTarget(destDir, entryName) != null
