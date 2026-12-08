# WO-009 spec: Termux shell hand-off ("Open terminal here" + RUN_COMMAND presets + SSH/SFTP hand-off)

- **Status:** spec-only design document. No code, no PR. Written 8 Dec 2026
  as WO-009 (WO-001–WO-008 are taken — blueprint §4), following Glenn's
  8 Dec 2026 Termux fold-in brief and the REA addendum for Termux
  (candidate #13, research workspace — not placed in this repo).
- **Sources (behavioral + public docs only — no upstream source is
  reproduced here):** termux/termux-app wiki "RUN_COMMAND Intent";
  termux-app `LICENSE.md` + `termux-shared/LICENSE.md` + v0.115 release
  notes; termux-api `README.md`; termux-app `README.md` (Installation);
  Termux wiki "Internal and external storage"; termux-packages
  `packages/openssh/` + `packages/rsync/`; Android phantom-process docs
  (agnostic-apollo) + termux-app README notice; Drive masterbook
  "Windows OpenSSH Server, Hardened SFTP & Termux Client
  Administration" (placed as handbook PR #29, 12 pages,
  md5 `e43e406aea3b069dbf80bd4910a2ae33` — P6–P8 are the WO-009
  reference).
- **Target files when built:** new `TermuxIntegration.kt` (pure-JVM
  intent construction + availability checks),
  `app/src/main/AndroidManifest.xml` (declare the RUN_COMMAND
  permission), `FileBrowserViewModel.kt` (Termux state: installed /
  permission / allow-external-apps probe),
  `ui/FileBrowserScreen.kt` (menu entries + setup guidance),
  `MainActivity.kt` (result receiver for RUN_COMMAND results).

## 1. Current state

The file manager has no shell. There is no way to open a terminal at
the folder you are browsing, no way to run a command against the
current selection, and no remote-access path at all: WO-005 covers
sharing without cloud, but nothing in WO-001–WO-008 reaches an SSH
endpoint. Glenn uses X-plore's SSH to reach a private endpoint, and
on 8 Dec 2026 named X-plore an app to "copy and rival and surpass" —
but REA pass 2 deliberately did NOT detail X-plore's FTP/SFTP/SMB/
WebDAV (out of scope then). WO-009 does not build our own SSH client.
It folds Termux in as the hand-off: Termux already ships the shell,
the packages, and the supported intent API, and our app talks to it
from the outside.

## 2. The four capabilities

### 2.1 "Open terminal here"

From the current folder, open a Termux session with that folder as its
working directory. The mechanism is the foreground form of
RUN_COMMAND (see §3): a foreground command opens a terminal session,
so "open terminal here" is a foreground RUN_COMMAND whose workdir is
the current folder and whose command is the shell. The session is
Termux's — our app does not own the terminal, render it, or keep it
alive.

### 2.2 RUN_COMMAND presets

Named, user-confirmable commands run in Termux from the file manager,
with results coming back where supported. Presets are templates, not
free-form shell input at v1: each preset names a command path, an
argument template (with the current selection substituted in), a
workdir rule, and foreground/background. Small results come back
through the RUN_COMMAND result bundle; large results go to files
(v0.115 added native result-file support — exact extras are an open
verification item, §6). A preset never runs without the user
confirming the exact command line first — no silent execution.

### 2.3 Share files to Termux home

Hand a file to Termux's world. The verified path is shared storage:
our app places the file where Termux can see it (SAF/MediaStore into
shared storage), and the user reaches it in Termux through the
`~/storage` symlinks (`termux-setup-storage` creates them;
`~/storage/shared` is the root of shared storage). Whether Termux
appears as an `ACTION_SEND` target is NOT verified — do not spec the
share sheet as the mechanism until a device check confirms it.

### 2.4 Termux as the SSH/SFTP hand-off (the rival-X-plore-SSH path)

Reach a remote endpoint through Termux's packages instead of our own
client: `ssh` / `sftp` / `scp` from `pkg install openssh`, `rsync`
from the separate `pkg install rsync` package. Interactive `ssh` runs
foreground (the user types in the Termux session); batch `sftp` /
`rsync` runs background with results to files. Keys live in Termux's
`~/.ssh` (Ed25519, book P6) — our app never touches, stores, or
copies keys. This gets Glenn to the same private endpoint X-plore's
SSH reaches, without this repo building, auditing, or maintaining an
SSH client. A built-in SFTP client of our own is explicitly NOT this
WO — it is the later decision for fully rivalling X-plore (§6).

## 3. The integration seam (verified)

- **Intent:** since Termux 0.95, a third-party app runs commands by
  sending an intent to `RunCommandService`
  (`com.termux/com.termux.app.RunCommandService`), action
  `com.termux.RUN_COMMAND`. Extras (keys defined by `TermuxConstants`):
  `EXTRA_COMMAND_PATH` (absolute path, **mandatory**),
  `EXTRA_ARGUMENTS`, `EXTRA_WORKDIR` (defaults to the Termux home
  directory), `EXTRA_BACKGROUND` (defaults to `false`),
  `EXTRA_SESSION_ACTION`, `EXTRA_COMMAND_LABEL` / `DESCRIPTION` /
  `HELP` (≥ 0.109), `EXTRA_PENDING_INTENT` (results back, ≥ 0.109).
  Results arrive in the `TERMUX_SERVICE.EXTRA_PLUGIN_RESULT_BUNDLE`:
  foreground commands return the session transcript + exit code;
  background commands return stdout + stderr + exit code. Combined
  intent extras must stay under ~500 KB; a command string under
  ~128 KB; stdout/stderr sent back are truncated to 100 KB combined
  (original lengths are reported separately). `am startservice`
  cannot return results — Java only.
- **Two mandatory gates, both user-side:** (1) our app must declare
  `com.termux.permission.RUN_COMMAND` in its manifest, and the user
  must grant it (Settings → App Info → Permissions → Additional
  permissions → "Run commands in Termux environment"); (2)
  `allow-external-apps=true` must be set in Termux's
  `~/.termux/termux.properties`, followed by
  `termux-reload-settings`. Our app cannot read or write that file
  (it lives in Termux's private storage) — the setup guide must tell
  the user to set it, and the availability probe (§5) confirms it by
  running a trivial command and reading the answer.
- **Optional gates:** Termux's "Draw over other apps" permission
  (Android ≥ 10, so foreground sessions can start without the user
  tapping a notification); Termux's Storage permission (needed when
  the workdir is a shared-storage path, e.g. `~/storage/...`).
- **The MIT seam:** the `termux-shared` library is MIT, and
  `TermuxConstants.java` + `TermuxPropertyConstants.java` are
  explicitly MIT (termux-shared `LICENSE.md`; v0.115 release notes:
  "TermuxConstants and TermuxPropertyConstants should be MIT licensed
  as well so that other non-FOSS or non-GPLv3 apps can use them, like
  for RUN_COMMAND intent"). Our app may use those two constant files
  as its integration seam. Everything else in termux-app is GPLv3
  only — ideas/spec-only for this MIT repo, no code copied.
- **Install source:** Termux + its plugins share `sharedUserId`
  `com.termux` and must all be signed with the same key — install
  everything from one source (F-Droid or GitHub), never mix. That
  rule binds Termux and its plugins, NOT our app: we are a
  third-party intent sender, not a plugin, so no signing constraint
  falls on us. The F-Droid build is the recommended install (the
  Google Play build is an experimental branch with missing
  functionality; a third-party integration guide reports it strips
  the RUN_COMMAND API entirely — unverified against the official
  wiki, so the guide says "install from F-Droid" and the reason
  given is the official "experimental, missing functionality" line).

## 4. The sandbox boundary (what Termux does NOT give us)

- **Termux does NOT give root.** It runs as its own unprivileged
  Android UID, no rooting needed, no root granted. WO-009 is NOT a
  D2-root decision and grants no privileged file access. Our app's
  file access stays SAF / all-files (D5); Termux's sandbox is
  separate.
- **Hand-off only, no direct read.** Our app cannot read Termux's
  home (`/data/data/com.termux/files/home`) — it is app-private to
  Termux. Files move between the two worlds only through shared
  storage (`~/storage` symlinks) or through RUN_COMMAND results.
  Termux's own storage permission is the user's to grant in Termux;
  our app must not assume it.
- **Phantom-process caveat (Android 12+).** Android kills phantom
  (child) processes over 32 across all apps combined, and processes
  using excessive CPU. Long background RUN_COMMAND jobs can be
  killed with `[Process completed (signal 9) - press Enter]` and
  their results lost. Presets that run long jobs must say so, and
  the setup guide must document the escape hatch (Developer options
  → "Disable child process restrictions" on Android 14+; `adb`
  `device_config` / `settings_enable_monitor_phantom_procs` on
  12/12L/13). The Moto G (2025) runs Android 16 — this caveat
  applies on the target device.

## 5. Proposed shape (for the WO-009 build)

```text
TermuxState = Absent | InstalledUnconfigured | Ready
  // Absent: no com.termux package. InstalledUnconfigured: package
  // present but permission missing or allow-external-apps unconfirmed.
  // Ready: probe command answered (echo probe) with exit 0.

TermuxPreset = name + commandPath + argumentTemplate(selection)
             + workdirRule + background: Boolean + confirmFirst: true

TermuxIntegration (pure JVM):
  buildRunCommandIntent(preset, selection, workdir) -> Intent
    // action com.termux.RUN_COMMAND, component RunCommandService,
    // extras from TermuxConstants (MIT); validates command path is
    // absolute, arguments under the size limits, workdir set.
  isTermuxInstalled(packageManager) -> Boolean
  probeConfiguration() -> TermuxState  // via a trivial RUN_COMMAND
  describeSetupGap(state) -> user-facing guidance text

ViewModel: holds TermuxState; preset execution is a user-confirmed
  action (dialog shows the exact command line), never silent.
Screen: "Open terminal here" in the folder menu; presets in the
  selection menu; a Settings → Termux page that shows the three
  checklist items (installed / permission granted /
  allow-external-apps confirmed) with an action button each, and the
  two copy-paste lines for the properties file.
MainActivity: receives RUN_COMMAND results via the PendingIntent
  service; shows stdout/stderr/exit code, or points at the result
  file for large outputs.
```

## 6. Acceptance criteria

1. With Termux installed from F-Droid and both gates set, "Open
   terminal here" opens a Termux session whose working directory is
   the folder shown in the file manager.
2. With Termux absent, every Termux entry shows "Termux not
   installed" with an F-Droid install action — never a crash, never
   a silent no-op.
3. With the permission missing or `allow-external-apps` unset, the
   Settings → Termux page names the exact missing step and offers
   the fix (permission request / copy-paste lines) — it never claims
   to have set the property itself.
4. A background preset's stdout/stderr/exit code reach the user
   (bundle for small outputs, result file for large ones); a killed
   job (phantom-process) is reported as killed, not as success.
5. No preset runs without the user confirming the exact command
   line. No Termux code is in the repo: only the two MIT constant
   files' values (as constants or a dependency on the MIT library)
   may be used.
6. JVM-testable seams (pure-JVM unit tests, no Android needed):
   intent construction (action, component, all extras, absolute
   command path, size limits enforced), permission/availability
   state machine transitions (Absent → InstalledUnconfigured →
   Ready), preset argument substitution (selection paths quoted,
   separator rejection — the repo's existing policy), fallback
   behavior for every non-Ready state.

## 7. Decisions left open (Glenn's call — do not guess)

1. **Pro vs free for the Termux hand-off.** Is "Open terminal
   here" + presets a Pro feature, free, or free with a Pro preset
   pack? D1 (free + 10-day Pro trial) governs the shape; the
   placement of this WO in it is Glenn's call.
2. **Own-SFTP-client later WO.** WO-009 reaches the endpoint via
   Termux. Building our own SFTP client (the full X-plore rival)
   is a separate, much bigger WO — scope, priority, and whether it
   ever happens are Glenn's call. Record it as the later decision,
   not as part of WO-009.
3. **Shizuku stays open and separate.** Shizuku is a third access
   path under its own decision; WO-009 does not touch it, depend
   on it, or pre-empt it.
4. **Preset catalog v1.** Which presets ship first? Suggested:
   Open terminal here + `ssh` to last host + `rsync` folder to
   host — but the catalog is Glenn's call.
5. **Result channel.** PendingIntent bundle (small outputs) vs
   result files (large outputs) — the v0.115 result-file extras
   were not verified in detail; confirm the exact extras on the
   device before building the result path.
6. **"Open terminal here" interactive shape.** Foreground
   RUN_COMMAND with the shell as the command is the specified
   mechanism, but whether the session stays interactive (vs running
   one command and exiting) is device-unverified — confirm on the
   Moto G before promising it in UI copy.
7. **Share-sheet path.** Whether Termux appears as an `ACTION_SEND`
   target is unverified; the spec uses shared-storage placement
   until a device check confirms the share target exists.

## 8. What NOT to adopt

- Any Termux code beyond the two MIT constant files (GPLv3-only
  app code, GPLv3 Termux:API — ideas/spec-only, never copied, never
  depended on in WO-009).
- Termux:API as a WO-009 dependency — RUN_COMMAND is the seam;
  Termux:API needs same-signing-key packaging and adds nothing this
  WO needs.
- Silent command execution — every preset confirms its exact
  command line first.
- Assuming Termux's storage permission, `allow-external-apps`, or
  the Play build — all three are user-side facts the app probes
  and reports, never assumes.
- Reading or writing inside Termux's private home from our app —
  hand-off only, through shared storage or intent results.
- Treating Termux as root, or as a D2 decision — it is neither.

## 9. Verification (Moto G 2025 + Termux from F-Droid)

- Install Termux from F-Droid on the Moto G (2025, Android 16).
  `pkg install openssh rsync`, `termux-setup-storage`, set
  `allow-external-apps=true` + `termux-reload-settings`, grant the
  RUN_COMMAND permission to the file manager.
- Acceptance checks: §6 items 1–5, each against a real folder and
  a real selection; a long background job (e.g. a recursive
  checksum) to observe phantom-process behavior on Android 16;
  an `ssh` preset against Glenn's private endpoint (his call to
  run — the endpoint details are his, never recorded here).
- JVM tests: §6 item 6, run on the VM with the existing Temurin
  JDK 17 toolchain; Android compile + device legs are the laptop /
  Moto G gate (no SDK on the VM).
