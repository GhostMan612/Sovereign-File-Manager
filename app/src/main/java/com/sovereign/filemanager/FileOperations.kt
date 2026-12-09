package com.sovereign.filemanager

import java.io.File
import java.io.FileNotFoundException
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure-JVM file operations over `java.io.File`. No Android imports, so these
 * run in the WO-001 JVM gate. Every operation is guarded: it never overwrites
 * an existing entry, never moves a directory into itself or a descendant, and
 * never accepts a name containing a path separator.
 *
 * SAF (Storage Access Framework) copies/moves live in [SafOperations] instead:
 * a SAF tree has no `java.io.File`, so it goes through `ContentResolver`
 * streams and cannot share this code path.
 *
 * REA pass 2 (AnExplorer) attribution
 * -----------------------------------
 * The filename helpers below (`isValidFatFilename` / `buildValidFatFilename` /
 * `isValidExtFilename` / `buildValidExtFilename` / `trimFilename` /
 * `buildUniqueFile`) are a Kotlin port of
 * `dev.dworks.apps.anexplorer.misc.FileUtils` from AnExplorer
 * (https://github.com/1hakr/AnExplorer, master commit `e856926`),
 * Apache License 2.0. Upstream is AOSP-derived; the port drops the Android
 * dependencies (`android.text.TextUtils`, `android.webkit.MimeTypeMap`,
 * `android.util.Log`) — `buildUniqueFile` keeps the caller's extension
 * instead of re-deriving one from a MIME type, since there is no MIME table
 * on this path yet.
 *
 * POLICY NOTE (ours, not upstream's): upstream *sanitizes* names; our
 * blueprint *rejects* separators (`isValidEntryName`). These helpers are
 * the lift, not the policy — they exist so a future rename dialog can offer
 * a sanitized suggestion, and so `buildUniqueFile` can serve the explicit
 * "Rename" conflict outcome (WO-002, [ConflictPolicy]) — which it now
 * does. Nothing here silently renames: the copy/move guards above still
 * refuse an existing destination, and the conflict engine only renames
 * on an explicit user-chosen Rename decision.
 */
sealed interface FileOpResult {
    data object Success : FileOpResult
    data class Failure(val reason: String) : FileOpResult
}

/** A new name must be non-blank and contain no `/`, `\` or NUL. */
fun isValidEntryName(name: String): Boolean =
    name.isNotBlank() && name.none { it == '/' || it == '\\' || it == '\u0000' }

/**
 * Extension-preserving rename (REA pass 2, AnExplorer `1hakr/AnExplorer`
 * @ `e856926`, Apache-2.0 — repo-level license; note the fetched copy of
 * upstream `misc/FileUtils.java` carries no per-file header, and upstream
 * `fragment/RenameFragment.java` is Apache-2.0, AOSP 2013 / Hari Krishna
 * Dulipudi 2014).
 *
 * Upstream's rename dialog edits the name *without* its extension and
 * re-applies the extension on save — but only when the extension maps to
 * the file's MIME type exactly (`FileUtils.removeExtension(mimeType,
 * name)` / `addExtension(mimeType, name)`, via `MimeTypeMap`). The MIME
 * lookups are injected as functions so this stays pure JVM and unit
 * testable; Android callers pass `MimeTypeMap` lookups (see
 * [mimeTypeForExtension] / [extensionForMimeType]).
 *
 * Faithful-to-upstream quirks, kept deliberately: the extension
 * comparison lowercases the name's extension, and the re-applied
 * extension comes from the MIME table, so `photo.JPG` round-trips as
 * `photo.jpg`; a name the user types with its own dot is not detected,
 * so typing `photo.png` into the stripped field saves `photo.png.png`.
 */
fun stripExtensionForEdit(
    name: String,
    mimeType: String,
    mimeTypeForExtension: (String) -> String?,
): String {
    val lastDot = name.lastIndexOf('.')
    if (lastDot >= 0) {
        val extension = name.substring(lastDot + 1).lowercase(Locale.US)
        val nameMime = mimeTypeForExtension(extension)
        if (mimeType == nameMime) {
            return name.substring(0, lastDot)
        }
    }
    return name
}

/** Re-applies the extension for [mimeType] to an edited base name. */
fun reapplyExtension(
    name: String,
    mimeType: String,
    extensionForMimeType: (String) -> String?,
): String {
    val extension = extensionForMimeType(mimeType) ?: return name
    return "$name.$extension"
}

/**
 * Renames [file] to [newName] inside its own directory.
 * No-op success when the name is unchanged.
 */
fun renameEntry(file: File, newName: String): FileOpResult {
    if (!file.exists()) return FileOpResult.Failure("Not found: ${file.path}")
    if (!isValidEntryName(newName)) {
        return FileOpResult.Failure("Invalid name: \"$newName\"")
    }
    if (newName == file.name) return FileOpResult.Success
    val target = File(file.parentFile, newName)
    if (target.exists()) {
        return FileOpResult.Failure("Already exists: ${target.path}")
    }
    return if (file.renameTo(target)) FileOpResult.Success
    else FileOpResult.Failure("Rename failed: ${file.path}")
}

/** Deletes a file or a directory tree. Missing target is a no-op success. */
fun deleteEntry(file: File): FileOpResult {
    if (!file.exists()) return FileOpResult.Success
    return if (file.deleteRecursively()) FileOpResult.Success
    else FileOpResult.Failure("Delete failed: ${file.path}")
}

/**
 * Copies [source] into [destDir] under its own name. Refuses when the
 * destination entry already exists, when [destDir] is not a directory, and
 * when copying a directory into itself or one of its descendants.
 */
fun copyEntry(source: File, destDir: File): FileOpResult {
    if (!source.exists()) return FileOpResult.Failure("Not found: ${source.path}")
    if (!destDir.isDirectory) {
        return FileOpResult.Failure("Destination is not a directory: ${destDir.path}")
    }
    val target = File(destDir, source.name)
    if (target.exists()) {
        return FileOpResult.Failure("Already exists: ${target.path}")
    }
    if (source.isDirectory && isPathWithin(target.path, source.path)) {
        return FileOpResult.Failure("Cannot copy a directory into itself: ${source.path}")
    }
    return try {
        source.copyRecursively(target, overwrite = false)
        FileOpResult.Success
    } catch (e: Exception) {
        FileOpResult.Failure("Copy failed: ${e.message ?: e.javaClass.simpleName}")
    }
}

/**
 * Moves [source] into [destDir] under its own name. Tries a filesystem
 * rename first (same volume: instant); falls back to copy-then-delete.
 * Same guards as [copyEntry].
 */
fun moveEntry(source: File, destDir: File): FileOpResult {
    if (!source.exists()) return FileOpResult.Failure("Not found: ${source.path}")
    if (!destDir.isDirectory) {
        return FileOpResult.Failure("Destination is not a directory: ${destDir.path}")
    }
    val target = File(destDir, source.name)
    if (target.exists()) {
        return FileOpResult.Failure("Already exists: ${target.path}")
    }
    if (source.isDirectory && isPathWithin(target.path, source.path)) {
        return FileOpResult.Failure("Cannot move a directory into itself: ${source.path}")
    }
    if (source.renameTo(target)) return FileOpResult.Success
    // Cross-volume fallback: copy, then delete only if the copy succeeded.
    return when (val copied = copyEntry(source, destDir)) {
        is FileOpResult.Failure -> copied
        FileOpResult.Success -> deleteEntry(source)
    }
}

// ---------------------------------------------------------------------------
// Filename sanitizers + unique-name builder (REA pass 2, AnExplorer port).
// See the attribution block at the top of this file.
// ---------------------------------------------------------------------------

private fun isValidExtFilenameChar(c: Char): Boolean =
    c != '\u0000' && c != '/'

/** True when [name] needs no change to be valid on an ext4 filesystem. */
fun isValidExtFilename(name: String): Boolean =
    name == buildValidExtFilename(name)

/**
 * Replaces every character invalid on ext4 (NUL, `/`) with `_`. Empty,
 * `"."` and `".."` become `"(invalid)"`; the result is trimmed to 255 bytes.
 */
fun buildValidExtFilename(name: String): String {
    if (name.isEmpty() || name == "." || name == "..") return "(invalid)"
    val res = StringBuilder(name.length)
    for (c in name) {
        res.append(if (isValidExtFilenameChar(c)) c else '_')
    }
    trimFilename(res, 255)
    return res.toString()
}

private fun isValidFatFilenameChar(c: Char): Boolean {
    if (c in '\u0000'..'\u001f') return false
    return when (c) {
        '"', '*', '/', ':', '<', '>', '?', '\\', '|', '\u007f' -> false
        else -> true
    }
}

/** True when [name] needs no change to be valid on a FAT filesystem. */
fun isValidFatFilename(name: String): Boolean =
    name == buildValidFatFilename(name)

/**
 * Replaces every character invalid on FAT (control chars, `" * / : < > ? \ |`,
 * DEL) with `_`. Empty, `"."` and `".."` become `"(invalid)"`; the result is
 * trimmed to 255 bytes (vfat allows 255 UCS-2 chars, but the file may later
 * be written to ext4 through a FUSE layer, so upstream uses the ext4 limit).
 */
fun buildValidFatFilename(name: String): String {
    if (name.isEmpty() || name == "." || name == "..") return "(invalid)"
    val res = StringBuilder(name.length)
    for (c in name) {
        res.append(if (isValidFatFilenameChar(c)) c else '_')
    }
    trimFilename(res, 255)
    return res.toString()
}

/**
 * Trims [str] to at most [maxBytes] UTF-8 bytes, deleting characters from
 * the middle and inserting `"..."` there, so the start (base name) and the
 * end (usually the extension) survive.
 */
fun trimFilename(str: String, maxBytes: Int): String {
    val res = StringBuilder(str)
    trimFilename(res, maxBytes)
    return res.toString()
}

private fun trimFilename(res: StringBuilder, maxBytes: Int) {
    var raw = res.toString().toByteArray(StandardCharsets.UTF_8)
    if (raw.size > maxBytes) {
        val limit = maxBytes - 3
        while (raw.size > limit) {
            res.deleteCharAt(res.length / 2)
            raw = res.toString().toByteArray(StandardCharsets.UTF_8)
        }
        res.insert(res.length / 2, "...")
    }
}

private fun buildFile(parent: File, name: String, ext: String?): File =
    if (ext.isNullOrEmpty()) File(parent, name) else File(parent, "$name.$ext")

/**
 * Returns a free [File] under [parent] for [displayName]: the name itself
 * when it does not exist, otherwise `"name (n).ext"` with `n` from 1, up to
 * 32 tries, then throws [FileNotFoundException] (upstream behaviour).
 *
 * The extension is kept exactly as given (split at the last `.`); unlike
 * upstream, no MIME-type lookup re-derives it — there is no Android
 * `MimeTypeMap` on this path. A name with no `.` (or a directory-style
 * name) gets the bare `"name (n)"` suffix.
 *
 * This is a *helper only*: callers must still offer the rename as an
 * explicit user-chosen conflict outcome, never as a silent default.
 */
@Throws(FileNotFoundException::class)
fun buildUniqueFile(parent: File, displayName: String): File {
    val lastDot = displayName.lastIndexOf('.')
    val name: String
    val ext: String?
    if (lastDot >= 0) {
        name = displayName.substring(0, lastDot)
        ext = displayName.substring(lastDot + 1)
    } else {
        name = displayName
        ext = null
    }
    var file = buildFile(parent, name, ext)
    var n = 0
    while (file.exists()) {
        if (n++ >= 32) throw FileNotFoundException("Failed to create unique file")
        file = buildFile(parent, "$name ($n)", ext)
    }
    return file
}
