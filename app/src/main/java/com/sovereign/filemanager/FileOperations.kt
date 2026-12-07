package com.sovereign.filemanager

import java.io.File

/**
 * Pure-JVM file operations over `java.io.File`. No Android imports, so these
 * run in the WO-001 JVM gate. Every operation is guarded: it never overwrites
 * an existing entry, never moves a directory into itself or a descendant, and
 * never accepts a name containing a path separator.
 *
 * SAF (Storage Access Framework) copies/moves live in [SafOperations] instead:
 * a SAF tree has no `java.io.File`, so it goes through `ContentResolver`
 * streams and cannot share this code path.
 */
sealed interface FileOpResult {
    data object Success : FileOpResult
    data class Failure(val reason: String) : FileOpResult
}

/** A new name must be non-blank and contain no `/`, `\` or NUL. */
fun isValidEntryName(name: String): Boolean =
    name.isNotBlank() && name.none { it == '/' || it == '\\' || it == '\u0000' }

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
