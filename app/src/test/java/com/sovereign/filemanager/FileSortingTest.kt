package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure-JVM tests: sorting (directories first) and name filtering. */
class FileSortingTest {

    private fun entry(
        name: String,
        isDir: Boolean = false,
        size: Long = 0,
        modified: Long = 0,
    ) = FileEntry(name, "/$name", isDir, size, modified)

    @Test
    fun `directories sort before files regardless of order`() {
        val entries = listOf(
            entry("zebra.txt"),
            entry("alpha", isDir = true),
            entry("apple.txt"),
        )
        val sorted = entries.sortedByOrder(SortOrder.NAME_ASC)
        assertEquals(listOf("alpha", "apple.txt", "zebra.txt"), sorted.map { it.name })
    }

    @Test
    fun `name sort is case-insensitive`() {
        val entries = listOf(entry("banana.txt"), entry("Apple.txt"), entry("cherry.txt"))
        assertEquals(
            listOf("Apple.txt", "banana.txt", "cherry.txt"),
            entries.sortedByOrder(SortOrder.NAME_ASC).map { it.name },
        )
        assertEquals(
            listOf("cherry.txt", "banana.txt", "Apple.txt"),
            entries.sortedByOrder(SortOrder.NAME_DESC).map { it.name },
        )
    }

    @Test
    fun `size sort orders by bytes`() {
        val entries = listOf(
            entry("big.bin", size = 300),
            entry("small.bin", size = 10),
            entry("mid.bin", size = 100),
        )
        assertEquals(
            listOf("small.bin", "mid.bin", "big.bin"),
            entries.sortedByOrder(SortOrder.SIZE_ASC).map { it.name },
        )
        assertEquals(
            listOf("big.bin", "mid.bin", "small.bin"),
            entries.sortedByOrder(SortOrder.SIZE_DESC).map { it.name },
        )
    }

    @Test
    fun `date sort orders by modified time`() {
        val entries = listOf(
            entry("old.txt", modified = 1000),
            entry("new.txt", modified = 3000),
            entry("mid.txt", modified = 2000),
        )
        assertEquals(
            listOf("new.txt", "mid.txt", "old.txt"),
            entries.sortedByOrder(SortOrder.DATE_NEWEST).map { it.name },
        )
        assertEquals(
            listOf("old.txt", "mid.txt", "new.txt"),
            entries.sortedByOrder(SortOrder.DATE_OLDEST).map { it.name },
        )
    }

    @Test
    fun `filter matches name case-insensitively`() {
        val entries = listOf(
            entry("Vacation.jpg"),
            entry("vacation-notes.txt"),
            entry("work.pdf"),
        )
        assertEquals(
            listOf("Vacation.jpg", "vacation-notes.txt"),
            entries.filterByQuery("VACATION").map { it.name },
        )
    }

    @Test
    fun `blank query returns everything`() {
        val entries = listOf(entry("a.txt"), entry("b.txt"))
        assertEquals(entries, entries.filterByQuery("   "))
        assertEquals(entries, entries.filterByQuery(""))
    }

    @Test
    fun `filter with no match returns empty`() {
        val entries = listOf(entry("a.txt"))
        assertEquals(emptyList<FileEntry>(), entries.filterByQuery("zzz"))
    }
}
