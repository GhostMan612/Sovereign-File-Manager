package com.sovereign.filemanager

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
