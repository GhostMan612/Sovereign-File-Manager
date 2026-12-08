package com.sovereign.filemanager

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException

/**
 * SAF copy/move. A SAF tree has no `java.io.File`, so these go through
 * `ContentResolver` streams instead of [copyEntry]/[moveEntry].
 *
 * Android-only (needs `Context`/`ContentResolver`); covered by the laptop/CI
 * Gradle gate and the device gate, not the JVM gate. WO-001 covers files and
 * one directory level of recursion for directories; deep-tree progress and
 * cancellation are a later WO (see blueprint § "Phased plan").
 */
object SafOperations {

    /**
     * Copies a local [source] file into SAF [destDir]. Creates the document
     * with the source's name and a best-effort MIME type. Refuses when a
     * document of that name already exists.
     */
    fun copyLocalFileToSaf(
        resolver: ContentResolver,
        source: File,
        destDir: DocumentFile,
    ): FileOpResult {
        if (!source.isFile) return FileOpResult.Failure("Not a file: ${source.path}")
        if (destDir.findFile(source.name) != null) {
            return FileOpResult.Failure("Already exists in destination: ${source.name}")
        }
        val mime = mimeTypeFor(source.name)
        val doc = destDir.createFile(mime, source.name)
            ?: return FileOpResult.Failure("Could not create document: ${source.name}")
        return try {
            resolver.openOutputStream(doc.uri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: return FileOpResult.Failure("Could not open output stream: ${source.name}")
            FileOpResult.Success
        } catch (e: IOException) {
            doc.delete()
            FileOpResult.Failure("Copy failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Moves a local [source] file into SAF [destDir]: copy, then delete the
     * local original only if the copy succeeded.
     */
    fun moveLocalFileToSaf(
        resolver: ContentResolver,
        source: File,
        destDir: DocumentFile,
    ): FileOpResult = when (val copied = copyLocalFileToSaf(resolver, source, destDir)) {
        is FileOpResult.Failure -> copied
        FileOpResult.Success -> deleteEntry(source)
    }

    /**
     * MIME type for [name], for SAF document creation.
     * Lookup order mirrors upstream AnExplorer `MimeTypes`
     * (`misc/MimeTypes.java` @ `e856926`): the platform `MimeTypeMap`
     * first, then the central [MimeTypes] table, else the all-types
     * wildcard. The old
     * inline `when` table now lives in [MimeTypes] (common types) plus
     * the upstream extra table — one MIME table for the whole app.
     * (REA pass 2 §3.4.)
     */
    fun mimeTypeFor(name: String): String {
        val dot = name.lastIndexOf('.')
        val ext = if (dot <= 0) "" else name.substring(dot + 1)
        if (ext.isNotEmpty()) {
            android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(ext.lowercase(java.util.Locale.US))
                ?.let { return it }
        }
        return MimeTypes.mimeTypeForFileName(name) ?: "*/*"
    }

    /** Resolves a SAF tree [Uri] to its [DocumentFile] root, or null. */
    fun treeRoot(context: Context, treeUri: Uri): DocumentFile? =
        DocumentFile.fromTreeUri(context, treeUri)
}
