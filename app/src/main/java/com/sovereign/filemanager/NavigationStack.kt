package com.sovereign.filemanager

/**
 * Navigation back-stack + resume-state (REA pass 2, AnExplorer
 * `1hakr/AnExplorer` @ `e856926`, Apache-2.0).
 *
 * Upstream shape, ported from `model/DocumentStack.java` (Apache-2.0,
 * AOSP 2013) + `DocumentsActivity.saveStackBlocking()`:
 * - `DocumentStack` is an ordered stack of visited documents with a
 *   versioned durable form (`write`/`read` with a version int) and a
 *   `buildKey()` that joins the entries with `#`.
 * - `saveStackBlocking()` serializes the stack and stores it as the
 *   resume row ("Remember location for next app launch", via
 *   `RecentsProvider.buildResume()` — that file itself was not in the
 *   fetched evidence set, only the call site here).
 *
 * Ours is the same shape over plain path strings: [NavigationStack] is
 * an immutable ordered list of visited local directories, [serialize]
 * is its versioned text form (`FMNAV1` + one path per line), and
 * [buildKey] joins the paths with `#` exactly as upstream does.
 * Pure JVM — no Android imports — so this file is covered by the JVM
 * gate. The ViewModel owns one instance and persists it on every
 * navigation; MainActivity restores it at launch.
 */
data class NavigationStack(val paths: List<String> = emptyList()) {

    /** The directory on top of the stack, or null when empty. */
    val current: String? get() = paths.lastOrNull()

    /** True when Back has somewhere to go (more than one entry). */
    val canGoBack: Boolean get() = paths.size > 1

    /**
     * Pushes [path], unless it is already on top (a reload / re-entry of
     * the same directory must not grow the stack).
     */
    fun push(path: String): NavigationStack =
        if (path == current) this else copy(paths = paths + path)

    /** Pops the top entry; a one-entry stack stays put. */
    fun pop(): NavigationStack =
        if (paths.size <= 1) this else copy(paths = paths.dropLast(1))

    /** Replaces the top entry (used when Back falls back to a parent). */
    fun replaceTop(path: String): NavigationStack =
        if (paths.isEmpty()) push(path)
        else copy(paths = paths.dropLast(1) + path)

    /** Key identifying this stack, upstream-style: entries joined with `#`. */
    fun buildKey(): String = paths.joinToString("#")

    /** Versioned serial form for persistence. */
    fun serialize(): String =
        (listOf(SERIAL_VERSION) + paths.size.toString() + paths)
            .joinToString("\n")

    companion object {
        private const val SERIAL_VERSION = "FMNAV1"

        /** Inverse of [serialize]; null on a bad version or malformed input. */
        fun deserialize(raw: String?): NavigationStack? {
            if (raw.isNullOrEmpty()) return null
            val lines = raw.split("\n")
            if (lines.size < 2 || lines[0] != SERIAL_VERSION) return null
            val count = lines[1].toIntOrNull() ?: return null
            if (count < 0 || lines.size - 2 < count) return null
            return NavigationStack(lines.drop(2).take(count))
        }
    }
}
