package com.sovereign.filemanager

/**
 * Recents window (pure JVM, no Android imports — unit-tested in the JVM
 * gate). The WO-003 recents foundation: which entries count as "recent".
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), REA pass 2 §3.4 (REUSABLE CODE):
 * `app/src/main/java/dev/dworks/apps/anexplorer/provider/RecentsProvider.java`
 * (Copyright (C) 2014 Hari Krishna Dulipudi / Copyright (C) 2013 The
 * Android Open Source Project, Apache-2.0).
 *
 * The verified upstream rule is a TIME window, not a count:
 * `MAX_HISTORY_IN_MILLIS = 45 * DateUtils.DAY_IN_MILLIS` — recents are
 * pruned by a 45-day cutoff. Upstream applies it twice: the recents query
 * keeps rows with `TIMESTAMP > now - MAX_HISTORY`, and inserting a recent
 * deletes rows with `TIMESTAMP < now - MAX_HISTORY`.
 *
 * Deliberately NOT implemented: the "64 most recent" cap mentioned in
 * the base-class javadoc. That cap was NOT verified in `RecentsProvider`
 * (no `64` appears anywhere in the file — REA pass 2 §3.4), so it is
 * treated as unconfirmed and left out. If a count cap is ever wanted it
 * is a separate, explicit decision.
 *
 * Also NOT ported: the SQLite `recent` / `state` / `resume` tables and
 * the `ContentProvider` itself (Android-only; the WO-003 storage
 * decision — Room vs DataStore vs a provider — is still open). This
 * module is only the window rule, so the future store can reuse it
 * without depending on the provider shape.
 *
 * Boundary note: pruning follows the upstream QUERY rule (strictly
 * greater than the cutoff). Upstream's insert-time delete uses strictly
 * less than the cutoff, so a row exactly at the cutoff survives the
 * delete but is excluded by the query — the query rule wins here, and
 * the boundary is covered by tests.
 */
object Recents {

    /** 45 days, in days. */
    const val MAX_AGE_DAYS: Long = 45

    /** 45 days, in milliseconds — upstream `MAX_HISTORY_IN_MILLIS`. */
    const val MAX_AGE_MILLIS: Long = MAX_AGE_DAYS * 24L * 60L * 60L * 1000L

    /** Cutoff instant: anything at or before this is not recent. */
    fun cutoffEpochMs(nowEpochMs: Long): Long = nowEpochMs - MAX_AGE_MILLIS

    /** True when [timestampEpochMs] is strictly newer than the cutoff. */
    fun isWithinWindow(timestampEpochMs: Long, nowEpochMs: Long): Boolean =
        timestampEpochMs > cutoffEpochMs(nowEpochMs)

    /** Keeps only the entries inside the 45-day window, in original order. */
    fun prune(entries: List<RecentEntry>, nowEpochMs: Long): List<RecentEntry> {
        val cutoff = cutoffEpochMs(nowEpochMs)
        return entries.filter { it.timestampEpochMs > cutoff }
    }
}

/** One recent entry: an opaque key plus the instant it was last opened. */
data class RecentEntry(
    val key: String,
    val timestampEpochMs: Long,
)
