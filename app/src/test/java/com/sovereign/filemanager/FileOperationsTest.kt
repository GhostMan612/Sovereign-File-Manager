package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure-JVM tests: rename / copy / move / delete over real temp directories.
 * These exercise [FileOperations] and [FileRepository.listLocalDirectory]
 * with no Android dependency.
 */
class FileOperationsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun file(name: String, content: String = "data"): File =
        temp.newFile(name).apply { writeText(content) }

    @Test
    fun `rename succeeds and keeps content`() {
        val f = file("old.txt", "hello")
        assertEquals(FileOpResult.Success, renameEntry(f, "new.txt"))
        assertFalse(File(f.parentFile, "old.txt").exists())
        assertEquals("hello", File(f.parentFile, "new.txt").readText())
    }

    @Test
    fun `rename to unchanged name is a no-op success`() {
        val f = file("same.txt")
        assertEquals(FileOpResult.Success, renameEntry(f, "same.txt"))
        assertTrue(f.exists())
    }

    @Test
    fun `rename rejects blank slash and existing names`() {
        val f = file("a.txt")
        file("b.txt")
        assertTrue(renameEntry(f, "") is FileOpResult.Failure)
        assertTrue(renameEntry(f, "  ") is FileOpResult.Failure)
        assertTrue(renameEntry(f, "x/y.txt") is FileOpResult.Failure)
        assertTrue(renameEntry(f, "b.txt") is FileOpResult.Failure)
        assertTrue(f.exists())
    }

    @Test
    fun `rename of missing file fails`() {
        assertTrue(
            renameEntry(File(temp.root, "ghost.txt"), "new.txt") is FileOpResult.Failure,
        )
    }

    @Test
    fun `delete removes a file and a directory tree`() {
        val dir = temp.newFolder("tree").apply {
            File(this, "inner.txt").writeText("x")
            File(this, "sub").mkdir()
            File(this, "sub/deep.txt").writeText("y")
        }
        assertEquals(FileOpResult.Success, deleteEntry(dir))
        assertFalse(dir.exists())
        val f = file("gone.txt")
        assertEquals(FileOpResult.Success, deleteEntry(f))
        assertFalse(f.exists())
    }

    @Test
    fun `delete of missing file is a no-op success`() {
        assertEquals(
            FileOpResult.Success,
            deleteEntry(File(temp.root, "ghost.txt")),
        )
    }

    @Test
    fun `copy duplicates a file into another directory`() {
        val src = file("src.txt", "copy-me")
        val destDir = temp.newFolder("dest")
        assertEquals(FileOpResult.Success, copyEntry(src, destDir))
        assertEquals("copy-me", File(destDir, "src.txt").readText())
        assertTrue(src.exists()) // copy leaves the original
    }

    @Test
    fun `copy refuses when the destination entry exists`() {
        val src = file("dup.txt", "one")
        val destDir = temp.newFolder("dest2")
        File(destDir, "dup.txt").writeText("two")
        assertTrue(copyEntry(src, destDir) is FileOpResult.Failure)
        assertEquals("two", File(destDir, "dup.txt").readText())
    }

    @Test
    fun `copy refuses a directory into itself`() {
        val dir = temp.newFolder("self")
        assertTrue(copyEntry(dir, dir) is FileOpResult.Failure)
        val child = File(dir, "child").apply { mkdir() }
        assertTrue(copyEntry(dir, child) is FileOpResult.Failure)
    }

    @Test
    fun `move relocates a file and removes the original`() {
        val src = file("move.txt", "moved")
        val destDir = temp.newFolder("dest3")
        assertEquals(FileOpResult.Success, moveEntry(src, destDir))
        assertFalse(src.exists())
        assertEquals("moved", File(destDir, "move.txt").readText())
    }

    @Test
    fun `move refuses a directory into its own descendant`() {
        val dir = temp.newFolder("parent")
        val child = File(dir, "child").apply { mkdir() }
        assertTrue(moveEntry(dir, child) is FileOpResult.Failure)
        assertTrue(dir.exists())
    }

    @Test
    fun `listLocalDirectory sorts dirs first then name`() {
        temp.newFile("z.txt")
        temp.newFile("a.txt")
        temp.newFolder("m-dir")
        val names = FileRepository.listLocalDirectory(temp.root).map { it.name }
        assertEquals(listOf("m-dir", "a.txt", "z.txt"), names)
    }

    @Test
    fun `listLocalDirectory of a file or missing dir is empty`() {
        assertEquals(emptyList<FileEntry>(), FileRepository.listLocalDirectory(file("f.txt")))
        assertEquals(
            emptyList<FileEntry>(),
            FileRepository.listLocalDirectory(File(temp.root, "nope")),
        )
    }

    @Test
    fun `listLocalDirectory entry carries size and modified time`() {
        val f = file("sized.txt", "12345")
        val entries = FileRepository.listLocalDirectory(temp.root)
        val found = entries.single { it.name == "sized.txt" }
        assertEquals(5L, found.sizeBytes)
        assertTrue(found.lastModifiedEpochMs > 0)
        assertFalse(found.isDirectory)
    }
}
