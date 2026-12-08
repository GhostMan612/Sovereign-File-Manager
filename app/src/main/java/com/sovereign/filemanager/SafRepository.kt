package com.sovereign.filemanager

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * SAF tree listing over `DocumentFile`. Android-only (needs `Context`); covered
 * by the laptop/CI Gradle gate and the device gate, not the JVM gate.
 * Local listings live in [FileRepository]. Both map to [FileEntry], so the UI
 * never branches on the backing store except where the store genuinely
 * differs (SAF subfolder navigation and rename/delete are WO-002).
 */
object SafRepository {

    fun toEntry(doc: DocumentFile, treePath: String): FileEntry = FileEntry(
        name = doc.name ?: "(unnamed)",
        path = childPathOf(treePath, doc.name ?: "(unnamed)"),
        isDirectory = doc.isDirectory,
        sizeBytes = if (doc.isDirectory) 0L else doc.length(),
        lastModifiedEpochMs = doc.lastModified(),
    )

    /**
     * Lists a SAF tree root's children. Empty list when unreadable.
     *
     * Dot-prefix filtering mirrors [FileRepository.listLocalDirectory] and
     * upstream `provider/ExternalStorageProvider.java` (`1hakr/AnExplorer`
     * @ `e856926`, Apache-2.0): with [showHidden] false, dot-prefixed
     * entries are dropped at listing time.
     */
    fun listSafDirectory(
        context: Context,
        treeUri: Uri,
        treePath: String,
        order: SortOrder = SortOrder.NAME_ASC,
        showHidden: Boolean = false,
    ): List<FileEntry> {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        return root.listFiles()
            .filter { showHidden || !(it.name ?: "").startsWith(".") }
            .map { toEntry(it, treePath) }
            .sortedByOrder(order)
    }
}
