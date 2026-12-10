# StackTagger: Migration Plan

> **From:** the state verified in [`AUDIT_REPORT.md`](./AUDIT_REPORT.md) (HEAD `03c9b88`). **To:** [`TARGET_BLUEPRINT.md`](./TARGET_BLUEPRINT.md). Rules for agents: [`../AGENTS.md`](../AGENTS.md).
> **Baseline verified 2026-12-09** (Linux aarch64, JDK 21, local Gradle 9.3.1; there is no `./gradlew` yet): `compileDebugUnitTestKotlin` and `lintDebug` pass. `assembleDebug` fails (`debug.keystore` missing), `assembleRelease` fails (`my-upload-key.jks` missing), and `testDebugUnitTest` fails 3 of 5 tests (Robolectric 4.16.1 on aarch64). **Phase 1 complete** (`d41297c`): the full gate passes from a clean clone.
> **Plan complete** (2026-12-10, Phase 7): every item is done except **7.5**, which waits for the owner-supplied launcher icon and may run on its own at any time.

## How to use this plan

### Executor protocol (applies to every run, whatever the prompt says)
- **Read:** `AGENTS.md`, this section, and the assigned phase (or item range). Read a `TARGET_BLUEPRINT.md` section only when an item cites it. Do not read or act on other phases.
- **Commits:** each `[ ]` item is **one commit**, made in order, with subject `<type>: <summary> (MIGRATION <id>)`. Tick the item's box in that same commit. Never squash a phase into one commit, amend earlier commits, push, or open a PR.
- **Scope:** touch only the files the phase's **Scope** names. A ticked item is the approval record for any `AGENTS.md` §6 boundary it names; nothing else is approved.
- **Every commit compiles** and passes every gate that exists at that point: the item's *Exit*. "*Exit:* phase gate commands" means the `AGENTS.md` §2 **commit gate** (`./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`, `--continue` allowed), or the **full gate** (the phase Exit Gate) when the item touches a file class `AGENTS.md` §2 lists for it. Other commands an *Exit* names run as written. While iterating, use the `AGENTS.md` §2 fast loop (`spotlessApply` first, so formatting never fails a gate run).
- **Phase end:** after the last item, run the full phase **Exit Gate** in a fresh `git clone` of the branch, exactly as written plus `--no-build-cache` (the shared build cache would otherwise replay earlier outputs instead of building). No other flags and no `clean`; if it passes only with one, stop and report it as a deviation. Then run `./gradlew clean` in that clone (its build directory lives on the RAM disk, `/mnt/fastdisk`) and delete the clone.
- **Stop, don't work around:** if passing a gate would need an out-of-scope edit, a behaviour change the item does not state, a new suppression/disable/`@Ignore`/baseline entry, or a decision the item leaves open, do not commit that item. Stop and report.
- **Gate debt** may only shrink. Lint IDs disabled in 1.6 are removed by the item named next to each. For `config/detekt/baseline.xml`: delete entries whose code you deleted or fixed; never add entries and never run `detektBaseline` again.
- **Manual checks** (S0 and item-specific ones) run on the emulator at **`127.0.0.1:5556`**: `adb connect 127.0.0.1:5556`, then target it explicitly (`adb -s 127.0.0.1:5556 …`, or set `ANDROID_SERIAL=127.0.0.1:5556` for `./gradlew install*`). A check that names API 29 runs on the API 29 emulator at **`127.0.0.1:5557`** instead (same commands with that serial); never substitute another API level. If it is not reachable, stop before the manual checks and ask the user whether it can be enabled. List checks as **not run** only if the user says it cannot. Never report a manual check as passed without doing it.
- **Final report** (your last message): per item, the commit hash and subject, files changed, commands run with results (BUILD status, test pass/fail counts), deviations and why, and open issues. Then the manual checks (PASS / FAIL / not run), and the output of `git log --oneline <first commit of this run>~1..HEAD` and `git status --short`.

### Conventions
- Work top to bottom; do not start a phase until the previous phase's exit gate passes. A run may cover a whole phase or an item range (e.g. "Phase 3, items 3.1–3.4").
- `<pkg>` = `me.azraftaohid.stacktagger`. `§` numbers refer to `TARGET_BLUEPRINT.md` unless prefixed with "audit".
- `DefaultLocale` / `ImplicitDefaultLocale` were fixed in 1.5 and must never be hidden.
- **Smoke check S0** (used by every exit gate): install the debug build, create a stack from 2 gallery photos, place 3 tags on photo 1, switch to photo 2 and place 1 tag (label continues the sequence), undo twice (returns to photo 1), export CSV via share, rotate the device on the workspace. To load photos onto the emulator: `adb -s 127.0.0.1:5556 push <a.jpg> <b.jpg> /sdcard/Pictures/`, then `adb -s 127.0.0.1:5556 shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/<name>.jpg` for each file.

---

## Phase 1: Reproducible build & mechanical gates
**Goal:** Make a fresh clone build, test and lint reproducibly with `./gradlew`, with Spotless, Detekt and Lint wired as gates.

**Scope:** `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `gradle/libs.versions.toml`, root and `app/build.gradle.kts`, new `.editorconfig`, new `config/detekt/*`, the 5 locale-less `String.format` calls (`model/StackModels.kt:127-128`, `data/StackExportEngine.kt:183-184`, `ui/components/ZoomableTaggingCanvas.kt:344`), `app/src/test/**`, `AGENTS.md` §2. Formatting-only changes across `app/src/**/*.kt` in 1.4. **Untouched:** package names, `applicationId`, manifest, `minSdk`, all behaviour other than 1.5.

**Checklist**
- [x] **1.1 Wrapper.** Run `gradle wrapper --gradle-version 9.3.1 --gradle-distribution-sha256-sum <sha256 from gradle.org>`. Commit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` and the updated `gradle-wrapper.properties` (with `distributionSha256Sum`). Check `gradlew` is executable in git (`git ls-files -s gradlew` → `100755`). *Exit:* `./gradlew help`.
- [x] **1.2 Signing (§4.1).** Delete `signingConfigs.debugConfig` and its `debug { signingConfig = … }` assignment, so AGP uses `~/.android/debug.keystore`. `signingConfigs.release` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; `buildTypes.release` assigns it **only if `KEYSTORE_PATH` is set**. Remove the AI Studio "do not remove" comments. *Exit:* `./gradlew assembleDebug assembleRelease` with no env vars (release produces `app-release-unsigned.apk`).
- [x] **1.3 Robolectric.** Bump `robolectric` `4.16.1` → `4.18.1` in the catalog. No other change. *Exit:* `./gradlew testDebugUnitTest` → 5/5 pass on aarch64.
- [x] **1.4 Spotless + ktlint (§4.4).** Add `spotless = "8.12.0"`, `ktlint = "1.8.0"` and the Spotless plugin; configure `kotlin { target("src/**/*.kt") }` and `kotlinGradle { target("*.gradle.kts") }`. Add the root `.editorconfig` from §4.4. Run `./gradlew spotlessApply`, then fix the remaining manual findings (expected 6: 4 `max-line-length`, 1 `no-wildcard-imports`, 1 `backing-property-naming`). Formatting only: no logic changes in this commit. *Exit:* `./gradlew spotlessCheck compileDebugUnitTestKotlin testDebugUnitTest`.
- [x] **1.5 Locale bug fix (audit §3.4).** Pass `Locale.ROOT` to all 5 locale-less `String.format` calls: `SequenceFormatter`, the CSV writer, and the zoom label in `ZoomableTaggingCanvas`. Add JVM tests: padded labels use ASCII digits under a default locale with Arabic-Indic digits (`ar-u-nu-arab`); CSV coordinates use `.` under `Locale.GERMANY`. *Exit:* `./gradlew testDebugUnitTest`; `./gradlew lintDebug` report shows 0 `DefaultLocale`.
- [x] **1.6 Lint gate (§4.2).** Add the §4.2 `lint {}` block exactly. Add a separate, commented gate-debt line `disable += setOf(...)` with **only** these IDs, each tagged with the item that removes it: `UnusedResources`, `RedundantLabel`, `IconLauncherShape`, `MonochromeLauncherIcon`, `IconLocation` (→ 2.6), `ExifInterface` (→ 3.5), `UseKtx` (→ 7.3). No `lint-baseline.xml`. If lint reports any other ID, stop and ask. *Exit:* `./gradlew lintDebug`.
- [x] **1.7 Detekt (§4.3).** Add `detekt = "1.23.8"` and the plugin, `config/detekt/detekt.yml` with `buildUponDefaultConfig = true` and the §4.3 overrides, then generate `config/detekt/baseline.xml` with `./gradlew detektBaseline`. Confirm the baseline contains no `ImplicitDefaultLocale` entry. *Exit:* `./gradlew detekt`.
- [x] **1.8 Promote gates.** Rewrite `AGENTS.md` §2: replace the "pass today / fail today / pending" lists with the `./gradlew` single gate, and record the gate-debt list. *Exit:* the phase gate below.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: **S0** on a debug build installed from a clean clone (`git clone` into a temp dir; no `debug.keystore` present).

---

## Phase 2: Identity, security, manifest, release hardening & variants
**Goal:** Ship the `me.azraftaohid.stacktagger` identity with the blueprint's offline, backup, FileProvider, `minSdk`, R8 and debug-only-demo rules, without touching data-layer logic.

**Scope:** directory move `app/src/{main,test,androidTest}/java/com/example/` → `.../me/azraftaohid/stacktagger/`; `app/build.gradle.kts`, root `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`; `AndroidManifest.xml`; `res/xml/*`, `res/values/{themes,colors}.xml`, `res/drawable*/`, `res/mipmap*/`; `ui/theme/Theme.kt`; new `app/src/debug/java/` and `app/src/release/java/`; demo code in `data/LocalImageStorage.kt`, `data/StackRepository.kt`, `viewmodel/StackViewModel.kt`, `ui/screens/*`, `ui/components/StackDialogs.kt`; new `ArchitectureBoundaryTest`. Deletes `metadata.json`, `.env.example`. **Untouched:** Room schema/DAO logic, counter logic, export logic other than the `SDK_INT` branches, the internal sub-package layout (`model`, `data`, `viewmodel`, `ui.components`, `ui.screens` stay as they are).

**Checklist**
- [x] **2.1 Package identity [Q3].** `git mv` every source and test directory to `<pkg>` (keep sub-packages unchanged); update `package`/`import` lines; set `namespace` and `applicationId` to `me.azraftaohid.stacktagger`. Move only: no other edits. Update the test filter in `AGENTS.md` §2 if it names `com.example`. *Exit:* phase gate commands; uninstall the old `com.aistudio…` dev build, run S0.
- [x] **2.2 Boundary test (§4.5).** Add `app/src/test/java/<pkg>/ArchitectureBoundaryTest.kt`: one test per §2 table row using explicit prefix lists, plus these source-text checks over `src/main/java` (string matching on non-comment lines; no Detekt): no `AndroidViewModel` under `ui`; no `printStackTrace(`, `.localizedMessage` or `println(` anywhere. The test MUST also assert it scanned more than 0 files per source set that exists, so it cannot pass vacuously. Remove `ForbiddenMethodCall` from `config/detekt/detekt.yml`: it needs type resolution, which AGP 9 does not give Detekt, so it never fires (verified); these text checks replace it. Add a `LEGACY_EXEMPT_FILES` set (repo-relative paths) listing today's files that violate a row or a text check (expected: every file under `model/`, `data/`, `viewmodel/`, `ui/components/`, `ui/screens/`); the set may only shrink. Leave the `REPLACE`/destructive-migration check (→ 3.3) and the demo-in-main check (→ 2.8) as `@Ignore`d tests naming their item. Verify it fails when you add a deliberate bad import, then remove it. *Exit:* `./gradlew testDebugUnitTest`.
- [x] **2.3 Offline only [Q1] (§3.E1).** Remove the `secrets` and `google-services` plugins (app, root, catalog `[plugins]`), the `secrets {}` and `googleServices {}` blocks and their import, `googleServices.missing.passthrough` from `gradle.properties`, every commented-out dependency, and unused catalog entries (keep `navigation-compose`, `datastore-preferences`). Delete `.env.example` and `metadata.json` [§7 D7]. Add `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />` (declare `xmlns:tools="http://schemas.android.com/tools"` on `<manifest>`). *Exit:* phase gate commands; `$ANDROID_HOME/build-tools/<latest>/aapt2 dump permissions <release APK>` lists no `uses-permission`. The build directory may be relocated by a Gradle init script, so locate the APK with `find`.
- [x] **2.4 `minSdk 29` [Q2] (§3.E2).** Set `minSdk = 29`; delete the `Build.VERSION.SDK_INT >= Q` branches in `StackExportEngine.kt` (keep the API 29+ path); fix any `ObsoleteSdkInt`. Leave checks for API 31+ (e.g. dynamic color) unchanged. *Exit:* phase gate commands; S0 plus "Save to gallery" on an API 29 emulator.
- [x] **2.5 Backup & FileProvider [Q5] (§3.E3, §3.E4).** `android:allowBackup="false"`; replace `data_extraction_rules.xml` with `<cloud-backup>` excluding every domain (`<device-transfer>` left default, §7 D1); replace `backup_rules.xml` to exclude all domains; reduce `file_paths.xml` to `<cache-path name="exports" path="exports/" />`. Keep the chooser + grant pattern unchanged. *Exit:* phase gate commands; share 2 annotated images and the CSV to another app.
- [x] **2.6 Resources (§3.C4, §5).** Rename `Theme.MyApplication` → `Theme.StackTagger` (manifest + `themes.xml`); delete `MyApplicationTheme` and unused `colors.xml` entries; move the hero image to `drawable-nodpi/` as ≤1080 px wide WebP (keep the resource name `img_hero_stacktagger`); fix the manifest `RedundantLabel`. **Do not change the launcher icon** (`mipmap*/ic_launcher*`, `drawable/ic_launcher_*`, `drawable/img_launcher_icon.jpg`): the owner supplies a new icon later (item 7.5). Remove `UnusedResources` and `RedundantLabel` from the lint gate-debt list (in `app/build.gradle.kts` and `AGENTS.md` §2). In `app/build.gradle.kts`, change the removal tag of `IconLauncherShape`, `MonochromeLauncherIcon` and `IconLocation` from `// 2.6` to `// 7.5`. If `UnusedResources` flags a launcher-icon resource, stop and report; do not delete icon files. *Exit:* phase gate commands; on the emulator check the empty-state hero and that the launcher icon is unchanged.
- [x] **2.7 Release shrinking (§3.E9).** `isMinifyEnabled = true`, `isShrinkResources = true`; `proguard-rules.pro` stays empty. *Exit:* `./gradlew assembleRelease`; for the signed check, create a throwaway keystore **outside the repo** (`keytool -genkeypair -keystore <tmpdir>/smoke.jks -alias smoke -keyalg RSA -keysize 2048 -validity 1 -storepass smokepass -keypass smokepass -dname CN=smoke`), build again with `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` pointing at it, uninstall the debug build (different signature), install the signed release APK, run S0 (except the debug-only actions) and Save to gallery.
- [x] **2.8 Demo debug-only [Q4] (§3.F, §7 D5).** Add `app/src/debug/java/<pkg>/data/demo/DemoContent.kt` (today's demo scene generator; one image per "sample photo" request) and `app/src/release/java/<pkg>/data/demo/DemoContent.kt` (`isAvailable = false`, generators throw `UnsupportedOperationException`), with identical signatures (at minimum `val isAvailable: Boolean`, a stack generator and a single-photo generator; both files declare the same `object DemoContent`). Every `src/main` call site checks `DemoContent.isAvailable` first, so release never calls a throwing generator. Move all demo scene code out of `src/main` (`LocalImageStorage.generateDemoStackImages`, `StackRepository.createDemoStack`/`appendDemoImage`). Delete the startup auto-seed in `StackViewModel`. Remove the "all imports failed → demo photos" fallback in `createStackFromGallery`; show an error instead. Transitional: legacy `StackViewModel` exposes `demoAvailable = DemoContent.isAvailable`, and `btn_empty_create_demo`, the "Load Sample Stack" button in `CreateNewStackDialog`, and `menu_add_demo_angle` are composed only when it is true. Un-`@Ignore` the demo-in-main boundary check, and make `ArchitectureBoundaryTest` scan `src/debug/java` and `src/release/java` too. Delete Detekt baseline entries for the moved code. *Exit:* phase gate commands; debug build: fresh install shows an empty Home (no seeding), "Load Sample Stack" works, "Sample Photo" adds exactly 1 file to `files/stacks/<id>/` (check with `adb -s 127.0.0.1:5556 shell run-as me.azraftaohid.stacktagger ls files/stacks/<id>`); release build: none of the 3 demo actions is visible.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0 on debug; signed release install from 2.7 shows no demo actions; Settings → Apps → StackTagger shows package `me.azraftaohid.stacktagger` and no permissions.

---

## Phase 3: Domain, persistence & counter integrity
> Large phase: run it as two executor runs, items 3.1–3.4, then 3.5–3.8.

**Goal:** Move rules into a pure `domain` layer and make the data layer (schema v1, transactional counter, files, settings, export) match §3.A–E, with tests, while the legacy UI keeps working on top of it.

**Scope:** new `<pkg>/domain/**`, `<pkg>/data/{db,files,export,settings}/**`, `<pkg>/data/RoomStackRepository.kt`, `<pkg>/StackTaggerApp.kt`, `<pkg>/AppContainer.kt`, `app/schemas/`, manifest `android:name`, catalog/`app/build.gradle.kts` (Room plugin, room-testing, exifinterface, datastore). Replaces `model/StackModels.kt`, `data/StackDatabase.kt`, `data/StackRepository.kt`, `data/LocalImageStorage.kt`, `data/StackExportEngine.kt`. Legacy `viewmodel/StackViewModel.kt` changes **only** its calls into the data layer and its `model.*` imports. `app/src/test/**`. In `ui/**`, mechanical edits only: `model.*` → `domain.model.*`/`domain.logic.*` imports (3.1) and `imageUri` → `localPath` at its 3 call sites (3.3). **Untouched:** all other `ui/**` code, `MainActivity.kt` navigation, dialogs.

**Checklist**
- [x] **3.1 Domain logic (§3.A3, §3.A4, §3.E5).** Move `StackModels.kt` into `domain/model` + `domain/logic` (`SequenceFormatter`, `TagMetricsCalculator`). Add `TagRenumbering` (single-delete and multi-tag removal as one pure function; shift by the **deleted** tag's step; keep custom labels; floor at `startValue`), the alphabetic counter floor of `1`, and `CsvReportFormatter` (RFC 4180 incl. `\r`, formula prefix `'`, `Locale.ROOT`, BOM). Legacy DAO default methods and `StackExportEngine` call these instead of their own copies. JVM tests per §4.7 incl. `1,2,3,4,9` delete `3` → `1,2,3,8`, counter `13`. Shrink `LEGACY_EXEMPT_FILES`. *Exit:* phase gate commands.
- [x] **3.2 Domain contracts.** Add `domain/StackRepository`, `StackExporter`, `SettingsRepository` interfaces and models `StackSummary`, `AppSettings(keepPhotoMetadata = false, maxImportDimension = 3072)`, `ImportResult(imported, failed)`, `ExportResult`. No implementations yet. *Exit:* phase gate commands.
- [x] **3.3 Schema v1 (§3.A2, §3.A7, §3.D1, §2).** *Persistence-breaking; approved by §7 D7 (fresh install).* Add the Room Gradle plugin + `room { schemaDirectory("$projectDir/schemas") }` and `testImplementation(room-testing)`. Split into `data/db` (entities, `StackDao`, `StackDatabase`, mappers, `StackSummaryRow`). Database `version = 1`, `exportSchema = true`, no `fallbackToDestructiveMigration`, no `OnConflictStrategy.REPLACE`. Add `tag_items.placementOrder` and `stack_images.relativePath` (replacing `imageUri`); the mapper resolves to `StackImage.localPath`; `LocalImageStorage` returns relative paths. Commit `app/schemas/.../1.json`. Un-`@Ignore` the `REPLACE`/destructive boundary check. Until the first public release, schema v1 may be edited in place (regenerate `1.json`, uninstall dev builds); after it, every bump needs a `Migration` + `MigrationTestHelper` test. *Exit:* phase gate commands; uninstall, then S0.
- [x] **3.4 Transactional counter (§3.A1–A5, audit §3.1 High).** DAO `@Transaction`s that read the counter from the DB: `placeTag(stackId, imageId, nx, ny, now)`, `adjustCounterByStep`, `setCounter`, `undoLastTag` (by `placementOrder`), `clearAllTags` (single `DELETE … WHERE stackId`), `deleteTag(renumber)` via `TagRenumbering`; alphabetic floor enforced in counter writes. Legacy `StackViewModel` calls them and no longer computes absolute counter values. Robolectric tests: two sequential `placeTag` calls → consecutive numbers with no ViewModel; undo/subsequent by `placementOrder`; atomic clear; mixed-step renumber; existing 2 DAO scenarios kept as regression tests. *Exit:* phase gate commands; S0 plus tap 10 times quickly → 10 unique consecutive labels; press `+` 5 times quickly → counter advanced by exactly 5 steps.
- [x] **3.5 `ImageFileStore` (§3.C2, §3.D3, §3.E8 import).** Add `androidx.exifinterface:1.4.2`. Replace `LocalImageStorage` with instance class `data/files/ImageFileStore(context, ioDispatcher = Dispatchers.IO)`: cap from `maxImportDimension`, explicit `OutOfMemoryError` catch in decode **and** rotate (→ failed), copy all readable EXIF onto the internal copy with `Orientation = 1` and updated dimensions, relative paths, delete files of a failed/cancelled import, `ImportResult` counts. Remove `ExifInterface` from lint gate debt. Robolectric tests per §4.7. *Exit:* phase gate commands; import a portrait-EXIF photo (displays upright) and 1 corrupt file among 3 (snackbar reports 2 imported, 1 failed).
- [x] **3.6 Settings store (§3.G).** Add `datastore-preferences:1.1.7`; `data/settings/DataStoreSettingsRepository` (one Preferences file, `Flow<AppSettings>` + update). Robolectric test for defaults and round trip. *Exit:* phase gate commands.
- [x] **3.7 Exporter (§3.E5–E8).** Replace `StackExportEngine` with `data/export/AndroidStackExporter` + `TagBitmapRenderer`: CSV via `CsvReportFormatter`; MediaStore save succeeds only if `openOutputStream` is non-null and `compress` returns true, otherwise delete the pending row; EXIF copied onto exported JPEGs only when `keepPhotoMetadata` (read at export time); no `printStackTrace()`, `Log` + fixed English messages; chooser + grant pattern unchanged. Robolectric tests per §4.7. *Exit:* phase gate commands; Save to gallery, share images, share CSV; open the CSV in a spreadsheet (no formula evaluation for a label `=1+1`, `•` renders).
- [x] **3.8 Repository & wiring (§1).** Add `data/RoomStackRepository` (implements `domain.StackRepository`, incl. `observeStackSummaries`, `observeStack`, `removeImage(stackId, imageId, renumberSubsequent)` with file delete after commit), `StackTaggerApp` (manifest `android:name`) and `AppContainer` (repository, exporter, settings, `demoAvailable`). Legacy `StackViewModel` gets its dependencies from `AppContainer` instead of `StackDatabase.getInstance`. Delete the old `data/StackRepository.kt`. Robolectric tests for `removeImage` §3.D2 cases. Shrink `LEGACY_EXEMPT_FILES`; detekt baseline may only shrink. *Exit:* phase gate commands.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: uninstall, then S0; rapid-tap check from 3.4; export checks from 3.7.

---

## Phase 4: Navigation shell & Home slice
**Goal:** Replace the `Crossfade` switch with string-route Navigation and move Home onto `StacksHomeViewModel`, with process-death-safe stack creation.

**Scope:** `MainActivity.kt`, new `ui/navigation/StackTaggerNavHost.kt`, new `ui/home/**` (from `ui/screens/StacksHomeScreen.kt` and `CreateNewStackDialog` in `StackDialogs.kt`), `AppContainer.kt`, catalog/`app/build.gradle.kts` (navigation-compose). Legacy `StackViewModel` loses Home responsibilities only. **Untouched:** Workspace screen, its dialogs, canvas.

**Checklist**
- [x] **4.1 NavHost (§1, §3.B).** Add `navigation-compose:2.8.9`; `StackTaggerNavHost` with routes `home`, `workspace/{stackId}`; Photo Picker launchers move into it; `MainActivity` only calls `enableEdgeToEdge()` and hosts the nav graph. Transitional: the `workspace/{stackId}` destination still renders the legacy workspace, driven by the legacy `StackViewModel` selecting `stackId`. *Exit:* phase gate commands; open a stack, system back returns to Home, rotate on both screens.
- [x] **4.2 `StacksHomeViewModel` (§3.B1, §3.B3, §3.C1).** Factory via `viewModelFactory { initializer { … } }`; observes `StackSummary`; new-stack draft (`name`, `prefix`, `startValue`) in `SavedStateHandle`; `demoAvailable` from `AppContainer`; events via `Channel(BUFFERED)` collected in `repeatOnLifecycle(STARTED)`; `ImportResult` messaging (all failed / partial); `ActivityNotFoundException` → snackbar. Move screen + `CreateStackDialog` to `ui/home/`. JVM tests with fakes per §4.7. *Exit:* phase gate commands; process-death check: open the picker from Create Stack, run `adb shell am kill me.azraftaohid.stacktagger` from another shell, pick photos → stack is created with the typed name/prefix/start.
- [x] **4.3 Delete confirmation (§3.A8).** `ui/home/DeleteStackDialog` naming the stack with photo and tag counts; the trash icon opens it. ViewModel test. *Exit:* phase gate commands; cancel keeps the stack, confirm deletes it and its `files/stacks/<id>/`.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0; process-death check from 4.2; release build shows no demo button on Home.

---

## Phase 5: Workspace slice
**Goal:** Move the workspace onto `WorkspaceViewModel`, split the dialogs, fix canvas performance and add image removal.

**Scope:** new `ui/workspace/**` (from `ui/screens/StackWorkspaceScreen.kt`, `ui/components/{ZoomableTaggingCanvas,TagBadgeComposable,ConfigBottomSheet}.kt` and the workspace dialogs in `StackDialogs.kt`), `StackTaggerNavHost.kt`, `AppContainer.kt`. **Untouched:** `ui/home/**`, data layer (except bugs found by new tests, as separate commits).

**Checklist**
- [x] **5.1 `WorkspaceViewModel` (§3.B1, §3.C1).** `stackId` from `SavedStateHandle`, `selectedImageId` saved; observes `observeStack(stackId)` only; per-image tag counts computed once per emission; counter actions call the transactional repository methods; buffered events. Wire the `workspace/{stackId}` route to it. JVM tests (restore, retroactive preference matrix, `demoAvailable = false` hides Sample Photo). *Exit:* phase gate commands; S0; kill the process with the picker open from "Add photos" → append lands in the same stack.
- [x] **5.2 Split dialogs (§5).** One file per dialog in `ui/workspace/`: `TagInspectorDialog`, `RetroactiveDialogs`, `StackSettingsDialog`, `QuickCounterDialog`, `ExportBottomSheet` (drop unused `activeImageTitle`), `ConfigBottomSheet` (alphabetic floor in the counter UI). Drafts use `rememberSaveable`. Behaviour unchanged otherwise. *Exit:* phase gate commands; rotate with each dialog open → draft kept.
- [x] **5.3 Canvas (§3.C3, §3.B2).** Measure each label once; read `zoomScale`/`panOffset` in `Modifier.offset {}`/`graphicsLayer {}`; `key(tag.id)`; `rememberSaveable` zoom/pan with an `Offset` `Saver`; `Locale.ROOT` zoom label. Gesture logic unchanged. *Exit:* phase gate commands; pinch-zoom, pan, tap-to-tag, drag a tag, rotate while zoomed.
- [x] **5.4 Remove image [Q8] (§3.D2, §7 D3, D4).** `RemoveImageDialog`: names the photo and its tag count; offers "Re-number subsequent" / "Keep labels" / "Cancel" only when another image has later tags, else "Remove" / "Cancel"; disabled with a hint on the last image. ViewModel tests for the choice and pass-through. *Exit:* phase gate commands; run the three §3.D2 cases by hand.
- [x] **5.5 UI smoke test (§4.7).** Robolectric Compose test: create stack → tap to tag → switch photo (shared counter) → undo across photos → delete with confirmation, using the existing `testTag`s. *Exit:* phase gate commands.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0 plus the 5.1 process-death check and the 5.4 cases.

---

## Phase 6: Settings slice
**Goal:** Expose `keepPhotoMetadata` and `maxImportDimension` in a Settings destination.

**Scope:** new `ui/settings/{SettingsScreen,SettingsViewModel}.kt`, `StackTaggerNavHost.kt` (`settings` route), `ui/home/StacksHomeScreen.kt` (settings action), `AppContainer.kt`. **Untouched:** data layer, workspace.

**Checklist**
- [x] **6.1 Settings screen (§3.G, [Q6], [Q7], §7 D6).** `SettingsViewModel` over `SettingsRepository`; toggle "Keep photo metadata on export" (default off); import size 2048 / 3072 / 4096 (default 3072, applies to future imports). Reached from a Home action. JVM tests with a fake repository. *Exit:* phase gate commands; toggle metadata on → exported JPEG has EXIF (`exiftool`/Photos details), off → none, including photos imported before the change; set 2048 → next import's file is ≤2048 px.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0; the 6.1 checks on a signed release build.

---

## Phase 7: Legacy cleanup
**Goal:** Delete the transitional code and gate debt so the codebase matches the blueprint with no exemptions.

**Scope:** `viewmodel/`, `ui/components/`, `ui/screens/`, any remaining legacy files, launcher-icon resources (7.5 only), `ArchitectureBoundaryTest.kt`, `config/detekt/baseline.xml`, `app/build.gradle.kts` lint block, `app/src/{test,androidTest}/**/Example*.kt`, `AGENTS.md`. **Untouched:** behaviour.

**Checklist**
- [x] **7.1 Delete legacy.** Remove `StackViewModel` and the `viewmodel`, `ui/components`, `ui/screens` packages once nothing references them. `LEGACY_EXEMPT_FILES` becomes empty; delete it. *Exit:* phase gate commands.
- [x] **7.2 Detekt baseline to zero.** Fix the remaining issues (named constants for `MagicNumber`, specific exception types for `TooGenericExceptionCaught`/`SwallowedException`, size/complexity), then delete `config/detekt/baseline.xml` and its config reference. *Exit:* `./gradlew detekt`.
- [x] **7.3 Lint debt: `UseKtx`.** Fix the remaining `UseKtx` hits and remove it from the gate-debt list. *Exit:* `./gradlew lintDebug`.
- [x] **7.4 Tests.** Replace `ExampleUnitTest`/`ExampleRobolectricTest`/`ExampleInstrumentedTest` with tests in their target packages (the 2 DAO scenarios already live on from 3.4); confirm every §4.7 row has coverage. *Exit:* `./gradlew testDebugUnitTest`.
- [ ] **7.5 Launcher icon (owner-supplied).** Run only when the owner has supplied the icon assets; it may run as a standalone item at any time after 2.6. Install the supplied adaptive icon (background, foreground and monochrome layers, artwork within the 66 dp safe zone of the 108 dp canvas) in `mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml` (move them out of `mipmap-anydpi-v26/`, since `minSdk 29` ≥ 26). Delete the old `mipmap-*dpi/ic_launcher*.png`, `drawable/img_launcher_icon.jpg` and any replaced `drawable/ic_launcher_*` files. Remove `IconLauncherShape`, `MonochromeLauncherIcon` and `IconLocation` from the gate debt; if the gate-debt `disable +=` list is now empty, delete it. *Exit:* phase gate commands; on the emulator check the icon under the circle and squircle masks and the themed icon (Android 13+, Themed icons on).
- [x] **7.6 Docs.** Update `AGENTS.md`: remove §5 legacy references to `com.example`, the gate-debt list and the pre-Phase-1 notes. Mark this plan complete. *Exit:* phase gate.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0 on debug; full walkthrough on a signed release build (create, tag across photos, undo, remove image with renumber, delete stack, settings, all three exports).
