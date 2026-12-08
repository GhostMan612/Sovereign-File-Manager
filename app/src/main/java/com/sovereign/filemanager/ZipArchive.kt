package com.sovereign.filemanager

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * One opened ZIP archive, browsable as a directory tree (WO-004).
 *
 * Structure ported from AnExplorer (`1hakr/AnExplorer`, `master` @
 * `e856926`, Apache-2.0), `archive/DocumentArchive.java` (AOSP 2015,
 * Apache-2.0): `java.util.zip.ZipFile` underneath, an in-memory tree built
 * at open, lazy per-entry streams, and the same structural validation —
 * directories must have a trailing slash and files must not, duplicate
 * entry names are rejected, and directories missing from the archive are
 * synthesized so `a/b/c.txt` still lists under `a/` and `a/b/`.
 *
 * Rewritten for our Compose/[FileEntry] model — NOT pasted AOSP provider
 * machinery: no `Cursor`, no `DocumentsProvider`, no
 * `ParcelFileDescriptor` snapshot path (that half of upstream only exists
 * for provider-supplied file descriptors; our archives are local files).
 * Entries are exposed as [FileEntry]s whose [FileEntry.path] is an
 * archive id ([archiveIdOf]); the UI navigates them exactly like
 * directories. ZIP-only by design (upstream is ZIP-only too).
 *
 * License: the upstream file carries the AOSP 2015 Apache-2.0 header.
 * This project is MIT (see repo LICENSE); the Apache-2.0 notice for the
 * upstream work is preserved here.
 */
class ZipArchive private constructor(
    /** The archive file on disk. */
    val archiveFile: File,
    /** Last-modified + size captured at open — the cache's staleness key. */
    val lastModifiedMs: Long,
    val sizeBytes: Long,
    private val zipFile: ZipFile,
    /** Entry path (no trailing slash) -> entry; synthesized ZipEntry for dirs the archive omits. */
    private val entries: Map<String, ZipEntry>,
    /** Parent path ("" = archive root) -> child entry paths. */
    private val children: Map<String, List<String>>,
) : Closeable {

    /** True after [close]. Reads after close throw [IllegalStateException]. */
    var isClosed: Boolean = false
        private set

    /**
     * Lists the children of [dirPath] inside the archive (`""` = archive
     * root, otherwise a `/`-joined path with no trailing slash, e.g.
     * `a/b`). Returns [FileEntry]s with archive ids as paths, sorted by
     * the caller's [SortOrder] (unsorted here — pass through
     * [List.sortedByOrder] at the call site). Empty list for an unknown
     * directory.
     */
    fun listChildren(dirPath: String, order: SortOrder = SortOrder.NAME_ASC): List<FileEntry> {
        check(!isClosed) { "ZipArchive is closed: ${archiveFile.path}" }
        val names = children[dirPath.trimEnd('/')] ?: return emptyList()
        return names.map { entryPath ->
            val entry = entries[entryPath]
            val isDir = entry?.isDirectory ?: true // null = synthesized dir
            val name = entryPath.substringAfterLast('/')
            FileEntry(
                name = name,
                path = archiveIdOf(archiveFile.absolutePath, entryPath),
                isDirectory = isDir,
                sizeBytes = if (isDir) 0L else (entry?.size ?: 0L).coerceAtLeast(0L),
                lastModifiedEpochMs = (entry?.time ?: -1L).let { if (it < 0) 0L else it },
            )
        }.sortedByOrder(order)
    }

    /** Opens a stream for the file at [entryPath], or null for dirs / unknown paths. */
    fun openEntry(entryPath: String): InputStream? {
        check(!isClosed) { "ZipArchive is closed: ${archiveFile.path}" }
        val entry = entries[entryPath.trimEnd('/')] ?: return null
        if (entry.isDirectory) return null
        return zipFile.getInputStream(entry)
    }

    /** True when the archive contains an entry at [entryPath] (dir or file). */
    fun contains(entryPath: String): Boolean = entries.containsKey(entryPath.trimEnd('/'))

    /** All entry paths in the archive (dirs included, no trailing slashes). */
    fun entryPaths(): Set<String> = entries.keys

    override fun close() {
        if (isClosed) return
        isClosed = true
        zipFile.close()
    }

    companion object {
        /**
         * Opens [file] as a ZIP archive. Throws [IOException] (including
         * [java.util.zip.ZipException]) for a missing, unreadable, corrupt,
         * or structurally invalid archive — duplicate entry names, and
         * directory-ness that disagrees with the trailing slash.
         */
        fun open(file: File): ZipArchive {
            val zipFile = ZipFile(file)
            try {
                val entries = buildEntries(zipFile)
                return ZipArchive(
                    archiveFile = file,
                    lastModifiedMs = file.lastModified(),
                    sizeBytes = file.length(),
                    zipFile = zipFile,
                    entries = entries,
                    children = buildChildren(entries),
                )
            } catch (e: IOException) {
                zipFile.close()
                throw e
            }
        }

        private fun buildEntries(zipFile: ZipFile): Map<String, ZipEntry> {
            val entries = LinkedHashMap<String, ZipEntry>()
            val raw = zipFile.entries().toList()
            for (entry in raw) {
                val name = entry.name
                val isDir = entry.isDirectory
                // Upstream DocumentArchive: directories MUST have a trailing
                // slash and files must NOT — anything else is corrupt.
                if (isDir != name.endsWith("/")) {
                    throw IOException(
                        "Invalid ZIP entry: directory-ness disagrees with trailing slash: $name",
                    )
                }
                val key = name.trimEnd('/')
                if (entries.containsKey(key)) {
                    throw IOException("Duplicate ZIP entry name: $name")
                }
                entries[key] = entry
            }
            // Synthesize directories the archive omits (valid ZIPs often do):
            // for every entry, every ancestor dir must exist in the map.
            // The fake entry copies the child's time, like upstream.
            val snapshot = entries.keys.toList()
            for (path in snapshot) {
                val childTime = entries[path]?.time ?: -1L
                var parent = parentOf(path)
                while (parent != null) {
                    if (!entries.containsKey(parent)) {
                        val fake = ZipEntry("$parent/")
                        if (childTime >= 0) fake.time = childTime
                        entries[parent] = fake
                    }
                    parent = parentOf(parent)
                }
            }
            return entries
        }

        private fun buildChildren(entries: Map<String, ZipEntry>): Map<String, List<String>> {
            val children = LinkedHashMap<String, MutableList<String>>()
            for (path in entries.keys) {
                val parent = parentOf(path) ?: ""
                children.getOrPut(parent) { ArrayList() }.add(path)
            }
            return children
        }

        /** Parent of `a/b/c` is `a/b`; parent of `a` is null (archive root). */
        private fun parentOf(path: String): String? {
            val slash = path.lastIndexOf('/')
            if (slash < 0) return null
            return path.substring(0, slash)
        }
    }
}
