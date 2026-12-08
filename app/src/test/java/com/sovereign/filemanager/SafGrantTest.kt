package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM tests: SAF grant rehydration string logic (WO-002). */
class SafGrantTest {

    private val grantPrimary = SafGrant(
        uri = "content://com.android.externalstorage.documents/tree/primary%3ADownload",
        treeDocumentId = "primary:Download",
        displayName = "Download",
    )
    private val grantSecondary = SafGrant(
        uri = "content://com.android.externalstorage.documents/tree/secondary%3AXXXX-XXXX%3ADCIM",
        treeDocumentId = "secondary:XXXX-XXXX:DCIM",
        displayName = "DCIM",
    )
    private val grantVolume = SafGrant(
        uri = "content://com.android.externalstorage.documents/tree/secondary%3AAAA",
        treeDocumentId = "secondary:AAAA",
        displayName = null,
    )

    @Test
    fun `isTreeUri detects tree URIs only`() {
        assertTrue(isTreeUri("content://com.android.externalstorage.documents/tree/primary%3ADownload"))
        assertFalse(isTreeUri("content://com.android.externalstorage.documents/document/primary%3ADownload%2Ffile.txt"))
        assertFalse(isTreeUri("content://com.android.externalstorage.documents/tree"))
        assertFalse(isTreeUri("file:///storage/emulated/0"))
        assertFalse(isTreeUri(""))
    }

    @Test
    fun `extractDocumentId decodes tree URI`() {
        assertEquals(
            "primary:Download",
            extractDocumentId("content://com.android.externalstorage.documents/tree/primary%3ADownload"),
        )
        assertEquals(
            "secondary:XXXX-XXXX:DCIM",
            extractDocumentId("content://com.android.externalstorage.documents/tree/secondary%3AXXXX-XXXX%3ADCIM"),
        )
    }

    @Test
    fun `extractDocumentId decodes document URI too`() {
        assertEquals(
            "primary:Download/file.txt",
            extractDocumentId("content://com.android.externalstorage.documents/document/primary%3ADownload%2Ffile.txt"),
        )
    }

    @Test
    fun `extractDocumentId rejects non-tree non-document URIs`() {
        assertNull(extractDocumentId("content://com.android.externalstorage.documents/tree"))
        assertNull(extractDocumentId("content://com.android.externalstorage.documents/roots"))
        assertNull(extractDocumentId("file:///storage/emulated/0"))
        assertNull(extractDocumentId(""))
    }

    @Test
    fun `percentDecode leaves plus signs alone`() {
        // DocumentsContract uses Uri.decode, not URLDecoder: '+' is literal.
        assertEquals("a+b", percentDecode("a+b"))
        assertEquals("a+b", percentDecode("a%2Bb"))
        assertEquals("primary:Download", percentDecode("primary%3ADownload"))
        assertEquals("no escapes", percentDecode("no escapes"))
        assertEquals("%", percentDecode("%"))
        assertEquals("%2", percentDecode("%2"))
        assertEquals("%zz", percentDecode("%zz"))
    }

    @Test
    fun `findGrantForDocumentId exact root match`() {
        val grants = listOf(grantPrimary, grantSecondary)
        assertEquals(grantPrimary, findGrantForDocumentId(grants, "primary:Download"))
        assertEquals(grantSecondary, findGrantForDocumentId(grants, "secondary:XXXX-XXXX:DCIM"))
    }

    @Test
    fun `findGrantForDocumentId child under tree root`() {
        val grants = listOf(grantPrimary, grantSecondary)
        assertEquals(grantPrimary, findGrantForDocumentId(grants, "primary:Download/sub/file.txt"))
        assertEquals(grantSecondary, findGrantForDocumentId(grants, "secondary:XXXX-XXXX:DCIM/sub/photo.jpg"))
    }

    @Test
    fun `findGrantForDocumentId volume-scheme child with colon boundary`() {
        val grants = listOf(grantVolume)
        assertEquals(grantVolume, findGrantForDocumentId(grants, "secondary:AAAA:DCIM/photo.jpg"))
        assertEquals(grantVolume, findGrantForDocumentId(grants, "secondary:AAAA"))
    }

    @Test
    fun `findGrantForDocumentId rejects merely similar volume id`() {
        // Upstream's raw startsWith would wrongly match this; the boundary
        // check must not: "secondary:AAAA2" is a different volume.
        val grants = listOf(grantVolume)
        assertNull(findGrantForDocumentId(grants, "secondary:AAAA2"))
        assertNull(findGrantForDocumentId(grants, "secondary:AAAA2:DCIM/photo.jpg"))
    }

    @Test
    fun `findGrantForDocumentId no match and empty grants`() {
        val grants = listOf(grantPrimary)
        assertNull(findGrantForDocumentId(grants, "secondary:XXXX-XXXX:DCIM"))
        assertNull(findGrantForDocumentId(emptyList(), "primary:Download"))
    }

    @Test
    fun `findGrantForDocumentId first match wins in persisted order`() {
        // A broad volume grant listed before a narrower tree grant wins,
        // matching upstream's first-match scan order.
        val broad = SafGrant("content://x/tree/secondary%3AXXXX-XXXX", "secondary:XXXX-XXXX", null)
        val narrow = SafGrant("content://x/tree/secondary%3AXXXX-XXXX%3ADCIM", "secondary:XXXX-XXXX:DCIM", null)
        assertEquals(broad, findGrantForDocumentId(listOf(broad, narrow), "secondary:XXXX-XXXX:DCIM/photo.jpg"))
        assertEquals(narrow, findGrantForDocumentId(listOf(narrow, broad), "secondary:XXXX-XXXX:DCIM/photo.jpg"))
    }
}
