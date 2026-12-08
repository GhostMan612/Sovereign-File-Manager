package com.sovereign.filemanager

import java.io.File

/**
 * Local directory listing over `java.io.File`. Pure JVM — no Android imports
 * — so this file is covered by the WO-001 JVM tests. SAF tree listings live
 * in [SafRepository]: a SAF tree has no `java.io.File` and needs
 * `DocumentFile` + a `Context`.
 *
 * Hidden-file filtering (REA pass 2, AnExplorer): upstream
 * `provider/ExternalStorageProvider.java` (`1hakr/AnExplorer` @ `e856926`,
 * Apache-2.0) skips a row at listing time when hidden files are off and the
 * display name starts with `.` (`showFilesHidden`, read from settings).
 * [listLocalDirectory] does the same here: with [showHidden] false,
 * dot-prefixed entries never reach the returned list. The UI's
 * [BrowserUiState.visibleEntries] filter is a second layer so toggling the
 * setting hides entries immediately without a reload.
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
     *
     * With [showHidden] false (the default, matching upstream), dot-prefixed
     * entries are dropped at listing time — they are never in the returned
     * list, not merely hidden by the UI.
     */
    fun listLocalDirectory(
        dir: File,
        order: SortOrder = SortOrder.NAME_ASC,
        showHidden: Boolean = false,
    ): List<FileEntry> {
        if (!dir.isDirectory) return emptyList()
        val children = dir.listFiles() ?: return emptyList()
        return children
            .filter { showHidden || !it.name.startsWith(".") }
            .map(::toEntry)
            .sortedByOrder(order)
    }
}
