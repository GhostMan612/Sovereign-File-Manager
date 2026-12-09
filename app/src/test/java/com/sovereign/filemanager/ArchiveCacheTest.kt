package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: ArchiveCache LRU + staleness invalidation (WO-004). */
class ArchiveCacheTest {

    private fun makeZip(dir: File, name: String, content: String): File {
        val zip = File(dir, name)
        writeZip(zip, "f.txt" to content)
        return zip
    }

    @Test
    fun `same file returns the same open archive`() {
        val dir = tempDir("cache-same")
        val zip = makeZip(dir, "a.zip", "one")
        ArchiveCache().use { cache ->
            val first = cache.getOrOpen(zip)
            val second = cache.getOrOpen(zip)
            assertSame(first, second)
            assertFalse(first.isClosed)
            assertEquals(1, cache.size())
        }
    }

    @Test
    fun `changed file re-opens and closes the stale archive`() {
        val dir = tempDir("cache-stale")
        val zip = makeZip(dir, "a.zip", "one")
        ArchiveCache().use { cache ->
            val first = cache.getOrOpen(zip)
            // Rewrite with different content AND a bumped mtime so both
            // halves of the staleness key move.
            writeZip(zip, "f.txt" to "a much longer second version")
            zip.setLastModified(System.currentTimeMillis() + 5000)
            val second = cache.getOrOpen(zip)
            assertNotSame(first, second)
            assertTrue(first.isClosed)
            assertFalse(second.isClosed)
            assertEquals("a much longer second version",
                second.openEntry("f.txt")!!.readBytes().toString(Charsets.UTF_8))
        }
    }

    @Test
    fun `unchanged file is not re-opened`() {
        val dir = tempDir("cache-unchanged")
        val zip = makeZip(dir, "a.zip", "one")
        var opens = 0
        val cache = ArchiveCache(openArchive = { f -> opens++; ZipArchive.open(f) })
        cache.use {
            it.getOrOpen(zip)
            it.getOrOpen(zip)
            assertEquals(1, opens)
        }
    }

    @Test
    fun `LRU eviction closes the eldest archive`() {
        val dir = tempDir("cache-lru")
        val a = makeZip(dir, "a.zip", "a")
        val b = makeZip(dir, "b.zip", "b")
        val c = makeZip(dir, "c.zip", "c")
        ArchiveCache(maxArchives = 2).use { cache ->
            val firstA = cache.getOrOpen(a)
            cache.getOrOpen(b)
            assertEquals(2, cache.size())
            // Opening a third evicts the least-recently-used (a).
            cache.getOrOpen(c)
            assertEquals(2, cache.size())
            assertTrue(firstA.isClosed)
            assertFalse(cache.contains(a))
            assertTrue(cache.contains(b))
            assertTrue(cache.contains(c))
        }
    }

    @Test
    fun `access refreshes LRU order`() {
        val dir = tempDir("cache-lru-access")
        val a = makeZip(dir, "a.zip", "a")
        val b = makeZip(dir, "b.zip", "b")
        val c = makeZip(dir, "c.zip", "c")
        ArchiveCache(maxArchives = 2).use { cache ->
            cache.getOrOpen(a)
            val firstB = cache.getOrOpen(b)
            cache.getOrOpen(a) // touch a: now b is least-recently-used
            cache.getOrOpen(c) // evicts b, not a
            assertTrue(firstB.isClosed)
            assertTrue(cache.contains(a))
            assertFalse(cache.contains(b))
        }
    }

    @Test
    fun `closeArchive drops and closes one entry`() {
        val dir = tempDir("cache-close-one")
        val zip = makeZip(dir, "a.zip", "one")
        ArchiveCache().use { cache ->
            val archive = cache.getOrOpen(zip)
            cache.closeArchive(zip)
            assertTrue(archive.isClosed)
            assertEquals(0, cache.size())
            cache.closeArchive(zip) // no-op on a missing entry
        }
    }

    @Test
    fun `close empties the cache`() {
        val dir = tempDir("cache-close-all")
        val zip = makeZip(dir, "a.zip", "one")
        val cache = ArchiveCache()
        val archive = cache.getOrOpen(zip)
        cache.close()
        assertTrue(archive.isClosed)
        assertEquals(0, cache.size())
    }
}
