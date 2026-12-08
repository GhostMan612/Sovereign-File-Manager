package com.sovereign.filemanager

/**
 * SAF grant rehydration — no stored table.
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), `misc/SAFManager.java` (`getRootUri(String)` + the
 * `getPersistedUriPermissions()` scan in `onActivityResult`): upstream keeps
 * NO stored grant table and re-derives its grants at runtime by scanning
 * `ContentResolver.getPersistedUriPermissions()` and matching a document id
 * against each persisted tree's root id. This file is that idea, ported to
 * our model and split so the string logic is pure JVM and unit-tested
 * ([SafGrantTest]); the Android half that touches `ContentResolver` lives in
 * [SafGrantRehydration].
 *
 * Deliberate deviations from upstream (all recorded in
 * `docs/blueprint/wo-002-saf-rehydration.md`):
 * - Upstream matches with a raw `docId.startsWith(treeRootId)`, which also
 *   matches a *different* volume whose id merely shares the prefix
 *   (`secondary:AAAA2` would match grant `secondary:AAAA`). We match only
 *   on a boundary (`/`, `:` or exact equality) — see
 *   [findGrantForDocumentId].
 * - Upstream pins the tree-picker intent to package
 *   `com.android.documentsui`; we do NOT copy that pin (fragile — the
 *   package is not guaranteed on every device). We use the plain
 *   `OpenDocumentTree()` contract, as WO-001 already did.
 * - A stored display record (name, custom label) is still an option, not
 *   required: display names are derived live from the tree Uri and may be
 *   null, in which case the tree document id is shown.
 *
 * License: the upstream file carries no per-file header; the AnExplorer
 * repo LICENSE is Apache-2.0. This project is MIT (see repo LICENSE);
 * the Apache-2.0 notice for the upstream work is preserved here.
 */

/**
 * One re-derived SAF grant: a persisted tree Uri, the document id of its
 * root, and a best-effort display name (null when the provider gives none).
 */
data class SafGrant(
    val uri: String,
    val treeDocumentId: String,
    val displayName: String?,
)

/** True when [uri] is a `content://<authority>/tree/<encoded-doc-id>` URI. */
fun isTreeUri(uri: String): Boolean {
    val afterScheme = uri.substringAfter("://", "")
    if (afterScheme.isEmpty()) return false
    val segments = afterScheme.split('/').filter { it.isNotEmpty() }
    // segments[0] is the authority; segments[1] must be "tree".
    return segments.size >= 3 && segments[1] == "tree"
}

/**
 * Extracts the document id from a `tree/` or `document/` content URI, e.g.
 * `content://com.android.externalstorage.documents/tree/primary%3ADownload`
 * yields `primary:Download`.
 *
 * Mirrors `DocumentsContract.getTreeDocumentId` / `getDocumentId`: the id is
 * the last path segment, percent-decoded. Decoding is percent-decoding ONLY
 * — a `+` stays a `+` (unlike `URLDecoder`, which would corrupt ids
 * containing `+`). Returns null for URIs that are not `tree/` or
 * `document/` URIs, or whose id segment is empty.
 */
fun extractDocumentId(uri: String): String? {
    val afterScheme = uri.substringAfter("://", "")
    if (afterScheme.isEmpty()) return null
    val segments = afterScheme.split('/').filter { it.isNotEmpty() }
    if (segments.size < 3) return null
    if (segments[1] != "tree" && segments[1] != "document") return null
    val decoded = percentDecode(segments.last())
    return decoded.ifEmpty { null }
}

/** Percent-decodes `%XX` sequences; leaves every other byte untouched. */
fun percentDecode(encoded: String): String {
    if ('%' !in encoded) return encoded
    val bytes = ArrayList<Byte>(encoded.length)
    var i = 0
    while (i < encoded.length) {
        val c = encoded[i]
        if (c == '%' && i + 2 < encoded.length) {
            val hi = encoded[i + 1].digitToIntOrNull(16)
            val lo = encoded[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                bytes.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        // Non-ASCII chars are appended as their UTF-8 bytes so the final
        // String(byteArray, UTF_8) round-trips them.
        val utf8 = c.toString().toByteArray(Charsets.UTF_8)
        bytes.addAll(utf8.toList())
        i++
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

/**
 * Finds the persisted grant that owns [documentId]: the first grant whose
 * tree root id is the document id itself or a prefix of it on a boundary.
 * A child of grant `secondary:XXXX:DCIM` is `secondary:XXXX:DCIM/sub`
 * (boundary `/`); a doc id in the same volume scheme is
 * `secondary:XXXX:path` (boundary `:`). A merely similar id such as
 * `secondary:XXXX2` does NOT match grant `secondary:XXXX` — upstream's raw
 * `startsWith` would wrongly match it. First match wins, in persisted
 * order, matching upstream's scan order.
 */
fun findGrantForDocumentId(grants: List<SafGrant>, documentId: String): SafGrant? {
    for (grant in grants) {
        val root = grant.treeDocumentId
        if (documentId == root) return grant
        if (documentId.startsWith("$root/") || documentId.startsWith("$root:")) return grant
    }
    return null
}
