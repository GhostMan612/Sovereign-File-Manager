package com.sovereign.filemanager

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests: the zip-slip traversal guard (WO-004). This is the
 * first-class test item for the hazard upstream `uncompress` carries
 * (no canonical-path containment check) — every escape shape below must
 * resolve to null.
 */
class ArchiveTraversalGuardTest {

    private val dest = tempDir("guard-dest")

    @Test
    fun `plain relative entry resolves inside dest`() {
        val target = resolveExtractionTarget(dest, "a/b.txt")
        assertNotNull(target)
        assertEquals(File(dest, "a/b.txt").canonicalFile, target!!.canonicalFile)
        assertTrue(isSafeExtractionEntry(dest, "a/b.txt"))
    }

    @Test
    fun `dot-dot escape is refused`() {
        assertNull(resolveExtractionTarget(dest, "../evil.txt"))
        assertNull(resolveExtractionTarget(dest, "a/../../evil.txt"))
        assertNull(resolveExtractionTarget(dest, "a/b/../../../evil.txt"))
    }

    @Test
    fun `absolute entry names are refused`() {
        assertNull(resolveExtractionTarget(dest, "/etc/passwd"))
        assertNull(resolveExtractionTarget(dest, "/tmp/evil.txt"))
        // Windows drive-letter entries escape outright on Windows and are
        // never well-formed zip names; refused here too.
        assertNull(resolveExtractionTarget(dest, "C:\\evil.txt"))
        assertNull(resolveExtractionTarget(dest, "C:/evil.txt"))
        assertNull(resolveExtractionTarget(dest, "C:"))
    }

    @Test
    fun `backslash names resolve inside on Linux by design`() {
        // Backslash is a legal filename character on Android/Linux, so
        // "..\evil.txt" is a plain filename inside dest, not an escape.
        // The guard documents this: a Windows consumer must apply its
        // own guard. (A drive-letter prefix is refused above regardless.)
        assertNotNull(resolveExtractionTarget(dest, "..\\evil.txt"))
        assertNotNull(resolveExtractionTarget(dest, "a\\b.txt"))
    }

    @Test
    fun `dot-dot that stays inside is allowed`() {
        // "a/b/../c.txt" canonicalises to "a/c.txt" — still inside dest.
        val target = resolveExtractionTarget(dest, "a/b/../c.txt")
        assertNotNull(target)
        assertEquals(File(dest, "a/c.txt").canonicalFile, target!!.canonicalFile)
    }

    @Test
    fun `blank and NUL names are refused`() {
        assertNull(resolveExtractionTarget(dest, ""))
        assertNull(resolveExtractionTarget(dest, "a\u0000b.txt"))
    }

    @Test
    fun `similar-prefix sibling dir is not confused with dest`() {
        // dest is ".../guard-dest"; an entry escaping to a sibling whose
        // name merely shares the prefix must not pass a naive startsWith.
        val sibling = File(dest.parentFile, dest.name + "-sibling")
        sibling.mkdirs()
        assertNull(resolveExtractionTarget(dest, "../${sibling.name}/evil.txt"))
    }

    @Test
    fun `symlink inside dest pointing outside is refused`() {
        val outside = tempDir("guard-outside")
        val link = File(dest, "link")
        Files.createSymbolicLink(link.toPath(), outside.toPath())
        // Canonical resolution follows the symlink, so the target lands
        // outside dest even though the entry name looks innocent.
        assertNull(resolveExtractionTarget(dest, "link/evil.txt"))
    }

    @Test
    fun `symlink inside dest pointing inside is allowed`() {
        val inside = File(dest, "inside").apply { mkdirs() }
        val link = File(dest, "link")
        Files.createSymbolicLink(link.toPath(), inside.toPath())
        val target = resolveExtractionTarget(dest, "link/f.txt")
        assertNotNull(target)
        assertEquals(File(inside, "f.txt").canonicalFile, target!!.canonicalFile)
    }
}
