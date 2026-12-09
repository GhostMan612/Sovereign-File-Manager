package com.sovereign.filemanager

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Listing-time dot-prefix filter (REA pass 2, AnExplorer
 * `provider/ExternalStorageProvider.java`, `1hakr/AnExplorer` @ `e856926`,
 * Apache-2.0): with `showHidden` false, dot-prefixed entries are dropped at
 * listing time; with it true they are listed like any other entry.
 */
class FileRepositoryTest {

    private fun dirWith(vararg names: String): File {
        val dir = Files.createTempDirectory("fm-showhidden").toFile()
        for (name in names) {
            val child = File(dir, name)
            if (name.endsWith("/")) child.mkdirs() else child.writeText("x")
        }
        return dir
    }

    @Test
    fun hiddenOffByDefaultDropsDotFiles() {
        val dir = dirWith("visible.txt", ".hidden.txt", ".config/")
        val names = FileRepository.listLocalDirectory(dir).map { it.name }
        assertEquals(listOf("visible.txt"), names)
    }

    @Test
    fun hiddenOnListsDotFilesAndDotDirs() {
        val dir = dirWith("visible.txt", ".hidden.txt", ".config/")
        val names = FileRepository.listLocalDirectory(dir, showHidden = true).map { it.name }
        assertEquals(listOf(".config", ".hidden.txt", "visible.txt"), names)
    }

    @Test
    fun dotDirContentsStillListedWhenHiddenOn() {
        val dir = dirWith(".config/")
        File(File(dir, ".config"), "inner.txt").writeText("x")
        val names = FileRepository.listLocalDirectory(File(dir, ".config"), showHidden = true)
            .map { it.name }
        assertEquals(listOf("inner.txt"), names)
    }

    @Test
    fun nonDirectoryReturnsEmptyRegardlessOfFlag() {
        val file = Files.createTempFile("fm-showhidden-file", ".txt").toFile()
        assertTrue(FileRepository.listLocalDirectory(file).isEmpty())
        assertTrue(FileRepository.listLocalDirectory(file, showHidden = true).isEmpty())
    }

    @Test
    fun missingDirectoryReturnsEmptyRegardlessOfFlag() {
        val missing = File("/definitely/not/a/real/dir-7f3a")
        assertTrue(FileRepository.listLocalDirectory(missing).isEmpty())
        assertTrue(FileRepository.listLocalDirectory(missing, showHidden = true).isEmpty())
    }

    @Test
    fun sortOrderStillAppliesWithHiddenOn() {
        val dir = dirWith("b.txt", "a.txt", ".z.txt")
        val names = FileRepository.listLocalDirectory(
            dir, SortOrder.NAME_DESC, showHidden = true,
        ).map { it.name }
        assertEquals(listOf("b.txt", "a.txt", ".z.txt"), names)
    }
}
