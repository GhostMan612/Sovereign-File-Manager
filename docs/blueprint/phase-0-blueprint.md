# Sovereign File Manager — Phase 0 Blueprint

- **Repo:** `GhostMan612/Sovereign-File-Manager` (public)
- **Package:** `com.sovereign.filemanager` (**decided**, D6 — 6 Dec 2026;
  the hyphenated "Sovereign-FileManager" is not a valid applicationId)
- **Display name:** "Sovereign FileManager" (D6)
- **Target device:** Moto G (2025) (**decided**, D4 — 6 Dec 2026)
- **Stack:** native Android Kotlin + Jetpack Compose, Gradle 8.9 / AGP 8.7.2 /
  Kotlin 2.0.21, minSdk 26, targetSdk 35, JDK 17–21
- **Status:** Phase 0 + WO-001 seed (draft PR). Everything below marked
  **verified** was checked on 6 Dec 2026; **assumed** is a working assumption
  awaiting Glenn; **untested** has not run anywhere yet.
- **Predecessor state (verified):** main was exactly one commit, `5f15838`
  "first commit" (7 Sep 2026), containing only a title-only `README.md`.
  0 PRs, 0 issues, 0 stars.

## 1. What the app is

An **overpowered Android file manager** — offline-first, local-only, no
account, no cloud, no telemetry, no ads, no network calls (the manifest
declares no `INTERNET` permission). The user's own storage is theirs: browse,
search, sort, rename, copy, move and delete files and folders on device, with
full-folder access through the Storage Access Framework (SAF) tree picker
where scoped storage otherwise blocks it.

### Goals

1. Browse any folder the user grants, fast, with directories first and
   sort by name / size / date.
2. Filter by name instantly; later, content search via an on-device index.
3. Rename / copy / move / delete with guards (never silently overwrite,
   never move a folder into itself, never accept a separator in a name).
4. Work fully offline. Nothing leaves the device.
5. Respect scoped storage: SAF tree grants are the lawful full-access path;
   all-files access (`MANAGE_EXTERNAL_STORAGE`) is offered, never assumed.

### Non-goals (WO-001 and beyond, unless a later WO says otherwise)

- Cloud storage, SMB/FTP/WebDAV, or any network file access.
- Root file operations (see D2).
- Media playback / editing — the app opens files with other apps instead.
- Being a launcher, cleaner, or "phone booster".

## 2. Architecture

```text
UI (Compose, single screen in WO-001)
  FileBrowserScreen — list, search, sort menu, details/rename/delete dialogs
  MainActivity      — permission + SAF launchers (Activity-owned)
ViewModel
  FileBrowserViewModel — StateFlow<BrowserUiState>, IO on Dispatchers.IO
Repository
  FileRepository    — listLocalDirectory (java.io.File)
  SafRepository     — listSafDirectory (DocumentFile)
Operations
  FileOperations    — rename / copy / move / delete over java.io.File (pure JVM)
  SafOperations     — copy/move local file -> SAF tree via ContentResolver streams
Model (pure JVM, unit-tested without Android)
  FileEntry         — name / path / isDirectory / size / modified
  SortOrder + sortedByOrder + filterByQuery + formatFileSize + path helpers
```

Rules:

- **Pure logic stays pure.** Anything testable on a plain JDK
  (`FileEntry.kt`, `FileOperations.kt`) imports no Android class. Android-only
  code (`SafOperations`, ViewModel, UI) is covered by the Gradle/device gate.
- **Two access paths, one model.** Local listings use `java.io.File`;
  SAF listings use `DocumentFile`. Both map to `FileEntry`, so the UI never
  branches on the backing store except where the store genuinely differs
  (SAF rename/delete and subfolder navigation are WO-002).
- **No silent destruction.** Delete is confirmed in the UI; operations refuse
  overwrites; cross-volume move is copy-then-delete-only-on-success.
- **No network.** No `INTERNET` permission, no HTTP client, no analytics SDK.

## 3. Permissions (API 26–35)

| API | Read path | Notes |
|-----|-----------|-------|
| 26–29 | `READ_EXTERNAL_STORAGE` (+ `WRITE_EXTERNAL_STORAGE`) | Broad access still grantable. |
| 30–32 | `READ_EXTERNAL_STORAGE` | Scoped storage; media only unless all-files granted. |
| 33+ | `READ_MEDIA_IMAGES` / `VIDEO` / `AUDIO` | Split by media kind; non-media files need SAF or all-files. |
| 30+ | `MANAGE_EXTERNAL_STORAGE` | Via Settings intent only; Play policy verified, see below (D5, decided). |
| All | SAF `ACTION_OPEN_DOCUMENT_TREE` | Lawful full-folder access on every API level; grants are persistable. |

The app never assumes broad access: if the start dir (`/storage/emulated/0`)
is unreadable it shows a banner offering media permission, the SAF picker,
or all-files Settings — and waits.

### All-files access + Google Play (D5 — decided 6 Dec 2026, verified live)

Verified against Google's own policy page (fetched 6 Dec 2026):
<https://support.google.com/googleplay/android-developer/answer/9956427>
("Use of All files access (MANAGE_EXTERNAL_STORAGE) permission", Play
Console Help). The accurate position:

- **File managers are a permitted use.** The policy's permitted-use list
  includes file managers explicitly: "File management — App's core purpose
  involves the access, editing, and management (including maintenance) of
  files and folders outside of its app-specific storage space."
- **Use it only when the privacy-friendly paths cannot serve the purpose.**
  "You should only access the All files access permission when your app
  cannot effectively make use of the more privacy-friendly best practices,
  such as the Storage Access Framework or the MediaStore API."
- **The use must be the app's core functionality** (without it the app is
  "broken or rendered unusable"), and that core functionality "must all be
  prominently documented and promoted in the app's description" (the Play
  store listing).
- **A Permissions Declaration Form in Play Console is required, and Google
  Play must approve it** before the app can ship with the permission on
  Play. "Apps that fail to meet policy requirements or do not submit a
  Permissions Declaration Form may be removed from Google Play."
- **The declaration must justify why SAF / MediaStore is not sufficient**
  for the app's purpose. If how the app uses the permission changes, the
  form must be re-submitted; "deceptive and undeclared uses … may result
  in a suspension of your app and/or termination of your developer
  account."
- **Correction to the earlier shorthand:** this policy page does *not*
  require a video or a privacy policy specifically for the all-files
  declaration — the owed items are the Declaration Form + approval, the
  SAF-insufficiency justification, and the core-functionality store
  description. (A privacy policy is a separate Play listing requirement
  for apps generally, not something this page states for this permission.)

Code path matches the policy: the permission is declared in the manifest
(the declaration is what Play reviews), it is **never requested at
runtime** — the app only opens the system all-files Settings screen via
`Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`, user-initiated,
from the banner — and SAF remains the primary lawful path. Side-load /
F-Droid remains the first release path; the Play Declaration Form +
approval is owed before any store release.

## 4. Phased plan

| WO | Scope | Status |
|----|-------|--------|
| WO-001 | Seed vertical slice: Gradle project, Compose browser (list / navigate / sort / filter / details / rename / delete / local copy-move / SAF copy-move-in), permission + SAF wiring, pure-JVM tests | **This PR (draft)** |
| WO-002 | SAF tree grants, done properly: persist grants, navigate SAF subfolders, rename/delete inside SAF trees, grant management screen | Specced, not built |
| WO-003 | Search + index: on-device filename index (Room/SQLite), content search for text files, recent-files | Specced, not built |
| WO-004 | Archives: ZIP create/extract, TAR/GZ read, archive browsing | Specced, not built |
| WO-005 | Sharing without cloud: open-with, share sheet, SAF-based send to another app, QR-free local handoff notes | Specced, not built |
| WO-006 | Storage insight: folder sizes, largest files, duplicate finder, hidden-folder visibility rules | Specced, not built |
| WO-007 | Bookmarks / favourites, home-folder pinning, per-folder sort memory | Specced, not built |
| WO-008 | Accessibility + hardening pass: TalkBack labels, large-text layout, hostile-audit fixes | Specced, not built |

Later WOs are specced-not-built: no code for them exists in this PR, and no
WO after WO-001 is authorized by this blueprint alone.

## 5. Shared GGUF store — relationship, not a feature

Glenn locked the shared GGUF store folder at internal-storage root
(the `.Sovereign_GGUFs` folder directly under `/storage/emulated/0`) at
21:14 CST on 6 Dec 2026, then **REVERSED it at 22:13 CST the same day**
("Stop, keep Documents"). Canonical folder is now
`/storage/emulated/0/Documents/.Sovereign_GGUFs` (SPEC.md D2, corrected
after the reversal). **Root is out — do not re-propose it.** Model
migration for the AI apps is their job, not this app's.

For this app that means exactly one thing in WO-001: `.Sovereign_GGUFs` is
an ordinary hidden folder the browser can see when hidden files are shown
(`FileEntry.isHidden` covers it; hidden files are off by default) — and
the D3 shortcut below points at the Documents folder, not the root one.

### D3 — DECIDED 6 Dec 2026: dedicated browse-only entry point

The shared GGUF store gets a shortcut in the browser UI ("AI model
folder") that jumps to `/storage/emulated/0/Documents/.Sovereign_GGUFs` when it
exists, visible **without** turning on hidden files. The folder opens as
an ordinary local folder and stays browsable that way too. **No model
management**: no listing models specially, no load/delete/verify/download
— that is the AI apps' job. If the folder does not exist (yet), the
shortcut shows a plain message saying the AI apps create it on first
model download. Implemented in `FileBrowserViewModel.openGgufStore()` +
`FileBrowserScreen`. (Re-pointed from root 6 Dec 2026 ~22:13; see §5.)

## 6. Decisions (Glenn's calls — D1, D3, D4, D5, D6 decided 6 Dec 2026; D2 open)

| # | Decision | Decided position (6 Dec 2026) |
|---|----------|-------------------------------|
| D1 | Free vs premium split | **DECIDED — free + 10-day trial of Pro, paid Pro version, two flavors.** `free` (`com.sovereign.filemanager`) and `pro` (`com.sovereign.filemanager.pro`, `applicationIdSuffix ".pro"`) in `app/build.gradle.kts`, same pattern as HuntingDog. Pure-JVM `TrialClock` (10 days from first-run epoch) with unit tests; a visible, honest "Pro trial — N days left" indicator in the UI. Play Billing / license verification is NOT in scope — a later WO; nothing in this build pretends a purchase was verified. |
| D2 | Root access | **Open.** No in WO-001; revisit only if a concrete root-only feature is named. |
| D3 | Shared GGUF store surfacing | **DECIDED — dedicated browse-only entry point.** "AI model folder" shortcut in the browser jumps to `/storage/emulated/0/Documents/.Sovereign_GGUFs` when it exists, visible without hidden files on; the folder stays browsable as an ordinary folder too. NO model management (no listing/loading/deleting/verifying/downloading) — that is the AI apps' job. Re-pointed from root 6 Dec 2026 ~22:13 (Glenn reversed the 21:14 root lock); root is out. See §5. |
| D4 | Target device | **DECIDED — Moto G (2025)**, confirmed 6 Dec 2026 (was assumed). |
| D5 | `MANAGE_EXTERNAL_STORAGE` + Play | **DECIDED — "make it correct", verified against Google's policy page.** File managers are a permitted use; Play requires the Permissions Declaration Form in Play Console + Google Play approval, a justification for why SAF/MediaStore is not sufficient, and the core functionality documented in the store listing. Code path: Settings intent only, user-initiated, never assumed/requested at runtime; SAF remains the primary lawful path. Side-load/F-Droid first; the Play declaration is owed before any store release. Source: <https://support.google.com/googleplay/android-developer/answer/9956427>. Full wording in §3. |
| D6 | Package name | **DECIDED — `com.sovereign.filemanager`, kept as scaffolded.** Glenn wrote "Sovereign-FileManager", but that literal string is NOT a valid Android applicationId (hyphens and capitals are illegal; an applicationId must be lowercase dot-separated). The app display name is "Sovereign FileManager" (`strings.xml` `app_name` / manifest label), not the id. The hyphen form is never to be re-proposed. |

## 7. Gates and verification status

| Check | Status |
|-------|--------|
| Pure-JVM unit tests (`FileEntryTest`, `FileSortingTest`, `FileOperationsTest`, `TrialClockTest`) | **Run on this VM, counts in `wo-001-seed.md`** — Temurin JDK 17.0.21 + kotlin-compiler-embeddable, no Android SDK needed |
| Full Gradle gate (`.\gradlew.bat testDebugUnitTest` on laptop; CI `testDebugUnitTest` + `assembleDebug`) | **Untested on this VM** — no Android SDK here. Laptop/CI only. Command in `wo-001-seed.md` |
| CI workflow (`.github/workflows/*`) | **Owed, not in this PR** — the token 403s on workflow files; Glenn's browser step |
| Device gate (install on Moto G 2025, browse / rename / SAF copy) | **Untested** — needs a device; steps in `wo-001-seed.md` |
| Compile of the Android module (Compose/UI/SAF code) | **Untested on this VM** — no Android SDK; first compile is the laptop/CI gate. Code was written against stable public APIs only (see §8) |

## 8. Known risks in WO-001 (stated, not hidden)

1. **The Android module has never compiled.** The JVM tests cover the pure
   files only. The Compose/UI/SAF code is written against stable APIs
   (`DocumentFile`, `OpenDocumentTree`, `RequestMultiplePermissions`,
   Material 3 `Scaffold`/`TopAppBar`/`AlertDialog`/`LazyColumn`), but a
   first-compile failure on laptop/CI is possible and would be a fix round,
   not a surprise.
2. **`Environment.getExternalStorageDirectory()` is deprecated** (API 29+)
   but still functional; it is the start dir only, with a SAF fallback.
3. **SAF subfolder navigation and SAF rename/delete are WO-002**, not
   missing-by-accident: the ViewModel says so in the UI when attempted.
4. **No CI workflow in this PR** (token limitation). Until Glenn adds it,
   the laptop gate is the only gate — and GitHub Actions billing was
   **verified failing** on 6 Dec 2026 for IndiOSINT (run with zero steps +
   spending-limit annotation), so CI may not start on this PR either. Check
   and report; do not work around billing.
