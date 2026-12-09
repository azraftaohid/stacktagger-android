# StackTagger: Technical Audit Report

> **Audit scope:** Read-only inspection of `/home/coder/project/stacktagger-android` (HEAD `03c9b88`).  
> **Methodology:** Each factual claim cites `file_path:line_number` in the current repository. Verified facts are kept separate from inferences.  
> **Verification pass (2026-12-09):** A second pass re-checked every finding against the code. False positives were removed, overstated findings were downgraded or corrected, and missed issues were added. Each change is listed in [§5 Verification Log](#5-verification-log). Where §4 records an owner decision that settles a finding, the finding says so.

---

## 1. Stack & Repo Inventory

### Language, UI Framework & Build Toolchain
- **Languages:** All application and test sources are Kotlin (there are no `.java` files). Kotlin is `2.2.10` (`gradle/libs.versions.toml:11`). The manifest and Android resources are XML.
- **UI Framework:** Jetpack Compose via `androidx-compose-bom:2024.09.00` (`gradle/libs.versions.toml:12`, `app/build.gradle.kts:86`), with Material 3 (`androidx-compose-material3`) and both `material-icons-core` and `material-icons-extended` (`app/build.gradle.kts:94-95`).
- **AGP / Gradle / JVM:**
  - Android Gradle Plugin `9.1.1` (`gradle/libs.versions.toml:2`).
  - The Gradle wrapper properties target `gradle-9.3.1-bin.zip` (`gradle/wrapper/gradle-wrapper.properties:3`). **`gradlew`, `gradlew.bat` and `gradle/wrapper/gradle-wrapper.jar` are not checked into the repository.**
  - KSP `2.3.5` (`gradle/libs.versions.toml:13`) runs Room's annotation processor (`app/build.gradle.kts:6,142`).
  - Source and target compatibility are `JavaVersion.VERSION_11` (`app/build.gradle.kts:58-61`).
  - `gradle.properties` sets `org.gradle.jvmargs=-Xmx4g`, `org.gradle.parallel=true`, `kotlin.code.style=official`, `android.nonTransitiveRClass=true`, `org.gradle.caching=true`, `org.gradle.configuration-cache=true`, `org.gradle.workers.max=4` and `kotlin.compiler.execution.strategy=in-process` (`gradle.properties:9-26`).
- **SDK Targets & App Identity:**
  - `compileSdk`: API 36, minor 1 (`app/build.gradle.kts:13`).
  - `targetSdk`: `36` (`app/build.gradle.kts:18`).
  - `minSdk`: `24` (`app/build.gradle.kts:17`). *The owner has decided to raise it to 29 (§4 Q2).*
  - `namespace`: `"com.example"` (`app/build.gradle.kts:12`).
  - `applicationId`: `"com.aistudio.stacktagger.xqmvrk"` (`app/build.gradle.kts:16`). *The owner has decided to change it to `me.azraftaohid.stacktagger` (§4 Q3).*
  - `versionCode = 1`, `versionName = "1.0"` (`app/build.gradle.kts:19-20`).

### Active vs. Unused Dependencies & Plugins
- **Active runtime dependencies (`app/build.gradle.kts:85-128`):**
  - Core & Lifecycle: `androidx-core-ktx` (`1.18.0`), `androidx-activity-compose` (`1.10.1`), and `androidx-lifecycle-runtime-ktx`, `runtime-compose` and `viewmodel-compose` (`2.8.7`).
  - Persistence: `androidx-room-runtime` and `androidx-room-ktx`, plus `androidx-room-compiler` via KSP (`2.7.0`).
  - Image Loading: `io.coil-kt:coil-compose` (`2.7.0`).
  - Concurrency: `kotlinx-coroutines-core` and `kotlinx-coroutines-android` (`1.10.2`).
- **Active test dependencies (`app/build.gradle.kts:129-141`):**
  - Unit / Robolectric: `junit` (`4.13.2`), `robolectric` (`4.16.1`), `kotlinx-coroutines-test` (`1.10.2`), `androidx.test:core` (`1.6.1`), `androidx.test.ext:junit` (`1.3.0`), `androidx-compose-ui-test-junit4`.
  - Instrumented: `androidx-compose-ui-test-junit4`, `androidx-espresso-core` (`3.7.0`), `androidx.test.ext:junit`, `androidx.test:runner` (`1.6.2`).
  - Debug: `androidx-compose-ui-test-manifest`, `androidx-compose-ui-tooling`.
- **Unused plugins still applied (`app/build.gradle.kts:7-8`; also declared `apply false` in root `build.gradle.kts:6-7`):**
  - `com.google.android.libraries.mapsplatform.secrets-gradle-plugin` (`2.0.1`), configured to read `.env` and `.env.example` (`app/build.gradle.kts:75-79`).
  - `com.google.gms.google-services` (`4.5.0`), configured with `MissingGoogleServicesStrategy.WARN` (`app/build.gradle.kts:81`) and `googleServices.missing.passthrough=true` (`gradle.properties:28`).
- **Commented-out template dependencies:** Firebase BOM/AI/Firestore/Auth/AppCheck, Retrofit, OkHttp, Moshi, CameraX, DataStore, Navigation Compose, Accompanist Permissions, Play Services Location and Credential Manager are still declared in `gradle/libs.versions.toml` and commented out in `app/build.gradle.kts:87-128,143`. None of them are compiled into the app.

### Build Variants, Signing, R8/ProGuard & Tooling
- **Build Variants:** Only the standard `debug` and `release` build types (`app/build.gradle.kts:43-57`); there are no product flavors.
- **Signing (`app/build.gradle.kts:25-41,50,55`):**
  - `release` reads `KEYSTORE_PATH` (default `${rootDir}/my-upload-key.jks`), `STORE_PASSWORD` and `KEY_PASSWORD` from environment variables, with alias `"upload"`.
  - `debugConfig` points to `${rootDir}/debug.keystore` with the standard debug password `"android"`.
- **ProGuard / R8:** `release` sets `isMinifyEnabled = false` and `isCrunchPngs = false` (`app/build.gradle.kts:45-46`). `isShrinkResources` is not set, so it defaults to `false`. `app/proguard-rules.pro:1-21` contains only boilerplate comments.
- **Build features & metadata:** `compose = true` and `buildConfig = true` (`app/build.gradle.kts:62-65`); `testOptions.unitTests.isIncludeAndroidResources = true` (`app/build.gradle.kts:66`); `dependenciesInfo { includeInApk = false; includeInBundle = true }` (`app/build.gradle.kts:67-70`).
- **Linters, Formatters & CI:** None are configured. There is no `lint {}` block, no Detekt, no ktlint or Spotless, no `.editorconfig`, and no CI pipeline (`.github/` is absent).
- **Existing Tests (3 files, 205 LOC total):**
  - `app/src/test/java/com/example/ExampleUnitTest.kt` (46 LOC): 2 unit tests (`SequenceFormatter.format`, `TagMetricsCalculator.compute`).
  - `app/src/test/java/com/example/ExampleRobolectricTest.kt` (137 LOC): 3 Robolectric tests on API 36, covering `R.string.app_name`, `StackDao.deleteTagWithOptionalRenumber` (uniform `stepValue = 1` only) and `StackDao.applySequenceChanges`.
  - `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` (22 LOC): 1 boilerplate test asserting `BuildConfig.APPLICATION_ID == appContext.packageName`.

### Package/Folder Layout & LOC Distribution
There is a single Gradle module (`:app`), and all code lives under `com.example`:

| Package / Directory | Files | Approx. LOC | Contents |
|---|---:|---:|---|
| `com.example` | 1 | 298 | `MainActivity.kt` (entry point, navigation shell, activity launchers, modal hosts) |
| `com.example.model` | 1 | 204 | `StackModels.kt` (domain models, `SequenceFormatter`, `TagMetricsCalculator`) |
| `com.example.data` | 4 | 1,482 | `StackDatabase.kt` (372), `StackRepository.kt` (298), `LocalImageStorage.kt` (378), `StackExportEngine.kt` (434) |
| `com.example.viewmodel` | 1 | 779 | `StackViewModel.kt` (single app-wide `AndroidViewModel` + UI state/events) |
| `com.example.ui.screens` | 2 | 913 | `StackWorkspaceScreen.kt` (491), `StacksHomeScreen.kt` (422) |
| `com.example.ui.components` | 4 | 2,072 | `StackDialogs.kt` (879), `ConfigBottomSheet.kt` (533), `ZoomableTaggingCanvas.kt` (433), `TagBadgeComposable.kt` (227) |
| `com.example.ui.theme` | 3 | 227 | `Type.kt` (107), `Theme.kt` (86), `Color.kt` (34) |
| **Main Kotlin Total** | **16** | **5,975** | |
| Tests (`test` + `androidTest`) | 3 | 205 | `ExampleUnitTest.kt` (46), `ExampleRobolectricTest.kt` (137), `ExampleInstrumentedTest.kt` (22) |
| Resources & Config XML/Gradle | 18 | 473 | Manifest, strings/themes/colors, `file_paths.xml`, backup rules, Gradle/TOML/ProGuard |

---

## 2. Current Behavior & Architecture Map

### End-to-End Flow Trace
1. **Launch & Initial Seeding:**
   - `MainActivity.onCreate` enables edge-to-edge rendering and mounts `StackTaggerApp()` (`app/src/main/java/com/example/MainActivity.kt:43-51`).
   - `StackTaggerApp` gets a single `StackViewModel` (`MainActivity.kt:55-56`). `StackViewModel.init` creates `StackDatabase.getInstance(application)` and `StackRepository(db.stackDao(), application)` (`app/src/main/java/com/example/viewmodel/StackViewModel.kt:91-93`).
   - A startup coroutine queries `repository.allStacks.first()`. If it is empty, it calls `repository.createDemoStack(...)`, which renders 3 synthetic 1440×1080 warehouse JPEGs to internal storage and inserts 5 sample tags (`bag-01`..`bag-05`) with `currentCounterValue = 6` (`StackViewModel.kt:130-138`, `app/src/main/java/com/example/data/StackRepository.kt:76-169`, `app/src/main/java/com/example/data/LocalImageStorage.kt:104-160`).
2. **Photo Intake & Stack Creation / Appending:**
   - From Home (`StacksHomeScreen.kt`) or `CreateNewStackDialog` (`StackDialogs.kt:788-879`), the user sets a name, prefix and start value. `MainActivity` holds those values in local Compose `remember` variables (`MainActivity.kt:62-64,166-170`) and launches `ActivityResultContracts.PickMultipleVisualMedia()` restricted to `ImageOnly` (`MainActivity.kt:66-77,171-173`).
   - Adding images inside a workspace uses a second `PickMultipleVisualMedia` launcher (`MainActivity.kt:79-85,125-129`) or generates a sample angle (`StackRepository.kt:194-206`).
   - `LocalImageStorage.importGalleryImage` (`LocalImageStorage.kt:32-98`) opens `contentResolver.openInputStream(sourceUri)` three times: once for EXIF orientation, once for `inJustDecodeBounds`, and once for `BitmapFactory.decodeStream` capped at `4096px`. It applies the EXIF rotation/flip matrix (`LocalImageStorage.kt:354-377`), compresses to JPEG (quality 92) under `filesDir/stacks/<stackId>/`, and returns a `StackImage` holding the **absolute** file path and pixel dimensions (`LocalImageStorage.kt:88`).
   - `StackRepository.createStackFromGallery` imports images one after another with progress callbacks. If every URI fails, it falls back to generated demo images (`StackRepository.kt:54-56`). It writes the stack and its images in one Room `@Transaction` (`StackRepository.kt:69-72`, `StackDatabase.kt:204-217`).
3. **Navigation & Workspace Layout:**
   - Navigation does not use Navigation Compose. `MainActivity.kt:114-154` uses a `Crossfade` that switches between `StacksHomeScreen` and `StackWorkspaceScreen` based on `activeStack != null && activeImage != null`.
   - `StackWorkspaceScreen` (`StackWorkspaceScreen.kt:72-222`) stacks a `TopAppBar`, a `NextTagControlStrip` (live next-tag preview chip, `-`/`+` step buttons, style shortcut), the `ZoomableTaggingCanvas`, and a `BottomImageFilmstrip` (horizontal thumbnails with per-photo tag counts and an "Add" dropdown).
4. **Coordinate Mapping, Tap-to-Tag, Zoom/Pan & Drag:**
   - `ZoomableTaggingCanvas` renders `File(activeImage.imageUri)` with Coil `AsyncImage` (`ContentScale.Fit`). It computes the aspect-fit `imageRect` from the viewport size and the stored `intrinsicWidth`/`intrinsicHeight` (`ZoomableTaggingCanvas.kt:90-97,191-204,404-419`).
   - A custom `awaitEachGesture` loop (`ZoomableTaggingCanvas.kt:109-188`) handles 2-finger pinch-zoom (1x–5x around the pinch centroid) and 1-finger panning while zoomed. It calls `onPlaceTagAtNormalized(normX, normY)` only when `maxPointers == 1 && !isTransforming && totalCentroidMove < touchSlop` and the unzoomed tap falls inside `imageRect`.
   - Tags are positioned on screen by mapping their normalized `(0..1)` coordinates through `imageRect` and the zoom/pan transform (`ZoomableTaggingCanvas.kt:232-245`). Badge size is gently clamped to `1.0x..1.22x` instead of scaling 5x with the image (`ZoomableTaggingCanvas.kt:209-218`). `PIN_MARKER` anchors at its bottom tip; other shapes center on the tap point (`ZoomableTaggingCanvas.kt:238-245`).
   - Tapping a tag opens `TagInspectorDialog`, which edits label, shape, size and color, or deletes the tag with optional renumbering of later tags (`ZoomableTaggingCanvas.kt:259-265`, `StackDialogs.kt:328-483`). Long-press and drag updates a transient `mutableStateMapOf` every frame and saves the final coordinates when the drag ends (`ZoomableTaggingCanvas.kt:79-88,266-301`).
5. **Shared Auto-Incrementing Counter & Retroactive Updates:**
   - `currentCounterValue` and `incrementConfig` live on `ImageStackEntity` (`StackDatabase.kt:30-40`) and are shared by every `StackImage` in the stack. Switching photos only changes `selectedImageId` in `StackViewModel._internalState` (`StackViewModel.kt:170-172`).
   - `placeTagAtNormalizedPoint` reads `stack.currentCounterValue` from `uiState.value`, formats the label with `SequenceFormatter.format`, computes `nextCounter = seqValue + max(1, stepValue)`, and writes both via `StackDao.placeTagAndIncrement` (`StackViewModel.kt:307-335`, `StackDatabase.kt:219-224`).
   - Undo (`StackDao.undoLastTagInStack`) deletes the stack's newest tag by `createdAt DESC`, resets `currentCounterValue = lastTag.sequenceNumber`, and switches to that tag's photo if it is a different one (`StackDatabase.kt:198-199,226-235`, `StackViewModel.kt:337-360`).
   - `ConfigBottomSheet` edits the sequence format and visual style. When tags already exist, per-stack retroactive preferences (`ASK_ALWAYS`, `APPLY_TO_NEW_ONLY`, `APPLY_TO_ALL_EXISTING`) decide whether `RetroactiveStyleConfirmationDialog` or `RetroactiveSequenceConfirmationDialog` (with a checkbox per format variation) is shown (`StackViewModel.kt:433-661`, `StackDatabase.kt:278-341`).
6. **Persistence:**
   - Room database `stack_tagger_db`: version 2, 3 tables (`image_stacks`, `stack_images`, `tag_items`), foreign keys with `ON DELETE CASCADE` (`StackDatabase.kt:30-94,344-372`).
   - Image files live in `context.filesDir/stacks/<stackId>/` and are deleted recursively when their stack is deleted (`StackRepository.kt:284-287`).
7. **Export & Sharing:**
   - `StackExportEngine` (`StackExportEngine.kt:39-434`) draws tags onto an offscreen mutable `Bitmap` (`<= 4096px`) using the shared `TagMetricsCalculator` (`StackExportEngine.kt:216-383`):
     - **Gallery Save:** inserts JPEGs (quality 94) into `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` (`Pictures/StackTagger`, with `IS_PENDING` on API 29+) (`StackExportEngine.kt:42-82,385-416`).
     - **Share Images:** writes JPEGs to `cacheDir/exports/`, creates `FileProvider` URIs (`${packageName}.fileprovider`), and returns an `ACTION_SEND` / `ACTION_SEND_MULTIPLE` chooser (`StackExportEngine.kt:84-156`).
     - **CSV Export:** writes a 9-column UTF-8 CSV (no BOM) to `cacheDir/exports/` and shares it via `FileProvider` (`StackExportEngine.kt:158-210`).

### Layering & Separation of Concerns (Current State)
- **Cleanly separated:** `com.example.model` (`StackModels.kt`) is pure Kotlin with no Android imports. UI and export share `SequenceFormatter` and `TagMetricsCalculator`.
- **Mixed / coupled:**
  - `StackDatabase.kt` combines the Room schema, DAO SQL queries, entity-to-domain mapping and domain business logic (renumbering math, selective retroactive format rewriting) inside `@Dao` default methods (`StackDatabase.kt:219-341`).
  - `StackViewModel.kt` (779 LOC) is a single app-wide ViewModel. It extends `AndroidViewModel`, creates Room and `StackRepository` directly in `init` (`StackViewModel.kt:82-93`), owns navigation, manages 8 modal/dialog states, runs demo seeding, and calls the static `StackExportEngine` object directly (`StackViewModel.kt:705,730,750`).
  - `MainActivity.kt` combines root scaffolding, screen switching, photo picker launchers, transient stack-creation state, domain inspection (`hasSubsequent` computed during composition at `MainActivity.kt:241-243`) and all 8 dialog/sheet hosts.
  - `StackRepository.kt` mixes storage orchestration with synthetic demo generation (`StackRepository.kt:76-206`).

---

## 3. Neutral Evaluation Lenses

> **Network / Remote API / Auth Layer:** **`N/A`**. Verified: the app declares no permissions in `AndroidManifest.xml:1-37` and compiles no networking, Firebase or authentication libraries (`app/build.gradle.kts:85-144`). StackTagger is fully offline today, and the owner has confirmed it will stay offline (§4 Q1).

### 3.1 Android Lifecycle & State Integrity

**What works well:**
- Room is the single source of truth for stacks, images, tags and counter values. `StackDao.observeAllStacks()` flows reactively through `combine` + `stateIn(WhileSubscribed(5000))` (`StackViewModel.kt:95-128`) and is collected lifecycle-safely with `collectAsStateWithLifecycle()` (`MainActivity.kt:58`).
- Configuration changes keep `StackViewModel._internalState` (active stack, active image, dialog flags) as long as the process is alive.
- `BackHandler` in `StackWorkspaceScreen.kt:91` correctly returns from the workspace to Home on system back.
- The core multi-table writes (`insertStackWithImagesAndTags`, `placeTagAndIncrement`, `undoLastTagInStack`, `deleteTagWithOptionalRenumber`, `applyStyleChanges`, `applySequenceChanges`) run inside Room `@Transaction` blocks (`StackDatabase.kt:204-341`).

**Observed gaps or risks:**
- **[High] Lost updates on rapid taps and counter adjustments (`StackViewModel.kt:307-335,554-568`, `StackDatabase.kt:219-224`, `StackRepository.kt:244-247`):**
  - *Verified fact:* `placeTagAtNormalizedPoint` reads `stack.currentCounterValue` from the `uiState.value` snapshot, computes an **absolute** `nextCounter`, and launches a coroutine that writes it. `adjustCounterByStep` and `setCounterValueDirectly` likewise compute an absolute value from `uiState.value`, and `updateCounterValue` does a read-then-write outside any transaction.
  - *Risk (inferred):* Any taps that land before Room commits and `observeAllStacks()` re-emits all read the same counter. They produce duplicate sequence numbers and labels, and only one increment survives. Pressing the `+`/`-` step buttons several times quickly is enough to lose steps. The full-database reload on every write (§3.2) makes the window wider. The fix is to compute the counter inside the DAO transaction (read the current value from the database, then insert the tag and increment).
- **[Medium] Process death loses navigation, pending stack-creation inputs and gallery append targets (`MainActivity.kt:62-64,66-85,166-173`, `StackViewModel.kt:82,85,261-263,765-778`):**
  - *Verified fact:* `StackViewModel` does not use `SavedStateHandle`, and `_internalState` exists only in memory. `pendingNewStackName`, `pendingNewStackPrefix` and `pendingNewStackStart` (`MainActivity.kt:62-64`) use plain `remember`, not `rememberSaveable`.
  - *Risk:* If the OS kills the process while the system Photo Picker is open, the picker result still reaches the recreated launcher. A new stack is then created with the defaults `"Inventory"` / `"bag-"` / `1`. A gallery append is dropped silently because `uiState.value.activeStack` is `null` (`StackViewModel.kt:262`). The user also lands back on Home. (Downgraded from High: it only happens under memory pressure, and the stack can be renamed afterwards.)
- **[Medium] `clearAllTagsInStack` is not atomic and deletes tags one by one (`StackRepository.kt:274-282`):**
  - *Verified fact:* It loops `details.tags.forEach { stackDao.deleteTagById(it.id) }` and then updates `currentCounterValue`, all outside any `@Transaction`.
  - *Risk:* Cancellation or a crash partway through leaves some tags deleted and the counter not reset. Each delete also triggers its own Room invalidation, so the whole database is reloaded once per tag. A single `DELETE FROM tag_items WHERE stackId = ?` inside a transaction fixes both problems.
- **[Medium] Destructive Room migrations with schema export disabled (`StackDatabase.kt:350-352,366`):**
  - *Verified fact:* `exportSchema = false` and `.fallbackToDestructiveMigration(dropAllTables = true)`.
  - *Risk:* After the first public release, any schema version bump silently erases every user stack and tag, while the photo files stay behind in `filesDir/stacks/`. Several features the owner has requested in §4 (per-user settings, image removal, device-to-device import) are likely to need schema changes. Fix this before the first `me.azraftaohid.stacktagger` release. The new `applicationId` means a fresh install, so the version and schema baseline can be reset then.
- **[Low] Wall-clock `createdAt` decides "last" and "subsequent" tags (`StackDatabase.kt:198-202,227-235`, `StackViewModel.kt:329`, `MainActivity.kt:241`):**
  - *Verified fact:* Undo (`getLastPlacedTagInStack`), delete-with-renumber (`getTagsForStackOrdered`) and the UI's `hasSubsequent` all order tags by `System.currentTimeMillis()`.
  - *Risk:* If the user or NTP changes the device clock between placements, "last placed" and "subsequent" become wrong. (Downgraded from Medium: two taps within the same millisecond are not realistic.) A monotonic per-stack insertion counter would remove the dependency on the clock.
- **[Low] Form drafts and canvas zoom are lost on configuration change (`ConfigBottomSheet.kt:78-96`, `StackDialogs.kt:76,151-154,335-339,492-497,633-635,793-795`, `StackWorkspaceScreen.kt:93-94`, `ZoomableTaggingCanvas.kt:75-76,352`):**
  - *Verified fact:* Dialog and sheet drafts, `showQuickCounterDialog`, `showAddImageMenu`, `zoomScale` and `panOffset` use `remember`, not `rememberSaveable`. Which dialogs are open survives in the ViewModel, but rotating the screen resets in-progress edits and the canvas zoom/pan. (Downgraded from Medium: this is an inconvenience, not data loss.)
- **[Low] Zero-buffer `MutableSharedFlow` for one-off UI events (`StackViewModel.kt:86`, `MainActivity.kt:87-100`):**
  - *Verified fact:* `_events = MutableSharedFlow<UiEvent>()` has `replay = 0` and `extraBufferCapacity = 0`.
  - *Risk:* If an export or import finishes during a configuration change, while the `LaunchedEffect` is briefly unsubscribed, the `ShowSnackbar` or `LaunchShareIntent` event is dropped.
- **[Low] The demo stack is reseeded whenever the database is empty (`StackViewModel.kt:130-138`):**
  - *Verified fact:* Every `StackViewModel` initialization checks `repository.allStacks.first().isEmpty()` and recreates the sample stack, so deleting all stacks and restarting brings it back. *Settled by owner decision §4 Q4: limit demo content to debug builds.*

---

### 3.2 Performance & Resource Handling

**What works well:**
- A two-pass `inJustDecodeBounds` decode with a power-of-2 `inSampleSize` capped at `4096px` avoids decoding raw 12–48MP camera images directly into memory (`LocalImageStorage.kt:26,52-71,343-352`, `StackExportEngine.kt:40,224-240`).
- File I/O and bitmap rendering in `LocalImageStorage`, `StackExportEngine` and the `StackRepository` import, demo and delete methods run on `Dispatchers.IO`. The remaining repository methods call `suspend` DAO functions, which Room already keeps off the main thread.
- Tag dragging updates an in-memory `mutableStateMapOf` every frame and only writes to Room when the drag ends (`ZoomableTaggingCanvas.kt:79-88,267-295`).
- Canvas zoom/pan on the image uses `graphicsLayer` (`ZoomableTaggingCanvas.kt:197-203`), and `LazyColumn`/`LazyRow` use stable `key`s (`StacksHomeScreen.kt:161`, `StackWorkspaceScreen.kt:364`).

**Observed gaps or risks:**
- **[Medium] Every mutation reloads the whole database (`StackDatabase.kt:109-144,163-165`, `StackViewModel.kt:45-75,95-124`, `StacksHomeScreen.kt:334`, `StackWorkspaceScreen.kt:366`):**
  - *Verified fact:* `observeAllStacks()` loads every stack with all of its `StackImageEntity` and `TagItemEntity` rows (3 queries: Room batches each `@Relation` with `IN`). It does this after any single tag insert, drag end or counter change, then maps and sorts everything again. `StackUiState.activeStack`, `activeImage` and `activeImageTags` are computed getters that re-run `find`/`filter`/`sort` on every access. `stack.tagsForImage(img.id)` (a filter plus sort over all of the stack's tags) runs for every thumbnail on each recomposition (`StacksHomeScreen.kt:334`, `StackWorkspaceScreen.kt:366`).
  - *Risk:* The cost grows with the total size of the database, not with the size of the change. It also widens the race window in §3.1. (Downgraded from High: for realistic data sizes of tens of stacks and hundreds of tags it costs milliseconds, so it matters for scalability rather than being a current defect.) Fix: observe the stack list as summaries, and the active stack on its own.
- **[Medium] Peak bitmap memory, uncaught `OutOfMemoryError`, and three stream opens during gallery import (`LocalImageStorage.kt:26,44-83,94,354-377`):**
  - *Verified fact:* With `MAX_IMPORT_DIMENSION = 4096` and `ARGB_8888`, one decoded bitmap can take about 48 MB (a 4000×3000 photo) and up to 67 MB (4096²). For EXIF-rotated photos, `applyExifMatrix` allocates a second full-size bitmap before `rawBitmap` is released, so peak memory is about 100 MB or more. The OOM fallback inside `applyExifMatrix` (`LocalImageStorage.kt:374-376`) silently leaves the image unrotated. An OOM during the main `decodeStream` (`LocalImageStorage.kt:69-71`) is **not** caught, because `catch (e: Exception)` at line 94 does not catch `Error`. It propagates out of `viewModelScope.launch` and **crashes the app**. `openInputStream(sourceUri)` is called 3 times (`LocalImageStorage.kt:44,53,69`).
  - *Risk:* Crashes on memory-constrained devices with large photos. The owner has accepted a lower default cap, configurable in settings (§4 Q7). Lowering it to 2560–3072px roughly halves peak memory.
- **[Low] Pinch-zoom recomposes and re-measures every badge (`ZoomableTaggingCanvas.kt:210-236`, `TagBadgeComposable.kt:38-72,87-96`):**
  - *Verified fact:* `zoomScale` and `panOffset` are read during composition (`ZoomableTaggingCanvas.kt:210,235-236`), so each pinch or pan frame recomposes every tag. While the zoom is between 1x and about 2.83x, `badgeZoomMultiplier` changes `effectiveStyle` on every frame. That invalidates the `remember` keys in both `rememberMeasuredTagDimensions` (`TagBadgeComposable.kt:47`) and `TagBadgeVisual` (`TagBadgeComposable.kt:87`), so each label is text-measured twice per frame. Past the clamp, the measurements stay cached. Fix: measure once, and move the offset into a `Modifier.offset { }` lambda or `graphicsLayer`, where zoom and pan are read in the layout or draw phase.
  - *Note:* the `for (tag in tags)` loop (`ZoomableTaggingCanvas.kt:212`) has no `key(tag.id)`. Its `remember` calls are keyed by value and its `pointerInput`s by `tag.id`, so slots cannot be misattributed. Wrapping each iteration in `key(tag.id)` only avoids unnecessary resets when a middle tag is deleted.
- **[Low] Adding a sample angle leaves 2 unused demo JPEGs on disk (`StackRepository.kt:194-206`):**
  - *Verified fact:* `appendDemoImage` calls `LocalImageStorage.generateDemoStackImages`, which writes **3** 1440×1080 JPEGs to `filesDir/stacks/<stackId>/`. It inserts only 1 of them into Room and never deletes the other 2. They are removed when the stack is deleted. (Downgraded from Medium: the leak is limited to the stack's directory, and the feature is moving to debug builds only, §4 Q4.)
- **[Low] Large raster drawables with no density qualifier (`res/drawable/img_hero_stacktagger.jpg`, `res/drawable/img_launcher_icon.jpg`, `StacksHomeScreen.kt:194`, `res/drawable/ic_launcher_foreground.xml:6`):**
  - *Verified fact:* `img_hero_stacktagger.jpg` (1376×768, 913 KB) and `img_launcher_icon.jpg` (1024×1024, 346 KB) sit in `drawable/`, which Android treats as mdpi. `painterResource` decodes the hero image with density scaling, to about 4128×2304 (~38 MB) on an xxhdpi screen, only to show it in a 160dp-tall box. Once demo seeding is debug-only (§4 Q4), this empty-state card becomes every user's first screen. Move the images to `drawable-nodpi/` or resize them and convert to WebP.

---

### 3.3 Security, Privacy & Platform Compliance

**What works well:**
- **No declared permissions:** `AndroidManifest.xml:1-37` declares no `INTERNET`, storage, camera or location permission, so the OS enforces the offline-only boundary.
- **Photo Picker compliance:** uses `ActivityResultContracts.PickMultipleVisualMedia()` (`MainActivity.kt:67,80`), avoiding `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`.
- **Scoped MediaStore write on API 29+:** uses `MediaStore.Images.Media.EXTERNAL_CONTENT_URI`, `RELATIVE_PATH = Pictures/StackTagger` and `IS_PENDING` (`StackExportEngine.kt:394-397,406-410`).
- **EXIF metadata stripped on import:** re-encoding with `Bitmap.compress` (`LocalImageStorage.kt:75`) produces new JPEGs without the source EXIF, so stored and exported copies carry no GPS coordinates or camera metadata. *The owner wants this to become a user setting (§4 Q6).*
- **Minimal exported surface:** only `.MainActivity` is `android:exported="true"` (`MAIN`/`LAUNCHER`). `FileProvider` is `android:exported="false"` with `grantUriPermissions="true"` (`AndroidManifest.xml:14-34`).
- **No hardcoded secrets:** `.env` and `debug.keystore` are gitignored (`.gitignore:17-18`), and `GEMINI_API_KEY` in `.env.example:7` is commented out.
- **Share intents grant correctly:** `Intent.createChooser` wrapping an `ACTION_SEND`/`ACTION_SEND_MULTIPLE` with `FLAG_GRANT_READ_URI_PERMISSION` (`StackExportEngine.kt:132-151,195-205`) is the standard pattern. The framework's `migrateExtraStreamToClipData()` moves `EXTRA_STREAM` into `ClipData` on the inner intent when it starts, and the chooser launches the target as the caller.

**Observed gaps or risks:**
- **[Medium] Release builds are not shrunk (`app/build.gradle.kts:44-47,95`):**
  - *Verified fact:* `release` has `isMinifyEnabled = false` and `isShrinkResources` unset, and the app includes `material-icons-extended` (`app/build.gradle.kts:95`).
  - *Risk:* Release APKs/AABs ship every class in `material-icons-extended` (thousands of icon classes) and all unused library code, which inflates download and install size. (Downgraded from High and reframed: for an offline app with no secrets, obfuscation is not a meaningful security control. The real cost is size and startup time.) An empty `proguard-rules.pro` is not a gap in itself: Room, Compose, Coil and Coroutines ship consumer keep rules. Enable `isMinifyEnabled` and `isShrinkResources`, then smoke-test the release build.
- **[Medium] Absolute file paths are stored in the database (`LocalImageStorage.kt:88,153`; read at `ZoomableTaggingCanvas.kt:192`, `StackExportEngine.kt:221`, `StacksHomeScreen.kt:343`, `StackWorkspaceScreen.kt:388`):**
  - *Verified fact:* `StackImageEntity.imageUri` stores `destFile.absolutePath` (for example `/data/user/0/<applicationId>/files/stacks/...`).
  - *Risk:* The paths are tied to the package name, the Android user/profile and the storage volume. After the planned `applicationId` change (§4 Q3), a restore into a work profile or secondary user, or the device-to-device export/import the owner plans (§4 Q5), every stored image reference breaks. Store a path relative to `filesDir`, and resolve it when reading.
- **[Medium] Auto Backup is enabled with empty rules (`AndroidManifest.xml:6-8`, `res/xml/backup_rules.xml:8-13`, `res/xml/data_extraction_rules.xml:6-19`):**
  - *Verified fact:* `android:allowBackup="true"`, and both rule files are unmodified templates, so the database and `filesDir/stacks/` photos are included.
  - *Risk:* Photos of possibly sensitive workplace or inventory scenes go to the user's Google Drive backup. When app data exceeds the 25 MB cloud-backup quota, the backup fails entirely, so cloud backup is unreliable for photo-heavy users. Device-to-device transfer has no such cap. *Settled by owner decision §4 Q5: set `allowBackup="false"` and replace the template rule files. The planned in-app transfer feature replaces backup.*
- **[Low] Formula injection and incomplete escaping in CSV export (`StackExportEngine.kt:169-186,427-433`):**
  - *Verified fact:* `escapeCsv` checks for `,`, `"` and `\n` but not `\r`. It does not neutralize a leading `=`, `+`, `-`, `@` or tab in the user-controlled `stack.name`, `tag.label` and `img.title`.
  - *Risk:* If an exported CSV is opened in Excel or Google Sheets, a label that starts with `=` (for example) is evaluated as a formula. (Downgraded from Medium: the cells hold the user's own data, typed on their own device. It matters only if a CSV is passed to someone else.) The owner has confirmed injection protection is wanted (§4 Q9).
- **[Low] FileProvider exposes more paths than it needs (`res/xml/file_paths.xml:4`):**
  - *Verified fact:* `<files-path name="stacks" path="stacks/" />` is declared, but `StackExportEngine` only shares from `cacheDir/exports/`. No code grants a `stacks/` URI.
  - *Risk:* There is no current exposure, because a non-exported `FileProvider` serves only URIs that have been explicitly granted. Remove the entry to keep the attack surface minimal. (Downgraded from Medium. The original "missing `ClipData`" part of this finding was a false positive; see §5.)
- **[Low] Raw exception messages are shown to users (`LocalImageStorage.kt:95`, `StackExportEngine.kt:79-80,153-154,207-208`):**
  - *Verified fact:* Caught exceptions are printed with `printStackTrace()`, and `e.localizedMessage` is shown in a snackbar. One example: the `SecurityException` from a MediaStore insert on API ≤ 28.
  - *Risk:* This is a UX problem rather than a security one. Users see technical, unlocalized messages that can include internal paths. Map errors to fixed user-facing strings, and log with `Log` instead.
- **[Action, no severity] Gallery export fails on Android 7–9 (API 24–28) (`app/build.gradle.kts:17`, `StackExportEngine.kt:385-416`):**
  - *Verified fact:* `minSdk = 24`, but the manifest does not declare `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion="28"`). On those versions `resolver.insert(...)` throws `SecurityException`, which the outer `catch` turns into an error snackbar (not a crash).
  - *Settled by owner decision §4 Q2:* raising `minSdk` to 29 removes the problem. The `Build.VERSION.SDK_INT >= Q` branches (`StackExportEngine.kt:394,406`) then become unconditional.
- **[Action, no severity] Placeholder package identity and unused Google/Secrets plugins (`app/build.gradle.kts:7-8,12,16,25-26,48-49,53-54,75-81`, `build.gradle.kts:6-7`, `metadata.json:5`, `.env.example`):**
  - *Verified fact:* `namespace = "com.example"`, `applicationId = "com.aistudio.stacktagger.xqmvrk"`, the AI Studio "do not remove" signing comments, and the active `secrets` and `google-services` plugins all remain, although nothing uses network, Firebase or Gemini.
  - *Settled by owner decisions §4 Q1 and Q3:* remove both plugins, their configuration blocks and `.env.example`. Delete the `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` entry. Set `applicationId = "me.azraftaohid.stacktagger"` and a matching `namespace`. Use your own signing setup. The FileProvider authority follows automatically through `${applicationId}` (`AndroidManifest.xml:28`) and `context.packageName` (`StackExportEngine.kt:122,191`).

---

### 3.4 Code Quality & Maintainability

**What works well:**
- `StackModels.kt` (`app/src/main/java/com/example/model/StackModels.kt:1-204`) is clean, idiomatic Kotlin with no framework dependencies. It holds the shared WYSIWYG metrics (`TagMetricsCalculator`) and the formatting logic (`SequenceFormatter`).
- The Material 3 design system (`Theme.kt`, `Color.kt`, `Type.kt`) is used consistently and supports light and dark modes.
- Several tricky UX cases are handled carefully: pinch-vs-tap disambiguation (`ZoomableTaggingCanvas.kt:109-188`), selective retroactive format updates (`StackDialogs.kt:145-284`), and consistent `Modifier.testTag(...)` instrumentation across screens and dialogs.
- The Room schema is well indexed, with proper foreign-key `CASCADE` relationships (`StackDatabase.kt:30-94`).

**Observed gaps or risks:**
- **[High] Very little test coverage (~3.4% test/source LOC), and the architecture resists testing (`StackViewModel.kt:82-93`, `app/src/test/...`):**
  - *Verified fact:* There are only 5 JVM/Robolectric tests and 1 boilerplate instrumented test. `StackViewModel`, `StackRepository`, `LocalImageStorage`, `StackExportEngine` and all Compose UI have no tests. The existing renumber test uses a uniform `stepValue = 1`, so it misses the mixed-step bug below. `StackViewModel` extends `AndroidViewModel`, calls `StackDatabase.getInstance(application)` directly in `init`, and uses the singleton objects `StackExportEngine` and `LocalImageStorage`. Isolated unit tests with fakes are therefore impractical without constructor injection; only Robolectric tests against the real singleton database are possible today.
- **[Medium] Oversized classes and domain logic in the DAO (`StackViewModel.kt` 779 LOC, `StackDialogs.kt` 879 LOC, `StackDatabase.kt:219-341`, `MainActivity.kt:241-243`):**
  - *Verified fact:* All app state, navigation, CRUD and export live in one 779-LOC ViewModel. Eight dialogs and sheets live in one 879-LOC file. Sequence renumbering and the retroactive variation rules are written directly as Room `@Dao` default methods. (Downgraded from High: the size is manageable for an app of this scope. Moving the domain rules out of the DAO matters most, because that is where the renumber bug below lives and where it is hardest to test.)
- **[Medium] Verified logic bugs:**
  - **Device-locale-dependent CSV and labels (`StackExportEngine.kt:183-184`, `StackModels.kt:127-128`):** `String.format("%.4f", tag.normalizedX)` does not pass `Locale.ROOT`. On any device set to a comma-decimal locale (`de_DE`, `fr_FR`, …), coordinates are written as `0,2500` without quotes, which splits every CSV row into extra columns. `String.format("%02d"/"%03d", ...)` in `SequenceFormatter` also uses the device locale, so on devices that use non-ASCII digits (for example Arabic-Indic), **stored labels** contain those digits. The owner's decision not to localize the app (§4 Q10) does not prevent this: the device locale, not the app's supported locales, controls formatting.
  - **Wrong renumbering when the step changed mid-stack (`StackDatabase.kt:251-275`):** delete-with-renumber subtracts **each later tag's own** `stepValue`, but should subtract the deleted tag's step. Example: tags `1,2,3` are placed with step 1, then step changes to 5 and tags `4,9` are placed (counter 14). Deleting tag `3` with renumber gives `1,2,0,4` (`4-5` is clamped to 0) and counter 13. The correct result is `1,2,3,8`.
  - **Import results are misreported (`StackRepository.kt:44-56`, `StackViewModel.kt:226,290-292`):** If every picked photo fails to decode, `createStackFromGallery` silently uses generated demo warehouse photos instead, and the snackbar claims the user's photos were imported. On partial failure, the snackbar reports `uris.size`, not the number actually imported. When every photo fails during an append to an existing stack, there is no feedback at all.
  - **Stack deletion has no confirmation (`StacksHomeScreen.kt:313-325`, `StackViewModel.kt:250-259`):** a single tap on a card's trash icon immediately deletes the database rows and recursively deletes the stack's photos. There is no undo.
- **[Low] Alphabetic counters 0 and 1 produce the same label (`StackModels.kt:124-133`, `StackViewModel.kt:557,566`):** The counter can go down to `0`, but `ALPHABETIC_UPPER`/`LOWER` clamps with `max(1, safeVal)`, so counters `0` and `1` both produce `"A"` / `"a"`.
- **[Low] `REPLACE` conflict strategy on parent rows is a latent cascade-delete hazard (`StackDatabase.kt:171-172,180-181`):** `insertStack` and `insertImages` use `OnConflictStrategy.REPLACE`. In SQLite this deletes and re-inserts the row, which fires `ON DELETE CASCADE` and **deletes all of that stack's or image's tags**. Today these methods are only called with fresh UUIDs, so nothing breaks. The planned import feature (§4 Q5) must use `@Upsert` or `IGNORE` + `@Update` instead.
- **[Low] MediaStore save can report success when nothing was written (`StackExportEngine.kt:402-411`):** If `openOutputStream(uri)` returns `null`, or `compress` returns `false`, the function still returns `true`. The save is counted, and on API 29+ an `IS_PENDING=1` row is left behind.
- **[Low] CSV has no UTF-8 BOM (`StackExportEngine.kt:188`):** Excel on Windows assumes the system ANSI code page for a BOM-less CSV, so non-ASCII text is garbled, for example the `•` in the default demo names and titles (`StackViewModel.kt:134`, `LocalImageStorage.kt:112,120,128`). Prefix `﻿`, or document Excel's import path.
- **[Low] Badge drawing geometry is duplicated (`TagBadgeComposable.kt:98-224` vs. `StackExportEngine.kt:266-383`):**
  - *Verified fact:* `TagMetricsCalculator` is shared, but badge sizing, shape geometry, the pin-tip path and the outline stroke (`* 2.4f`) are written twice: once for the Compose `Canvas` and once for `android.graphics.Canvas`. One visible difference: only the export draws a drop shadow (`StackExportEngine.kt:328`). (Downgraded from Medium. The alpha-floor differences the earlier draft cited, `0.1f` vs `0f`, never take effect, because the opacity slider limits alpha to `0.2..1.0`, `ConfigBottomSheet.kt:447`.)
- **[Low] Dead code, template leftovers and hardcoded strings:**
  - *Verified fact:* The parameter `activeImageTitle` of `ExportBottomSheet` is unused (`StackDialogs.kt:691`). `MyApplicationTheme` is unused (`Theme.kt:81-86`). `DemoSceneSpec.itemCount` is unused (`LocalImageStorage.kt:116,124,132,168`). The template colors in `res/values/colors.xml` are unused. `Theme.MyApplication` (`themes.xml:4`) **is used** by the manifest, so it is a naming leftover to rename, not dead code. `runCatching { context.startActivity(...) }` fails silently, with no user feedback (`MainActivity.kt:94-96`). Most UI text is hardcoded in Kotlin rather than `res/values/strings.xml`; with English-only confirmed (§4 Q10), that is a consistency issue, not a blocker.

---

## 4. Unknowns & Questions for the Owner

The following product and release constraints cannot be determined from the code alone and should be settled before major refactoring:

1. **Offline-only guarantee vs. future cloud/AI features:** `metadata.json:5` lists `"MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API"`, and `app/build.gradle.kts` keeps commented-out Firebase/Gemini/Retrofit dependencies plus the active `secrets` and `google-services` plugins. Will StackTagger stay strictly offline (so those plugins and template entries should be removed), or is AI-assisted tagging or cloud sync planned? Answer: Remain strictly offline for the foreseeable future.
2. **Minimum supported Android version (`minSdk`):** `minSdk` is currently `24` (`app/build.gradle.kts:17`), where MediaStore gallery writes need the `WRITE_EXTERNAL_STORAGE` runtime permission. Should `minSdk` be raised to `29` (Android 10, which simplifies scoped storage and drops legacy permissions), or must Android 7–9 be supported with a proper permission flow? Answer: Raise to `29`.
3. **Production package ID & signing workflow:** `app/build.gradle.kts:25-26,48-49` has comments saying not to remove the AI Studio signing configs, `applicationId` is `"com.aistudio.stacktagger.xqmvrk"`, and `namespace` is `"com.example"`. Will the app stay in an AI Studio build pipeline, or move to Google Play / independent release with its own reverse-DNS `applicationId`? Answer: Migrating to independent release with `applicationId` equals `me.azraftaohid.stacktagger`.
4. **Demo stack lifecycle & sample content in production:** Should the synthetic warehouse demo stack stay a user-facing feature in production? If so, should it seed only once on a true first install (via a persisted flag) rather than whenever the user deletes all stacks? Or should it be limited to debug/onboarding? Answer: Gated to debug only.
5. **Cloud backup & photo privacy policy:** Users may tag sensitive workplace, warehouse or personal photos. Should Android Auto Backup (`allowBackup`) be disabled or strictly restricted, or is cloud backup / device-to-device transfer expected? Answer: Disable Android Auto Backup. Future release is expected to have device-to-device transfer (full and settings-only export and import).
6. **EXIF metadata on export:** Import currently re-encodes JPEGs and strips all source EXIF metadata (GPS, capture time, camera info). Is stripping EXIF desirable for privacy, or do field/audit workflows need capture timestamps or GPS preserved on exported photos or in the CSV? Answer: Allow user to choose in settings whether to strip EXIF or preserve all metadata.
7. **Image resolution & quality budget:** Import and export currently cap images at `4096px` JPEG (quality 92/94). Is 4K resolution a hard requirement for inspecting small items, or is a lower cap (e.g., `2560px`–`3072px` on memory-constrained devices) acceptable to remove the OOM risk? Answer: Lower cap is acceptable by default. However, allow user to choose this on settings.
8. **Stack image management scope:** Do users need to delete, reorder or capture photos with the camera inside a stack, or are gallery multi-select and append enough? Answer: Gallery multi-select + append is sufficient. However, allow users to remove items from stack when inside a stack.
9. **Export format requirements:** Beyond JPEG + 9-column CSV, are other formats expected (e.g., a ZIP bundle of annotated images + CSV, a PDF report, or lossless PNG)? And should CSV numbers strictly use `Locale.ROOT` (`.` decimals) with spreadsheet formula-injection protection? Answer: Future release to allow ZIP bundle of annotated images + CSV exports. And, yes however, in the future depending on how much "." matters for this app, user may be prompted for which nemric/decimal format to use.
10. **Internationalization (i18n):** Should StackTagger support non-English locales? That would require moving hardcoded Kotlin UI strings to `strings.xml` and deciding whether padded numeric tags like `01` must always use ASCII digits via `Locale.ROOT`. Answer: No non-English locales for now. *(Verifier note: the device locale still affects number formatting. See the locale bug in §3.4.)*

---

## 5. Verification Log

The verification pass re-read every cited file and line. Line references in the original draft were accurate unless noted below.

### 5.1 Removed: false positives
| Original finding | Why it was removed |
|---|---|
| §3.3 "Missing `ClipData` on share chooser breaks URI permission forwarding / Android 10+ previews" | `Instrumentation.execStartActivity` calls `Intent.migrateExtraStreamToClipData()`. For `ACTION_CHOOSER` this migrates the wrapped `ACTION_SEND`/`SEND_MULTIPLE` `EXTRA_STREAM` into `ClipData` with the grant flags, and the chooser starts the target as the caller. The sharesheet takes image previews from that stream. The code's pattern is the documented standard one. |
| §3.4 "Swallowing `CancellationException`" (`LocalImageStorage.kt:94-97`, `StackExportEngine.kt:78,152,206`) | None of those `try` blocks contains a suspension point (all of the work is blocking I/O and bitmap calls), so a `CancellationException` can never be thrown inside them. |
| §3.2 "Nullable `Bitmap.copy` → NPE at `Canvas(mutableBitmap)`" (`StackExportEngine.kt:244-249`) | `decodeFile` is called with `inMutable = true` and `ARGB_8888`, so the `copy` branch is effectively dead. Any exception would be caught by the caller's `catch (e: Exception)` and shown as an error snackbar, not a crash. |
| §3.2 "Cache cleanup asymmetry" (exports dir wiped on share, CSV never pruned) | `cacheDir` is managed by the system, and the CSV is overwritten under a stable name for each stack. There is no user-visible effect. |
| §2 "`StackRepository` omits `withContext(Dispatchers.IO)` on several DAO-backed methods" | Room `suspend` DAO functions are already main-safe. The loop in `clearAllTagsInStack` suspends on each call. Its real problem (no atomicity) is kept in §3.1. |
| §3.4 "`Theme.MyApplication` (`themes.xml:4`) is unused" | It is referenced by `AndroidManifest.xml:13,18`. It is kept as a naming leftover only. |

### 5.2 Removed or trimmed: over-engineering / nitpicks
- §3.2: removed "bitmaps are not recycled in a `finally` block". Since API 26, bitmap pixel memory is freed by `NativeAllocationRegistry` when the bitmap is collected, so `recycle()` is only advisory and the uncaught-OOM crash is the real risk. Also removed "new `Path()` per draw for `PIN_MARKER`" (draw lambdas run only on invalidation) and "new `SimpleDateFormat` per recomposition" (negligible).
- §3.2: removed "Remote/cloud providers may re-download across 3 stream opens". Photo Picker URIs are backed by a local cache. The triple open remains as a fact only.
- §3.3: removed "an empty `proguard-rules.pro` is a gap". All current dependencies ship consumer keep rules.

### 5.3 Severity and content corrections
| Finding | Was | Now | Reason |
|---|---|---|---|
| Process death loses state | High | Medium | Only happens under memory pressure; the stack can be renamed afterwards. |
| `createdAt` ordering | Medium | Low | Same-millisecond taps are not realistic; only clock changes matter. |
| Transient UI state on rotation | Medium | Low | Inconvenience, not data loss. |
| Full-DB reload per mutation | High | Medium | Milliseconds at realistic sizes; a scalability concern. Also corrected: Room batches `@Relation`s, so this is 3 queries, not N+1. |
| Canvas recomposition | Medium | Low | Labels are measured twice *per frame only while zooming between 1x and 2.83x*; otherwise cached. The `key()` concern is hygiene, not misattribution. |
| Orphaned demo JPEGs | Medium | Low | Limited to the stack's directory; the feature becomes debug-only. |
| Release build hardening | High | Medium | Reframed from security to size/performance. |
| Auto Backup | Medium | Medium | Corrected the 25 MB claim: over quota, the backup fails; it does not produce a partial restore. |
| FileProvider / ClipData | Medium | Low | The `ClipData` part was a false positive; the broad path is hygiene only. |
| CSV formula injection | Medium | Low | The cells hold the user's own data, typed on their own device. |
| Gallery export API 24–28 | High | Action | Settled by `minSdk 29` (§4 Q2). Corrected: the `SecurityException` is caught and shown as a snackbar, not a crash. |
| Placeholder identity / plugins | Medium | Action | Settled by §4 Q1/Q3. |
| `printStackTrace` / raw messages | Low (security) | Low (UX) | Users see only their own on-device paths. |
| God classes | High | Medium | Size is manageable; logic in the DAO is the part that matters. |
| Duplicated badge geometry | Medium | Low | Dropped the alpha-floor claim; the slider limits alpha to `≥ 0.2`. |
| Alphabetic 0/1 collision | Medium (grouped) | Low | Cosmetic edge case. |
| Test coverage | High | High | Wording: "impossible" → "impractical without constructor injection". Noted that the renumber test uses only uniform steps. |
| Race on rapid taps | High | High | Confirmed. Widened to include `setCounterValueDirectly`/`updateCounterValue`, and noted the fix belongs in the DAO transaction. |
| Locale-dependent formatting | Medium | Medium | Strengthened: affected by the device locale regardless of the §4 Q10 decision; `%02d` can write non-ASCII digits into stored labels. |
| Mixed-step renumber | Medium | Medium | Confirmed with a worked example. |
| Silent demo fallback | Medium | Medium | Extended with partial-failure miscounts and the silent append failure. |
| Section 1 details | — | — | `build.gradle.kts:94-99` → `94-95`. Added `jvmargs`, `workers.max` and `isIncludeAndroidResources`. |

### 5.4 Added: findings the original audit missed
1. **[Medium] Uncaught `OutOfMemoryError` during import crashes the app** (§3.2): `catch (e: Exception)` at `LocalImageStorage.kt:94` does not catch `Error`.
2. **[Medium] Absolute file paths stored in the database** (§3.3): breaks restore, profile moves and the planned device-to-device transfer.
3. **[Low] Large raster drawables with no density qualifier** (§3.2): the hero image is decoded to ~38 MB on xxhdpi screens.
4. **[Low] `REPLACE` on parent rows can cascade-delete tags** (§3.4): a latent trap for the planned import feature.
5. **[Low] MediaStore save reports success when nothing was written** (§3.4).
6. **[Low] CSV has no UTF-8 BOM** (§3.4): the `•` in demo names is garbled in Excel.
7. **[Medium, merged into an existing finding] Import miscounts and silent append failure** (§3.4).
