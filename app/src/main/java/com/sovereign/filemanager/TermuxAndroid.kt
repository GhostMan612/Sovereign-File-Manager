package com.sovereign.filemanager

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat

/**
 * WO-009 Android half: builds the real RUN_COMMAND `Intent` from a pure
 * [RunCommandRequest], checks Termux presence / permission, and parses
 * result bundles. Android-only (needs `Context`/`Intent`); covered by the
 * laptop/CI Gradle gate and the Moto G device gate, not the JVM gate.
 * The pure seams (request construction, presets, probe parsing) live in
 * [TermuxIntegration] and are unit-tested.
 *
 * Termux does NOT give root (own UID, no rooting) — this is a hand-off,
 * not a D2-root decision, and grants no privileged file access.
 */
object TermuxAndroid {

    /** Builds the RUN_COMMAND intent for [request], addressed to `RunCommandService`. */
    @Suppress("DEPRECATION") // EXTRA_BACKGROUND: spec-era API, see TermuxConstants.
    fun buildRunCommandIntent(
        request: RunCommandRequest,
        resultPendingIntent: PendingIntent?,
    ): Intent {
        val run = TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE
        return Intent(request.action).apply {
            component = ComponentName(request.componentPackage, request.componentClass)
            putExtra(run.EXTRA_COMMAND_PATH, request.commandPath)
            putExtra(run.EXTRA_ARGUMENTS, request.arguments.toTypedArray())
            putExtra(run.EXTRA_WORKDIR, request.workdir)
            putExtra(run.EXTRA_BACKGROUND, request.background)
            request.sessionAction?.let { putExtra(run.EXTRA_SESSION_ACTION, it) }
            request.label?.let { putExtra(run.EXTRA_COMMAND_LABEL, it) }
            request.description?.let { putExtra(run.EXTRA_COMMAND_DESCRIPTION, it) }
            if (request.wantsResult && resultPendingIntent != null) {
                putExtra(run.EXTRA_PENDING_INTENT, resultPendingIntent)
            }
        }
    }

    /** True when the `com.termux` package is installed (any build). */
    fun isTermuxInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(
            TermuxConstants.TERMUX_PACKAGE_NAME, 0,
        )
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** True when the user granted `com.termux.permission.RUN_COMMAND` to us. */
    fun isRunCommandPermissionGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context, TermuxConstants.PERMISSION_RUN_COMMAND,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Parses a RUN_COMMAND result from a received intent: the result bundle
     * lives under `TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE`. Returns null
     * when the intent carries no bundle (e.g. a stray broadcast).
     */
    fun parseResult(intent: Intent): TermuxCommandResult? {
        val bundle: Bundle = intent.getBundleExtra(
            TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE,
        ) ?: return null
        val values = mutableMapOf<String, Any?>()
        for (key in bundle.keySet()) {
            values[key] = bundle.get(key)
        }
        return TermuxIntegration.parseResultBundle(values)
    }
}

/**
 * Process-level bridge from the manifest-declared [TermuxResultReceiver]
 * (instantiated by the system) to MainActivity, which owns the ViewModel.
 * Set in `MainActivity.onCreate`; the receiver invokes it with the
 * PendingIntent request code (preset vs probe) and the parsed result.
 */
object TermuxResultBus {
    var onResult: ((requestCode: Int, result: TermuxCommandResult) -> Unit)? = null
}
