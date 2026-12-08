# REA Pass 4 — Android SSH-Client UX Deep-Dive (Sovereign File Manager)

- **Date:** 8 Dec 2026 (Glenn approved ~16:39 CST, tapped "Run the SSH-client REA next")
- **Target:** how real Android SSH clients behave for a human — the CLIENT UX half of the own-SFTP-client decision (pass 3 §14, still undecided)
- **Scope:** ConnectBot (primary open-source candidate) + Termux OpenSSH baseline (what WO-009 already gives Glenn) + proprietary clients as behavioral references + how file managers surface SSH. Pass 3 §13 already settled the LIBRARY shortlist (SSHJ Apache-2.0 recommended ≥0.38.0 for Terrapin, JSch BSD, MINA SSHD Apache-2.0; Sardine disputed) — **not re-done here**, except for one addition in §5.
- **Status:** research only. No code copied into the repo, no builds, commits, pushes, PRs, or merges from this pass. ConnectBot and cbssh are Apache-2.0 (verified live, §1.0) — reusable with attribution. X-plore, JuiceSSH, Termius, Admin Hands are proprietary — ideas-only.
- **Reports it builds on:** `rea-pass-3-x-plore-network-2026-12-08.md` (§§1, 8, 12–14), `rea-pass-2-2026-12-07.md` (§§3.7, 3.11), `rea-pass-2-work/specs/wo-009-termux-shell-spec.md` (WO-009, read fully before this pass).
- **Worker files (research evidence, not repo content):** `~/workspace/file-manager/rea-pass-4-work/worker-a-connectbot.md` (9 areas, license block, evidence scratch `scratch-connectbot/` with ~55 API-fetched files), `worker-b-termux-proprietary-surfacing.md` (Termux baseline, proprietary clients, surfacing).

## Method

- **Worker A (ConnectBot):** GitHub API data route only (`gh api`). No clone/fetch/checkout. Behavior described from the README, `strings.xml`, and the UX-relevant source files — no source code pasted, identifiers and file paths only. License verified by reading the LICENSE file at a stated commit (SHA below); coordinator re-verified the license identity and commit via the API.
- **Worker B (Termux + proprietary + surfacing):** live Termux docs (wiki, termux-packages, OpenBSD man pages — Termux ships stock upstream OpenSSH, so the man page is the behavior spec), official docs + Play listings only for proprietary clients (no reviews/forums as evidence; third-party guides labeled where they corroborate, and the point stays unverified). No APK downloads, no decomp. File-manager surfacing cited from passes 2–3, not re-researched.
- **Coordinator (this pass):** verified ConnectBot/cbssh licenses live via the API; synthesized the two worker reports into this one.

## Coverage caveat — read first

- **ConnectBot is covered end-to-end, but behaviorally, not on-device.** No build, no run. Runtime feel (fingerprint rendering, Z-Modem reliability, notification rendering on Android 16, swipe-session feel) is unverified.
- **Proprietary clients are partial by design.** JuiceSSH is dead (delisted, §3.1) and contributes only a cautionary tale. Termius's host-key UX could not be verified from official docs (U-1). Admin Hands has no official docs at all — Play listing only.
- **FMP/Cx SFTP-client UI is an explicit gap (U-10).** Pass 2 mapped FMP's server services and bookmarks but never its SFTP-client UI, and this pass did not re-research it. Whether FMP even ships an SFTP client is unestablished. X-plore (pass 3) remains the only file manager in this program with a mapped SFTP-client UI.
- **Where docs and code disagree, the code wins** (same rule as pass 3). Third-party guides are corroboration only, never evidence.

## 0. License verification — VERIFIED LIVE

| Item | Value |
|---|---|
| ConnectBot | **Apache-2.0** — LICENSE blob SHA `d645695673349e3947e8e5ae42332d0ac3164cd7` (11,358 bytes, opens "Apache License / Version 2.0, January 2004"), verified at HEAD commit `14f7147dc9fc7588b51b0547d4bb44657b0cde61` ("feat: add search to Settings screen", 8 Dec 2026). Repo metadata `license.key: apache-2.0`. Public, not archived, pushed 8 Dec 2026. Coordinator re-verified via API: `license.spdx_id = Apache-2.0`, commit SHA + message match. |
| cbssh (`connectbot/cbssh`, the SSH engine library, `org.connectbot.sshlib:sshlib` 0.6.11) | **Apache-2.0** — LICENSE blob `261eeb9e…` (11,357 bytes), pushed 7 Dec 2026. Coordinator re-verified via API: `license.spdx_id = Apache-2.0`. README: "a Kotlin SSH client library for authentication, interactive shells, SFTP, and port forwarding." |

**Verdict: both Apache-2.0, permissive, usable in our MIT repo with attribution.** The cbssh license matters because §1.8 shows the app does not surface SFTP even though the library offers it.

## 1. ConnectBot (`connectbot/connectbot`, v1.12 in development) — VERDICT: covered

A terminal-only SSH/Mosh/Telnet/local-shell client. No file browser, no SFTP UI (§1.8). Four protocols per host (`ssh`, `mosh`, `telnet`, `local`), plus per-host crypto policy, jump hosts (ProxyJump), FIDO2/PIV hardware keys, and port forwarding. The reference implementation for "how a good Android SSH client behaves" — for the shell half only.

### 1.1 Connection / session management

| Behavior | Evidence |
|---|---|
| Hosts are Room entities (`hosts` table): nickname, protocol, username, hostname, port (default 22), pubkey selector, per-host color, profile, keyboard layout, scrollback, compression, post-login text, stay-connected, quick-disconnect, jump-host id, IP-version preference | `data/entity/Host.kt` |
| Add host via FAB on the host list; full editor screen (connection, authentication, terminal/profile, crypto policy sections); sort by name or color; long-press menu: edit, duplicate, delete, disconnect, edit port forwards, forget host keys | `HostListScreen.kt`, `HostEditorScreen.kt`, `HostListViewModel.kt` |
| Host list shows a per-host status badge: connected (green check), disconnected, unread-output, error/action-required; tapping a disconnected badge explains the state and offers reconnect | `HostListScreen.kt` (~L523–650), `strings.xml` `host_status_*` |
| `ssh://user@host:port/#nickname` intents open a connection; a host not in the database becomes a **temporary host** — connectable, but never persisted, and its host keys are never stored | `AndroidManifest.xml`, `TerminalManager.kt` (~L465), `HostRepository.kt` |
| Export/import hosts (JSON) from the host-list overflow menu; disconnect-all with confirmation | `HostListScreen.kt` menu |
| Per-host "Stay connected" = auto-reconnect if disconnected; "Close on disconnect" = close immediately; console menu has an explicit Reconnect action | `strings.xml` `hostpref_stayconnected_*`, `hostpref_quickdisconnect_*`; `service/DisconnectPolicy.kt` |
| Reconnect policy is deliberate, not blind: **never auto-reconnect on auth failure** ("looping would lock accounts"); on session exit with unread output, show a reconnect overlay instead of closing | `DisconnectPolicy.kt` `decide()` |
| Per-host "want session" toggle: disable to use a host for port forwards only, with no shell | `strings.xml` `hostpref_wantsession_summary`, `Host.kt` `wantSession` |
| Per-host crypto policy: preset (DEFAULT/CUSTOM) plus per-category algorithm expressions (KEX, cipher, MAC, host-key, pubkey) and minimum RSA/DH bits; unknown presets fail closed | `data/entity/HostCryptoConfig.kt` |
| Jump host (ProxyJump): per-host `jumpHostId`; the chain is built as a separate transport with its own host-key verifier | `Host.kt` `jumpHostId`, `transport/JumpHostChain.kt` |
| **Sessions do NOT survive restart.** Bridges live in-memory in `TerminalManager`; `onCreate` only reloads startup keys into memory, it restores no sessions. Hosts, keys, and known hosts persist in Room; after a process death the user reconnects manually. No auto-reconnect-on-restart was found. | `TerminalManager.kt` `onCreate` (~L260–300) |

### 1.2 Host-key verification (TOFU) — the bar to copy

| Behavior | Evidence |
|---|---|
| Accepted keys stored per host in a Room `known_hosts` table: `host_id` (FK to hosts, cascade delete), hostname, port, algorithm, raw key blob. Keyed by host, not by hostname string. Multiple keys per algorithm allowed (explicitly "for key rotation"); saving dedups only on the exact same key bytes. Temporary hosts never persist keys. | `data/entity/KnownHost.kt`, `data/dao/KnownHostDao.kt`, `HostRepository.kt` `saveKnownHost` |
| First connect (no key stored for that algorithm): terminal prints "The authenticity of host 'X' can't be established." + "Host %s key fingerprint is %s", then a dedicated verification dialog | `transport/SSH.kt` `ConnectBotHostKeyVerifier.verify()`; `strings.xml` `host_authenticity_warning` |
| Fingerprint dialog shows, **all at once**: key type and size, **SHA-256 and MD5 fingerprints**, **OpenSSH randomart ASCII art**, and **bubble-babble** phonetic encoding; copy-to-clipboard button for the fingerprint | `service/TerminalBridgePrompts.kt` `requestHostKeyFingerprintPrompt`; `strings.xml` `host_key_verification_title` |
| On a known host, a matching key prints "Verified host '%s' key: %s" and connects silently | `strings.xml` `terminal_sucess`, `SSH.kt` (~L316) |
| Key changed: loud warning banner in the terminal — `@@@@` border around "WARNING: REMOTE HOST IDENTIFICATION HAS CHANGED!" + "IT IS POSSIBLE THAT SOMEONE IS DOING SOMETHING NASTY! / Someone could be eavesdropping on you right now (man-in-the-middle attack)!" — then a yes/no prompt "Are you sure you want to continue connecting?" Accepting saves the new key; declining aborts with "Host key verification failed." | `strings.xml` `host_verification_failure_warning_header`, `prompt_continue_connecting`; `SSH.kt` (~L350–385) |
| Known-hosts management UI per host: list trusted keys (algorithm shown), delete one key ("The key for %s will need to be verified again the next time you connect."), **import** a trusted host public key by pasting the complete OpenSSH public key ("ssh-ed25519 AAAA…" — "A fingerprint alone cannot be imported"), and a host-list "Forget host keys" action | `ui/screens/knownhostlist/KnownHostListScreen.kt`; `strings.xml` `known_hosts_*`, `list_host_forget_keys` |

**Comparison:** the most complete TOFU implementation of the three. X-plore (pass 3 §1) has a first-connect fingerprint dialog + change warning, but no documented fingerprint formats or per-host key management UI. Termux relies on OpenSSH `known_hosts` outside any app UI. ConnectBot's four-format fingerprint display and out-of-band import path are the bar to copy.

### 1.3 Key generation / import

| Behavior | Evidence |
|---|---|
| In-app generation: RSA 1024–16384 bits (default 2048); DSA fixed 1024; EC 256/384/521 (default 384); Ed25519; ML-DSA-44/Ed25519 post-quantum hybrid (offered only when a provider for it exists) | `GeneratePubkeyViewModel.kt` `KeyType` enum; `util/SshKeyType.kt` |
| Entropy gathering: a dialog asks the user to move a finger randomly over a box before generation | `GeneratePubkeyScreen.kt` (`EntropyGatherDialog`) |
| Generated keys can be passphrase-protected at creation (enter + confirm); "Confirm before use" toggle prompts for approval on every use; "Unlock at startup" toggle loads the key into memory when the service starts (disabled with a warning for encrypted keys) | `GeneratePubkeyViewModel.kt`; `PubkeyEditorScreen.kt` |
| Import from file (system file picker, max 32 KB) or paste from clipboard; nickname defaults to the filename | `PubkeyListScreen.kt` (`importKeyFromUri`, `importKeyFromText`); `PubkeyListViewModel.kt` |
| Import formats: **PEM, PKCS#8, and OpenSSH** private keys, decoded by cbssh. Encrypted imports prompt for the passphrase, with an option to re-encrypt for storage (same or new password). | `PubkeyListViewModel.kt` `parseKeyBytes`, `decryptAndImportKey` |
| **PuTTY (.ppk): no evidence anywhere.** Zero occurrences of "putty"/"ppk" in all fetched app source and strings. Do not claim PuTTY import works. (Whether cbssh itself parses PuTTY was not checked — the app's import path does not use it.) | grep over `scratch-connectbot/` |
| Key storage: private key as a BLOB in the Room `pubkeys` table. Four storage types: EXPORTABLE (encrypted blob in DB), ANDROID_KEYSTORE (alias only in DB, material never leaves hardware), FIDO2_RESIDENT_KEY (credential ID + public key only), PIV (public key + slot only). | `data/entity/Pubkey.kt`, `data/entity/KeyStorageType.kt` |
| EXPORTABLE encryption: passphrase-derived PBE — 8-byte salt, **1000 iterations** (the old PKCS#5 recommendation). Unencrypted keys are stored as raw PKCS#8 bytes in the DB. Export/copy in OpenSSH, PEM, or encrypted form is allowed for EXPORTABLE keys only. | `util/PubkeyUtils.kt` (`SALT_SIZE = 8`, `ITERATIONS = 1000`) |
| Per-key backup control: `allowBackup` flag; a custom `BackupAgent` excludes keys flagged non-backup from Android backups | `Pubkey.kt` (`allowBackup`), `service/BackupAgent.kt` |
| Auth methods at connect: publickey (any loaded key, or one specific key per host), keyboard-interactive, password; SSH agent forwarding per host (never / always / per-use confirmation "Allow remote host to use key 'X'?") | `transport/SSH.kt` `authenticate()` (~L408–530) |
| Hardware keys: FIDO2 resident keys over USB/NFC (sk-ecdsa / sk-ed25519, PIN prompt with attempts-remaining) and PIV/YubiKey slots; both sign only when the token is present | `fido2/`, `piv/`, `transport/SSH.kt` |
| Biometric keys: generate RSA (4096) or EC (256) directly in Android Keystore, StrongBox attempted; signing requires a BiometricPrompt with a CryptoObject per operation; RSA and EC only (no Ed25519 biometric keys); new biometric enrollment invalidates the key and the user is told to generate a new one | `util/BiometricKeyManager.kt` |

**Comparison:** Termux keeps keys in `~/.ssh` and the file manager never touches them — zero key-storage liability, but zero in-app key UX. ConnectBot is the opposite pole: full key lifecycle inside the app. The adoptable middle is ConnectBot's storage shape (Room blob + passphrase PBE + Keystore biometric option), with the 1000-iteration PBE as a known weakness to improve on, and PuTTY import as a gap to close (X-plore accepts PuTTY; ConnectBot shows no evidence of it).

### 1.4 Port forwarding UI

| Behavior | Evidence |
|---|---|
| Per-host forwarding rules in a Room `port_forwards` table (FK to host, cascade delete): nickname, type, source address + port, destination address + port, `startEnabled` (default true) | `data/entity/PortForward.kt` |
| Three types: Local, Remote, Dynamic (SOCKS) | `strings.xml` `portforward_local/remote/dynamic`; `arrays.xml` `list_portforward_types` |
| Editor fields: nickname (placeholder "Internal Webserver"), type dropdown, source port (validated 1–65535), source-address picker (localhost / 127.0.0.1 / ::1 / all / 0.0.0.0 / ::), destination as `host:port` (placeholder "localhost:80", format-validated) | `PortForwardEditorScreen.kt`; `SourceAddressOption.kt` |
| Auto-start: every rule with `startEnabled` is enabled automatically when the connection comes up; the terminal prints "Enable port forward: <nickname> (<type>)" per rule. Live management: forwards can be enabled/disabled while connected from the console menu; removing a forward disables it first. | `transport/SSH.kt` (~L929–933, ~L1562–1580) |
| A host with "want session" off is a forwards-only host — no shell, just the tunnels | §1.1, `hostpref_wantsession_summary` |

**Comparison:** Termux `ssh -L/-R/-D` does all of this from the command line with no UI. ConnectBot's per-host persisted rules with auto-start on connect are the UX to copy; nothing here is hard, but it is a whole second settings surface (list + editor + live toggle) on top of the shell.

### 1.5 Terminal emulation (behavioral only)

| Behavior | Evidence |
|---|---|
| Emulator is the separate `termlib` library (0.4.0); default emulation `xterm-256color`, UTF-8; per-profile color schemes (incl. Solarized light/dark), bold-as-bright toggle, font family/size/weight | `README.md` (termlib); `data/entity/Profile.kt` |
| Full per-profile palette editor (foreground/background + 16 ANSI colors), downloadable fonts from Google Fonts, per-host color tag on the list | `ui/screens/colors/`, `util/TerminalFont*.kt` |
| Font size: volume keys can change it (preference, default behavior), plus Ctrl+Shift+= / Ctrl+Shift+− on hardware keyboard, plus a font-size notice showing current size and terminal dimensions (columns × rows) with a save-to-profile action | `ConsoleScreen.kt` (`handleVolumeKey`, `FontSizeNotice`) |
| Special keys: dedicated on-screen special-keys row (Tab, Esc, Ctrl, Alt, arrows, function keys via a catalog), optional "always visible" setting, IME toggle key for CJK composition, Ctrl+Alt-as-Meta option per host, Del-key choice per profile | `terminal/TerminalKeyCatalog.kt`; `ui/components/TerminalKeyboard.kt`, `KeyboardGrid.kt` |
| Copy/paste: text selection, Ctrl+Shift+C / Ctrl+Shift+V on hardware keyboards, paste button in the console UI | `ConsoleScreen.kt` (`copySelection`, `pasteClipboardContents`) |
| Scrollback: 140 lines default, per-host override and a global preference | `Host.kt` `scrollbackLines = 140`; `TerminalManager.kt` `getScrollback()` |
| URL scanning: the terminal can scan the current view for URLs and present them in a dialog; inline images supported with a per-profile policy (ask / always / never); bell triggers vibration, sound, and/or a notification | `TerminalBridge.kt` `scanForURLs()`; `Profile.kt` `inlineImages = "ask"` |
| Resize: terminal resizes with the window; a resize dialog and optional forced rows/columns per profile | `ConsoleScreen.kt` (`ResizeDialog`); `Profile.kt` `forceSizeRows/forceSizeColumns` |
| Post-login automation: per-host post-login text and an automation system (send text / send special key / wait-for-output / disconnect) | `Host.kt` `postLogin`; `service/automation/` |
| Multi-session: no tab bar — swipe horizontally between sessions (opt-in preference), session count shown, each session keeps its own scrollback and bell state | `ConsoleScreen.kt` (`sessionSwipeNavigation`) |
| What it does poorly (from reading, not from running it): no tabs — swiping is the only session switcher and it is off by default; default scrollback is small (140 lines); default font size is small (10); the terminal is the whole app, so there is no way to act on files, no split-screen/panes, and no mouse support evidenced | `ConsoleScreen.kt`, `Host.kt`, `Profile.kt` |

**Comparison:** Termux's terminal is a full terminal app with tabs, its own font/keys handling, and package-managed tools; ConnectBot's terminal is narrower but more phone-shaped (swipe sessions, volume-key font size, special-keys row, per-host profiles). For our file manager, the terminal is a secondary surface — ConnectBot shows the minimum viable phone terminal is: xterm-256color + UTF-8 + special-keys row + per-host font/colors + 140-line scrollback.

### 1.6 Background sessions

| Behavior | Evidence |
|---|---|
| `TerminalManager` is a foreground service (`foregroundServiceType="remoteMessaging"`) holding all live sessions; a persistent notification lists the connected sessions with a Disconnect action; tapping it returns to the app | `AndroidManifest.xml`; `service/ConnectionNotifier.kt` |
| Per-session notifications for bell and connection-loss events, each with actions: mark seen, mute bells, and **reconnect from the notification** | `ConnectionNotifier.kt` (~L259–281); `TerminalManager.kt` `reconnectFromNotification` (~L958) |
| Network loss does not kill the session immediately: a **60-second grace period** ("Network lost, waiting to reconnect…"). If connectivity returns with the same IP the session resumes; if the IP changed it reconnects; if the grace period expires it disconnects ("Network not restored, disconnecting…") | `TerminalBridge.kt` (~L1508, `networkGracePeriodJob`); `TerminalManager.kt` `onConnectivityRestored` (~L1045–1100) |
| WiFi lock held while connected (preference, default on) so WiFi does not sleep mid-session; connectivity monitoring is a dedicated `ConnectivityMonitor` | `TerminalManager.kt` `onCreate`; `service/ConnectivityMonitor.kt` |
| Background support is independent of notification permission: connections keep running in the background even if notifications are blocked or connection alerts are off | `strings.xml` `connection_alert_permission_message` |
| App-restart behavior: sessions do **not** survive process death (§1.1). The service restarts fresh, reloads startup keys into memory, and the user reconnects. | `TerminalManager.kt` `onCreate`, `_disconnectedFlow` |

**Comparison:** the Termux hand-off's background story is the weak leg — RUN_COMMAND results cap at 100 KB combined and long background jobs can be killed by the Android 12+ phantom-process limit. ConnectBot's foreground-service + grace-period + reconnect-queue design is the correct shape for a built-in client, and it is the single biggest UX gap the hand-off cannot close. Note the cost: a permanently-running foreground service with a persistent notification, which is a battery/UX commitment Glenn would be signing up for.

### 1.7 Credential storage

| Behavior | Evidence |
|---|---|
| **Passwords ARE stored.** Per-host saved passwords live in a private `SharedPreferences` file (`secure_host_passwords`), keyed by host UUID, encrypted with **AES-256-GCM** under a key held in Android Keystore (alias `connectbot_password_key`). Saved passwords are explicitly excluded from JSON host exports. | `util/SecurePasswordStorage.kt` (Keystore AES/GCM/NoPadding, 256-bit, 12-byte IV, 128-bit tag) |
| Host editor has a password field with "Store login password securely for automatic authentication" and a "Clear saved password" button; a saved password shows as "Password (unchanged)". Deleting a host deletes its saved password. | `strings.xml` `hostpref_save_password_summary`; `HostRepository.kt` `deleteHost` |
| A saved password is tried once per connection attempt (a per-transport set tracks which host IDs have already had their saved password tried, so a wrong saved password does not loop) | `transport/SSH.kt` `savedPasswordsTried` (~L204) |
| **Key passphrases are never persisted** — only used to unlock a key into the in-memory cache. The global "Remember keys in memory" preference (default ON) keeps unlocked keys in memory until the backend service is terminated. Encrypted startup keys are never unlocked silently — the service surfaces a passphrase prompt for them at startup. | `strings.xml` `pref_memkeys_title/summary`; `service/StartupKeyLoader.kt` |
| Biometric unlock: **yes, but for keys, not for passwords or the app.** Biometric-protected Keystore keys require a biometric prompt (CryptoObject) per signing operation; there is no biometric gate on saved passwords and no app-lock/biometric-unlock of the app itself evidenced. Enrolling new biometrics invalidates Keystore keys, and the app tells the user to generate a new key. | `util/BiometricKeyManager.kt`; `strings.xml` `terminal_auth_biometric_invalidated` |
| Username is stored in plaintext in the host row (it is not a secret); the private-key passphrase is never stored; agent forwarding can be set to require per-use confirmation. | `Host.kt`, §1.3 |

**Comparison:** the hand-off stores nothing — credentials live in Termux. ConnectBot's Keystore-GCM saved-password store is the adoptable pattern for our client (it is the same shape X-plore uses for fingerprint-unlocked passwords, pass 3 §1, minus the biometric gate on passwords, which ConnectBot does not have).

### 1.8 File-transfer affordance — COVERED (negative finding, verified)

| Behavior | Evidence |
|---|---|
| **No SFTP. No scp. No file browser.** The literal string "sftp" occurs **zero times** in the fetched app source, in `strings.xml` (177 KB), and in `CHANGELOG.md`. There is no file-transfer screen, no remote file listing, no download/upload UI anywhere in the app. | grep over `scratch-connectbot/` (all `.kt`, `.xml`, `.kts`, `CHANGELOG.md`) |
| The library underneath (cbssh 0.6.11) advertises SFTP in its README, but the app does not surface it — the capability exists one layer down and is unused by this UI. | `README.md` ("ConnectBot SSH (cbssh) — a Kotlin SSH client library for authentication, interactive shells, SFTP, and port forwarding") |
| The **only** file transfer is **Z-Modem**, opt-in via a global setting ("Enable Z-Modem transfers — Detect remote file upload and download requests over SSH and Telnet"). When the remote side starts an `rz`/`sz` transfer, the app opens a system file/folder picker, shows a progress dialog ("%s: %d / %d bytes") with a cancel button, and reports failure in a dismissible dialog. The picker times out after 120 s. | `strings.xml` `pref_zmodem_*`, `zmodem_*`; `service/ZmodemController.kt`; `ui/screens/console/ZmodemTransferDialog.kt` |
| Z-Modem works over SSH and Telnet, i.e. it is a terminal side-channel, not a filesystem operation — files move one at a time through the terminal session, with no browsing, no queue, no resume evidenced. | `ZmodemController.kt`, `strings.xml` `pref_zmodem_summary` |

**Decision impact:** ConnectBot confirms the believed terminal-only shape. It cannot be the model for the file-transfer half of our client at all — it is the model for the shell half only. The interesting consequence is that its own SSH library (cbssh, Apache-2.0) already implements SFTP, so the shortest path to "ConnectBot + files" would be wiring cbssh's SFTP into a UI, not adopting a different SSH library. That is a library-evaluation note (§5), not a claim about this app.

## 2. Termux OpenSSH baseline — what WO-009 already gives Glenn — VERDICT: covered

WO-009 reaches Glenn's private endpoint through Termux's packages instead of our own client: `ssh` / `sftp` / `scp` from `pkg install openssh`, `rsync` from the separate `pkg install rsync` package. This section is the live-doc verification of that baseline, so the built-in client decision can be priced against it.

### 2.1 Interactive behavior (ssh / scp / sftp)

| Fact | Evidence |
|---|---|
| `ssh user@host` (port 22 default), `ssh -p 8022 user@host` for a custom port; password auth or `-i id_rsa` key auth; interactive `ssh` runs in the foreground Termux session — full shell, user types in the session; batch `sftp`/`rsync` run background with results to files | Termux wiki, Remote Access (https://wiki.termux.com/wiki/Remote_Access, fetched 8 Dec 2026); WO-009 §2.4 |
| `scp file user@host:/dest/` and interactive `sftp user@host` both ship in the `openssh` package | Wiki Remote Access, "Using the SFTP" |
| `sftp` interactive commands: `cd`, `ls`, `get`, `put`, `mkdir`, `rm`, plus `reget`/`reput` (resume), `chmod`, `chown`, `chgrp`, `ln`, `df`, `copy`/`cp` (server-extension-gated), recursive `get`/`put -R` | OpenBSD `sftp(1)` man page (https://man.openbsd.org/sftp, fetched 8 Dec 2026) — Termux ships stock upstream OpenSSH, so the man page is the behavior spec |
| `rsync -av /sdcard/DCIM/ user@host:~/Pictures/Android/` over the ssh transport; `-e 'ssh -p 8022'` for a custom port | Wiki Remote Access, "Rsync" |
| Mosh is a separate package (`pkg install mosh`), client + server both needed | Wiki Remote Access, "MOSH" |
| Termux `openssh` is stock upstream OpenSSH with Termux path adjustments only (sysconfdir `$PREFIX/etc/ssh`, default PATH, pid dir); current recipe version **10.6p2** in termux-packages master (10.5p1 in the 2026-09-22 index) | termux-packages `packages/openssh/build.sh` via https://termdex.dev/tools/termux (read 2026-11-25) |

### 2.2 `~/.ssh` layout — keys, config, known hosts

| Fact | Evidence |
|---|---|
| User client config: `$HOME/.ssh/config` (standard OpenSSH; per-host alias, `IdentityFile`, port, user). System config: `$PREFIX/etc/ssh/ssh_config` (+ `ssh_config.d/*.conf` includes) | termux-forge SSH doc; OpenBSD `ssh_config(5)` (https://man.openbsd.org/ssh_config) |
| Keys live in Termux's `~/.ssh` (`/data/data/com.termux/files/home/.ssh`) — app-private to Termux; our app cannot read it (WO-009 §4: hand-off only, no direct read). `ssh-keygen` with no `-t` defaults to **Ed25519** — matches the masterbook P6 Ed25519 call in WO-009 | termux-forge SSH doc; WO-009 §§2.4, 4 |
| `ssh-copy-id [-p port] [-i key] user@host` installs the public key on the remote host; manual alternative is appending to the remote `~/.ssh/authorized_keys` | Wiki Remote Access, "Setting up public key authentication" |
| Host keys are stored in `~/.ssh/known_hosts`; `~/.ssh/config` must be read/write for the user only, not writable by others | OpenBSD `ssh_config(5)` (`UserKnownHostsFile`, FILES section) |
| Key-file permission discipline is OpenSSH's, not Termux's: private keys must not be group/other-accessible (ssh refuses over-permissive keys); `~/.ssh` itself is 700 in the wiki's server-setup examples | Wiki Remote Access; OpenBSD ssh_config FILES section |

### 2.3 ssh-agent availability

| Fact | Evidence |
|---|---|
| `ssh-agent` ships in the `openssh` package; a runit service script is prepared under `$PREFIX/var/service/` — with `termux-services` installed, `sv-enable ssh-agent` runs a persistent agent | termux-forge SSH doc; termux-packages PR #24224 discussion (agent service shipped since openssh 9.9p1-5) |
| Per-invocation alternative, no persistent service: wrapper scripts `ssha` / `scpa` / `sftpa` (symlinks to `$PREFIX/libexec/wrap-ssh-agent.sh`) — start the agent if needed, run `ssh-add` if needed, then run `ssh`/`scp`/`sftp` under it. Passphrase is prompted at first run, remembered for subsequent runs | Wiki Remote Access, "SSH Agent"; termux-forge SSH doc |
| Agent does NOT work for Dropbear (wiki: "this does not work for Dropbear") — openssh only | Wiki Remote Access, "SSH Agent" |
| Caveat: the `ssha`/`scpa`/`sftpa` wrappers are described by a Termux maintainer (PR #24224, Apr 2025) as a "band aid solution… haven't been touched in 4 to 6 years", with a stated preference for the runit `ssh-agent` service — the wrappers still ship, but they are legacy, not the recommended path | https://github.com/termux/termux-packages/pull/24224 |

### 2.4 Key storage on device

| Fact | Evidence |
|---|---|
| Keys are plain files in Termux's app-private home. No Android Keystore involvement, no biometric gate, no hardware-backed storage — protection is the Android app sandbox (UID isolation) plus OpenSSH's file-permission checks plus the optional key passphrase | WO-009 §4; wiki Remote Access |
| Passphrase-protected keys: passphrase is asked per agent start (via `ssha` wrappers) or per use; with the runit agent it is asked once per agent lifetime | Wiki Remote Access, "SSH Agent" |
| The Termux `sshd` (device-as-server) default port is **8022**; password auth is enabled by default in the packaged `sshd_config` and the wiki tells the user to set a password with `passwd` and then disable password auth after key setup. The client side (our WO-009 use) does not run `sshd`. | Wiki Remote Access, "Using the SSH server" |
| No cloud sync of keys exists in Termux — keys are local files on one device; moving them is manual (`scp` of the key file, as the wiki's own server-setup notes do) | Wiki Remote Access (no sync mechanism documented anywhere on the page) |

### 2.5 Host-key verification behavior (OpenSSH itself)

| Fact | Evidence |
|---|---|
| Default `StrictHostKeyChecking=ask`: a new host key is added to `known_hosts` only after the user confirms; ssh **refuses to connect** to a host whose key has changed. `accept-new` auto-adds new keys but still refuses changed ones; `no` auto-adds and allows changed keys (unsafe); `yes` never auto-adds and refuses changed keys | OpenBSD `ssh_config(5)`, `StrictHostKeyChecking` (https://man.openbsd.org/ssh_config, fetched 8 Dec 2026) |
| This is stock OpenSSH TOFU — Termux adds nothing and removes nothing. The verification UX is a terminal prompt ("Are you sure you want to continue connecting (yes/no)?"), not a GUI dialog, and the fingerprint shown is the one the user must compare out-of-band | OpenBSD `ssh_config(5)`; wiki Remote Access (no host-key section at all — the wiki never mentions known_hosts) |
| `UpdateHostKeys` is enabled by default (when the default `UserKnownHostsFile` is in use and `VerifyHostKeyDNS` is off): the server can send replacement host keys after authentication and ssh learns them — graceful key rotation, but only for already-trusted hosts | OpenBSD `ssh_config(5)`, `UpdateHostKeys` |
| `VisualHostKey` (ASCII-art fingerprint) exists but defaults to `no` | OpenBSD `ssh_config(5)`, `VisualHostKey` |

### 2.6 SFTP resume / transfer behavior

| Fact | Evidence |
|---|---|
| Resume exists: `sftp -a` ("attempt to continue interrupted transfers rather than overwriting"), interactive `get -a` / `reget` and `put -a` / `reput`. **Resumption assumes the partial local copy matches the remote copy — if the contents differ, the result is "likely to be corrupt"** (man page, twice). No checksum verification on resume | OpenBSD `sftp(1)` (`-a`, `get`, `reget`/`reput`) |
| Batch mode: `sftp -b batchfile` reads commands from a file; aborts on failure of `get`/`put`/`reget`/`reput`/`rename`/`rm`/`mkdir`/`ls`/etc. unless prefixed `-` | OpenBSD `sftp(1)`, `-b` |
| Concurrent requests: default 64 outstanding SFTP read/write requests (`-R`, `-X nrequests`); default 32 KB buffer (`-B`, `-X buffer`); bandwidth limit `-l` Kbit/s; compression `-C`; preserve times/modes with `get -p` | OpenBSD `sftp(1)` |
| No GUI progress, no background-transfer service, no transfer queue — a transfer lives and dies with the Termux session it runs in | Wiki Remote Access (CLI only); WO-009 §4 |
| `scp` is the legacy copy tool in the same package; `rsync` (separate package) is the delta-transfer tool and the one WO-009 names for folder sync | WO-009 §2.4; wiki Remote Access, "Rsync" |

### 2.7 Limits that matter (the bar a built-in client must beat)

| Limit | Evidence |
|---|---|
| **No GUI, no in-app browsing.** Everything is a terminal session in a separate app. Our app cannot show remote files, cannot offer a remote root in the tree, cannot do local↔remote copy through our copy service | WO-009 §1, §4; pass 3 §12 (the "full gap" row) |
| **Phantom-process kills on long background jobs (Android 12+).** Android kills phantom (child) processes over 32 across all apps combined, and processes using excessive CPU. Long background RUN_COMMAND jobs can be killed with `[Process completed (signal 9) - press Enter]` and their results lost. The Moto G (2025) runs Android 16 — this caveat applies on the target device. Escape hatch is a Developer-options toggle or adb `device_config` — not something our app can set | WO-009 §4 (cited verbatim — the controlling statement; no live-doc re-check was needed) |
| **RUN_COMMAND result caps.** Background results return stdout+stderr truncated to 100 KB combined; combined intent extras must stay under ~500 KB; a command string under ~128 KB. Large results need the v0.115 result-file path (exact extras device-unverified, WO-009 §7.5) | WO-009 §3 |
| **Two user-side gates, both outside our control.** Our app must declare `com.termux.permission.RUN_COMMAND` and the user must grant it; `allow-external-apps=true` must be set in Termux's `~/.termux/termux.properties` + `termux-reload-settings`. Our app cannot read or write that file | WO-009 §3 |
| **Install-source fragility.** Termux + plugins share `sharedUserId` and must all come from one source (F-Droid recommended; the Play build is an experimental branch with missing functionality, and a third-party guide reports it strips the RUN_COMMAND API entirely — unverified against the official wiki) | WO-009 §3 |
| **No saved-server model.** Hosts live in `~/.ssh/config` as text the user edits; no discovery, no per-server UI settings, no on-demand credential entry, no bookmark shape | WO-009 §2.4, §3; pass 3 §12 |
| **Keys are outside our app entirely.** This is a security win (no key-storage liability for us) and a UX loss (no in-app key picker, no biometric unlock, no per-server key selection in our UI) | WO-009 §§2.4, 4; pass 3 §12 |

### 2.8 WO-009 vs live Termux docs — conflicts flagged

| # | Point | Status |
|---|---|---|
| C1 | **SFTP server subpackage.** The wiki Remote Access page says "First install openssh-sftp-server" (`pkg install openssh-sftp-server`) before using `sftp`. The current termux-packages recipe makes `openssh-sftp-server` a **dependency** of `openssh` (termux-forge: DEPENDS include `openssh-sftp-server`; termdex: "depends on an sftp-server subpackage"). The wiki instruction is stale/harmless — `pkg install openssh` already pulls it — but WO-009's setup copy should not tell the user to install it separately. | Flagged. Wiki stale vs recipe; recipe wins. |
| C2 | **Keygen example vs default.** The wiki's public-key example generates RSA (`ssh-keygen -t rsa -b 2048`) and says "2048 bit is the minimal key length… do not use higher than 4096 as remote server may not support big keys". Current `ssh-keygen` with no `-t` defaults to **Ed25519** (termux-forge, verified against the man page defaults), which is also the masterbook P6 call WO-009 cites. Not a contradiction — the wiki example is just an old RSA walkthrough — but any setup copy we write should default to Ed25519, not copy the wiki's RSA example. | Noted, not a conflict. |
| C3 | **`ssha` wrappers vs runit agent.** The wiki presents `ssha` as the agent path. A Termux maintainer (PR #24224, Apr 2025) calls the wrappers a 4–6-year-old band-aid and prefers the runit `ssh-agent` service. Both ship; the wiki is not wrong, just behind the maintainer's preference. | Noted. |
| — | No conflict found on: default ports (22 client / 8022 Termux sshd), `~/.ssh` layout, phantom-process behavior (WO-009 §4 matches the Android 12+ docs it cites), RUN_COMMAND extras/limits, or the F-Droid install recommendation. | — |

## 3. Proprietary Android SSH clients — behavioral references only — VERDICT: partial

Deliberately light — the weight of this pass is ConnectBot (§1) + Termux (§2). Each fact carries its source URL. Anything not verifiable from official docs/listings is in §9, not filled from reviews or forums.

### 3.1 JuiceSSH — DELISTED: reference value only, do not spec from it as a live product

| Fact | Evidence |
|---|---|
| **Unpublished from Google Play on 11 Dec 2025; listing now 404s.** Direct fetch of `https://play.google.com/store/apps/details?id=com.sonelli.juicessh` on 8 Dec 2026 returns HTTP 404. Last release v3.2.2, Feb 2021 — nearly five years without an update at delisting. New users cannot install it; existing installs keep working but receive no security patches. | Direct Play fetch (404, 8 Dec 2026); corroborated by third-party comparisons (the 404 is the primary evidence) |
| Official site `juicessh.com` / `sonelli.com` no longer loads (third-party report, Jun 2026: "juicessh.com and sonelli.com are gone"); no developer statement found about the delisting | Third-party report — listed as corroboration only; the operative fact is the Play 404 |
| Historical shape (from the archived Play listing text, for reference only): all-in-one terminal client — SSH, local shell, Mosh, Telnet; plugin system (SFTP, Mosh, port-forward, performance monitor, OpenSSH Importer, Tasker, etc.); connection groups/favorites; key import/export/generation; agent forwarding; snippets; team sharing and encrypted backups behind Pro | Archived Play listing (search-indexed copy) |
| Historical pricing: free + one-time Pro unlock (reported $9.99–$19.99 at different times; one 2026 comparison says $19.99 once). Pro is now **unbuyable** — the license check is server-side and buyers report "Already Purchased" failing | Third-party comparisons (2026) |
| **Decision relevance: none as a live reference.** JuiceSSH is the cautionary tale for this decision, not a model: a one-time-purchase SSH client whose license server died with the vendor, leaving paying users locked out of Pro. Any Pro/one-time-purchase design for our own client should not depend on a vendor license server that can disappear. Do not spec SFTP/plugin behavior from JuiceSSH — its last release predates Android 12+ behavior changes by years. | Synthesis from the delisting facts above |

### 3.2 Termius — the live proprietary reference (free Starter is genuinely usable)

| Fact | Evidence |
|---|---|
| Platforms: Android, iOS, macOS, Windows, Linux. Proprietary, freemium. | https://termius.com/pricing (fetched 8 Dec 2026); https://termius.com/llms.txt |
| **Connection/session UX:** hosts are saved as **Host** cards in a **Vault**, organized into **Groups** with **Tags**; label/alias + address + port (default 22) + username + auth (password or key). Saved credentials are reused across hosts ("when I add another server it lets me select the same credentials"). First connection shows the server fingerprint for confirmation. | https://termius.com/pricing; third-party guide corroborating the Host/Vault/Keychain UI shape |
| **Sync: cloud account, Pro-gated.** Free **Starter** keeps everything in a **local vault on one device** — "nothing leaves the device". **Pro** ($10/user/month billed yearly, $120/yr; $15/mo or $119/yr via US App Store) adds an end-to-end-encrypted **cloud vault** that syncs hosts, keys, snippets across phone and desktop. Team ($20) and Business ($30) add shared vaults. No one-time purchase exists. | https://termius.com/pricing (price figures); https://termius.com/documentation/secure-credentials-sync (E2E vault, sync on by default, per-key opt-out) |
| **Key management UX:** **Keychain** section — **Generate key** (Ed25519 recommended, ECDSA/RSA also offered, optional passphrase with "Save passphrase"), **Import key** from file (OpenSSH keys and PuTTY `.ppk`), or paste. **Export to host** copies the public key to the server's `~/.ssh/authorized_keys` and attaches the key to the host. FIDO2 keys and Apple Secure Enclave storage are supported on the platforms that have them. | https://termius.com/llms.txt (doc index); third-party guides corroborating the Keychain flow step-by-step |
| **Key storage:** on Starter, keys sit in the iOS Keychain, in storage encrypted with an Android Keystore key, or on desktop in an encrypted database keyed from the system keychain. On Pro, the vault syncs through Termius's cloud, encrypted on the device first; key/identity sync can be turned off per device (keys not synced are deleted on logout). | Third-party guide (per-platform storage); https://termius.com/documentation/secure-credentials-sync (official: E2E vault, sync opt-out) |
| **Host-key verification UX:** NOT verified from official Termius docs (no dedicated host-key page found in the official docs index; the two `termius.com/documentation/` pages tried for SFTP/key-gen 404'd — the docs moved to `docs.termius.com` and the index at `termius.com/llms.txt` lists no host-key page). Multiple independent third-party guides describe the same behavior — first connection shows the fingerprint with "Add and continue", remembered in a **Known Hosts** list viewable per host (Edit host → Known Host), changed key triggers a warning and requires investigation before the old entry is removed — but per this pass's rules that stays in §9 (U-1), not in the verified table. | See §9, item U-1 |
| **SFTP affordance:** built-in SFTP file browser, two-pane (local ↔ remote), drag-and-drop or right-click copy, rename/delete/permissions; uses the same SSH login as the host, no extra server config. **SFTP is in the free Starter plan** (not paywalled) — several listicles that put it in the paid column are wrong as of 2026. On Android, Termius can only access **one granted folder** of phone storage for SFTP uploads (scoped-storage grant), so files to upload must first be moved into that folder. | https://termius.com/pricing (SFTP named as a core feature); third-party guides (SFTP-in-Starter correction; Android single-folder limit) |
| **Pricing/gating summary:** Starter free (commercial use allowed), unlimited hosts, SSH + SFTP + port forwarding + agent forwarding + jump hosts + snippets, local vault only. Pro $10/mo billed yearly = sync + session logs + snippet automation + cloud integrations. The paywall is **sync, not SSH/SFTP**. | https://termius.com/pricing; third-party free-vs-paid comparison |

**Decision relevance:** Termius is the closest live proof that the SFTP+sync split is the monetizable seam — SSH/SFTP free, cross-device sync paid. It is also the proof that a GUI SSH client on Android lives with the single-folder scoped-storage limit for local↔remote transfers, which our own client would inherit too.

### 3.3 Admin Hands (ARPAPLUS) — small-vendor all-in-one, free with an unclear gate

| Fact | Evidence |
|---|---|
| Play listing: `com.arpaplus.adminhands`, "Admin Hands: SSH Client & SFTP", updated 15 Sep 2026 (listing crawl 45 days ago) / AppBrain records last update 28 Oct 2026, v3.5, 4.33★ / ~6,364 ratings, ~520k installs, 9.24 MB, Android 5.0+, no ads. Developer ARPAPLYUS, OOO, Novosibirsk, Russia; support info@arpaplus.com. | Play listing; AppBrain |
| **Connection/session UX:** multiple simultaneous SSH, SFTP, FTP and Telnet sessions; batch mode — run commands/scripts over SSH/Telnet/FTP/SFTP on many servers at once, from the UI; host monitoring & statistics (free RAM, disk, CPU, network) + Android widget; port forwarding that keeps running in the background, SOCKS proxies, host chains. | Play listing (feature list) |
| **Key management UX:** SSH key generation in-app; key types RSA, ED25519, ECDSA, DSA. Password manager encrypted AES-256 with a master key. No official docs found describing generate/import/sync flow in detail — the Play listing is the only official source and it does not describe the flow. | Play listing (feature list only) |
| **Host-key verification UX:** not documented in the Play listing or any official page found. Unverified — see §9, item U-2. | — |
| **SFTP affordance:** SFTP client + FTP client + FTPS explicit and implicit modes, presented as a file manager ("Manage remote files directly from your Android device"); built-in text editor; multi-threading up to 128 threads claimed. One dated third-party note (TechWiser, 2020): downloads/uploads run in the background but are "interactive" — you cannot use other app functions until the transfer completes. That is a 2020 claim about an old version; not verified for v3.5. | Play listing; TechWiser 2020 (stale, do not spec from it) |
| **Pricing/gating:** Play listing shows **free, no ads** (AppBrain: "Price: Free", "Ads: No ads"). Whether a paid tier, host limit, or Pro unlock exists in v3.5 is **not stated on the Play listing** and no official pricing page was found. A 2020 third-party article claimed "free with a limit of up to 5 hosts, upgrade $1.99/month" — six years stale, contradicted in spirit by the current free/no-ads listing, and not verifiable: see §9, item U-3. | Play listing; AppBrain; TechWiser 2020 (stale) |
| **Sync across devices:** no cloud account, no sync — explicitly "one developer's project with no cross-device sync" per a third-party roundup; the Play listing mentions no sync or account at all. | Third-party roundup — treated as unverified for the sync negative; the Play listing's silence is the only official signal |

**Decision relevance:** low. Admin Hands shows the "everything including Telnet and batch ops" maximalist shape, but it is a small single-vendor app with no official docs, no verifiable pricing, and no verifiable host-key UX — it is not a design model for our client, and its most useful lesson is negative: an SSH client with no documented host-key verification story is not one to copy.

### 3.4 Proprietary clients — comparison (verified facts only)

| | JuiceSSH | Termius | Admin Hands |
|---|---|---|---|
| Live on Play, 8 Dec 2026 | **No — delisted 11 Dec 2025, listing 404s** | Yes | Yes (v3.5, updated Oct 2026) |
| SSH + terminal | Yes (historical) | Yes | Yes |
| SFTP file browser | Yes, plugin (historical) | Yes, two-pane, **free tier** | Yes, + FTP/FTPS explicit+implicit |
| Hosts saved / groups | Groups + favorites (historical) | Host cards in Vault, Groups + Tags | Multiple simultaneous sessions; batch mode |
| Sync across devices | Historical (Pro, cloud backup) — dead with the vendor | **Pro cloud vault, E2E encrypted**; Starter local-only | None documented |
| Key generate / import | Yes (historical) | Generate (Ed25519/ECDSA/RSA) + import OpenSSH/.ppk + FIDO2 | Generate in-app (RSA/Ed25519/ECDSA/DSA); import flow undocumented |
| Key storage | Unverified | iOS Keychain / Android Keystore-encrypted storage / desktop encrypted DB; cloud vault E2E on Pro | AES-256 password manager with master key (listing claim) |
| Host-key verification UX | Unverified | **Unverified from official docs** (third-party guides consistently describe first-connect fingerprint prompt + Known Hosts; see §9 U-1) | Unverified |
| Pricing | Was free + one-time Pro; **Pro now unbuyable** | Starter free; Pro $10/mo yearly; sync is the paywall | Free, no ads on Play; paid tier/host limit **unverified** |
| Mosh | Yes (historical) | Yes (Starter, per pricing page) | Not listed |

## 4. File-manager SSH surfacing — VERDICT: partial (with an honest gap)

### 4.1 File Manager + / Cx (pass 2 §3.11) — what was mapped, and the explicit gap

| Fact | Source |
|---|---|
| FMP's mapped network surface is **device-as-server, not SFTP-client**: manifest services `FtpServerService` + `HttpServerService` (Wi-Fi sharing servers), plus `ScanService` and `CommandService`. Network servers were explicitly out of scope in pass 2. | Pass 2 §3.11, "Background work" row; pass 3 header |
| FMP's mapped UI surface: bookmarks stored in **SQLite via a ContentProvider** (`BookmarkProvider`, `Bookmark` model: id, path, name, flags, two timestamps); conflict policy (Overwrite / Overwrite-only-if-newer / Rename / Skip + apply-to-all); default-on size-capped recycle bin (`.$recycle_bin$`); MD5 duplicates; Shizuku as a full access backend; per-operation SAF grants with step-by-step picker instructions and storage-root validation. | Pass 2 §3.11 |
| Cx = FMP rebranded (545 vs 542 app classes, 429 identical after package rename, 49,083 shared dex strings). §3.11 patterns apply to Cx except the premium model (vestigial strings only) and small deltas (playlists, Sora editor, "Compress and share", `mediastore_trash`). | Pass 2 §§1.2, 3.12 |
| **EXPLICIT GAP — record honestly:** pass 2 mapped FMP's background server services and bookmarks but **did NOT deeply map its SFTP-client UI**. The §3.11 table contains no SFTP/SSH client row at all — no `SftpServers`-style collection, no server-add/edit dialog, no host-key flow, no key-file picker was evidenced for FMP/Cx. Whether FMP even ships an SFTP client (vs FTP/HTTP servers only) is **not established by pass 2**. Do not cite pass 2 as covering FMP's SFTP-client surfacing; that is a pass-5 (or targeted) gap if Glenn wants it. | Pass 2 §3.11 (negative — read the full table; no SSH/SFTP client row exists) |
| Consequence for the decision: FMP/Cx contributes the bookmark-store shape (SQLite provider, path-string bookmarks) and the conflict-policy precedent, but **nothing** on how an SFTP server is added, edited, verified, or browsed in a file manager. X-plore (§4.3) remains the only file manager in this program with a mapped SFTP-client UI. | Synthesis |

### 4.2 Total Commander — SFTP plugin shape (public plugin documentation, web)

| Fact | Evidence |
|---|---|
| **Plugin model:** network transports are **separate plugin APKs**, not built in. TC core exposes `FileSystemPlugin` / `TcContentProviderPlugins` (pass 2 §3.7, verified from manifest/public docs); each transport (FTP, SFTP, LAN, WebDAV, Drive) is its own plugin installed from Play or direct download, added via the green "+" (Add plugins) in the TC home folder. A plugin appears as a browsable filesystem root; copy/move between panels goes through TC's normal two-panel copy — remote files are first-class panel contents, downloaded temporarily on open, copied with the copy button. | Pass 2 §3.7 ("Sharing" row); https://www.ghisler.com/androidplugins/googleplay/ (plugin roster); https://www.ghisler.ch/board/viewtopic.php?t=35997 (SFTP plugin announcement) |
| **SFTP Plugin 2.94 (2025-08-04), 2.08 MB, Play listing updated 17 Aug 2025.** "Secure FTP connection to SFTP servers." FTPS is explicitly NOT this plugin — that is the separate FTP plugin. | https://www.ghisler.com/androidplugins/googleplay/; Play listing `com.ghisler.tcplugins.SFTP` |
| **Engine: sshj.** "The plugin uses the sshj library because there is no OpenSSH on Android" (author's announcement). v2.94 changelog: "Updated sshj library to latest version 0.40", "Support for Android 15+16 (API level 35+36)". This independently corroborates pass 3 §13's SSHJ recommendation (Apache-2.0, ≥0.38.0 for Terrapin) — TC, the oldest file manager in the batch, ships the same library our MIT build would use. | https://www.ghisler.ch/board/viewtopic.php?t=35997; Play listing "What's new" 2.94 |
| **Auth:** password + keyboard-interactive + public key (the three methods sshj supports, per the author). Key auth via a **PEM-format client certificate file** (password-protected recommended); if a password AND a PEM file are given, the password is assumed to decrypt the PEM. The original plugin shipped in two variants — small (password-only, built-in Android crypto) and large (1 MB, + BouncyCastle for certificates). The author notes sshj historically needed **both** the private PEM and the public key file (a library quirk, not an SSH requirement), and that the Android plugin's older sshj did **not** support Ed25519 (sshj added it in 0.19.0, 2016) — whether 2.94's sshj 0.40 accepts Ed25519 keys is not stated on the plugin pages; see §9, item U-5. | https://www.ghisler.ch/board/viewtopic.php?t=35997; forum thread (author replies on auth methods, PEM, Ed25519) |
| **Connection model:** per-connection properties (host, port, user, auth, SCP-option checkbox in connection properties); connections are saved in TC and can be duplicated across panels ("copy your existing connection to the other panel then rename the copied connection and adjust the properties"). No LAN discovery for SFTP — connections are manually created. | Forum thread https://www.ghisler.ch/board/viewtopic.php?t=78775 |
| **Host-key verification:** not described on the plugin pages or Play listing found. Unverified — see §9, item U-6. (sshj itself supports host-key verification via `KnownHosts`/`OpenSSHKnownHosts`, but the plugin's UX for it is not documented in the sources read.) | — |
| **Surfacing lesson for our client:** TC proves the thinnest viable SFTP surfacing — a saved-connection list + a browsable remote root in one panel + the normal copy pipeline — with the transport as a separable module. That is the same shape pass 3 §8/§14 specs for us (server bookmark model + remote roots in the tree + copy/move parity), minus TC's plugin packaging. | Synthesis |

### 4.3 X-plore cross-reference (pass 3 §§1, 8 — already covered, not re-done)

X-plore remains the reference implementation for file-manager SFTP surfacing in this program: SFTP browsing as a filesystem root ("same like working with any other file system"); server bookmark model `{type, name/address[:port], username, password, options}` with saved collections `FtpServers` / `SftpServers` / `LanServers`; host-key TOFU with first-connect fingerprint dialog + "Server key changed!" warning (binary-confirmed, docs-silent); key-file picker (OpenSSH/PuTTY, passphrase per session, keys in secured storage); fingerprint-unlocked passwords; copy/move parity through the same `CopyMoveService`; SSH file transfer + shell donation-gated (3-beer tier). See pass 3 §§1, 8, 11, 12, 14.

## 5. Library addendum — cbssh joins the shortlist (pass 3 §13, updated)

Pass 3 §13 settled SSHJ (recommended) / JSch / MINA SSHD. This pass adds one candidate; it does not re-rank the list.

| Library | Role | License (verified live 8 Dec 2026) | Notes |
|---|---|---|---|
| cbssh (`connectbot/cbssh`, `org.connectbot.sshlib:sshlib` 0.6.11) | SSH/SFTP/SCP client + shell + port forwarding | **Apache-2.0** (GitHub repo metadata; LICENSE blob `261eeb9e…`, pushed 7 Dec 2026; coordinator re-verified `spdx_id = Apache-2.0` via API) | Kotlin, actively maintained (pushed 7 Dec 2026), SFTP advertised in the library README. The shortest path to "ConnectBot + files" would be wiring cbssh's SFTP into a UI, not adopting a different SSH library. Unverified: whether cbssh parses PuTTY `.ppk`; whether its SFTP surface (not just its existence) is complete — the app does not exercise it, so its SFTP quality is unproven in production UI. |
| SSHJ / JSch / MINA SSHD | (unchanged from pass 3 §13) | Apache-2.0 / BSD / Apache-2.0 | SSHJ remains the recommended candidate (≥0.38.0 for Terrapin CVE-2023-48795). TC's SFTP plugin independently ships sshj 0.40 (§4.2) — the only library in the shortlist with a shipped file-manager precedent. cbssh is the only shortlist member with a shipped *phone-terminal* precedent (ConnectBot). |

**License gate, restated:** ConnectBot + cbssh are Apache-2.0 — reusable with attribution. Everything proprietary in this pass (X-plore, JuiceSSH, Termius, Admin Hands) is ideas-only.

## 6. WO-009 comparison — updated: where a built-in client beats the hand-off, now priced as UX

Pass 3 §12 compared X-plore's built-in client against the WO-009 hand-off. This pass re-prices the same gap with client-UX evidence: the gap is purely UX, not protocol.

| Capability | Built-in client (this pass's evidence) | WO-009 hand-off | Gap |
|---|---|---|---|
| Browse remote files in the app | SFTP root in the tree; dual-pane copy local↔remote; same copy service, progress/cancel/conflict (X-plore, pass 3 §1/§8; TC plugin, §4.2) | None — Termux is a separate app; our app cannot show remote files | **Full gap.** The hand-off reaches the endpoint; it does not browse it. This is the whole rival case for a built-in client. |
| Saved servers + discovery | Server bookmarks per protocol, per-server settings, on-demand credentials (X-plore §4.3; ConnectBot Room hosts with sort/duplicate/export, §1.1; TC saved connections, §4.2) | None — Termux has `~/.ssh/config` (user-managed text, outside our UI) | **Full gap.** A server model is a new WO-sized feature. |
| Host-key verification | TOFU fingerprint dialog + change warning (X-plore, binary-confirmed); ConnectBot's four-format display + per-host key management is the bar (§1.2) | Termux `ssh` known_hosts (works, stock OpenSSH `StrictHostKeyChecking=ask`, but outside our app and our UX — §2.5) | Partial gap — the security behavior exists, just not in our UI. |
| Key management | Key-file picker (OpenSSH/PuTTY), keys in secured storage, passphrase per session, fingerprint-unlocked passwords (X-plore); ConnectBot's Room-blob + Keystore model (§1.3, §1.7) | Keys live in Termux `~/.ssh`; our app never touches them | Hand-off wins on security surface (no keys in our app at all). |
| Background transfers / sync | Copy service + sync tasks (X-plore, pass 3 §10); ConnectBot foreground service + 60 s grace period + reconnect queue (§1.6) | Background RUN_COMMAND results capped at 100 KB combined; phantom-process killable (Android 12+, 32-process cap) | **Full gap** for anything long-running. |
| SSH shell | In-app terminal shell (X-plore); ConnectBot's phone terminal is the minimum viable shape (§1.5) | Foreground RUN_COMMAND opens a Termux session (interactive shape device-unverified, WO-009 §7.6) | Near-parity if the foreground session stays interactive — device check owed. Termux's terminal is fuller (tabs, packages) than any in-app terminal we would build. |
| Monetization placement | SSH is premium in X-plore (3-beer tier); free in Termius Starter; sync is Termius's paywall (§3.2) | Pro vs free is Glenn's call (WO-009 §7.1) | Decision, not a gap. Termius's seam (sync paid, SFTP free) is the alternative to X-plore's (SSH paid). |
| Code to audit/maintain | A full SSH/SFTP stack + key store + host-key store | Zero SSH code; two MIT constant files only | **Hand-off wins outright.** No SSH audit burden, no LGPL entanglement, no key-storage liability. |

Bottom line, unchanged from pass 3 but now evidenced: WO-009 gets Glenn to the endpoint today with zero SSH code. A built-in client buys in-app browsing, saved servers, and background transfers — and costs a security-critical subsystem to build, audit, and maintain. This pass adds the price tag: the WO is a **UI + transfer-service build, not a protocol build** — the crypto, key formats, TOFU, and resume already exist upstream (OpenSSH in Termux, SSHJ/cbssh as libraries). What it costs is the foreground service (permanent notification, battery commitment), the key store + host-key store, and the security review.

## 7. The built-in-SFTP-client decision — evidence for Glenn (do NOT decide here)

Pass 3 §14 supplied the evidence; the scope/priority call is Glenn's. This pass adds the UX evidence; nothing here decides the WO.

**Protocol scope is sliceable — unchanged.** The network surface is ~10 subsystems. A built-in client need not be all of it: SFTP-only is one subsystem (client + shell + key management + TOFU). Full parity is a multi-WO program, not one WO.

**UX surface a built-in client must ship (pass 3 §14 + this pass):** server bookmark model (`{type, address[:port], username, password, options}` + saved collections per type — X-plore §4.3; ConnectBot's Room-host shape with sort/duplicate/export/temporary hosts, §1.1); LAN discovery (SMB, pass 3 §3); add/edit server with validation; host-key TOFU dialog + change warning — **match ConnectBot's four-format display (SHA-256 + MD5 + randomart + bubble-babble) and per-host key management, not X-plore's bare dialog** (§1.2); private-key file picker (OpenSSH/PuTTY — note ConnectBot shows no PuTTY evidence, X-plore accepts it; the gap must be closed either way) + passphrase prompt, passphrases never persisted; fingerprint-unlocked passwords (optional — X-plore has it, ConnectBot does not gate passwords biometrically); remote roots in the tree; copy/move parity through the same copy service (progress/cancel/conflict); per-server settings; on-demand credentials; **background transfers via a foreground service with a grace period and reconnect queue** (§1.6) — the single biggest UX gap the hand-off cannot close, and a permanent-notification battery commitment.

**Terminal: embed vs hand off (new this pass).** If the WO includes a shell, ConnectBot's minimum viable phone terminal is xterm-256color + UTF-8 + special-keys row + per-host font/colors + 140-line scrollback (§1.5). But Termux's terminal is fuller (tabs, packages) and already exists — the shell half of the WO is the weakest reason to build; the browsing half is the strongest. A scope call could be "SFTP browsing only, shell stays a Termux hand-off."

**Library options (verified, pass 3 §13 + §5):** SSHJ Apache-2.0 (recommended candidate, ≥0.38.0 for Terrapin) vs JSch BSD (mwiede fork) vs MINA SSHD Apache-2.0 (heavier) vs **cbssh Apache-2.0 (new — Kotlin, SFTP in-library, shipped inside ConnectBot, but its SFTP surface is unproven in a production file UI)**. TC's SFTP plugin independently ships sshj 0.40 — the only shortlist member with a shipped file-manager precedent. SMB: SMBJ Apache-2.0. FTP: Commons Net Apache-2.0. WebDAV: Sardine (verify LICENSE first) or hand-rolled PROPFIND.

**Monetization seam (new this pass):** X-plore gates SSH at the 3-beer tier; Termius gives SSH + SFTP free on Starter and charges for the E2E cloud sync vault. The paywall choice is Glenn's (D1: free + 10-day Pro trial + paid Pro). Two warnings: JuiceSSH's Pro died with its vendor's license server (§3.1) — any unlock must not depend on a server that can disappear; and Termius's Android SFTP lives with a single-folder scoped-storage grant (§3.2) — our client would inherit the same limit for local↔remote uploads.

**What the decision needs next (in order — pass 3 §14, updated):**
1. Scope call: SFTP-only vs SFTP+FTP vs full network stack — and now, shell included or shell stays a Termux hand-off.
2. Pro vs free placement (X-plore charges for SSH; Termius charges for sync, not SFTP).
3. Key-storage design (Keystore AES-256-GCM saved passwords + passphrase-encrypted key blobs, ConnectBot's shape — with a modern KDF, not its 1000-iteration PBE) + host-key store design (per-host Room table, ConnectBot's shape) — security review is MANDATORY before building; minimum bar is TOFU-with-change-warning, never silent trust.
4. Background-transfer service design (foreground service + 60 s grace period + reconnect queue, ConnectBot's shape; WorkManager-shaped scheduling, cf. pass 3 §10).
5. Device test against Glenn's private endpoint (his call to run — endpoint details are his, never recorded here).
6. Security audit of the chosen SSH library version (incl. Terrapin floor for SSHJ) before the WO is built.
7. **New:** FMP/Cx SFTP-client UI gap (U-10) — if Glenn wants the rival case complete, one targeted pass on FMP's SFTP client (or a confirmation it does not exist) closes the last file-manager surfacing unknown.

**Effort signal:** X-plore's network stack took a 16-year-old app to build. SFTP-only is the smallest honest rival scope; anything beyond it multiplies the audit surface (each protocol is its own auth model, its own credential store, its own failure modes). This pass adds: even SFTP-only is a UI + transfer-service + two security stores + a permanent foreground service — price it that way, not as "add a library."

## 8. Top 5 findings for the own-SFTP-client decision

1. **ConnectBot has no SFTP at all — it is a shell-only reference, and that is the finding.** Zero "sftp" occurrences in the app. Our file manager's rival case is file browsing over SFTP; ConnectBot contributes nothing to that half except a warning: even the best-known open-source Android SSH client never built the file UI. But its engine, cbssh (Apache-2.0, actively maintained, pushed 7 Dec 2026), advertises SFTP in the library — so the reuse question is "cbssh + a new file UI" rather than "ConnectBot + a new file UI", and cbssh belongs on the library shortlist next to SSHJ/JSch/MINA. (§1.8, §5)
2. **The Termux gap is purely UX, not protocol — price the WO as a UI + transfer-service build.** Glenn already has stock OpenSSH 10.6p2, Ed25519 keys, `ssh-agent`, `sftp` with resume, `rsync`, and Mosh. A built-in client buys exactly three things Termux cannot give: remote files browsable inside our app, saved servers with per-server settings in our UI, and background transfers that survive Android's phantom-process kills. Everything else already exists and is maintained by upstream OpenSSH. (§2)
3. **ConnectBot's TOFU flow is the bar to copy, and it beats X-plore's.** Four fingerprint representations at once (SHA-256 + MD5 + randomart + bubble-babble), per-host Room table with key-rotation support, a loud `@@@@` change banner, out-of-band public-key import, per-key delete/forget. X-plore's TOFU is a dialog + warning with no documented formats or management UI. Any built-in client should match ConnectBot's TOFU, not X-plore's. (§1.2)
4. **JuiceSSH is dead, and its death is a design warning for our own Pro tier.** Delisted 11 Dec 2025, last release Feb 2021, official site gone, Play listing 404s (verified by direct fetch 8 Dec 2026), and Pro buyers report the server-side license check failing so "Already Purchased" no longer restores. If our own SFTP client is ever paywalled, the unlock must not depend on a license server that can disappear — on-device purchase state, not a vendor check. (§3.1)
5. **Termius proves the monetizable seam is sync, not SFTP — and TC proves the thinnest viable surfacing.** Termius gives SSH + SFTP away free on Starter (commercial use allowed) and charges $10/mo yearly for the E2E cloud vault that syncs hosts/keys across devices; the paywall is sync. Total Commander's SFTP plugin (sshj 0.40, PEM auth, saved connections, remote root in one panel, normal two-panel copy) is the minimal surfacing shape that works — and it independently corroborates pass 3's SSHJ recommendation. The SFTP-only scope from pass 3 §14 stands: server bookmarks + TOFU dialog + key picker + remote roots + copy parity, with sync (if ever) as the later paid seam — not SFTP itself. (§3.2, §4.2)

## 9. Unverified — consolidated (do not spec from these)

- **U-1 Termius host-key verification UX (official docs).** No dedicated host-key page in Termius's official docs index; two doc URLs tried 404'd (docs moved to `docs.termius.com`). Multiple independent third-party guides describe the same behavior (first-connect fingerprint prompt, "Add and continue", per-host Known Hosts list, change warning requiring investigation) — consistent, but NOT a verified fact. Verify against `docs.termius.com` or the app before speccing Termius's TOFU UX.
- **U-2 Admin Hands host-key verification UX.** Nothing in the Play listing or any official page found describes it.
- **U-3 Admin Hands pricing / host limit / paid tier (current, v3.5).** Play listing says free, no ads. The only host-limit/price claim (5 hosts, $1.99/mo) is a 2020 third-party article — six years stale, unverifiable against any current official source.
- **U-4 Admin Hands cross-device sync.** Play listing mentions no sync or account; a third-party roundup says none. The negative is not officially verifiable.
- **U-5 TC SFTP plugin 2.94 Ed25519 acceptance.** The author's forum replies say the Android plugin's older sshj did not support Ed25519; v2.94 ships sshj 0.40 (which supports Ed25519 upstream), but no plugin page states Ed25519 keys load. Same unverified item as X-plore's Ed25519 (pass 3 §16).
- **U-6 TC SFTP plugin host-key verification UX.** Not described on the plugin pages or Play listing found.
- **U-7 JuiceSSH anything current.** Delisted, site gone, no updates since Feb 2021. Historical behavior is reference-only; nothing about it is verifiable as a live product.
- **U-8 Termux: whether `sftp` resume (`reget`/`reput`) has ever been exercised on the Moto G / Android 16.** The man-page behavior is verified; device behavior is not (WO-009 §9 device leg).
- **U-9 Termux `sshd` / `ssh-agent` runit service behavior on Android 16.** The service definition ships disabled (`down` marker per termdex); whether the agent service survives Android 16 background limits in practice is device-unverified.
- **U-10 FMP/Cx SFTP-client UI.** The gap in §4.1: pass 2 did not map it, and this pass did not re-research it. Whether FMP ships an SFTP client at all is unestablished.
- **U-11 Termius Android SFTP local-folder scope details.** The single-granted-folder limit on Android is from a third-party hosting guide, not Termius's official docs; the exact grant UX (which folder picker, whether it persists) is unverified.
- **U-12 Termius monthly-billing Pro price.** Annual-billing $10/mo ($120/yr) is on the official pricing page; the month-to-month figure (~$15–$19.99/mo) appears only in third-party trackers.
- **U-13 ConnectBot runtime behavior (no build, no run).** Actual fingerprint hash rendering (SHA-256 base64 vs hex — that formatting lives in cbssh's `KeyFingerprint`, not read here), Z-Modem reliability in practice, notification rendering on Android 16, swipe-session feel.
- **U-14 Whether cbssh itself parses PuTTY `.ppk`.** The app's import path does not (zero "putty"/"ppk" hits in app code); the library was not read.
- **U-15 Whether accepting a changed host key removes the old key in ConnectBot.** The code inserts the new key row (rotation-friendly); no removal of the old row was found on that path, but the delete path (`removeKnownHost`) exists separately — treat "old key lingers after a change-accept" as likely but unproven.
- **U-16 ConnectBot keyboard-interactive password saving.** Whether a password typed at a keyboard-interactive prompt can be saved — the saved-password flow is evidenced for the `password` method only.
- **U-17 ConnectBot grace-period behavior when the app itself is swiped away vs the service being killed by the system.** Foreground-service survival is assumed from the service type, not observed.
- **U-18 ConnectBot host import/export JSON schema details.** Format not read in depth.
- **U-19 Whether ConnectBot's 1000-iteration PBE is the only KDF.** The `Encryptor` helper was read only through `PubkeyUtils`'s call site, not line-by-line.
- **U-20 cbssh SFTP surface completeness.** The library advertises SFTP, but the app does not exercise it — its SFTP quality in a production file UI is unproven.

## 10. Behavioral spec seeds for the MIT reimplementation (ideas only)

- Server bookmark model: ConnectBot's Room-host shape (nickname, protocol, user, host, port, pubkey selector, per-host color/profile, stay-connected, jump-host id) + X-plore's `{type, address[:port], username, password, options}` + TC's saved-connection duplication across panels; temporary one-shot hosts via `ssh://` intents that never persist.
- Host-key TOFU: show all four fingerprint formats at once (SHA-256 + MD5 + randomart + bubble-babble) with a copy button; per-host known-hosts table with key-rotation support; loud `@@@@` change banner + yes/no prompt; out-of-band public-key import ("a fingerprint alone cannot be imported"); per-key delete/forget. Minimum bar remains TOFU-with-change-warning, never silent trust.
- Private-key auth: accept OpenSSH + PEM + PKCS#8 (ConnectBot) and PuTTY `.ppk` (X-plore/Termius — ConnectBot has no evidence of it, so the gap must be closed deliberately); passphrase prompt for encrypted keys, passphrases never persisted; in-app generation (RSA/EC/Ed25519, entropy-gathering dialog); Keystore biometric keys (RSA/EC only).
- Credential storage: Keystore AES-256-GCM saved passwords (excluded from host exports, tried once per attempt, deleted with the host) + passphrase-encrypted key blobs in Room with a **modern KDF** (ConnectBot's 1000-iteration PBE is stale — raise it) + in-memory-only unlocked-key cache + per-key backup exclusion.
- Port forwarding: per-host persisted rules (Local/Remote/Dynamic SOCKS), auto-start on connect, live enable/disable from the console menu, forwards-only host mode (no shell).
- Terminal (if embedded): xterm-256color + UTF-8 + special-keys row + per-host font/colors + 140-line scrollback as the minimum viable phone terminal; volume-key font size; swipe sessions. Consider "SFTP browsing only, shell stays a Termux hand-off" as the cheaper scope.
- Background transfers: foreground service with persistent notification + 60-second network-loss grace period (resume on same IP, reconnect on changed IP) + reconnect queue + reconnect-from-notification; sessions do NOT survive process death — the host list with unread-output state is what persists.
- Reconnect policy: never auto-reconnect on auth failure (account lockout); on session exit with unread output, show a reconnect overlay instead of closing.
- Monetization: if SFTP is ever paywalled, the unlock must not depend on a vendor license server (JuiceSSH lesson); consider Termius's seam — SFTP free, sync paid — against X-plore's (SSH paid). Termius's Android SFTP single-folder scoped-storage limit applies to any GUI client we build too.
- Thinnest viable surfacing (TC): a saved-connection list + a browsable remote root in one panel + the normal copy pipeline — the transport as a separable module.

---

*End of REA Pass 4. No proprietary code, keys, secrets, or token values are reproduced in this report or the worker files. All findings are behavioral descriptions with file/string/class-name/URL evidence pointers. ConnectBot and cbssh are Apache-2.0 — reusable with attribution. X-plore, JuiceSSH, Termius, and Admin Hands are proprietary — ideas-only for this MIT repo.*
