package com.sovereign.filemanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the WO-009 Termux hand-off ([TermuxIntegration]):
 * MIT constant values, RUN_COMMAND request construction + limits,
 * preset substitution, the availability state machine, result parsing,
 * and the share-to-Termux-home paths. Android dispatch (real Intent,
 * startService, result receiver) is the laptop/device gate.
 */
class TermuxIntegrationTest {

    private val sshPreset = TermuxIntegration.suggestedV1Catalog()[1]
    private val rsyncPreset = TermuxIntegration.suggestedV1Catalog()[2]

    @Test
    fun `MIT constants carry the verified upstream values`() {
        assertEquals("com.termux", TermuxConstants.TERMUX_PACKAGE_NAME)
        assertEquals(
            "com.termux.app.RunCommandService",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE_NAME,
        )
        assertEquals(
            "com.termux.RUN_COMMAND",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.ACTION_RUN_COMMAND,
        )
        assertEquals(
            "com.termux.RUN_COMMAND_PATH",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.EXTRA_COMMAND_PATH,
        )
        assertEquals(
            "com.termux.RUN_COMMAND_ARGUMENTS",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.EXTRA_ARGUMENTS,
        )
        assertEquals(
            "com.termux.RUN_COMMAND_WORKDIR",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.EXTRA_WORKDIR,
        )
        assertEquals(
            "com.termux.RUN_COMMAND_BACKGROUND",
            @Suppress("DEPRECATION")
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.EXTRA_BACKGROUND,
        )
        assertEquals(
            "com.termux.RUN_COMMAND_SESSION_ACTION",
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE.EXTRA_SESSION_ACTION,
        )
        assertEquals(
            0,
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE
                .VALUE_EXTRA_SESSION_ACTION_SWITCH_TO_NEW_SESSION_AND_OPEN_ACTIVITY,
        )
        assertEquals(
            3,
            TermuxConstants.TERMUX_APP.RUN_COMMAND_SERVICE
                .VALUE_EXTRA_SESSION_ACTION_KEEP_CURRENT_SESSION_AND_DONT_OPEN_ACTIVITY,
        )
        assertEquals("result", TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE)
        assertEquals("exitCode", TermuxConstants.TERMUX_APP.TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE_EXIT_CODE)
        assertEquals("com.termux.permission.RUN_COMMAND", TermuxConstants.PERMISSION_RUN_COMMAND)
        assertEquals("allow-external-apps", TermuxConstants.PROP_ALLOW_EXTERNAL_APPS)
        assertEquals("/data/data/com.termux/files/home", TermuxConstants.TERMUX_HOME_DIR_PATH)
        assertEquals("/data/data/com.termux/files/usr", TermuxConstants.TERMUX_PREFIX_DIR_PATH)
        assertEquals(
            "disable-file-share-receiver",
            TermuxPropertyConstants.KEY_DISABLE_FILE_SHARE_RECEIVER,
        )
        assertEquals(
            "disable-file-view-receiver",
            TermuxPropertyConstants.KEY_DISABLE_FILE_VIEW_RECEIVER,
        )
    }

    @Test
    fun `open terminal here builds a foreground shell request`() {
        val request = TermuxIntegration.openTerminalHereRequest("/storage/emulated/0/Download")
            .getOrThrow()
        assertEquals("com.termux.RUN_COMMAND", request.action)
        assertEquals("com.termux", request.componentPackage)
        assertEquals("com.termux.app.RunCommandService", request.componentClass)
        assertEquals("/data/data/com.termux/files/usr/bin/bash", request.commandPath)
        assertTrue(request.arguments.isEmpty())
        assertEquals("/storage/emulated/0/Download", request.workdir)
        assertFalse(request.background)
        assertEquals(0, request.sessionAction)
        assertFalse(request.wantsResult)
    }

    @Test
    fun `background preset carries no session action and wants results`() {
        val request = TermuxIntegration.buildRunCommandRequest(
            preset = rsyncPreset,
            selectionPaths = listOf("/storage/emulated/0/Photos"),
            workdir = "/storage/emulated/0",
            host = "glenn@home",
        ).getOrThrow()
        assertTrue(request.background)
        assertNull(request.sessionAction)
        assertTrue(request.wantsResult)
        assertEquals(
            listOf("-av", "/storage/emulated/0/Photos/", "glenn@home:backup/"),
            request.arguments,
        )
        assertEquals("/data/data/com.termux/files/usr/bin/rsync", request.commandPath)
    }

    @Test
    fun `command path must be absolute and the workdir must be set`() {
        val relative = TermuxPreset(
            name = "relative", commandPath = "bin/echo", argumentTemplate = emptyList(),
            workdirRule = TermuxWorkdirRule.TERMUX_HOME, background = true, description = "x",
        )
        assertTrue(
            TermuxIntegration.buildRunCommandRequest(relative, emptyList(), "/tmp").isFailure,
        )
        assertTrue(
            TermuxIntegration.buildRunCommandRequest(
                TermuxIntegration.suggestedV1Catalog().first(), emptyList(), "  ",
            ).isFailure,
        )
    }

    @Test
    fun `command string over 128 KB is refused`() {
        val big = TermuxPreset(
            name = "big", commandPath = "/data/data/com.termux/files/usr/bin/echo",
            argumentTemplate = listOf("x".repeat(200 * 1024)),
            workdirRule = TermuxWorkdirRule.TERMUX_HOME, background = true, description = "x",
        )
        val result = TermuxIntegration.buildRunCommandRequest(big, emptyList(), "/tmp")
        assertTrue(result.isFailure)
    }

    @Test
    fun `selection expands to one arg per path and host substitutes`() {
        val args = TermuxIntegration.substituteArguments(
            rsyncPreset,
            listOf("/a/one", "/a/two"),
            "glenn@home",
        ).getOrThrow()
        assertEquals(
            listOf("-av", "/a/one/", "/a/two/", "glenn@home:backup/"),
            args,
        )
    }

    @Test
    fun `missing host fails and a NUL byte in an argument fails`() {
        assertTrue(
            TermuxIntegration.substituteArguments(sshPreset, emptyList(), null).isFailure,
        )
        assertTrue(
            TermuxIntegration.substituteArguments(sshPreset, emptyList(), "").isFailure,
        )
        val nul = TermuxPreset(
            name = "nul", commandPath = "/data/data/com.termux/files/usr/bin/echo",
            argumentTemplate = listOf("bad\u0000arg"),
            workdirRule = TermuxWorkdirRule.TERMUX_HOME, background = true, description = "x",
        )
        assertTrue(
            TermuxIntegration.substituteArguments(nul, emptyList(), null).isFailure,
        )
    }

    @Test
    fun `preview shows the exact command line with spaces quoted`() {
        val line = TermuxIntegration.previewCommandLine(
            rsyncPreset, listOf("/storage/emulated/0/My Photos"), "glenn@home",
        ).getOrThrow()
        assertEquals(
            "/data/data/com.termux/files/usr/bin/rsync -av '/storage/emulated/0/My Photos/' glenn@home:backup/",
            line,
        )
    }

    @Test
    fun `a preset never runs without confirmation - confirmFirst is enforced`() {
        try {
            TermuxPreset(
                name = "silent", commandPath = "/bin/echo", argumentTemplate = emptyList(),
                workdirRule = TermuxWorkdirRule.TERMUX_HOME, background = true,
                description = "x", confirmFirst = false,
            )
            error("expected require() to throw")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("confirming"))
        }
    }

    @Test
    fun `suggested v1 catalog - terminal runs, ssh and rsync need a host`() {
        val catalog = TermuxIntegration.suggestedV1Catalog()
        assertEquals(3, catalog.size)
        val terminal = catalog[0]
        assertFalse(terminal.background)
        assertTrue(TermuxIntegration.canRun(terminal, emptyList(), null))
        assertTrue(sshPreset.requiresHost())
        assertFalse(TermuxIntegration.canRun(sshPreset, emptyList(), null))
        assertTrue(TermuxIntegration.canRun(sshPreset, emptyList(), "glenn@home"))
        assertTrue(rsyncPreset.requiresHost())
        assertTrue(rsyncPreset.requiresSelection())
        assertTrue(rsyncPreset.longRunning)
        assertFalse(TermuxIntegration.canRun(rsyncPreset, emptyList(), "glenn@home"))
        assertTrue(
            TermuxIntegration.canRun(rsyncPreset, listOf("/storage/emulated/0/Photos"), "glenn@home"),
        )
    }

    @Test
    fun `workdir rules resolve`() {
        assertEquals(
            "/storage/emulated/0/Download",
            TermuxIntegration.resolveWorkdir(
                TermuxWorkdirRule.CURRENT_FOLDER, "/storage/emulated/0/Download", emptyList(),
            ),
        )
        assertEquals(
            "/data/data/com.termux/files/home",
            TermuxIntegration.resolveWorkdir(
                TermuxWorkdirRule.TERMUX_HOME, "/storage/emulated/0/Download", emptyList(),
            ),
        )
        assertEquals(
            "/storage/emulated/0/Photos",
            TermuxIntegration.resolveWorkdir(
                TermuxWorkdirRule.SELECTION_PARENT, "/storage/emulated/0",
                listOf("/storage/emulated/0/Photos/img.jpg"),
            ),
        )
    }

    @Test
    fun `probe request is a background echo and its answer maps to Ready`() {
        val probe = TermuxIntegration.probeRequest()
        assertTrue(probe.background)
        assertEquals("/data/data/com.termux/files/usr/bin/echo", probe.commandPath)
        assertEquals(listOf("termux-probe"), probe.arguments)
        assertEquals(
            TermuxState.READY,
            TermuxIntegration.parseProbeResult(
                TermuxCommandResult(stdout = "termux-probe\n", exitCode = 0),
            ),
        )
        assertEquals(
            TermuxState.INSTALLED_UNCONFIGURED,
            TermuxIntegration.parseProbeResult(
                TermuxCommandResult(stdout = "termux-probe\n", exitCode = 1),
            ),
        )
        assertEquals(
            TermuxState.INSTALLED_UNCONFIGURED,
            TermuxIntegration.parseProbeResult(
                TermuxCommandResult(stdout = "something else", exitCode = 0),
            ),
        )
        assertEquals(
            TermuxState.INSTALLED_UNCONFIGURED,
            TermuxIntegration.parseProbeResult(
                TermuxCommandResult(stdout = "", exitCode = 0, err = 1, errmsg = "allow-external-apps"),
            ),
        )
    }

    @Test
    fun `setup gap text names the missing step per state`() {
        val absent = TermuxIntegration.describeSetupGap(TermuxState.ABSENT)
        assertTrue(absent.contains("not installed"))
        assertTrue(absent.contains("F-Droid"))
        val unconfigured = TermuxIntegration.describeSetupGap(TermuxState.INSTALLED_UNCONFIGURED)
        assertTrue(unconfigured.contains("Run commands in Termux environment"))
        assertTrue(unconfigured.contains("allow-external-apps=true"))
        assertTrue(unconfigured.contains("termux-reload-settings"))
        assertTrue(unconfigured.contains("cannot set that file"))
        assertEquals("Termux is ready.", TermuxIntegration.describeSetupGap(TermuxState.READY))
        assertEquals("allow-external-apps=true", TermuxIntegration.SETUP_PROPERTY_LINE)
        assertEquals("termux-reload-settings", TermuxIntegration.SETUP_RELOAD_COMMAND)
    }

    @Test
    fun `result bundle parsing - full, partial, and success rule`() {
        val full = TermuxIntegration.parseResultBundle(
            mapOf(
                "stdout" to "hello",
                "stderr" to "warn",
                "exitCode" to 0,
                "err" to 0,
                "errmsg" to "",
                "stdout_original_length" to 5,
                "stderr_original_length" to 4,
            ),
        )
        assertEquals("hello", full.stdout)
        assertEquals("warn", full.stderr)
        assertEquals(0, full.exitCode)
        assertTrue(full.isSuccess)
        // A killed job is never reported as success.
        assertFalse(
            TermuxCommandResult(stdout = "", exitCode = -1, err = 1, errmsg = "killed").isSuccess,
        )
        assertFalse(TermuxCommandResult(stdout = "ok", exitCode = 3).isSuccess)
        // A partial bundle never crashes the receiver.
        val partial = TermuxIntegration.parseResultBundle(mapOf("stdout" to "x"))
        assertEquals("x", partial.stdout)
        assertEquals(-1, partial.exitCode)
        assertFalse(partial.isSuccess)
        assertEquals(
            TermuxCommandResult(),
            TermuxIntegration.parseResultBundle(emptyMap()),
        )
    }

    @Test
    fun `share-to-Termux-home paths go through shared storage`() {
        assertEquals(
            "~/storage/shared/Download/report.pdf",
            TermuxIntegration.termuxSharedPath("Download/report.pdf"),
        )
        assertEquals(
            "~/storage/shared/Download/report.pdf",
            TermuxIntegration.termuxSharedPath("/Download/report.pdf"),
        )
        assertEquals(
            "Download/report.pdf",
            TermuxIntegration.sharedStoragePathFor("report.pdf"),
        )
    }
}
