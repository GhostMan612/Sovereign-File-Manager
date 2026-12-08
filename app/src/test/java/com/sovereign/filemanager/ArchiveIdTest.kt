package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: delimiter-joined archive ids (WO-004). */
class ArchiveIdTest {

    @Test
    fun `archiveIdOf joins archive path and entry path`() {
        val id = archiveIdOf("/storage/emulated/0/photos.zip", "a/b.txt")
        assertEquals("/storage/emulated/0/photos.zip\u0000a/b.txt", id)
        assertTrue(isArchiveId(id))
    }

    @Test
    fun `archive root id has no delimiter`() {
        val id = archiveIdOf("/storage/emulated/0/photos.zip", "")
        assertEquals("/storage/emulated/0/photos.zip", id)
        assertFalse(isArchiveId(id))
        assertNull(parseArchiveId(id))
    }

    @Test
    fun `parseArchiveId round-trips`() {
        val parsed = parseArchiveId(archiveIdOf("/a/b.zip", "x/y/z.txt"))!!
        assertEquals("/a/b.zip", parsed.archivePath)
        assertEquals("x/y/z.txt", parsed.entryPath)
    }

    @Test
    fun `parseArchiveId splits on the first delimiter`() {
        // Entry paths never contain the delimiter (enforced by archiveIdOf),
        // so the first split is the only split.
        val parsed = parseArchiveId("/a/b.zip\u0000x")!!
        assertEquals("/a/b.zip", parsed.archivePath)
        assertEquals("x", parsed.entryPath)
    }

    @Test
    fun `archiveIdOf rejects delimiter in either half`() {
        assertThrows(IllegalArgumentException::class.java) {
            archiveIdOf("/a/b\u0000c.zip", "x")
        }
        assertThrows(IllegalArgumentException::class.java) {
            archiveIdOf("/a/b.zip", "x\u0000y")
        }
    }

    @Test
    fun `isArchiveId false for plain paths`() {
        assertFalse(isArchiveId("/storage/emulated/0/photos.zip"))
        assertFalse(isArchiveId(""))
    }
}
