package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: FileEntry model, formatFileSize, path helpers. */
class FileEntryTest {

    @Test
    fun `formatFileSize bytes`() {
        assertEquals("0 B", formatFileSize(0))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("1023 B", formatFileSize(1023))
    }

    @Test
    fun `formatFileSize kilobytes with one decimal`() {
        assertEquals("1 KB", formatFileSize(1024))
        assertEquals("1.5 KB", formatFileSize(1536))
    }

    @Test
    fun `formatFileSize megabytes gigabytes terabytes`() {
        assertEquals("1 MB", formatFileSize(1024L * 1024))
        assertEquals("2.5 MB", formatFileSize((2.5 * 1024 * 1024).toLong()))
        assertEquals("1 GB", formatFileSize(1024L * 1024 * 1024))
        assertEquals("1 TB", formatFileSize(1024L * 1024 * 1024 * 1024))
    }

    @Test
    fun `formatFileSize rejects negative`() {
        assertThrows(IllegalArgumentException::class.java) { formatFileSize(-1) }
    }

    @Test
    fun `extension is lowercase without dot`() {
        assertEquals("txt", FileEntry("notes.TXT", "/notes.TXT", false, 0, 0).extension)
        assertEquals("gz", FileEntry("archive.tar.gz", "/archive.tar.gz", false, 0, 0).extension)
        assertEquals("", FileEntry("README", "/README", false, 0, 0).extension)
        assertEquals("", FileEntry(".gitignore", "/.gitignore", false, 0, 0).extension)
        assertEquals("", FileEntry("docs", "/docs", true, 0, 0).extension)
    }

    @Test
    fun `isHidden detects dot-files and dot-dirs`() {
        assertTrue(FileEntry(".Sovereign_GGUFs", "/.Sovereign_GGUFs", true, 0, 0).isHidden)
        assertTrue(FileEntry(".nomedia", "/.nomedia", false, 0, 0).isHidden)
        assertFalse(FileEntry("photos", "/photos", true, 0, 0).isHidden)
    }

    @Test
    fun `parentPathOf`() {
        assertEquals("/a", parentPathOf("/a/b"))
        assertEquals("/", parentPathOf("/a"))
        assertNull(parentPathOf("/"))
        assertEquals("/a", parentPathOf("/a/b/"))
        assertNull(parentPathOf("relative"))
    }

    @Test
    fun `childPathOf joins with one slash`() {
        assertEquals("/a/b", childPathOf("/a", "b"))
        assertEquals("/a/b", childPathOf("/a/", "b"))
        assertEquals("/b", childPathOf("/", "b"))
    }

    @Test
    fun `isPathWithin is not a prefix match`() {
        assertTrue(isPathWithin("/a/b", "/a"))
        assertTrue(isPathWithin("/a", "/a"))
        assertFalse(isPathWithin("/ab", "/a"))
        assertFalse(isPathWithin("/b", "/a"))
        assertTrue(isPathWithin("/a/b/c", "/"))
    }

    @Test
    fun `isArchive is zip files only`() {
        // WO-004: ZIP-only by design; extension-based so SAF listings match too.
        assertTrue(FileEntry("photos.zip", "/photos.zip", false, 0, 0).isArchive)
        assertTrue(FileEntry("photos.ZIP", "/photos.ZIP", false, 0, 0).isArchive)
        assertFalse(FileEntry("photos.zip", "/photos.zip", true, 0, 0).isArchive)
        assertFalse(FileEntry("archive.tar.gz", "/archive.tar.gz", false, 0, 0).isArchive)
        assertFalse(FileEntry("notes.txt", "/notes.txt", false, 0, 0).isArchive)
        assertFalse(FileEntry("zip", "/zip", false, 0, 0).isArchive)
    }
}
