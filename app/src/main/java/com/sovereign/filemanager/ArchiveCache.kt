package com.sovereign.filemanager

import java.io.Closeable
import java.io.File

/**
 * LRU cache of opened ZIP archives (WO-004).
 *
 * Structure ported from AnExplorer (`1hakr/AnExplorer`, `master` @
 * `e856926`, Apache-2.0), `archive/DocumentArchiveHelper.java` (AOSP 2015,
 * Apache-2.0): an LRU of `OPENED_ARCHIVES_CACHE_SIZE = 4` opened archives,
 * lazy open on first use, eviction closes the evicted archive, and an
 * explicit close per archive. Rewritten for our model — no
 * `DocumentsProvider`, no `ContentObserver`, no `Cursor`.
 *
 * Invalidation differs from upstream by necessity: upstream registers a
 * content observer on the archive's notification Uri and evicts the entry
 * when the provider reports a change. We have no provider, so staleness
 * is checked on every access against the file's last-modified time and
 * size: if either moved since the archive was opened, the cached entry is
 * closed and the archive is re-opened. The check is cheap (two stat
 * calls) and fail-safe — a changed archive is never browsed stale.
 *
 * Thread-safe: every public method is synchronized, matching upstream's
 * "all methods can be called on any thread" contract.
 *
 * License: the upstream file carries the AOSP 2015 Apache-2.0 header.
 * This project is MIT (see repo LICENSE); the Apache-2.0 notice for the
 * upstream work is preserved here.
 */
class ArchiveCache(
    /** Max open archives; upstream's constant is 4. */
    private val maxArchives: Int = DEFAULT_MAX_ARCHIVES,
    /** Opener, injectable so tests can count opens without real files. */
    private val openArchive: (File) -> ZipArchive = ZipArchive::open,
) : Closeable {

    private data class Entry(
        val archive: ZipArchive,
        val lastModifiedMs: Long,
        val sizeBytes: Long,
    )

    // Access-ordered: get() moves the entry to the tail; eviction takes the head.
    private val archives = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Entry>): Boolean {
            if (size > maxArchives) {
                eldest.value.archive.close()
                return true
            }
            return false
        }
    }

    /**
     * Returns the open archive for [file], opening it lazily on first use.
     * If the file changed since it was cached (last-modified or size
     * moved), the stale entry is closed and the archive is re-opened.
     * Throws [java.io.IOException] when the file cannot be opened as a ZIP.
     */
    @Synchronized
    fun getOrOpen(file: File): ZipArchive {
        val key = file.absolutePath
        val cached = archives[key]
        if (cached != null) {
            if (cached.lastModifiedMs == file.lastModified() &&
                cached.sizeBytes == file.length()
            ) {
                return cached.archive
            }
            // Stale: close and drop, then fall through to re-open.
            archives.remove(key)
            cached.archive.close()
        }
        val opened = openArchive(file)
        archives[key] = Entry(opened, file.lastModified(), file.length())
        return opened
    }

    /** Closes and drops the cached archive for [file], if any. No-op otherwise. */
    @Synchronized
    fun closeArchive(file: File) {
        val removed = archives.remove(file.absolutePath)
        removed?.archive?.close()
    }

    /** Number of archives currently cached (open). */
    @Synchronized
    fun size(): Int = archives.size

    /** True when [file] currently has a cached (open) archive. */
    @Synchronized
    fun contains(file: File): Boolean = archives.containsKey(file.absolutePath)

    /** Closes every cached archive and empties the cache. */
    @Synchronized
    override fun close() {
        for (entry in archives.values) entry.archive.close()
        archives.clear()
    }

    companion object {
        /** Upstream `DocumentArchiveHelper.OPENED_ARCHIVES_CACHE_SIZE`. */
        const val DEFAULT_MAX_ARCHIVES = 4
    }
}
