# AGENTS.md — StackTagger

## 1. App & reference docs
- StackTagger is a single-module (`:app`), offline-only Android app: Kotlin 2.2.10, Jetpack Compose + Material 3, Room 2.7.0, Coil 2.7.0, coroutines/Flow. AGP 9.1.1, Gradle 9.3.1, JDK 21, `compileSdk 36.1`.
- Core invariant: each stack has **one** auto-incrementing counter shared by every photo in it. Switching photos never resets or forks the counter. The database, not UI state, is the authority on its value.
- Read on demand, do not duplicate here: `docs/TARGET_BLUEPRINT.md` (target architecture, the source of every rule below), `docs/MIGRATION.md` (phased refactor, complete; its "Executor protocol" section is binding for any item you are assigned), `docs/AUDIT_REPORT.md` (findings that justify the rules).

## 2. Build & verify
Verified 2026-12-09, JDK 21. Two gates.

Commit gate, mandatory before every commit (`--continue` allowed, so one run reports every failing check):
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug
```

Full gate (= the phase Exit Gate in `docs/MIGRATION.md`; adds R8 and lint-vital through `assembleRelease`):
```bash
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease
```
Run the full gate instead of the commit gate when a commit touches build scripts, `gradle.properties`, the version catalog, dependencies, the manifest, `proguard-rules.pro`, Room entities/DAOs/database, reflection, or resources; and at the end of every phase.

Fast loop while iterating (no separate compile step before the commit gate; it compiles anyway):
```bash
./gradlew spotlessApply compileDebugUnitTestKotlin
./gradlew testDebugUnitTest --tests '<fully.qualified.Class>'
```

Notes:
- JDK: `~/.bashrc` exports `JAVA_HOME=~/.jdks/jbr-21.0.11` and `ANDROID_HOME=~/Android/Sdk` before its interactive guard, and `org.gradle.java.home` in `~/.gradle/gradle.properties` pins the daemon to that JDK, so every invocation reuses one daemon. If `./gradlew` reports `JAVA_HOME is not set`, export both variables in that shell.
- Run `detekt`, never `detektMain`/`detektDebug` (AGP 9 creates no variant tasks).
- ktlint runs only through Spotless; there is no `ktlintCheck` task.
- Release builds are unsigned unless `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` are set.
- Ignore the KSP `AWT-EventQueue` stack trace during compilation; it is harmless noise.

Gate debt: none. Lint disables no rule as debt, and there is no Detekt baseline.

Rules:
- Before every commit, run the commit gate (or the full gate when the commit touches a file class listed above); while iterating, use the fast-loop commands.
- Every behavior change ships with a test in the runner `TARGET_BLUEPRINT.md` §4.7 assigns (JVM for `domain`, JVM + fakes for ViewModels, Robolectric for `data`).
- Never weaken a gate to get green: no new `@Suppress`, lint `disable`, detekt baseline entry, or `@Ignore` without approval.

Device testing (ADB emulators):
- Available emulators (use ONLY devices from this list; do not use any other emulator):
  - `127.0.0.1:5556` — Android 11 (Redroid)
  - `127.0.0.1:5557` — Android 10 (Redroid)
  - `nexus-1:5515` — Android 15 (Redroid)
  - `atlas-1:5555` — Android 17 (official Android Emulator; on-demand — prompt the user to start it if testing requires this device)

## 3. Target architecture & boundaries
Root package: `me.azraftaohid.stacktagger` (`<pkg>`), sources under `app/src/main/java/`.

```text
<pkg>/StackTaggerApp.kt, AppContainer.kt, MainActivity.kt   # wiring only
<pkg>/domain/model/   domain/logic/   StackRepository, StackExporter, SettingsRepository (interfaces)
<pkg>/data/db/  data/files/ImageFileStore  data/export/{AndroidStackExporter,TagBitmapRenderer}
<pkg>/data/settings/DataStoreSettingsRepository  data/RoomStackRepository
<pkg>/data/demo/DemoContent.kt   # ONLY in app/src/debug/java and app/src/release/java
<pkg>/ui/navigation/  ui/components/  ui/home/  ui/workspace/  ui/settings/  ui/theme/
```

Import rules (enforced by `ArchitectureBoundaryTest`; keep both in sync):
| Package | MAY import | MUST NOT import |
|---|---|---|
| `<pkg>.domain.**` | `kotlin.*`, `kotlinx.coroutines.flow.*`, `java.util.*`, `<pkg>.domain.*` | everything else, incl. `android.*`, `androidx.*`, `java.io.*`, `<pkg>.data.*`, `<pkg>.ui.*` |
| `<pkg>.data.**` (incl. `src/debug`, `src/release`) | `<pkg>.domain.*`, `<pkg>.data.*`, `<pkg>.BuildConfig`, `<pkg>.R`, `android.*`, `androidx.room.*`, `androidx.sqlite.*`, `androidx.datastore.*`, `androidx.exifinterface.*`, `androidx.core.*`, `kotlin.*`, `kotlinx.coroutines.*`, `java.*` | `<pkg>.ui.*`, `androidx.compose.*`, `androidx.lifecycle.*`, `androidx.navigation.*`, `coil.*` |
| `<pkg>.ui.**` | `<pkg>.domain.*`, `<pkg>.ui.*`, `<pkg>.R`, `androidx.compose.*`, `androidx.activity.*`, `androidx.lifecycle.*`, `androidx.navigation.*`, `coil.*`, `android.net.Uri`, `android.content.{Context,Intent,ActivityNotFoundException}`, `kotlin.*`, `kotlinx.coroutines.*`, `java.io.File`, `java.util.*` | `<pkg>.data.*`, `androidx.room.*`, `androidx.datastore.*`, `android.graphics.BitmapFactory`, `android.provider.MediaStore` |
| Root `<pkg>.*` files | anything | business logic (no SQL, bitmap work or formatting rules) |

Structure:
- Manual constructor injection through one `AppContainer` built by `StackTaggerApp`. No Hilt, Koin or Dagger.
- Interfaces exist only for `StackRepository`, `StackExporter`, `SettingsRepository`, `AppBackupManager`. Do not add interfaces, use-case classes, `Clock` or `DispatcherProvider` abstractions.
- Pure rules live in stateless objects in `domain/logic` (`SequenceFormatter`, `TagMetricsCalculator`, `TagRenumbering`, `CsvReportFormatter`).
- Navigation Compose 2.8.9 with string routes only: `home`, `workspace/{stackId}`, `settings`. No type-safe routes (no serialization plugin).
- One ViewModel per destination: `StacksHomeViewModel`, `WorkspaceViewModel`, `SettingsViewModel`. No app-wide ViewModel.
- Kotlin language features newer than 2.0 are forbidden (guard conditions in `when`, multi-dollar interpolation, non-local `break`/`continue`); Detekt 1.23.8 cannot parse them.

State:
- ViewModels MUST NOT extend `AndroidViewModel` or hold a `Context`. Build them with `viewModelFactory { initializer { … createSavedStateHandle() … } }`.
- Room is the single source of truth. ViewModels expose `StateFlow` via `stateIn(WhileSubscribed(5000))`; UI collects with `collectAsStateWithLifecycle()`.
- `SavedStateHandle` MUST hold: the `stackId` route arg, `selectedImageId` (Workspace), and the new-stack draft `name`/`prefix`/`startValue` (Home). They must survive Photo Picker + process death.
- Dialog/sheet drafts and canvas `zoomScale`/`panOffset` use `rememberSaveable`.
- One-off events: `Channel<UiEvent>(Channel.BUFFERED).receiveAsFlow()`, collected in `repeatOnLifecycle(STARTED)`. Never `MutableSharedFlow()` with zero buffer.
- Home observes `StackSummary` aggregate rows; Workspace observes only `observeStack(stackId)`. Never compute per-image tag counts inside thumbnail composables.

Counter & persistence:
- Placement, counter adjust/set, undo, tag deletion (including delete-all-matching), clear and image removal are each ONE DAO `@Transaction` that reads the current counter from the database. ViewModels MUST NOT pass absolute counter values or tag ID lists computed from UI state.
- Order "last" (undo) and per-photo tag display by per-stack `placementOrder` (`COALESCE(MAX)+1` in the placement transaction), never by `createdAt`.
- Duplicate tag identity and renumbering are scoped per `SequenceFormatVariation` (`prefix`, `suffix`, `strategy`) and ordered by `sequenceNumber`, not `placementOrder`. Two non-custom tags represent the same item when their `sequenceNumber` and `formatVariation` match; custom-labeled tags (`isCustomLabel`) never match as duplicates and do not block a numbered slot from vacating.
- Renumbering shifts surviving tags in the same `formatVariation` with a higher `sequenceNumber` by the sum of steps of **vacated** sequence numbers strictly below them (a number is vacated only when no surviving non-custom tag in that `formatVariation` keeps it). Custom labels keep their text while their `sequenceNumber` shifts. Neither tag numbers nor the counter go below `startValue` (or `1` for alphabetic strategies), and a downward shift never increases a tag's number. The counter shifts only for vacated slots in the stack's current `formatVariation` strictly below `currentCounterValue`.
- Only `data/db` declares entities/DAOs. `exportSchema = true` with schemas committed in `app/schemas/` (Room Gradle plugin). Never `fallbackToDestructiveMigration`. Never `OnConflictStrategy.REPLACE`; use `@Upsert` or `@Insert` + `@Update`.
- After schema v1 ships, every version bump ships a `Migration` and a `MigrationTestHelper` test.

Threading, storage & images:
- Blocking I/O classes take `ioDispatcher: CoroutineDispatcher = Dispatchers.IO` as a constructor param. Room `suspend` DAO calls need no `withContext`.
- Only `data/files/ImageFileStore` creates or deletes files under `filesDir/stacks/`, and only it resolves stored paths. The DB stores `relativePath` (`stacks/<stackId>/<file>.jpg`); the UI reads the resolved `File` (via Coil) but never builds one from a `relativePath`. Never persist an absolute path.
- Import cap: `AppSettings.maxImportDimension` (default 3072; options 2048/3072/4096; future imports only). Catch `OutOfMemoryError` explicitly in decode and rotate; count it as a failed photo, never store an unrotated copy.
- Imports return `ImportResult(imported, failed)`. Never substitute demo images for failed imports. An all-failed append still shows an error.
- Delete files written by a cancelled/failed import. Delete files only after the DB transaction commits.
- Labels are measured once per tag; read zoom/pan in `Modifier.offset {}`/`graphicsLayer {}` lambdas; wrap tags in `key(tag.id)`.

## 4. Security, privacy & product invariants
- Offline only: no network libraries, Firebase, Gemini, `secrets` or `google-services` plugins. The manifest keeps `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />`.
- `minSdk 29`. No storage, media, camera or location permissions; use `PickMultipleVisualMedia(ImageOnly)` only. No `Build.VERSION.SDK_INT < 29` branches.
- `android:allowBackup="false"`; `data_extraction_rules.xml` excludes every `<cloud-backup>` domain. `<device-transfer>` stays default.
- Only `MainActivity` is exported. Single debug-only exception: `debugImplementation(ui-test-manifest)` merges an exported `androidx.activity.ComponentActivity` into the debug manifest, because Robolectric `createComposeRule()` tests cannot resolve it from `testImplementation`. The release manifest exports only `MainActivity`. Add no other debug-only components. `FileProvider` stays `exported="false"` and declares only `<cache-path name="exports" path="exports/" />`.
- Sharing: keep `Intent.createChooser` + `FLAG_GRANT_READ_URI_PERMISSION`. Do NOT add manual `ClipData` or chooser grant flags.
- Demo content is debug-only: `DemoContent` exists in `src/debug` (real) and `src/release` (`isAvailable = false`, generators throw). `src/main` contains no demo scene code. No automatic seeding in any build. Demo actions ("Load Sample Stack", "Sample Photo") are composed only when `demoAvailable` is true (from `AppContainer`). Demo copy lives only in `src/debug/res/values/strings.xml`; `src/main` keeps neutral or empty defaults so release ships no demo wording.
- EXIF: internal copies always keep source EXIF (`androidx.exifinterface`, `Orientation = 1`). Exports carry EXIF only when `AppSettings.keepPhotoMetadata` is true (default false), read at export time.
- CSV (`CsvReportFormatter`): `Locale.ROOT` numbers, quote fields containing `,` `"` `\r` `\n`, prefix cells starting with `= + - @ \t \r` with `'`, UTF-8 BOM. `SequenceFormatter` uses `Locale.ROOT` (ASCII digits always). Never call `String.format` without a `Locale`.
- MediaStore save succeeds only if `openOutputStream` is non-null AND `compress` returns true; otherwise delete the pending row.
- Errors: no `printStackTrace()`, never show `e.localizedMessage`. Log with `android.util.Log`; show fixed English messages. `ActivityNotFoundException` on share shows a snackbar.
- Stack deletion requires a confirmation dialog naming the stack and its photo/tag counts. Removing the last image of a stack is disabled.
- Release: `isMinifyEnabled = true`, `isShrinkResources = true`; `proguard-rules.pro` stays empty unless a release smoke test fails. Release signing applies only when `KEYSTORE_PATH` is set; no `debugConfig` signing config. No secrets, keystores or `.env` in git.
- English only; no translation work.

## 5. Change discipline
- Every file follows sections 3–4; there is no legacy code and no exemption. New files and every line you touch must too.
- Touch only files in your task's scope (for a `docs/MIGRATION.md` item, its phase's Scope). No drive-by refactors, renames, reformatting or dependency bumps in other files. Note out-of-scope problems in your summary instead.
- Never add a legacy-exempt list to `ArchitectureBoundaryTest` or reintroduce a Detekt baseline.
- Keep the app compiling at every commit. When working a MIGRATION item, tick its checkbox in the same commit as the work.

## 6. Hard boundaries (ask first)
Stop and get explicit approval before you:
- Change `minSdk`, `targetSdk`, `compileSdk`, `applicationId` or `namespace`.
- Add any `<uses-permission>`, exported component, intent filter or FileProvider path.
- Modify `signingConfigs`, a signing assignment, or anything under `gradle/wrapper/` / `gradlew*`.
- Add or upgrade any dependency or plugin. Pre-approved only: datastore-preferences 1.1.7, exifinterface 1.4.2, room-testing 2.7.0, Room Gradle plugin 2.7.0, navigation-compose 2.8.9, Detekt 1.23.8, Spotless 8.12.0, ktlint 1.8.0, Robolectric 4.18.1.
- Make a persistence-breaking change: schema version or entity change without a `Migration`, a column drop or rename, or a change to how photo files are stored.
- Add a lint/detekt suppression, baseline entry or disabled rule, or skip a gate.
- Delete user-facing features or change a product invariant in section 4.

Approval for an item is given by the user, or by an unchecked `docs/MIGRATION.md` item that names the exact change. Approval in one task does not carry to the next.
