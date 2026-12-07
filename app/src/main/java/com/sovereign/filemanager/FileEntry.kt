package com.sovereign.filemanager

import java.util.Locale

/**
 * Pure-JVM file model. No Android imports: this file (and its tests) run on a
 * plain JDK with no Android SDK, which is how the WO-001 JVM gate works.
 *
 * A [FileEntry] is a snapshot of one file or directory at listing time. It
 * deliberately carries no `java.io.File` / `DocumentFile` handle: the UI layer
 * resolves an entry back to a path through [FileRepository], so the same model
 * serves local (`java.io.File`) and SAF (`DocumentFile`) listings.
 */
data class FileEntry(
    val name: String,
    /** Absolute local path, or the SAF document display path (tree-relative). */
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedEpochMs: Long,
) {
    /** Dot-files / dot-dirs (`.Sovereign_GGUFs`, `.git`). */
    val isHidden: Boolean get() = name.startsWith(".")

    /** Lowercase extension without the dot; "" for directories and dot-files. */
    val extension: String get() {
        if (isDirectory) return ""
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return ""
        return name.substring(dot + 1).lowercase(Locale.US)
    }
}

/** Sort orders offered by the browser. Directories always sort first. */
enum class SortOrder {
    NAME_ASC,
    NAME_DESC,
    SIZE_ASC,
    SIZE_DESC,
    DATE_NEWEST,
    DATE_OLDEST,
}

/**
 * Sorts with directories first, then the requested order.
 * Name comparison is case-insensitive so `b.txt` and `B.txt` sit together.
 */
fun List<FileEntry>.sortedByOrder(order: SortOrder): List<FileEntry> {
    val valueComparator: Comparator<FileEntry> = when (order) {
        SortOrder.NAME_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        SortOrder.NAME_DESC -> compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.name }
        SortOrder.SIZE_ASC -> compareBy { it.sizeBytes }
        SortOrder.SIZE_DESC -> compareByDescending { it.sizeBytes }
        SortOrder.DATE_NEWEST -> compareByDescending { it.lastModifiedEpochMs }
        SortOrder.DATE_OLDEST -> compareBy { it.lastModifiedEpochMs }
    }
    return sortedWith(compareByDescending<FileEntry> { it.isDirectory }.then(valueComparator))
}

/** Case-insensitive substring match on name; a blank query matches all. */
fun List<FileEntry>.filterByQuery(query: String): List<FileEntry> {
    val q = query.trim()
    if (q.isEmpty()) return this
    return filter { it.name.contains(q, ignoreCase = true) }
}

/** Human size: `512 B`, `1.5 KB`, `1 MB`, `2.3 GB`. 1024-based, one decimal. */
fun formatFileSize(sizeBytes: Long): String {
    require(sizeBytes >= 0) { "sizeBytes must not be negative, was $sizeBytes" }
    if (sizeBytes < 1024) return "$sizeBytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = sizeBytes.toDouble()
    var unitIndex = -1
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    val text = if (value == kotlin.math.floor(value)) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return "$text ${units[unitIndex]}"
}

/** Parent of `/a/b` is `/a`; parent of `/a` is `/`; `/` has no parent (null). */
fun parentPathOf(path: String): String? {
    val clean = path.trimEnd('/')
    if (clean.isEmpty()) return null // root itself
    val slash = clean.lastIndexOf('/')
    if (slash < 0) return null
    if (slash == 0) return "/"
    return clean.substring(0, slash)
}

/** Joins a parent and a child name with exactly one `/`. */
fun childPathOf(parent: String, name: String): String =
    parent.trimEnd('/') + "/" + name

/**
 * True when [path] is [ancestor] itself or lives under it
 * (`/a/b` is within `/a`; `/ab` is not).
 */
fun isPathWithin(path: String, ancestor: String): Boolean {
    val cleanAncestor = ancestor.trimEnd('/')
    if (cleanAncestor.isEmpty()) return true // root contains everything
    val cleanPath = path.trimEnd('/')
    return cleanPath == cleanAncestor || cleanPath.startsWith("$cleanAncestor/")
}
