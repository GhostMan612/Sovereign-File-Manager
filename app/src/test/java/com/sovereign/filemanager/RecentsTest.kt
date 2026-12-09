package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: 45-day recents window (AnExplorer RecentsProvider). */
class RecentsTest {

    private val dayMs = 24L * 60L * 60L * 1000L
    private val now = 1_800_000_000_000L // fixed instant, ~Jan 2027

    @Test
    fun `window is 45 days`() {
        assertEquals(45L, Recents.MAX_AGE_DAYS)
        assertEquals(45L * dayMs, Recents.MAX_AGE_MILLIS)
        assertEquals(now - 45L * dayMs, Recents.cutoffEpochMs(now))
    }

    @Test
    fun `isWithinWindow keeps recent entries`() {
        assertTrue(Recents.isWithinWindow(now, now))
        assertTrue(Recents.isWithinWindow(now - 1L, now))
        assertTrue(Recents.isWithinWindow(now - 44L * dayMs, now))
        assertTrue(Recents.isWithinWindow(now - 45L * dayMs + 1L, now))
        assertTrue(Recents.isWithinWindow(now + dayMs, now))
    }

    @Test
    fun `isWithinWindow drops entries at or past the cutoff`() {
        // Exactly at the cutoff: excluded (upstream query is strictly >).
        assertFalse(Recents.isWithinWindow(now - 45L * dayMs, now))
        assertFalse(Recents.isWithinWindow(now - 45L * dayMs - 1L, now))
        assertFalse(Recents.isWithinWindow(now - 46L * dayMs, now))
        assertFalse(Recents.isWithinWindow(now - 365L * dayMs, now))
    }

    @Test
    fun `prune keeps only the 45-day window in order`() {
        val entries = listOf(
            RecentEntry("old", now - 90L * dayMs),
            RecentEntry("edge-in", now - 45L * dayMs + 1L),
            RecentEntry("edge-out", now - 45L * dayMs),
            RecentEntry("new", now - dayMs),
            RecentEntry("future", now + dayMs),
        )
        assertEquals(
            listOf(
                RecentEntry("edge-in", now - 45L * dayMs + 1L),
                RecentEntry("new", now - dayMs),
                RecentEntry("future", now + dayMs),
            ),
            Recents.prune(entries, now),
        )
    }

    @Test
    fun `prune of an empty list is empty`() {
        assertEquals(emptyList<RecentEntry>(), Recents.prune(emptyList(), now))
    }

    @Test
    fun `no count cap is applied`() {
        // 100 entries all inside the window: all survive. The unconfirmed
        // "64 most recent" cap is NOT implemented.
        val entries = (0 until 100).map { RecentEntry("k$it", now - it * 1000L) }
        assertEquals(100, Recents.prune(entries, now).size)
    }
}
