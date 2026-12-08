package com.sovereign.filemanager

/**
 * MIME predicates (pure JVM, no Android imports — unit-tested in the JVM
 * gate).
 *
 * Ported from AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
 * Apache-2.0), REA pass 2 §3.4 (REUSABLE CODE):
 * `app/src/main/java/dev/dworks/apps/anexplorer/misc/MimePredicate.java`
 * (Copyright (C) 2013 The Android Open Source Project, Apache-2.0).
 *
 * Ported as logic + data only: the MIME-category lists and the
 * [mimeMatches] overloads, with their exact upstream null semantics (see
 * below). NOT ported: the `Predicate<DocumentInfo>` interface (upstream
 * implements AnExplorer's own `libcore.util.Predicate` — that file is
 * GPL-2.0-only and is never imported here) and `apply(DocumentInfo)`
 * (it depends on AnExplorer's `DocumentInfo` model; the directory
 * carve-out lives in [FileEntry.matchesMimeFilter] instead).
 *
 * Null semantics, preserved verbatim from upstream:
 * - a null `test` never matches; a null `filter` (or the all-types
 *   wildcard) matches everything; a null `filters` array matches
 *   array matches everything in the `(filter, tests)` overload but never
 *   matches in the `(filters, tests)` overload (upstream asymmetry —
 *   `mimeMatches(filters, tests)` returns false when `tests` is null).
 * - a `type/` prefix filter matches any test with the same type prefix.
 */
object MimePredicate {

    /**
     * MIME types that are visual in nature — always shown as thumbnails in
     * list mode upstream. `Document.MIME_TYPE_APK` is spelled out as
     * [MimeTypes.APK_MIME_TYPE].
     */
    val VISUAL_MIMES: Array<String> = arrayOf(
        "image/*",
        "video/*",
        "audio/*",
        MimeTypes.APK_MIME_TYPE,
    )

    /** Image / video / audio, without the APK entry. */
    val MEDIA_MIMES: Array<String> = arrayOf(
        "image/*",
        "video/*",
        "audio/*",
    )

    /** Archive types plus APK. */
    val SPECIAL_MIMES: Array<String> = arrayOf(
        "application/zip",
        "application/rar",
        "application/gzip",
        MimeTypes.APK_MIME_TYPE,
    )

    /** Archive types only. */
    val COMPRESSED_MIMES: Array<String> = arrayOf(
        "application/zip",
        "application/rar",
        "application/gzip",
    )

    /** MIME types excluded from sharing upstream (APK only). */
    val SHARE_SKIP_MIMES: Array<String> = arrayOf(
        MimeTypes.APK_MIME_TYPE,
    )

    /** Plain-text types. */
    val TEXT_MIMES: Array<String> = arrayOf(
        "text/*",
    )

    /** True when any of [filters] matches any of [tests]. */
    fun mimeMatches(filters: Array<String>?, tests: Array<String>?): Boolean {
        if (tests == null) return false
        for (test in tests) {
            if (mimeMatches(filters, test)) return true
        }
        return false
    }

    /** True when [filter] matches any of [tests] (null tests match). */
    fun mimeMatches(filter: String?, tests: Array<String>?): Boolean {
        if (tests == null) return true
        for (test in tests) {
            if (mimeMatches(filter, test)) return true
        }
        return false
    }

    /** True when any of [filters] matches [test] (null filters match). */
    fun mimeMatches(filters: Array<String>?, test: String?): Boolean {
        if (filters == null) return true
        for (filter in filters) {
            if (mimeMatches(filter, test)) return true
        }
        return false
    }

    /** Single filter vs single test; see the object docs for null rules. */
    fun mimeMatches(filter: String?, test: String?): Boolean {
        if (test == null) {
            return false
        } else if (filter == null || "*/*" == filter) {
            return true
        } else if (filter == test) {
            return true
        } else if (filter.endsWith("/*")) {
            return filter.regionMatches(0, test, 0, filter.indexOf('/'))
        } else {
            return false
        }
    }
}
