package com.sovereign.filemanager

/**
 * WO-009 Termux shell hand-off (spec `docs/blueprint/wo-009-termux-shell.md`).
 * Pure JVM — no Android imports — so the intent construction, preset model,
 * and availability state machine are covered by the JVM gate. The Android
 * half (building the real `Intent` from a [RunCommandRequest], dispatching
 * it to `RunCommandService`, receiving results) lives in `TermuxAndroid.kt`
 * + `TermuxResultReceiver.kt` + `MainActivity.kt` and is covered by the
 * laptop/CI Gradle gate and the Moto G device gate, not the JVM gate.
 *
 * The integration seam is the RUN_COMMAND intent (Termux ≥ 0.95): our app
 * sends an intent to `RunCommandService` (`com.termux` /
 * `com.termux.app.RunCommandService`), action `com.termux.RUN_COMMAND`,
 * with extras defined by [TermuxConstants] (MIT — see that file).
 *
 * SANDBOX BOUNDARY (spec §4 — what Termux does NOT give us):
 * - Termux does NOT give root. It runs as its own unprivileged Android
 *   UID, no rooting needed, no root granted. WO-009 is NOT a D2-root
 *   decision and grants no privileged file access. Our app's file access
 *   stays SAF / all-files (D5); Termux's sandbox is separate.
 * - Hand-off only, no direct read. Our app cannot read Termux's home
 *   (`/data/data/com.termux/files/home`) — it is app-private to Termux.
 *   Files move between the two worlds only through shared storage
 *   (`~/storage` symlinks) or through RUN_COMMAND results.
 * - Phantom-process caveat (Android 12+): Android kills phantom (child)
 *   processes over 32 across all apps combined, and processes using
 *   excessive CPU. Long background RUN_COMMAND jobs can be killed and
 *   their results lost. Presets that run long jobs carry
 *   [TermuxPreset.longRunning] so the UI warns; the setup guide documents
 *   the escape hatch (Developer options → "Disable child process
 *   restrictions" on Android 14+). The Moto G (2025) runs Android 16 —
 *   this caveat applies on the target device.
 *
 * Two mandatory gates, both user-side (spec §3): (1) our app must declare
 * `com.termux.permission.RUN_COMMAND` in its manifest, and the user must
 * grant it; (2) `allow-external-apps=true` must be set in Termux's
 * `~/.termux/termux.properties`, followed by `termux-reload-settings`.
 * Our app cannot read or write that file — the setup guide tells the user
 * to set it, and the availability probe confirms it by running a trivial
 * command and reading the answer.
 *
 * Install source: Termux + its plugins share `sharedUserId` `com.termux`
 * and must all be signed with the same key — install everything from one
 * source (F-Droid or GitHub), never mix. That rule binds Termux and its
 * plugins, NOT our app: we are a third-party intent sender, not a plugin,
 * so no signing constraint falls on us. The F-Droid build is the
 * recommended install (the Google Play build is an experimental branch
 * with missing functionality).
 */

/** Termux availability (spec §5). */
enum class TermuxState {
    /** No `com.termux` package. */
    ABSENT,

    /** Package present but permission missing or allow-external-apps unconfirmed. */
    INSTALLED_UNCONFIGURED,

    /** Probe command answered with exit 0. */
    READY,
}

/** Where a preset runs. */
enum class TermuxWorkdirRule {
    /** The folder shown in the file manager. */
    CURRENT_FOLDER,

    /** Termux home (`/data/data/com.termux/files/home`). */
    TERMUX_HOME,

    /** The parent of the first selected entry. */
    SELECTION_PARENT,
}

/**
 * One named, user-confirmable RUN_COMMAND preset (spec §2.2): a template,
 * not free-form shell input at v1. Each preset names a command path, an
 * argument template (with the current selection substituted in), a workdir
 * rule, and foreground/background. A preset never runs without the user
 * confirming the exact command line first — enforced by [confirmFirst]
 * (always true; constructing one with `false` throws) and by the
 * ViewModel's confirmation dialog.
 */
data class TermuxPreset(
    val name: String,
    val commandPath: String,
    /** May contain `{selection}` (expands to one arg per selected path) and `{host}`. */
    val argumentTemplate: List<String>,
    val workdirRule: TermuxWorkdirRule,
    val background: Boolean,
    val description: String,
    /** Set when the preset runs a long job (phantom-process warning, spec §4). */
    val longRunning: Boolean = false,
    val confirmFirst: Boolean = true,
) {
    init {
        require(confirmFirst) {
            "A preset never runs without the user confirming the exact command line first."
        }
    }

    /** True when the template needs a `{host}` substitution. */
    fun requiresHost(): Boolean = argumentTemplate.any { it.contains("{host}") }

    /** True when the template needs a `{selection}` substitution. */
    fun requiresSelection(): Boolean = argumentTemplate.any { it.contains("{selection}") }
}

/** A RUN_COMMAND result, parsed from the result bundle (pure data). */
data class TermuxCommandResult(
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int = -1,
    val err: Int = 0,
    val errmsg: String = "",
    val stdoutOriginalLength: Int = 0,
    val stderrOriginalLength: Int = 0,
) {
    /**
     * True only when Termux reports no error AND exit code 0. A killed job
     * (phantom-process, spec §4) is reported as NOT success — never as a
     * silent success. How a signal-9 kill surfaces in the bundle
     * (exit code vs err/errmsg) is device-unverified: the Moto G gate must
     * observe a real long-job kill and record what the bundle carries.
     */
    val isSuccess: Boolean get() = err == 0 && errmsg.isBlank() && exitCode == 0
}

/**
 * A RUN_COMMAND intent in platform-neutral form: everything the Android
 * layer needs to build the real `Intent` ([TermuxConstants] values),
 * with no Android dependency. `sessionAction` is set for foreground
 * commands only (background commands have no session to switch to).
 */
data class RunCommandRequest(
    val action: String,
    val componentPackage: String,
    val componentClass: String,
    val commandPath: String,
    val arguments: List<String>,
    val workdir: String,
    val background: Boolean,
    val sessionAction: Int?,
    val label: String?,
    val description: String?,
    /** True when results should come back via the PendingIntent. */
    val wantsResult: Boolean,
)

/** Pure-JVM Termux integration: request construction, presets, probing, guidance. */
object TermuxIntegration {

    /** RUN_COMMAND: a command string under ~128 KB (spec §3). */
    const val MAX_COMMAND_STRING_BYTES: Int = 128 * 1024

    /** RUN_COMMAND: combined intent extras under ~500 KB (spec §3). */
    const val MAX_COMBINED_EXTRAS_BYTES: Int = 500 * 1024

    /** RUN_COMMAND: stdout/stderr sent back are truncated to 100 KB combined (spec §3). */
    const val MAX_RESULT_BYTES: Int = 100 * 1024

    /** PendingIntent request code for preset results. */
    const val PRESET_REQUEST_CODE: Int = 0

    /** PendingIntent request code for availability-probe results. */
    const val PROBE_REQUEST_CODE: Int = 1

    /** The probe command must print exactly this on stdout. */
    const val PROBE_MARKER: String = "termux-probe"

    /** Copy-paste line 1 for the `termux.properties` setup step. */
    val SETUP_PROPERTY_LINE: String =
        "${TermuxConstants.PROP_ALLOW_EXTERNAL_APPS}=true"

    /** Copy-paste line 2 for the `termux.properties` setup step. */
    const val SETUP_RELOAD_COMMAND: String = "termux-reload-settings"

    /** The shell "Open terminal here" runs (spec §2.1). */
    val TERMINAL_SHELL_PATH: String =
        TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/bin/bash"

    /**
     * Suggested v1 preset catalog (spec §6.4 — Glenn's call, flagged, not
     * settled): Open terminal here + `ssh` to last host + `rsync` folder
     * to host. The ssh/rsync presets need a host (`{host}` unbound until
     * Glenn calls the catalog) — they are suggestions with the host
     * missing, never silently runnable. `rsync` is a long job
     * (phantom-process warning, spec §4).
     */
    fun suggestedV1Catalog(): List<TermuxPreset> = listOf(
        TermuxPreset(
            name = "Open terminal here",
            commandPath = TERMINAL_SHELL_PATH,
            argumentTemplate = emptyList(),
            workdirRule = TermuxWorkdirRule.CURRENT_FOLDER,
            background = false,
            description = "Open a Termux session in the current folder.",
        ),
        TermuxPreset(
            name = "SSH to last host",
            commandPath = TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/bin/ssh",
            argumentTemplate = listOf("{host}"),
            workdirRule = TermuxWorkdirRule.TERMUX_HOME,
            background = false,
            description = "Interactive ssh to the last host (host not set — catalog is Glenn's call).",
        ),
        TermuxPreset(
            name = "Rsync folder to host",
            commandPath = TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/bin/rsync",
            argumentTemplate = listOf("-av", "{selection}/", "{host}:backup/"),
            workdirRule = TermuxWorkdirRule.SELECTION_PARENT,
            background = true,
            longRunning = true,
            description = "Batch rsync of the selected folder (host not set — catalog is Glenn's call).",
        ),
    )

    /** True when [preset] can run with these inputs (no unbound placeholders). */
    fun canRun(preset: TermuxPreset, selectionPaths: List<String>, host: String?): Boolean {
        if (preset.requiresHost() && host.isNullOrBlank()) return false
        if (preset.requiresSelection() && selectionPaths.isEmpty()) return false
        return true
    }

    /**
     * Substitutes `{selection}` (one arg per selected path) and `{host}`
     * into [preset]'s argument template. Arguments are passed as an
     * array — never shell-joined — so a path cannot inject shell syntax.
     * Each argument is rejected when it contains NUL. A missing host, an
     * empty selection for a `{selection}` template, or a NUL byte fails.
     */
    fun substituteArguments(
        preset: TermuxPreset,
        selectionPaths: List<String>,
        host: String?,
    ): Result<List<String>> {
        if (preset.requiresHost() && host.isNullOrBlank()) {
            return Result.failure(
                IllegalArgumentException("Preset “${preset.name}” needs a host — the v1 catalog is Glenn's call."),
            )
        }
        if (preset.requiresSelection() && selectionPaths.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Preset “${preset.name}” needs a selection."),
            )
        }
        val out = mutableListOf<String>()
        for (template in preset.argumentTemplate) {
            if (template.contains("{selection}")) {
                for (path in selectionPaths) {
                    out += template.replace("{selection}", path)
                }
            } else if (template.contains("{host}")) {
                out += template.replace("{host}", host!!)
            } else {
                out += template
            }
        }
        for (arg in out) {
            if ('\u0000' in arg) {
                return Result.failure(
                    IllegalArgumentException("Argument contains NUL: rejected."),
                )
            }
        }
        return Result.success(out)
    }

    /**
     * The exact command line the confirmation dialog shows (display only —
     * dispatch uses the argument array, never this string). Arguments
     * containing spaces are single-quoted for display.
     */
    fun previewCommandLine(
        preset: TermuxPreset,
        selectionPaths: List<String>,
        host: String? = null,
    ): Result<String> = substituteArguments(preset, selectionPaths, host).map { args ->
        (listOf(preset.commandPath) + args).joinToString(" ") { arg ->
            if (arg.any { it.isWhitespace() }) "'$arg'" else arg
        }
    }

    /** Resolves a preset's workdir rule to an absolute path. */
    fun resolveWorkdir(
        rule: TermuxWorkdirRule,
        currentFolder: String,
        selectionPaths: List<String>,
    ): String = when (rule) {
        TermuxWorkdirRule.CURRENT_FOLDER -> currentFolder
        TermuxWorkdirRule.TERMUX_HOME -> TermuxConstants.TERMUX_HOME_DIR_PATH
        TermuxWorkdirRule.SELECTION_PARENT -> selectionPaths.firstOrNull()
            ?.let { parentPathOf(it) } ?: currentFolder
    }

    /**
     * Builds the RUN_COMMAND request for [preset]. Validates: the command
     * path is absolute (mandatory, spec §3), the command string stays
     * under [MAX_COMMAND_STRING_BYTES], the combined extras stay under
     * [MAX_COMBINED_EXTRAS_BYTES], and the workdir is set. Foreground
     * commands switch to the new session and open the activity
     * ([TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY]);
     * background commands carry no session action.
     */
    fun buildRunCommandRequest(
        preset: TermuxPreset,
        selectionPaths: List<String>,
        workdir: String,
        host: String? = null,
        wantsResult: Boolean = true,
    ): Result<RunCommandRequest> {
        if (!preset.commandPath.startsWith("/")) {
            return Result.failure(
                IllegalArgumentException("Command path must be absolute: ${preset.commandPath}"),
            )
        }
        if (workdir.isBlank()) {
            return Result.failure(IllegalArgumentException("Workdir must be set."))
        }
        val args = substituteArguments(preset, selectionPaths, host)
            .getOrElse { return Result.failure(it) }
        val commandString = (listOf(preset.commandPath) + args).joinToString(" ")
        if (commandString.toByteArray(Charsets.UTF_8).size >= MAX_COMMAND_STRING_BYTES) {
            return Result.failure(
                IllegalArgumentException("Command string exceeds the ~128 KB RUN_COMMAND limit."),
            )
        }
        val extrasBytes = commandString.toByteArray(Charsets.UTF_8).size +
            workdir.toByteArray(Charsets.UTF_8).size +
            (preset.name.toByteArray(Charsets.UTF_8).size) +
            (preset.description.toByteArray(Charsets.UTF_8).size)
        if (extrasBytes >= MAX_COMBINED_EXTRAS_BYTES) {
            return Result.failure(
                IllegalArgumentException("Combined intent extras exceed the ~500 KB RUN_COMMAND limit."),
            )
        }
        return Result.success(
            RunCommandRequest(
                action = TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.ACTION_RUN_COMMAND,
                componentPackage = TermuxConstants.TERMUX_PACKAGE_NAME,
                componentClass = TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE_NAME,
                commandPath = preset.commandPath,
                arguments = args,
                workdir = workdir,
                background = preset.background,
                sessionAction = if (preset.background) null
                else TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE
                    .VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY,
                label = preset.name,
                description = preset.description,
                wantsResult = wantsResult,
            ),
        )
    }

    /**
     * "Open terminal here" (spec §2.1): a foreground RUN_COMMAND whose
     * workdir is the current folder and whose command is the shell.
     * Whether the session stays interactive (vs running one command and
     * exiting) is device-unverified (spec §6.6) — confirm on the Moto G
     * before promising it in UI copy.
     */
    fun openTerminalHereRequest(workdir: String): Result<RunCommandRequest> =
        buildRunCommandRequest(
            preset = suggestedV1Catalog().first(),
            selectionPaths = emptyList(),
            workdir = workdir,
            wantsResult = false,
        )

    /** The availability probe: a trivial background echo command. */
    fun probeRequest(): RunCommandRequest = RunCommandRequest(
        action = TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.ACTION_RUN_COMMAND,
        componentPackage = TermuxConstants.TERMUX_PACKAGE_NAME,
        componentClass = TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE_NAME,
        commandPath = TermuxConstants.TERMUX_PREFIX_DIR_PATH + "/bin/echo",
        arguments = listOf(PROBE_MARKER),
        workdir = TermuxConstants.TERMUX_HOME_DIR_PATH,
        background = true,
        sessionAction = null,
        label = "Sovereign probe",
        description = "Availability probe: confirms allow-external-apps is set.",
        wantsResult = true,
    )

    /**
     * Availability from a probe answer: Ready only when the probe command
     * answered with exit 0 and the marker on stdout. Anything else —
     * permission missing, allow-external-apps unset, Termux stopped, no
     * answer — is InstalledUnconfigured (the setup guide names both
     * checks; the bundle alone cannot tell them apart).
     */
    fun parseProbeResult(result: TermuxCommandResult): TermuxState =
        if (result.isSuccess && result.stdout.trim() == PROBE_MARKER) TermuxState.READY
        else TermuxState.INSTALLED_UNCONFIGURED

    /** User-facing setup guidance for a non-Ready state (checklist text). */
    fun describeSetupGap(state: TermuxState): String = when (state) {
        TermuxState.READY -> "Termux is ready."
        TermuxState.ABSENT ->
            "Termux is not installed. Install Termux from F-Droid " +
                "(${TermuxConstants.TERMUX_FDROID_URL}) — the Google Play " +
                "build is experimental with missing functionality. " +
                "Then grant the “Run commands in Termux environment” " +
                "permission and set allow-external-apps=true in Termux."
        TermuxState.INSTALLED_UNCONFIGURED ->
            "Termux is installed but not configured. Two steps remain: " +
                "(1) grant the “Run commands in Termux environment” " +
                "permission (Settings → App Info → Permissions → " +
                "Additional permissions); " +
                "(2) in Termux, set allow-external-apps=true in " +
                "~/.termux/termux.properties and run " +
                "termux-reload-settings. This app cannot set that file " +
                "itself — it lives in Termux's private storage."
    }

    /**
     * Parses a RUN_COMMAND result bundle (flat extra map from the Android
     * layer) into a [TermuxCommandResult]. Unknown/missing keys default to
     * empty / -1 / 0, so a partial bundle never crashes the receiver.
     */
    fun parseResultBundle(values: Map<String, Any?>): TermuxCommandResult {
        fun string(key: String): String = (values[key] as? String) ?: ""
        fun int(key: String): Int = when (val v = values[key]) {
            is Int -> v
            is Long -> v.toInt()
            else -> 0
        }
        val exitCode = (values[TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_EXIT_CODE] as? Int)
            ?: (values[TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_EXIT_CODE] as? Long)?.toInt()
            ?: -1
        return TermuxCommandResult(
            stdout = string(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_STDOUT),
            stderr = string(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_STDERR),
            exitCode = exitCode,
            err = int(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_ERR),
            errmsg = string(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_ERRMSG),
            stdoutOriginalLength = int(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_STDOUT_ORIGINAL_LENGTH),
            stderrOriginalLength = int(TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_STDERR_ORIGINAL_LENGTH),
        )
    }

    /**
     * The Termux-side path for a file shared into shared storage: Termux
     * reaches shared storage through the `~/storage` symlinks
     * (`termux-setup-storage` creates them; `~/storage/shared` is the
     * root of shared storage). [relativeSharedPath] is relative to shared
     * storage, e.g. `Download/report.pdf`.
     */
    fun termuxSharedPath(relativeSharedPath: String): String =
        "~/storage/shared/" + relativeSharedPath.trimStart('/')

    /** Default share location for [fileName]: the public Downloads folder. */
    fun sharedStoragePathFor(fileName: String): String = "Download/$fileName"
}
