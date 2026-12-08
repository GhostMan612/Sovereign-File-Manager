package com.sovereign.filemanager

import java.io.FileNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pure-JVM tests: filename sanitizers + unique-name builder ported from
 * AnExplorer `misc/FileUtils.java` (REA pass 2, worker A copy 1).
 * No Android dependency.
 */
class FilenameSanitizerTest {

    @get:Rule
    val temp = TemporaryFolder()

    // -- FAT sanitizer -------------------------------------------------------

    @Test
    fun `fat sanitizer replaces forbidden characters with underscore`() {
        assertEquals(
            "a_b_c_d_e_f_g_h_i_j_k",
            buildValidFatFilename("a\"b*c/d:e<f>g?h\\i|j\u007fk"),
        )
        assertEquals("a_b", buildValidFatFilename("a\u0001b"))
        assertEquals("a_b", buildValidFatFilename("a\u001fb"))
    }

    @Test
    fun `fat sanitizer leaves a clean name unchanged`() {
        assertEquals("Vacation 2026.jpg", buildValidFatFilename("Vacation 2026.jpg"))
        assertEquals("caf\u00e9.txt", buildValidFatFilename("caf\u00e9.txt"))
    }

    @Test
    fun `fat sanitizer rejects empty dot and dotdot names`() {
        assertEquals("(invalid)", buildValidFatFilename(""))
        assertEquals("(invalid)", buildValidFatFilename("."))
        assertEquals("(invalid)", buildValidFatFilename(".."))
    }

    @Test
    fun `isValidFatFilename agrees with the builder`() {
        assertTrue(isValidFatFilename("report.pdf"))
        assertFalse(isValidFatFilename("rep:ort.pdf"))
        assertFalse(isValidFatFilename(""))
        assertFalse(isValidFatFilename("a/b"))
    }

    @Test
    fun `fat sanitizer trims to 255 bytes with ellipsis in the middle`() {
        val long = "a".repeat(300) + ".txt"
        val built = buildValidFatFilename(long)
        assertTrue(built.toByteArray(Charsets.UTF_8).size <= 255)
        assertTrue(built.contains("..."))
        assertTrue(built.endsWith(".txt"))
        assertTrue(built.startsWith("a"))
    }

    // -- ext4 sanitizer ------------------------------------------------------

    @Test
    fun `ext sanitizer replaces only NUL and slash`() {
        assertEquals("a_b", buildValidExtFilename("a/b"))
        assertEquals("a_b", buildValidExtFilename("a\u0000b"))
        // FAT-forbidden chars are fine on ext4 and survive.
        assertEquals("a\"b*c:d<e>f?g\\h|i.txt", buildValidExtFilename("a\"b*c:d<e>f?g\\h|i.txt"))
    }

    @Test
    fun `ext sanitizer rejects empty dot and dotdot names`() {
        assertEquals("(invalid)", buildValidExtFilename(""))
        assertEquals("(invalid)", buildValidExtFilename("."))
        assertEquals("(invalid)", buildValidExtFilename(".."))
    }

    @Test
    fun `isValidExtFilename agrees with the builder`() {
        assertTrue(isValidExtFilename("report: 2026.pdf"))
        assertFalse(isValidExtFilename("a/b"))
        assertFalse(isValidExtFilename(""))
    }

    // -- trimFilename --------------------------------------------------------

    @Test
    fun `trimFilename leaves a short name alone`() {
        assertEquals("short.txt", trimFilename("short.txt", 255))
    }

    @Test
    fun `trimFilename cuts by bytes not chars and keeps both ends`() {
        // 10 two-byte chars + ".txt" = 24 bytes; limit 20 -> middle cut +
        // "...". (With a limit so small the extension itself is consumed,
        // upstream does not guarantee the suffix survives — that is faithful
        // port behaviour, not a bug, so the test uses a limit where it does.)
        val name = "\u00e9".repeat(10) + ".txt"
        val trimmed = trimFilename(name, 20)
        assertTrue(trimmed.toByteArray(Charsets.UTF_8).size <= 20)
        assertTrue(trimmed.contains("..."))
        assertTrue(trimmed.endsWith(".txt"))
        assertTrue(trimmed.startsWith("\u00e9"))
    }

    // -- buildUniqueFile -----------------------------------------------------

    @Test
    fun `buildUniqueFile returns the name itself when free`() {
        val dir = temp.newFolder("free")
        assertEquals("note.txt", buildUniqueFile(dir, "note.txt").name)
    }

    @Test
    fun `buildUniqueFile appends counter before the extension`() {
        val dir = temp.newFolder("one")
        java.io.File(dir, "note.txt").createNewFile()
        assertEquals("note (1).txt", buildUniqueFile(dir, "note.txt").name)
        java.io.File(dir, "note (1).txt").createNewFile()
        assertEquals("note (2).txt", buildUniqueFile(dir, "note.txt").name)
    }

    @Test
    fun `buildUniqueFile keeps multi-dot extensions intact`() {
        val dir = temp.newFolder("dots")
        java.io.File(dir, "archive.tar.gz").createNewFile()
        assertEquals("archive.tar (1).gz", buildUniqueFile(dir, "archive.tar.gz").name)
    }

    @Test
    fun `buildUniqueFile handles extensionless names`() {
        val dir = temp.newFolder("noext")
        java.io.File(dir, "README").createNewFile()
        assertEquals("README (1)", buildUniqueFile(dir, "README").name)
    }

    @Test
    fun `buildUniqueFile throws after 32 tries`() {
        val dir = temp.newFolder("full")
        java.io.File(dir, "x.txt").createNewFile()
        for (n in 1..32) java.io.File(dir, "x ($n).txt").createNewFile()
        assertThrows(FileNotFoundException::class.java) { buildUniqueFile(dir, "x.txt") }
    }

    @Test
    fun `buildUniqueFile does not create the file itself`() {
        val dir = temp.newFolder("nocreate")
        val unique = buildUniqueFile(dir, "new.txt")
        assertFalse(unique.exists())
    }
}
