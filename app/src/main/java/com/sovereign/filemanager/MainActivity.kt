package com.sovereign.filemanager

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * Single-activity host. Owns the two things the ViewModel must not:
 * runtime-permission requests and the SAF tree picker (both need an
 * Activity result launcher). Everything else lives in [FileBrowserViewModel]
 * and [FileBrowserScreen].
 *
 * Permission model (see blueprint § "Permissions"):
 * - API 33+: READ_MEDIA_IMAGES / VIDEO / AUDIO.
 * - API 30–32: READ_EXTERNAL_STORAGE.
 * - API 26–29: READ_EXTERNAL_STORAGE (+ WRITE for pre-29 behaviour).
 * - Full access: SAF tree picker (lawful on every API level) or, on API 30+,
 *   the all-files-access Settings screen. The app never assumes it has
 *   broad access: when the start dir is unreadable it shows the banner and
 *   waits for the user to pick a folder.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: FileBrowserViewModel by viewModels()

    /** Pending copy/move target: which entry + whether it is a move. */
    private var pendingSafOp: Pair<FileEntry, Boolean>? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            viewModel.loadDirectory(File(FileBrowserViewModel.DEFAULT_START_DIR))
        }
    }

    private val openTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        // Persist the grant across restarts; take flags the picker offers.
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Some providers refuse persistable grants; the one-shot grant
            // still lets this session browse the tree.
        }
        val pending = pendingSafOp
        if (pending != null) {
            pendingSafOp = null
            val destDir = DocumentFile.fromTreeUri(this, uri) ?: return@registerForActivityResult
            if (pending.second) viewModel.moveToSaf(contentResolver, pending.first, destDir)
            else viewModel.copyToSaf(contentResolver, pending.first, destDir)
            return@registerForActivityResult
        }
        val name = DocumentFile.fromTreeUri(this, uri)?.name ?: "Picked folder"
        viewModel.loadSafTree(this, uri, name)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FileBrowserScreen(
                viewModel = viewModel,
                hasBroadAccess = hasBroadAccess(),
                onRequestPermissions = ::requestStoragePermissions,
                onOpenAllFilesSettings = ::openAllFilesSettings,
                onOpenFolder = { openTreeLauncher.launch(null) },
                onCopyOrMoveToSaf = { entry, move ->
                    pendingSafOp = entry to move
                    openTreeLauncher.launch(null)
                },
            )
        }
        val startDir = File(FileBrowserViewModel.DEFAULT_START_DIR)
        if (startDir.canRead()) {
            viewModel.loadDirectory(startDir)
        } else if (!hasStoragePermission()) {
            requestStoragePermissions()
        }
        // Otherwise: start dir unreadable but permissions already granted
        // (e.g. scoped storage on API 30+). The UI banner offers the SAF
        // picker / all-files settings; nothing is forced here.
    }

    private fun storagePermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
        Build.VERSION.SDK_INT >= 30 -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
        )
        else -> arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
    }

    private fun hasStoragePermission(): Boolean =
        storagePermissions().any {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun hasBroadAccess(): Boolean =
        Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()

    private fun requestStoragePermissions() {
        permissionLauncher.launch(storagePermissions())
    }

    private fun openAllFilesSettings() {
        if (Build.VERSION.SDK_INT < 30) return
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }
}
