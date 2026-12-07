# WO-001 — Seed vertical slice

- **Branch:** `wo-001-seed-vertical-slice`
- **Base:** main `5f15838` ("first commit", 7 Sep 2026 — the whole repo was a
  title-only README before this PR)
- **Status:** draft PR, not merged, not ready for review until the laptop
  gate below passes.

## Scope (built)

Minimal but real and compiling-shaped:

1. **Gradle project** — `settings.gradle.kts`, root `build.gradle.kts`
   (AGP 8.7.2 / Kotlin 2.0.21 / KSP 2.0.21-1.0.27, Gradle 8.9), version
   catalog `gradle/libs.versions.toml`, `gradle.properties`, wrapper
   properties + `gradlew` / `gradlew.bat` / wrapper jar.
2. **App module** — `com.sovereign.filemanager`, compileSdk 35, minSdk 26,
   targetSdk 35, `0.1.0-alpha`, Compose BOM 2024.10.01, Material 3.
3. **Compose file browser** — list a directory, enter subfolders, go up,
   sort by name/size/date (directories first), filter by name, show hidden
   files toggle, file details (size, modified), rename / delete (confirmed),
   local copy/move, SAF copy/move-in via a picked destination folder.
4. **Permission handling** — `READ_MEDIA_*` (33+), `READ_EXTERNAL_STORAGE`
   (30–32), read/write (26–29), SAF tree picker with persistable grant,
   all-files-access Settings intent (30+). Banner when the start dir is
   unreadable; nothing is forced.
5. **Pure-JVM unit tests** — file model, sorting, filtering, size
   formatting, path helpers, rename/copy/move/delete/list over real temp
   directories. Run on this VM (see below).
6. **Docs** — this file + `phase-0-blueprint.md`; README updated (title
   kept); MIT LICENSE (same as LexiForge); `.gitignore`.

## Out of scope (explicitly not built)

- SAF subfolder navigation, SAF rename/delete (WO-002).
- Search index, archives, sharing, storage insight, bookmarks (WO-003+).
- Any GGUF feature (see blueprint §5 / D3).
- CI workflow (token 403 on `.github/workflows/*` — Glenn's browser step).
- Root access, premium split (D1/D2 — Glenn's calls).

## Files

```text
README.md  LICENSE  .gitignore
settings.gradle.kts  build.gradle.kts  gradle.properties
gradle/libs.versions.toml
gradle/wrapper/gradle-wrapper.properties
gradlew  gradlew.bat  gradle/wrapper/gradle-wrapper.jar
app/build.gradle.kts  app/proguard-rules.pro
app/src/main/AndroidManifest.xml
app/src/main/res/values/{strings,colors,themes}.xml
app/src/main/res/drawable/{ic_launcher_foreground,ic_launcher_background}.xml
app/src/main/res/mipmap-anydpi-v26/{ic_launcher,ic_launcher_round}.xml
app/src/main/java/com/sovereign/filemanager/
  FileEntry.kt  FileOperations.kt  FileRepository.kt  SafRepository.kt
  SafOperations.kt  FileBrowserViewModel.kt  MainActivity.kt
  ui/FileBrowserScreen.kt
app/src/test/java/com/sovereign/filemanager/
  FileEntryTest.kt  FileSortingTest.kt  FileOperationsTest.kt
docs/blueprint/phase-0-blueprint.md  docs/blueprint/wo-001-seed.md
```

## Acceptance criteria

- [ ] `./gradlew testDebugUnitTest` passes on laptop (or CI).
- [ ] `./gradlew assembleDebug` produces an installable APK.
- [ ] App launches on Moto G (2025), lists `/storage/emulated/0`, navigates
      into a subfolder and back up.
- [ ] Sort (name/size/date) and name filter visibly reorder/filter the list.
- [ ] Rename and delete work on a test file; delete asks first.
- [ ] SAF "Open folder" lists a picked folder; copy-to into it works.
- [ ] No `INTERNET` permission in the manifest; no network calls in the app.

## JVM test run (VM)

The pure-logic files need no Android SDK. How it was run here (and how to
repeat it): the VM has no system JDK, but a Temurin JDK 17.0.21+9 and a
Kotlin compiler toolchain already exist at `~/workspace/tmp/ve-toolchain/`
(left there by the Vision-Engine/StoryWeaver builders — that is how their
JVM tests ran on this VM). The run:

```bash
JDK=~/workspace/tmp/ve-toolchain/jdk-17.0.21+9
TC=~/workspace/tmp/ve-toolchain
MAIN=app/src/main/java/com/sovereign/filemanager
TEST=app/src/test/java/com/sovereign/filemanager
OUT=~/workspace/file-manager/.jvm-test-out
CP="$TC/kotlin-compiler-embeddable.jar:$TC/kotlin-stdlib.jar:$TC/annotations.jar:\
$TC/kotlinx-coroutines-core-jvm.jar:$TC/kotlinx-coroutines-core.jar"
$JDK/bin/java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect \
  -cp $TC/kotlin-stdlib.jar:$TC/junit.jar:$TC/hamcrest.jar -d $OUT \
  $MAIN/FileEntry.kt $MAIN/FileOperations.kt $MAIN/FileRepository.kt \
  $TEST/FileEntryTest.kt $TEST/FileSortingTest.kt $TEST/FileOperationsTest.kt
$JDK/bin/java -cp $OUT:$TC/kotlin-stdlib.jar:$TC/junit.jar:$TC/hamcrest.jar:\
$TC/kotlinx-coroutines-core-jvm.jar \
  org.junit.runner.JUnitCore \
  com.sovereign.filemanager.FileEntryTest \
  com.sovereign.filemanager.FileSortingTest \
  com.sovereign.filemanager.FileOperationsTest
```

Only the pure files compile here (`FileEntry`, `FileOperations`,
`FileRepository` + the three test classes). The Android-only files
(`SafRepository`, `SafOperations`, `FileBrowserViewModel`, `MainActivity`,
`FileBrowserScreen`) need the Android SDK and are laptop/CI-gate-only.

**Result (verified 6 Dec 2026 ~21:40 CST, this VM): OK — 30/30 tests pass**
(`FileEntryTest` 9 + `FileSortingTest` 7 + `FileOperationsTest` 14;
JUnit 4.13.2, kotlinc-jvm 2.2.0, Temurin JDK 17.0.21+9, 0.292 s).
Compile was clean — no errors. Two toolchain gotchas, both fixed in the
command above: the embeddable compiler needs `kotlin-stdlib` *and*
`kotlinx-coroutines-core-jvm` on its own launch classpath, and JUnit +
Hamcrest must be on the compile `-cp`, not just the run classpath.

## Laptop gate (Glenn)

```powershell
# PowerShell, repo root, fresh terminal:
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"  # adjust to your install; JDK 17-21 only (JDK 25 is unsupported)
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Then install `app/build/outputs/apk/debug/app-debug.apk` on the Moto G and
run the acceptance criteria above.

## CI (owed)

No workflow file in this PR (token 403 on `.github/workflows/*`). Glenn's
browser step: add a workflow running `testDebugUnitTest` + `assembleDebug`
on JDK 17. Until then the laptop gate is the only gate — and GitHub Actions
billing was verified failing on 6 Dec 2026 for IndiOSINT, so CI may not
start here either; check the PR's Checks tab and report honestly.
