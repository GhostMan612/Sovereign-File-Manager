package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: ArchiveExtractor two-pass extraction (WO-004). */
class ArchiveExtractorTest {

    @Test
    fun `extracts a good zip with nested and implicit dirs`() {
        val dir = tempDir("extract-good")
        val zip = File(dir, "photos.zip")
        writeZip(zip, "a/b/c.txt" to "deep", "top.txt" to "top")
        val dest = File(dir, "out")
        val result = ArchiveExtractor.extractArchive(zip, dest)
        assertTrue(result is FileOpResult.Success)
        assertEquals("deep", File(dest, "a/b/c.txt").readText())
        assertEquals("top", File(dest, "top.txt").readText())
        assertTrue(File(dest, "a/b").isDirectory)
    }

    @Test
    fun `dot-dot entry fails the whole extraction and writes nothing`() {
        val dir = tempDir("extract-slip")
        val zip = File(dir, "evil.zip")
        writeZip(zip, "good.txt" to "good", "../evil.txt" to "evil")
        val dest = File(dir, "out")
        val result = ArchiveExtractor.extractArchive(zip, dest)
        assertTrue(result is FileOpResult.Failure)
        assertTrue((result as FileOpResult.Failure).reason.contains("../evil.txt"))
        // Pass 1 validates everything first: nothing was written at all.
        assertFalse(dest.exists())
        assertFalse(File(dir, "evil.txt").exists())
    }

    @Test
    fun `absolute entry fails the whole extraction and writes nothing`() {
        val dir = tempDir("extract-abs")
        val zip = File(dir, "evil.zip")
        writeZip(zip, "good.txt" to "good", "/tmp/evil-absolute.txt" to "evil")
        val dest = File(dir, "out")
        val result = ArchiveExtractor.extractArchive(zip, dest)
        assertTrue(result is FileOpResult.Failure)
        assertFalse(dest.exists())
        assertFalse(File("/tmp/evil-absolute.txt").exists())
    }

    @Test
    fun `existing destination file is refused`() {
        val dir = tempDir("extract-collision")
        val zip = File(dir, "a.zip")
        writeZip(zip, "f.txt" to "new")
        val dest = File(dir, "out")
        dest.mkdirs()
        File(dest, "f.txt").writeText("old")
        val result = ArchiveExtractor.extractArchive(zip, dest)
        assertTrue(result is FileOpResult.Failure)
        assertEquals("old", File(dest, "f.txt").readText())
    }

    @Test
    fun `destination that is a file is refused`() {
        val dir = tempDir("extract-dest-file")
        val zip = File(dir, "a.zip")
        writeZip(zip, "f.txt" to "x")
        val dest = File(dir, "out")
        dest.writeText("i am a file")
        val result = ArchiveExtractor.extractArchive(zip, dest)
        assertTrue(result is FileOpResult.Failure)
    }

    @Test
    fun `missing archive file fails`() {
        val dir = tempDir("extract-missing")
        val result = ArchiveExtractor.extractArchive(File(dir, "nope.zip"), File(dir, "out"))
        assertTrue(result is FileOpResult.Failure)
    }

    @Test
    fun `corrupt archive fails`() {
        val dir = tempDir("extract-corrupt")
        val zip = File(dir, "a.zip")
        zip.writeText("not a zip")
        val result = ArchiveExtractor.extractArchive(zip, File(dir, "out"))
        assertTrue(result is FileOpResult.Failure)
    }
}
