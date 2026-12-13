# StackTagger UI Overhaul — Sequenced Implementation Prompts (Claude Opus 5.5)

> **Branch:** `feat/ui-overhaul`
> **Design Spec:** [`DESIGN_SPEC.md`](./DESIGN_SPEC.md)
> **Mockups:** [`./mockups/`](./mockups/)

Feed these **6 prompts in order** to Claude Opus 5.5 (one prompt per session, or sequentially in a single session). Each prompt is self-contained, builds cleanly, passes all Gradle gates (`spotlessCheck`, `detekt`, `lintDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleRelease` where required), and lands **one atomic commit** on `feat/ui-overhaul`.

Do **not** skip ahead — each phase builds on the previous commit.

---

## Prompt 1 of 6 — Design System Foundation ("Tactile Studio" Dark & "Daylight Field" Light)

```text
You are implementing Phase 1 of 6 of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (all sections, especially §2 Gates, §3 Architecture & Kotlin ≤ 2.0 Detekt constraint, §4 Invariants, §6 Hard boundaries).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§1, §2, and §4).
3. Visually inspect these reference mockups:
   - `docs/ui-overhaul/mockups/01-home-dark-and-empty.jpg`
   - `docs/ui-overhaul/mockups/05-daylight-light-and-settings.jpg`
4. Read the existing theme files:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Color.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Theme.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Type.kt`

### Goal
Replace the dated amber+cyan palette and monospace-everywhere label typography with the "Tactile Studio" (Dark) and "Daylight Field" (Light) Material 3 tonal color schemes, clean typography hierarchy, updated shapes, and small reusable UI primitives that later phases will share.

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Color.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Theme.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/theme/Type.kt`
- New shared primitives file: `app/src/main/java/me/azraftaohid/stacktagger/ui/components/StudioControls.kt` (or keep under `ui/theme/` if cleaner — stay strictly under `<pkg>.ui.*`)
- Unit tests under `app/src/test/java/me/azraftaohid/stacktagger/ui/`

**Untouched:** All screens (`home/`, `workspace/`, `settings/`), `domain/`, `data/`, `res/`, `build.gradle.kts`, and `libs.versions.toml`.

### Exact implementation requirements
1. **Color.kt**:
   - Implement every dark ("Tactile Studio") and light ("Daylight Field") color token in `DESIGN_SPEC.md` §2.1, including `CanvasDeep = Color(0xFF0B0C0E)` and warm graphite/paper tonal surface containers (`surfaceContainerLowest` through `surfaceContainerHighest`, `outlineVariant`, `errorContainer`, `onErrorContainer`).
   - Keep `TagPresetColors` intact (10 preset ARGB longs for user tag styling).
   - Remove unused old color constants so Detekt/Kotlin emit zero warnings.
2. **Theme.kt**:
   - Wire both `DarkColorScheme` and `LightColorScheme` with the full M3 `surfaceContainer*`, `outlineVariant`, `primaryContainer`, `secondaryContainer`, and `errorContainer` slots.
   - Update `AppShapes` to match `DESIGN_SPEC.md` §2.3 (`extraSmall = 8.dp`, `small = 12.dp`, `medium = 16.dp`, `large = 20.dp`, `extraLarge = 28.dp`).
   - Keep `StackTaggerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)` signature compatible, so existing callers compile unchanged and the Workspace can later invoke `StackTaggerTheme(darkTheme = true)` for its dark studio chrome.
3. **Type.kt**:
   - Keep `SpaceGroteskFontFamily` on `displaySmall`, `headlineMedium`, `headlineSmall`, `titleLarge`.
   - Switch `labelLarge`, `labelMedium`, `labelSmall` from `JetBrainsMonoFontFamily` to `PlusJakartaSansFontFamily` (Medium/SemiBold) so buttons, chips, and tabs render in crisp UI sans.
   - Add a small `MonoTypography` object (using `JetBrainsMonoFontFamily`) with `large` (14.sp Bold), `medium` (12.sp Medium), and `small` (11.sp Medium) for tag badges, counters, sequence previews, zoom readouts, and count pills.
4. **Shared UI primitives (`StudioControls.kt`)**:
   - Build clean, accessible, reusable composables needed across phases 2–6:
     - `StudioSegmentedToggle`: pill-shaped 2- or 3-option segmented control with `Modifier.selectableGroup()`, full-row `48.dp` minimum touch targets, per-option `testTag` support, and warm vermilion active pill highlight.
     - `StudioSheetHeader`: consistent modal bottom sheet header with title (`headlineSmall`), optional trailing badge/action slot, and optional close `×` icon button.
   - Keep every import within `ArchitectureBoundaryTest`'s `UI_ALLOWED_PREFIXES` / `UI_ALLOWED_EXACT`.
   - Do NOT use Kotlin > 2.0 language features (Detekt 1.23.8 cannot parse them).
5. **Tests**:
   - Add a Robolectric Compose test (`StudioControlsTest.kt`) verifying `StudioSegmentedToggle` selection callbacks and semantics, plus a quick sanity assertion that `MonoTypography` uses `JetBrainsMonoFontFamily` and `Typography.labelLarge` uses `PlusJakartaSansFontFamily`.

### Verification & Commit
1. Run `./gradlew spotlessApply`.
2. Run the commit gate:
   `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`
3. Verify zero new warnings, zero suppressions, and all tests pass.
4. Commit on `feat/ui-overhaul` with message:
   `feat(ui): introduce Tactile Studio & Daylight Field design system tokens`
5. Report commit hash, files changed, gate results, and any deviations. Do not push.
```

---

## Prompt 2 of 6 — Stacks Home Overhaul & New Stack Bottom Sheet

```text
You are implementing Phase 2 of 6 of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (§2, §3, §4, §6).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§3.1, §3.2, §4).
3. Visually inspect these reference mockups carefully:
   - `docs/ui-overhaul/mockups/01-home-dark-and-empty.jpg`
   - `docs/ui-overhaul/mockups/04-create-stack-and-export.jpg` (left phone: New Stack sheet)
   - `docs/ui-overhaul/mockups/05-daylight-light-and-settings.jpg` (left phone: Home in Light theme)
4. Read existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreen.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/home/CreateStackDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/home/DeleteStackDialog.kt`
   - `app/src/main/res/values/strings.xml`
   - `app/src/debug/res/values/strings.xml`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/WorkspaceSmokeTest.kt`

### Goal
Overhaul the Stacks Home screen (adaptive photo-mosaic stack cards, safe card overflow menu, clean empty state with custom Compose vector illustration and single CTA) and replace `CreateStackDialog`'s `AlertDialog` with a modern live-preview `ModalBottomSheet`.

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreen.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/home/CreateStackDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/home/DeleteStackDialog.kt`
- `app/src/main/res/values/strings.xml` and `app/src/debug/res/values/strings.xml` (only if empty-state copy is refined; keep ALL demo strings strictly in `src/debug` and empty in `src/main`)
- DELETE `app/src/main/res/drawable-nodpi/img_hero_stacktagger.webp` (mandatory once unreferenced so Lint `UnusedResources` stays green!)
- Tests under `app/src/test/java/me/azraftaohid/stacktagger/ui/` (including updating `WorkspaceSmokeTest.kt` for the card `⋮` overflow menu)

**Untouched:** `StacksHomeViewModel.kt` (unless strictly needed — verify `SavedStateHandle` draft behavior stays 100% intact), `ui/workspace/**`, `ui/settings/**`, `domain/`, `data/`.

### Exact implementation requirements
1. **StacksHomeScreen.kt** (match mockups `01` & `05`):
   - **TopAppBar**:
     - When `stacks.isNotEmpty()`: title column showing `"Stacks"` (`headlineMedium`) + `"${countOf(stacks.size, "stack")} · Offline"` (`bodySmall`, `onSurfaceVariant`).
     - When `stacks.isEmpty()`: brand icon (compact vermilion tag glyph) + `stringResource(R.string.app_name)` (`titleLarge`).
     - Action: circular tonal Settings `IconButton` (`testTag("btn_open_settings")`, `contentDescription = "Settings"`).
   - **FAB**: Compose `ExtendedFloatingActionButton` (`testTag("fab_new_stack")`, pill shape `CircleShape`) ONLY when `stacks.isNotEmpty()`.
   - **Empty State**:
     - Replace `EmptyStacksHeroCard` (and remove `img_hero_stacktagger` reference + delete the `.webp` file).
     - Draw a crisp, minimalist Compose `Canvas`/vector illustration centered with generous breathing room: 3 softly fanned rounded photo card frames connected by a subtle dashed arc with 3 vermilion badges labeled `"01"`, `"02"`, `"03"`.
     - Title `"No Stacks Yet"`, 2-line body text from `R.string.empty_stacks_body` (update `src/main` to `"Tag items across multiple photos with one continuous counter — completely offline."` and `src/debug` to `"Tag items across multiple photos with one continuous counter — or load a sample stack."`).
     - Full-width pill `Button` (`testTag("btn_empty_choose_photos")`) with `Icons.Outlined.PhotoLibrary` + `"Create Your First Stack"`.
     - When `demoAvailable`: quiet full-width pill `OutlinedButton` (`testTag("btn_empty_create_demo")`) with `R.string.create_demo_stack`.
   - **StackSummaryCard** (`testTag("stack_card_${stack.id}")`, `RoundedCornerShape(20.dp)`, `surfaceContainerLow`, subtle `1.dp` `outlineVariant` border):
     - **Adaptive Cover Collage** (`height = 148.dp`, `RoundedCornerShape(14.dp)`, `3.dp` gutters, dark fallback `#0E1116`):
       - 1 cover image: full-bleed single image.
       - 2 cover images: 50 / 50 horizontal split.
       - 3+ cover images: 60% hero on left + 40% right column with 2 stacked tiles; when `stack.imageCount > 3`, overlay a frosted dark pill `"+${stack.imageCount - 3}"` in the bottom-right corner of the lower-right tile.
     - **Footer**:
       - Row 1: `stack.name` (`titleMedium`, maxLines 1, ellipsis) + `⋮` `IconButton` (`testTag("stack_menu_${stack.id}")`, `contentDescription = "Actions for ${stack.name}"`) opening a `DropdownMenu` with `"Delete Stack"` (`testTag("delete_stack_${stack.id}")`, `Icons.Outlined.DeleteOutline`, error tint).
       - Row 2: Formatted date (`Locale.getDefault()` explicit, never locale-less) on left; right pills: neutral `secondaryContainer` pill `"${countOf(stack.imageCount, "photo")}"` (`MonoTypography.small`) + `primaryContainer` pill `"${countOf(stack.tagCount, "tag")}"` (`MonoTypography.small`).
2. **CreateStackDialog.kt** (match mockup `04` left):
   - Convert from `AlertDialog` to `ModalBottomSheet` (`skipPartiallyExpanded = true`, `containerColor = MaterialTheme.colorScheme.surfaceContainer`, `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`).
   - Keep function signature `CreateStackDialog(...)` compatible with `StacksHomeRoute` and keep `rememberSaveable` for `stackName`, `prefix`, `startValText`.
   - Header: `StudioSheetHeader(title = "New Stack", onClose = onDismiss)`.
   - **Live `FIRST TAGS` Preview Card** (`surfaceContainerLowest`, `RoundedCornerShape(14.dp)`): computes `SequenceFormatter.previewSequence(IncrementConfig(prefix = prefix, startValue = parsedStart), startAt = parsedStart, count = 3)` and renders 3 miniature vermilion pill badges (`MonoTypography.medium`) separated by `→`.
   - `Stack Name` `OutlinedTextField` (`testTag("input_new_stack_name")`): default empty string with placeholder `"e.g. Terminal B · Luggage Audit"` (confirm `StacksHomeViewModel.createStackFromPhotos` falls back blank names to `DEFAULT_STACK_NAME`, so blank still safely creates `"New Stack"`!).
   - 2-column row: `Prefix` (`testTag("input_new_stack_prefix")`) + `Start #` (`testTag("input_new_stack_start")`).
   - Quick prefix chips row (`bag-`, `box-`, `item-`, `#`, `None` → `""`) using horizontal scroll or `FlowRow`.
   - Full-width pill `Button` (`testTag("btn_pick_gallery_images")`, height `52.dp`): photo icon + `"Choose Photos"`.
   - When `demoAvailable`: secondary full-width pill `OutlinedButton` (`testTag("btn_dialog_create_demo_stack")`) with `R.string.create_demo_stack`.
3. **DeleteStackDialog.kt**:
   - Keep mandatory stack-deletion confirmation dialog naming stack, photo count, and tag count (`dialog_delete_stack`, `btn_confirm_delete_stack`, `btn_cancel_delete_stack`), styled with `surfaceContainer`, `RoundedCornerShape(24.dp)`, pill confirm/cancel buttons, and tinted destructive `Button` for `"Delete"`.
4. **Tests**:
   - Update `WorkspaceSmokeTest.kt`: before clicking `delete_stack_<id>`, open the card's overflow menu (`stack_menu_<id>`).
   - Add a Robolectric Compose UI test (`StacksHomeScreenTest.kt`) covering:
     - Empty state shows single CTA (`btn_empty_choose_photos`) and hides `fab_new_stack`, and hides `btn_empty_create_demo` when `demoAvailable = false`.
     - Populated state renders stack cards, shows `fab_new_stack`, and opens delete via `stack_menu_<id>` → `delete_stack_<id>`.
     - `CreateStackDialog` updates its live preview when prefix/start change and invokes `onPickFromGallery`.

### Verification & Commit
Because this phase deletes a drawable resource (`img_hero_stacktagger.webp`) and edits `strings.xml`, run the **full gate** (per `AGENTS.md` §2):
1. `./gradlew spotlessApply`
2. `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease`
3. Verify `lintDebug` reports 0 `UnusedResources` and release build contains no demo copy.
4. Commit on `feat/ui-overhaul` with message:
   `feat(ui): redesign Stacks Home cards, empty state, and New Stack sheet`
5. Report commit hash, files changed, gate results, and any deviations. Do not push.
```

---

## Prompt 3 of 6 — Tagging Workspace Shell, Thumb-Zone Command Dock & Canvas HUD

```text
You are implementing Phase 3 of 6 of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (§2, §3 Counter/Threading/Canvas perf invariants, §4).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§2, §3.3, §4).
3. Visually inspect the hero workspace mockup carefully:
   - `docs/ui-overhaul/mockups/02-workspace-dock-and-zoom.jpg`
4. Read existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/StackWorkspaceScreen.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ZoomableTaggingCanvas.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/TagBadgeVisual.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/QuickCounterDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceRoute.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/WorkspaceSmokeTest.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/workspace/ZoomableTaggingCanvasTest.kt`

### Goal
Redesign the Workspace around one-handed thumb-zone ergonomics and maximum photo canvas: slim top bar (`Export` pill + `⋮`), dark studio canvas with floating photo indicator, drag feedback pill, and auto-dismissing empty-photo whisper, plus the unified Bottom Command Dock (Undo + live miniature next-tag badge stepper + Style pill + refined filmstrip with discoverable photo actions and direct-launch `+ Add` in release).

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/StackWorkspaceScreen.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ZoomableTaggingCanvas.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/TagBadgeVisual.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/QuickCounterDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceRoute.kt` (only if minor callback/prop wiring is needed)
- Tests: `WorkspaceSmokeTest.kt`, `ZoomableTaggingCanvasTest.kt`, and new `StackWorkspaceScreenTest.kt`

**Untouched:** `ConfigBottomSheet.kt`, `TagInspectorDialog.kt`, `ExportBottomSheet.kt`, `StackSettingsDialog.kt`, `RetroactiveDialogs.kt`, `WorkspaceViewModel.kt`, `ui/home/**`, `ui/settings/**`, `domain/`, `data/`.

### Exact implementation requirements
1. **Dark Studio Workspace Theme**:
   - Wrap `StackWorkspaceScreen`'s content in `StackTaggerTheme(darkTheme = true)` so the workspace viewport (`CanvasDeep = #0B0C0E`) and floating studio chrome always render in high-contrast dark mode even when the device is in Light mode.
2. **Slim Top Bar** (match mockup `02`):
   - Navigation icon: Back (`testTag("btn_workspace_back")`).
   - Title (clickable → `onOpenStackSettings`, with subtle ripple): `stack.name` (`titleMedium`, maxLines 1, ellipsis) + `"${countOf(stack.images.size, "photo")} · ${countOf(stack.tags.size, "tag")}"` (`MonoTypography.small`, `onSurfaceVariant`).
   - Actions:
     - Compact filled vermilion pill button (`testTag("export_sheet_button")`): `Icons.Outlined.IosShare` (`16.dp`) + `"Export"`.
     - Overflow `⋮` `IconButton` (`testTag("workspace_overflow_button")`, `contentDescription = "More options"`) opening a `DropdownMenu`:
       - `"Stack Settings"` (`Icons.Outlined.Settings`, `testTag("stack_settings_button")`)
       - `"Sequence & Style"` (`Icons.Outlined.Tune`, `testTag("config_sheet_button")`)
       - `"Gesture Guide"` (`Icons.AutoMirrored.Outlined.HelpOutline`) → opens a clean compact `AlertDialog` explaining Tap / Tap tag / Hold & drag / Pinch gestures.
   - Remove the old `NextTagControlStrip` from below the top bar!
3. **ZoomableTaggingCanvas.kt & TagBadgeVisual.kt** (match mockup `02` left & right):
   - **Performance invariants (DO NOT break):** Keep `key(tag.id)`, read `zoomScale`/`panOffset` ONLY inside `Modifier.offset {}` and `graphicsLayer {}` lambdas, measure labels once via `rememberMeasuredTag`, and keep `zoomScale`/`panOffset` in `rememberSaveable(activeImage.id)`.
   - Keep `ZoomableTaggingCanvas` backward-compatible by giving new optional parameters default values:
     - `photoOverlayLabel: String? = null` (e.g. `"1 / 3 · North Rack"`)
     - `nextTagLabel: String? = null`
   - Top-left floating frosted pill (`Color(0xB8111315)`, `CircleShape`, `1.dp` hairline): renders `photoOverlayLabel` when non-blank and `!isZoomedIn` (or keep subtle at top-left).
   - Top-right `ResetZoomChip` (`testTag("reset_zoom_button")`): updated copy `"${String.format(Locale.ROOT, "%.1f", zoomScale())}× · Fit"`, dark frosted pill with subtle neutral/white border (no neon cyan!).
   - Bottom-center floating status whisper inside canvas:
     - When `draggingTagId != null`: frosted dark pill `"Dragging ${draggingTag.label} · Release to drop"`.
     - Else when `tags.isEmpty() && !nextTagLabel.isNullOrBlank()`: subtle frosted dark pill `"Tap anywhere to place $nextTagLabel"` (`testTag("canvas_empty_whisper")`).
   - Remove the old top-left `?` icon button (`btn_canvas_info_hint`) from the canvas.
   - In `TagBadgeVisual.kt`: when `isBeingDragged` is true, replace the old neon cyan (`0xFF00C2D1`) drag border with crisp pure white + a subtle soft outer highlight halo stroke so the lifted badge matches mockup `02` right.
4. **Thumb-Zone Bottom Command Dock** (`StackWorkspaceScreen.kt`, match mockup `02`):
   - Single cohesive bottom `Surface` (`surfaceContainer`, `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`, `1.dp` top border `outlineVariant`, `navigationBarsPadding()`).
   - **Row 1 — Active Tag Stamper Bar** (`padding(horizontal = 14.dp, vertical = 10.dp)`):
     - Left: Circular tonal `Undo` `IconButton` (`testTag("undo_button")`, `surfaceContainerHigh`, `42.dp` visual circle inside `48.dp` touch target, enabled when `stack.tags.isNotEmpty()`).
     - Center: Pill capsule (`surfaceContainerHigh`, `CircleShape`, `1.dp` `outlineVariant`) containing:
       - `−` button (`testTag("btn_counter_minus")`, 48dp touch target, TalkBack `"Decrease counter"`).
       - **Live Miniature Next-Tag Badge** (`testTag("next_tag_preview_chip")`, clickable → opens `QuickCounterDialog`): renders `stack.nextFormattedLabel` styled live from `stack.currentDefaultStyle` (background color, border, text color, shape hint — scaled compactly to max height `30.dp` with `MonoTypography.medium` bold so long labels ellipsize cleanly without breaking the dock). Set `semantics { contentDescription = "Next tag ${stack.nextFormattedLabel}" }` AND keep the visible text equal to `stack.nextFormattedLabel`!
       - `+` button (`testTag("btn_counter_plus")`, 48dp touch target, TalkBack `"Increase counter"`).
     - Right: Compact tonal pill (`testTag("btn_quick_style_customizer")`, `surfaceContainerHigh`, `CircleShape`, `1.dp` `outlineVariant`) with a `9.dp` color dot of `stack.currentDefaultStyle.backgroundColorArgb` + `Icons.Outlined.Tune` (`16.dp`) + `"Style"` → opens `onOpenConfigSheet(1)`.
   - **Row 2 — Refined Photo Filmstrip**:
     - Rounded `78.dp × 58.dp` thumbnails (`RoundedCornerShape(12.dp)`), `testTag("filmstrip_image_${index + 1}")`, preserving TalkBack semantics `"${img.title}, ${countOf(tagCount, "tag")}"` and `selected = isSelected`.
     - Active thumbnail: `2.5.dp` `primary` border + subtle top-right frosted `⋯` button (`testTag("btn_active_image_menu")`, opens `ImageActionsMenu`, in addition to long-press on any thumbnail!).
     - Remove the old `#1` top-left corner badge.
     - Bottom-right frosted dark chip (`Color(0xCC111315)`): miniature `Icons.Outlined.Sell` (`10.dp`) + `"$tagCount"` (`MonoTypography.small`).
     - `+ Add` tile (`testTag("btn_filmstrip_add_images")`): `74.dp × 58.dp`, subtle dashed rounded border drawn via `drawBehind` / `Canvas`, `+` icon + `"Add"`.
       - **Direct-launch fix:** If `!demoAvailable`, tapping calls `onAddGalleryImages()` directly (no 1-item dropdown!). If `demoAvailable`, opens the 2-item dropdown (`menu_add_gallery_images` / `menu_add_demo_angle`).
5. **QuickCounterDialog.kt**:
   - Upgrade to a compact `ModalBottomSheet` (keep signature `QuickCounterDialog(...)` compatible):
     - Header `"Jump Counter"` + live mono pill badge of previewed value.
     - Numeric `OutlinedTextField` (`testTag("input_quick_counter_value")`).
     - Quick jump chips row: `"Reset to 1"`, `"−5"`, `"−1"`, `"+1"`, `"+5"` (clamped ≥ 0).
     - Bottom row: `Cancel` + full-pill `"Set Counter"` (`testTag("btn_confirm_quick_counter")`).
6. **Tests**:
   - Update `WorkspaceSmokeTest.kt`: update the two `Next: bag-03` / `Next: bag-02` assertions to check `next_tag_preview_chip` displaying `"bag-03"` / `"bag-02"` (since the live miniature badge now renders the exact tag label without the `"Next: "` prefix).
   - Add tests in `ZoomableTaggingCanvasTest.kt` verifying the empty-photo whisper appears when `tags` is empty and disappears once a tag is present.
   - Add `StackWorkspaceScreenTest.kt` verifying:
     - In release mode (`demoAvailable = false`), clicking `btn_filmstrip_add_images` immediately invokes `onAddGalleryImages` without opening a dropdown.
     - Clicking `btn_active_image_menu` opens the photo actions menu with `menu_remove_image` disabled on a 1-photo stack and enabled on a 2-photo stack.

### Verification & Commit
1. `./gradlew spotlessApply`
2. `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`
3. Commit on `feat/ui-overhaul` with message:
   `feat(ui): redesign Workspace with thumb-zone command dock and canvas HUD`
4. Report commit hash, files changed, gate results, and any deviations. Do not push.
```

---

## Prompt 4 of 6 — Unified Config Sheet (Sequence & Style), Tag Inspector & Retroactive Dialogs

```text
You are implementing Phase 4 of 6 of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (§2, §3, §4, §6).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§3.4, §4).
3. Visually inspect these reference mockups carefully:
   - `docs/ui-overhaul/mockups/03-config-style-and-tag-inspector.jpg`
   - `docs/ui-overhaul/mockups/06-config-sequence-and-stack-settings.jpg` (left phone: Sequence tab)
4. Read existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ConfigBottomSheet.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/TagInspectorDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/RetroactiveDialogs.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/workspace/ConfigBottomSheetTest.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/workspace/TagInspectorDialogTest.kt`

### Goal
Redesign `ConfigBottomSheet` (pill segmented control, visual sequence badge chain, visual shape tiles, unified single-row `Fill │ Text │ Border` color picker), convert `TagInspectorDialog` into a context-preserving bottom sheet that keeps the photo visible above, and modernize `RetroactiveDialogs`.

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ConfigBottomSheet.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/TagInspectorDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/RetroactiveDialogs.kt`
- Tests: `ConfigBottomSheetTest.kt`, `TagInspectorDialogTest.kt`

**Untouched:** `StackWorkspaceScreen.kt`, `ZoomableTaggingCanvas.kt`, `ExportBottomSheet.kt`, `StackSettingsDialog.kt`, `WorkspaceViewModel.kt`, `ui/home/**`, `ui/settings/**`, `domain/`, `data/`.

### Exact implementation requirements
1. **ConfigBottomSheet.kt** (match mockups `03` left & `06` left):
   - Use `ModalBottomSheet` with `surfaceContainer`, `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`, and `StudioSegmentedToggle` at top (`"Sequence"` [`testTag("tab_increment_settings")`] │ `"Style"` [`testTag("tab_style_customizer")`]) instead of `PrimaryTabRow`.
   - **Sequence Tab**:
     - `UPCOMING SEQUENCE` stage (`surfaceContainerLowest`, `RoundedCornerShape(14.dp)`, `1.dp` `outlineVariant`): renders the 4 preview items (`previewSequence`) as miniature styled pills (`MonoTypography.small` bold) separated by `→`.
     - **Test-contract note:** Place `testTag("sequence_live_preview_text")` on the preview container with `clearAndSetSemantics { text = AnnotatedString(previewSequence.joinToString(" → ")) }` so TalkBack reads the full chain cleanly AND `ConfigBottomSheetTest` passes unchanged!
     - 2-column `Prefix` (`input_prefix`) + `Suffix` (`input_suffix`, placeholder `"Optional"`).
     - 2-column `Next Value` (`input_next_counter`) + `Step` (`input_step_size`).
     - Quick step chips row (`+1`, `+2`, `+5`, `+10`, `testTag("step_preset_$preset")`) styled as compact rounded tonal chips with vermilion selected highlight.
     - `Format` section (`strategy_chip_${item.name}`): 5 crisp mono chips (`01, 02`, `001, 002`, `1, 2`, `A, B, C`, `a, b, c`) in a `FlowRow`.
     - Full-width pill CTA `"Save Sequence"` (`save_increment_config_button`, height `52.dp`).
   - **Style Tab**:
     - Pinned **Live Preview Stage** (`surfaceContainerLowest`, `RoundedCornerShape(16.dp)`, `height = 96.dp`, subtle `"Live preview"` caption below `TagBadgeVisual`).
     - **Visual Shape Selector**: 5 equal-width rounded tiles in a `Row` (`shape_chip_${item.name}`), each drawing a clean minimal Compose `Canvas` icon of the shape (`Pill`, `Circle`, `Rect`, `Pin`, `Outline`) above its label! Selected tile gets `primary` border + soft `primaryContainer` fill.
     - Compact `Size` slider (`slider_tag_size`, `0.6f..1.8f`) with `MonoTypography.medium` percentage on the right.
     - Compact `Opacity` slider (`slider_tag_opacity`, `0.2f..1.0f`) with `MonoTypography.medium` percentage on the right.
     - **Unified Color Picker**: Use `rememberSaveable` for `colorTarget` (`0 = Fill`, `1 = Text`, `2 = Border`) rendered with `StudioSegmentedToggle` (`"Fill"`, `"Text"`, `"Border"`) directly above ONE horizontal `ColorSwatchRow` showing `TagPresetColors`. Pass `tagPrefix = when (colorTarget) { 0 -> "bg_color"; 1 -> "text_color"; else -> "border_color" }` so existing swatch tags remain predictable. Update swatch selected ring from old neon cyan to crisp `MaterialTheme.colorScheme.primary` + white inner ring.
     - Full-width pill CTA `"Apply Style"` (`save_apply_style_button`, height `52.dp`).
2. **TagInspectorDialog.kt** (match mockup `03` right):
   - Keep composable name `TagInspectorDialog(...)` and parameter signature unchanged so `WorkspaceRoute` and `TagInspectorDialogTest` compile directly.
   - Replace the editor `AlertDialog` with a compact `ModalBottomSheet` (`skipPartiallyExpanded = true`, lighter scrim `Color.Black.copy(alpha = 0.35f)` so the luggage/photo canvas stays clearly visible above!).
   - Sheet Header Row:
     - Left: Live miniature badge showing `labelText.ifBlank { tag.label }` with current draft `bgColorArgb` & `shapeStyle`, plus when `deletePrompt.hasDuplicates`, a compact muted pill `"${deletePrompt.matchingTagCount}× across ${countOf(deletePrompt.matchingPhotoCount, "photo")}"` (or `"${deletePrompt.matchingTagCount}× on this photo"` if `matchingPhotoCount == 1`).
     - Right: Red-tinted `errorContainer` rounded `IconButton` (`testTag("btn_delete_tag")`, `Icons.Outlined.DeleteOutline`, `contentDescription = "Delete tag"`).
   - `Tag Label` `OutlinedTextField` (`testTag("input_edit_tag_label")`).
   - Compact 5-tile visual shape icon row (reuse the shape tile visual helper from `ConfigBottomSheet.kt`!).
   - Compact `Size` slider + mono `%` readout.
   - Single `Colors` swatch row (`tagPrefix = "inspector_bg"`).
   - Bottom action row: `TextButton("Cancel")` on left + pill `Button("Save Changes")` (`testTag("btn_save_tag_edits")`) on right.
   - **Delete Confirmation Step (`DeleteTagConfirmationDialog`)**:
     - Keep ALL existing test tags (`btn_delete_and_renumber`, `btn_delete_keep_labels`, `btn_delete_all_and_renumber`, `btn_delete_all_keep_labels`, `btn_delete_single_tag`), exact title `"Delete “$label”?"`, exact body messages, and exact button labels asserted by `TagInspectorDialogTest.kt`!
     - Upgrade its visual polish to match the new design system (`surfaceContainer`, `RoundedCornerShape(24.dp)`, full-width pill primary/outlined buttons).
3. **RetroactiveDialogs.kt**:
   - Refresh both `RetroactiveStyleConfirmationDialog` and `RetroactiveSequenceConfirmationDialog` with `surfaceContainer`, `RoundedCornerShape(24.dp)`, pill buttons, and crisp mono pill variation badges inside the multi-variation card. Keep EVERY existing `testTag`, string resource, and `rememberSaveable` saver intact.
4. **Tests**:
   - Verify all existing tests in `ConfigBottomSheetTest.kt` and `TagInspectorDialogTest.kt` pass.
   - Add a test in `ConfigBottomSheetTest.kt` verifying the unified `Fill │ Text │ Border` target toggle updates the corresponding `TagStyle` color property when a swatch is clicked and `Apply Style` is pressed.

### Verification & Commit
1. `./gradlew spotlessApply`
2. `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`
3. Commit on `feat/ui-overhaul` with message:
   `feat(ui): overhaul ConfigBottomSheet, TagInspector sheet, and RetroactiveDialogs`
4. Report commit hash, files changed, gate results, and any deviations. Do not push.
```

---

## Prompt 5 of 6 — Scoped Export Sheet, Stack Settings Sheet & Dialog Polish

```text
You are implementing Phase 5 of 6 of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (§2, §3, §4, §6).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§3.5, §4).
3. Visually inspect these reference mockups carefully:
   - `docs/ui-overhaul/mockups/04-create-stack-and-export.jpg` (right phone: Export sheet)
   - `docs/ui-overhaul/mockups/06-config-sequence-and-stack-settings.jpg` (right phone: Stack Settings sheet)
4. Read existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ExportBottomSheet.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/StackSettingsDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/RemoveImageDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/PhotoImportProgressDialog.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceRoute.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceUiState.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceViewModel.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/AppContainer.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceViewModelTest.kt`

### Goal
Replace the 5-button Export list with a clear scoped Export sheet (`Current Photo` │ `All Photos` + rich action cards showing live EXIF status), convert `StackSettingsDialog` into a grouped bottom sheet with compact 3-way segmented controls and a Danger Zone card, and polish `RemoveImageDialog` and `PhotoImportProgressDialog`.

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/ExportBottomSheet.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/StackSettingsDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/RemoveImageDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/PhotoImportProgressDialog.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceRoute.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceUiState.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/ui/workspace/WorkspaceViewModel.kt`
- `app/src/main/java/me/azraftaohid/stacktagger/AppContainer.kt`
- Tests under `app/src/test/java/me/azraftaohid/stacktagger/ui/workspace/`

**Untouched:** `domain/`, `data/`, `ui/home/**`, `ui/settings/**`, `StackWorkspaceScreen.kt`, `ConfigBottomSheet.kt`, `TagInspectorDialog.kt`.

### Exact implementation requirements
1. **Wire live `keepPhotoMetadata` into `WorkspaceUiState`**:
   - Add `val keepPhotoMetadata: Boolean = false` to `WorkspaceUiState`.
   - Pass `settingsRepository: SettingsRepository` into `WorkspaceViewModel` (wired in `AppContainer.workspaceViewModelFactory`; update `WorkspaceViewModelTest.kt` using the existing `FakeSettingsRepository`).
   - Combine `settingsRepository.observeSettings().map { it.keepPhotoMetadata }` into `WorkspaceViewModel.uiState` so `ExportBottomSheet` accurately displays `"Metadata stripped"` vs `"Includes EXIF"`.
2. **ExportBottomSheet.kt** (match mockup `04` right):
   - Add `keepPhotoMetadata: Boolean = false` parameter.
   - Header: `"Export"` (`headlineSmall`) on left + compact muted pill showing `stack.name` (1 line ellipsis) on right.
   - Busy state (`isBusy == true`): clean elevated card (`surfaceContainerHigh`) with `CircularProgressIndicator` + `"Rendering export…"`.
   - Idle state:
     - **Scope Segmented Control** (`StudioSegmentedToggle`, persisted with `rememberSaveable(stack.id)`):
       - Option 0: `"Current Photo (1)"` (`testTag("export_scope_current")`)
       - Option 1: `"All Photos (${stack.images.size})"` (`testTag("export_scope_all")`)
       - Default to `1` (`All Photos`) when `stack.images.size > 1`, else `0`.
     - Section label `"ANNOTATED IMAGES"` (`labelSmall`, uppercase, muted):
       - **Save to Gallery** primary-tinted action card (`primaryContainer` fill, `RoundedCornerShape(16.dp)`, `1.dp` primary border at 35% alpha): circular vermilion download icon badge, title `"Save to Gallery"`, subtitle `"${if (isAll) "${stack.images.size} annotated JPEGs" else "1 annotated JPEG"} · ${if (keepPhotoMetadata) "Includes EXIF" else "Metadata stripped"}"`, trailing chevron. Tag: `if (isAll) "btn_export_gallery_all" else "btn_export_gallery_current"`.
       - **Share Photos** neutral elevated card (`surfaceContainerHigh`, `RoundedCornerShape(16.dp)`, `1.dp` `outlineVariant`): circular icon badge, title `if (isAll) "Share Photos" else "Share Photo"`, subtitle `"Send via Messages, Mail, or Files"`, trailing chevron. Tag: `if (isAll) "btn_share_entire_stack" else "btn_share_current_image"`.
     - Section label `"REPORT"`:
       - **Export CSV Summary** neutral elevated card (`testTag("btn_export_csv_report")`, disabled gracefully with reduced alpha when `stack.tags.isEmpty()`): document icon badge, title `"Export CSV Summary"`, subtitle `"${countOf(stack.tags.size, "tag")} across ${countOf(stack.images.size, "photo")} · Spreadsheet-ready"`, trailing chevron.
3. **StackSettingsDialog.kt** (match mockup `06` right):
   - Convert from `AlertDialog` to `ModalBottomSheet` (`skipPartiallyExpanded = true`, `surfaceContainer`, `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`). Keep signature compatible.
   - Header: `StudioSheetHeader(title = "Stack Settings", onClose = onDismiss)`.
   - `Stack Name` `OutlinedTextField` (`testTag("input_stack_settings_name")`).
   - Grouped `"RETROACTIVE DEFAULTS"` card (`surfaceContainerHigh`, `RoundedCornerShape(16.dp)`):
     - `"When changing style"` + `StudioSegmentedToggle` with `"Ask"` (`radio_retro_pref_ASK_ALWAYS`), `"Future"` (`radio_retro_pref_APPLY_TO_NEW_ONLY`), `"All"` (`radio_retro_pref_APPLY_TO_ALL_EXISTING`).
     - Subtle `HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)`.
     - `"When changing sequence"` + `StudioSegmentedToggle` with `"Ask"` (`radio_retro_seq_pref_ASK_ALWAYS`), `"Future"` (`radio_retro_seq_pref_APPLY_TO_NEW_ONLY`), `"All"` (`radio_retro_seq_pref_APPLY_TO_ALL_EXISTING`).
   - **Danger Zone Card** (shown when `stack.tags.isNotEmpty()`, `errorContainer`, `1.dp` `error.copy(alpha = 0.4f)`, `RoundedCornerShape(16.dp)`):
     - Left column: `"Clear All Tags"` (`titleSmall`, `onErrorContainer`) + `"Removes ${countOf(stack.tags.size, "tag")} and resets counter"` (`bodySmall`, `onSurfaceVariant`).
     - Right: inline 2-step confirmation — initially compact outlined pill `"Clear"` (`testTag("btn_prompt_clear_tags")`), switching to filled destructive pill `"Confirm"` (`testTag("btn_confirm_clear_tags")`).
   - Footer row: `TextButton("Cancel")` + pill `Button("Save")` (`testTag("btn_save_stack_settings")`).
4. **RemoveImageDialog.kt & PhotoImportProgressDialog.kt**:
   - Style with `surfaceContainer`, `RoundedCornerShape(24.dp)`, pill action buttons, and clean rounded `LinearProgressIndicator` (`clip(CircleShape)`). Keep every existing `testTag` and behavior intact.
5. **Tests**:
   - Update `WorkspaceViewModelTest.kt` to pass `FakeSettingsRepository` and add a test verifying `uiState.value.keepPhotoMetadata` reflects `FakeSettingsRepository` changes.
   - Add Robolectric Compose tests (`ExportAndSettingsSheetTest.kt`) verifying:
     - `ExportBottomSheet` toggles between Current Photo and All Photos actions, renders `"Metadata stripped"` vs `"Includes EXIF"`, and disables CSV when tag count is 0.
     - `StackSettingsDialog` saves renamed stack + retroactive preferences and requires the 2-step Clear confirmation.

### Verification & Commit
1. `./gradlew spotlessApply`
2. `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`
3. Commit on `feat/ui-overhaul` with message:
   `feat(ui): redesign Export sheet, Stack Settings sheet, and workspace dialogs`
4. Report commit hash, files changed, gate results, and any deviations. Do not push.
```

---

## Prompt 6 of 6 — App Settings Overhaul, Visual QA & Full Release Verification

```text
You are implementing Phase 6 of 6 (the final phase) of the StackTagger UI overhaul on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (§2 Build & verify + Device testing emulators, §3, §4, §6).
2. Read `docs/ui-overhaul/DESIGN_SPEC.md` (§2, §3.6, §4).
3. Visually inspect this reference mockup carefully:
   - `docs/ui-overhaul/mockups/05-daylight-light-and-settings.jpg` (right phone: Settings screen)
4. Read existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/settings/SettingsScreen.kt`
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/settings/SettingsViewModel.kt`
   - `app/src/main/res/values/themes.xml`
   - `app/src/main/res/values-night/themes.xml`

### Goal
Overhaul `SettingsScreen` into modern grouped Material 3 tonal cards with descriptive import resolution options and an offline privacy trust card, add Compose UI tests for Settings, run the full release verification gate, and visually inspect the redesigned app on the Android emulator in both Dark and Light themes.

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/settings/SettingsScreen.kt`
- New Robolectric test: `app/src/test/java/me/azraftaohid/stacktagger/ui/settings/SettingsScreenTest.kt`
- Only if visual QA on the emulator uncovers a genuine spacing/contrast/clipping defect in phases 1–5: make a small, focused follow-up fix commit (`fix(ui): ...`) rather than mixing it into the Settings commit.

**Untouched:** `domain/`, `data/`, `build.gradle.kts`, `AndroidManifest.xml`.

### Exact implementation requirements
1. **SettingsScreen.kt** (match mockup `05` right):
   - Clean `TopAppBar` with `btn_settings_back` + `"Settings"` (`titleLarge`), `containerColor = MaterialTheme.colorScheme.background`.
   - Centered scrollable `Column` (`widthIn(max = 680.dp)`, `padding(horizontal = 16.dp, vertical = 12.dp)`, `verticalArrangement = Arrangement.spacedBy(20.dp)`):
     - **Section 1 — `"EXPORT & PRIVACY"`** (uppercase `labelSmall`, `onSurfaceVariant`, tracked):
       - Rounded card (`surfaceContainerLow`, `RoundedCornerShape(20.dp)`, `1.dp` `outlineVariant` border):
         - Full-row `toggleable(role = Role.Switch)` (`testTag("switch_keep_photo_metadata")`).
         - Leading `40.dp` `primaryContainer` circle with `Icons.Outlined.VerifiedUser` or `Icons.Outlined.PrivacyTip` tinted `primary`.
         - Title `"Keep photo metadata on export"` (`titleSmall` / `bodyLarge` SemiBold) + 2-line subtitle `"Preserve original date, camera and location EXIF on exported JPEGs. Applies to all photos."` (`bodySmall`, `onSurfaceVariant`).
         - Trailing `Switch(checked = checked, onCheckedChange = null)`.
     - **Section 2 — `"IMPORT RESOLUTION"`**:
       - Rounded card (`surfaceContainerLow`, `RoundedCornerShape(20.dp)`, `1.dp` `outlineVariant` border):
         - Header row: `"Max long-edge size for newly imported photos."` (`bodySmall`, `onSurfaceVariant`), followed by hairline `HorizontalDivider`.
         - `selectableGroup()` containing one row per option (`testTag("radio_import_size_$option")`), separated by hairline dividers:
           - `2048`: title `"2048 px"` (`MonoTypography.large`) + subtitle `"Compact · Smaller storage"`
           - `3072`: title `"3072 px"` (`MonoTypography.large`) + compact vermilion `"Default"` pill + subtitle `"Balanced · Sharp detail & fast export"`
           - `4096`: title `"4096 px"` (`MonoTypography.large`) + subtitle `"Maximum · Best for dense wide shots"`
           - Selected row gets a subtle `primaryContainer.copy(alpha = 0.45f)` background highlight and checked circular indicator (`Icons.Filled.CheckCircle` tinted `primary`, vs unselected `Icons.Outlined.RadioButtonUnchecked` tinted `onSurfaceVariant`). Keep `Role.RadioButton` semantics on the row so TalkBack announces it properly!
     - **Offline Trust Footer Card** (`surfaceContainer`, `RoundedCornerShape(16.dp)`, `padding(16.dp)`):
       - Leading `Icons.Outlined.Lock` (`20.dp`, `onSurfaceVariant`) + `"100% Offline"` (`titleSmall`) + `"Your photos and tags stay strictly on this device. No network access or cloud uploads."` (`bodySmall`, `onSurfaceVariant`).
2. **Tests (`SettingsScreenTest.kt`)**:
   - Verify `switch_keep_photo_metadata` toggles and invokes `onKeepPhotoMetadataChange`.
   - Verify `radio_import_size_2048`, `radio_import_size_3072`, `radio_import_size_4096` render labels and invoke `onMaxImportDimensionChange`.

### Verification, Emulator Visual QA & Commit
1. Run `./gradlew spotlessApply`.
2. Run the **full gate** (including `assembleRelease` R8 shrinking & lint-vital):
   `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug assembleRelease`
3. Commit Settings changes on `feat/ui-overhaul` with message:
   `feat(ui): overhaul Settings screen with grouped privacy and import cards`
4. **Emulator Visual QA (only use allowed emulators from `AGENTS.md` §2 — target `127.0.0.1:5556`)**:
   - Connect `adb connect 127.0.0.1:5556` and install debug APK (`ANDROID_SERIAL=127.0.0.1:5556 ./gradlew installDebug`).
   - Verify visually (take screenshots with `adb -s 127.0.0.1:5556 exec-out screencap -p` and inspect them!) in BOTH **Dark Mode** (`adb -s 127.0.0.1:5556 shell cmd uimode night yes`) and **Light Mode** (`adb -s 127.0.0.1:5556 shell cmd uimode night no`):
     - Empty Home → Create Stack sheet → Load Sample Stack → Populated Home (mosaic card + `⋮` delete dialog)
     - Workspace (top bar, dark studio canvas, live miniature badge stepper, Undo, filmstrip `⋯`, zoom + Reset Zoom chip)
     - Config sheet (Sequence tab + Style tab with `Fill │ Text │ Border`), Tag Inspector sheet, Export sheet (`Current Photo` │ `All Photos`), Stack Settings sheet, and Settings screen.
   - Run core smoke check: place tags across 2 photos (shared counter continues), undo across photos, rotate device on workspace (selected photo & zoom survive).
   - If the emulator is unreachable, report visual QA as `not run` (never fake a pass).
5. Final report: output `git log --oneline main..HEAD`, `git status --short`, full gate pass summary, and visual QA results. Do not push.
```
