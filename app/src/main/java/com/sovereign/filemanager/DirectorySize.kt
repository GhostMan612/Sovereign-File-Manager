package com.sovereign.filemanager

import java.io.File

/**
 * Recursive directory size (pure JVM, no Android imports — unit-tested in
 * the JVM gate).
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), REA pass 2 §3.4 (REUSABLE CODE):
 * `app/src/main/java/dev/dworks/apps/anexplorer/misc/Utils.java`
 * (`getDirectorySize`, Copyright (C) 2014 Hari Krishna Dulipudi,
 * Apache-2.0) — the plain recursive walk behind upstream's
 * `directory/FolderSizeAsyncTask.java` (that file carries NO per-file
 * license header; the AnExplorer repository is licensed Apache-2.0).
 *
 * Semantics preserved from upstream:
 * - a file contributes its length; an empty or unreadable directory
 *   contributes 0; an unreadable subdirectory is not descended into
 *   (upstream adds its `length()`, which is 0 for a directory).
 * - the walk is plain recursion with no symlink handling, exactly as
 *   upstream.
 *
 * Two deliberate differences from the upstream method:
 * - upstream calls `dir.listFiles()` three times per directory; the
 *   listing is read once here.
 * - upstream has no cancellation (its `AsyncTask` can only be cancelled
 *   between runs); the [shouldStop] hook lets the caller abort a walk in
 *   progress — the ViewModel passes its coroutine's liveness — and a
 *   stopped walk returns null instead of a partial total.
 */
fun directorySize(dir: File, shouldStop: () -> Boolean = { false }): Long? {
    if (shouldStop()) return null
    val children = dir.listFiles()
    if (children != null && children.isNotEmpty()) {
        var result = 0L
        for (child in children) {
            if (shouldStop()) return null
            result += if (child.isDirectory && child.canRead()) {
                directorySize(child, shouldStop) ?: return null
            } else {
                child.length()
            }
        }
        return result
    }
    // No children (empty directory, unreadable directory, or a file):
    // upstream returns the file's length and 0 for a directory.
    return if (!dir.isDirectory) dir.length() else 0L
}
