package com.sovereign.filemanager

import android.Manifest
import android.app.PendingIntent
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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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
        // WO-002: the fresh grant joins the re-derived list, so it is
        // re-openable without re-picking after the next restart.
        viewModel.setSafGrants(SafGrantRehydration.rehydrate(this))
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
        // Startup splash (Layers 1 + 2): the manifest theme is the
        // Splash theme, so the system splash shows the teal background
        // + folder glyph from cold start. installSplashScreen() hands
        // it to the compat library, then we switch to the app theme
        // before setContent draws the browser. No keep-on-screen
        // condition: the splash dismisses at first frame and the glyph
        // animation is ~600 ms, never indefinite. Compile-unverified
        // on this VM (no Android SDK) — laptop/CI gate must confirm,
        // and should watch for a white flash on cold start; if one
        // appears, installSplashScreen() moves before super.onCreate().
        installSplashScreen()
        setTheme(R.style.Theme_SovereignFileManager)
        setContent {
            FileBrowserScreen(
                viewModel = viewModel,
                hasBroadAccess = hasBroadAccess(),
                trialLabel = trialLabel(),
                onRequestPermissions = ::requestStoragePermissions,
                onOpenAllFilesSettings = ::openAllFilesSettings,
                onOpenFolder = { openTreeLauncher.launch(null) },
                onOpenGgufStore = { viewModel.openGgufStore() },
                onOpenSafGrant = { grant -> viewModel.openSafGrant(this, grant) },
                onCopyOrMoveToSaf = { entry, move ->
                    pendingSafOp = entry to move
                    openTreeLauncher.launch(null)
                },
                onToggleShowHidden = {
                    val showHidden = viewModel.toggleShowHidden()
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit().putBoolean(PREF_SHOW_HIDDEN, showHidden).apply()
                },
                /** WO-009: F-Droid install action for the Termux setup checklist. */
                onInstallTermux = ::openTermuxInFdroid,
                /** WO-009: re-check availability + re-run the probe command. */
                onProbeTermux = {
                    refreshTermuxAvailability()
                    if (TermuxAndroid.isTermuxInstalled(this) &&
                        TermuxAndroid.isRunCommandPermissionGranted(this)
                    ) {
                        probeTermux()
                    }
                },
            )
        }
        // WO-009: Termux hand-off wiring. The ViewModel builds pure
        // RunCommandRequests; MainActivity owns the Android dispatch
        // (real Intent + startService) and the result bus.
        viewModel.onRunTermuxCommand = { request ->
            runTermuxCommand(request, TermuxIntegration.PRESET_REQUEST_CODE)
        }
        TermuxResultBus.onResult = { code, result ->
            viewModel.setTermuxResult(code, result)
        }
        refreshTermuxAvailability()
        // Availability probe (spec §5): a trivial echo command whose
        // answer confirms allow-external-apps is set. Sent once at launch
        // when the package is installed and the permission is already
        // granted — never before the user granted the permission.
        if (TermuxAndroid.isTermuxInstalled(this) &&
            TermuxAndroid.isRunCommandPermissionGranted(this)
        ) {
            probeTermux()
        }
        // REA pass 2 (AnExplorer): `showHidden` persists across launches,
        // default off. Restore before the first load so the first listing
        // already applies the listing-time filter.
        viewModel.setShowHidden(
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_SHOW_HIDDEN, false),
        )
        val startDir = run {
            // REA pass 2 (AnExplorer DocumentStack + saveStackBlocking):
            // resume the last local location. The ViewModel persists the
            // path + serialized back-stack on every local navigation;
            // restore the stack first, then load the saved dir when it is
            // still a readable directory. SAF resume is NOT attempted here
            // (a stored-grant list is WO-002) — an unreadable/missing
            // saved dir falls back to the default start dir.
            val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            viewModel.onNavigationChanged = { path, stack ->
                prefs.edit().putString(PREF_LAST_PATH, path)
                    .putString(PREF_NAV_STACK, stack).apply()
            }
            viewModel.restoreNavigation(prefs.getString(PREF_NAV_STACK, null))
            val saved = prefs.getString(PREF_LAST_PATH, null)?.let(::File)
            if (saved != null && saved.isDirectory && saved.canRead()) saved
            else File(FileBrowserViewModel.DEFAULT_START_DIR)
        }
        if (startDir.canRead()) {
            viewModel.loadDirectory(startDir)
        } else if (!hasStoragePermission()) {
            requestStoragePermissions()
        }
        // WO-002: re-derive persisted SAF grants at launch — no stored
        // table. Grants the user picked in an earlier session re-appear as
        // re-openable folders (AnExplorer SAFManager precedent).
        viewModel.setSafGrants(SafGrantRehydration.rehydrate(this))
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

    /**
     * WO-009: refreshes Termux availability state from the package +
     * permission probe (the probe command itself runs separately).
     */
    private fun refreshTermuxAvailability() {
        viewModel.setTermuxAvailability(
            TermuxAndroid.isTermuxInstalled(this),
            TermuxAndroid.isRunCommandPermissionGranted(this),
        )
    }

    /**
     * WO-009: dispatches a RUN_COMMAND request to Termux's
     * `RunCommandService`. Results come back via the PendingIntent to
     * [TermuxResultReceiver] when the request wants them. A dispatch
     * failure (e.g. `SecurityException` — permission revoked after the
     * probe) is reported to the ViewModel, never swallowed.
     */
    private fun runTermuxCommand(request: RunCommandRequest, requestCode: Int) {
        val pendingIntent = if (request.wantsResult) {
            val base = Intent(this, TermuxResultReceiver::class.java).apply {
                putExtra(TermuxResultReceiver.EXTRA_REQUEST_CODE, requestCode)
            }
            PendingIntent.getBroadcast(
                this, requestCode, base,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            null
        }
        val intent = TermuxAndroid.buildRunCommandIntent(request, pendingIntent)
        try {
            startService(intent)
        } catch (e: SecurityException) {
            viewModel.reportTermuxDispatchFailure(e.message ?: e.javaClass.simpleName)
        } catch (e: IllegalStateException) {
            viewModel.reportTermuxDispatchFailure(e.message ?: e.javaClass.simpleName)
        }
    }

    /** WO-009: sends the availability probe (trivial echo command). */
    private fun probeTermux() {
        runTermuxCommand(TermuxIntegration.probeRequest(), TermuxIntegration.PROBE_REQUEST_CODE)
    }

    /** WO-009: opens the F-Droid Termux page (recommended install source). */
    private fun openTermuxInFdroid() {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TermuxConstants.TERMUX_FDROID_URL)))
    }

    /**
     * D1 (decided 6 Dec 2026): honest Pro-trial indicator for the free
     * flavor. First run stamps the trial epoch in SharedPreferences; the
     * remaining days come from TrialClock (pure JVM). The pro flavor
     * shows no trial label. No billing, no license check — that is a
     * later WO.
     */
    private fun trialLabel(): String? {
        if (BuildConfig.FLAVOR == "pro") return null
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        var firstRun = prefs.getLong(PREF_TRIAL_FIRST_RUN_MS, 0L)
        if (firstRun == 0L) {
            firstRun = System.currentTimeMillis()
            prefs.edit().putLong(PREF_TRIAL_FIRST_RUN_MS, firstRun).apply()
        }
        val remaining = TrialClock.daysRemaining(firstRun, System.currentTimeMillis())
        return if (remaining > 0L) {
            getString(R.string.pro_trial_label, remaining)
        } else {
            getString(R.string.pro_trial_ended)
        }
    }

    companion object {
        private const val PREFS_NAME = "sovereign_filemanager_prefs"
        private const val PREF_TRIAL_FIRST_RUN_MS = "pro_trial_first_run_ms"
        /** REA pass 2: persisted `showHidden`, default off. */
        private const val PREF_SHOW_HIDDEN = "show_hidden"
        /** REA pass 2: resume-state — last local path + serialized nav stack. */
        private const val PREF_LAST_PATH = "resume_last_path"
        private const val PREF_NAV_STACK = "resume_nav_stack"
    }
}
