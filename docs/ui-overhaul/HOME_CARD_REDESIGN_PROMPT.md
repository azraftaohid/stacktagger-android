# Home Stack Card Redesign — Implementation Prompt (Claude Opus 5.5)

> **Branch:** `feat/ui-overhaul`
> **Design Spec:** [`HOME_CARD_REDESIGN_SPEC.md`](./HOME_CARD_REDESIGN_SPEC.md) (and parent [`DESIGN_SPEC.md`](./DESIGN_SPEC.md))
> **Reference Mockup:** [`mockups/07-home-header-first-cards.jpg`](./mockups/07-home-header-first-cards.jpg)

Feed the prompt below directly to **Claude Opus 5.5** in a single session. It updates the populated Stacks Home screen to the approved **Concept D (Header-First Card + Pill Strip)** design, removes the `" · Offline"` top-bar suffix, updates and expands unit tests, passes the mandatory Gradle commit gate, and lands one clean atomic commit.

---

## Prompt — Redesign Home Stack Cards (Concept D) & Drop Top-Bar "Offline" Suffix

```text
You are implementing the approved Concept D ("Header-First Card + Pill Strip") redesign for the StackTagger Home screen on branch `feat/ui-overhaul`.

### Required reading (do this first)
1. Read `AGENTS.md` (all sections, especially §2 Build & Verify Gates, §3 Architecture & Kotlin ≤ 2.0 Detekt constraint, §4 Product Invariants, §5 Change Discipline, §6 Hard Boundaries).
2. Read `docs/ui-overhaul/HOME_CARD_REDESIGN_SPEC.md` in full.
3. Visually inspect the finalized reference mockup:
   - `docs/ui-overhaul/mockups/07-home-header-first-cards.jpg`
4. Read the existing files in scope:
   - `app/src/main/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreen.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreenTest.kt`
   - `app/src/test/java/me/azraftaohid/stacktagger/ui/WorkspaceSmokeTest.kt` (read-only check to confirm no assertion breaks)

### Goal
Fix two real-device layout issues on the populated Stacks Home screen (`StacksHomeScreen.kt`) and clean up the top-bar subtitle:
1. Replace the inset-collage card layout (which left an awkward 10dp empty strip above the cover photo and cramped the `⋮` overflow button ~2dp above the `tags` pill) with the **Header-First Card** layout shown in `docs/ui-overhaul/mockups/07-home-header-first-cards.jpg`:
   - Top header row: stack title + formatted date on the left, vertically centered `⋮` overflow `IconButton` on the right.
   - Middle band: 100% full-width edge-to-edge `CoverCollage` (`136.dp` tall, framed by `1.dp` `outlineVariant` hairlines top and bottom, no horizontal padding, no inner rounded clip).
   - Bottom stat strip: left-aligned `photos` and `tags` `CountPill`s with a subtle trailing `KeyboardArrowRight` chevron (`›`) on the right.
2. Remove `" · Offline"` from the populated TopAppBar subtitle so it reads strictly `countOf(stacks.size, "stack")` (e.g., `"3 stacks"`).

### Scope (touch ONLY these files)
- `app/src/main/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreen.kt`
- `app/src/test/java/me/azraftaohid/stacktagger/ui/home/StacksHomeScreenTest.kt`

**Untouched:** `StacksHomeViewModel.kt`, `CreateStackDialog.kt`, `DeleteStackDialog.kt`, `EmptyStacksIllustration.kt`, `ui/theme/**`, `ui/workspace/**`, `ui/settings/**`, `domain/`, `data/`, `res/`, `build.gradle.kts`, and `docs/`.

### Exact implementation requirements

1. **TopAppBar subtitle (`StacksHomeScreen.kt`)**:
   - In the `if (hasStacks)` branch of `TopAppBar`, change the subtitle `Text` from:
     `text = "${countOf(stacks.size, "stack")} · Offline"`
     to:
     `text = countOf(stacks.size, "stack")`
   - Keep `"Stacks"` (`headlineMedium`), the empty-state title (`Sell` icon + `R.string.app_name`), the Settings `FilledTonalIconButton` (`testTag("btn_open_settings")`), and the `ExtendedFloatingActionButton` (`testTag("fab_new_stack")`) unchanged.

2. **`StackSummaryCard` (`StacksHomeScreen.kt`)**:
   - Remove the obsolete manual menu-offset constants and comment: `MenuOffsetX`, `MenuOffsetY`, `MenuTitleClearance` (and any now-unused imports such as `offset` or `RoundedCornerShape` if no longer referenced in the file).
   - Keep the outer `Card` intact:
     - `onClick = onClick`
     - `shape = MaterialTheme.shapes.large` (`20.dp`)
     - `colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)`
     - `border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)`
     - `modifier = Modifier.fillMaxWidth().testTag("stack_card_${stack.id}")`
   - Inside `Card`, use `Column(modifier = Modifier.fillMaxWidth())` with **zero outer padding**, containing three stacked zones:
     a. **Header Row**:
        - `Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 10.dp))`
        - Left `Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f))`:
          - `Text(text = stack.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)`
          - `Text(text = formattedDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)`
            (Keep explicit `Locale.getDefault()` in `String.format`.)
        - Right: `StackCardMenu(stack = stack, onDelete = onDelete)` — standard `48.dp` `IconButton` with `testTag("stack_menu_${stack.id}")` and `contentDescription = "Actions for ${stack.name}"`. You may make `modifier: Modifier = Modifier` optional on `StackCardMenu`. Preserve the `"Delete Stack"` `DropdownMenuItem` (`testTag("delete_stack_${stack.id}")`, error tint, `Icons.Outlined.DeleteOutline`).
     b. **Edge-to-Edge Cover Collage Band**:
        - `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)` above and below `CoverCollage`.
        - Update `CoverCollage(paths: List<String>, imageCount: Int)`:
          - Height `136.dp`, `Modifier.fillMaxWidth().height(136.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh)` — **no `.clip(RoundedCornerShape(...))`** so the collage spans cleanly edge-to-edge across the card.
          - Preserve `gutter = 3.dp` and the exact 0 / 1 / 2 / 3+ adaptive layouts (`COLLAGE_HERO_FRACTION = 0.6f`, `COLLAGE_SIDE_FRACTION = 0.4f`, `COLLAGE_TILE_LIMIT = 3`).
          - Keep the `"+${imageCount - COLLAGE_TILE_LIMIT}"` frosted pill (`FrostedOverlay`, `MonoTypography.small`, `Color.White`, `CircleShape`) aligned `Alignment.BottomEnd` with `padding(8.dp)`.
     c. **Bottom Stat Bar**:
        - `Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp))`
        - `CountPill(text = countOf(stack.imageCount, "photo"), container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer)`
        - `CountPill(text = countOf(stack.tagCount, "tag"), container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer)`
        - `Spacer(modifier = Modifier.weight(1f))`
        - `Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))`
          (Import `androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight`, which is already available and used in `ExportBottomSheet.kt`.)

3. **Guardrails & Code Quality**:
   - Follow `ArchitectureBoundaryTest` import rules strictly (only allowed `ui/**` imports).
   - Do NOT use Kotlin > 2.0 syntax features (Detekt 1.23.8 cannot parse them).
   - Do NOT add any `@Suppress`, lint disable, detekt baseline, or hardcoded hex colors.
   - Keep `EmptyStacksState`, `DemoStackOutlinedButton`, `StacksHomeRoute`, and `CountPill` clean and unchanged.

4. **Unit Tests (`StacksHomeScreenTest.kt`)**:
   - Update the existing populated-state subtitle assertion from `"2 stacks · Offline"` to `"2 stacks"`, and explicitly assert `"2 stacks · Offline"` does not exist (`assertDoesNotExist()`).
   - Add a layout-geometry test verifying the Concept D fixes on the `w411dp-h891dp` Robolectric device:
     - The card's overflow menu button (`stack_menu_s1`) sits in the top header **above** the `"3 tags"` pill, with generous vertical separation (`tagsBounds.top - menuBounds.bottom >= 100.dp`, guaranteeing zero overlap or crowding between `⋮` and the `tags` badge).
     - The `"1 photo"` and `"3 tags"` pills sit left-aligned in the bottom stat strip (on the same row, `"1 photo"` strictly to the left of `"3 tags"`).
   - Verify all existing tests in `StacksHomeScreenTest` and `WorkspaceSmokeTest` pass without modification to `WorkspaceSmokeTest`.

### Verification & Commit
1. Run formatting:
   `./gradlew spotlessApply`
2. Run the full commit gate (per `AGENTS.md` §2; no resources/manifest/Room/build files changed):
   `./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug`
3. Verify zero new warnings, zero suppressions, and 100% passing unit tests (including `ArchitectureBoundaryTest`, `StacksHomeScreenTest`, and `WorkspaceSmokeTest`).
4. Commit on `feat/ui-overhaul` with message:
   `feat(ui): redesign home stack cards with header-first layout and drop offline subtitle`
5. Report the commit hash, files changed, exact gate output summary, and any deviations. Do not push.
```
