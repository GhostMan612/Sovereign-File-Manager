package com.sovereign.filemanager

import java.io.File

/**
 * Local directory listing over `java.io.File`. Pure JVM — no Android imports
 * — so this file is covered by the WO-001 JVM tests. SAF tree listings live
 * in [SafRepository]: a SAF tree has no `java.io.File` and needs
 * `DocumentFile` + a `Context`.
 */
object FileRepository {

    fun toEntry(file: File): FileEntry = FileEntry(
        name = file.name,
        path = file.absolutePath,
        isDirectory = file.isDirectory,
        sizeBytes = if (file.isDirectory) 0L else file.length(),
        lastModifiedEpochMs = file.lastModified(),
        capabilities = localCapabilities(file.isDirectory),
    )

    /**
     * Lists [dir] sorted per [order]. Returns an empty list (not an error)
     * when [dir] is not a directory or cannot be read — the UI shows the
     * empty state and the permission banner instead of crashing.
     */
    fun listLocalDirectory(dir: File, order: SortOrder = SortOrder.NAME_ASC): List<FileEntry> {
        if (!dir.isDirectory) return emptyList()
        val children = dir.listFiles() ?: return emptyList()
        return children.map(::toEntry).sortedByOrder(order)
    }
}
