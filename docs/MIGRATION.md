# StackTagger: Migration Plan

> **From:** the state verified in [`AUDIT_REPORT.md`](./AUDIT_REPORT.md) (HEAD `03c9b88`). **To:** [`TARGET_BLUEPRINT.md`](./TARGET_BLUEPRINT.md). Rules for agents: [`../AGENTS.md`](../AGENTS.md).
> **Baseline verified 2026-12-09** (Linux aarch64, JDK 21, local Gradle 9.3.1; there is no `./gradlew` yet): `compileDebugUnitTestKotlin` and `lintDebug` pass. `assembleDebug` fails (`debug.keystore` missing), `assembleRelease` fails (`my-upload-key.jks` missing), and `testDebugUnitTest` fails 3 of 5 tests (Robolectric 4.16.1 on aarch64).

## How to use this plan
- Each `[ ]` item is **one commit**. Work top to bottom; do not start a phase until the previous phase's exit gate passes.
- Tick the box in the same commit that does the work. A ticked item is the approval record for any `AGENTS.md` §6 boundary it names.
- Every commit must compile and pass every gate that already exists at that point. No commit may leave the app uncompilable.
- `<pkg>` = `me.azraftaohid.stacktagger`. `§` numbers refer to `TARGET_BLUEPRINT.md` unless prefixed with "audit".
- **Gate debt** (temporary, may only shrink): lint IDs disabled in 1.6 and the Detekt baseline from 1.7. Each disabled ID names the item that re-enables it. `DefaultLocale` / `ImplicitDefaultLocale` are fixed (1.5), never hidden.
- **Smoke check S0** (used by every exit gate): install the debug build, create a stack from 2 gallery photos, place 3 tags on photo 1, switch to photo 2 and place 1 tag (label continues the sequence), undo twice (returns to photo 1), export CSV via share, rotate the device on the workspace.

---

## Phase 1: Reproducible build & mechanical gates
**Goal:** Make a fresh clone build, test and lint reproducibly with `./gradlew`, with Spotless, Detekt and Lint wired as gates.

**Scope:** `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `gradle/libs.versions.toml`, root and `app/build.gradle.kts`, new `.editorconfig`, new `config/detekt/*`, the 5 locale-less `String.format` calls (`model/StackModels.kt:127-128`, `data/StackExportEngine.kt:183-184`, `ui/components/ZoomableTaggingCanvas.kt:344`), `app/src/test/**`, `AGENTS.md` §2. Formatting-only changes across `app/src/**/*.kt` in 1.4. **Untouched:** package names, `applicationId`, manifest, `minSdk`, all behaviour other than 1.5.

**Checklist**
- [x] **1.1 Wrapper.** Run `gradle wrapper --gradle-version 9.3.1 --gradle-distribution-sha256-sum <sha256 from gradle.org>`. Commit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` and the updated `gradle-wrapper.properties` (with `distributionSha256Sum`). Check `gradlew` is executable in git (`git ls-files -s gradlew` → `100755`). *Exit:* `./gradlew help`.
- [ ] **1.2 Signing (§4.1).** Delete `signingConfigs.debugConfig` and its `debug { signingConfig = … }` assignment, so AGP uses `~/.android/debug.keystore`. `signingConfigs.release` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; `buildTypes.release` assigns it **only if `KEYSTORE_PATH` is set**. Remove the AI Studio "do not remove" comments. *Exit:* `./gradlew assembleDebug assembleRelease` with no env vars (release produces `app-release-unsigned.apk`).
- [ ] **1.3 Robolectric.** Bump `robolectric` `4.16.1` → `4.18.1` in the catalog. No other change. *Exit:* `./gradlew testDebugUnitTest` → 5/5 pass on aarch64.
- [ ] **1.4 Spotless + ktlint (§4.4).** Add `spotless = "8.12.0"`, `ktlint = "1.8.0"` and the Spotless plugin; configure `kotlin { target("src/**/*.kt") }` and `kotlinGradle { target("*.gradle.kts") }`. Add the root `.editorconfig` from §4.4. Run `./gradlew spotlessApply`, then fix the remaining manual findings (expected 6: 4 `max-line-length`, 1 `no-wildcard-imports`, 1 `backing-property-naming`). Formatting only: no logic changes in this commit. *Exit:* `./gradlew spotlessCheck compileDebugUnitTestKotlin testDebugUnitTest`.
- [ ] **1.5 Locale bug fix (audit §3.4).** Pass `Locale.ROOT` to all 5 locale-less `String.format` calls: `SequenceFormatter`, the CSV writer, and the zoom label in `ZoomableTaggingCanvas`. Add JVM tests: padded labels use ASCII digits under a default locale with Arabic-Indic digits (`ar-u-nu-arab`); CSV coordinates use `.` under `Locale.GERMANY`. *Exit:* `./gradlew testDebugUnitTest`; `./gradlew lintDebug` report shows 0 `DefaultLocale`.
- [ ] **1.6 Lint gate (§4.2).** Add the §4.2 `lint {}` block exactly. Add a separate, commented gate-debt line `disable += setOf(...)` with **only** these IDs, each tagged with the item that removes it: `UnusedResources`, `RedundantLabel`, `IconLauncherShape`, `MonochromeLauncherIcon`, `IconLocation` (→ 2.6), `ExifInterface` (→ 3.5), `UseKtx` (→ 7.3). No `lint-baseline.xml`. If lint reports any other ID, stop and ask. *Exit:* `./gradlew lintDebug`.
- [ ] **1.7 Detekt (§4.3).** Add `detekt = "1.23.8"` and the plugin, `config/detekt/detekt.yml` with `buildUponDefaultConfig = true` and the §4.3 overrides, then generate `config/detekt/baseline.xml` with `./gradlew detektBaseline`. Confirm the baseline contains no `ImplicitDefaultLocale` entry. *Exit:* `./gradlew detekt`.
- [ ] **1.8 Promote gates.** Rewrite `AGENTS.md` §2: replace the "pass today / fail today / pending" lists with the `./gradlew` single gate, and record the gate-debt list. *Exit:* the phase gate below.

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
- [ ] **2.1 Package identity [Q3].** `git mv` every source and test directory to `<pkg>` (keep sub-packages unchanged); update `package`/`import` lines; set `namespace` and `applicationId` to `me.azraftaohid.stacktagger`. Move only: no other edits. Update the test filter in `AGENTS.md` §2 if it names `com.example`. *Exit:* phase gate commands; uninstall the old `com.aistudio…` dev build, run S0.
- [ ] **2.2 Boundary test (§4.5).** Add `app/src/test/java/<pkg>/ArchitectureBoundaryTest.kt`: one test per §2 table row using explicit prefix lists, plus the source checks (no `AndroidViewModel` under `ui`). Add a `LEGACY_EXEMPT_FILES` set listing today's files that violate a row (expected: every file under `model/`, `data/`, `viewmodel/`, `ui/components/`, `ui/screens/`); the set may only shrink. Leave the `REPLACE`/destructive-migration check (→ 3.3) and the demo-in-main check (→ 2.8) as `@Ignore`d tests naming their item. Verify it fails when you add a deliberate bad import, then remove it. *Exit:* `./gradlew testDebugUnitTest`.
- [ ] **2.3 Offline only [Q1] (§3.E1).** Remove the `secrets` and `google-services` plugins (app, root, catalog `[plugins]`), the `secrets {}` and `googleServices {}` blocks and their import, `googleServices.missing.passthrough` from `gradle.properties`, every commented-out dependency, and unused catalog entries (keep `navigation-compose`, `datastore-preferences`). Delete `.env.example` and `metadata.json` [§7 D7]. Add `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />`. *Exit:* phase gate commands; `aapt2 dump permissions` on the release APK lists no permissions.
- [ ] **2.4 `minSdk 29` [Q2] (§3.E2).** Set `minSdk = 29`; delete the `Build.VERSION.SDK_INT >= Q` branches in `StackExportEngine.kt` (keep the API 29+ path); fix any `ObsoleteSdkInt`. *Exit:* phase gate commands; S0 plus "Save to gallery" on an API 29 emulator.
- [ ] **2.5 Backup & FileProvider [Q5] (§3.E3, §3.E4).** `android:allowBackup="false"`; replace `data_extraction_rules.xml` with `<cloud-backup>` excluding every domain (`<device-transfer>` left default, §7 D1); replace `backup_rules.xml` to exclude all domains; reduce `file_paths.xml` to `<cache-path name="exports" path="exports/" />`. Keep the chooser + grant pattern unchanged. *Exit:* phase gate commands; share 2 annotated images and the CSV to another app.
- [ ] **2.6 Resources (§3.C4, §5).** Rename `Theme.MyApplication` → `Theme.StackTagger` (manifest + `themes.xml`); delete `MyApplicationTheme` and unused `colors.xml` entries; move the hero image to `drawable-nodpi/` as ≤1080 px WebP; replace the JPEG launcher foreground with an adaptive icon (vector or 108dp-safe-zone WebP) plus a monochrome layer; fix the manifest `RedundantLabel`. Remove `UnusedResources`, `RedundantLabel`, `IconLauncherShape`, `MonochromeLauncherIcon`, `IconLocation` from the lint gate-debt list. *Exit:* phase gate commands; check the launcher icon (normal + themed) and the empty-state hero.
- [ ] **2.7 Release shrinking (§3.E9).** `isMinifyEnabled = true`, `isShrinkResources = true`; `proguard-rules.pro` stays empty. *Exit:* `./gradlew assembleRelease`; build again with `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` set, install the signed release APK, run S0 (except the debug-only actions) and Save to gallery.
- [ ] **2.8 Demo debug-only [Q4] (§3.F, §7 D5).** Add `app/src/debug/java/<pkg>/data/demo/DemoContent.kt` (today's demo scene generator; one image per "sample photo" request) and `app/src/release/java/<pkg>/data/demo/DemoContent.kt` (`isAvailable = false`, generators throw `UnsupportedOperationException`), with identical signatures. Move all demo scene code out of `src/main` (`LocalImageStorage.generateDemoStackImages`, `StackRepository.createDemoStack`/`appendDemoImage`). Delete the startup auto-seed in `StackViewModel`. Remove the "all imports failed → demo photos" fallback in `createStackFromGallery`; show an error instead. Transitional: legacy `StackViewModel` exposes `demoAvailable = DemoContent.isAvailable`, and `btn_empty_create_demo`, the "Load Sample Stack" button in `CreateNewStackDialog`, and `menu_add_demo_angle` are composed only when it is true. Un-`@Ignore` the demo-in-main boundary check. *Exit:* phase gate commands; debug build: fresh install shows an empty Home (no seeding), "Load Sample Stack" works, "Sample Photo" adds exactly 1 file to `files/stacks/<id>/` (check with `adb shell run-as`); release build: none of the 3 demo actions is visible.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0 on debug; signed release install from 2.7 shows no demo actions; Settings → Apps → StackTagger shows package `me.azraftaohid.stacktagger` and no permissions.

---

## Phase 3: Domain, persistence & counter integrity
**Goal:** Move rules into a pure `domain` layer and make the data layer (schema v1, transactional counter, files, settings, export) match §3.A–E, with tests, while the legacy UI keeps working on top of it.

**Scope:** new `<pkg>/domain/**`, `<pkg>/data/{db,files,export,settings}/**`, `<pkg>/data/RoomStackRepository.kt`, `<pkg>/StackTaggerApp.kt`, `<pkg>/AppContainer.kt`, `app/schemas/`, manifest `android:name`, catalog/`app/build.gradle.kts` (Room plugin, room-testing, exifinterface, datastore). Replaces `model/StackModels.kt`, `data/StackDatabase.kt`, `data/StackRepository.kt`, `data/LocalImageStorage.kt`, `data/StackExportEngine.kt`. Legacy `viewmodel/StackViewModel.kt` changes **only** its calls into the data layer. **Untouched:** `ui/**`, `MainActivity.kt` navigation, dialogs.

**Checklist**
- [ ] **3.1 Domain logic (§3.A3, §3.A4, §3.E5).** Move `StackModels.kt` into `domain/model` + `domain/logic` (`SequenceFormatter`, `TagMetricsCalculator`). Add `TagRenumbering` (single-delete and multi-tag removal as one pure function; shift by the **deleted** tag's step; keep custom labels; floor at `startValue`), the alphabetic counter floor of `1`, and `CsvReportFormatter` (RFC 4180 incl. `\r`, formula prefix `'`, `Locale.ROOT`, BOM). Legacy DAO default methods and `StackExportEngine` call these instead of their own copies. JVM tests per §4.7 incl. `1,2,3,4,9` delete `3` → `1,2,3,8`, counter `13`. Shrink `LEGACY_EXEMPT_FILES`. *Exit:* phase gate commands.
- [ ] **3.2 Domain contracts.** Add `domain/StackRepository`, `StackExporter`, `SettingsRepository` interfaces and models `StackSummary`, `AppSettings(keepPhotoMetadata = false, maxImportDimension = 3072)`, `ImportResult(imported, failed)`, `ExportResult`. No implementations yet. *Exit:* phase gate commands.
- [ ] **3.3 Schema v1 (§3.A2, §3.A7, §3.D1, §2).** *Persistence-breaking; approved by §7 D7 (fresh install).* Add the Room Gradle plugin + `room { schemaDirectory("$projectDir/schemas") }` and `testImplementation(room-testing)`. Split into `data/db` (entities, `StackDao`, `StackDatabase`, mappers, `StackSummaryRow`). Database `version = 1`, `exportSchema = true`, no `fallbackToDestructiveMigration`, no `OnConflictStrategy.REPLACE`. Add `tag_items.placementOrder` and `stack_images.relativePath` (replacing `imageUri`); the mapper resolves to `StackImage.localPath`; `LocalImageStorage` returns relative paths. Commit `app/schemas/.../1.json`. Un-`@Ignore` the `REPLACE`/destructive boundary check. Until the first public release, schema v1 may be edited in place (regenerate `1.json`, uninstall dev builds); after it, every bump needs a `Migration` + `MigrationTestHelper` test. *Exit:* phase gate commands; uninstall, then S0.
- [ ] **3.4 Transactional counter (§3.A1–A5, audit §3.1 High).** DAO `@Transaction`s that read the counter from the DB: `placeTag(stackId, imageId, nx, ny, now)`, `adjustCounterByStep`, `setCounter`, `undoLastTag` (by `placementOrder`), `clearAllTags` (single `DELETE … WHERE stackId`), `deleteTag(renumber)` via `TagRenumbering`; alphabetic floor enforced in counter writes. Legacy `StackViewModel` calls them and no longer computes absolute counter values. Robolectric tests: two sequential `placeTag` calls → consecutive numbers with no ViewModel; undo/subsequent by `placementOrder`; atomic clear; mixed-step renumber; existing 2 DAO scenarios kept as regression tests. *Exit:* phase gate commands; S0 plus tap 10 times quickly → 10 unique consecutive labels; press `+` 5 times quickly → counter advanced by exactly 5 steps.
- [ ] **3.5 `ImageFileStore` (§3.C2, §3.D3, §3.E8 import).** Add `androidx.exifinterface:1.4.2`. Replace `LocalImageStorage` with instance class `data/files/ImageFileStore(context, ioDispatcher = Dispatchers.IO)`: cap from `maxImportDimension`, explicit `OutOfMemoryError` catch in decode **and** rotate (→ failed), copy all readable EXIF onto the internal copy with `Orientation = 1` and updated dimensions, relative paths, delete files of a failed/cancelled import, `ImportResult` counts. Remove `ExifInterface` from lint gate debt. Robolectric tests per §4.7. *Exit:* phase gate commands; import a portrait-EXIF photo (displays upright) and 1 corrupt file among 3 (snackbar reports 2 imported, 1 failed).
- [ ] **3.6 Settings store (§3.G).** Add `datastore-preferences:1.1.7`; `data/settings/DataStoreSettingsRepository` (one Preferences file, `Flow<AppSettings>` + update). Robolectric test for defaults and round trip. *Exit:* phase gate commands.
- [ ] **3.7 Exporter (§3.E5–E8).** Replace `StackExportEngine` with `data/export/AndroidStackExporter` + `TagBitmapRenderer`: CSV via `CsvReportFormatter`; MediaStore save succeeds only if `openOutputStream` is non-null and `compress` returns true, otherwise delete the pending row; EXIF copied onto exported JPEGs only when `keepPhotoMetadata` (read at export time); no `printStackTrace()`, `Log` + fixed English messages; chooser + grant pattern unchanged. Robolectric tests per §4.7. *Exit:* phase gate commands; Save to gallery, share images, share CSV; open the CSV in a spreadsheet (no formula evaluation for a label `=1+1`, `•` renders).
- [ ] **3.8 Repository & wiring (§1).** Add `data/RoomStackRepository` (implements `domain.StackRepository`, incl. `observeStackSummaries`, `observeStack`, `removeImage(stackId, imageId, renumberSubsequent)` with file delete after commit), `StackTaggerApp` (manifest `android:name`) and `AppContainer` (repository, exporter, settings, `demoAvailable`). Legacy `StackViewModel` gets its dependencies from `AppContainer` instead of `StackDatabase.getInstance`. Delete the old `data/StackRepository.kt`. Robolectric tests for `removeImage` §3.D2 cases. Shrink `LEGACY_EXEMPT_FILES`; detekt baseline may only shrink. *Exit:* phase gate commands.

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
- [ ] **4.1 NavHost (§1, §3.B).** Add `navigation-compose:2.8.9`; `StackTaggerNavHost` with routes `home`, `workspace/{stackId}`; Photo Picker launchers move into it; `MainActivity` only calls `enableEdgeToEdge()` and hosts the nav graph. Transitional: the `workspace/{stackId}` destination still renders the legacy workspace, driven by the legacy `StackViewModel` selecting `stackId`. *Exit:* phase gate commands; open a stack, system back returns to Home, rotate on both screens.
- [ ] **4.2 `StacksHomeViewModel` (§3.B1, §3.B3, §3.C1).** Factory via `viewModelFactory { initializer { … } }`; observes `StackSummary`; new-stack draft (`name`, `prefix`, `startValue`) in `SavedStateHandle`; `demoAvailable` from `AppContainer`; events via `Channel(BUFFERED)` collected in `repeatOnLifecycle(STARTED)`; `ImportResult` messaging (all failed / partial); `ActivityNotFoundException` → snackbar. Move screen + `CreateStackDialog` to `ui/home/`. JVM tests with fakes per §4.7. *Exit:* phase gate commands; process-death check: open the picker from Create Stack, run `adb shell am kill me.azraftaohid.stacktagger` from another shell, pick photos → stack is created with the typed name/prefix/start.
- [ ] **4.3 Delete confirmation (§3.A8).** `ui/home/DeleteStackDialog` naming the stack with photo and tag counts; the trash icon opens it. ViewModel test. *Exit:* phase gate commands; cancel keeps the stack, confirm deletes it and its `files/stacks/<id>/`.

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
- [ ] **5.1 `WorkspaceViewModel` (§3.B1, §3.C1).** `stackId` from `SavedStateHandle`, `selectedImageId` saved; observes `observeStack(stackId)` only; per-image tag counts computed once per emission; counter actions call the transactional repository methods; buffered events. Wire the `workspace/{stackId}` route to it. JVM tests (restore, retroactive preference matrix, `demoAvailable = false` hides Sample Photo). *Exit:* phase gate commands; S0; kill the process with the picker open from "Add photos" → append lands in the same stack.
- [ ] **5.2 Split dialogs (§5).** One file per dialog in `ui/workspace/`: `TagInspectorDialog`, `RetroactiveDialogs`, `StackSettingsDialog`, `QuickCounterDialog`, `ExportBottomSheet` (drop unused `activeImageTitle`), `ConfigBottomSheet` (alphabetic floor in the counter UI). Drafts use `rememberSaveable`. Behaviour unchanged otherwise. *Exit:* phase gate commands; rotate with each dialog open → draft kept.
- [ ] **5.3 Canvas (§3.C3, §3.B2).** Measure each label once; read `zoomScale`/`panOffset` in `Modifier.offset {}`/`graphicsLayer {}`; `key(tag.id)`; `rememberSaveable` zoom/pan with an `Offset` `Saver`; `Locale.ROOT` zoom label. Gesture logic unchanged. *Exit:* phase gate commands; pinch-zoom, pan, tap-to-tag, drag a tag, rotate while zoomed.
- [ ] **5.4 Remove image [Q8] (§3.D2, §7 D3, D4).** `RemoveImageDialog`: names the photo and its tag count; offers "Re-number subsequent" / "Keep labels" / "Cancel" only when another image has later tags, else "Remove" / "Cancel"; disabled with a hint on the last image. ViewModel tests for the choice and pass-through. *Exit:* phase gate commands; run the three §3.D2 cases by hand.
- [ ] **5.5 UI smoke test (§4.7).** Robolectric Compose test: create stack → tap to tag → switch photo (shared counter) → undo across photos → delete with confirmation, using the existing `testTag`s. *Exit:* phase gate commands.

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
- [ ] **6.1 Settings screen (§3.G, [Q6], [Q7], §7 D6).** `SettingsViewModel` over `SettingsRepository`; toggle "Keep photo metadata on export" (default off); import size 2048 / 3072 / 4096 (default 3072, applies to future imports). Reached from a Home action. JVM tests with a fake repository. *Exit:* phase gate commands; toggle metadata on → exported JPEG has EXIF (`exiftool`/Photos details), off → none, including photos imported before the change; set 2048 → next import's file is ≤2048 px.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0; the 6.1 checks on a signed release build.

---

## Phase 7: Legacy cleanup
**Goal:** Delete the transitional code and gate debt so the codebase matches the blueprint with no exemptions.

**Scope:** `viewmodel/`, `ui/components/`, `ui/screens/`, any remaining legacy files, `ArchitectureBoundaryTest.kt`, `config/detekt/baseline.xml`, `app/build.gradle.kts` lint block, `app/src/{test,androidTest}/**/Example*.kt`, `AGENTS.md`. **Untouched:** behaviour.

**Checklist**
- [ ] **7.1 Delete legacy.** Remove `StackViewModel` and the `viewmodel`, `ui/components`, `ui/screens` packages once nothing references them. `LEGACY_EXEMPT_FILES` becomes empty; delete it. *Exit:* phase gate commands.
- [ ] **7.2 Detekt baseline to zero.** Fix the remaining issues (named constants for `MagicNumber`, specific exception types for `TooGenericExceptionCaught`/`SwallowedException`, size/complexity), then delete `config/detekt/baseline.xml` and its config reference. *Exit:* `./gradlew detekt`.
- [ ] **7.3 Lint debt to zero.** Fix the remaining `UseKtx` hits and delete the gate-debt `disable +=` line. *Exit:* `./gradlew lintDebug`.
- [ ] **7.4 Tests.** Replace `ExampleUnitTest`/`ExampleRobolectricTest`/`ExampleInstrumentedTest` with tests in their target packages (the 2 DAO scenarios already live on from 3.4); confirm every §4.7 row has coverage. *Exit:* `./gradlew testDebugUnitTest`.
- [ ] **7.5 Docs.** Update `AGENTS.md`: remove §5 legacy references to `com.example`, the gate-debt list and the pre-Phase-1 notes. Mark this plan complete. *Exit:* phase gate.

**Exit Gate**
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Manual: S0 on debug; full walkthrough on a signed release build (create, tag across photos, undo, remove image with renumber, delete stack, settings, all three exports).
