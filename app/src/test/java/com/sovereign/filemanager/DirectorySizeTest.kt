package com.sovereign.filemanager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure-JVM tests: recursive directory size (AnExplorer Utils.getDirectorySize). */
class DirectorySizeTest {

    @Test
    fun `single file returns its length`() {
        val dir = createTempDir("dsize")
        try {
            val file = File(dir, "a.txt").apply { writeText("hello") }
            assertEquals(5L, directorySize(file))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `empty directory is zero`() {
        val dir = createTempDir("dsize")
        try {
            assertEquals(0L, directorySize(dir))
            val empty = File(dir, "empty").apply { mkdir() }
            assertEquals(0L, directorySize(empty))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `nested tree sums all files`() {
        val dir = createTempDir("dsize")
        try {
            File(dir, "a.txt").writeText("hello") // 5
            File(dir, "sub").mkdir()
            File(dir, "sub/b.bin").writeBytes(ByteArray(100)) // 100
            File(dir, "sub/deep").mkdir()
            File(dir, "sub/deep/c.txt").writeText("1234567") // 7
            File(dir, "sub/d.txt").writeText("") // 0
            assertEquals(112L, directorySize(dir))
            assertEquals(107L, directorySize(File(dir, "sub")))
            assertEquals(7L, directorySize(File(dir, "sub/deep")))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `missing file is zero like upstream length`() {
        val missing = File(createTempDir("dsize"), "nope.txt")
        assertEquals(0L, directorySize(missing))
    }

    @Test
    fun `shouldStop aborts the walk with null`() {
        val dir = createTempDir("dsize")
        try {
            File(dir, "a.txt").writeText("hello")
            File(dir, "sub").mkdir()
            File(dir, "sub/b.txt").writeText("world")
            assertNull(directorySize(dir) { true })
            // Stopping after the first child still aborts: the hook is
            // consulted before every child.
            var calls = 0
            assertNull(directorySize(dir) { ++calls > 1 })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `shouldStop never set computes the full total`() {
        val dir = createTempDir("dsize")
        try {
            File(dir, "a.txt").writeText("hello")
            assertEquals(5L, directorySize(dir) { false })
        } finally {
            dir.deleteRecursively()
        }
    }
}
