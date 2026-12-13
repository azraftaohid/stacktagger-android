# StackTagger

**Number items across many photos with one shared counter.** StackTagger is an offline Android app for counting and labeling things that span several pictures, such as luggage on a rack, boxes in a move or pallets in a warehouse. Group the photos into a **stack** and tap each item to tag it (`bag-01`, `bag-02`, …). The count continues from photo to photo and never restarts. When you're done, export annotated images or a CSV inventory.

| Stacks | Tagging | Styles | Export |
| :---: | :---: | :---: | :---: |
| <img src="docs/mockups/01-home-stacks.jpg" alt="Stacks Home" width="210" /> | <img src="docs/mockups/02-workspace-tagging.jpg" alt="Tagging Workspace" width="210" /> | <img src="docs/mockups/03-tag-style-sheet.jpg" alt="Tag Style Sheet" width="210" /> | <img src="docs/mockups/04-export-sheet.jpg" alt="Export Sheet" width="210" /> |

## Features

- **Stacks:** the home screen shows each stack with a photo collage and its photo and tag counts. You can add photos to a stack at any time.
- **Tagging:** tap to place the next tag, drag to move it, pinch to zoom. Step or jump the counter, undo, or give any tag a custom label. When you delete a tag, you choose whether the higher numbers shift down to close the gap.
- **Sequence & style:** formats `01`, `001`, `1`, `A` or `a`, with a prefix, suffix, start value and step. Five tag shapes, with adjustable size, opacity and colors.
- **Export:** save annotated JPEGs to the gallery, share them, or export a spreadsheet-ready CSV listing every tag.
- **Private:** fully offline, with no internet, storage, camera or location permissions. Exported photos have their metadata (EXIF) removed unless you turn on *Keep photo metadata on export* in Settings.

## Install

Requires Android 10 or newer.

1. Download the newest `.apk` from [**Releases**](https://github.com/azraftaohid/stacktagger-android/releases).
2. Open it on your phone. If Android asks, allow installing unknown apps.

To update, install the newer APK over the old one. Your stacks are kept.

StackTagger is in **beta**. Please report problems on the [issue tracker](https://github.com/azraftaohid/stacktagger-android/issues).

## Quick start

1. Tap **New Stack**, enter a name and a label prefix (for example `bag-`), and pick photos.
2. Tap each item to tag it. The bar at the bottom shows the next label.
3. Switch photos from the thumbnail strip, and the numbering carries on.
4. Tap **Export** to save, share or create the CSV.

## Local development

Requires JDK 21 and the Android SDK. The app is built with Kotlin, Jetpack Compose and Room.

```bash
./gradlew assembleDebug        # debug APK; installs as "StackTagger [Dev]" next to the release app
./gradlew testDebugUnitTest    # unit and Robolectric tests
./gradlew spotlessCheck detekt lintDebug testDebugUnitTest assembleDebug   # pre-commit check
```

`scripts/install-debug.sh` builds, installs and launches the debug app on a connected device. Debug builds also offer sample content. Release builds are signed only when `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` are set. Contributors should read [`AGENTS.md`](AGENTS.md).
