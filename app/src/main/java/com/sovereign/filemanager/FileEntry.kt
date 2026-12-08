package com.sovereign.filemanager

import java.text.Collator
import java.util.Locale

/**
 * Pure-JVM file model. No Android imports: this file (and its tests) run on a
 * plain JDK with no Android SDK, which is how the WO-001 JVM gate works.
 *
 * A [FileEntry] is a snapshot of one file or directory at listing time. It
 * deliberately carries no `java.io.File` / `DocumentFile` handle: the UI layer
 * resolves an entry back to a path through [FileRepository], so the same model
 * serves local (`java.io.File`) and SAF (`DocumentFile`) listings.
 *
 * REA pass 2 (AnExplorer) attribution
 * -----------------------------------
 * The name comparator below (`DIR_PREFIX`, [compareNamesNullable]) is a
 * Kotlin port of `dev.dworks.apps.anexplorer.model.DocumentInfo`
 * (`compareToIgnoreCaseNullable`, `DIR_PREFIX`) and the sort it feeds in
 * `dev.dworks.apps.anexplorer.cursor.SortingCursorWrapper`, from AnExplorer
 * (https://github.com/1hakr/AnExplorer, master commit `e856926`),
 * Apache License 2.0 (AOSP 2013-derived). Both upstream files carry the
 * Apache-2.0 header; checked file-by-file at lift time.
 *
 * Port notes: upstream sorts names ascending, size/date descending
 * (hardcoded). That direction is NOT copied — direction stays explicit in
 * [SortOrder] (`SIZE_ASC` vs `SIZE_DESC`, etc.). Upstream shares one static
 * `Collator` under a class lock; the port builds a fresh `Collator` per
 * comparison instead (`Collator` is not thread-safe and a per-call instance
 * is cheaper than a lock for a file list). The outer directories-first
 * partition in [sortedByOrder] is retained from WO-001, so behaviour is
 * identical either way — the prefix makes the name comparator itself
 * dirs-first, as upstream.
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
 * Directory marker ported from AnExplorer `DocumentInfo.DIR_PREFIX`
 * (AOSP-derived, Apache-2.0): `'\u0001'` prefixed to a directory's sort key
 * so directories cluster before files inside the name comparator itself.
 * `'\u0001'` sorts before every printable character.
 */
const val DIR_PREFIX: Char = '\u0001'

/**
 * Port of AnExplorer `DocumentInfo.compareToIgnoreCaseNullable`: null/empty
 * sorts first; a [DIR_PREFIX]-marked (directory) key sorts before an
 * unmarked one; otherwise the locale `Collator` at `SECONDARY` strength
 * decides — case-insensitive, accent-sensitive, null-tolerant.
 */
fun compareNamesNullable(lhs: String?, rhs: String?): Int {
    val leftEmpty = lhs.isNullOrEmpty()
    val rightEmpty = rhs.isNullOrEmpty()
    if (leftEmpty && rightEmpty) return 0
    if (leftEmpty) return -1
    if (rightEmpty) return 1
    val leftDir = lhs[0] == DIR_PREFIX
    val rightDir = rhs[0] == DIR_PREFIX
    if (leftDir && !rightDir) return -1
    if (rightDir && !leftDir) return 1
    return Collator.getInstance().apply { strength = Collator.SECONDARY }.compare(lhs, rhs)
}

/** Sort key for a name comparison: directories carry the [DIR_PREFIX]. */
private fun FileEntry.nameSortKey(): String =
    if (isDirectory) "$DIR_PREFIX$name" else name

/**
 * Sorts with directories first, then the requested order.
 * Name comparison is locale-aware (`Collator`, `SECONDARY` strength) so
 * `b.txt` and `B.txt` sit together. Direction is explicit in [order] —
 * unlike upstream, size/date are not hardcoded to descending.
 */
fun List<FileEntry>.sortedByOrder(order: SortOrder): List<FileEntry> {
    val nameComparator = Comparator<FileEntry> { a, b ->
        compareNamesNullable(a.nameSortKey(), b.nameSortKey())
    }
    val valueComparator: Comparator<FileEntry> = when (order) {
        SortOrder.NAME_ASC -> nameComparator
        SortOrder.NAME_DESC -> nameComparator.reversed()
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
