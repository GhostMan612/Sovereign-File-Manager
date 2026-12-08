# REA Pass 3 — X-plore Network Stack (Sovereign File Manager)

- **Date:** 8 Dec 2026 (Glenn approved ~14:23 CST)
- **Target:** X-plore File Manager, `com.lonelycatgames.Xplore` v4.55.02, proprietary, free + donation IAP, 4.37★ / 256,722 ratings (pass 2) — Play fetch 8 Dec shows 4.38 / 256,687 ratings, v4.55.02 updated 2 Dec 2026
- **Scope:** the NETWORK stack ONLY — the gap pass 2 deliberately left open (pass 2 §3.9: "Heavy cloud/network scope ... is out of scope and is not detailed below except where it touches the mapped surfaces"). Glenn named the target 8 Dec 02:56 (main chat): X-plore is an app to "copy and rival and surpass", and he reaches a private SSH endpoint through it.
- **Status:** research only. No code copied into the repo, no builds, commits, pushes, PRs, or merges from this pass. X-plore is proprietary — everything here is IDEAS-ONLY for this MIT repo.
- **Reports it builds on:** `rea-pass-1-2026-12-07.md`, `rea-pass-2-2026-12-07.md` (esp. §3.9 X-plore deep pass, §3.11 File Manager +). FMP/Cx network scope was already covered in pass 2 §3.11 (FtpServerService + HttpServerService Wi-Fi sharing servers, noted out of scope) — cited, not re-done.
- **Worker files (research evidence, not repo content):** `~/workspace/file-manager/rea-pass-3-work/worker-a-network-strings.md` (506 lines, cleanroom strings/DEX/manifest), `worker-b-web-research.md` (16 sections, live-web), `jadx-full/` (15,362 decompiled files, see Method), `jadx-full.log`, `tmp-jadx/`.

## Method

- **Worker A (cleanroom):** read-only grep of the existing cleanroom `~/workspace/rea-cleanrooms/file-manager/x-plore/` (base.apk 14.6 MB, apktool output, dex strings, androguard 4.1.4 DEX inventory, jadx-partial-1). Nothing re-downloaded. No decompiled source reproduced — behavioral specs only, with file/string/class-name evidence pointers.
- **Worker B (live web):** X-plore's own official docs (lonelycatgames.com/docs/xplore, 47 articles, fetched 8 Dec 2026) + Play listing. Short quotes only (≤50 words per work).
- **Coordinator (this pass):** one sequential full-jadx retry (pass 2's cheapest follow-up) + live license verification for every library named below.
- **Secrets hygiene:** an embedded Google API key and a `GoogleDriveServerV4.ClientSecret` exist in the binary, plus a long base64 blob (possible key/certificate material). Existence only — values are NOT reproduced anywhere in this report or the worker files. Any MIT reimplementation must use its own credentials.

## Coverage caveat — read first

- **Full jadx ACHIEVED this pass (pass 2: 19%, OOM-killed).** Sequential retry, single thread, `--no-res`, 1.28 GB heap cap, TMPDIR under the work dir: 10,704 classes processed, **finished with 253 errors (2.4%)**, 15,362 `.java` files written (~85 MB). Named `com.lonelycatgames` / `com.lcg` classes rose from 4 (pass 2) to **45** — including `FileSystem/ftp/FtpShareServer.java`, `FileSystem/wifi/WifiShareServer.java`, `anyshare/AnyShareService.java`, `sync/SyncWorker.java`, `sync/FileSyncLocationPicker.java`, `utils/FtpTileService.java`, `utils/WiFiTileService.java`. The run stalled at 89% in swap thrash for ~2 min, then finished. Full log: `rea-pass-3-work/jadx-full.log`.
- **But the DEX is still R8-obfuscated** (~16,600 package-prefix lines, nearly all single-letter). The named classes are mostly manifest-declared entry points (kept unobfuscated by R8 keep rules) whose bodies delegate to obfuscated internals. Network ENGINE identities (SSH/SFTP, FTP, SMB2/3, WebDAV) are still unattributable by class name — strings + resources + docs carry the analysis, not decompiled logic.
- **Docs vs binary:** where the official docs and the binary disagree, the binary wins and the disagreement is flagged (notably: SMB3, host-key verification). Where the docs are silent and the binary is silent, the item is listed unverified — not filled from forums or reviews (third-party changelogs are labeled as such where used).

## 1. SSH / SFTP client + SSH shell — VERDICT: covered

The headline feature — the one Glenn uses. Both modes ride one SSH connection: SFTP file transfer plus an interactive terminal shell.

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| SFTP browsing as a filesystem root: list/rename/delete/copy/move/set permissions "same like working with any other file system" | [docs] SSH doc (lonelycatgames.com/docs/xplore/ssh); [code] `SftpServers` collection, `getSftpEntry()`, `sftp://` scheme | New network module + `ui/FileBrowserScreen.kt` — remote roots as first-class roots (see §8) |
| SSH shell: full remote control ("reboot the remote machine") via text console; Linux shell or Windows Command Prompt | [docs] SSH doc | Same — shell is a separate surface from file browsing; no in-app terminal exists today |
| Connection setup: server name/IP with optional `:port` (default 22), username, optional start path (lists only inside that path) | [docs] SSH doc; [resources] `server_name_or_ip_address` = "Server name or IP address [:port]" | Server bookmark model (§8) |
| Password auth: saved permanently in the server dialog, or entered each time | [docs] SSH doc | Credential store design (see §12) |
| Key auth: RSA / DSA / EC private key file, OpenSSH or PuTTY format; X-plore saves its own copy in secured storage; passphrase asked each time, never saved | [docs] SSH doc; [code] "Select Private Key File (OpenSSH or PuTTY)", `key_is_encrypted`, `openssh-key-v1` header + "Unsupported Openssh key type" strings, `ssh-userauth` / `ssh-connection` | Key-file picker + secured key store — the largest security design item in the decision |
| Fingerprint-unlocked passwords: server password encrypted by device hardware, unlocked by fingerprint (needs enrolled fingerprint + secure lock screen) | [docs] SSH doc | Biometric-gated credential unlock — adoptable pattern, not code |
| **Host-key verification: TOFU with change warning — CONFIRMED IN BINARY, closes the doc gap.** First-connect fingerprint dialog ("The %1$s key fingerprint on server %2$s is: %3$s."), "Confirm server key", "Are you sure you want to continue connecting?", "Server key changed!" / "Fingerprint mismatch" | [resources] `ssh_fingerprint`, `confirm_server_key`, `server_key_changed`; [code] `server_key_mismatch` | Host-key store + TOFU dialog — the minimum a rival must match; the docs never mention it, so the doc gap is not a product gap |
| Donation-gated: SSH file transfer + shell are premium (3-beer tier) | [docs] Donations doc; Play listing `***` marker | `TrialClock.kt` / Pro placement — Glenn's call (see §12) |

Unverified: Ed25519 acceptance (docs list RSA/DSA/EC only; `openssh-key-v1` container strings exist, but whether Ed25519 keys load is unproven); cipher/KEX list; whether stored private keys are encrypted at rest; SFTP resume; concurrent transfers; SSH config files, agent/port forwarding, jump hosts (all undocumented).

## 2. FTP / FTPS client + built-in FTP server — VERDICT: covered

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| FTP/FTPS client: "Access to FTP and FTPS (secure FTP) servers is supported. Multiple servers may be configured. All standard file operations can be done on FTP server." Explicit-FTPS mode offered (`FTPS (explicit)`); anonymous login supported | [docs] app page (no dedicated FTP-client doc article exists); [code] `FtpServers` collection, `FTPS (explicit)`, `ftp_anonymous_access`, `ftp://` scheme; [resources] `ftp_log` | New network module — FTP is the only remote-file protocol besides LAN that is FREE (not donation-gated) |
| Built-in FTP server (device as server): plain FTP to LAN clients; default port **2222** (configurable, cannot use 21); read-only toggle, username/password + anonymous (default `admin` / `123456`), shared Paths (one or more local folders as top-level folders; default = entire internal storage); auto-start on WiFi/boot; traffic log; Quick Settings tile; Tasker via `FtpToggleService` | [docs] FTP server doc; [code] `FtpShareServer` service + `FtpToggleService`/`FtpToggleActivity` + `FtpTileService`, default port 2222 **code-confirmed** in full jadx (`ftp_share_port` pref, 2222L); [resources] `ftp_server`, `ftp_share_auto_start`, `ftp_server_debug_log` | Device-as-server is a NEW product surface (see §11) — not in WO-001–009 scope |
| No TLS on the built-in server by design ("supposed to be used on LAN… Nobody from outside shall be able to connect"); requires WiFi, cannot start on mobile data | [docs] FTP server doc | Security note for any rival server feature |
| Free-version limit: **read-only access enforced** for the built-in server until donation | [docs] FTP server doc | Gating surface, not a protocol fact |

Unverified: passive/active mode options, implicit FTPS, resume, TLS certificate handling (client); server-side auth model beyond user/pass/anonymous.

## 3. SMB / CIFS (LAN) — VERDICT: covered

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| LAN discovery: "Searching LAN servers…", found-server strings, per-server saved entries (`LanServers`) | [resources] `scanning_lan`, `found_server`, `found_new_servers`; [code] `LanFileSystem`, `LanContainerEntry` | Server discovery + bookmark model (§8) |
| SMB versions: SMB1 via JCIFS (explicit opt-in `force_smb1` = "Force SMB1 (JCIFS)"); SMB2/3 evidenced (`Added support for SMB3`, `Failed to decrypt SMB3 message`, `Could not find SMB2 Packet header`, `SMB transport`); NTLM auth (full `NTLMSSP_*` constant set) | [code] dex strings; [resources] `force_smb1` | SMB stack choice (see §12 library table) |
| **Listing lags the binary:** Play listing says "SMB1 / SMB2"; APK strings say "Added support for SMB3". Treat SMB3 as present in 4.55.02 | [code] vs [docs] | Note for any version claim in our own docs |
| Free (not donation-gated); "search for available servers, edit and save settings, or manually add server; omit username/password and enter on demand" | [docs] app page; Donations doc (absent from premium list) | On-demand credential entry — adoptable UX |

Unverified: exact SMB2/3 engine identity (see §10 — SMBJ vs jcifs-ng are guesses, not evidence); DFS; domain/workgroup fields; default ports (139/445 not found as literals); encryption/signing requirements.

## 4. WebDAV — VERDICT: covered

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| Generic WebDAV client: literal PROPFIND request template in dex strings (asks for quota-available-bytes and quota-used-bytes) — the client issues PROPFIND for quota | [code] dex strings (PROPFIND quota template); `WebDav` class-name string; `le_webdav` icon | New network module — hand-rolled PROPFIND over OkHttp is a viable shape (see §12) |
| ownCloud/Nextcloud-style path `/remote.php/webdav` (2 occurrences) | [code] dex strings | Preset path mapping |
| Branded WebDAV presets with fixed hosts: GMX (`webdav.mc.gmx.net`), Web.de (`webdav.smartdrive.web.de`), MagentaCLOUD (Telekom), ownCloud (`le_owncloud`) | [code] dex strings; [resources] icons | Preset model: name + fixed host/path per provider |
| MIME: `application/davmount+xml,davmount` | [code] dex strings | davmount link handling |

Unverified: auth methods per preset (Basic vs OAuth), whether generic WebDAV takes a full URL or host+path, digest support. No WebDAV library package (Sardine/dav4jvm/Jackrabbit) identifiable — obfuscated; the PROPFIND template suggests a hand-rolled or thin HTTP-based client. No public doc article exists (name-check only in the Play listing and File-sync endpoint list).

## 5. Cloud providers — VERDICT: covered (roster); partial (per-provider depth)

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| 13 providers inventoried, each by icon AND/OR dedicated server class AND/OR API host: Google Drive, OneDrive, Dropbox, Box, MEGA, pCloud, Degoo, Filen.io, MediaFire, SugarSync, ownCloud, GMX / Web.de / MagentaCLOUD (WebDAV presets, §4). Amazon Cloud Drive **removed** (changelog string — do not spec) | [resources] `le_*` icons; [code] `clouds.GoogleDriveServerV4`, `clouds.DegooServer`, `clouds.FilenIoServer`, `clouds.one_drive.*`, `api.dropboxapi.com`, `api.pcloud.com`, `www.mediafire.com/api/1.5/`, `api.sugarsync.com`, `www.box.com/api/oauth2/token`, `ingest.filen.io`, `production-appsync.degoo.com/graphql` | Provider roster for any cloud WO — the roster is the evidence; per-provider depth varies (below) |
| Auth shape: OAuth2 with in-app redirect — `AuthRedirectActivity` handles VIEW/BROWSABLE intents for custom scheme `xplore` host `app`; `api.AuthService` + `api.LoginActivity`; Android account authenticator (`com.lonelycatgames.Xplore`); saved refresh tokens (Drive `SavedRefreshToken`); OneDrive Azure token retrieval; Box/Dropbox standard OAuth2 token endpoints | [code] manifest + dex strings; [resources] `authenticator.xml`, `account_preferences.xml` | OAuth2 redirect + refresh-token persistence — the reusable auth shape for any cloud work |
| OneDrive: Microsoft Graph paths `/me/drive`, `/me/drive/root`, `/me/drive/sharedWithMe`, `/me/drive/items/`, `/drives/` — shared-drives and shared-with-me browsing evidenced | [code] dex strings (`graph.microsoft.com/v1.0/...`, `login.microsoftonline.com/common/oauth2/v2.0/authorize`) | Shared-drives browsing is a real feature, not just my-files |
| Google Drive: `clouds.GoogleDriveServerV4` (+ `ClientSecret`, `SavedRefreshToken`, `TokenResult`); `Shared drives`, `Shared with me` UI | [code] dex strings; [resources] `shared_drives`, `folderSharedWithMe` | See the degraded-default finding below |
| **Google Drive is degraded by default — the biggest competitive opening.** "After X-plore being blocked by Google to access the Drive, Google suggested to utilize limited access, which allows to access only files that X-plore created. That is the default simple option currently available in X-plore. This unfortunately degrades the experience with Google Drive…" Full access "currently is not an option" via normal login (Google's security-audit demands: "a complicated security audit, that takes long time, effort and money, need to be repeated every year"). Workaround (documented, user-driven): the user creates their own Google Cloud project, downloads its OAuth client-secret JSON, and loads it into X-plore (long-press "Full access"); tokens revocable from the Google account page; "unverified app" warning in test mode | [docs] Google Drive doc (v4.42+) + full-access doc (v4.43+) | Any cloud we ship working out of the box beats this — but note the cause is Google's audit bar for full Drive scope, which would apply to us too; scope accordingly |
| Filen.io / Degoo have the richest request models in strings (Filen: Login/DirCreate/DirRename/FileExists/UploadDone; Degoo: GraphQL + `BucketWriteAuthInfo`); Dropbox/Box/MEGA/pCloud/MediaFire/SugarSync are host+endpoint level only | [code] dex strings | Per-provider depth is uneven — spec Filen/Degoo/OneDrive/Drive first if cloud is ever built |
| Cloud access in general is FREE (not in the premium list) | [docs] Donations doc | Cloud is a free-tier feature in X-plore's model |

Unverified: whether each provider supports full CRUD vs read-only; chunked/resumable upload details; token refresh failure handling; whether the current listing's "and others" hides dropped providers (older listings named Amazon Cloud Drive, Mega, Flickr, Yandex.disk, MediaFire, OwnCloud, SugarSync, GMX, Web.de, Picasa, IDrive, pCloud — legacy-listing evidence only).

## 6. DLNA / UPnP — VERDICT: covered (browse client)

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| DLNA browse client: `DlnaFileSystem` + `DlnaId` / `DlnaId.Resource`, `getDlnaEntry()`, rootdevice discovery (`::upnp:rootdevice`, `schemas-upnp-org`), `ContentDirectory`, `connectionManager`, `UPnP/1.0`, `DLNA.ORG_OP` / `DLNA.ORG_PN` flags, "Still retrieving DLNA descriptors" | [code] dex strings; [resources] `le_dlna` icon | New network module — browse-only root |
| Playback via the app's existing players ("play from any available location"); DLNA entries surface as browsable folders; NO renderer (play-to) evidence found | [docs] app page + listing ("DLNA/UPnP explorer", "shows only DLNA content providers") | DLNA is a read/browse root, not a renderer — scope it that way |
| UPnP stack identity: the literal `cling` occurs once in dex strings — consistent with Cling (org.fourthline.cling), but **no package prefix survives: a hint, not an attribution** | [code] dex strings (1 occurrence) | See §10 — Cling is LGPL/CDDL and EOL; weakest library option here |

Unverified: the UPnP stack identity, search vs browse, subtitle/transcoding behavior. No public doc article exists (one sentence on the app page only).

## 7. AnyShare (short-code pairing) — VERDICT: covered

New in 4.53/4.54. The most detailed new-network surface in the docs, and the protocol shape is visible at class level in the binary.

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| Flow: sender picks files (long-click a folder — "Subfolders are not included") → *AnyShare Send* → code like `2026-LCG` + QR + countdown; receiver uses *AnyShare Receive* and types the code or scans the QR. Shareable from other apps via system Share menu → *AnyShare* (code/QR/countdown appear in a notification; notifications must be enabled — "the code is shown nowhere else") | [docs] AnyShare doc; [resources] `anyshare_*` strings (16) | WO-005 — the sharing-UX precedent: short code + QR + countdown is a complete design, adoptable as a spec |
| LAN-direct or Internet-direct; relay fallback: "On the same network, the files go directly between the devices (typically over Wi-Fi)… On different networks, X-plore first tries a direct connection over the Internet. If a network blocks it (some mobile and company networks do), the files can pass through our server instead." Direct path requires same Wi-Fi LAN (`anyshare_no_lan`, `anyshare_different_networks`) | [docs] AnyShare doc; [resources] strings | Direct-vs-relay fallback is the architecture to copy |
| Relay limits — the only hard numbers in the whole network surface: relay "is available when one of the two devices has made a donation (3 beers or more), for files **up to 100 MB in total**." Offer lasts "a few minutes". Browser receiving: single file saved as-is, several files as one ZIP; page must stay open; browser always over the Internet (relay then requires the X-plore device to be the donor). Received files "are saved in the folder, and an existing file is never overwritten" | [docs] AnyShare doc; [code] `anyshare_relay_needs_donation` ("Direct connection failed. Indirect transfers larger than %s need a donation."), `anyshare_too_large` | A relay-free, cap-free sharing design beats this without building a relay (see §11) |
| Security claim: "Your files are encrypted all the way from one device to the other. Nobody in between can read them, not even our server, and nothing is stored there. Only someone with the exact code can receive your files… If a wrong code is entered, the sharing ends." No cipher/protocol named publicly | [docs] AnyShare doc | Claim only — cipher unverified |
| Protocol shape (class names only, no bodies read): `anyshare.AnyShareService` (foreground dataSync service), `AnyShareSession` (`DcHello`, `DcRequest`, `DcManifest`, `ShareFile`, `ClientNegotiation` with `LanInfo`/`ConnectionFailed`), `AnyShareP2p` (`Signal`, `Message`), `AnySharePake` (`Round` — PAKE = password-authenticated key exchange, i.e. the short code drives a PAKE round), `AnyShareDcClose`, `AnyShareRelayClose`; server message types `FileShareNegotiation`, `FileShareSendResponse` (with `FileShareExpiration`), `FileShareReceiveRequest/Response`, `FileShareRelayRequest`; relay endpoint (HTTPS) `xplore.lonelycatgames.com/anyshare`. The `Dc*` prefix + `com/lcg/datachannel` package suggest WebRTC-style data channels for the direct path — **inferred from naming, not proven** | [code] dex strings + manifest (`AnyShareService`, `ui.ShareOverAnyShareActivity`); [code] full jadx confirms service class exists | PAKE + data-channel direct path + relay fallback is the protocol shape to spec from |
| AnyShare itself is NOT in the premium list — only the *relay* leg is gated (3-beer donation on one of the two devices) | [docs] Donations doc | Free feature with a paid relay leg — the freemium split to copy |

Unverified: code length/format and exact expiry seconds; relay size-cap literal value (format parameter `%s`, not a literal); PAKE variant; direct-transport details (WebRTC datachannel inferred, not proven); relay server operator/identity beyond the endpoint host.

## 8. UI surfacing / server management / local↔remote copy — VERDICT: covered

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| Network roots in the main tree beside local storage: "Besides storage of your device, it shows also LAN, FTP, SFTP, Web storage, App manager, Git and DLNA, as you have them in X-plore." Root icons `le_server_new` / `le_server_saved`, `le_lan`, `le_ftp`, `le_sftp`, `le_cloud`, `le_dlna`, `le_file_sync`, `le_git*` | [code] dex strings; [resources] icons | `ui/FileBrowserScreen.kt` — remote roots in the tree is the UX that makes the network stack feel native, not bolted on |
| Server bookmark model: `{type, name/address[:port], username, password, options}` per protocol; saved collections `FtpServers` / `SftpServers` / `LanServers` / `GitServers` / `WifiServers`; add/edit server, `ServerEditOperation` / `ServerRemoveOperation`, `ServerEditFields`; validation strings ("Missing server name", "Server address not set", "Not server entry") | [code] dex strings + manifest; [resources] `add_server`, `edit_server`, `server_type`, `server_name_or_ip_address` | New `ServerBookmark` model + store — the single most reusable design in this pass (see §13 seeds) |
| Copy/move parity: local↔remote copy/move goes through the same `ops.copy.CopyMoveService` as local operations — remote roots are first-class filesystem roots for copy/move | [code] manifest (`CopyMoveService`) | `FileOperations.kt` + copy service — remote operations must run through the same pipeline (progress/cancel/conflict) or they feel second-class |
| Cleartext explicitly permitted: `network_security_config.xml` `<base-config cleartextTrafficPermitted="true" />` — plain FTP/SMB/WebDAV allowed by design | [resources] `network_security_config.xml` | Our app must make the same explicit network-security choice if it ships cleartext LAN protocols |
| Manifest network posture: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `ACCESS_LOCAL_NETWORK` (minSdk 37), `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC`/`MEDIA_PLAYBACK`, `RECEIVE_BOOT_COMPLETED` (auto-start servers), `GET_ACCOUNTS` (maxSdk 22) | [code] manifest | Permission set for any network WO |
| Account integration: `AuthService`, `LoginActivity`, account type `com.lonelycatgames.Xplore` | [code] manifest + `authenticator.xml` | Android account for cloud auth — adoptable shape |

Unverified: connection-reuse/pooling internals (no string evidence either way — spec as per-server session, reconnect on demand); exact default ports (22 docs-confirmed for SSH; 1111/2222 code-confirmed for servers; FTP 21 / SMB 445 not evidenced as literals).

## 9. Device-as-server: WiFi sharing, PC web browser, FTP server — VERDICT: covered

X-plore is not only a client — the phone itself serves files to the LAN. All three server modes are donation-gated for write/full use.

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| WiFi file sharing (X-plore-to-X-plore): device acts as a server over LAN; server shows its address (`http://192.168.1.22:1111`, default port **1111** configurable — **code-confirmed** in full jadx, `wifi_share_port` pref); options: read-only, password, port, auto-start on WiFi connect (incl. after restart). Shared scope: all local mass storage (/sdcard, external card, USB) + installed applications. "Network locations (LAN/FTP/Clouds/etc) are not shared." Client: *Add device* → *Scan* discovers servers; devices saved permanently (label, saved password, starting path); can browse the other device's installed apps and install by click | [docs] WiFi sharing doc; [code] `WifiShareServer` service, `WifiStarterJob`, `WiFiToggle*`, `WiFiTileService` QS tile, full jadx `WifiShareServer.java` (630 lines, shell over obfuscated internals); [resources] `wifi_port`, `wifi_share_*`, `local_network_permission` (Android "Nearby devices" permission) | NEW product surface — out of WO-001–009 scope; the server side is a separate WO if ever built |
| PC web browser access: browser on the same LAN opens the server address (HTML5 browser); web UI with folder tree + files view, Delete / New folder / Rename / Upload / Download-as-ZIP, hidden-file toggle, drag-and-drop move, upload manager with per-file progress and cancel; built-in viewers (image/video slideshow + fullscreen, MP3 player with folder-as-playlist, text viewer/editor with Ctrl+E / Ctrl+S save-back). Root folder `/` visibility follows the device's root-access configuration | [docs] WiFi-in-web doc; [code] `WifiWebUi`, assets `assets/wifi/js/*`, `assets/wifi/islands/*` (media/picture/text-edit islands), internal endpoints `lonelycatgames.com/internal/xplore/wifi` + `/authcode` | Same — a web UI served from the phone is a whole second app surface |
| FTP server: see §2 (default port 2222 code-confirmed, read-only free tier, Tasker via `FtpToggleService`) | [docs] FTP server doc; [code] full jadx `FtpShareServer.java` (146 lines) | Same |
| Donation-gated: WiFi sharing, PC web browser access, and FTP-server write access are all premium | [docs] Donations doc | Gating surface |

## 10. File sync (across network locations) — VERDICT: covered

| Pattern | Evidence | File Manager file it would touch |
|---|---|---|
| Sync tasks between two folders in different locations, one click, manual or scheduled. Endpoints: internal storage, SD card, USB (partially), **cloud (Google Drive, WebDAV, OwnCloud, Nextcloud, OneDrive, Dropbox, pCloud), LAN, FTP, SSH** | [docs] File sync doc; [code] `sync.SyncService`, `sync.FileSyncLocationPicker`, `FileSyncTask`/`FileSyncMode` (full jadx `SyncWorker.java`, `FileSyncLocationPicker.java`) | WO-005 / later sync WO — the cross-protocol glue no single-protocol rival offers |
| Modes: one-way copy; one-way full sync (deletions at source propagate; deletions at destination re-copied); move (copy then delete source); **bidirectional full sync**. Include/exclude filters with `*`/`?` wildcards, `;`-separated (e.g. `*.jpg; *.mp4`) | [docs] File sync doc; [resources] `sync_mode_*`, `sync_repeat_frequency`, `last_sync`, `not_yet_synced`, `sync_all` | Sync-mode enum + filter language — directly spec-able |
| Schedule: periodically (15/30 min, 1/2/4… hours, up to 1 week — approximate, subject to Android battery/doze), daily at a set time; *Only on Wi-Fi* and *Only while charging* (manual runs ignore these). Logs of recent syncs with per-file reasons, shareable logs; home-screen shortcut per task; Tasker-compatible via Launch Shortcut | [docs] File sync doc | WorkManager-shaped scheduling — the Android-native way to build this |
| NOT in the premium list — no donation gate stated; no stated file-count/size limits | [docs] Donations doc | Free feature |

## 11. Git explorer + donation gating (bonus + consolidated)

**Git explorer — VERDICT: covered.** Browse Git repos over HTTPS **without cloning** (GitHub, GitLab, Bitbucket, Codeberg, Gitea, Forgejo, self-hosted). "Only the folders you open are downloaded. File contents are downloaded when you open a file." Read-only: browse, view, copy files out. SSH repo addresses (`git@…`, `ssh://…`) NOT supported — HTTPS only. Auth via per-provider tokens (GitHub fine-grained PAT in password field, username empty; GitLab/Bitbucket/Codeberg/Gitea/Forgejo tokens). Default-branch browsing free; **branches, tags, commits require a donation**. Submodules not shown; file times all show commit time. ([docs] Git doc; [code] `GitServers` collection, `le_git*` icons, "Git is read-only".)

**Donation gating — consolidated (verified from the Donations doc + per-feature notes).** "Buy item #1 (1 beer or Donut) to get rid of Ads forever. Buy item #3 (3 beers or Bowl of fruit), or higher value, and unlock all app functions on all your devices, forever." No time limit; unlocks follow the Google account; purchases via Google Play or Amazon Appstore. No PRO version — donation tiers only.

| Feature | Gate |
|---|---|
| SSH file transfer (+ shell) | Premium — 3-beer tier |
| WiFi file sharing | Premium — 3-beer tier |
| PC web browser access | Premium — 3-beer tier |
| FTP server — writable access | Free version read-only enforced; write needs donation |
| Vault, music player, video player, ID3 tag editor | Premium (non-network) |
| Git — branches/tags/commits | Donation required; default branch free |
| AnyShare relay (not LAN/direct) | Donation (3+ beers) on one of the two devices; ≤100 MB total |
| FTP/FTPS client, LAN/SMB client, cloud access, DLNA, File sync | Free (no gate stated) |
| Ads removal | 1-beer tier |

## 12. WO-009 comparison — where X-plore's built-in client beats the Termux hand-off

WO-009 (`rea-pass-2-work/specs/wo-009-termux-shell-spec.md`) reaches Glenn's private endpoint through Termux's packages instead of our own client. This pass now says precisely where the built-in client wins — and where the hand-off still wins.

| Capability | X-plore built-in | WO-009 hand-off | Gap |
|---|---|---|---|
| Browse remote files in the app | SFTP root in the tree; dual-pane copy local↔remote; same copy service, progress/cancel/conflict | None — Termux is a separate app; our app cannot show remote files | **Full gap.** The hand-off reaches the endpoint; it does not browse it. This is the whole rival case for a built-in client. |
| Saved servers + discovery | Server bookmarks per protocol, LAN discovery, per-server settings, on-demand credentials | None — Termux has `~/.ssh/config` (user-managed, outside our UI) | **Full gap.** A server model is a new WO-sized feature. |
| Host-key verification | TOFU fingerprint dialog + change warning (binary-confirmed) | Termux `ssh` known_hosts (works, but outside our app and our UX) | Partial gap — the security behavior exists, just not in our UI. |
| Key management | Key-file picker (OpenSSH/PuTTY), keys in secured storage, passphrase per session, fingerprint-unlocked passwords | Keys live in Termux `~/.ssh`; our app never touches them | Hand-off wins on security surface (no keys in our app at all). |
| Background transfers / sync | Copy service + sync tasks (4 modes, schedules, logs) | Background RUN_COMMAND results capped at 100 KB combined; phantom-process killable (Android 12+, 32-process cap) | **Full gap** for anything long-running. |
| SSH shell | In-app terminal shell | Foreground RUN_COMMAND opens a Termux session (interactive shape device-unverified) | Near-parity if the foreground session stays interactive — device check owed (WO-009 §7.6). |
| Monetization placement | SSH is premium (3-beer tier) | Pro vs free is Glenn's call (WO-009 §7.1) | Decision, not a gap. |
| Code to audit/maintain | A full SSH/SFTP stack + key store + host-key store | Zero SSH code; two MIT constant files only | **Hand-off wins outright.** No SSH audit burden, no LGPL entanglement, no key-storage liability. |

Bottom line: WO-009 gets Glenn to the endpoint today with zero SSH code. A built-in client buys in-app browsing, saved servers, and background transfers — and costs a security-critical subsystem to build, audit, and maintain.

## 13. Library options for a built-in client — licenses VERIFIED LIVE 8 Dec 2026

X-plore's own network engines are unattributable (R8-obfuscated; no library package survives). The table below is therefore two halves: (a) what X-plore identifiably uses, (b) the permissive candidates a MIT reimplementation would use instead. Every license below was verified live this pass — none asserted from memory.

### (a) Identifiable in X-plore (by string literal only — attribution unproven)

| Library | Role in X-plore | License (verified live) | Usable in our MIT repo? |
|---|---|---|---|
| JCIFS / jcifs-ng (named in `force_smb1` = "Force SMB1 (JCIFS)", 4 occurrences) | SMB1 engine (opt-in fallback only) | **LGPL-2.1-or-later** (Debian copyright file; Maven Central "LGPL"; StateNull third-party notices) | Ideas-only as used here. Direct use would need LGPL compliance (unmodified library, source offer, relinkability) — do NOT copy into the MIT repo without that. |
| Cling (single `cling` string literal — hint only, NOT an attribution) | UPnP/DLNA stack (if used at all) | **LGPL-2.1-or-later OR CDDL-1.0** (4thline README, raw.githubusercontent.com/4thline/cling/master/README.md) — and the project is **EOL / no longer actively maintained** (same README) | Hint only; do not attribute. Even if confirmed, EOL status makes it a weak choice. |

### (b) Permissive candidates for the MIT reimplementation (not in X-plore — or not evidenced there)

| Library | Role | License (verified live 8 Dec 2026) | Notes |
|---|---|---|---|
| SSHJ (`com.hierynomus:sshj`, 0.41.2) | SSH/SFTP/SCP client | **Apache-2.0** (GitHub repo metadata, github.com/hierynomus/sshj) | Recommended candidate: active, maintained, SFTP + shell. **Terrapin CVE-2023-48795: versions ≤0.37.0 vulnerable — require ≥0.38.0.** |
| JSch (`com.github.mwiede:jsch` fork; original JCraft) | SSH/SFTP client | **New-Style BSD** (Gerrit license list); mwiede fork **ISC AND BSD-3-Clause** (Broadcom third-party notices) | Mature alternative; the mwiede fork is the maintained one. |
| Apache MINA SSHD | SSH client (+ server) | **Apache-2.0** (Gerrit license list; Broadcom notices) | Heavier (client + server); overkill for a client-only WO. |
| SMBJ (`com.hierynomus:smbj`) | SMB2/3 client | **Apache-2.0** (StateNull third-party notices: "Replaced by SMBJ (Apache-2.0)") | The permissive SMB2/3 option. jcifs-ng (LGPL) is the fallback-only alternative — same posture as X-plore. |
| Apache Commons Net | FTP/FTPS client | **Apache-2.0** (Apache OFBiz LICENSE; Gerrit license list; Broadcom notices) | Standard FTP choice. |
| Sardine (`com.github.lookfirst:sardine`) | WebDAV client | **DISPUTED in secondary sources — verify against the repo LICENSE before use.** One comparison (javaspring.net) says MIT; the author's own 2010 Camel comment says ASF (Apache) license. | Lightweight (~100 KB, HttpClient only), last commit 2023 (v5.1.0). Do not adopt until the LICENSE file is read. Alternative: hand-rolled PROPFIND over OkHttp (X-plore's own shape). |
| Cloud SDKs | Per-provider REST/Graph | (provider SDKs vary; X-plore hand-rolls REST/Graph per provider — no SDK names survive) | MIT reimplementation uses each provider's official SDK or raw REST with its OWN OAuth credentials — never X-plore's embedded ones. |

**License gate, restated:** X-plore's code is proprietary — ideas/spec-only. JCIFS and Cling are LGPL — ideas-only here. The Apache-2.0 / BSD / ISC / MIT candidates above are the only libraries that could be depended on directly, each with attribution. Sardine needs a LICENSE read first.

## 14. The built-in-SFTP-client decision — evidence for Glenn (do NOT decide here)

WO-009 §7.2 leaves the own-SFTP-client later WO open. This pass supplies the evidence; the scope/priority call is Glenn's.

**Protocol scope is sliceable.** The network surface is ~10 subsystems (SSH/SFTP+shell, FTP client, FTP server, SMB, WebDAV, 13 clouds, DLNA, AnyShare, WiFi sharing, web UI, file sync, Git). A built-in client need not be all of it: SFTP-only is one subsystem (client + shell + key management + TOFU). Full parity is a multi-WO program, not one WO. The evidence in §§1–11 is per-protocol precisely so the scope can be cut.

**UX surface a built-in client must ship (from §§1, 8):** server bookmark model (`{type, address[:port], username, password, options}` + saved collections per type); LAN discovery (SMB); add/edit server with validation; host-key TOFU dialog + change warning; private-key file picker (OpenSSH/PuTTY) + passphrase prompt; fingerprint-unlocked passwords (optional); remote roots in the tree; copy/move parity through the same copy service (progress/cancel/conflict); per-server settings; on-demand credentials.

**Library options (verified, §13):** SSHJ Apache-2.0 (recommended candidate, ≥0.38.0 for Terrapin) vs JSch BSD (mwiede fork) vs MINA SSHD Apache-2.0 (heavier). SMB: SMBJ Apache-2.0. FTP: Commons Net Apache-2.0. WebDAV: Sardine (verify LICENSE first) or hand-rolled PROPFIND. DLNA: no good permissive option (Cling LGPL + EOL) — lowest priority.

**What the decision needs next (in order):**
1. Scope call: SFTP-only vs SFTP+FTP vs full network stack.
2. Pro vs free placement (X-plore charges for SSH; our D1 is 10-day trial + paid Pro).
3. Key-storage design (EncryptedSharedPreferences / Keystore) + host-key store design — security review is MANDATORY before building; minimum bar is TOFU-with-change-warning, never silent trust.
4. Background-transfer service design (foreground service + WorkManager-shaped scheduling, cf. File sync §10).
5. Device test against Glenn's private endpoint (his call to run — endpoint details are his, never recorded here).
6. Security audit of the chosen SSH library version (incl. Terrapin floor for SSHJ) before the WO is built.

**Effort signal:** X-plore's network stack took a 16-year-old app to build. SFTP-only is the smallest honest rival scope; anything beyond it multiplies the audit surface (each protocol is its own auth model, its own credential store, its own failure modes).

## 15. Top 5 findings for rivalling X-plore's network stack

1. **The doc gap is not a product gap — host-key TOFU exists.** The SSH doc never mentions host-key verification, but the binary has the full TOFU flow (first-connect fingerprint dialog + "Server key changed!" warning). Our client must match it, and we can beat X-plore's docs by documenting ours. (A §1 + B §1)
2. **The rival target is narrow: SFTP + shell is the only network client Glenn uses and the only premium one.** FTP/LAN/cloud/DLNA are free in X-plore and broad, but the decision that matters is SFTP-only scope vs full parity. SFTP-only beats full parity on audit surface. (§§1, 11, 14)
3. **Google Drive is degraded by default — the biggest competitive opening.** X-plore-created files only; full access needs the user to hand-build a Google Cloud project and load its client-secret JSON. Any cloud we ship working out of the box beats it — with the caveat that Google's audit bar for full Drive scope would apply to us too. (§5)
4. **AnyShare's relay is capped at 100 MB and donation-gated; the direct path is LAN-only.** A relay-free, cap-free sharing design — or the Termux rsync hand-off already in WO-009 — beats it without building a relay or a vendor server. (§7)
5. **The device-as-server trio (WiFi sharing :1111, PC web UI, FTP server :2222) is the stickiest server-side surface — and the largest new attack surface.** The hand-off (Termux `sshd`) already covers Glenn's use case without our app serving anything on the LAN. Do not build a server to rival a server until the client decision is settled. (§§2, 9, 12)

## 16. Unverified — consolidated (do not spec from these)

- Ed25519 key acceptance; SSH cipher/KEX lists; whether stored private keys are encrypted at rest; SFTP resume; concurrent transfers; SSH config files, agent/port forwarding, jump hosts.
- SMB2/3 engine identity; DFS; domain/workgroup fields; default ports as literals (FTP 21 / SMB 445 not evidenced; SSH 22 docs-only; 1111/2222 code-confirmed).
- FTPS implicit vs explicit beyond the explicit label; FTP passive/active; TLS certificate handling (client).
- Per-provider cloud CRUD vs read-only; chunked/resumable uploads; token refresh failure handling; whether "and others" hides dropped providers.
- DLNA stack identity (Cling hint only); DLNA search vs browse; subtitles/transcoding.
- AnyShare exact code format/length/expiry seconds; relay size-cap literal value; PAKE variant; direct-transport details (WebRTC datachannel inferred from naming, not proven); relay cipher; relay server operator beyond the endpoint host.
- Connection-reuse/pooling internals (spec as per-server session, reconnect on demand).
- 253 jadx errors (2.4% of classes) — the failing classes are obfuscated internals; no named network class was among the unreadable set as far as the inventory shows, but the error list was not audited class-by-class.

## 17. Behavioral spec seeds for the MIT reimplementation (ideas only)

- Server bookmark model: `{type, name/address[:port], username, password, options}` per protocol; saved-server collections per type; LAN discovery populates candidates; on-demand credentials.
- Host-key TOFU: show fingerprint on first connect, confirm dialog, warn + block/confirm on change; persist accepted keys per host.
- Private-key auth: accept OpenSSH (`openssh-key-v1`) and PuTTY key files, passphrase prompt for encrypted keys, fingerprint-unlocked saved passwords as an option.
- FTPS explicit; FTP anonymous login option; built-in FTP + WiFi servers with auto-start on WiFi, read-only mode, password, custom port, Quick Settings tiles (server-side, later WO only).
- SMB: negotiate up to SMB3, NTLM auth, SMB1 only via explicit opt-in fallback (JCIFS posture — LGPL, so SMBJ preferred for the MIT build).
- WebDAV: PROPFIND quota; branded presets map to fixed hosts/paths.
- Cloud: OAuth2 with custom-scheme redirect (same pattern as the `xplore` scheme), refresh-token persistence, shared-drives / shared-with-me browsing for OneDrive/Drive; own OAuth credentials, never X-plore's embedded ones.
- AnyShare: short code → PAKE → LAN-direct data channel; relay fallback with size cap; code expiry; both-devices-same-LAN requirement for direct path; never overwrite on receive.
- Sync tasks: 4 modes (bidirectional, src-to-dst, src-to-dst full, move) + repeat interval, runnable between any two filesystem roots (local or remote).
- Cleartext permitted by design for LAN protocols (FTP/SMB/WebDAV) — the MIT app must make the same explicit network-security choice.
- Git: read-only HTTPS browsing without cloning; branches/tags/commits as the paywalled depth.

---

*End of REA Pass 3. No proprietary code, keys, secrets, or token values are reproduced in this report or the worker files. All findings are behavioral descriptions with file/string/class-name/URL evidence pointers. X-plore is proprietary — ideas-only for this MIT repo.*
