package com.sovereign.filemanager

/**
 * Delimiter-joined in-archive ids (WO-004).
 *
 * Structure ported from AnExplorer (`1hakr/AnExplorer`, `master` @
 * `e856926`, Apache-2.0), `archive/DocumentArchiveHelper.java` +
 * `archive/DocumentArchive.java` + `archive/ParsedDocumentId.java` (AOSP
 * 2015, Apache-2.0): an in-archive document id is the archive's id, a
 * delimiter, and the entry path inside the archive. Upstream's helper
 * takes the delimiter as a constructor argument and suggests `\0` for
 * path-based ids; we fix the delimiter to NUL for the same reason (it can
 * never occur in a filesystem path or a zip entry name).
 *
 * Rewritten for our model — NOT pasted AOSP provider machinery: upstream's
 * ids live in a `DocumentsProvider` cursor world (`ParsedDocumentId` splits
 * on the delimiter, the helper resolves through a provider query). Ours
 * are plain strings carried in [FileEntry.path], parsed here with no
 * Android dependency. The upstream `ParsedDocumentId` source file was not
 * in the fetched evidence set; the scheme is reconstructed from its uses
 * in `DocumentArchiveHelper` (`fromDocumentId`, `hasPath`, `mArchiveId` /
 * `mPath`) and `DocumentArchive` (archive id + delimiter + path).
 *
 * License: upstream files carry the AOSP 2015 Apache-2.0 header. This
 * project is MIT (see repo LICENSE); the Apache-2.0 notice for the
 * upstream work is preserved here.
 */

/** Delimiter between archive path and in-archive entry path. Never valid in either. */
const val ARCHIVE_ID_DELIMITER: Char = '\u0000'

/** An archive id split into its two halves. `entryPath` is null for the archive root itself. */
data class ParsedArchiveId(val archivePath: String, val entryPath: String?)

/** True when [id] names something inside an archive (it contains the delimiter). */
fun isArchiveId(id: String): Boolean = ARCHIVE_ID_DELIMITER in id

/**
 * Builds the id for [entryPath] inside the archive at [archivePath].
 * An empty [entryPath] (or the archive root itself) is just [archivePath]
 * with no delimiter — matching upstream, where the archive's own id has
 * no delimiter and only in-archive documents carry one.
 */
fun archiveIdOf(archivePath: String, entryPath: String): String {
    require(ARCHIVE_ID_DELIMITER !in archivePath) {
        "archivePath must not contain the archive id delimiter"
    }
    require(ARCHIVE_ID_DELIMITER !in entryPath) {
        "entryPath must not contain the archive id delimiter"
    }
    return if (entryPath.isEmpty()) archivePath else archivePath + ARCHIVE_ID_DELIMITER + entryPath
}

/**
 * Splits an archive id back into archive path + in-archive entry path.
 * Returns null when [id] is not an archive id at all (no delimiter) —
 * callers use [isArchiveId] first. The split is on the FIRST delimiter:
 * entry paths never contain one (enforced by [archiveIdOf]).
 */
fun parseArchiveId(id: String): ParsedArchiveId? {
    val at = id.indexOf(ARCHIVE_ID_DELIMITER)
    if (at < 0) return null
    return ParsedArchiveId(
        archivePath = id.substring(0, at),
        entryPath = id.substring(at + 1),
    )
}
