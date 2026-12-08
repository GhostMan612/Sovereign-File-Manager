# WO-002 — SAF grant rehydration (no stored table)

- **Branch:** `wo-002-saf-grant-rehydration`
- **Base:** draft PR #1 head `b20ea44` (`wo-001-seed-vertical-slice`)
- **Status:** draft PR, not merged, not ready for review until the laptop
  gate below passes.
- **Upstream:** AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
  Apache-2.0), `misc/SAFManager.java` — no per-file header; the repo
  LICENSE is Apache-2.0. Pass-2 report §3.4. This project is MIT; the
  Apache-2.0 notice for the upstream work is preserved in the source
  headers of `SafGrants.kt` and `SafGrantRehydration.kt`.

## Scope (built)

SAF grants are re-derived at runtime — no stored grant table:

1. **`SafGrants.kt` (pure JVM)** — `SafGrant` (persisted tree Uri,
   tree document id, best-effort display name), `isTreeUri`,
   `extractDocumentId` (percent-decode only — `+` stays `+`, mirroring
   `DocumentsContract`), `findGrantForDocumentId` (first grant whose tree
   root id owns the document id).
2. **`SafGrantRehydration.kt` (Android-only)** — `rehydrate(context)`
   scans `ContentResolver.persistedUriPermissions`, keeps persisted tree
   URIs with read permission, resolves the display name best-effort via
   `DocumentFile`. `grantForDocumentId` for resolving a doc id to its
   grant (WO-002 subfolder navigation will use this).
3. **Wiring** — `MainActivity` rehydrates on launch and after every new
   tree pick; `FileBrowserViewModel` holds `safGrants` in state
   (`setSafGrants` / `openSafGrant`); `FileBrowserScreen` shows a
   "Granted folders" section — tapping one re-opens the tree without
   re-picking.

## Deliberate deviations from upstream (recorded, not accidental)

- **No `com.android.documentsui` pin.** Upstream's Lollipop fallback pins
  the tree intent to that package; pass 2 flags it fragile and this PR
  does not copy it. The plain `OpenDocumentTree()` contract (WO-001)
  is used instead.
- **Boundary-safe prefix match.** Upstream matches with raw
  `docId.startsWith(treeRootId)`, which also matches a *different* volume
  whose id merely shares the prefix (`secondary:AAAA2` would match grant
  `secondary:AAAA`). We match only on a boundary (`/`, `:` or exact
  equality). Covered by `SafGrantTest` ("rejects merely similar volume
  id").
- **No stored display record.** A stored record (name, custom label) is
  still an option, not required — display names are derived live and may
  be null, in which case the tree document id is shown.

## Out of scope (explicitly not built)

- SAF subfolder navigation / SAF rename-delete (the rest of WO-002) —
  `navigateTo` still refuses SAF subfolders with the WO-002 message.
- Releasing/revoking grants (no UI for it yet).
- Any stored grant table (deliberately not built — this is the point).

## Files

```text
app/src/main/java/com/sovereign/filemanager/SafGrants.kt           (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/SafGrantRehydration.kt (new, Android-only)
app/src/main/java/com/sovereign/filemanager/FileBrowserViewModel.kt (safGrants state)
app/src/main/java/com/sovereign/filemanager/MainActivity.kt         (rehydrate on launch/pick)
app/src/main/java/com/sovereign/filemanager/ui/FileBrowserScreen.kt (Granted folders section)
app/src/test/java/com/sovereign/filemanager/SafGrantTest.kt         (new, pure JVM)
docs/blueprint/wo-002-saf-rehydration.md                           (this file)
```

## Acceptance criteria

- [ ] `./gradlew testDebugUnitTest` passes on laptop (or CI).
- [ ] `./gradlew assembleDebug` produces an installable APK.
- [ ] Pick a folder via "Open folder", kill the app, relaunch: the folder
      appears under "Granted folders" and tapping it re-opens the tree
      without re-picking.
- [ ] Picking a second folder adds a second entry; both re-open.
- [ ] Revoking the grant in system Settings removes it from the list on
      next launch (nothing is stored by us, so nothing stale can linger).

## JVM test run (VM)

Same toolchain as WO-001 (`~/workspace/tmp/ve-toolchain/`, Temurin JDK
17.0.21+9, kotlinc-jvm 2.2.0, JUnit 4.13.2). Pure files only:
`FileEntry`, `FileOperations`, `FileRepository`, `TrialClock`,
`SafGrants` + all five test classes.

**Result (verified 7 Dec 2026, this VM): OK — 47/47 tests pass**
(`FileEntryTest` 9 + `FileSortingTest` 7 + `FileOperationsTest` 14 +
`TrialClockTest` 6 + `SafGrantTest` 11).

## Compile-unverified (honest)

The Android-side changes (`SafGrantRehydration`, the `MainActivity` /
`ViewModel` / screen wiring) have never compiled anywhere — no Android
SDK on this VM. The laptop/CI gate must confirm them. The pure-JVM
`SafGrants.kt` + `SafGrantTest.kt` are compiled and run here.
