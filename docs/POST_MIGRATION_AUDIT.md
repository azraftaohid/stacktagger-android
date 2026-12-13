# StackTagger: Post-Migration Audit

> **Scope:** read-only audit of branch `chore/architecture-migration` at `c87feba` (working tree clean), against `AGENTS.md`, `docs/TARGET_BLUEPRINT.md`, `docs/MIGRATION.md` and `docs/AUDIT_REPORT.md`.
> **Date:** 2026-12-10. **Method:** every source, resource, build and test file was read. Claims were checked with the gates, `aapt2` dumps of the built APKs, a glyph-level check of the bundled fonts, and a manual pass on the API 30 emulator `emulator-5554` (720×1280 px, 320 dpi, 3-button navigation). The emulator was left as found: the sample stack was deleted and the font scale reset.
> Paths are relative to the repository root. `<pkg>` = `app/src/main/java/me/azraftaohid/stacktagger`.

---

## 1. Gate Run Results

| # | Command | Where | Result |
|---|---|---|---|
| G1 | `./gradlew --continue spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease` (the `AGENTS.md` §2 full gate) | working copy | **BUILD SUCCESSFUL** in 13 s (104 of 108 tasks up-to-date or from cache, so it proves little on its own) |
| G2 | Same command plus `--no-build-cache`, as the MIGRATION "Phase end" protocol requires | fresh `git clone` of the branch | **BUILD SUCCESSFUL** in 4 min 38 s |

Details of the cold run (G2):
- `spotlessCheck`, `detekt`, `lintDebug` (`warningsAsErrors`, `abortOnError`) and `lintVitalRelease`: **pass**, with no baseline and no debt IDs disabled.
- `testDebugUnitTest`: **131 tests in 20 classes. 0 failures, 0 errors, 0 skipped.**
- `assembleDebug`: `app-debug.apk`, 62.3 MB. `assembleRelease` (R8 + resource shrinking): `app-release-unsigned.apk`, 3.4 MB. The release build is unsigned because no `KEYSTORE_PATH` is set, which is the documented behaviour; no signed build was made.
- `aapt2 dump permissions` on the release APK lists no `uses-permission` except the signature-level `me.azraftaohid.stacktagger.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` that `androidx.core` adds. `targetSdk 36`.
- Note: `lintAnalyzeDebugAndroidTest` runs in every gate although `app/src/androidTest/` does not exist (see P1-7).

Manual checks on `emulator-5554`, debug build from G2: Home empty state, Load Sample Stack, Workspace, config sheet at font scale 1.3, Remove Photo dialog, Delete Stack dialog (confirm deleted `files/stacks/<id>/`). The findings below cite the results.

---

## 2. Findings by Priority

### P0: Must Fix (bugs, crashes, data/counter integrity, release breakage)

**None found.** Checked:
- Every counter path (`placeTag`, `adjustCounterByStep`, `setCounter`, `undoLastTag`, `clearAllTags`, `deleteTag`, `removeImage`, `applySequenceChanges`) is a single DAO `@Transaction` that reads the counter from the database (`app/src/main/java/me/azraftaohid/stacktagger/data/db/StackDao.kt:128-264`). The ViewModel passes no computed counter values (`<pkg>/ui/workspace/WorkspaceViewModel.kt:107-175`).
- Ordering uses `placementOrder` only. Renumbering uses the deleted tag's step, keeps custom labels, and floors at `startValue` and the strategy floor (`<pkg>/domain/logic/TagRenumbering.kt:28-63`).
- No crash path was found in import, export or share. Out-of-memory errors are caught at `<pkg>/data/files/ImageFileStore.kt:149` and `<pkg>/data/export/AndroidStackExporter.kt:184`. `ActivityNotFoundException` is handled at `<pkg>/ui/workspace/WorkspaceRoute.kt:68-73`.
- The release build assembles, shrinks and contains no demo action. The one latent integrity hazard found is P1-3: no current UI flow can trigger it.

### P1: Should Fix

**P1-1. Import decode can use about 4× the legacy peak memory, which works against the purpose of the import cap.**
- `<pkg>/data/files/ImageCopySupport.kt:37-43` (`sampleSizeAtLeast`) and `<pkg>/data/files/ImageFileStore.kt:183-192` (`decodeAtLeast`) pick the largest power-of-two sample size that keeps the decoded long edge **≥** the cap, then downscale with a matrix (`ImageCopySupport.kt:79-83`). Any source whose long edge is between the cap and twice the cap is decoded at **full resolution**.
- The legacy code sampled so the decoded edge was **≤** the cap (`git show 03c9b88:app/src/main/java/com/example/data/LocalImageStorage.kt`, lines 343-352).
- Examples (ARGB_8888):

  | Source | Cap | Decoded bitmap | Plus scaled copy | Legacy (4096 cap) |
  |---|---|---|---|---|
  | 6000×4000 (24 MP) | 3072 | ≈96 MB | +28 MB | 3000×2000, ≈24 MB |
  | 8000×6000 (48 MP) | 4096 (Settings option) | ≈192 MB | (scaled copy on top) | 4000×3000, ≈48 MB |

- Blueprint §3.C2 lowered the cap "to remove the OOM risk", and audit §3.2 assumes a lower cap means lower peak memory.
- Mitigating factors: the OOM is caught and counted as a failed photo (no crash, no unrotated copy), and on API 26+ bitmap pixels are native memory. Low-RAM devices can still fail valid imports or trigger low-memory kills.
- **Fix:** decode straight to the target size with `ImageDecoder` and `setTargetSize` (available at `minSdk 29`; no new dependency). `ImageDecoder` applies EXIF orientation itself, so `uprightMatrix` then only needs to be a fallback. The simpler alternative, sampling to ≤ cap as the legacy code did, roughly halves the resolution of 12 MP photos (4000 px becomes 2000 px), so it is not recommended.
- **Test to add:** feed a 6000 px source through the `decodeStream` test seam (`ImageFileStore.kt:35-48`) and assert the decode size or sample.

**P1-2. Photo files are orphaned when the process dies during an import.**
- Files are deleted only on cancellation or failure inside a live process (`ImageFileStore.kt:67-95`, `<pkg>/data/RoomStackRepository.kt:295-308`).
- If the OS kills the app between the file copies and the DB insert (`RoomStackRepository.kt:63-85`, `96-104`), the copies stay forever. For a new stack they sit in a `stacks/<uuid>/` folder that has no stack row, so deleting a stack never reaches them.
- Nothing sweeps them: the only directory listing in `src/main` is the exports cache (`AndroidStackExporter.kt:64`).
- This is a gap in blueprint §3.D3, not a regression: §3.D3 covers cancellation, not process death.
- **Fix:** add a `pruneOrphanedFiles()` to `RoomStackRepository` that runs on the I/O dispatcher once per process (for example from `StacksHomeViewModel` init). It should delete `stacks/<id>/` folders with no `image_stacks` row, and files whose `relativePath` is not in `stack_images`. Skip files newer than process start, so a restored picker import that is in flight is never touched. File deletion stays inside `ImageFileStore`.
- **Test:** Robolectric.

**P1-3. Full-row `@Update` from stale snapshots (latent lost update, including the counter).**
- `RoomStackRepository.kt:267-281` (`updateStackSettings`) reads the stack, then writes the **whole** `image_stacks` row (`currentCounterValue`, `incrementConfig`, default style) outside a transaction.
- `WorkspaceViewModel.kt:131-156` (`moveTag`, `saveTagEdits`) sends a UI-snapshot `TagItem` to `StackDao.updateTag` (`StackDao.kt:65-66`). That rewrites `sequenceNumber`, `label` and `placementOrder` from UI state.
- Neither can race today, because the dialogs that call them are modal. But this conflicts with `AGENTS.md` §3: "The database, not UI state, is the authority".
- **Fix:** targeted DAO queries:
  - `UPDATE image_stacks SET name = :name, retroactiveStylePreference = …, retroactiveSequencePreference = … WHERE id = :id`
  - `UPDATE tag_items SET normalizedX = :x, normalizedY = :y WHERE id = :id`
  - `UPDATE tag_items SET label = …, isCustomLabel = …, tag_style_* = … WHERE id = :id`
- No schema change is needed. **Test:** the counter is unchanged by `updateStackSettings` after a `placeTag`.

**P1-4. Bottom navigation-bar inset is applied twice on Home and three times in Workspace (verified on device).**
- `<pkg>/ui/navigation/StackTaggerNavHost.kt:83-92` pads the `NavHost` with the root `Scaffold`'s bottom padding but does not consume the insets. The inner Scaffolds then apply the navigation-bar inset again (`<pkg>/ui/home/StacksHomeScreen.kt:145`, `<pkg>/ui/workspace/StackWorkspaceScreen.kt:110`), and the filmstrip adds `navigationBarsPadding()` on top (`StackWorkspaceScreen.kt:372`).
- On `emulator-5554` (48 dp navigation bar):
  - Home: the FAB sits 64 dp above the navigation bar instead of 16 dp.
  - Workspace: two 48 dp empty bands (y ≈ 992–1184 px) sit under the filmstrip, so the canvas loses 96 dp of a 640 dp screen.
- Pre-existing since `03c9b88`, not a migration regression.
- **Fix:** in the NavHost use `Modifier.padding(rootPadding).consumeWindowInsets(rootPadding)`, or give the root Scaffold `contentWindowInsets = WindowInsets(0)` and drop the manual bottom padding. Keep exactly one inset owner per screen (the inner Scaffold), and remove the filmstrip's extra `navigationBarsPadding()`. Re-check that the snackbar still clears the navigation bar.

**P1-5. Release build shows demo copy (carry-over 2) and ships unreachable demo strings.**
- `app/src/main/res/values/strings.xml:6` ("Create a stack from your photos **or load a sample stack** to start tagging.") is shown in every build (`StacksHomeScreen.kt:307`). `aapt2 dump strings` on the release APK contains it.
- `strings.xml:4` "Load Sample Stack" and the literal "Sample Photo" (`StackWorkspaceScreen.kt:518`) also ship in release resources and dex. Both are unreachable, because they are composed only when `demoAvailable` is true (`StacksHomeScreen.kt:326`, `StackWorkspaceScreen.kt:516`).
- **Fix:**
  - Main `empty_stacks_body` becomes "Create a stack from your photos to start tagging."
  - Add `app/src/debug/res/values/strings.xml` that overrides `empty_stacks_body` with the sample-stack wording.
  - Optionally, move `create_demo_stack` and a new `sample_photo` string into the same debug file. Main code cannot reference a debug-only resource, so keep a neutral main default for those.

**P1-6. Debug APK exports two extra activities (`AGENTS.md:97` "Only `MainActivity` is exported").**
- `aapt2 dump xmltree` on `app-debug.apk` shows `androidx.compose.ui.tooling.PreviewActivity` with `exported=true` and `androidx.activity.ComponentActivity` with `exported=true`.
- `PreviewActivity` comes from `debugImplementation(libs.androidx.compose.ui.tooling)` (`app/build.gradle.kts:112`), and no `@Preview` exists anywhere in `app/src`.
- `ComponentActivity` comes from `debugImplementation(libs.androidx.compose.ui.test.manifest)` (`app/build.gradle.kts:111`). It is needed by `createComposeRule()` in `ConfigBottomSheetTest` and `ZoomableTaggingCanvasTest`.
- The release manifest is clean: only `MainActivity`, plus `ProfileInstallReceiver`, which requires `android.permission.DUMP`.
- **Fix:**
  - Remove `ui-tooling` and `ui-tooling-preview` (`app/build.gradle.kts:86,112`; catalog `gradle/libs.versions.toml:43-44`).
  - Try `testImplementation(libs.androidx.compose.ui.test.manifest)`, which AGP merges into the unit-test manifest. If the Robolectric Compose tests then fail, keep `debugImplementation` and amend `AGENTS.md:97` to name this one debug-only exception.

**P1-7. Unused dependencies and test config (carry-over 1).**
- `app/src/androidTest/` does not exist, yet `app/build.gradle.kts:106-110` keeps five `androidTestImplementation` entries, and `:21` keeps `testInstrumentationRunner`.
- `testImplementation(libs.androidx.junit)` (`:101`, `androidx.test.ext:junit`) is unused: every test uses `RobolectricTestRunner` or plain JUnit, and none imports `androidx.test.ext`. `androidx.test:core` *is* used (`ApplicationProvider`).
- Catalog entries left orphaned once these are removed: `junitVersion`/`androidx-junit` (`gradle/libs.versions.toml:5,34`), `espressoCore`/`androidx-espresso-core` (`:6,35`), `runner`/`androidx-runner` (`:20,54`).
- Removing them also stops `lintAnalyzeDebugAndroidTest` from running in every gate.
- **Fix:** delete these lines. Removing a dependency needs no `AGENTS.md` §6 approval, which covers adding or upgrading.

**P1-8. Dead code and template leftovers.**
- `<pkg>/data/db/StackDao.kt:20-22` `observeAllStacks()`: no caller since Home moved to summaries.
- `<pkg>/domain/model/StackModels.kt:5-10` `IncrementStrategy.examplePreview`: never read.
- `<pkg>/domain/model/ImportResult.kt:5` `total`: used only by `DomainContractModelsTest.kt:22`.
- `app/src/main/res/values/colors.xml`: an empty `<resources />` file.
- `app/build.gradle.kts:38` `isCrunchPngs = false`: no PNG is left after 7.5.
- `app/build.gradle.kts:56` `buildConfig = true`: `BuildConfig` is referenced nowhere.
- Duplicate composables: `StacksHomeScreen.kt:347-383` (private `ImportProgressDialog`) is a copy of `<pkg>/ui/workspace/PhotoImportProgressDialog.kt:16-52`.
- **Fix:**
  - Delete each of these.
  - Have Home call `PhotoImportProgressDialog`, after giving it a parameter type both screens can pass. Today Home passes `HomeImportProgress` and Workspace `ImportProgressState`; a shared type removes the copy.
  - Keep `<pkg>.BuildConfig` in the `AGENTS.md` table: it stays a legal import.

**P1-9. Debug `DemoContent` breaks two storage and threading rules.**
- `app/src/debug/java/me/azraftaohid/stacktagger/data/demo/DemoContent.kt:125` creates files under `filesDir/stacks/` directly. `AGENTS.md:87` says only `ImageFileStore` may.
- It hard-codes `Dispatchers.IO` (`:76`, `:107`) instead of taking an `ioDispatcher`.
- `RoomStackRepository.kt:113-171` and `:179-189` insert the generated photos without the `insertOrDeleteFiles` cleanup, so a failed insert leaves files behind.
- Debug builds only.
- **Fix:**
  - Have `DemoContent` return the rendered `Bitmap`s and scene metadata only.
  - Add an `ImageFileStore` method that writes a generated bitmap and returns an `ImportedImage`.
  - Route both demo inserts through `insertOrDeleteFiles`.
  - The release stub keeps identical signatures.

**P1-10. `AGENTS.md` drift.**
- `AGENTS.md:58-59` vs `app/src/test/java/me/azraftaohid/stacktagger/ArchitectureBoundaryTest.kt:289,315`: the test allows `kotlin.*` for `data` and `ui`, but the table lists it only for `domain`. `AGENTS.md` §3 says "keep both in sync". **Fix:** add `kotlin.*` to the data and ui MAY columns.
- `AGENTS.md:87`: "Only `ImageFileStore` creates, **reads** or deletes files under `filesDir/stacks/`" is not how the design works. The UI reads those files through Coil (`StacksHomeScreen.kt:461`, `StackWorkspaceScreen.kt:408`, `<pkg>/ui/workspace/ZoomableTaggingCanvas.kt:140`) by design. **Fix:** reword to "creates or deletes; only `ImageFileStore` resolves stored paths". The debug `DemoContent` write is a real violation (P1-9).
- `AGENTS.md:97`: depends on how P1-6 is resolved.
- Everything else in `AGENTS.md` is accurate: both gate commands ran as written, every listed path and package exists, the tool versions match, and there are no stale "pending Phase X" notes.

### P2: Polish & Cleanup

**P2-1. Dialog titles open with `”` (carry-over 4): a font issue, not a typo.**
- The source uses ASCII `"` (`<pkg>/ui/home/DeleteStackDialog.kt:20`, `<pkg>/ui/workspace/RemoveImageDialog.kt:36`, `<pkg>/ui/workspace/TagInspectorDialog.kt:61`).
- These titles use `headlineSmall` = Space Grotesk (`<pkg>/ui/theme/Type.kt:45-50`). In `app/src/main/res/font/space_grotesk.ttf`, U+0022 is built from the same two components at the same offsets as U+201D, so `"Name"?` renders as `”Name”?`. This was seen on device for both the Remove and Delete dialogs.
- The body text (Plus Jakarta Sans, a true straight quote) shows `"Name"`, so the Delete dialog mixes both styles (`DeleteStackDialog.kt:57`).
- **Fix:** use `“…”` (`“`/`”`) for every quoted user value:
  - the three titles above, and `DeleteStackDialog.kt:57`
  - `<pkg>/ui/home/StacksHomeViewModel.kt:97,154,164`
  - `WorkspaceViewModel.kt:127,154,164,332`
- Update the pinned expectations in `app/src/test/.../ui/home/StacksHomeViewModelTest.kt:125,143,202,234,254` and `.../ui/workspace/WorkspaceViewModelTest.kt:117,385`.

**P2-2. Broken plurals (carry-over 3 and siblings).**
- `StackWorkspaceScreen.kt:134` → "1 photos • 1 tags"
- `StacksHomeScreen.kt:486` "1 photos" and `:501` "1 tags"
- `StacksHomeViewModel.kt:162` → "Created … (1 photos)"
- `WorkspaceViewModel.kt:92` and `:351` "photo(s)"
- `WorkspaceViewModel.kt:215,236` "Updated 1 existing tags"
- `WorkspaceViewModel.kt:269,283` "all 1 tags"
- `<pkg>/ui/workspace/RetroactiveDialogs.kt:198` "(1 tags)"
- `AndroidStackExporter.kt:97` "(1 tags)"

**Fix:** one small `ui` helper (`count(n, "photo")` → `"1 photo"`/`"2 photos"`), as `deleteStackMessage` already does inline (`DeleteStackDialog.kt:55-56`), plus the same inline in the exporter.

**P2-3. Inconsistent terminology and defaults.**
- Photo vs Image vs Angle:
  - Default titles: "Photo N" (`RoomStackRepository.kt:317`) vs "Image N" (`StackModels.kt:70`).
  - Undo fallback "Image" (`WorkspaceViewModel.kt:126`).
  - Exporter messages say "images" (`AndroidStackExporter.kt:52,54,72,74,80-84`).
  - Shared file names use the legacy `_angle_` (`AndroidStackExporter.kt:67`).
  - Keep the CSV header (`<pkg>/domain/logic/CsvReportFormatter.kt:21-31`) unchanged: users' spreadsheets may depend on it.
- Import progress wording:
  - Title "Loading Photos" (`StacksHomeScreen.kt:359`, `PhotoImportProgressDialog.kt:28`) vs labels "Importing…/Adding…" (`StacksHomeViewModel.kt:97,112`, `WorkspaceViewModel.kt:413`).
  - `...` instead of `…` there and in "Rendering..." (`<pkg>/ui/workspace/ExportBottomSheet.kt:68`).
- Three different default stack names:
  - "Inventory" (`<pkg>/ui/home/CreateStackDialog.kt:45`)
  - "New Stack" (`StacksHomeViewModel.kt:168`)
  - "Untitled Stack" (`RoomStackRepository.kt:71`, unreachable)
- Debug only: "Demo Stack #N" vs "Sample stack loaded" (`StacksHomeViewModel.kt:132-133`).
- Casing: "Re-number Subsequent"/"Keep Labels" (Title Case) vs the radio options "Future tags only" (`StackModels.kt:21-25`, sentence case) vs `strings.xml:14-15` (Title Case).

**Fix:** "photo" in all UI copy, `…`, one default name, one casing rule for buttons.

**P2-4. Text clipping at font scale 1.3 (verified on device).**
- The "Style" chip wraps mid-word ("Styl/e") (`StackWorkspaceScreen.kt:338-342`).
- The Workspace subtitle wraps to an extra line inside the top bar (`StackWorkspaceScreen.kt:133-137`).
- **Fix:** `maxLines = 1` with `TextOverflow.Ellipsis` on both, and `softWrap = false` on the chip label.
- The config sheet's step chips fit at 1.3, so no change there.

**P2-5. Accessibility.**
- Counter buttons (`StackWorkspaceScreen.kt:283-310`): the `−`/`+` buttons are bare `Text` with `clickable` (no role and no description), with a touch target of about 28 dp. **Fix:** `clickable(role = Role.Button, onClickLabel = …)`, `semantics { contentDescription = "Decrease counter" }`, `minimumInteractiveComponentSize()`.
- Filmstrip (`StackWorkspaceScreen.kt:401-404`): Remove Photo is reachable only by long-press, with no `onLongClickLabel`. The tag-count badge (`:442-453`) is read as a bare number. **Fix:** `onLongClickLabel = "Photo actions"`, and merge the description into "Photo 2, 3 tags".
- Radio and checkbox rows get two focus stops: `<pkg>/ui/workspace/StackSettingsDialog.kt:84-91,112-119` and `RetroactiveDialogs.kt:59-70,172-195,207-218`. **Fix:** use `Modifier.selectable/toggleable(role = …)` with `onClick = null` on the control, as `<pkg>/ui/settings/SettingsScreen.kt:161-169` already does.
- Duplicate announcements, where an icon's description repeats the adjacent text: `TagInspectorDialog.kt:120-125`, `StackSettingsDialog.kt:142`, `StacksHomeScreen.kt:191-196`. Cover thumbnails inside the clickable card announce "Photo 1…4" (`StacksHomeScreen.kt:462`). **Fix:** set those to `contentDescription = null`.
- Canvas help button: about 38 dp (`ZoomableTaggingCanvas.kt:202-218`).

**P2-6. Export CSV with 0 tags** produces a header-only file with the subject "(0 tags)" (`ExportBottomSheet.kt:112-121`). **Fix:** `enabled = stack.tags.isNotEmpty()`.

**P2-7. Starting-window theme is always dark.**
- `app/src/main/res/values/themes.xml:4` uses parent `android:Theme.DeviceDefault.NoActionBar`, a dark theme, while the Compose theme follows the system (`<pkg>/ui/theme/Theme.kt:66`). In light mode a cold start can show a dark window first. This was not captured on device.
- **Fix:** use a light parent with a `values-night` override, or `android:Theme.DeviceDefault.DayNight` with `android:windowBackground` set.

**P2-8. Doc drift in the blueprint.**
- `docs/TARGET_BLUEPRINT.md:290-294` (§4.8 "Single gate") omits `lintDebug` and `assembleDebug`, so it differs from both `AGENTS.md` §2 gates.
- `docs/TARGET_BLUEPRINT.md:160` still says "release APK 4.3 MB … Not yet run on a device"; the build is now 3.4 MB and was walked through on a device in Phase 7.
- **Fix:** point §4.8 at `AGENTS.md` §2, and update the note.

**P2-9. Catalog and build tidy-up.**
- Redundant version keys: `roomKtx`/`roomCompiler` duplicate `roomRuntime` (`gradle/libs.versions.toml:16-17`), and there are three identical lifecycle keys (`:7-9`).
- `material-icons-core` (`app/build.gradle.kts:81`) comes in transitively through `material-icons-extended`.
- The unused `foojay-resolver-convention` plugin (`settings.gradle.kts:15`) has no toolchain request to serve.

### Verified clean
- **Migration items:**
  - Every checklist item in `docs/MIGRATION.md` 1.1–7.6 was spot-checked against the code.
  - Wrapper, signing, offline and `INTERNET` removal, `minSdk 29`, backup and FileProvider rules, R8, debug-only `DemoContent` with the release stub throwing, schema v1 with `exportSchema`, `placementOrder` and `relativePath`, the transactional counter, `ImageFileStore` (EXIF, OOM, relative paths, cancellation cleanup), DataStore settings, exporter (MediaStore check, EXIF at export, `Log` plus fixed messages), string-route NavHost, the three ViewModels with `SavedStateHandle` and buffered `Channel`s, delete confirmation, remove-photo dialog and last-photo guard, `rememberSaveable` drafts, canvas measure-once with `key(tag.id)`, Settings, and the launcher icon.
  - No item is half-finished except as noted above.
- **Leftovers:** no `TODO`/`FIXME`/`@Suppress`/`@Ignore`, no `LEGACY_EXEMPT_FILES`, no Detekt baseline, no lint debt IDs, and no `printStackTrace`/`localizedMessage`/`println` in `app/src`. `proguard-rules.pro` holds template comments only, no rules.
- **Manifest and security:** offline, backup off, cloud backup excluded, a single `cache-path`, chooser plus grant flag (`WorkspaceRoute.kt:154-165`), no `ClipData`.
- **Locale and CSV:** `Locale.ROOT` everywhere a value is stored or exported. The only `Locale.getDefault()` is the display date at `StacksHomeScreen.kt:388-392`, which is correct.

---

## 3. Test Gaps (high value only)
1. **Import cleanup at repository level is untested.** `RoomStackRepository.insertOrDeleteFiles` (`RoomStackRepository.kt:295-308`) deletes files when the insert fails or is cancelled, but `RoomStackRepositoryTest` covers only `removeImage` and path resolution. Add a Robolectric test for an `appendImages` insert that fails (for example, the stack was deleted, so the foreign key fails): it reports and leaves no files.
2. **No test bounds the import decode size** (P1-1).
3. **No test that settings saves leave the counter alone** (P1-3).
4. **The gallery save with `keepPhotoMetadata = true`** (temp-file branch, `AndroidStackExporter.kt:123-134`) is untested. The tests cover `writeToMediaStore` and the share and CSV paths.
5. **Pinned copy:** when fixing P2-1 and P2-2, update the message assertions listed in P2-1. They are the only tests that pin user-facing copy.

No skipped, ignored or vacuous tests were found. `ArchitectureBoundaryTest` fails if any existing source set scans 0 files. The lack of a `MigrationTestHelper` test is correct at schema v1; one is required from v2.

---

## 4. Suggested Cleanup Plan

These are follow-up fixes, not `MIGRATION.md` items. Use plain `fix:`, `build:` and `chore:` subjects.

1. **`fix: bound import memory, prune orphaned photos, use targeted DAO updates`**
   - Covers P1-1, P1-2, P1-3 and P1-9, plus test gaps 1–3.
   - Files: `data/files/*`, `data/db/StackDao.kt`, `data/RoomStackRepository.kt`, `src/debug` and `src/release` `DemoContent.kt`, one Home VM init call, and their tests.
   - Gate: **full gate**, because it touches the DAO.
2. **`build: drop unused deps and dead code; keep demo copy out of release`**
   - Covers P1-5, P1-6, P1-7, P1-8, P1-10, P2-8 and P2-9.
   - Files: `app/build.gradle.kts`, `gradle/libs.versions.toml`, `settings.gradle.kts`, `res/values/{strings,colors}.xml`, new `src/debug/res/values/strings.xml`, `StackDao.kt` (`observeAllStacks`), `StackModels.kt`, `ImportResult.kt`, `AGENTS.md`, `docs/TARGET_BLUEPRINT.md`.
   - Gate: **full gate**. Afterwards, re-check `aapt2 dump xmltree` (debug activities) and `aapt2 dump strings` (release copy).
3. **`fix: polish copy, plurals, quotes, insets and accessibility`**
   - Covers P1-4 and P2-1 through P2-7.
   - Files: `ui/**`, `AndroidStackExporter.kt` (messages and file name), `res/values/themes.xml`, and the pinned test strings.
   - Gate: **full gate** (resources touched), then repeat the emulator checks: FAB and filmstrip spacing, font scale 1.3, and the Remove and Delete dialog titles.
