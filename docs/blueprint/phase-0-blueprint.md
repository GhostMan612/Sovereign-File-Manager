# Sovereign File Manager — Phase 0 Blueprint

- **Repo:** `GhostMan612/Sovereign-File-Manager` (public)
- **Package (assumed):** `com.sovereign.filemanager`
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
| 30+ | `MANAGE_EXTERNAL_STORAGE` | Via Settings intent only; Play policy declaration owed before any store release (D5). |
| All | SAF `ACTION_OPEN_DOCUMENT_TREE` | Lawful full-folder access on every API level; grants are persistable. |

The app never assumes broad access: if the start dir (`/storage/emulated/0`)
is unreadable it shows a banner offering media permission, the SAF picker,
or all-files Settings — and waits.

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
`/storage/emulated/0/.Sovereign_GGUFs` on 6 Dec 2026 across apps
(**verified** from the StoryWeaver / shared-GGUF work that day; note the
known flag: SPEC v1 D2 and HuntingDog/MemoirForge shipped
`Documents/.Sovereign_GGUFs`, a *different* folder — root is canonical per
Glenn's 6 Dec paste, SPEC D2 needs correcting globally).

For this app that means exactly one thing in WO-001: `.Sovereign_GGUFs` is
an ordinary hidden folder the browser can see when hidden files are shown
(`FileEntry.isHidden` covers it; hidden files are off by default). **No GGUF
features are baked in** — no model listing, no loading, no management UI.
Whether the file manager should surface or manage that folder specially is
decision D3, for Glenn.

## 6. Decisions (Glenn's calls — none decided here)

| # | Decision | Options | Recommendation |
|---|----------|---------|----------------|
| D1 | Free vs premium split | Single free app / free+pro editions (cf. HuntingDog `com.huntingdog` / `.pro`) / in-app unlock | Single free app for WO-001–WO-003; revisit at WO-004 |
| D2 | Root access | No / yes (root-only features, clearly gated) / later | No in WO-001; revisit only if a concrete root-only feature is named |
| D3 | Shared GGUF store surfacing | Treat as ordinary hidden folder / dedicated entry point / manage models (size, delete, verify) | Ordinary hidden folder until a GGUF WO exists |
| D4 | Target device | Moto G (2025) like siblings / broader | **Assumed Moto G (2025)** — confirm |
| D5 | `MANAGE_EXTERNAL_STORAGE` + Play | Side-load/F-Droid only / Play with policy declaration | Side-load first; Play declaration owed before any store release |
| D6 | Package name | `com.sovereign.filemanager` (assumed) / other | Assumed as written — confirm |

## 7. Gates and verification status

| Check | Status |
|-------|--------|
| Pure-JVM unit tests (`FileEntryTest`, `FileSortingTest`, `FileOperationsTest`) | **Run on this VM, counts in `wo-001-seed.md`** — Temurin JDK 17.0.21 + kotlin-compiler-embeddable, no Android SDK needed |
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
