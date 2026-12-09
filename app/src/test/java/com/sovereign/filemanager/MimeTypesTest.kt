package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure-JVM tests: central MIME table (AnExplorer MimeTypes.java @ e856926). */
class MimeTypesTest {

    @Test
    fun `constants`() {
        assertEquals("*/*", MimeTypes.ALL_MIME_TYPES)
        assertEquals("application/octet-stream", MimeTypes.BASIC_MIME_TYPE)
        assertEquals(
            "application/vnd.android.package-archive",
            MimeTypes.APK_MIME_TYPE,
        )
    }

    @Test
    fun `common types from the old SafOperations table`() {
        assertEquals("text/plain", MimeTypes.mimeTypeForExtension("txt"))
        assertEquals("text/plain", MimeTypes.mimeTypeForExtension("md"))
        assertEquals("text/plain", MimeTypes.mimeTypeForExtension("log"))
        assertEquals("application/json", MimeTypes.mimeTypeForExtension("json"))
        assertEquals("image/jpeg", MimeTypes.mimeTypeForExtension("jpg"))
        assertEquals("image/jpeg", MimeTypes.mimeTypeForExtension("jpeg"))
        assertEquals("image/png", MimeTypes.mimeTypeForExtension("png"))
        assertEquals("image/gif", MimeTypes.mimeTypeForExtension("gif"))
        assertEquals("image/webp", MimeTypes.mimeTypeForExtension("webp"))
        assertEquals("video/mp4", MimeTypes.mimeTypeForExtension("mp4"))
        assertEquals("audio/mpeg", MimeTypes.mimeTypeForExtension("mp3"))
        assertEquals("audio/ogg", MimeTypes.mimeTypeForExtension("ogg"))
        assertEquals("application/pdf", MimeTypes.mimeTypeForExtension("pdf"))
        assertEquals("application/zip", MimeTypes.mimeTypeForExtension("zip"))
        assertEquals(
            "application/vnd.android.package-archive",
            MimeTypes.mimeTypeForExtension("apk"),
        )
    }

    @Test
    fun `upstream extra table entries`() {
        assertEquals("text/x-asm", MimeTypes.mimeTypeForExtension("asm"))
        assertEquals("text/plain", MimeTypes.mimeTypeForExtension("rc"))
        assertEquals("text/plain", MimeTypes.mimeTypeForExtension("properties"))
        assertEquals("application/epub+zip", MimeTypes.mimeTypeForExtension("epub"))
        assertEquals("message/rfc822", MimeTypes.mimeTypeForExtension("eml"))
        assertEquals(
            "application/vnd.ms-outlook",
            MimeTypes.mimeTypeForExtension("msg"),
        )
        assertEquals("application/x-bzip2", MimeTypes.mimeTypeForExtension("bz2"))
        assertEquals("application/x-gzip", MimeTypes.mimeTypeForExtension("gz"))
        assertEquals("application/java-archive", MimeTypes.mimeTypeForExtension("jar"))
        assertEquals("application/x-xz", MimeTypes.mimeTypeForExtension("xz"))
        // Upstream stores this under the uppercase key "Z" but lowercases
        // the query, so it is unreachable upstream; stored lowercase here.
        assertEquals("application/x-compress", MimeTypes.mimeTypeForExtension("z"))
        assertEquals("application/x-sh", MimeTypes.mimeTypeForExtension("sh"))
        assertEquals(
            "application/octet-stream",
            MimeTypes.mimeTypeForExtension("db"),
        )
        assertEquals(
            "application/octet-stream",
            MimeTypes.mimeTypeForExtension("db3"),
        )
        assertEquals("application/x-font-ttf", MimeTypes.mimeTypeForExtension("ttf"))
        assertEquals("image/vnd.dwg", MimeTypes.mimeTypeForExtension("dwg"))
        assertEquals("audio/x-aac", MimeTypes.mimeTypeForExtension("aac"))
        assertEquals("audio/x-matroska", MimeTypes.mimeTypeForExtension("mka"))
        assertEquals("video/x-matroska", MimeTypes.mimeTypeForExtension("mkv"))
        assertEquals("video/x-flv", MimeTypes.mimeTypeForExtension("flv"))
    }

    @Test
    fun `lookup is case-insensitive and tolerates a leading dot`() {
        assertEquals("image/jpeg", MimeTypes.mimeTypeForExtension("JPG"))
        assertEquals("application/pdf", MimeTypes.mimeTypeForExtension("Pdf"))
        assertEquals("image/png", MimeTypes.mimeTypeForExtension(".png"))
        assertEquals("image/png", MimeTypes.mimeTypeForExtension("  png  "))
    }

    @Test
    fun `unknown or blank extension returns null`() {
        assertNull(MimeTypes.mimeTypeForExtension("zzz"))
        assertNull(MimeTypes.mimeTypeForExtension(""))
        assertNull(MimeTypes.mimeTypeForExtension("   "))
        assertNull(MimeTypes.mimeTypeForExtension("."))
    }

    @Test
    fun `mimeTypeForFileName uses the last dot`() {
        assertEquals("image/png", MimeTypes.mimeTypeForFileName("photo.png"))
        assertEquals("image/png", MimeTypes.mimeTypeForFileName("archive.tar.png"))
        assertEquals("application/pdf", MimeTypes.mimeTypeForFileName("Report.PDF"))
        assertNull(MimeTypes.mimeTypeForFileName("README"))
        assertNull(MimeTypes.mimeTypeForFileName(".gitignore"))
        assertNull(MimeTypes.mimeTypeForFileName("weird.zzz"))
    }

    @Test
    fun `FileEntry mimeType and visual flag`() {
        val photo = FileEntry("photo.jpg", "/a/photo.jpg", false, 10, 0)
        assertEquals("image/jpeg", photo.mimeType)
        assertEquals(true, photo.isVisualMedia)
        val doc = FileEntry("notes.txt", "/a/notes.txt", false, 10, 0)
        assertEquals("text/plain", doc.mimeType)
        assertEquals(false, doc.isVisualMedia)
        val apk = FileEntry("app.apk", "/a/app.apk", false, 10, 0)
        assertEquals("application/vnd.android.package-archive", apk.mimeType)
        assertEquals(true, apk.isVisualMedia)
        val dir = FileEntry("pics", "/a/pics", true, 0, 0)
        assertNull(dir.mimeType)
        assertEquals(false, dir.isVisualMedia)
        val unknown = FileEntry("blob.zzz", "/a/blob.zzz", false, 10, 0)
        assertNull(unknown.mimeType)
        assertEquals(false, unknown.isVisualMedia)
    }

    @Test
    fun `FileEntry matchesMimeFilter mirrors upstream apply`() {
        val photo = FileEntry("photo.jpg", "/a/photo.jpg", false, 10, 0)
        assertEquals(true, photo.matchesMimeFilter("image/*"))
        assertEquals(true, photo.matchesMimeFilter("*/*"))
        assertEquals(true, photo.matchesMimeFilter("image/jpeg"))
        assertEquals(false, photo.matchesMimeFilter("video/*"))
        // Directories always match, as upstream MimePredicate.apply does.
        val dir = FileEntry("pics", "/a/pics", true, 0, 0)
        assertEquals(true, dir.matchesMimeFilter("video/*"))
        // Unknown MIME never matches — even the all-types wildcard:
        // upstream mimeMatches returns false for a null test before
        // checking the filter (MimePredicate.java lines 108-112).
        val unknown = FileEntry("blob.zzz", "/a/blob.zzz", false, 10, 0)
        assertEquals(false, unknown.matchesMimeFilter("image/*"))
        assertEquals(false, unknown.matchesMimeFilter("*/*"))
    }
}
