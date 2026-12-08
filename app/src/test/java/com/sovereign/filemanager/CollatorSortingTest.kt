package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests: locale Collator + dirs-first name comparator ported from
 * AnExplorer `model/DocumentInfo.java` + `cursor/SortingCursorWrapper.java`
 * (REA pass 2, worker A copy 2). No Android dependency.
 */
class CollatorSortingTest {

    private fun entry(
        name: String,
        isDir: Boolean = false,
        size: Long = 0,
        modified: Long = 0,
    ) = FileEntry(name, "/$name", isDir, size, modified)

    @Test
    fun `directory prefix sorts a dir before files even when its name is later`() {
        val entries = listOf(
            entry("apple.txt"),
            entry("zebra", isDir = true),
        )
        assertEquals(
            listOf("zebra", "apple.txt"),
            entries.sortedByOrder(SortOrder.NAME_ASC).map { it.name },
        )
        // And the comparator itself is dirs-first, not just the partition:
        assertTrue(compareNamesNullable("\u0001zebra", "apple.txt") < 0)
    }

    @Test
    fun `collator at SECONDARY strength is case-insensitive`() {
        assertEquals(0, compareNamesNullable("Apple", "apple"))
        assertEquals(0, compareNamesNullable("BANANA", "banana"))
        val entries = listOf(entry("banana.txt"), entry("Apple.txt"), entry("cherry.txt"))
        assertEquals(
            listOf("Apple.txt", "banana.txt", "cherry.txt"),
            entries.sortedByOrder(SortOrder.NAME_ASC).map { it.name },
        )
    }

    @Test
    fun `collator at SECONDARY strength still distinguishes accents`() {
        assertNotEquals(0, compareNamesNullable("cafe", "caf\u00e9"))
    }

    @Test
    fun `comparator is null and empty tolerant`() {
        assertEquals(0, compareNamesNullable(null, null))
        assertEquals(0, compareNamesNullable("", ""))
        assertEquals(0, compareNamesNullable(null, ""))
        assertTrue(compareNamesNullable(null, "a") < 0)
        assertTrue(compareNamesNullable("", "a") < 0)
        assertTrue(compareNamesNullable("a", null) > 0)
        assertTrue(compareNamesNullable("a", "") > 0)
    }

    @Test
    fun `name descending reverses but keeps directories first`() {
        val entries = listOf(
            entry("apple.txt"),
            entry("zebra", isDir = true),
            entry("mango.txt"),
            entry("alpha", isDir = true),
        )
        assertEquals(
            listOf("zebra", "alpha", "mango.txt", "apple.txt"),
            entries.sortedByOrder(SortOrder.NAME_DESC).map { it.name },
        )
    }

    @Test
    fun `size and date direction stays explicit and dirs stay first`() {
        // Upstream hardcodes size/date descending; ours does not — both
        // directions work, with directories first either way.
        val entries = listOf(
            entry("big.bin", size = 300, modified = 1000),
            entry("tiny", isDir = true, size = 0, modified = 500),
            entry("small.bin", size = 10, modified = 3000),
        )
        assertEquals(
            listOf("tiny", "small.bin", "big.bin"),
            entries.sortedByOrder(SortOrder.SIZE_ASC).map { it.name },
        )
        assertEquals(
            listOf("tiny", "big.bin", "small.bin"),
            entries.sortedByOrder(SortOrder.SIZE_DESC).map { it.name },
        )
        assertEquals(
            listOf("tiny", "big.bin", "small.bin"),
            entries.sortedByOrder(SortOrder.DATE_OLDEST).map { it.name },
        )
        assertEquals(
            listOf("tiny", "small.bin", "big.bin"),
            entries.sortedByOrder(SortOrder.DATE_NEWEST).map { it.name },
        )
    }
}
