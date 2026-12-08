package com.sovereign.filemanager

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Shared test helper: writes a ZIP file. Each entry is `name to content`;
 * a null content writes a directory entry (name must end with `/`), and a
 * name with no trailing slash and null content writes a bare entry (used
 * for implicit-directory tests). Entry names are written verbatim — even
 * `../evil.txt` — so the guard tests can build hostile zips.
 */
fun writeZip(file: File, vararg entries: Pair<String, String?>) {
    ZipOutputStream(FileOutputStream(file)).use { out ->
        for ((name, content) in entries) {
            out.putNextEntry(ZipEntry(name))
            if (content != null) out.write(content.toByteArray(Charsets.UTF_8))
            out.closeEntry()
        }
    }
}

fun tempDir(prefix: String): File =
    java.nio.file.Files.createTempDirectory(prefix).toFile()

/**
 * Writes a ZIP with STORED (uncompressed) entries and NO validation —
 * unlike [ZipOutputStream], which refuses duplicate entry names. Used to
 * build hostile/malformed zips the normal writer cannot produce (e.g.
 * two entries with the same name). Minimal but spec-valid: local file
 * headers + central directory + end-of-central-directory record, all
 * little-endian, CRC32 per entry.
 */
fun writeRawZip(file: File, vararg entries: Pair<String, String?>) {
    val out = java.io.ByteArrayOutputStream()
    val buf = java.nio.ByteBuffer.allocate(1024).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    fun putShort(v: Int) { buf.clear(); buf.putShort(v.toShort()); out.write(buf.array(), 0, 2) }
    fun putInt(v: Int) { buf.clear(); buf.putInt(v); out.write(buf.array(), 0, 4) }
    fun putBytes(b: ByteArray) { out.write(b) }

    data class Central(val name: ByteArray, val crc: Int, val size: Int, val offset: Int)
    val centrals = ArrayList<Central>()
    for ((name, content) in entries) {
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val data = content?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
        val crc = java.util.zip.CRC32().apply { update(data) }.value.toInt()
        val offset = out.size()
        // Local file header.
        putInt(0x04034b50); putShort(20); putShort(0); putShort(0)
        putShort(0); putShort(0x21) // mod time 00:00, mod date 1980-01-01
        putInt(crc); putInt(data.size); putInt(data.size)
        putShort(nameBytes.size); putShort(0)
        putBytes(nameBytes); putBytes(data)
        centrals.add(Central(nameBytes, crc, data.size, offset))
    }
    val cdOffset = out.size()
    for (c in centrals) {
        // Central directory header.
        putInt(0x02014b50); putShort(20); putShort(20); putShort(0); putShort(0)
        putShort(0); putShort(0x21)
        putInt(c.crc); putInt(c.size); putInt(c.size)
        putShort(c.name.size); putShort(0); putShort(0); putShort(0); putShort(0)
        putInt(0); putInt(c.offset)
        putBytes(c.name)
    }
    val cdSize = out.size() - cdOffset
    // End of central directory.
    putInt(0x06054b50); putShort(0); putShort(0)
    putShort(centrals.size); putShort(centrals.size)
    putInt(cdSize); putInt(cdOffset); putShort(0)
    file.writeBytes(out.toByteArray())
}
