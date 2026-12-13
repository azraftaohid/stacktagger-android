# StackTagger — UI Overhaul Design Specification

> **Branch:** `feat/ui-overhaul`
> **Rules & Gates:** Always follow [`../../AGENTS.md`](../../AGENTS.md).
> **Implementation Prompts:** [`IMPLEMENTATION_PROMPTS.md`](./IMPLEMENTATION_PROMPTS.md)

This document defines the target visual language, layout ergonomics, component specs, and invariants for the StackTagger UI overhaul ("Tactile Studio" Dark & "Daylight Field" Light). All visual references live in [`./mockups/`](./mockups/).

---

## 1. Visual Mockup Reference Index

| # | Mockup File | Screens Covered |
|---|---|---|
| 01 | [`mockups/01-home-dark-and-empty.jpg`](./mockups/01-home-dark-and-empty.jpg) | Stacks Home (Dark populated library) & Empty State (Dark) |
| 02 | [`mockups/02-workspace-dock-and-zoom.jpg`](./mockups/02-workspace-dock-and-zoom.jpg) | Tagging Workspace (Thumb-Zone Dock) & Zoomed / Dragging Detail State |
| 03 | [`mockups/03-config-style-and-tag-inspector.jpg`](./mockups/03-config-style-and-tag-inspector.jpg) | Unified Config Sheet (Style Tab) & Context-Preserving Tag Inspector Sheet |
| 04 | [`mockups/04-create-stack-and-export.jpg`](./mockups/04-create-stack-and-export.jpg) | New Stack Bottom Sheet (Live Preview) & Scoped Export Bottom Sheet |
| 05 | [`mockups/05-daylight-light-and-settings.jpg`](./mockups/05-daylight-light-and-settings.jpg) | Stacks Home (Daylight Light) & Grouped Settings Screen (Light) |
| 06 | [`mockups/06-config-sequence-and-stack-settings.jpg`](./mockups/06-config-sequence-and-stack-settings.jpg) | Unified Config Sheet (Sequence Tab) & Grouped Stack Settings Sheet |
| 07 | [`mockups/07-home-header-first-cards.jpg`](./mockups/07-home-header-first-cards.jpg) | Stacks Home Redesign (Concept D — Header-First Cards & Clean Subtitle, Dark & Light) |

---

## 2. Design System Tokens

### 2.1 Color Palette

Drop the competing secondary neon cyan from UI chrome. Use **Warm Vermilion / Rich Terracotta** as the single confident accent over neutral tonal graphite (dark) and warm paper (light) surfaces. Keep `TagPresetColors` in `Color.kt` unchanged for user tag customization.

| Token / M3 Slot | Tactile Studio (Dark) | Daylight Field (Light) | Notes |
|---|---|---|---|
| `CanvasDeep` (custom) | `#0B0C0E` | `#0B0C0E` | Workspace photo viewport stays dark in both themes |
| `background` | `#111315` | `#F5F5F4` | Screen scaffold background |
| `surface` | `#171A1E` | `#FFFFFF` | Default card / bar base |
| `surfaceContainerLowest` | `#0E1013` | `#FFFFFF` | Preview stages inside sheets |
| `surfaceContainerLow` | `#171A1E` | `#FFFFFF` | Stack cards, grouped settings cards |
| `surfaceContainer` | `#1A1D22` | `#EFEFED` | Modal bottom sheets, workspace bottom dock |
| `surfaceContainerHigh` | `#23272E` | `#E5E5E1` | Nested cards, tonal pills, unselected chips |
| `surfaceContainerHighest` | `#2C313A` | `#DCDCD7` | Pressed/elevated controls |
| `surfaceVariant` | `#23272E` | `#EFEFED` | Compatibility slot |
| `onBackground` / `onSurface` | `#F3F5F7` | `#16181A` | Primary ink |
| `onSurfaceVariant` | `#9BA4B0` | `#5C636E` | Secondary/muted ink |
| `outline` | `#3B424E` | `#C7C7C0` | Input field borders |
| `outlineVariant` | `#2C313A` | `#E4E4E0` | Subtle `1.dp` card/sheet hairlines |
| `primary` | `#F05A28` | `#D44515` | Primary CTAs, active rings, brand mark |
| `onPrimary` | `#FFFFFF` | `#FFFFFF` | Crisp legible label on vermilion/terracotta |
| `primaryContainer` | `#3A1E15` | `#FDE8E0` | Soft tinted tag pill / selected option bg |
| `onPrimaryContainer` | `#FFB59B` | `#7A2206` | Text/icon on `primaryContainer` |
| `secondary` | `#9BA4B0` | `#5C636E` | Calm neutral secondary icons/text (no neon cyan) |
| `onSecondary` | `#111315` | `#FFFFFF` | — |
| `secondaryContainer` | `#23272E` | `#E8E8E4` | Neutral tonal pill buttons (`3 photos`, `Style`) |
| `onSecondaryContainer` | `#E2E6EC` | `#1E2228` | — |
| `tertiary` | `#10B981` | `#059669` | Subtle success/positive accents if needed |
| `error` | `#EF4444` | `#DC2626` | Destructive text/icons |
| `onError` | `#FFFFFF` | `#FFFFFF` | — |
| `errorContainer` | `#2B181A` | `#FEE2E2` | Danger-zone cards & tinted delete icon buttons |
| `onErrorContainer` | `#FCA5A5` | `#991B1B` | — |

### 2.2 Typography (`Type.kt`)

Use only the 3 already-bundled font families (`SpaceGroteskFontFamily`, `PlusJakartaSansFontFamily`, `JetBrainsMonoFontFamily`):
- **Headers (`displaySmall`, `headlineMedium`, `headlineSmall`, `titleLarge`)**: `SpaceGroteskFontFamily` (SemiBold/Bold, tight letter-spacing).
- **All UI Chrome (`titleMedium`, `titleSmall`, `bodyLarge`, `bodyMedium`, `bodySmall`, `labelLarge`, `labelMedium`, `labelSmall`)**: `PlusJakartaSansFontFamily` (Normal/Medium/SemiBold). **Fix:** remove `JetBrainsMonoFontFamily` from Material's `label*` slots so buttons, chips, and tabs render in clean UI sans.
- **Dedicated Mono Styles** (expose a small `MonoTypography` object in `Type.kt` with `large` 14sp Bold, `medium` 12sp Medium, `small` 11sp Medium using `JetBrainsMonoFontFamily`): use *exclusively* for tag labels (`bag-06`), counter/sequence readouts (`01, 02`), zoom factor (`2.4×`), resolution specs (`3072 px`), and compact numeric count pills (`12 tags`, `5`).

### 2.3 Shapes (`Theme.kt`)

- Cards: `RoundedCornerShape(20.dp)`
- Nested action cards / preview stage: `RoundedCornerShape(16.dp)`
- Bottom sheets: `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`
- Primary buttons, segmented toggles, stat pills: `CircleShape` (full pill)
- Text fields: `RoundedCornerShape(14.dp)`
- Filmstrip thumbnails: `RoundedCornerShape(12.dp)`

---

## 3. Screen-by-Screen Specifications

### 3.1 Stacks Home (`ui/home/StacksHomeScreen.kt`) — Mockups `01` (Empty) & `07` (Populated Cards)
> **Updated spec:** See [`HOME_CARD_REDESIGN_SPEC.md`](./HOME_CARD_REDESIGN_SPEC.md) for the Concept D card layout and [`HOME_CARD_REDESIGN_PROMPT.md`](./HOME_CARD_REDESIGN_PROMPT.md) for the implementation prompt.
- **Top Bar**:
  - When `stacks.isNotEmpty()`: Left `Column` with `"Stacks"` (`headlineMedium`) + muted subtitle `countOf(stacks.size, "stack")` (no `" · Offline"` suffix); right circular tonal `IconButton` for Settings (`testTag("btn_open_settings")`).
  - When `stacks.isEmpty()`: Left compact vermilion tag icon + `"StackTagger"` (`titleLarge`); right Settings tonal icon button.
- **FAB**: Compose `ExtendedFloatingActionButton` (`testTag("fab_new_stack")`) **only when `stacks.isNotEmpty()`** so empty state has a single unmistakable CTA.
- **Empty State**:
  - Remove `R.drawable.img_hero_stacktagger` and **delete** `app/src/main/res/drawable-nodpi/img_hero_stacktagger.webp` (prevents Lint `UnusedResources` failure).
  - Centered Compose `Canvas` / vector illustration: 3 softly fanned minimalist photo card frames connected by a subtle dashed arc with 3 vermilion circular/pill sequence badges `"01"`, `"02"`, `"03"`.
  - Title `"No Stacks Yet"`, body copy from `R.string.empty_stacks_body` (neutral in `src/main`, sample-stack mention only in `src/debug`), full-width pill primary button `"Create Your First Stack"` (`testTag("btn_empty_choose_photos")`).
  - When `demoAvailable`: quiet tonal/outlined secondary button (`testTag("btn_empty_create_demo")`, `R.string.create_demo_stack`).
- **Stack Summary Card** (`testTag("stack_card_${stack.id}")`, Concept D Header-First Layout):
  - **Header Row** (top of card, `start = 16.dp`, `end = 4.dp`, `top = 12.dp`, `bottom = 10.dp`): Left `Column` with `stack.name` (`titleMedium`, 1 line ellipsis) + formatted date (`bodySmall`, `onSurfaceVariant`); right vertically centered `⋮` `IconButton` (`testTag("stack_menu_${stack.id}")`) opening a `DropdownMenu` containing `"Delete Stack"` (`testTag("delete_stack_${stack.id}")`, error tint) triggering `DeleteStackDialog`.
  - **Edge-to-Edge Adaptive Cover Collage** (`height = 136.dp`, full width with `0.dp` horizontal inset, framed by `1.dp` `outlineVariant` hairlines top and bottom, `3.dp` internal gutters, using `stack.coverImagePaths`):
    - 1 photo: full-bleed single image.
    - 2 photos: 50 / 50 side-by-side split.
    - 3+ photos: 60% hero left + 40% right column split into 2 stacked tiles; if `stack.imageCount > 3`, overlay a frosted dark pill `"+${stack.imageCount - 3}"` on the bottom-right corner of the lower-right tile.
  - **Bottom Stat Bar** (`horizontal = 14.dp`, `vertical = 10.dp`): Left-aligned compact pills—neutral `"${countOf(stack.imageCount, "photo")}"` and `primaryContainer`-tinted mono `"${countOf(stack.tagCount, "tag")}"`—followed by a subtle trailing `KeyboardArrowRight` chevron (`›`).

### 3.2 Create New Stack Sheet (`ui/home/CreateStackDialog.kt`) — Mockup `04`
- Upgrade from `AlertDialog` to `ModalBottomSheet` (keep composable entry point clean; preserve `rememberSaveable` draft + `SavedStateHandle` persistence across Photo Picker).
- Header: `"New Stack"` + close `×` icon button.
- **Live `FIRST TAGS` Preview Stage** (`surfaceContainerLowest`, `RoundedCornerShape(14.dp)`): renders 3 miniature vermilion pill badges connected by `→` using `SequenceFormatter.previewSequence(...)` (e.g. `bag-01 → bag-02 → bag-03`).
- `Stack Name` `OutlinedTextField` (`testTag("input_new_stack_name")`) with placeholder `"e.g. Terminal B · Luggage Audit"` (start empty or clearable; `StacksHomeViewModel` already falls back blank names to `DEFAULT_STACK_NAME`).
- 2-column row: `Prefix` (`testTag("input_new_stack_prefix")`) + `Start #` (`testTag("input_new_stack_start")`).
- Quick prefix chips row: `bag-`, `box-`, `item-`, `#`, `None` (sets prefix to `""`).
- Primary full-width pill CTA: photo icon + `"Choose Photos"` (`testTag("btn_pick_gallery_images")`).
- When `demoAvailable`: secondary outlined pill button (`testTag("btn_dialog_create_demo_stack")`, `R.string.create_demo_stack`).

### 3.3 Tagging Workspace (`ui/workspace/StackWorkspaceScreen.kt`, `ZoomableTaggingCanvas.kt`, `QuickCounterDialog.kt`) — Mockup `02`
- **Dark Studio Surface**: Keep the canvas area `#0B0C0E` and workspace chrome in tactile studio dark styling even when system light mode is active (wrap Workspace screen or apply dedicated dark studio scheme inside `StackWorkspaceScreen` so photos and tag contrast are always accurately judged).
- **Slim Top Bar**:
  - Navigation: Back `IconButton` (`testTag("btn_workspace_back")`).
  - Title (clickable to open Stack Settings): `stack.name` (`titleMedium`, 1 line) + compact subtitle `"${countOf(stack.images.size, "photo")} · ${countOf(stack.tags.size, "tag")}"` (`MonoTypography.small`, muted).
  - Actions:
    - Tonal/filled vermilion pill **`Export`** button with share icon (`testTag("export_sheet_button")`).
    - Overflow `⋮` `IconButton` (`testTag("workspace_overflow_button")`) opening `DropdownMenu` with:
      - `"Stack Settings"` (`testTag("stack_settings_button")`)
      - `"Sequence & Style"` (`testTag("config_sheet_button")`)
      - `"Gesture Guide"` (toggles compact gesture guide dialog/sheet)
- **Canvas HUD (`ZoomableTaggingCanvas.kt`)**:
  - Top-left floating frosted dark pill (`Color(0xB8111315)`): `"${photoIndex + 1} / ${totalPhotos} · ${activeImage.title}"` (when `photoOverlayLabel` is non-blank).
  - Top-right floating `ResetZoomChip` (`testTag("reset_zoom_button")`, `"2.4× · Fit"`), visible only when `isZoomedIn`.
  - Bottom-center floating status whisper inside canvas:
    - While dragging a tag: `"Dragging ${draggingTag.label} · Release to drop"` (plus crisp subtle white outer glow ring on the dragged badge in `TagBadgeVisual.kt`).
    - Otherwise, when `tags.isEmpty()` and `nextTagLabel != null`: `"Tap anywhere to place $nextTagLabel"` (auto-vanishes once a tag exists).
  - Remove the permanent `?` corner icon button (replaced by the empty-photo whisper + `⋮ → Gesture Guide`).
- **Thumb-Zone Bottom Command Dock** (`surfaceContainer`, `RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`, subtle top hairline `outlineVariant`, navigation-bar safe padding):
  - **Row 1 — Active Tag Stamper Bar**:
    - Left: Circular tonal `Undo` `IconButton` (`testTag("undo_button")`, enabled when `stack.tags.isNotEmpty()`).
    - Center: Integrated capsule container (`surfaceContainerHigh`, `CircleShape`) holding:
      - `−` step button (`testTag("btn_counter_minus")`, 48dp min touch target, TalkBack `"Decrease counter"`).
      - **Live Miniature Next-Tag Badge** (`testTag("next_tag_preview_chip")`, clickable → opens `QuickCounterDialog`): renders a compact miniature of `stack.nextFormattedLabel` styled with `stack.currentDefaultStyle` (shape, fill color, border, text color), scaled cleanly to fit max height `~30.dp` so the user literally sees the exact stamp they are about to drop! Set semantics `contentDescription = "Next tag ${stack.nextFormattedLabel}, edit counter"`.
      - `+` step button (`testTag("btn_counter_plus")`, 48dp min touch target, TalkBack `"Increase counter"`).
    - Right: Compact tonal pill `"Style"` (`testTag("btn_quick_style_customizer")`) showing a `10.dp` color dot of `stack.currentDefaultStyle.backgroundColorArgb` + sliders/palette icon + `"Style"` → opens `ConfigBottomSheet(initialTab = 1)`.
  - **Row 2 — Refined Photo Filmstrip**:
    - Rounded `4:3` thumbnails (`78.dp × 58.dp`, `RoundedCornerShape(12.dp)`), `testTag("filmstrip_image_${index + 1}")`.
    - Active thumbnail: `2.5.dp` vermilion ring + subtle top-right `⋯` frosted tap target (`testTag("btn_active_image_menu")`) opening `ImageActionsMenu` (in addition to long-press on any thumbnail!).
    - Bottom-right frosted dark chip with miniature `Icons.Outlined.Sell` (`10.dp`) + mono count `"$tagCount"` (tinted warm when `> 0`, muted when `0`). Drop the redundant `#1` corner badge to keep thumbnails clean and photo-first.
    - `+ Add` tile (`testTag("btn_filmstrip_add_images")`): dashed rounded border (`Canvas` dashed stroke), `+` icon + `"Add"`. **Behavior polish:** when `!demoAvailable` (release builds), clicking launches `onAddGalleryImages()` directly without an unnecessary 1-item dropdown! When `demoAvailable`, opens the 2-item dropdown (`From Gallery` / `Sample Photo`).
- **Quick Counter Sheet (`QuickCounterDialog.kt`)**:
  - Compact `ModalBottomSheet` (or polished rounded dialog) showing live large mono preview of the formatted label (`bag-06`), numeric `OutlinedTextField` (`testTag("input_quick_counter_value")`), quick jump chips (`Reset to 1`, `−5`, `−1`, `+1`, `+5`), and `Cancel` / `Set` (`testTag("btn_confirm_quick_counter")`).

### 3.4 Unified Config Sheet & Tag Inspector (`ConfigBottomSheet.kt`, `TagInspectorDialog.kt`, `RetroactiveDialogs.kt`) — Mockups `03` & `06`
- **`ConfigBottomSheet.kt`**:
  - Replace `PrimaryTabRow` with a reusable **Pill Segmented Control** (`Sequence` [`testTag("tab_increment_settings")`] │ `Style` [`testTag("tab_style_customizer")`]).
  - **Sequence Tab** (Mockup `06` left):
    - Pinned `UPCOMING SEQUENCE` stage (`surfaceContainerLowest`, `RoundedCornerShape(14.dp)`): displays the 4 upcoming tags as miniature styled pills separated by `→`. Attach `testTag("sequence_live_preview_text")` with `semantics { text = AnnotatedString(previewSequence.joinToString(" → ")) }` (or keep text cleanly testable so `ConfigBottomSheetTest` passes without brittle hacks).
    - 2-column `Prefix` (`input_prefix`) + `Suffix` (`input_suffix`, placeholder `"Optional"`).
    - 2-column `Next Value` (`input_next_counter`) + `Step` (`input_step_size`).
    - Quick step chips (`+1`, `+2`, `+5`, `+10`, `step_preset_$preset`).
    - `Format` section with 5 mono chips (`strategy_chip_${item.name}`).
    - Full-width pill CTA `"Save Sequence"` (`save_increment_config_button`).
  - **Style Tab** (Mockup `03` left):
    - Pinned live `TagBadgeVisual` stage (`surfaceContainerLowest`, `96.dp` height, subtle `"Live preview"` caption).
    - **Visual Shape Selector**: 5 equal-width rounded tiles (`shape_chip_${item.name}`), each drawing a clean custom miniature glyph of `Pill`, `Circle`, `Rect`, `Pin`, `Outline` above its short label!
    - Compact `Size` slider (`slider_tag_size`) + mono `%` label; `Opacity` slider (`slider_tag_opacity`) + mono `%` label.
    - **Unified Color Picker**: Inline 3-way segmented pill (`Fill` │ `Text` │ `Border`) controlling which property the single horizontal row of `TagPresetColors` edits! Keep swatch tags `bg_color_swatch_$index`, `text_color_swatch_$index`, `border_color_swatch_$index` based on active target tab.
    - Full-width pill CTA `"Apply Style"` (`save_apply_style_button`).
- **`TagInspectorDialog.kt`** (Mockup `03` right):
  - Upgrade editor from `AlertDialog` to a compact `ModalBottomSheet` (with a lighter scrim ~`Color.Black.copy(alpha = 0.35f)` so the photo and highlighted tag remain clearly visible above!).
  - Header row: live miniature badge preview of `labelText` + styled pill chip `"${deletePrompt.matchingTagCount}× across ${countOf(deletePrompt.matchingPhotoCount, "photo")}"` (shown when `deletePrompt.hasDuplicates`, or `"${deletePrompt.matchingTagCount}× on this photo"` when `matchingPhotoCount == 1`) + red-tinted circular/rounded Trash `IconButton` (`testTag("btn_delete_tag")`).
  - `Tag Label` field (`input_edit_tag_label`), 5 visual shape icon tiles, compact `Size` slider + `%` readout, single horizontal `Colors` swatch row (`inspector_bg_swatch_$index`), bottom row `Cancel` + `"Save Changes"` (`btn_save_tag_edits`).
  - Delete confirmation step (`DeleteTagConfirmationDialog`): preserve **all** existing test tags (`btn_delete_and_renumber`, `btn_delete_keep_labels`, `btn_delete_all_and_renumber`, `btn_delete_all_keep_labels`, `btn_delete_single_tag`), exact titles/messages checked by `TagInspectorDialogTest`, upgraded with modern option cards and crisp destructive hierarchy.
- **`RetroactiveDialogs.kt`**:
  - Refresh `RetroactiveStyleConfirmationDialog` and `RetroactiveSequenceConfirmationDialog` with the new tonal surface hierarchy, pill variation badges in the multi-variation card, and full-width pill action buttons while keeping every existing `testTag` and `rememberSaveable` saver intact.

### 3.5 Export Sheet, Stack Settings Sheet & Secondary Dialogs — Mockups `04` & `06`
- **`ExportBottomSheet.kt`** (Mockup `04` right):
  - Header: `"Export"` + muted stack-name pill.
  - **Scope Segmented Control**: `"Current Photo (1)"` │ `"All Photos (${stack.images.size})"` (defaults to `All Photos` when `stack.images.size > 1`, or `Current Photo` when 1 photo — with `rememberSaveable`).
  - Section `"ANNOTATED IMAGES"`:
    - Primary tinted rich action card: Download icon badge + `"Save to Gallery"` + dynamic subtitle (e.g. `"3 annotated JPEGs · Metadata stripped"` or `"Includes EXIF"` driven by `keepPhotoMetadata` from `SettingsRepository`, wired cleanly into `WorkspaceViewModel` via `AppContainer`) + chevron. Test tag switches cleanly between `btn_export_gallery_current` and `btn_export_gallery_all` based on selected scope.
    - Neutral elevated action card: Share icon badge + `"Share Photos"` / `"Share Photo"` + `"Send via Messages, Mail, or Files"` + chevron (`btn_share_current_image` / `btn_share_entire_stack`).
  - Section `"REPORT"`:
    - Neutral elevated action card: Document icon badge + `"Export CSV Summary"` + `"${countOf(stack.tags.size, "tag")} across ${countOf(stack.images.size, "photo")} · Spreadsheet-ready"` (`btn_export_csv_report`, disabled with muted look when `stack.tags.isEmpty()`).
  - Busy state: clean centered progress card with `CircularProgressIndicator` + `"Rendering export…"`.
- **`StackSettingsDialog.kt`** (Mockup `06` right):
  - Upgrade from `AlertDialog` to `ModalBottomSheet`.
  - Header `"Stack Settings"` + `×` button.
  - `Stack Name` input (`input_stack_settings_name`).
  - Grouped `"RETROACTIVE DEFAULTS"` card (`surfaceContainerHigh`, `RoundedCornerShape(16.dp)`):
    - `"When changing style"` → compact 3-way pill segmented control: `Ask` (`radio_retro_pref_ASK_ALWAYS`) │ `Future` (`radio_retro_pref_APPLY_TO_NEW_ONLY`) │ `All` (`radio_retro_pref_APPLY_TO_ALL_EXISTING`).
    - Hairline divider.
    - `"When changing sequence"` → compact 3-way pill segmented control (`radio_retro_seq_pref_*`).
  - Tinted **Danger Zone** card (`errorContainer`, `1.dp` muted red border, shown when `stack.tags.isNotEmpty()`): `"Clear All Tags"` + `"Removes ${countOf(stack.tags.size, "tag")} and resets counter"` + inline 2-step confirmation button (`btn_prompt_clear_tags` → `btn_confirm_clear_tags`).
  - Footer: `Cancel` + `"Save"` (`btn_save_stack_settings`).
- **`RemoveImageDialog.kt` & `PhotoImportProgressDialog.kt`**:
  - Polish typography, spacing, rounded surfaces, and pill buttons while preserving every existing `testTag` and behavior.

### 3.6 App Settings Screen (`ui/settings/SettingsScreen.kt`) — Mockup `05`
- Clean TopAppBar (`btn_settings_back` + `"Settings"`).
- Grouped tonal cards (`surfaceContainerLow`, `RoundedCornerShape(20.dp)`, `1.dp` `outlineVariant` border, `widthIn(max = 680.dp)`):
  - Section `"EXPORT & PRIVACY"`: Card containing leading shield/photo-metadata icon in `primaryContainer` circle + `"Keep photo metadata on export"` + EXIF description + `Switch` (`switch_keep_photo_metadata`).
  - Section `"IMPORT RESOLUTION"`: Card with top helper note (`"Max long-edge size for newly imported photos."`) + 3 selectable rows separated by hairline dividers (`radio_import_size_2048`, `radio_import_size_3072`, `radio_import_size_4096`):
    - `2048 px` (mono) · `"Compact · Smaller storage"`
    - `3072 px` (mono) + `"Default"` vermilion pill · `"Balanced · Sharp detail & fast export"`
    - `4096 px` (mono) · `"Maximum · Best for dense wide shots"`
    - Selected row gets a subtle `primaryContainer` tint and filled check/radio indicator.
  - Bottom quiet tonal card (`surfaceContainer`, `RoundedCornerShape(16.dp)`): Lock icon + `"100% Offline"` + `"Your photos and tags stay strictly on this device. No network access or cloud uploads."`

---

## 4. Non-Negotiable Engineering Guardrails (from `AGENTS.md`)

1. **ArchitectureBoundaryTest**: Files under `ui/**` MAY ONLY import `me.azraftaohid.stacktagger.{domain,ui}.*`, `me.azraftaohid.stacktagger.R`, `androidx.{compose,activity,lifecycle,navigation}.*`, `coil.*`, `kotlinx.coroutines.*`, `kotlin.*`, `java.util.*`, `java.io.File`, `android.net.Uri`, `android.content.{Context,Intent,ActivityNotFoundException}`. Do **not** import `android.graphics.*`, `androidx.core.*`, `data.*`, etc. in `ui/**`.
2. **Kotlin <= 2.0 syntax**: Detekt 1.23.8 fails to parse Kotlin 2.1/2.2 syntax features (guard conditions in `when`, multi-dollar string interpolation, non-local `break`/`continue`).
3. **Zero gate debt**: Never add `@Suppress`, Lint `disable`, Detekt baseline entries, or `@Ignore`. Delete unused resources immediately (e.g., `img_hero_stacktagger.webp`).
4. **No locale-less `String.format`**: Always pass an explicit `Locale` (`Locale.ROOT` for numbers/zoom/CSV, `Locale.getDefault()` for human dates).
5. **Debug-only demo isolation**: Keep all demo copy in `app/src/debug/res/values/strings.xml`; `src/main` keeps empty/neutral defaults. Compose demo actions only when `demoAvailable == true`.
6. **Performance invariants**: Keep `key(tag.id)`, read `zoomScale`/`panOffset` only inside `Modifier.offset {}` / `graphicsLayer {}` lambdas, measure labels once with `rememberMeasuredTag`.
7. **Process death**: Keep `SavedStateHandle` drafts (`Home` new-stack draft, `Workspace` `selectedImageId`) and `rememberSaveable` for sheet/dialog drafts & zoom/pan state.
