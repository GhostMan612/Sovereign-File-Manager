package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure-JVM tests for the WO-003 search index ([SearchIndex]): lowercasing
 * at index time, hidden exclusion, token matching + ranking, scope and
 * filters, suggestions, md5 duplicate groups, sync/removal, rebuild, and
 * the FTS4 DDL shape. Content extraction (v2) is not built and not tested.
 */
class SearchIndexTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun entry(name: String, dir: File = temp.root, size: Long = 10L, modified: Long = 1_000L): FileEntry =
        FileEntry(name = name, path = File(dir, name).absolutePath, isDirectory = false, sizeBytes = size, lastModifiedEpochMs = modified)

    private fun dirEntry(name: String, dir: File = temp.root): FileEntry =
        FileEntry(name = name, path = File(dir, name).absolutePath, isDirectory = true, sizeBytes = 0L, lastModifiedEpochMs = 1_000L)

    private fun indexed(vararg names: String): SearchIndex =
        SearchIndex().apply { names.forEach { upsertEntry(entry(it)) } }

    @Test
    fun `md5Hex matches the known digest and streams`() {
        val f = File(temp.root, "abc.txt").apply { writeText("abc") }
        assertEquals("900150983cd24fb0d6963f7d28e17f72", md5Hex(f))
    }

    @Test
    fun `names are lowercased at index time and search is case-insensitive`() {
        val index = indexed("Vacation.JPG", "notes.TXT")
        val row = index.search("vacation").single()
        assertEquals("vacation.jpg", row.name)
        assertEquals("Vacation.JPG", row.displayName)
        assertEquals(1, index.search("VACATION").size)
        assertEquals(1, index.search("Notes").size)
    }

    @Test
    fun `hidden entries never enter the index`() {
        val index = SearchIndex()
        assertNull(index.upsertEntry(entry(".hidden.txt")))
        assertNull(index.upsertEntry(dirEntry(".git")))
        assertEquals(0, index.rowCount)
        assertTrue(index.search("hidden").isEmpty())
    }

    @Test
    fun `every query token must match and name hits rank before path hits`() {
        val index = SearchIndex()
        index.upsertEntry(entry("running-shoes.txt"))
        // Path-only hit: the file lives under a folder named "running".
        val folder = File(temp.root, "running").apply { mkdir() }
        index.upsertEntry(entry("other.txt", dir = folder))
        val hits = index.search("running")
        assertEquals(2, hits.size)
        assertEquals("running-shoes.txt", hits[0].displayName) // name hit first
        assertEquals("other.txt", hits[1].displayName) // path hit second
        assertTrue(index.search("running shoes").map { it.displayName } == listOf("running-shoes.txt"))
        assertTrue(index.search("running missing").isEmpty())
    }

    @Test
    fun `blank query returns every row in scope`() {
        val index = indexed("a.txt", "b.txt")
        assertEquals(2, index.search("").size)
        assertEquals(2, index.search("   ").size)
    }

    @Test
    fun `scope search is a subtree query not a path-prefix string match`() {
        val index = SearchIndex()
        val docs = File(temp.root, "docs").apply { mkdir() }
        val docs2 = File(temp.root, "docs2").apply { mkdir() }
        index.upsertEntry(entry("a.txt", dir = docs))
        index.upsertEntry(entry("b.txt", dir = docs2))
        val inDocs = index.search("", SearchFilter(scopePath = docs.absolutePath))
        assertEquals(listOf("a.txt"), inDocs.map { it.displayName })
        // "/docs2" must NOT match a "/docs" scope (boundary-aware).
        assertEquals(1, index.search("", SearchFilter(scopePath = docs2.absolutePath)).size)
    }

    @Test
    fun `filters combine - type kind size and date`() {
        val index = SearchIndex()
        index.upsertEntry(entry("photo.jpg", size = 5_000L, modified = 2_000L))
        index.upsertEntry(entry("movie.mp4", size = 90_000L, modified = 3_000L))
        index.upsertEntry(entry("song.mp3", size = 4_000L, modified = 4_000L))
        assertEquals(listOf("photo.jpg"), index.search("", SearchFilter(type = "image")).map { it.displayName })
        assertEquals(listOf("movie.mp4"), index.search("", SearchFilter(kind = "mp4")).map { it.displayName })
        assertEquals(
            listOf("movie.mp4"),
            index.search("", SearchFilter(minSizeBytes = 10_000L)).map { it.displayName },
        )
        assertEquals(
            listOf("photo.jpg", "song.mp3"),
            index.search("", SearchFilter(maxSizeBytes = 5_000L)).map { it.displayName },
        )
        assertEquals(
            listOf("movie.mp4", "song.mp3"),
            index.search("", SearchFilter(modifiedAfterEpochMs = 2_500L)).map { it.displayName },
        )
        assertEquals(
            listOf("movie.mp4", "photo.jpg"),
            index.search("", SearchFilter(modifiedBeforeEpochMs = 3_500L)).map { it.displayName },
        )
        assertEquals(
            listOf("song.mp3"),
            index.search("song", SearchFilter(type = "audio", minSizeBytes = 1_000L))
                .map { it.displayName },
        )
    }

    @Test
    fun `suggestions are case-insensitive prefix matches with a limit`() {
        val index = indexed("apple.txt", "apricot.txt", "application.log", "banana.txt")
        assertEquals(
            listOf("apple.txt", "application.log", "apricot.txt"),
            index.suggest("Ap"),
        )
        assertEquals(listOf("apple.txt"), index.suggest("app", limit = 1))
        assertTrue(index.suggest("").isEmpty())
        assertTrue(index.suggest("zzz").isEmpty())
    }

    @Test
    fun `duplicate detection groups by md5 only`() {
        val index = SearchIndex()
        index.upsertEntry(entry("one.txt"), md5 = "deadbeef")
        index.upsertEntry(entry("two.txt"), md5 = "deadbeef")
        index.upsertEntry(entry("three.txt"), md5 = "cafebabe")
        index.upsertEntry(entry("four.txt"), md5 = null)
        val groups = index.findDuplicates()
        assertEquals(1, groups.size)
        assertEquals(listOf("one.txt", "two.txt"), groups.single().map { it.displayName }.sorted())
    }

    @Test
    fun `upsert updates in place and remove drops rows`() {
        val index = SearchIndex()
        val first = index.upsertEntry(entry("a.txt", size = 10L))!!
        val second = index.upsertEntry(entry("a.txt", size = 20L))!!
        assertEquals(first.id, second.id)
        assertEquals(20L, second.sizeBytes)
        assertEquals(1, index.rowCount)
        assertTrue(index.remove(File(temp.root, "a.txt").absolutePath))
        assertEquals(0, index.rowCount)
        assertFalse(index.remove(File(temp.root, "a.txt").absolutePath))
    }

    @Test
    fun `removeUnder drops a subtree and nothing else`() {
        val index = SearchIndex()
        val sub = File(temp.root, "sub").apply { mkdir() }
        val sub2 = File(temp.root, "sub2").apply { mkdir() }
        index.upsertEntry(entry("a.txt", dir = sub))
        index.upsertEntry(entry("b.txt", dir = sub2))
        index.upsertEntry(entry("c.txt"))
        assertEquals(1, index.removeUnder(sub.absolutePath))
        assertEquals(2, index.rowCount)
        assertFalse(index.contains(File(sub, "a.txt").absolutePath))
        assertTrue(index.contains(File(sub2, "b.txt").absolutePath))
    }

    @Test
    fun `rebuild drops everything and re-indexes from the master rows`() {
        val index = indexed("a.txt", "b.txt")
        index.rebuild(listOf(entry("c.txt"), entry(".hidden.txt")))
        assertEquals(1, index.rowCount)
        assertEquals("c.txt", index.search("").single().displayName)
        assertTrue(index.builtAtEpochMs != null)
    }

    @Test
    fun `markStale moves a row to STALE and counts follow`() {
        val index = indexed("a.txt", "b.txt")
        assertEquals(2, index.countByState(IndexState.INDEXED))
        index.markStale(File(temp.root, "a.txt").absolutePath)
        assertEquals(1, index.countByState(IndexState.STALE))
        assertEquals(1, index.countByState(IndexState.INDEXED))
    }

    @Test
    fun `parent linkage survives indexing`() {
        val index = SearchIndex()
        val parent = index.upsertEntry(dirEntry("docs"))!!
        val child = index.upsertEntry(entry("a.txt", dir = File(temp.root, "docs")), parentId = parent.id)!!
        assertEquals(parent.id, child.parentId)
        assertEquals(0L, parent.parentId)
    }

    @Test
    fun `indexDirectory walks, skips hidden, and syncs deletions`() {
        val docs = File(temp.root, "docs").apply { mkdir() }
        File(docs, "a.txt").writeText("a")
        File(docs, "b.txt").writeText("b")
        File(docs, ".hidden.txt").writeText("h")
        File(docs, "sub").mkdir()
        File(docs, "sub/c.txt").writeText("c")
        val index = SearchIndex()
        val first = indexDirectory(docs, index)
        assertEquals(4, first.indexed) // walk entries: a + b + sub + sub/c.txt (scope root row not counted)
        assertEquals(5, index.rowCount) // + the scope-root row itself
        assertEquals(1, first.skippedHidden)
        assertEquals(0, first.removed)
        assertFalse(index.contains(File(docs, ".hidden.txt").absolutePath))
        assertTrue(index.contains(File(docs, "sub/c.txt").absolutePath))

        // Delete a file on disk and rebuild: the row is removed (sync).
        File(docs, "b.txt").delete()
        val second = indexDirectory(docs, index)
        assertEquals(1, second.removed)
        assertFalse(index.contains(File(docs, "b.txt").absolutePath))
        assertTrue(index.contains(File(docs, "a.txt").absolutePath))
    }

    @Test
    fun `upsertFile streams an md5 for small files and skips it for dirs`() {
        val f = File(temp.root, "hash.txt").apply { writeText("abc") }
        val index = SearchIndex()
        val row = index.upsertFile(f)!!
        assertEquals("900150983cd24fb0d6963f7d28e17f72", row.md5)
        val dir = File(temp.root, "adir").apply { mkdir() }
        assertNull(index.upsertFile(dir)!!.md5)
    }

    @Test
    fun `FTS4 DDL shape - virtual table, triggers, v2 porter migration`() {
        assertTrue(SearchIndexSchema.CREATE_FTS_V1.contains("USING fts4"))
        assertTrue(SearchIndexSchema.CREATE_FTS_V1.contains("file_search_fts"))
        assertTrue(SearchIndexSchema.CREATE_FTS_V1.contains("tokenize=unicode61"))
        assertTrue(SearchIndexSchema.CREATE_FTS_V2.contains("tokenize=porter"))
        assertTrue(SearchIndexSchema.CREATE_FTS_V2.contains("content, keyword"))
        assertTrue(SearchIndexSchema.CREATE_FILES.contains("parent_id"))
        assertTrue(SearchIndexSchema.CREATE_FILES.contains("md5"))
        assertTrue(SearchIndexSchema.CREATE_FILES.contains("index_state"))
        assertTrue(SearchIndexSchema.TRIGGER_INSERT.contains("AFTER INSERT ON files"))
        assertTrue(SearchIndexSchema.TRIGGER_UPDATE.contains("AFTER UPDATE ON files"))
        assertTrue(SearchIndexSchema.TRIGGER_DELETE.contains("AFTER DELETE ON files"))
        assertTrue(SearchIndexSchema.CREATE_CONTENT.contains("file_content"))
        assertEquals(1, SearchIndexSchema.VERSION)
        assertEquals(5, SearchIndexSchema.v1Statements.size)
    }

    @Test
    fun `tokenize lowercases and splits on non-alphanumerics`() {
        assertEquals(listOf("hello", "world", "2026"), tokenize("Hello, World! 2026"))
        assertEquals(listOf("run"), searchTokens("RUN"))
        assertEquals(listOf("a", "b"), searchTokens("a A b"))
    }
}
