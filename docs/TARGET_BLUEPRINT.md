# StackTagger: Target Architecture & Engineering Blueprint

> **Basis:** Scoped to StackTagger's verified footprint (~6,000 LOC, an offline Room database with local photo files, Canvas/CSV export) and to the findings in [`AUDIT_REPORT.md`](./AUDIT_REPORT.md) as corrected by its §5 Verification Log.  
> **Owner decisions applied:** every answer in `AUDIT_REPORT.md` §4. Each is cited as **[Q1]**–**[Q10]** where it shapes a rule.  
> **Toolchain verified against:** AGP `9.1.1`, Kotlin `2.2.10`, KSP `2.3.5`, Gradle `9.3.1`, JDK 21, `compileSdk 36.1`. Each gate in §4 was run against a scratch copy of this repository. The results are recorded inline.  
> **Rule language:** **MUST** / **MUST NOT** are hard rules, meant to be copied into `AGENTS.md`. **Future** marks work that is not in scope for v1, but that v1 must not block.

---

## 1. Proportional Architecture

StackTagger is a single-user, offline utility with three destinations (Stacks Home, Tagging Workspace, App Settings). It has three I/O concerns: Room metadata, app-private photo copies, and annotated image/CSV export.

### Decisions (and what is deliberately excluded)
- **One Gradle module (`:app`).** At this size, splitting into `:core:*`/`:feature:*` modules adds build configuration and gains nothing. Boundaries are enforced by package rules and a JUnit import test (§4.5).
- **Manual constructor injection; no Hilt, Koin or Dagger.** The `StackTaggerApp : Application` creates one `AppContainer` that holds the long-lived objects. ViewModels are built with `viewModelFactory { initializer { … createSavedStateHandle() … } }`, which is available in `lifecycle-viewmodel` 2.8.7. There are no `Clock` or `DispatcherProvider` abstractions. Classes that do blocking I/O take `ioDispatcher: CoroutineDispatcher = Dispatchers.IO` as a constructor parameter, and tests use `kotlinx-coroutines-test`'s `Dispatchers.setMain`.
- **Interfaces only where a ViewModel test needs a fake.** There are exactly three: `StackRepository`, `StackExporter` and `SettingsRepository`, all in `domain`. Everything else is a concrete class: `ImageFileStore`, `TagBitmapRenderer`, the DAO, and the demo content.
- **One ViewModel per destination:** `StacksHomeViewModel`, `WorkspaceViewModel` (reads `stackId` from `SavedStateHandle`) and `SettingsViewModel`. No app-wide ViewModel.
- **Navigation Compose `2.8.9`** (already in `gradle/libs.versions.toml:14`) with **string routes**: `home`, `workspace/{stackId}`, `settings`. String routes avoid adding the `kotlinx-serialization` plugin that type-safe routes require. Navigation replaces the `Crossfade` switch (`MainActivity.kt:114-154`). It gives a back stack, restores the route after process death, and scopes each ViewModel to its destination. *(Verified: it compiles with the current Compose BOM `2024.09.00`.)*
- **No use-case classes.** Pure rules live in small stateless objects in `domain/logic` (`SequenceFormatter`, `TagMetricsCalculator`, `TagRenumbering`, `CsvReportFormatter`), called by the repository and the exporter.
- **No new libraries beyond:** `androidx.datastore:datastore-preferences` `1.1.7` (already in the catalog) for app settings **[Q6, Q7]**, `androidx.exifinterface:exifinterface` `1.4.2` for EXIF read/write **[Q6]**, and `androidx.room:room-testing` `2.7.0` for migration tests. *(Verified: all three resolve and build with the current toolchain.)*

```
┌──────────────────────────────────────────────────────────────────────┐
│ ui  (Compose screens, dialogs, NavHost, theme, ViewModels)           │
│   home/ ◄─► StacksHomeViewModel     workspace/ ◄─► WorkspaceViewModel│
│   settings/ ◄─► SettingsViewModel                                    │
└───────────────┬──────────────────────────────────────────────────────┘
                │ depends on (models + 3 interfaces only)
                ▼
┌──────────────────────────────────────────────────────────────────────┐
│ domain  (pure Kotlin: no android.*, no androidx.*)                   │
│   model/   ImageStack, StackSummary, StackImage, TagItem, AppSettings│
│   logic/   SequenceFormatter, TagMetricsCalculator, TagRenumbering,  │
│            CsvReportFormatter                                        │
│   StackRepository, StackExporter, SettingsRepository  (interfaces)   │
└───────────────▲──────────────────────────────────────────────────────┘
                │ implements
┌───────────────┴──────────────────────────────────────────────────────┐
│ data  (Room, files, MediaStore, FileProvider, DataStore)             │
│   db/  files/  export/  settings/  demo/ (debug-only impl)           │
│   RoomStackRepository                                                │
└──────────────────────────────────────────────────────────────────────┘
  Root package (StackTaggerApp, AppContainer, MainActivity) wires all three layers.
```

---

## 2. Packages & Dependency Rules

**[Q3]** The namespace **and** `applicationId` MUST be `me.azraftaohid.stacktagger`. Sources stay under `app/src/main/java/` (Kotlin files), which keeps the move small.

```text
me.azraftaohid.stacktagger/
├── StackTaggerApp.kt              # Application; creates AppContainer
├── AppContainer.kt                # Manual wiring + ViewModel factories
├── MainActivity.kt                # enableEdgeToEdge + StackTaggerNavHost only
│
├── domain/
│   ├── model/                     # ImageStack, StackSummary, StackImage, TagItem, TagStyle,
│   │                              # IncrementConfig, IncrementStrategy, SequenceFormatVariation,
│   │                              # RetroactivePreference, AppSettings, ImportResult, ExportResult
│   ├── logic/
│   │   ├── SequenceFormatter.kt   # Locale.ROOT formatting; alphabetic floor (see §3.A4)
│   │   ├── TagMetricsCalculator.kt
│   │   ├── TagRenumbering.kt      # Pure renumber math (deleted tag's step, custom labels)
│   │   └── CsvReportFormatter.kt  # RFC 4180, formula-safe, Locale.ROOT, BOM
│   ├── StackRepository.kt         # interface
│   ├── StackExporter.kt           # interface
│   └── SettingsRepository.kt      # interface
│
├── data/
│   ├── db/                        # StackDatabase, StackDao, entities, mappers, StackSummaryRow
│   ├── files/ImageFileStore.kt    # Import/decode/EXIF/rotate, relative-path resolution, deletes
│   ├── export/
│   │   ├── AndroidStackExporter.kt  # MediaStore save, FileProvider share, CSV file write
│   │   └── TagBitmapRenderer.kt     # Offscreen android.graphics.Canvas renderer
│   ├── settings/DataStoreSettingsRepository.kt
│   ├── demo/DemoContent.kt        # ⚠ lives in src/debug/ and src/release/, NOT src/main/ (§3.F)
│   └── RoomStackRepository.kt
│
└── ui/
    ├── navigation/StackTaggerNavHost.kt   # Routes + Photo Picker launchers
    ├── home/        # StacksHomeScreen, StacksHomeViewModel, CreateStackDialog, DeleteStackDialog
    ├── workspace/   # StackWorkspaceScreen, WorkspaceViewModel, ZoomableTaggingCanvas, TagBadge,
    │                # ConfigBottomSheet, ExportBottomSheet, TagInspectorDialog,
    │                # RetroactiveDialogs, StackSettingsDialog, QuickCounterDialog, RemoveImageDialog
    ├── settings/    # SettingsScreen, SettingsViewModel
    └── theme/       # Color, Theme, Type
```

### Dependency rules (copy these into `AGENTS.md`)
Write each rule as an **import-prefix allowlist/denylist**, so that `ArchitectureBoundaryTest` (§4.5) can check it mechanically. `<pkg>` = `me.azraftaohid.stacktagger`.

| Source path | MAY import | MUST NOT import |
|---|---|---|
| `<pkg>.domain.**` | `kotlin.*`, `kotlinx.coroutines.flow.*`, `java.util.*`, `<pkg>.domain.*` | **anything else**, including `android.*`, `androidx.*`, `java.io.*`, `<pkg>.data.*`, `<pkg>.ui.*` |
| `<pkg>.data.**` (incl. `src/debug`, `src/release`) | `<pkg>.domain.*`, `<pkg>.data.*`, `<pkg>.BuildConfig`, `<pkg>.R`, `android.*`, `androidx.room.*`, `androidx.sqlite.*`, `androidx.datastore.*`, `androidx.exifinterface.*`, `androidx.core.*`, `kotlinx.coroutines.*`, `java.*` | `<pkg>.ui.*`, `androidx.compose.*`, `androidx.lifecycle.*`, `androidx.navigation.*`, `coil.*` |
| `<pkg>.ui.**` | `<pkg>.domain.*`, `<pkg>.ui.*`, `<pkg>.R`, `androidx.compose.*`, `androidx.activity.*`, `androidx.lifecycle.*`, `androidx.navigation.*`, `coil.*`, `android.net.Uri`, `android.content.Context`, `android.content.Intent`, `android.content.ActivityNotFoundException`, `kotlinx.coroutines.*`, `java.io.File`, `java.util.*` | `<pkg>.data.*`, `androidx.room.*`, `androidx.datastore.*`, `android.graphics.BitmapFactory`, `android.provider.MediaStore` |
| Root (`<pkg>.*` files directly in the package) | anything | business logic: no SQL, no bitmap work, no formatting rules |

Additional MUST rules:
- ViewModels MUST NOT extend `AndroidViewModel`, and MUST NOT hold a `Context`.
- Only `data/db` MAY declare Room entities or DAOs. Only `data/files` MAY create, read or delete files under `filesDir/stacks/`.
- `StackDatabase` MUST NOT call `fallbackToDestructiveMigration`. `@Insert` MUST NOT use `OnConflictStrategy.REPLACE`; use `@Upsert` or `@Insert` + `@Update` (audit §3.4: `REPLACE` cascade-deletes child rows).
- Code MUST NOT use Kotlin language features newer than 2.0 (guard conditions in `when`, multi-dollar string interpolation, non-local `break`/`continue`). Detekt 1.23.8 parses with Kotlin 2.0.21 and fails on them (§4.3).

---

## 3. Reliability, Security & Product Baseline

Each item points to an audit finding (§ numbers refer to `AUDIT_REPORT.md`) or an owner decision.

### A. Counter & data integrity
1. **Database-authoritative placement (audit §3.1, High).** `StackDao.placeTag(stackId, imageId, nx, ny, now)` MUST be one `@Transaction` that reads the stack row (counter, config, default style), formats the label with `SequenceFormatter`, inserts the tag, and writes `counter + max(1, step)`. `adjustCounterByStep`, `setCounter`, undo and clear MUST also be single transactions that read the current value from the database. ViewModels MUST NOT pass absolute counter values that they computed from UI state.
2. **Monotonic ordering.** `tag_items.placementOrder: Long` is assigned as `COALESCE(MAX(placementOrder), 0) + 1` *per stack* inside the placement transaction. Undo, "subsequent tags" and renumbering MUST order by `placementOrder`. `createdAt` is kept only as display metadata.
3. **Renumbering (audit §3.4).** `TagRenumbering` shifts later tags by the **deleted tag's** step, keeps custom labels (their `sequenceNumber` still shifts), and clamps at `startValue`. Required test: tags `1,2,3` (step 1), then `4,9` (step 5); deleting `3` gives `1,2,3,8` and counter `13`.
   - **Tag-delete UX stays as it is today** (`StackDialogs.kt:341-397`). If the tag has later tags in the stack (by `placementOrder`), the user is asked **"Re-number subsequent"**, **"Keep labels"** or **"Cancel"**. If it has none, it is deleted straight away. The counter is rewound only when "Re-number subsequent" is chosen, by the deleted tag's step, never below `startValue`. Only the arithmetic changes (the step-bug fix above).
4. **Alphabetic floor (audit §3.4).** For `ALPHABETIC_*` strategies, the counter floor MUST be `1`. It is enforced in the DAO counter writes and in the config sheet, so `0` and `1` never both produce `"A"`.
5. **Atomic clear (audit §3.1).** `clearAllTags` = one `@Transaction`: `DELETE FROM tag_items WHERE stackId = :id`, plus an optional counter reset.
6. **Honest import results (audit §3.4).** Imports return `ImportResult(imported: Int, failed: Int)`. They MUST NOT substitute demo images, and the snackbar reports real counts. An append in which every photo fails MUST still show an error.
7. **Schema discipline (audit §3.1).** `exportSchema = true`, with schemas committed under `app/schemas/` via the Room Gradle plugin (§4.4). **Because the `applicationId` changes [Q3], the app installs fresh: v1 ships as schema version `1`**, with `placementOrder` and relative paths built in, so no migration from the AI Studio build is needed. Every later version bump MUST ship a `Migration` and a `MigrationTestHelper` test.
8. **Stack deletion** (audit §3.4) MUST be confirmed in a dialog that names the stack and its photo and tag counts.

### B. Lifecycle
1. **Process death.** The route (`workspace/{stackId}`), `selectedImageId` (`WorkspaceViewModel` `SavedStateHandle`), and the pending new-stack draft (`name`, `prefix`, `startValue` in `StacksHomeViewModel` `SavedStateHandle`) MUST survive a Photo Picker round trip with process death.
2. **Rotation.** Dialog and sheet draft fields, plus canvas `zoomScale`/`panOffset`, use `rememberSaveable` (`Offset` needs a small `Saver`). This is Low priority; do it when each file is touched.
3. **One-off events.** Use `Channel<UiEvent>(Channel.BUFFERED).receiveAsFlow()`, collected inside `repeatOnLifecycle(Lifecycle.State.STARTED)`. If starting a share intent throws `ActivityNotFoundException`, show a snackbar; never fail silently (audit §3.4, `MainActivity.kt:94-96`).

### C. Performance & memory
1. **Scoped queries (audit §3.2).** Home observes `StackSummary` rows (id, name, createdAt, imageCount, tagCount, up to 4 cover paths) through aggregate SQL. Workspace observes `observeStack(stackId)` only. Per-image tag counts come from the DAO or are computed once per emission, never inside thumbnail composables.
2. **Import memory (audit §3.2) [Q7].** The default import cap MUST be lowered to **3072 px** on the long edge. The user can choose 2048 / 3072 / 4096 in Settings, and the choice applies to future imports only. Decoding MUST catch `OutOfMemoryError` explicitly (`catch (e: Exception)` does not) and count it as a failed photo. If rotating hits OOM, the photo MUST also count as failed rather than being stored unrotated. Re-opening `openInputStream` for each pass is acceptable: Photo Picker URIs are local.
3. **Canvas.** Measure each label once (`TagBadge` takes the measured result). Read `zoomScale`/`panOffset` in `Modifier.offset { }` / `graphicsLayer { }` lambdas, not during composition. Wrap tags in `key(tag.id)` (hygiene).
4. **Drawables (audit §3.2).** Move `img_hero_stacktagger.jpg` to `drawable-nodpi/`, resized to ≤ 1080 px wide WebP. Replace the JPEG launcher foreground with a proper adaptive icon (vector or 108dp-safe-zone WebP) plus a monochrome layer, which clears lint's `IconLauncherShape`/`MonochromeLauncherIcon` warnings.

### D. Files & paths
1. **Relative paths (audit §3.3, Medium).** `stack_images.relativePath` stores `stacks/<stackId>/<file>.jpg`. Only `ImageFileStore` resolves it against `context.filesDir`, and the domain `StackImage.localPath` gets the resolved absolute path in the data-layer mapper. No absolute path is ever persisted. This is a prerequisite for future in-app transfer **[Q5]**.
2. **Remove image from stack [Q8, §7 D3, D4].** `StackRepository.removeImage(stackId, imageId, renumberSubsequent: Boolean)`: one `@Transaction` deletes the image's tags and the image row, applies renumbering if requested, and adjusts the counter. The file is deleted after commit. The UX mirrors tag deletion (§3.A3):
   - The confirmation dialog always names the photo and states how many tags will be deleted with it.
   - If any remaining tag on **another** image was placed after one of the removed tags (by `placementOrder`), the dialog offers **"Re-number subsequent"**, **"Keep labels"** and **"Cancel"**. Otherwise it offers only **"Remove"** and **"Cancel"**.
   - **Re-number subsequent** produces the same result as deleting each removed tag one by one with renumbering, in descending `placementOrder`. Each remaining tag's `sequenceNumber` drops by the sum of the steps of the removed tags placed before it, and non-custom labels are re-formatted. The counter drops by the sum of all removed tags' steps, never below `startValue`. `TagRenumbering` implements this as one pure function that takes the removed tags and the remaining ordered tags. Required tests (step 1, tags `1,2` on image A placed before `3,4` on image B, counter `5`): removing **B** offers no renumber choice, because no later tags remain, so counter stays `5` (same as deleting the newest tag today). Removing **A** with renumber gives B = `1,2` and counter `3`. Removing **A** with "Keep labels" leaves B = `3,4` and counter `5`.
   - **Keep labels:** remaining tags and the counter are unchanged; gaps are left.
   - Removing the **last** image is not allowed (§7 D4): the action is disabled with a hint to delete the stack instead.
3. **Orphans.** If an import is cancelled or fails before the database insert, files already written for it MUST be deleted. Deleting a stack deletes `stacks/<stackId>/` after the row is deleted.

### E. Security, privacy & platform
1. **Offline only [Q1].** Remove the `secrets` and `google-services` plugins (from `app/build.gradle.kts`, the root `build.gradle.kts` and `[plugins]` in the catalog), their config blocks, `googleServices.missing.passthrough` (`gradle.properties:28`), `.env.example`, all commented-out dependencies and their unused catalog entries, and `metadata.json` (§7 D7). The manifest MUST contain `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />`, so no library can bring network access back in through manifest merging.
2. **`minSdk 29` [Q2].** No storage permissions. Remove the `Build.VERSION.SDK_INT >= Q` branches (`StackExportEngine.kt:394,406`).
3. **Backup [Q5].** `android:allowBackup="false"`. Replace both template rule files: `data_extraction_rules.xml` MUST `<exclude>` every domain under `<cloud-backup>`. *(OS-level `<device-transfer>`: see §7 D1.)*
4. **FileProvider.** Use only `<cache-path name="exports" path="exports/" />` and remove the `files-path` entry. Keep the existing `Intent.createChooser` + `FLAG_GRANT_READ_URI_PERMISSION` pattern: it is correct (audit §5.1), so do **not** add manual `ClipData` or chooser flags.
5. **CSV [Q9, Q10].** `CsvReportFormatter` MUST format every number with `Locale.ROOT`, quote fields containing `,` `"` `\r` `\n`, prefix cells starting with `= + - @ \t \r` with `'`, and start the file with a UTF-8 BOM. `SequenceFormatter` MUST use `Locale.ROOT`, so stored labels always use ASCII digits whatever the device locale. *(Future: a user-chosen decimal format [Q9] becomes one parameter on `CsvReportFormatter`. Do not build it now.)*
6. **MediaStore save (audit §3.4).** A save counts as successful only if `openOutputStream` is non-null **and** `compress` returns `true`. Otherwise delete the pending row.
7. **Errors.** No `printStackTrace()`. Log with `android.util.Log`, and map failures to fixed English user messages; never show `e.localizedMessage` **[Q10]**.
8. **EXIF [Q6, §7 D2: applied at export].**
   - **Import (always):** `ImageFileStore` copies every source EXIF tag it can read with `androidx.exifinterface` onto the re-encoded internal copy, sets `Orientation = 1`, and updates the pixel-dimension tags. Internal copies therefore always keep capture metadata (including GPS) in app-private storage, regardless of the setting.
   - **Export (setting decides):** `AppSettings.keepPhotoMetadata` (default **false** = strip, today's visible behaviour) is read by `AndroidStackExporter` each time it exports. `TagBitmapRenderer` always produces a JPEG with no EXIF. When the setting is true, the exporter writes the JPEG to a temp file in `cacheDir/exports`, copies the internal copy's EXIF onto it with `ExifInterface.saveAttributes()`, and then streams it to MediaStore or shares it. When false, nothing is copied. Changing the setting therefore applies to **all** photos on their next export, including photos imported earlier.
   - The CSV is unaffected (no EXIF columns).
   - Known limitation: XMP and maker notes do not survive the re-encode at import.
   - Privacy note: because metadata is retained internally, the **future** in-app full transfer **[Q5]** MUST apply the same `keepPhotoMetadata` filter when it writes photos out, or explicitly state that it carries metadata.
9. **Release build.** Use `isMinifyEnabled = true` and `isShrinkResources = true`. `proguard-rules.pro` stays empty unless a release smoke test fails, because the libraries' consumer rules are enough. *(Verified: R8 builds with no custom rules; release APK 3.4 MB vs 61.1 MB unshrunk debug (2026-12-10). The app was walked through on a device in Phase 7.)*

### F. Demo content: debug builds only [Q4]
- `data/demo/DemoContent.kt` exists **twice, with identical signatures**:
  - `app/src/debug/java/.../data/demo/DemoContent.kt`: the real generator (today's `generateDemoStackImages` scenes). It generates **exactly one** image per "sample photo" request (audit §3.2 orphan fix).
  - `app/src/release/java/.../data/demo/DemoContent.kt`: `isAvailable = false`, and the generators throw `UnsupportedOperationException`.
- `src/main` MUST NOT contain any demo scene code. `StacksHomeViewModel` and `WorkspaceViewModel` receive `demoAvailable: Boolean` from `AppContainer`. In release, the "Load Sample Stack" button and the "Sample Photo" menu item are not composed.
- There is **no automatic seeding** in any build. *(See §7 D5.)*

### G. Settings & future transfer [Q5, Q6, Q7, Q9]
- `AppSettings(keepPhotoMetadata: Boolean = false, maxImportDimension: Int = 3072)`: `keepPhotoMetadata` is read at export time (§3.E8), `maxImportDimension` at import time (§3.C2). Both are stored in one DataStore Preferences file through `SettingsRepository`. It is reached from a settings action on Home.
- **Future (not v1):** in-app full and settings-only export/import, and a ZIP bundle (annotated images + CSV). v1 MUST NOT block these: relative paths (D1), UUID primary keys (already in place), exported schemas (A7), no `REPLACE` (§2), and all settings in one serializable `AppSettings`.

---

## 4. Mechanical Quality Gates (verified)

All snippets below were run against a scratch copy of this repository (AGP 9.1.1 / Kotlin 2.2.10 / Gradle 9.3.1 / JDK 21). The **result** column records what happened.

### 4.0 Catalog additions (`gradle/libs.versions.toml`)
```toml
[versions]
detekt = "1.23.8"
spotless = "8.12.0"
ktlint = "1.8.0"
exifinterface = "1.4.2"
robolectric = "4.18.1"   # bump from 4.16.1: adds Linux ARM64 native runtime support (§4.7)
# existing: roomRuntime = "2.7.0", navigationCompose = "2.8.9", datastorePreferences = "1.1.7"

[libraries]
androidx-room-testing = { group = "androidx.room", name = "room-testing", version.ref = "roomRuntime" }
androidx-exifinterface = { group = "androidx.exifinterface", name = "exifinterface", version.ref = "exifinterface" }

[plugins]
detekt = { id = "io.gitlab.arturbosch.detekt", version.ref = "detekt" }
spotless = { id = "com.diffplug.spotless", version.ref = "spotless" }
androidx-room = { id = "androidx.room", version.ref = "roomRuntime" }
# remove: secrets, google-services
```

### 4.1 Reproducible build
| Item | Requirement | Result |
|---|---|---|
| Wrapper | Commit `gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar`, generated by `gradle wrapper --gradle-version 9.3.1`, and add `distributionSha256Sum` to `gradle-wrapper.properties`. | Not present today (audit §1). |
| Debug signing | **Delete the `debugConfig` signing config** and its assignment, so AGP uses its auto-generated `~/.android/debug.keystore`. | **Today a fresh clone cannot run `assembleDebug`**: `validateSigningDebug` fails because `debug.keystore` is gitignored. Verified fixed by deleting the config. |
| Release signing | `signingConfigs.release` reads `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. `buildTypes.release` sets `signingConfig` **only if `KEYSTORE_PATH` is set**, so the gate builds an unsigned release APK without secrets. Remove the AI Studio "do not remove" comments [Q3]. | Verified: `assembleRelease` produces `app-release-unsigned.apk` without env vars. |
| JDK | 21. | Verified (JBR 21.0.11). |

### 4.2 Android Lint (`android { lint { … } }`)
```kotlin
lint {
    abortOnError = true
    warningsAsErrors = true
    checkReleaseBuilds = true
    // Time-dependent "newer version available" checks: they would break the gate whenever
    // a library publishes a release. Dependency upgrades are a manual, separate task.
    disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
}
```
- **No `lint-baseline.xml`.** Verified: generating a baseline on today's code absorbs the 5 `DefaultLocale` hits, which are exactly the CSV and label bugs. The remaining warnings (23 `UseKtx`, 7 `UnusedResources`, 5 `IconLauncherShape`, 2 `MonochromeLauncherIcon`, 2 `IconLocation`, 2 `ExifInterface`, 1 `RedundantLabel`) are fixed during the refactor instead.
- Verified with this exact block: the version-staleness checks no longer appear. After `minSdk` is raised to 29, `ObsoleteSdkInt` (3) also fires on the now-dead `SDK_INT` branches, which §3.E2 removes.
- Neon's `error += setOf(...)` list was dropped. `warningsAsErrors` already escalates `DefaultLocale`. `MissingPermission` is irrelevant at `minSdk 29`, and `NewApi`/`ExportedContentProvider` already apply by default.

### 4.3 Detekt `1.23.8` (`config/detekt/detekt.yml`, `buildUponDefaultConfig = true`)
Result: **the plain `detekt` task works** on this toolchain. Because AGP 9 has built-in Kotlin, the plugin creates **no variant tasks** (`detektMain`/`detektDebug`), so type-resolution rules are unavailable. Run `detekt`, not `detektMain`. On today's code with default config it reports 320 weighted issues, of which 237 are `MagicNumber` and 23 are `FunctionNaming` on `@Composable` functions. Hence these overrides:
```yaml
naming:
  FunctionNaming: { ignoreAnnotated: ['Composable'] }
style:
  MagicNumber: { excludes: ['**/ui/**', '**/data/demo/**', '**/test/**'] }
complexity:
  LongMethod: { ignoreAnnotated: ['Composable'], threshold: 80 }
  LongParameterList: { ignoreAnnotated: ['Composable'] }
  LargeClass: { threshold: 400 }
coroutines:
  GlobalCoroutineUsage: { active: true }
exceptions:
  PrintStackTrace: { active: true }
potential-bugs:
  ImplicitDefaultLocale: { active: true }   # verified: catches the 5 String.format locale bugs
```
- Result with these overrides (verified): `MagicNumber` drops to 157, with none under `ui/`. Of those, 115 are in the demo scene drawing, which moves to the excluded `data/demo`. The ~42 left (metric ratios in `StackModels.kt`, export geometry, the 4096 caps) become named constants. The remaining hits are real: 5 `ImplicitDefaultLocale`, 5 `TooGenericExceptionCaught`, 2 `SwallowedException`, 1 `LargeClass` (`StackViewModel`), and a few complexity/length rules.
- **Correction (verified after Phase 1, Detekt 1.23.8 under AGP 9):** `ForbiddenMethodCall` requires type resolution, so it never fires here and was dropped from the config. `PrintStackTrace` fires on simple cases but missed all 4 `e.printStackTrace()` calls in today's code. `printStackTrace(`, `.localizedMessage` and `println(` are therefore enforced as source-text checks in `ArchitectureBoundaryTest` (§4.5).
- **Package boundaries are not enforced in Detekt.** Detekt 1.23 allows only one `ForbiddenImport` configuration, so it cannot apply different rules per package. Use §4.5 instead.
- `dev.detekt` `2.0.0-alpha.7` is the only Kotlin-2.2-native line, and it is alpha. Revisit when 2.0 is stable.

### 4.4 Formatting: Spotless `8.12.0` + ktlint `1.8.0` (the only formatter; no `ktlint-gradle`)
```kotlin
spotless {
    kotlin { target("src/**/*.kt"); ktlint(libs.versions.ktlint.get()) }
    kotlinGradle { target("*.gradle.kts"); ktlint(libs.versions.ktlint.get()) }
}
```
`.editorconfig` at the repository root:
```ini
root = true
[*.{kt,kts}]
ktlint_code_style = android_studio
ktlint_function_naming_ignore_when_annotated_with = Composable
```
Result: works with the configuration cache. After one `spotlessApply`, **6 manual fixes** remain (4 `max-line-length`, 1 `no-wildcard-imports`, 1 `backing-property-naming`).

### 4.5 Package boundaries: `ArchitectureBoundaryTest` (plain JUnit, no new dependency)
`app/src/test/java/me/azraftaohid/stacktagger/ArchitectureBoundaryTest.kt` reads every `.kt` under `src/main/java`, `src/debug/java` and `src/release/java`, collects its `import` lines, and asserts the §2 table: one test per row, plus these source checks:
- no `OnConflictStrategy.REPLACE` and no `fallbackToDestructiveMigration` under `data/db`
- no `AndroidViewModel` under `ui`
- no `demo` scene code in `src/main`
- no `printStackTrace(`, `.localizedMessage` or `println(` under `src/main` (Detekt cannot enforce these, §4.3)
- at least one file scanned per existing source set (no vacuous pass)

Result: a prototype ran under `testDebugUnitTest`. It passed on today's code for the rules today's code satisfies, and on a deliberately violated rule it failed with the file and import listed. Use explicit prefix lists, not regexes, so `AGENTS.md` and the test stay in step.

### 4.6 Room schema export (Room Gradle plugin, not KSP args)
```kotlin
plugins { alias(libs.plugins.androidx.room) }
room { schemaDirectory("$projectDir/schemas") }
```
Result: verified to write `app/schemas/<db class>/<version>.json`. Neon's `ksp { arg("room.schemaLocation"…); arg("room.incremental", "true") }` was dropped: the plugin is the supported path, and `room.incremental` is a kapt-only option. Add `testImplementation(libs.androidx.room.testing)`.

### 4.7 Tests
| Scope | Runner | Required cases |
|---|---|---|
| `domain/logic` | JVM JUnit | `SequenceFormatter`: every strategy, alphabetic floor, ASCII digits under `Locale("ar")`. `TagRenumbering`: the mixed-step case from §3.A3, custom labels, start floor. `CsvReportFormatter`: commas, quotes, `\r\n`, formula prefixes, `Locale.GERMANY` decimals, BOM. `TagMetricsCalculator`. |
| ViewModels | JVM JUnit + `kotlinx-coroutines-test` + fakes of the 3 interfaces | `SavedStateHandle` restore (route arg, selected image, new-stack draft); import result messaging (all fail / partial); delete-stack confirmation; remove-image dialog shows the renumber choice only when later tags exist, and passes the user's choice through; retroactive preference matrix; demo actions hidden when `demoAvailable = false`. |
| `data/db`, `data/files`, `data/export` | Robolectric (`testDebugUnitTest`) | Placement transaction: two sequential `placeTag` calls produce consecutive numbers with no ViewModel snapshot. `placementOrder` ordering, atomic clear, `removeImage` with and without renumber (§3.D2 cases) + file delete after commit, `TagRenumbering` for multi-tag removal, `MigrationTestHelper` from v1 onward, EXIF always retained on the internal copy; exported JPEG carries EXIF only when `keepPhotoMetadata = true`, and toggling the setting affects previously imported photos, OOM → failed count, relative-path resolution, MediaStore failure → `false`. |
| UI smoke | Robolectric Compose test | Create stack → tap to tag → switch photo (shared counter) → undo across photos → delete with confirmation. Reuse the existing `testTag`s. |
| Architecture | JVM JUnit | §4.5 |

> **Runner note (verified):** Robolectric MUST be `4.18.1` or newer (§4.0). With the current `4.16.1`, the native runtime does not support **Linux aarch64**: 3 of today's 5 tests fail there with `The Robolectric native runtime is not supported on Linux (aarch64)`. With `4.18.1` on the same Linux aarch64 machine, all of them pass (7/7, including the 2-test boundary prototype), with no other changes. The gate therefore has no host-architecture restriction. The harmless `AWT-EventQueue … ApplicationManager.getApplication() is null` stack trace that KSP prints during compilation is noise, not a failure.

### 4.8 Gates (local; no CI for now, §7 D8)
The gate commands are defined once, in `AGENTS.md` §2 ("Build & verify"): the commit gate before every commit, and the full gate (which adds `assembleRelease`, and so `lintVitalRelease` and R8) for the file classes listed there, at the end of every phase, and before every merge to `main`. Do not copy the commands here. There is no CI pipeline for now (§7 D8). If one is added later, it runs exactly the `AGENTS.md` §2 full gate with JDK 21, on any runner architecture.

---

## 5. Keep vs. Replace

| Current file / area | Decision | Scope of change |
|---|---|---|
| `model/StackModels.kt` | **Keep & move** → `domain/model` + `domain/logic` | `Locale.ROOT`, alphabetic floor, extract `TagRenumbering` (from DAO) and `CsvReportFormatter` (from exporter). Add `StackSummary`, `AppSettings`, `ImportResult`. |
| `ui/theme/*`, fonts | **Keep** | Delete the unused `MyApplicationTheme`. Rename `Theme.MyApplication` → `Theme.StackTagger` (manifest + `themes.xml`). Delete the unused colors in `colors.xml`. |
| `ZoomableTaggingCanvas.kt`, `TagBadgeComposable.kt` | **Keep & refine** | Measure once; defer zoom/pan reads; `key(tag.id)`; `Locale.ROOT` for the zoom label. Gesture logic unchanged. |
| `StacksHomeScreen.kt` | **Keep & refine** | `StackSummary`, delete confirmation, settings entry point, demo button only when `demoAvailable`. |
| `StackWorkspaceScreen.kt`, `ConfigBottomSheet.kt` | **Keep & refine** | Remove-image action with a renumber prompt [Q8, §3.D2], "Sample Photo" only when `demoAvailable`, `rememberSaveable` drafts, alphabetic floor in the counter UI. |
| `StackDialogs.kt` (879 LOC) | **Split** | One file per dialog under `ui/home` / `ui/workspace`. Drop the unused `activeImageTitle`. Add `DeleteStackDialog` and `RemoveImageDialog`. |
| `StackDatabase.kt` | **Restructure** | Split into entities, DAO and database. Schema v1 under the new package with `placementOrder` and `relativePath`. Transactional `placeTag`/counter/clear/removeImage. No `REPLACE`, no destructive fallback, `exportSchema = true`. |
| `StackRepository.kt` | **Replace** | `domain.StackRepository` interface + `data.RoomStackRepository`. Demo generation moves out to `DemoContent` (debug source set). No demo fallback. |
| `LocalImageStorage.kt` | **Refine → `data/files/ImageFileStore`** | Instance class, 3072 px default cap from settings, explicit OOM handling, EXIF always copied onto internal copies via `androidx.exifinterface`, relative paths, orphan cleanup. Demo scene drawing → `src/debug/.../DemoContent.kt`. |
| `StackExportEngine.kt` | **Refine → `AndroidStackExporter` + `TagBitmapRenderer`** | `CsvReportFormatter`, MediaStore success check, EXIF copied onto exported JPEGs only when `keepPhotoMetadata` is on (read at export), no API < 29 branches, mapped error messages. Keep the chooser/grant pattern as it is. |
| `StackViewModel.kt` (779 LOC) | **Replace** | `StacksHomeViewModel`, `WorkspaceViewModel`, `SettingsViewModel`; `SavedStateHandle`; buffered `Channel` events. |
| `MainActivity.kt` | **Replace (thin)** | Host for `StackTaggerNavHost`. Dialogs move into their screens; picker launchers move to the nav host. |
| — (new) | **Add** | `StackTaggerApp`, `AppContainer`, `ui/settings/*`, `data/settings/*`, `src/debug` + `src/release` `DemoContent`, `ArchitectureBoundaryTest`. |
| `app/build.gradle.kts`, root `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties` | **Rewrite** | Package ID [Q3], `minSdk 29` [Q2], remove plugins and commented dependencies [Q1], signing per §4.1, Robolectric 4.18.1, R8, lint, Detekt, Spotless, Room plugin, Navigation, DataStore, ExifInterface, room-testing. |
| `AndroidManifest.xml`, `res/xml/*` | **Harden** | `allowBackup="false"` + rules [Q5], `INTERNET` `tools:node="remove"` [Q1], `exports/`-only FileProvider, renamed theme. |
| `res/drawable/img_*.jpg`, launcher icons | **Replace** | `drawable-nodpi` WebP hero image; proper adaptive and monochrome launcher icon. |
| `metadata.json`, `.env.example` | **Delete** | Both are AI Studio leftovers [Q1, §7 D7]. |
| `app/proguard-rules.pro` | **Keep (empty)** | Add rules only if the release smoke test fails. |
| Tests (`Example*.kt`) | **Replace** | Move to the new package and expand per §4.7. Keep the two DAO scenarios as regression tests. |

---

## 6. Changes from Neon's Original Blueprint

| Area | Neon | Now | Why |
|---|---|---|---|
| Share intents | Add `ClipData` + chooser grant flags | Keep current pattern | Audit §5.1 false positive |
| Exports cache | Age-based pruning | Removed | Audit §5.1 false positive |
| `Bitmap.copy` | Null guard | Removed | Audit §5.1 false positive |
| Cancellation | "Never catch `CancellationException`" | Removed | Audit §5.1: no suspension points in those `try` blocks |
| Import | Temp-file single copy; `recycle()` in `finally` | Removed; explicit OOM handling instead | Audit §5.2 over-engineering; the uncaught OOM is the real risk |
| `Path` / `SimpleDateFormat` memoization | Required | Removed | Audit §5.2 nits |
| minSdk Option B (24 + permission flow) | Offered | Removed | [Q2] |
| Demo | One-time seed flag | Debug source set only, no seeding | [Q4] |
| Backup | `false` *or* exclusion rules; "partial restore" claim | `false` + exclude-all cloud rules | [Q5]; audit §5.3 correction |
| Package | `com.stacktagger.app` placeholder | `me.azraftaohid.stacktagger` | [Q3] |
| Settings, EXIF, import cap, remove image | Absent | §3.C2, §3.D2, §3.E8, §3.G | [Q6], [Q7], [Q8] |
| Missed audit issues | Absent | OOM (C2), relative paths (D1), drawables (C4), `REPLACE` (§2), MediaStore success (E6), CSV BOM (E5), import counts (A6) | Audit §5.4 |
| DI | 4 port interfaces incl. `ImageStorage`; `Clock`/`DispatcherProvider` | 3 interfaces; default-arg dispatcher | Over-engineering |
| Navigation | Type-safe `Workspace(stackId)` | String routes | Avoids adding the serialization plugin |
| Lint | `warningsAsErrors` + baseline + `error +=` list | No baseline; version checks disabled | Verified: baseline hides `DefaultLocale`; version checks are non-reproducible |
| Boundaries | Detekt `ForbiddenImport` per package | JUnit `ArchitectureBoundaryTest` | Verified: Detekt 1.23 allows one `ForbiddenImport` config |
| Formatter | Spotless *or* ktlint-gradle | Spotless 8.12.0 + ktlint 1.8.0 | One tool, verified |
| Room schema | KSP args incl. `room.incremental` | Room Gradle plugin | Verified; `room.incremental` is kapt-only |
| Signing | Unaddressed | Drop `debugConfig`; conditional release signing | Verified: a fresh clone cannot build debug today |
| Strings | Extract all UI text to `strings.xml` | Not required | [Q10] English only; fixed error strings suffice |

---

## 7. Owner Decisions (locked 2026-12-09)

| # | Question | Decision |
|---|---|---|
| D1 | [Q5] `allowBackup="false"` does not stop OS device-to-device transfer (phone setup, Android 12+). Exclude it too? | **Allowed.** `<device-transfer>` stays at its default. This is safe because paths are relative (§3.D1). |
| D2 | [Q6] Apply the EXIF setting at import or at export? | **At export.** Internal copies always keep EXIF; the setting filters each export and applies to all photos (§3.E8). |
| D3 | [Q8] Removing an image deletes its tags. Renumber later tags? | **Ask, as tag deletion does today:** "Re-number subsequent" / "Keep labels" / "Cancel", offered only when later tags exist (§3.D2). |
| D4 | [Q8] Can the last image of a stack be removed? | **No.** The action is disabled; the user deletes the stack instead. |
| D5 | [Q4] Should debug builds auto-seed a demo stack? | **No.** Manual "Load Sample Stack" button only, debug builds only. |
| D6 | [Q7] Import cap default and options | **3072 px default**; 2048 / 3072 / 4096. |
| D7 | [Q3] Migrate data from `com.aistudio.stacktagger.xqmvrk`? Keep `metadata.json`? | **No migration** (fresh install at schema v1); **delete** `metadata.json`. |
| D8 | CI host | **None for now.** The §4.8 gate is run locally (any OS or architecture, given Robolectric ≥ 4.18.1). |
