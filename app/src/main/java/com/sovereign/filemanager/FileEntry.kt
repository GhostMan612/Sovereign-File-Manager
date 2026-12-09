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
 *
 * The capability bitflags below ([FileCapabilities]) and the predicate
 * methods on [FileEntry] are a Kotlin port of
 * `dev.dworks.apps.anexplorer.model.DocumentsContract.Document` (the
 * `FLAG_*` constants) and `dev.dworks.apps.anexplorer.model.DocumentInfo`
 * (the `is*Supported()` predicates), from AnExplorer
 * (https://github.com/1hakr/AnExplorer, master commit `e856926`),
 * Apache License 2.0 (AOSP-derived). Both upstream files carry the
 * Apache-2.0 header; checked file-by-file at lift time.
 *
 * UI gating per entry (menu visibility from flags) is a follow-up — this
 * copy only adds the flags field, the predicates, and the local-listing
 * defaults. SAF entries carry `0` until WO-002 sets them from provider
 * flags.
 */
data class FileEntry(
    val name: String,
    /** Absolute local path, or the SAF document display path (tree-relative). */
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedEpochMs: Long,
    /**
     * Capability bitflags ([FileCapabilities]); `0` when the source reports
     * none. Defaults to `0` so existing constructors keep working.
     */
    val capabilities: Int = 0,
) {
    /** Dot-files / dot-dirs (`.Sovereign_GGUFs`, `.git`). */
    val isHidden: Boolean get() = name.startsWith(".")

    /**
     * WO-004 + REA pass 2 (stack merge): a ZIP archive. ZIP-only by design
     * (upstream `DocumentArchiveHelper` is ZIP-only too); extension-based
     * so it works identically for local and SAF listings — OR flagged as
     * an archive by the source ([FileCapabilities.FLAG_ARCHIVE], REA pass 2
     * port). A directory is never an archive, even when named `*.zip`.
     * An archive opens for browsing like a directory — see
     * `FileBrowserViewModel`.
     */
    val isArchive: Boolean
        get() = !isDirectory &&
            (extension == "zip" || capabilities and FileCapabilities.FLAG_ARCHIVE != 0)

    /** Lowercase extension without the dot; "" for directories and dot-files. */
    val extension: String get() {
        if (isDirectory) return ""
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return ""
        return name.substring(dot + 1).lowercase(Locale.US)
    }

    // -- Capability predicates (REA pass 2, AnExplorer port; see header). --
    // Bit tests mirror upstream DocumentInfo exactly, including its quirk:
    // isWriteSupported() tests FLAG_SUPPORTS_EDIT, not FLAG_SUPPORTS_WRITE.

    val isCreateSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_DIR_SUPPORTS_CREATE != 0
    val isThumbnailSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_THUMBNAIL != 0
    val isDeleteSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_DELETE != 0
    val isMoveSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_MOVE != 0
    val isCopySupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_COPY != 0
    val isRemoveSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_REMOVE != 0
    val isRenameSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_RENAME != 0
    val isArchiveSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_ARCHIVE != 0
    val isBookmarkSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_BOOKMARK != 0
    val isWriteSupported: Boolean
        get() = capabilities and FileCapabilities.FLAG_SUPPORTS_EDIT != 0
    val isPartial: Boolean
        get() = capabilities and FileCapabilities.FLAG_PARTIAL != 0
    val isVirtualDocument: Boolean
        get() = capabilities and FileCapabilities.FLAG_VIRTUAL_DOCUMENT != 0
    val isGridPreferred: Boolean
        get() = capabilities and FileCapabilities.FLAG_DIR_PREFERS_GRID != 0
    val isGridTitlesHidden: Boolean
        get() = capabilities and FileCapabilities.FLAG_DIR_HIDE_GRID_TITLES != 0

    /** A directory or an archive is a container that can be entered. */
    val isContainer: Boolean get() = isDirectory || isArchive

    /**
     * MIME type from the extension via the central [MimeTypes] table; null
     * for directories and for unknown extensions. (REA pass 2 §3.4,
     * AnExplorer `misc/MimeTypes.java`.)
     */
    val mimeType: String? get() =
        if (isDirectory) null else MimeTypes.mimeTypeForExtension(extension)

    /** True for visual media (image / video / audio / APK). */
    val isVisualMedia: Boolean get() =
        mimeType != null && MimePredicate.mimeMatches(MimePredicate.VISUAL_MIMES, mimeType)

    /**
     * True when this entry matches a MIME [filter] (an image-prefix
     * wildcard, the all-types wildcard, or an exact type). Directories
     * `MimePredicate.apply`, which returns true for directories before
     * checking the MIME type.
     */
    fun matchesMimeFilter(filter: String): Boolean =
        if (isDirectory) true else MimePredicate.mimeMatches(filter, mimeType)
}

/**
 * Capability bitflags for [FileEntry.capabilities], ported from AnExplorer
 * `DocumentsContract.Document` (AOSP-derived, Apache-2.0). Bit positions
 * match upstream exactly so a future SAF layer can pass provider flags
 * through unchanged. Pure ints — no Android dependency.
 */
object FileCapabilities {
    const val FLAG_SUPPORTS_THUMBNAIL = 1
    const val FLAG_SUPPORTS_WRITE = 1 shl 1
    const val FLAG_SUPPORTS_DELETE = 1 shl 2
    const val FLAG_DIR_SUPPORTS_CREATE = 1 shl 3
    const val FLAG_DIR_PREFERS_GRID = 1 shl 4
    const val FLAG_DIR_PREFERS_LAST_MODIFIED = 1 shl 5
    const val FLAG_SUPPORTS_RENAME = 1 shl 6
    const val FLAG_SUPPORTS_COPY = 1 shl 7
    const val FLAG_SUPPORTS_MOVE = 1 shl 8
    const val FLAG_VIRTUAL_DOCUMENT = 1 shl 9
    const val FLAG_SUPPORTS_REMOVE = 1 shl 10
    const val FLAG_ARCHIVE = 1 shl 15
    const val FLAG_PARTIAL = 1 shl 16
    const val FLAG_DIR_HIDE_GRID_TITLES = 1 shl 17
    const val FLAG_SUPPORTS_EDIT = 1 shl 18
    const val FLAG_SUPPORTS_ARCHIVE = 1 shl 19
    const val FLAG_SUPPORTS_BOOKMARK = 1 shl 20
}

/**
 * Capabilities a plain local entry has: everything local storage can do.
 * Directories additionally support creating children and being bookmarked.
 * `FLAG_SUPPORTS_WRITE` is defined for future SAF use; on the local path
 * writability is expressed by `FLAG_SUPPORTS_EDIT` (mirroring upstream's
 * `isWriteSupported()`). No archive/virtual/partial flags: those come from
 * a provider, not the filesystem.
 */
fun localCapabilities(isDirectory: Boolean): Int {
    var flags = FileCapabilities.FLAG_SUPPORTS_DELETE or
        FileCapabilities.FLAG_SUPPORTS_COPY or
        FileCapabilities.FLAG_SUPPORTS_MOVE or
        FileCapabilities.FLAG_SUPPORTS_RENAME or
        FileCapabilities.FLAG_SUPPORTS_EDIT
    if (isDirectory) {
        flags = flags or FileCapabilities.FLAG_DIR_SUPPORTS_CREATE or
            FileCapabilities.FLAG_SUPPORTS_BOOKMARK
    }
    return flags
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
