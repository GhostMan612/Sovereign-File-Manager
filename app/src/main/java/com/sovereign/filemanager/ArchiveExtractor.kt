package com.sovereign.filemanager

import java.io.File
import java.io.IOException

/**
 * ZIP extraction over [ZipArchive] (WO-004), with the traversal guard
 * applied before anything is written.
 *
 * Upstream extraction is `misc/FileUtils.java#uncompress` (AnExplorer
 * `1hakr/AnExplorer`, `master` @ `e856926`, Apache-2.0) — plain
 * `java.util.zip`, ZIP-only, which is the shape we keep. The one thing we
 * do NOT keep is its missing zip-slip guard (see
 * [ArchiveTraversalGuard]): this extractor validates EVERY entry name
 * against [resolveExtractionTarget] in a first pass, and only then
 * extracts in a second pass. A single unsafe entry fails the whole
 * extraction with [FileOpResult.Failure] naming the entry, and nothing
 * is written at all — no partial output to clean up.
 *
 * Symlink entries are extracted as regular files (link text as content);
 * the extractor never creates symlinks. Directory entries are created as
 * directories. Existing files inside the destination are refused
 * (fail-closed, matching [copyEntry]'s no-overwrite rule) rather than
 * silently overwritten.
 *
 * Pure JVM; no Android imports.
 */
object ArchiveExtractor {

    /**
     * Extracts [archiveFile] into [destDir] (created if missing).
     * [destDir] must not exist as a file. Returns [FileOpResult.Success],
     * or [FileOpResult.Failure] naming the offending entry / failure.
     */
    fun extractArchive(archiveFile: File, destDir: File): FileOpResult {
        if (!archiveFile.isFile) {
            return FileOpResult.Failure("Not a file: ${archiveFile.path}")
        }
        if (destDir.isFile) {
            return FileOpResult.Failure("Destination is a file: ${destDir.path}")
        }
        val archive: ZipArchive = try {
            ZipArchive.open(archiveFile)
        } catch (e: IOException) {
            return FileOpResult.Failure("Cannot open archive: ${e.message ?: e.javaClass.simpleName}")
        }
        return archive.use {
            // Pass 1 — validate every entry before writing anything: the
            // traversal guard, and the no-overwrite rule. A single bad
            // entry fails the whole extraction with nothing written.
            // (Residual limitation: a pathological zip where one entry's
            // path is a file and another's is a directory under it can
            // still fail mid-extraction — no such zip is well-formed.)
            for (entryPath in it.entryPaths()) {
                val target = resolveExtractionTarget(destDir, entryPath)
                    ?: return FileOpResult.Failure(
                        "Unsafe entry in archive (refused): \"$entryPath\"",
                    )
                if (target.exists()) {
                    return FileOpResult.Failure("Already exists: ${target.path}")
                }
            }
            // Pass 2 — extract.
            try {
                if (!destDir.isDirectory && !destDir.mkdirs()) {
                    return FileOpResult.Failure("Cannot create destination: ${destDir.path}")
                }
                for (entryPath in it.entryPaths()) {
                    val target = resolveExtractionTarget(destDir, entryPath)
                        ?: return FileOpResult.Failure(
                            "Unsafe entry in archive (refused): \"$entryPath\"",
                        )
                    // openEntry returns null for directories (real or
                    // synthesized) — entry paths here are all known, so
                    // null means "directory": create it.
                    val stream = it.openEntry(entryPath)
                    if (stream == null) {
                        if (!target.isDirectory && !target.mkdirs()) {
                            return FileOpResult.Failure("Cannot create directory: ${target.path}")
                        }
                        continue
                    }
                    if (target.exists()) {
                        stream.close()
                        return FileOpResult.Failure("Already exists: ${target.path}")
                    }
                    target.parentFile?.mkdirs()
                    stream.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                FileOpResult.Success
            } catch (e: IOException) {
                FileOpResult.Failure("Extract failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }
}
