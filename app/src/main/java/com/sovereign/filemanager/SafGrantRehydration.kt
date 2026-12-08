package com.sovereign.filemanager

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * Android half of SAF grant rehydration (WO-002). The string logic is pure
 * JVM in [SafGrants.kt]; this object only touches `ContentResolver` and
 * `DocumentFile`, so it is Android-only and covered by the laptop/CI Gradle
 * gate and the device gate — not the JVM gate.
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), `misc/SAFManager.java`: upstream keeps NO stored grant table
 * and re-derives grants at runtime by scanning
 * `ContentResolver.getPersistedUriPermissions()` and matching tree root ids.
 * We do the same: [rehydrate] returns one [SafGrant] per persisted *tree*
 * Uri with read permission. Non-tree persisted URIs (single documents) are
 * skipped — the UI re-opens folders, not individual documents.
 *
 * No stored display record is built (an option, not a requirement): the
 * display name is derived live from the tree and may be null, in which case
 * the UI falls back to the tree document id.
 *
 * License: the upstream file carries no per-file header; the AnExplorer
 * repo LICENSE is Apache-2.0. This project is MIT (see repo LICENSE);
 * the Apache-2.0 notice for the upstream work is preserved here.
 */
object SafGrantRehydration {

    /**
     * Re-derives the persisted SAF tree grants. Safe to call on every
     * launch and after every new tree pick: it only reads the resolver's
     * persisted permissions, never writes. A grant whose tree no longer
     * resolves (revoked, volume gone) is still returned — opening it will
     * simply list nothing, and the user can re-pick.
     */
    fun rehydrate(context: Context): List<SafGrant> {
        val resolver = context.contentResolver
        return resolver.persistedUriPermissions.mapNotNull { permission ->
            if (!permission.isReadPermission) return@mapNotNull null
            val uriString = permission.uri.toString()
            if (!isTreeUri(uriString)) return@mapNotNull null
            val treeId = extractDocumentId(uriString) ?: return@mapNotNull null
            val displayName = try {
                DocumentFile.fromTreeUri(context, permission.uri)?.name
            } catch (_: Exception) {
                null
            }
            SafGrant(uri = uriString, treeDocumentId = treeId, displayName = displayName)
        }
    }

    /** Resolves a document id to the persisted grant that owns it, if any. */
    fun grantForDocumentId(context: Context, documentId: String): SafGrant? =
        findGrantForDocumentId(rehydrate(context), documentId)

    /** Parses a persisted tree Uri string back to its [Uri]. */
    fun parseGrantUri(grant: SafGrant): Uri = Uri.parse(grant.uri)
}
