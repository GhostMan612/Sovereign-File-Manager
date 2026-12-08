package com.sovereign.filemanager

// NOTE (stack merge #6/#10): the Android MimeTypeMap lookups below
// formerly lived in MimeTypes.kt (PR #6); they moved here so the
// pure-JVM MimeTypes table object (PR #10) keeps that filename and
// stays covered by the JVM gate. Same package, same top-level
// function names — callers are unchanged.

import android.webkit.MimeTypeMap
import java.util.Locale

/**
 * Android `MimeTypeMap` lookups behind the pure-JVM extension-preserving
 * rename helpers ([stripExtensionForEdit] / [reapplyExtension]). Kept in
 * this file (not in `FileOperations.kt`) so the pure file stays free of
 * Android imports and remains covered by the JVM gate.
 *
 * Upstream: AnExplorer `misc/FileUtils.java` (`1hakr/AnExplorer` @
 * `e856926`, Apache-2.0) calls `MimeTypeMap.getSingleton()` directly.
 */

/** MIME type for a lowercase extension, or null when unknown. */
fun mimeTypeForExtension(extension: String): String? =
    MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(extension.lowercase(Locale.US))

/** Canonical extension for a MIME type, or null when unknown. */
fun extensionForMimeType(mimeType: String): String? =
    MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
