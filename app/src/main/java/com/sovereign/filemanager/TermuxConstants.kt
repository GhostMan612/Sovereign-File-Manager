package com.sovereign.filemanager

/**
 * Termux integration seam — port of the RUN_COMMAND-relevant subset of
 * upstream `TermuxConstants.java` (termux-shared).
 *
 * License: MIT (`SPDX-License-Identifier: MIT`, `TermuxConstants`
 * v0.53.0). Verified live 8 Dec 2026 from
 * `termux/termux-app` (`termux-shared/LICENSE.md`: "The `termux-shared`
 * library is released under MIT license", with the exceptions naming
 * `src/main/java/com/termux/shared/termux/TermuxConstants.java` and
 * `.../settings/properties/TermuxPropertyConstants.java` as "released
 * under the `MIT` license"; v0.115 release notes: "TermuxConstants and
 * TermuxPropertyConstants should be MIT licensed as well so that other
 * non-FOSS or non-GPLv3 apps can use them, like for RUN_COMMAND intent").
 * The standalone `termux/termux-shared` repo no longer exists (404) —
 * the library now lives inside `termux-app` under `termux-shared/`.
 *
 * Only the constants this integration needs are ported (package, service,
 * RUN_COMMAND action + extras, result-bundle keys, the
 * `allow-external-apps` property key, home/prefix paths) — not the whole
 * 2,479-line file (notification channels, plugin apps, themes, etc. are
 * Termux-internal and untouched). Values are copied verbatim from
 * upstream, including the `// Default:` comments upstream carries.
 * Everything else in termux-app is GPLv3-only — ideas/spec-only for this
 * MIT repo, no code copied.
 *
 * Upstream note carried over: `EXTRA_BACKGROUND` is deprecated upstream
 * in favour of `EXTRA_RUNNER` (see [RUN_COMMAND_SERVICE.EXTRA_RUNNER]).
 * The exact runner string values are device-unverified, so this build
 * sends `EXTRA_BACKGROUND` (the spec-era API) and leaves `EXTRA_RUNNER`
 * unset — the Moto G gate must confirm the installed Termux version
 * still honours it.
 */
object TermuxConstants {

    /** Termux app package name. */
    const val TERMUX_PACKAGE_NAME: String = "com.termux" // Default: "com.termux"

    /** Termux app private files dir: `/data/data/com.termux/files`. */
    const val TERMUX_FILES_DIR_PATH: String = "/data/data/com.termux/files"

    /** Termux home dir: `/data/data/com.termux/files/home`. */
    const val TERMUX_HOME_DIR_PATH: String = TERMUX_FILES_DIR_PATH + "/home" // Default: "/data/data/com.termux/files/home"

    /** Termux prefix dir: `/data/data/com.termux/files/usr`. */
    const val TERMUX_PREFIX_DIR_PATH: String = TERMUX_FILES_DIR_PATH + "/usr" // Default: "/data/data/com.termux/files/usr"

    /** Permission a third-party app must declare + be granted to send RUN_COMMAND. */
    const val PERMISSION_RUN_COMMAND: String = "com.termux.permission.RUN_COMMAND"

    /** Termux properties key: whether external apps may send RUN_COMMAND. */
    const val PROP_ALLOW_EXTERNAL_APPS: String = "allow-external-apps" // Default: "allow-external-apps"

    /** F-Droid package page for the recommended Termux install. */
    const val TERMUX_FDROID_URL: String = "https://f-droid.org/packages/com.termux/"

    /** Termux app constants. */
    object TERMUX_APP {

        /** Termux app run command service name. */
        const val RUN_COMMAND_SERVICE_NAME: String =
            TERMUX_PACKAGE_NAME + ".app.RunCommandService" // "com.termux.app.RunCommandService"

        /** Termux app run command service to receive commands sent by 3rd party apps. */
        object RUN_COMMAND_SERVICE {

            /** RUN_COMMAND Intent help url. */
            const val RUN_COMMAND_API_HELP_URL: String =
                "https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent"

            /** Intent action to execute command with RUN_COMMAND_SERVICE. */
            const val ACTION_RUN_COMMAND: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND" // Default: "com.termux.RUN_COMMAND"

            /** Intent `String` extra for absolute path of command. */
            const val EXTRA_COMMAND_PATH: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_PATH" // Default: "com.termux.RUN_COMMAND_PATH"

            /** Intent `String[]` extra for arguments to the executable. */
            const val EXTRA_ARGUMENTS: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_ARGUMENTS" // Default: "com.termux.RUN_COMMAND_ARGUMENTS"

            /** Intent `String` extra for stdin of the command. */
            const val EXTRA_STDIN: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_STDIN" // Default: "com.termux.RUN_COMMAND_STDIN"

            /** Intent `String` extra for current working directory of command. */
            const val EXTRA_WORKDIR: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_WORKDIR" // Default: "com.termux.RUN_COMMAND_WORKDIR"

            /**
             * Intent `boolean` extra for whether to run command in background
             * (`APP_SHELL`) or foreground (`TERMINAL_SESSION`).
             * Deprecated upstream in favour of [EXTRA_RUNNER]; kept because
             * the spec-era API (v0.115) is what this build targets and the
             * runner string values are device-unverified.
             */
            @Deprecated("Upstream prefers EXTRA_RUNNER; kept for the spec-era API")
            const val EXTRA_BACKGROUND: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_BACKGROUND" // Default: "com.termux.RUN_COMMAND_BACKGROUND"

            /** Intent `String` extra for the command Runner. */
            const val EXTRA_RUNNER: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RUNNER" // Default: "com.termux.RUN_COMMAND_RUNNER"

            /** Intent `String` extra for custom log level for background commands. */
            const val EXTRA_BACKGROUND_CUSTOM_LOG_LEVEL: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_BACKGROUND_CUSTOM_LOG_LEVEL" // Default: "com.termux.RUN_COMMAND_BACKGROUND_CUSTOM_LOG_LEVEL"

            /** Intent `String` extra for session action of `TERMINAL_SESSION` commands. */
            const val EXTRA_SESSION_ACTION: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_SESSION_ACTION" // Default: "com.termux.RUN_COMMAND_SESSION_ACTION"

            /** The value for [EXTRA_SESSION_ACTION] that switches to the new session and opens the activity. */
            const val VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY: Int = 0

            /** The value for [EXTRA_SESSION_ACTION] that keeps the current session and opens the activity. */
            const val VALUE_EXTRA_SESSION_ACTION_KEEP_CURRENT_SESSION_AND_OPEN_ACTIVITY: Int = 1

            /** The value for [EXTRA_SESSION_ACTION] that switches to the new session without opening the activity. */
            const val VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_DONT_OPEN_ACTIVITY: Int = 2

            /** The value for [EXTRA_SESSION_ACTION] that keeps the current session without opening the activity. */
            const val VALUE_EXTRA_SESSION_ACTION_KEEP_CURRENT_SESSION_AND_DONT_OPEN_ACTIVITY: Int = 3

            /** The minimum allowed value for [EXTRA_SESSION_ACTION]. */
            const val MIN_VALUE_EXTRA_SESSION_ACTION: Int =
                VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY

            /** The maximum allowed value for [EXTRA_SESSION_ACTION]. */
            const val MAX_VALUE_EXTRA_SESSION_ACTION: Int =
                VALUE_EXTRA_SESSION_ACTION_KEEP_CURRENT_SESSION_AND_DONT_OPEN_ACTIVITY

            /** Intent `String` extra for shell name of commands. */
            const val EXTRA_SHELL_NAME: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_SHELL_NAME" // Default: "com.termux.RUN_COMMAND_SHELL_NAME"

            /** Intent `String` extra for the ShellCreateMode of commands. */
            const val EXTRA_SHELL_CREATE_MODE: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_SHELL_CREATE_MODE" // Default: "com.termux.RUN_COMMAND_SHELL_CREATE_MODE"

            /** Intent `String` extra for label of the command. */
            const val EXTRA_COMMAND_LABEL: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_COMMAND_LABEL" // Default: "com.termux.RUN_COMMAND_COMMAND_LABEL"

            /** Intent markdown `String` extra for description of the command. */
            const val EXTRA_COMMAND_DESCRIPTION: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_COMMAND_DESCRIPTION" // Default: "com.termux.RUN_COMMAND_COMMAND_DESCRIPTION"

            /** Intent markdown `String` extra for help of the command. */
            const val EXTRA_COMMAND_HELP: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_COMMAND_HELP" // Default: "com.termux.RUN_COMMAND_COMMAND_HELP"

            /** Intent `Parcelable` extra for the pending intent that receives the result. */
            const val EXTRA_PENDING_INTENT: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_PENDING_INTENT" // Default: "com.termux.RUN_COMMAND_PENDING_INTENT"

            /** Intent `String` extra for the directory path in which to write the result. */
            const val EXTRA_RESULT_DIRECTORY: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_DIRECTORY" // Default: "com.termux.RUN_COMMAND_RESULT_DIRECTORY"

            /** Intent `boolean` extra for whether the result goes to a single file or multiple files. */
            const val EXTRA_RESULT_SINGLE_FILE: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_SINGLE_FILE" // Default: "com.termux.RUN_COMMAND_RESULT_SINGLE_FILE"

            /** Intent `String` extra for the basename of the result file (single-file mode). */
            const val EXTRA_RESULT_FILE_BASENAME: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_FILE_BASENAME" // Default: "com.termux.RUN_COMMAND_RESULT_FILE_BASENAME"

            /** Intent `String` extra for the output format of the result file. */
            const val EXTRA_RESULT_FILE_OUTPUT_FORMAT: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_FILE_OUTPUT_FORMAT" // Default: "com.termux.RUN_COMMAND_RESULT_FILE_OUTPUT_FORMAT"

            /** Intent `String` extra for the error format of the result file. */
            const val EXTRA_RESULT_FILE_ERROR_FORMAT: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_FILE_ERROR_FORMAT" // Default: "com.termux.RUN_COMMAND_RESULT_FILE_ERROR_FORMAT"

            /** Intent `String` extra for the optional suffix of the result files (multi-file mode). */
            const val EXTRA_RESULT_FILES_SUFFIX: String =
                TERMUX_PACKAGE_NAME + ".RUN_COMMAND_RESULT_FILES_SUFFIX" // Default: "com.termux.RUN_COMMAND_RESULT_FILES_SUFFIX"
        }

        /** Result-bundle extras returned in `TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE`. */
        object TERMUX_SERVICE {

            /** Intent `Bundle` extra holding the result of an executed command. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE: String = "result" // Default: "result"

            /** Intent `String` extra for stdout of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_STDOUT: String = "stdout" // Default: "stdout"

            /** Intent `String` extra for original length of stdout of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_STDOUT_ORIGINAL_LENGTH: String =
                "stdout_original_length" // Default: "stdout_original_length"

            /** Intent `String` extra for stderr of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_STDERR: String = "stderr" // Default: "stderr"

            /** Intent `String` extra for original length of stderr of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_STDERR_ORIGINAL_LENGTH: String =
                "stderr_original_length" // Default: "stderr_original_length"

            /** Intent `int` extra for exit code of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_EXIT_CODE: String = "exitCode" // Default: "exitCode"

            /** Intent `int` extra for err value of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_ERR: String = "err" // Default: "err"

            /** Intent `String` extra for errmsg value of the result bundle. */
            const val EXTRA_PLUGIN_RESULT_BUNDLE_ERRMSG: String = "errmsg" // Default: "errmsg"
        }
    }
}
