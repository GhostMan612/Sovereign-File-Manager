package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure-JVM tests: capability bitflags + predicates ported from AnExplorer
 * `model/DocumentsContract.java` + `model/DocumentInfo.java`
 * (REA pass 2, worker A copy 3). No Android dependency.
 */
class FileCapabilitiesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun entry(capabilities: Int = 0, isDir: Boolean = false) =
        FileEntry("x", "/x", isDir, 0, 0, capabilities)

    @Test
    fun `flag bit positions match upstream DocumentsContract`() {
        assertEquals(1, FileCapabilities.FLAG_SUPPORTS_THUMBNAIL)
        assertEquals(1 shl 1, FileCapabilities.FLAG_SUPPORTS_WRITE)
        assertEquals(1 shl 2, FileCapabilities.FLAG_SUPPORTS_DELETE)
        assertEquals(1 shl 3, FileCapabilities.FLAG_DIR_SUPPORTS_CREATE)
        assertEquals(1 shl 6, FileCapabilities.FLAG_SUPPORTS_RENAME)
        assertEquals(1 shl 7, FileCapabilities.FLAG_SUPPORTS_COPY)
        assertEquals(1 shl 8, FileCapabilities.FLAG_SUPPORTS_MOVE)
        assertEquals(1 shl 9, FileCapabilities.FLAG_VIRTUAL_DOCUMENT)
        assertEquals(1 shl 10, FileCapabilities.FLAG_SUPPORTS_REMOVE)
        assertEquals(1 shl 15, FileCapabilities.FLAG_ARCHIVE)
        assertEquals(1 shl 16, FileCapabilities.FLAG_PARTIAL)
        assertEquals(1 shl 18, FileCapabilities.FLAG_SUPPORTS_EDIT)
        assertEquals(1 shl 19, FileCapabilities.FLAG_SUPPORTS_ARCHIVE)
        assertEquals(1 shl 20, FileCapabilities.FLAG_SUPPORTS_BOOKMARK)
    }

    @Test
    fun `predicates read their own flag and no other`() {
        val e = entry(
            FileCapabilities.FLAG_SUPPORTS_DELETE or
                FileCapabilities.FLAG_SUPPORTS_RENAME,
        )
        assertTrue(e.isDeleteSupported)
        assertTrue(e.isRenameSupported)
        assertFalse(e.isMoveSupported)
        assertFalse(e.isCopySupported)
        assertFalse(e.isBookmarkSupported)
        assertFalse(e.isArchive)
        assertFalse(e.isVirtualDocument)
    }

    @Test
    fun `default capabilities are zero and every predicate is false`() {
        val e = FileEntry("plain.txt", "/plain.txt", false, 10, 1000)
        assertEquals(0, e.capabilities)
        assertFalse(e.isDeleteSupported)
        assertFalse(e.isMoveSupported)
        assertFalse(e.isCopySupported)
        assertFalse(e.isRenameSupported)
        assertFalse(e.isArchiveSupported)
        assertFalse(e.isBookmarkSupported)
        assertFalse(e.isWriteSupported)
        assertFalse(e.isArchive)
        assertFalse(e.isPartial)
        assertFalse(e.isVirtualDocument)
        assertFalse(e.isContainer)
    }

    @Test
    fun `isWriteSupported tests EDIT not WRITE upstream quirk preserved`() {
        val writeOnly = entry(FileCapabilities.FLAG_SUPPORTS_WRITE)
        assertFalse(writeOnly.isWriteSupported)
        val editOnly = entry(FileCapabilities.FLAG_SUPPORTS_EDIT)
        assertTrue(editOnly.isWriteSupported)
    }

    @Test
    fun `isContainer is true for directories and archives only`() {
        assertTrue(entry(isDir = true).isContainer)
        assertTrue(entry(FileCapabilities.FLAG_ARCHIVE).isContainer)
        assertFalse(entry().isContainer)
        assertFalse(entry(FileCapabilities.FLAG_PARTIAL).isContainer)
    }

    @Test
    fun `local file capabilities cover delete copy move rename edit`() {
        val flags = localCapabilities(isDirectory = false)
        val e = entry(flags)
        assertTrue(e.isDeleteSupported)
        assertTrue(e.isCopySupported)
        assertTrue(e.isMoveSupported)
        assertTrue(e.isRenameSupported)
        assertTrue(e.isWriteSupported)
        assertFalse(e.isCreateSupported)
        assertFalse(e.isBookmarkSupported)
        assertFalse(e.isArchive)
        assertFalse(e.isVirtualDocument)
        assertFalse(e.isPartial)
    }

    @Test
    fun `local directory capabilities add create and bookmark`() {
        val e = entry(localCapabilities(isDirectory = true), isDir = true)
        assertTrue(e.isDeleteSupported)
        assertTrue(e.isCopySupported)
        assertTrue(e.isMoveSupported)
        assertTrue(e.isRenameSupported)
        assertTrue(e.isCreateSupported)
        assertTrue(e.isBookmarkSupported)
    }

    @Test
    fun `toEntry wires local capabilities for files and directories`() {
        val dir = temp.newFolder("capdir")
        val file = File(dir, "a.txt").apply { createNewFile() }
        val dirEntry = FileRepository.toEntry(dir)
        val fileEntry = FileRepository.toEntry(file)
        assertTrue(dirEntry.isCreateSupported)
        assertTrue(dirEntry.isBookmarkSupported)
        assertTrue(dirEntry.isDeleteSupported)
        assertTrue(fileEntry.isDeleteSupported)
        assertTrue(fileEntry.isRenameSupported)
        assertFalse(fileEntry.isCreateSupported)
        assertFalse(fileEntry.isBookmarkSupported)
    }
}
