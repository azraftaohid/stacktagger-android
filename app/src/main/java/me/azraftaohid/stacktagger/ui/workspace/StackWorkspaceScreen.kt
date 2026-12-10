package me.azraftaohid.stacktagger.ui.workspace

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    var showAddImageMenu by remember { mutableStateOf(false) }

    if (showQuickCounterDialog) {
        QuickCounterDialog(
            currentCounterValue = stack.currentCounterValue,
            formattedPreview = stack.nextFormattedLabel,
            onDismiss = { showQuickCounterDialog = false },
            onConfirmCounter = onSetCounterDirect
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("btn_workspace_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stack.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = countOf(stack.images.size, "photo") + " • " +
                                countOf(stack.tags.size, "tag"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onUndoLastTag,
                        enabled = stack.tags.isNotEmpty(),
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = stringResource(R.string.undo_last_tag)
                        )
                    }
                    IconButton(
                        onClick = { onOpenConfigSheet(0) },
                        modifier = Modifier.testTag("config_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.configure_tags)
                        )
                    }
                    IconButton(
                        onClick = onOpenStackSettings,
                        modifier = Modifier.testTag("stack_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Stack Settings"
                        )
                    }
                    IconButton(
                        onClick = onOpenExportSheet,
                        modifier = Modifier.testTag("export_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.IosShare,
                            contentDescription = stringResource(R.string.export_stack)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFF0E1116))
        ) {
            NextTagControlStrip(
                stack = stack,
                onOpenQuickCounterDialog = { showQuickCounterDialog = true },
                onDecrementCounter = { onAdjustCounterStep(-1) },
                onIncrementCounter = { onAdjustCounterStep(1) },
                onOpenStyleTab = { onOpenConfigSheet(1) }
            )

            ZoomableTaggingCanvas(
                activeImage = activeImage,
                tags = activeImageTags,
                onPlaceTagAtNormalized = onPlaceTagAtNormalized,
                onTagClicked = onTagClicked,
                onTagMoved = onTagMoved,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            BottomImageFilmstrip(
                stack = stack,
                activeImageId = activeImage.id,
                tagCountsByImageId = tagCountsByImageId,
                demoAvailable = demoAvailable,
                showAddMenu = showAddImageMenu,
                onToggleAddMenu = { showAddImageMenu = it },
                onSelectImage = onSelectImage,
                onAddGalleryImages = {
                    showAddImageMenu = false
                    onAddGalleryImages()
                },
                onAddDemoAngle = {
                    showAddImageMenu = false
                    onAddDemoAngle()
                },
                onRemoveImage = onRemoveImage
            )
        }
    }
}

@Composable
private fun NextTagControlStrip(
    stack: ImageStack,
    onOpenQuickCounterDialog: () -> Unit,
    onDecrementCounter: () -> Unit,
    onIncrementCounter: () -> Unit,
    onOpenStyleTab: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // The 48 dp counter touch targets set the row height; 2 dp keeps the strip slim.
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "Edit counter",
                            onClick = onOpenQuickCounterDialog
                        )
                        .testTag("next_tag_preview_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Next: ${stack.nextFormattedLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                CounterStepButton(
                    symbol = "−",
                    description = "Decrease counter",
                    onClick = onDecrementCounter,
                    modifier = Modifier.testTag("btn_counter_minus")
                )
                CounterStepButton(
                    symbol = "+",
                    description = "Increase counter",
                    onClick = onIncrementCounter,
                    modifier = Modifier.testTag("btn_counter_plus")
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Edit tag style",
                        onClick = onOpenStyleTab
                    )
                    .testTag("btn_quick_style_customizer")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(stack.currentDefaultStyle.backgroundColorArgb))
                    )
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Style",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * A `−`/`+` counter button: the visible pill stays small, the touch target is 48 dp, and
 * TalkBack reads [description] as a button instead of the bare symbol.
 */
@Composable
private fun CounterStepButton(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = CircleShape,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .clearAndSetSemantics {}
                .padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomImageFilmstrip(
    stack: ImageStack,
    activeImageId: String,
    tagCountsByImageId: Map<String, Int>,
    demoAvailable: Boolean,
    showAddMenu: Boolean,
    onToggleAddMenu: (Boolean) -> Unit,
    onSelectImage: (String) -> Unit,
    onAddGalleryImages: () -> Unit,
    onAddDemoAngle: () -> Unit,
    onRemoveImage: (imageId: String) -> Unit
) {
    // The photo whose long-press menu is open.
    var menuImageId by remember { mutableStateOf<String?>(null) }
    val canRemoveImages = stack.images.size > 1

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(stack.images, key = { _, item -> item.id }) { index, img ->
                    val isSelected = img.id == activeImageId
                    val tagCount = tagCountsByImageId[img.id] ?: 0
                    val borderColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .height(66.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E1116))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .combinedClickable(
                                    onLongClickLabel = "Photo actions",
                                    onLongClick = { menuImageId = img.id },
                                    onClick = { onSelectImage(img.id) }
                                )
                                // One announcement per thumbnail, e.g. "Photo 2, 3 tags"; the
                                // image and both badges below add nothing of their own.
                                .semantics {
                                    contentDescription = "${img.title}, ${countOf(tagCount, "tag")}"
                                    selected = isSelected
                                }
                                .testTag("filmstrip_image_${index + 1}")
                        ) {
                            AsyncImage(
                                model = File(img.localPath),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )

                            Surface(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color(0xBB111418)
                                },
                                shape = RoundedCornerShape(bottomEnd = 8.dp),
                                modifier = Modifier.align(Alignment.TopStart)
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier
                                        .clearAndSetSemantics {}
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Surface(
                                color = Color(0xCC111418),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                            ) {
                                Text(
                                    text = "$tagCount",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (tagCount > 0) {
                                        Color(0xFFFF8A57)
                                    } else {
                                        Color(0xFF9AA4B2)
                                    },
                                    modifier = Modifier
                                        .clearAndSetSemantics {}
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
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
                    Box {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .width(76.dp)
                                .height(66.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.secondary,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onToggleAddMenu(true) }
                                .padding(6.dp)
                                .testTag("btn_filmstrip_add_images")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.add_images),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.add_images),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        DropdownMenu(
                            expanded = showAddMenu,
                            onDismissRequest = { onToggleAddMenu(false) }
                        ) {
                            DropdownMenuItem(
                                text = { Text("From Gallery") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = null
                                    )
                                },
                                onClick = onAddGalleryImages,
                                modifier = Modifier.testTag("menu_add_gallery_images")
                            )
                            if (demoAvailable) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sample_photo)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = onAddDemoAngle,
                                    modifier = Modifier.testTag("menu_add_demo_angle")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Long-press menu of a filmstrip photo. The last photo cannot be removed (delete the stack). */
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
