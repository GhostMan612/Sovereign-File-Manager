package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Extension-preserving rename (REA pass 2, AnExplorer
 * `fragment/RenameFragment.java` + `misc/FileUtils.java`,
 * `1hakr/AnExplorer` @ `e856926`, Apache-2.0): the extension is stripped
 * for editing only when the extension's MIME matches the file's MIME
 * exactly, and re-applied from the MIME on save.
 */
class RenameExtensionTest {

    private val mimeForExt: (String) -> String? = { ext ->
        mapOf(
            "jpg" to "image/jpeg",
            "png" to "image/png",
            "gz" to "application/gzip",
            "txt" to "text/plain",
        )[ext]
    }
    private val extForMime: (String) -> String? = { mime ->
        mapOf(
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "application/gzip" to "gz",
            "text/plain" to "txt",
        )[mime]
    }

    @Test
    fun stripWhenMimeMatches() {
        assertEquals("photo", stripExtensionForEdit("photo.jpg", "image/jpeg", mimeForExt))
    }

    @Test
    fun stripKeepsNameWhenMimeMismatches() {
        assertEquals(
            "photo.png",
            stripExtensionForEdit("photo.png", "image/jpeg", mimeForExt),
        )
    }

    @Test
    fun stripKeepsNameWhenExtensionUnknown() {
        assertEquals(
            "photo.xyz",
            stripExtensionForEdit("photo.xyz", "application/octet-stream", mimeForExt),
        )
    }

    @Test
    fun stripKeepsNameWithNoDot() {
        assertEquals("README", stripExtensionForEdit("README", "text/plain", mimeForExt))
    }

    @Test
    fun stripKeepsDotfiles() {
        assertEquals(
            ".gitignore",
            stripExtensionForEdit(".gitignore", "text/plain", mimeForExt),
        )
    }

    @Test
    fun stripMatchesExtensionCaseInsensitively() {
        assertEquals("photo", stripExtensionForEdit("photo.JPG", "image/jpeg", mimeForExt))
    }

    @Test
    fun stripKeepsOnlyLastSegmentOfMultiDotName() {
        assertEquals(
            "archive.tar",
            stripExtensionForEdit("archive.tar.gz", "application/gzip", mimeForExt),
        )
    }

    @Test
    fun reapplyAppendsExtensionFromMime() {
        assertEquals("photo.jpg", reapplyExtension("photo", "image/jpeg", extForMime))
    }

    @Test
    fun reapplyReturnsNameWhenMimeUnknown() {
        assertEquals(
            "photo",
            reapplyExtension("photo", "application/octet-stream", extForMime),
        )
    }

    @Test
    fun roundTripPreservesName() {
        val stripped = stripExtensionForEdit("archive.tar.gz", "application/gzip", mimeForExt)
        assertEquals("archive.tar.gz", reapplyExtension(stripped, "application/gzip", extForMime))
    }

    @Test
    fun roundTripLowercasesUppercaseExtension() {
        // Faithful upstream quirk: the re-applied extension comes from the
        // MIME table, which yields the canonical lowercase form.
        val stripped = stripExtensionForEdit("photo.JPG", "image/jpeg", mimeForExt)
        assertEquals("photo.jpg", reapplyExtension(stripped, "image/jpeg", extForMime))
    }
}
