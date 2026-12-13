package me.azraftaohid.stacktagger.ui.workspace

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.CanvasDeep
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme

/** Frosted dark fill of the small chips that sit over photos. */
private val FrostedChip = Color(0xCC111315)

/** Warm tint of a filmstrip tag count above zero. */
private val TaggedCountTint = Color(0xFFFFB59B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StackWorkspaceScreen(
    stack: ImageStack,
    activeImage: StackImage,
    activeImageTags: List<TagItem>,
    tagCountsByImageId: Map<String, Int>,
    demoAvailable: Boolean,
    onBack: () -> Unit,
    onSelectImage: (String) -> Unit,
    onAddGalleryImages: () -> Unit,
    onAddDemoAngle: () -> Unit,
    onRemoveImage: (imageId: String) -> Unit,
    onPlaceTagAtNormalized: (Float, Float) -> Unit,
    onUndoLastTag: () -> Unit,
    onTagClicked: (TagItem) -> Unit,
    onTagMoved: (String, Float, Float) -> Unit,
    onOpenConfigSheet: (initialTab: Int) -> Unit,
    onOpenStackSettings: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onAdjustCounterStep: (Int) -> Unit,
    onSetCounterDirect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var showQuickCounterDialog by rememberSaveable { mutableStateOf(false) }
    var showGestureGuide by rememberSaveable { mutableStateOf(false) }

    val photoIndex = stack.images.indexOfFirst { it.id == activeImage.id }
    val photoOverlayLabel = if (photoIndex >= 0) {
        "${photoIndex + 1} / ${stack.images.size} · ${activeImage.title}"
    } else {
        activeImage.title
    }

    DarkStudioStatusBar()

    // The workspace is a studio: photos and tag colors are judged against a dark surround
    // whatever the system theme is.
    StackTaggerTheme(darkTheme = true) {
        if (showQuickCounterDialog) {
            QuickCounterDialog(
                currentCounterValue = stack.currentCounterValue,
                formattedPreview = stack.nextFormattedLabel,
                onDismiss = { showQuickCounterDialog = false },
                onConfirmCounter = onSetCounterDirect,
                incrementConfig = stack.incrementConfig
            )
        }
        if (showGestureGuide) {
            GestureGuideDialog(onDismiss = { showGestureGuide = false })
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = CanvasDeep,
            topBar = {
                WorkspaceTopBar(
                    stack = stack,
                    onBack = onBack,
                    onOpenStackSettings = onOpenStackSettings,
                    onOpenConfigSheet = { onOpenConfigSheet(0) },
                    onOpenExportSheet = onOpenExportSheet,
                    onOpenGestureGuide = { showGestureGuide = true }
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 10.dp)
                    ) {
                        StamperRow(
                            stack = stack,
                            onUndoLastTag = onUndoLastTag,
                            onOpenQuickCounter = { showQuickCounterDialog = true },
                            onAdjustCounterStep = onAdjustCounterStep,
                            onOpenStyleTab = { onOpenConfigSheet(1) }
                        )
                        BottomImageFilmstrip(
                            stack = stack,
                            activeImageId = activeImage.id,
                            tagCountsByImageId = tagCountsByImageId,
                            demoAvailable = demoAvailable,
                            onSelectImage = onSelectImage,
                            onAddGalleryImages = onAddGalleryImages,
                            onAddDemoAngle = onAddDemoAngle,
                            onRemoveImage = onRemoveImage
                        )
                    }
                }
            }
        ) { innerPadding ->
            ZoomableTaggingCanvas(
                activeImage = activeImage,
                tags = activeImageTags,
                onPlaceTagAtNormalized = onPlaceTagAtNormalized,
                onTagClicked = onTagClicked,
                onTagMoved = onTagMoved,
                photoOverlayLabel = photoOverlayLabel,
                nextTagLabel = stack.nextFormattedLabel,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspaceTopBar(
    stack: ImageStack,
    onBack: () -> Unit,
    onOpenStackSettings: () -> Unit,
    onOpenConfigSheet: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onOpenGestureGuide: () -> Unit
) {
    var showOverflow by remember { mutableStateOf(false) }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("btn_workspace_back")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
        },
        title = {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Stack settings",
                        onClick = onOpenStackSettings
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stack.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${countOf(stack.images.size, "photo")} · " +
                        countOf(stack.tags.size, "tag"),
                    style = MonoTypography.small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        actions = {
            Button(
                onClick = onOpenExportSheet,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("export_sheet_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.export_stack),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Box {
                IconButton(
                    onClick = { showOverflow = true },
                    modifier = Modifier.testTag("workspace_overflow_button")
                ) {
                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                    DropdownMenuItem(
                        text = { Text("Stack Settings") },
                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                        onClick = {
                            showOverflow = false
                            onOpenStackSettings()
                        },
                        modifier = Modifier.testTag("stack_settings_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.configure_tags)) },
                        leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                        onClick = {
                            showOverflow = false
                            onOpenConfigSheet()
                        },
                        modifier = Modifier.testTag("config_sheet_button")
                    )
                    DropdownMenuItem(
                        text = { Text("Gesture Guide") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null)
                        },
                        onClick = {
                            showOverflow = false
                            onOpenGestureGuide()
                        },
                        modifier = Modifier.testTag("menu_gesture_guide")
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

/** Compact reference of the canvas gestures, opened from the overflow menu. */
@Composable
private fun GestureGuideDialog(onDismiss: () -> Unit) {
    val gestures = listOf(
        "Tap" to "Place the next tag",
        "Tap tag" to "Edit or delete it",
        "Hold & drag" to "Move a tag",
        "Pinch" to "Zoom in and out"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gesture Guide") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                gestures.forEach { (gesture, action) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = CircleShape,
                            modifier = Modifier.width(104.dp)
                        ) {
                            Text(
                                text = gesture,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = action, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("btn_gesture_guide_done")) {
                Text("Got it")
            }
        },
        modifier = Modifier.testTag("dialog_gesture_guide")
    )
}

/** Dock row 1: undo, the `−` / next-tag / `+` counter capsule, and the Style shortcut. */
@Composable
private fun StamperRow(
    stack: ImageStack,
    onUndoLastTag: () -> Unit,
    onOpenQuickCounter: () -> Unit,
    onAdjustCounterStep: (Int) -> Unit,
    onOpenStyleTab: () -> Unit
) {
    val canUndo = stack.tags.isNotEmpty()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // A 42 dp tonal circle centred in a 48 dp touch target.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = canUndo, role = Role.Button, onClick = onUndoLastTag)
                .testTag("undo_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = stringResource(R.string.undo_last_tag),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(20.dp)
                        .alpha(if (canUndo) 1f else 0.38f)
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            ) {
                CounterStepButton(
                    symbol = "−",
                    description = "Decrease counter",
                    onClick = { onAdjustCounterStep(-1) },
                    modifier = Modifier.testTag("btn_counter_minus")
                )
                NextTagMiniBadge(
                    label = stack.nextFormattedLabel,
                    style = stack.currentDefaultStyle,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Edit counter",
                            onClick = onOpenQuickCounter
                        )
                        .semantics { contentDescription = "Next tag ${stack.nextFormattedLabel}" }
                        .testTag("next_tag_preview_chip")
                )
                CounterStepButton(
                    symbol = "+",
                    description = "Increase counter",
                    onClick = { onAdjustCounterStep(1) },
                    modifier = Modifier.testTag("btn_counter_plus")
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Edit tag style",
                    onClick = onOpenStyleTab
                )
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .testTag("btn_quick_style_customizer")
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(stack.currentDefaultStyle.backgroundColorArgb))
            )
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Style",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * A `−`/`+` counter button: the glyph stays small, the touch target is 48 dp, and TalkBack
 * reads [description] as a button instead of the bare symbol.
 */
@Composable
private fun CounterStepButton(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

/** Dock row 2: one thumbnail per photo, then the `+ Add` tile. */
@Composable
private fun BottomImageFilmstrip(
    stack: ImageStack,
    activeImageId: String,
    tagCountsByImageId: Map<String, Int>,
    demoAvailable: Boolean,
    onSelectImage: (String) -> Unit,
    onAddGalleryImages: () -> Unit,
    onAddDemoAngle: () -> Unit,
    onRemoveImage: (imageId: String) -> Unit
) {
    // The photo whose actions menu is open.
    var menuImageId by remember { mutableStateOf<String?>(null) }
    val canRemoveImages = stack.images.size > 1

    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(stack.images, key = { _, item -> item.id }) { index, img ->
            Box {
                FilmstripThumbnail(
                    image = img,
                    index = index,
                    isSelected = img.id == activeImageId,
                    tagCount = tagCountsByImageId[img.id] ?: 0,
                    onSelect = { onSelectImage(img.id) },
                    onOpenMenu = { menuImageId = img.id }
                )
                ImageActionsMenu(
                    expanded = menuImageId == img.id,
                    canRemove = canRemoveImages,
                    onRemove = {
                        menuImageId = null
                        onRemoveImage(img.id)
                    },
                    onDismiss = { menuImageId = null }
                )
            }
        }

        item {
            AddImagesTile(
                demoAvailable = demoAvailable,
                onAddGalleryImages = onAddGalleryImages,
                onAddDemoAngle = onAddDemoAngle
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilmstripThumbnail(
    image: StackImage,
    index: Int,
    isSelected: Boolean,
    tagCount: Int,
    onSelect: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(78.dp)
            .height(58.dp)
            .clip(shape)
            .background(CanvasDeep)
            .combinedClickable(
                onLongClickLabel = "Photo actions",
                onLongClick = onOpenMenu,
                onClick = onSelect
            )
            // One announcement per thumbnail, e.g. "Photo 2, 3 tags"; the image and the
            // count chip add nothing of their own.
            .semantics {
                contentDescription = "${image.title}, ${countOf(tagCount, "tag")}"
                selected = isSelected
            }
            .testTag("filmstrip_image_${index + 1}")
    ) {
        AsyncImage(
            model = File(image.localPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Drawn over the photo so the crop never covers the ring.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = shape
                )
        )

        if (isSelected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenMenu)
                    .semantics { contentDescription = "Photo actions" }
                    .testTag("btn_active_image_menu")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(FrostedChip)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(FrostedChip)
                .padding(horizontal = 5.dp, vertical = 2.dp)
                .clearAndSetSemantics {}
        ) {
            val countTint = if (tagCount > 0) {
                TaggedCountTint
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Icon(
                imageVector = Icons.Outlined.Sell,
                contentDescription = null,
                tint = countTint,
                modifier = Modifier.size(10.dp)
            )
            Text(text = "$tagCount", style = MonoTypography.small, color = countTint)
        }
    }
}

/**
 * The `+ Add` tile. Without demo content the only source is the gallery, so it opens the
 * Photo Picker directly; with demo content it offers both sources.
 */
@Composable
private fun AddImagesTile(
    demoAvailable: Boolean,
    onAddGalleryImages: () -> Unit,
    onAddDemoAngle: () -> Unit
) {
    var showAddMenu by remember { mutableStateOf(false) }
    val dashColor = MaterialTheme.colorScheme.outline
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(74.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    drawRoundRect(
                        color = dashColor,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(
                            size.width - stroke,
                            size.height - stroke
                        ),
                        cornerRadius = CornerRadius(12.dp.toPx() - stroke / 2f),
                        style = Stroke(
                            width = stroke,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(5.dp.toPx(), 4.dp.toPx())
                            )
                        )
                    )
                }
                .clickable(role = Role.Button) {
                    if (demoAvailable) showAddMenu = true else onAddGalleryImages()
                }
                .testTag("btn_filmstrip_add_images")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.add_images),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        if (demoAvailable) {
            DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                DropdownMenuItem(
                    text = { Text("From Gallery") },
                    leadingIcon = {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null)
                    },
                    onClick = {
                        showAddMenu = false
                        onAddGalleryImages()
                    },
                    modifier = Modifier.testTag("menu_add_gallery_images")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sample_photo)) },
                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null) },
                    onClick = {
                        showAddMenu = false
                        onAddDemoAngle()
                    },
                    modifier = Modifier.testTag("menu_add_demo_angle")
                )
            }
        }
    }
}

/** Actions menu of a filmstrip photo. The last photo cannot be removed (delete the stack). */
@Composable
private fun ImageActionsMenu(
    expanded: Boolean,
    canRemove: Boolean,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = {
                Column {
                    Text("Remove Photo")
                    if (!canRemove) {
                        Text(
                            text = "The last photo can't be removed. Delete the stack instead.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
            onClick = onRemove,
            enabled = canRemove,
            modifier = Modifier.testTag("menu_remove_image")
        )
    }
}

/**
 * Keeps status-bar icons light while the always-dark studio chrome is on screen, so they stay
 * readable in the light theme, and restores the activity's default edge-to-edge style on exit.
 */
@Composable
private fun DarkStudioStatusBar() {
    val activity = LocalActivity.current as? ComponentActivity
    DisposableEffect(activity) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        onDispose { activity?.enableEdgeToEdge() }
    }
}
