package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: MIME predicates (AnExplorer MimePredicate.java @ e856926). */
class MimePredicateTest {

    @Test
    fun `category lists`() {
        assertEquals(
            listOf("image/*", "video/*", "audio/*", MimeTypes.APK_MIME_TYPE),
            MimePredicate.VISUAL_MIMES.toList(),
        )
        assertEquals(
            listOf("image/*", "video/*", "audio/*"),
            MimePredicate.MEDIA_MIMES.toList(),
        )
        assertEquals(
            listOf(
                "application/zip",
                "application/rar",
                "application/gzip",
                MimeTypes.APK_MIME_TYPE,
            ),
            MimePredicate.SPECIAL_MIMES.toList(),
        )
        assertEquals(
            listOf("application/zip", "application/rar", "application/gzip"),
            MimePredicate.COMPRESSED_MIMES.toList(),
        )
        assertEquals(
            listOf(MimeTypes.APK_MIME_TYPE),
            MimePredicate.SHARE_SKIP_MIMES.toList(),
        )
        assertEquals(listOf("text/*"), MimePredicate.TEXT_MIMES.toList())
    }

    @Test
    fun `single filter exact and wildcard matches`() {
        assertTrue(MimePredicate.mimeMatches("image/png", "image/png"))
        assertFalse(MimePredicate.mimeMatches("image/png", "image/jpeg"))
        assertTrue(MimePredicate.mimeMatches("*/*", "video/mp4"))
        assertTrue(MimePredicate.mimeMatches("image/*", "image/png"))
        assertTrue(MimePredicate.mimeMatches("image/*", "image/jpeg"))
        assertFalse(MimePredicate.mimeMatches("image/*", "video/mp4"))
        assertFalse(MimePredicate.mimeMatches("video/*", "image/png"))
        assertTrue(MimePredicate.mimeMatches("text/*", "text/plain"))
        assertFalse(MimePredicate.mimeMatches("text/*", "application/pdf"))
    }

    @Test
    fun `null rules preserved from upstream`() {
        // Null test never matches.
        assertFalse(MimePredicate.mimeMatches("image/*", null as String?))
        assertFalse(MimePredicate.mimeMatches(null as String?, null as String?))
        // Null filter matches everything.
        assertTrue(MimePredicate.mimeMatches(null as String?, "image/png"))
        // Null filters array matches everything.
        assertTrue(
            MimePredicate.mimeMatches(null as Array<String>?, "image/png"),
        )
        // Null tests array: true for (filter, tests), false for (filters, tests).
        assertTrue(
            MimePredicate.mimeMatches("image/*", null as Array<String>?),
        )
        assertFalse(
            MimePredicate.mimeMatches(
                MimePredicate.VISUAL_MIMES,
                null as Array<String>?,
            ),
        )
    }

    @Test
    fun `array overloads`() {
        assertTrue(
            MimePredicate.mimeMatches(
                MimePredicate.VISUAL_MIMES,
                "video/mp4",
            ),
        )
        assertTrue(
            MimePredicate.mimeMatches(
                MimePredicate.VISUAL_MIMES,
                MimeTypes.APK_MIME_TYPE,
            ),
        )
        assertFalse(
            MimePredicate.mimeMatches(
                MimePredicate.VISUAL_MIMES,
                "application/pdf",
            ),
        )
        assertTrue(
            MimePredicate.mimeMatches(
                MimePredicate.COMPRESSED_MIMES,
                arrayOf("application/pdf", "application/zip"),
            ),
        )
        assertFalse(
            MimePredicate.mimeMatches(
                MimePredicate.COMPRESSED_MIMES,
                arrayOf("application/pdf", "text/plain"),
            ),
        )
        assertTrue(
            MimePredicate.mimeMatches(
                "image/*",
                arrayOf("video/mp4", "image/gif"),
            ),
        )
        assertFalse(
            MimePredicate.mimeMatches(
                "image/*",
                arrayOf("video/mp4", "audio/mpeg"),
            ),
        )
    }
}
