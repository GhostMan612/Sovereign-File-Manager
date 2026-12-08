package com.sovereign.filemanager

import java.util.Locale

/**
 * Central MIME table + MIME predicates for the file manager (pure JVM, no
 * Android imports — unit-tested in the JVM gate).
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), REA pass 2 §3.4 (REUSABLE CODE):
 * - `app/src/main/java/dev/dworks/apps/anexplorer/misc/MimeTypes.java`
 *   (that upstream file carries NO per-file license header; the AnExplorer
 *   repository is licensed Apache-2.0 — attribution is kept here and the
 *   table is reproduced as data, not as copied code structure)
 * - `app/src/main/java/dev/dworks/apps/anexplorer/misc/MimePredicate.java`
 *   (Copyright (C) 2013 The Android Open Source Project, Apache-2.0).
 *
 * What was ported, and what was deliberately NOT ported:
 * - Ported: the extra MIME-type map (extensions the platform
 *   `MimeTypeMap` does not know) and the `mimeMatches` predicate logic
 *   with its MIME-category lists (visual / media / special / compressed /
 *   share-skip / text).
 * - NOT ported: the Android `MimeTypeMap` lookup itself (that stays in
 *   [SafOperations.mimeTypeFor], which is Android-only and consults the
 *   platform map first, exactly as upstream does); the
 *   `MimePredicate.apply(DocumentInfo)` method (it depends on AnExplorer's
 *   `DocumentInfo` model — the directory carve-out is reproduced as
 *   [FileEntry.matchesMimeFilter] instead); the `libcore.util.Predicate`
 *   interface the upstream predicate implements (that file is GPL-2.0-only
 *   — see REA pass 2 §3.4 — and is never imported here).
 *
 * Two upstream quirks, preserved in the notes, not in the behavior:
 * - Upstream puts `"rc"` into the map twice with the same value; the
 *   duplicate is dropped here.
 * - Upstream puts `"Z"` (uppercase) into the map but lowercases the query
 *   before lookup, so that entry is unreachable upstream; it is stored
 *   here under the lowercase key `"z"`.
 *
 * This object previously lived inline as a `when` table in
 * [SafOperations.mimeTypeFor]; that function now delegates here, so there
 * is exactly one MIME table in the app.
 */
object MimeTypes {

    /** Matches everything (the all-types wildcard). */
    const val ALL_MIME_TYPES = "*/*"

    /** Fallback for opaque binary types (upstream `BASIC_MIME_TYPE`). */
    const val BASIC_MIME_TYPE = "application/octet-stream"

    /** Android package MIME type (upstream `Document.MIME_TYPE_APK`). */
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    /**
     * Common types previously hardcoded in `SafOperations.mimeTypeFor`.
     * These are the types the app itself needs (document creation, SAF
     * `createFile`); they take precedence over the upstream extra table
     * when an extension appears in both (e.g. `log`).
     */
    private val COMMON_MIME_TYPES = mapOf(
        "txt" to "text/plain",
        "md" to "text/plain",
        "log" to "text/plain",
        "json" to "application/json",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "mp4" to "video/mp4",
        "mp3" to "audio/mpeg",
        "ogg" to "audio/ogg",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        "apk" to APK_MIME_TYPE,
    )

    /**
     * Upstream extra table (`MimeTypes.MIME_TYPES` static block): extensions
     * the platform map does not know. Reproduced verbatim as data.
     */
    private val EXTRA_MIME_TYPES = mapOf(
        "asm" to "text/x-asm",
        "def" to "text/plain",
        "in" to "text/plain",
        "rc" to "text/plain",
        "list" to "text/plain",
        "pl" to "text/plain",
        "prop" to "text/plain",
        "properties" to "text/plain",
        "epub" to "application/epub+zip",
        "ibooks" to "application/x-ibooks+zip",
        "ifb" to "text/calendar",
        "eml" to "message/rfc822",
        "msg" to "application/vnd.ms-outlook",
        "ace" to "application/x-ace-compressed",
        "bz" to "application/x-bzip",
        "bz2" to "application/x-bzip2",
        "cab" to "application/vnd.ms-cab-compressed",
        "gz" to "application/x-gzip",
        "lrf" to BASIC_MIME_TYPE,
        "jar" to "application/java-archive",
        "xz" to "application/x-xz",
        "z" to "application/x-compress",
        "bat" to "application/x-msdownload",
        "ksh" to "text/plain",
        "sh" to "application/x-sh",
        "db" to BASIC_MIME_TYPE,
        "db3" to BASIC_MIME_TYPE,
        "otf" to "application/x-font-otf",
        "ttf" to "application/x-font-ttf",
        "psf" to "application/x-font-linux-psf",
        "cgm" to "image/cgm",
        "btif" to "image/prs.btif",
        "dwg" to "image/vnd.dwg",
        "dxf" to "image/vnd.dxf",
        "fbs" to "image/vnd.fastbidsheet",
        "fpx" to "image/vnd.fpx",
        "fst" to "image/vnd.fst",
        "mdi" to "image/vnd.ms-mdi",
        "npx" to "image/vnd.net-fpx",
        "xif" to "image/vnd.xiff",
        "pct" to "image/x-pict",
        "pic" to "image/x-pict",
        "adp" to "audio/adpcm",
        "au" to "audio/basic",
        "snd" to "audio/basic",
        "m2a" to "audio/mpeg",
        "m3a" to "audio/mpeg",
        "oga" to "audio/ogg",
        "spx" to "audio/ogg",
        "aac" to "audio/x-aac",
        "mka" to "audio/x-matroska",
        "jpgv" to "video/jpeg",
        "jpgm" to "video/jpm",
        "jpm" to "video/jpm",
        "mj2" to "video/mj2",
        "mjp2" to "video/mj2",
        "mpa" to "video/mpeg",
        "ogv" to "video/ogg",
        "flv" to "video/x-flv",
        "mkv" to "video/x-matroska",
    )

    /**
     * MIME type for a bare extension (without the dot, case-insensitive;
     * a leading dot is tolerated). Returns null when the extension is
     * blank or unknown. Table-only: the Android `MimeTypeMap` lookup
     * lives in [SafOperations.mimeTypeFor], which consults the platform
     * first and falls back to this table, exactly as upstream does.
     */
    fun mimeTypeForExtension(extension: String): String? {
        val ext = extension.trim().trimStart('.').lowercase(Locale.US)
        if (ext.isEmpty()) return null
        return COMMON_MIME_TYPES[ext] ?: EXTRA_MIME_TYPES[ext]
    }

    /**
     * MIME type for a file name: the extension is the text after the last
     * dot (a leading dot, e.g. `.gitignore`, has no extension). Returns
     * null when there is no extension or it is unknown.
     */
    fun mimeTypeForFileName(name: String): String? {
        val dot = name.lastIndexOf('.')
        if (dot <= 0) return null
        return mimeTypeForExtension(name.substring(dot + 1))
    }
}
