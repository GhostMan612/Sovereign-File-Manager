# WO-010 — Own SFTP client (built-in SSH/SFTP browsing + optional shell)

- **Branch:** `docs/blueprint/wo-010-sftp-client`
- **Base:** main `5f15838` ("first commit", 7 Sep 2026)
- **Status:** spec-only design document. No code, no PR build. Written
  8 Dec 2026 as WO-010, distilling REA pass 3 (X-plore network stack)
  and REA pass 4 (Android SSH-client UX) into the one decision Glenn
  has not made yet: whether this repo ever builds its own SFTP client.
  **Nothing in this spec settles that decision.**
- **Sources (behavioral only — no upstream or decompiled source is
  reproduced here):** `docs/rea/rea-pass-3-x-plore-network-2026-12-08.md`
  (§§1, 8, 12–14), `docs/rea/rea-pass-4-ssh-client-2026-12-08.md`
  (§§1–7, 10), `docs/blueprint/wo-009-termux-shell.md` (the Termux
  hand-off this WO would replace or complement). X-plore, JuiceSSH,
  Termius, and Admin Hands are proprietary — IDEAS-ONLY. ConnectBot
  and cbssh are Apache-2.0 — reusable with attribution, as libraries,
  not as copied app code.
- **Target files when built:** a new network module (SFTP client +
  server-bookmark store + host-key store + credential store +
  background-transfer service), `ui/FileBrowserScreen.kt` (remote
  roots in the tree, server add/edit, TOFU dialog),
  `FileBrowserViewModel.kt` (server state, transfer state),
  `FileOperations.kt` + `SafOperations.kt` (copy/move parity through
  the same pipeline), `app/src/main/AndroidManifest.xml` (see §7 —
  this WO overturns the blueprint's no-network rule, which is itself
  a decision).

## 1. Current state — the gap this WO would close

Glenn reaches a private SSH endpoint today through X-plore's SSH
(pass 3 §1) and through the WO-009 Termux hand-off (`ssh` / `sftp` /
`scp` / `rsync` from Termux's packages). Both work. Neither puts
remote files inside this app:

- **No in-app browsing.** The file manager cannot show remote files,
  cannot offer a remote root in the tree, cannot do local↔remote
  copy through the copy service (pass 3 §12, pass 4 §6 — the "full
  gap" row in both).
- **No saved-server model.** Hosts live in Termux's `~/.ssh/config`
  as user-edited text, outside our UI; no discovery, no per-server
  settings, no on-demand credential entry, no bookmark shape.
- **No background transfers that survive Android.** Background
  RUN_COMMAND results cap at 100 KB combined, and long jobs can be
  killed by the Android 12+ phantom-process limit (WO-009 §4).
- **The hand-off wins outright on security surface.** Zero SSH code
  in our repo, no key-storage liability, no LGPL entanglement
  (pass 3 §12, pass 4 §6). A built-in client buys the three gaps
  above and costs a security-critical subsystem to build, audit,
  and maintain. That trade is the decision, not a foregone conclusion.

## 2. Scope options (Glenn's call — sliceable, not all-or-nothing)

The network surface is ~10 subsystems (pass 3 §§1–11: SSH/SFTP+shell,
FTP client, FTP server, SMB, WebDAV, 13 clouds, DLNA, AnyShare, WiFi
sharing, web UI, file sync, Git). A built-in client need not be all
of it. The honest slices, smallest first:

1. **SFTP-browsing-only.** SFTP file browsing as a remote root in the
   tree + saved servers + TOFU + key picker + copy/move parity. No
   shell, no other protocol. This is the smallest honest rival scope
   and the only scope this spec prices in full.
2. **SFTP + shell.** Slice 1 plus an in-app terminal shell. The
   shell half is the weakest reason to build: Termux's terminal is
   fuller (tabs, packages) and already exists, and ConnectBot's
   minimum viable phone terminal (§5.4) is a whole second surface.
   A scope call could be "SFTP browsing only, shell stays a Termux
   hand-off" — that is a legitimate decision, not a deferral.
3. **SFTP + FTP.** Slice 1 plus an FTP/FTPS client (Commons Net,
   Apache-2.0). FTP is the only remote-file protocol besides LAN
   that is FREE in X-plore (not donation-gated).
4. **Full network parity.** Every subsystem in pass 3. A multi-WO
   program, not one WO — each protocol is its own auth model, its
   own credential store, its own failure modes. Do not spec it as
   one WO.

## 3. Library options (licenses verified live 8 Dec 2026)

Libraries are DEPENDENCIES, not copyable code — no library source
goes into the repo. The choice is Glenn's; the recommendation below
is a recommendation only.

| Library | Role | License (verified live) | Notes |
|---|---|---|---|
| SSHJ (`com.hierynomus:sshj`, 0.41.2) | SSH/SFTP/SCP client | Apache-2.0 | **Recommended candidate.** Active, maintained, SFTP + shell. **Terrapin CVE-2023-48795: versions ≤0.37.0 vulnerable — require ≥0.38.0.** Independently corroborated: Total Commander's SFTP plugin 2.94 ships sshj 0.40 — the only shortlist member with a shipped file-manager precedent. |
| cbssh (`connectbot/cbssh`, `org.connectbot.sshlib:sshlib` 0.6.11) | SSH/SFTP/SCP client + shell + port forwarding | Apache-2.0 | Kotlin, actively maintained (pushed 7 Dec 2026), SFTP advertised in the library README. The shortest path to "ConnectBot + files" would be wiring cbssh's SFTP into a UI. **Unverified:** whether cbssh parses PuTTY `.ppk`; whether its SFTP surface (not just its existence) is complete — ConnectBot does not exercise it, so its SFTP quality is unproven in a production file UI. |
| JSch (`com.github.mwiede:jsch` fork) | SSH/SFTP client | New-Style BSD (mwiede fork ISC AND BSD-3-Clause) | Mature alternative; the mwiede fork is the maintained one. |
| Apache MINA SSHD | SSH client (+ server) | Apache-2.0 | Heavier (client + server); overkill for a client-only WO. |
| SMBJ (`com.hierynomus:smbj`) | SMB2/3 client | Apache-2.0 | The permissive SMB2/3 option, if SMB is ever scoped in. jcifs-ng (LGPL) is the fallback-only alternative — same posture as X-plore. |
| Apache Commons Net | FTP/FTPS client | Apache-2.0 | Standard FTP choice, if FTP is ever scoped in. |
| Sardine (`com.github.lookfirst:sardine`) | WebDAV client | **DISPUTED — verify against the repo LICENSE before use.** One comparison says MIT; the author's own 2010 comment says ASF (Apache). | Lightweight, last commit 2023 (v5.1.0). Do not adopt until the LICENSE file is read. Alternative: hand-rolled PROPFIND over OkHttp (X-plore's own shape). |

**License gate, restated:** X-plore's code is proprietary —
ideas/spec-only. JCIFS and Cling are LGPL — ideas-only here. The
Apache-2.0 / BSD / ISC candidates above are the only libraries that
could be depended on directly, each with attribution.

## 4. Host-key TOFU design (the bar: ConnectBot, not X-plore)

Minimum bar is TOFU-with-change-warning, never silent trust.
Security review is MANDATORY before building.

- **First connect (no key stored for that algorithm):** terminal /
  dialog prints "The authenticity of host 'X' can't be established."
  + the fingerprint, then a dedicated verification dialog.
- **Fingerprint display — all four formats at once** (ConnectBot
  `requestHostKeyFingerprintPrompt`): key type and size, **SHA-256
  and MD5 fingerprints**, **OpenSSH randomart ASCII art**, and
  **bubble-babble** phonetic encoding; copy-to-clipboard button for
  the fingerprint. X-plore has a first-connect fingerprint dialog +
  change warning (binary-confirmed, docs-silent) but no documented
  fingerprint formats or per-host key management UI — match
  ConnectBot's display, not X-plore's bare dialog.
- **Known-host store:** accepted keys stored per host in a Room
  `known_hosts` table — host id (FK to hosts, cascade delete),
  hostname, port, algorithm, raw key blob. Keyed by host, not by
  hostname string. Multiple keys per algorithm allowed (explicitly
  for key rotation); saving dedups only on the exact same key
  bytes. Temporary hosts (one-shot `ssh://` intents) never persist
  keys.
- **Key changed:** loud warning — `@@@@` border around "WARNING:
  REMOTE HOST IDENTIFICATION HAS CHANGED!" + the man-in-the-middle
  text — then a yes/no prompt "Are you sure you want to continue
  connecting?" Accepting saves the new key; declining aborts with
  "Host key verification failed."
- **Known-hosts management UI per host:** list trusted keys
  (algorithm shown), delete one key ("The key for %s will need to
  be verified again the next time you connect."), **import** a
  trusted host public key by pasting the complete OpenSSH public
  key ("ssh-ed25519 AAAA…" — "A fingerprint alone cannot be
  imported"), and a host-list "Forget host keys" action.
- **Reconnect policy:** never auto-reconnect on auth failure
  (looping would lock accounts); on session exit with unread
  output, show a reconnect overlay instead of closing.

## 5. Credential + key storage design

- **Saved passwords:** per-host, in a private `SharedPreferences`
  file, keyed by host UUID, encrypted with **AES-256-GCM** under a
  key held in Android Keystore (ConnectBot's shape: alias
  `connectbot_password_key`, 256-bit, 12-byte IV, 128-bit tag).
  Saved passwords are explicitly excluded from host exports. A
  saved password is tried once per connection attempt (a
  per-transport set tracks which host IDs have already had their
  saved password tried, so a wrong saved password does not loop).
  Deleting a host deletes its saved password.
- **Private keys:** private key as a BLOB in a Room `pubkeys` table.
  Storage types: EXPORTABLE (encrypted blob in DB), ANDROID_KEYSTORE
  (alias only in DB, material never leaves hardware), FIDO2 resident
  key, PIV. **Passphrases are never persisted** — only used to unlock
  a key into the in-memory cache. Encrypted startup keys are never
  unlocked silently — the service surfaces a passphrase prompt.
- **KDF — modern, not ConnectBot's.** ConnectBot's EXPORTABLE
  encryption is passphrase-derived PBE with an 8-byte salt and
  **1000 iterations** (the old PKCS#5 recommendation). That is a
  known weakness to improve on: use a modern KDF (Argon2id or
  PBKDF2 with a current iteration count — the exact choice is part
  of the security review, not this spec). Unencrypted keys are
  stored as raw PKCS#8 bytes in the DB in ConnectBot — do not copy
  that either; unencrypted-at-rest private keys need a decision.
- **Key generation / import:** in-app generation (RSA/EC/Ed25519;
  entropy-gathering dialog); import from file (system picker) or
  paste; formats PEM, PKCS#8, OpenSSH private keys. **PuTTY (.ppk):
  ConnectBot shows no evidence of it; X-plore and Termius accept
  it — the gap must be closed deliberately either way.** Whether
  cbssh itself parses `.ppk` is unverified (pass 4 U-14).
- **Ed25519 acceptance: unverified for X-plore and for TC's SFTP
  plugin** (pass 3 §16, pass 4 U-5). Do not claim it until tested.
- **Biometric keys:** generate RSA (4096) or EC (256) directly in
  Android Keystore, StrongBox attempted; signing requires a
  BiometricPrompt with a CryptoObject per operation; RSA and EC only
  (no Ed25519 biometric keys); new biometric enrollment invalidates
  the key and the user is told to generate a new one. Fingerprint-
  unlocked saved passwords are optional — X-plore has them,
  ConnectBot does not gate passwords biometrically.
- **Per-key backup control:** an `allowBackup` flag; a custom
  `BackupAgent` excludes keys flagged non-backup from Android
  backups.
- **Auth methods at connect:** publickey (any loaded key, or one
  specific key per host), keyboard-interactive, password; SSH agent
  forwarding per host (never / always / per-use confirmation).

## 6. Server model, UI surfacing, and transfer service

- **Server bookmark model** (pass 3 §8, pass 4 §10): `{type,
  name/address[:port], username, password, options}` per protocol;
  saved collections per type (`FtpServers` / `SftpServers` /
  `LanServers` / `GitServers`); add/edit server with validation
  ("Missing server name", "Server address not set"); ConnectBot's
  Room-host shape adds nickname, per-host color/profile, stay-
  connected, jump-host id, sort/duplicate/export, temporary hosts.
- **Remote roots in the tree:** network roots beside local storage
  in the main tree (X-plore: "Besides storage of your device, it
  shows also LAN, FTP, SFTP, Web storage, App manager, Git and
  DLNA"). Remote roots are first-class filesystem roots for
  copy/move — local↔remote copy/move goes through the same copy
  service (progress / cancel / conflict), or it feels second-class.
  TC's SFTP plugin is the thinnest viable surfacing: a saved-
  connection list + a browsable remote root in one panel + the
  normal copy pipeline.
- **Copy/move parity:** the WO-002 conflict policy (Overwrite /
  Overwrite-only-if-newer / Rename / Skip + apply-to-all) applies
  to remote destinations through the same outcome type, executed
  through SFTP streams instead of `java.io.File`.
- **Background transfers:** foreground service with a persistent
  notification listing the connected sessions with a Disconnect
  action (ConnectBot's shape: `foregroundServiceType=
  "remoteMessaging"`); a **60-second network-loss grace period**
  ("Network lost, waiting to reconnect…") — resume on the same IP,
  reconnect on a changed IP, disconnect when the grace period
  expires; reconnect-from-notification; WiFi lock held while
  connected. **Sessions do NOT survive process death** — the host
  list with unread-output state is what persists. This is a
  permanent-notification battery commitment Glenn would be signing
  up for, and the single biggest UX gap the hand-off cannot close.
- **Sync (later, if ever):** X-plore's file-sync shape — tasks
  between two folders in different locations, 4 modes (one-way
  copy; one-way full sync; move; bidirectional full sync),
  include/exclude filters with `*`/`?` wildcards, schedules
  (WorkManager-shaped), logs. Sync is a separate WO, not this one.
- **Terminal (only if slice 2 is chosen):** minimum viable phone
  terminal is xterm-256color + UTF-8 + special-keys row + per-host
  font/colors + 140-line scrollback (ConnectBot §1.5). Volume-key
  font size, swipe sessions, per-profile palette. No tabs in
  ConnectBot — swiping is the only session switcher and it is off
  by default.
- **Port forwarding (only if scoped in):** per-host persisted rules
  (Local / Remote / Dynamic SOCKS), auto-start on connect, live
  enable/disable from the console menu, forwards-only host mode
  (no shell).
- **Android limits this WO inherits:** Termius's Android SFTP lives
  with a single-folder scoped-storage grant for local↔remote
  uploads — our client would inherit the same limit. Cleartext
  must be explicitly permitted (`network_security_config.xml`) if
  any cleartext LAN protocol is ever shipped alongside SFTP.

## 7. What this WO overturns (flag, do not silently change)

- **The blueprint's no-network rule.** Phase 0 §1–§2: "no account,
  no cloud, no telemetry, no ads, no network calls (the manifest
  declares no `INTERNET` permission)" and "Cloud storage,
  SMB/FTP/WebDAV, or any network file access" is a non-goal. A
  built-in SFTP client needs `INTERNET` + `ACCESS_NETWORK_STATE` +
  foreground-service permissions and overturns that non-goal.
  Building it is a deliberate reversal of a Phase 0 posture, not
  an incremental addition — Glenn's call, recorded here so it is
  not missed.
- **The WO-009 hand-off stays valid either way.** WO-009 gets Glenn
  to the endpoint today with zero SSH code. If WO-010 is built, the
  Termux hand-off remains the zero-liability fallback and the shell
  option; if WO-010 is never built, WO-009 is the whole answer.

## 8. Pro / free placement options (Glenn's call)

D1 is free + 10-day Pro trial + paid Pro. Where SFTP sits in it is
undecided. The observed seams:

- **X-plore:** SSH file transfer + shell are premium (3-beer tier);
  FTP/LAN/cloud/DLNA/file sync are free.
- **Termius:** SSH + SFTP free on Starter (commercial use allowed);
  the paywall is the E2E cloud vault that syncs hosts/keys across
  devices ($10/user/month billed yearly). The monetizable seam is
  sync, not SFTP.
- **JuiceSSH (warning, not a model):** delisted 11 Dec 2025, last
  release Feb 2021, official site gone, Play listing 404s — and Pro
  buyers report the server-side license check failing so "Already
  Purchased" no longer restores. **If our own SFTP client is ever
  paywalled, the unlock must not depend on a vendor license server
  that can disappear** — on-device purchase state, not a vendor
  check.

## 9. Acceptance criteria (when built — not now)

- [ ] A saved SFTP server appears as a root in the tree; browsing
      it lists remote files; copy local↔remote works through the
      same copy service with progress / cancel / conflict dialog.
- [ ] First connect shows the TOFU dialog with all four fingerprint
      formats; a changed host key shows the `@@@@` warning and
      blocks until the user confirms.
- [ ] Saved passwords are Keystore AES-256-GCM, excluded from host
      exports, deleted with the host; key passphrases are never
      persisted; the KDF is modern (not 1000-iteration PBE).
- [ ] A background transfer survives a network drop inside the
      60-second grace period and reports honestly when it does not.
- [ ] No `INTERNET` permission is added until the scope decision
      ( §2) and the §7 reversal are both Glenn's explicit calls.
- [ ] JVM tests for the pure seams (bookmark model, TOFU decision
      logic, conflict outcomes on remote destinations) pass on the
      VM; Android compile + device legs are the laptop / Moto G gate.

## 10. Device tests (Moto G 2025 — Glenn's call to run)

- SFTP browsing + a local↔remote copy against Glenn's private
  endpoint (his call to run — endpoint details are his, never
  recorded here).
- Ed25519 key acceptance (unverified for X-plore and TC's plugin —
  test ours directly).
- A long background transfer across a network drop (grace-period
  behavior on Android 16).
- The single-folder scoped-storage upload limit (Termius's limit —
  confirm it applies to our client too).

## 11. Decisions left open (Glenn's call — do not guess)

1. **Scope:** SFTP-browsing-only vs SFTP+shell vs SFTP+FTP vs full
   network parity (§2). Recommendation: SFTP-browsing-only is the
   smallest honest rival scope; the shell half is the weakest reason
   to build.
2. **Shell included, or shell stays a Termux hand-off?** (New sub-call
   from pass 4.)
3. **Library choice:** SSHJ (recommended, ≥0.38.0 for Terrapin) vs
   cbssh vs JSch vs MINA SSHD (§3). SSHJ has the only shipped
   file-manager precedent (TC plugin, sshj 0.40); cbssh has the only
   shipped phone-terminal precedent (ConnectBot) but unproven SFTP.
4. **Pro vs free placement** (§8): X-plore's seam (SSH paid) vs
   Termius's seam (SFTP free, sync paid).
5. **Key-storage design details** (§5): the modern KDF choice, and
   whether unencrypted-at-rest private keys are ever permitted.
6. **PuTTY `.ppk` support:** close the gap deliberately — accept
   (X-plore/Termius) or decline with a reason (ConnectBot has no
   evidence of it; cbssh unverified).
7. **The §7 reversal:** adding `INTERNET` and overturning the
   no-network non-goal.
8. **FMP/Cx SFTP-client UI gap (pass 4 U-10):** pass 2 did not map
   it and pass 4 did not re-research it. Whether FMP even ships an
   SFTP client is unestablished — one targeted pass closes the last
   file-manager surfacing unknown, if Glenn wants the rival case
   complete before deciding.

## 12. What NOT to adopt

- Silent trust of host keys, ever — TOFU-with-change-warning is the
  minimum bar.
- ConnectBot's 1000-iteration PBE, or unencrypted-at-rest private
  keys without a decision.
- A Pro unlock that depends on a vendor license server (JuiceSSH
  lesson).
- Sardine before its LICENSE is read (disputed — §3).
- Any X-plore / ConnectBot / Termius code copied into the repo:
  proprietary apps are ideas-only; Apache-2.0 libraries are
  dependencies with attribution, not copied source.
- Building the server side (WiFi sharing :1111, PC web UI, FTP
  server :2222) to rival a server before the client decision is
  settled — the hand-off (Termux `sshd`) already covers Glenn's
  use case without our app serving anything on the LAN.
- Whole-file-in-memory content handling, silent auto-rename on
  conflict, or any dialog that blocks a background job thread
  waiting for a user (see WO-002 / WO-003 specs).

## 13. Unverified items carried from the passes (do not assert)

- Ed25519 key acceptance (X-plore, TC plugin); SSH cipher/KEX lists;
  whether X-plore's stored private keys are encrypted at rest; SFTP
  resume; concurrent transfers; SSH config files, agent/port
  forwarding, jump hosts.
- Termius host-key verification UX from official docs (U-1);
  Admin Hands host-key UX and pricing (U-2, U-3); TC plugin
  host-key UX (U-6); FMP/Cx SFTP-client UI existence (U-10);
  Termius Android single-folder grant details (U-11).
- cbssh PuTTY parsing (U-14) and SFTP surface completeness (U-20);
  ConnectBot runtime behavior (no build, no run — U-13).
