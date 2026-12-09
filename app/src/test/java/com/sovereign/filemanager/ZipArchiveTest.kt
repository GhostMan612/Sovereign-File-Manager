package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: ZipArchive browsing over real temp zips (WO-004). */
class ZipArchiveTest {

    @Test
    fun `listChildren at root returns files and dirs`() {
        val dir = tempDir("zip-root")
        val zip = File(dir, "a.zip")
        writeZip(zip, "b.txt" to "bee", "a/" to null, "a/c.txt" to "cee")
        ZipArchive.open(zip).use { archive ->
            val root = archive.listChildren("")
            assertEquals(listOf("a", "b.txt"), root.map { it.name })
            assertTrue(root.first { it.name == "a" }.isDirectory)
            assertFalse(root.first { it.name == "b.txt" }.isDirectory)
            assertEquals("bee", archive.openEntry("b.txt")!!.readBytes().toString(Charsets.UTF_8))
            val inner = archive.listChildren("a")
            assertEquals(listOf("c.txt"), inner.map { it.name })
            assertEquals("cee", archive.openEntry("a/c.txt")!!.readBytes().toString(Charsets.UTF_8))
        }
    }

    @Test
    fun `implicit parent dirs are synthesized`() {
        // No "a/" or "a/b/" entries in the zip at all.
        val dir = tempDir("zip-implicit")
        val zip = File(dir, "a.zip")
        writeZip(zip, "a/b/c.txt" to "deep")
        ZipArchive.open(zip).use { archive ->
            val root = archive.listChildren("")
            assertEquals(listOf("a"), root.map { it.name })
            assertTrue(root.single().isDirectory)
            assertEquals(listOf("b"), archive.listChildren("a").map { it.name })
            assertEquals(listOf("c.txt"), archive.listChildren("a/b").map { it.name })
            assertTrue(archive.contains("a"))
            assertTrue(archive.contains("a/b"))
        }
    }

    @Test
    fun `in-archive entries carry archive ids as paths`() {
        val dir = tempDir("zip-ids")
        val zip = File(dir, "a.zip")
        writeZip(zip, "a/b.txt" to "x")
        ZipArchive.open(zip).use { archive ->
            val entry = archive.listChildren("a").single()
            assertTrue(isArchiveId(entry.path))
            val parsed = parseArchiveId(entry.path)!!
            assertEquals(zip.absolutePath, parsed.archivePath)
            assertEquals("a/b.txt", parsed.entryPath)
            assertTrue(entry.isArchive.not())
        }
    }

    @Test
    fun `openEntry returns null for dirs and unknown paths`() {
        val dir = tempDir("zip-null")
        val zip = File(dir, "a.zip")
        writeZip(zip, "a/" to null, "a/b.txt" to "x")
        ZipArchive.open(zip).use { archive ->
            assertNull(archive.openEntry("a"))
            assertNull(archive.openEntry("nope.txt"))
            assertFalse(archive.contains("nope.txt"))
        }
    }

    @Test
    fun `listChildren of unknown dir is empty`() {
        val dir = tempDir("zip-unknown")
        val zip = File(dir, "a.zip")
        writeZip(zip, "a.txt" to "x")
        ZipArchive.open(zip).use { archive ->
            assertTrue(archive.listChildren("nope").isEmpty())
        }
    }

    @Test
    fun `duplicate entry names are rejected`() {
        // ZipOutputStream itself refuses duplicates, so the hostile zip
        // is built with the raw writer (no validation).
        val dir = tempDir("zip-dup")
        val zip = File(dir, "a.zip")
        writeRawZip(zip, "a.txt" to "one", "a.txt" to "two")
        assertThrows(java.io.IOException::class.java) { ZipArchive.open(zip) }
    }

    @Test
    fun `missing file throws`() {
        assertThrows(java.io.IOException::class.java) {
            ZipArchive.open(File(tempDir("zip-missing"), "nope.zip"))
        }
    }

    @Test
    fun `corrupt file throws`() {
        val dir = tempDir("zip-corrupt")
        val zip = File(dir, "a.zip")
        zip.writeText("this is not a zip")
        assertThrows(java.io.IOException::class.java) { ZipArchive.open(zip) }
    }

    @Test
    fun `reads after close throw`() {
        val dir = tempDir("zip-closed")
        val zip = File(dir, "a.zip")
        writeZip(zip, "a.txt" to "x")
        val archive = ZipArchive.open(zip)
        archive.close()
        assertTrue(archive.isClosed)
        assertThrows(IllegalStateException::class.java) { archive.listChildren("") }
    }

    @Test
    fun `empty zip lists nothing`() {
        val dir = tempDir("zip-empty")
        val zip = File(dir, "a.zip")
        writeZip(zip)
        ZipArchive.open(zip).use { archive ->
            assertTrue(archive.listChildren("").isEmpty())
            assertTrue(archive.entryPaths().isEmpty())
        }
    }
}
