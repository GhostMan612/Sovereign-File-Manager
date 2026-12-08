# WO-004 — ZIP-only archive helper (archive-as-folder browsing + extract)

- **Branch:** `wo-004-zip-archive-helper`
- **Base:** draft PR #1 head `b20ea44` (`wo-001-seed-vertical-slice`)
- **Status:** draft PR, not merged, not ready for review until the laptop
  gate below passes.
- **Upstream:** AnExplorer (`1hakr/AnExplorer`, `master` @ `e856926`,
  Apache-2.0), `archive/DocumentArchiveHelper.java` +
  `archive/DocumentArchive.java` + `archive/ParsedDocumentId.java` (AOSP
  2015, Apache-2.0) for the structure; `misc/FileUtils.java#uncompress`
  for extraction shape only — its missing zip-slip guard is the hazard
  below, NOT copied. Pass-2 report §3.4. This project is MIT; the
  Apache-2.0 notice for the upstream work is preserved in the source
  headers of the new files. The upstream `ParsedDocumentId` source file
  was not in the fetched evidence set; the id scheme is reconstructed
  from its uses in the helper/archive files.

## Scope (built)

ZIP-only archive-as-folder browsing + guarded extraction, rewritten for
our Compose/`FileEntry` model (no AOSP provider machinery pasted):

1. **`ArchiveIds.kt` (pure JVM)** — delimiter-joined in-archive ids:
   archive path + NUL + entry path (upstream suggests `\0` for
   path-based ids); the archive root itself carries no delimiter.
   `archiveIdOf` / `parseArchiveId` / `isArchiveId`.
2. **`ZipArchive.kt` (pure JVM)** — one opened ZIP over
   `java.util.zip.ZipFile`: in-memory tree built at open, lazy per-entry
   streams, structural validation (duplicate names rejected;
   directory-ness must match the trailing slash, as upstream), and
   synthesis of directories the archive omits (`a/b/c.txt` still lists
   under `a/` and `a/b/`). Entries surface as `FileEntry`s with archive
   ids as paths.
3. **`ArchiveCache.kt` (pure JVM)** — LRU cache of 4 opened archives
   (upstream's `OPENED_ARCHIVES_CACHE_SIZE`), lazy open, eviction closes
   the evicted archive, explicit close per archive and close-all.
   Invalidation differs from upstream by necessity: upstream registers a
   content observer on the archive's notification Uri; we have no
   provider, so staleness is checked on every access against the file's
   last-modified time and size.
4. **`ArchiveTraversalGuard.kt` (pure JVM)** — OUR guard design, not
   upstream's: canonical-path containment (`File.getCanonicalFile`
   folds `.`/`..` and resolves symlinks), so `../` escapes, absolute
   entry names, and symlink-planted escapes are all refused. See the
   hazard section below.
5. **`ArchiveExtractor.kt` (pure JVM)** — two-pass extraction: pass 1
   validates EVERY entry (guard + no-overwrite) before anything is
   written; pass 2 extracts. One unsafe entry fails the whole
   extraction with nothing written. Symlink entries become regular files
   (link text as content); the extractor never creates symlinks.
6. **`FileEntry.isArchive`** — computed flag, ZIP-only, extension-based
   so local and SAF listings match.
7. **Wiring (Android-side)** — `FileBrowserViewModel` gains
   `BrowseSource.ARCHIVE` + `archivePath`/`archiveDir` state, archive
   browsing (`navigateTo` into a zip, in-archive dirs, `navigateUp`
   back out to the local folder), `reload()` through the cache, and
   `extractArchive` (sibling folder named after the archive, fail-closed).
   `FileBrowserScreen` opens archives on tap, shows an "(archive)"
   count suffix + archive icon, and offers Extract in the details dialog
   for local archives. Nested archives and SAF archives are refused
   explicitly (later WO).

## The hazard — upstream `uncompress` has NO zip-slip guard (do NOT copy)

`misc/FileUtils.java#uncompress` extracts with
`new File(destFolder, entry.getName())` and no canonical-path containment
check: a crafted entry named `../evil.txt` (or an absolute path) escapes
the destination. Verified by reading the method (pass 2 §3.4). Our
guard (`ArchiveTraversalGuard.kt`) is a from-scratch design with unit
tests as a first-class item (`ArchiveTraversalGuardTest`, 9 tests):
`../` escapes, absolute names, NUL/blank names, similar-prefix sibling
dirs, and symlink escapes planted inside the destination are all refused;
`a/b/../c.txt` (stays inside) is allowed.

Two deliberate choices, recorded:
- Backslashes are NOT treated as separators. On Android/Linux `\` is a
  legal filename character, so `..\evil` cannot escape here; treating it
  as one would wrongly reject legitimate filenames. A Windows consumer
  must apply its own guard.
- A zip entry that is a symlink (Unix mode) is extracted as a regular
  file containing the link text — never created as a symlink.

## Files

```text
app/src/main/java/com/sovereign/filemanager/ArchiveIds.kt            (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/ZipArchive.kt            (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/ArchiveCache.kt          (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/ArchiveTraversalGuard.kt (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/ArchiveExtractor.kt      (new, pure JVM)
app/src/main/java/com/sovereign/filemanager/FileEntry.kt             (isArchive flag)
app/src/main/java/com/sovereign/filemanager/FileBrowserViewModel.kt  (ARCHIVE source + browsing + extract)
app/src/main/java/com/sovereign/filemanager/ui/FileBrowserScreen.kt  (archive tap, Extract, icon)
app/src/test/java/com/sovereign/filemanager/ArchiveIdTest.kt         (new, pure JVM)
app/src/test/java/com/sovereign/filemanager/ZipArchiveTest.kt        (new, pure JVM)
app/src/test/java/com/sovereign/filemanager/ArchiveCacheTest.kt      (new, pure JVM)
app/src/test/java/com/sovereign/filemanager/ArchiveTraversalGuardTest.kt (new, pure JVM)
app/src/test/java/com/sovereign/filemanager/ArchiveExtractorTest.kt  (new, pure JVM)
app/src/test/java/com/sovereign/filemanager/ArchiveTestHelper.kt     (new, test helper)
app/src/test/java/com/sovereign/filemanager/FileEntryTest.kt         (+isArchive test)
docs/blueprint/wo-004-zip-archives.md                                (this file)
```

## Acceptance criteria

- [ ] `./gradlew testDebugUnitTest` passes on laptop (or CI).
- [ ] `./gradlew assembleDebug` produces an installable APK.
- [ ] Tap a local `.zip`: its contents list like a folder; enter an
      in-archive folder and back out to the local folder.
- [ ] Extract from the details dialog creates a sibling folder with the
      contents; extracting again refuses (already exists).
- [ ] A hostile zip (`../evil.txt` entry) fails extraction with an error
      and writes nothing outside the destination (device-leg check).
- [ ] Editing the zip on disk and re-opening it shows the new contents
      (cache staleness check).

## JVM test run (VM)

Same toolchain as WO-001 (`~/workspace/tmp/ve-toolchain/`, Temurin JDK
17.0.21+9, kotlinc-jvm 2.2.0, JUnit 4.13.2). Pure files only:
`FileEntry`, `FileOperations`, `FileRepository`, `TrialClock`,
`ArchiveIds`, `ZipArchive`, `ArchiveCache`, `ArchiveTraversalGuard`,
`ArchiveExtractor` + all nine test classes.

**Result (verified 7 Dec 2026, this VM): OK — 76/76 tests pass**
(`FileEntryTest` 10 + `FileSortingTest` 7 + `FileOperationsTest` 14 +
`TrialClockTest` 6 + `ArchiveIdTest` 6 + `ZipArchiveTest` 10 +
`ArchiveCacheTest` 7 + `ArchiveTraversalGuardTest` 9 +
`ArchiveExtractorTest` 7).

## Compile-unverified (honest)

The Android-side changes (the `ViewModel` archive browsing/extract and
the screen wiring) have never compiled anywhere — no Android SDK on this
VM. The laptop/CI gate must confirm them. The pure-JVM archive files +
tests are compiled and run here.
