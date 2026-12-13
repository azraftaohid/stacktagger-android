# StackTagger — Home Stack Card Redesign Specification (Concept D)

> **Branch:** `feat/ui-overhaul`
> **Parent Spec:** [`DESIGN_SPEC.md`](./DESIGN_SPEC.md)
> **Reference Mockup:** [`mockups/07-home-header-first-cards.jpg`](./mockups/07-home-header-first-cards.jpg)
> **Implementation Prompt:** [`HOME_CARD_REDESIGN_PROMPT.md`](./HOME_CARD_REDESIGN_PROMPT.md)

This addendum refines the populated **Stacks Home** screen (`ui/home/StacksHomeScreen.kt`) within the existing **Tactile Studio (Dark)** and **Daylight Field (Light)** design system.

---

## 1. Problems Solved

1. **Empty margin above card cover image:** The previous `StackSummaryCard` applied `padding(10.dp)` around `CoverCollage` (`RoundedCornerShape(14.dp)` inside a `20.dp` card), leaving an awkward empty strip between the top of the card and the photo on real phones.
2. **Cramped `⋮` menu vs. `tags` badge:** Floating `StackCardMenu` (`48.dp` `IconButton`) at `TopEnd` over a two-line footer left ~`2.dp` visual clearance above `CountPill("… tags")` and caused overlapping touch targets.
3. **Redundant `" · Offline"` top-bar suffix:** Following removal of the Settings offline card (`5c27579`), the populated Home top bar subtitle simplifies from `"3 stacks · Offline"` to `"3 stacks"`.

---

## 2. Visual Reference

![Home — Header-First Cards (Dark & Light)](./mockups/07-home-header-first-cards.jpg)

---

## 3. Exact Component Specification

### 3.1 Top App Bar (Populated State)
- **Title `Column`** (`hasStacks == true`):
  - Line 1: `"Stacks"` — `MaterialTheme.typography.headlineMedium` (`SpaceGrotesk` Bold, 24sp).
  - Line 2: `countOf(stacks.size, "stack")` (e.g., `"1 stack"`, `"3 stacks"`) — `MaterialTheme.typography.bodySmall` (`PlusJakartaSans` 12sp), `MaterialTheme.colorScheme.onSurfaceVariant`. **Do not append `" · Offline"`.**
- **Empty state TopAppBar**, **Settings `FilledTonalIconButton`** (`testTag("btn_open_settings")`), and **Extended FAB** (`testTag("fab_new_stack")`) remain unchanged.

### 3.2 `StackSummaryCard` — Header-First Anatomy

```text
┌─────────────────────────────────────────────┐  Card: RoundedCornerShape(20.dp)
│  Terminal B · Luggage Audit             ⋮   │  surfaceContainerLow + 1.dp outlineVariant
│  Dec 13, 14:20                              │  Header Row (start 16.dp, end 4.dp, top 12.dp, bottom 10.dp)
├──────────────────────────┬──────────────────┤  1.dp outlineVariant hairline
│                          │                  │
│         Hero 60%         ├──────────────────┤  Edge-to-edge CoverCollage (136.dp tall, 0.dp horizontal inset)
│                          │             [+2] │  3.dp internal gutters, sharp outer corners
├──────────────────────────┴──────────────────┤  1.dp outlineVariant hairline
│  [ 5 photos ]  [ 12 tags ]               ›  │  Bottom Stat Bar (horizontal 14.dp, vertical 10.dp)
└─────────────────────────────────────────────┘
```

#### Outer Card Shell
- `Card` with `onClick = onClick`, `shape = MaterialTheme.shapes.large` (`20.dp`), `containerColor = MaterialTheme.colorScheme.surfaceContainerLow`, `border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)`, `Modifier.fillMaxWidth().testTag("stack_card_${stack.id}")`.
- Inner `Column(modifier = Modifier.fillMaxWidth())` with **no outer `padding(10.dp)`**.

#### Zone 1 — Card Header Row
- `Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 10.dp))`
  - **Left `Column`** (`Modifier.weight(1f)`, `verticalArrangement = Arrangement.spacedBy(2.dp)`):
    - Stack name: `Text(text = stack.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)`
    - Formatted date: `Text(text = formattedDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)` (preserving explicit `Locale.getDefault()`).
  - **Right `StackCardMenu`**:
    - Standard `48.dp` `IconButton` (`testTag("stack_menu_${stack.id}")`, `contentDescription = "Actions for ${stack.name}"`) naturally vertically centered in the header row.
    - Remove all manual overlay/offset hacks (`Box`, `MenuOffsetX`, `MenuOffsetY`, `MenuTitleClearance`).
    - `DropdownMenu` retains `"Delete Stack"` (`testTag("delete_stack_${stack.id}")`, `Icons.Outlined.DeleteOutline`, `MaterialTheme.colorScheme.error`).

#### Zone 2 — Full-Width Edge-to-Edge `CoverCollage`
- Framed top and bottom by `HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)` so bright photos in Daylight Field (Light) and dark photos in Tactile Studio (Dark) maintain clean edges against the header and stat bar.
- Container: `Box(modifier = Modifier.fillMaxWidth().height(136.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh))` — **full-bleed edge-to-edge width (`0.dp` horizontal padding, no inner rounded clip)**.
- Adaptive tile rules (unchanged semantics, `3.dp` internal gutters):
  - `paths.isEmpty()`: neutral `surfaceContainerHigh` band.
  - `paths.size == 1`: single full-bleed `CoverTile`.
  - `paths.size == 2`: 50 / 50 horizontal split (`weight(1f)` each).
  - `paths.size >= 3`: `60%` hero tile left + `40%` right column of 2 stacked tiles; if `imageCount > 3`, overlay `"+${imageCount - 3}"` pill (`MonoTypography.small`, `Color.White`, `CircleShape`, `FrostedOverlay`, `padding(horizontal = 8.dp, vertical = 3.dp)`) at `Alignment.BottomEnd` with `padding(8.dp)`.

#### Zone 3 — Dedicated Bottom Stat Bar
- `Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp))`
  - `CountPill`: `countOf(stack.imageCount, "photo")` — `secondaryContainer` / `onSecondaryContainer`, `MonoTypography.small`, `CircleShape`, `padding(horizontal = 9.dp, vertical = 4.dp)`.
  - `CountPill`: `countOf(stack.tagCount, "tag")` — `primaryContainer` / `onPrimaryContainer`, `MonoTypography.small`, `CircleShape`, `padding(horizontal = 9.dp, vertical = 4.dp)`.
  - `Spacer(modifier = Modifier.weight(1f))`
  - Trailing navigation cue: `Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))` (decorative only — `contentDescription = null`, as the whole card is clickable).

---

## 4. Token & Invariant Checklist

- **Colors:** Uses only existing `MaterialTheme.colorScheme` slots (`surfaceContainerLow`, `surfaceContainerHigh`, `outlineVariant`, `onSurface`, `onSurfaceVariant`, `secondaryContainer`, `onSecondaryContainer`, `primaryContainer`, `onPrimaryContainer`, `error`) and `FrostedOverlay`. Zero hardcoded hex colors.
- **Typography:** Uses existing `headlineMedium`, `titleMedium`, `bodySmall`, and `MonoTypography.small`.
- **Icons:** Uses `Icons.AutoMirrored.Rounded.KeyboardArrowRight` (already used in `ExportBottomSheet.kt`; no new dependencies).
- **Accessibility & Touch Targets:**
  - `stack_menu_${stack.id}` keeps its full `48.dp × 48.dp` touch target cleanly isolated in the top header row, separated from the `CountPill` row by the entire `136.dp` cover collage (`> 140.dp` vertical separation).
  - Card width remains capped at `widthIn(max = 680.dp)` on tablets/wide viewports.
- **Test Tags (all preserved):**
  - `btn_open_settings`, `fab_new_stack`, `stack_card_${stack.id}`, `stack_menu_${stack.id}`, `delete_stack_${stack.id}`, `btn_empty_choose_photos`, `btn_empty_create_demo`.
