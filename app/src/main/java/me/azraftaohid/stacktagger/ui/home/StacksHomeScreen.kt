package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import java.io.File
import java.util.Date
import java.util.Locale
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.ui.components.StudioPillButton
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.theme.FrostedOverlay
import me.azraftaohid.stacktagger.ui.theme.MonoTypography
import me.azraftaohid.stacktagger.ui.workspace.PhotoImportProgressDialog

/**
 * The `home` destination: binds [StacksHomeScreen] and its dialogs to [viewModel]. Events are
 * collected only while the destination is at least STARTED.
 */
@Composable
fun StacksHomeRoute(
    viewModel: StacksHomeViewModel,
    onOpenStack: (stackId: String) -> Unit,
    onPickPhotosForNewStack: () -> Unit,
    onOpenSettings: () -> Unit,
    showMessage: (String) -> Unit
) {
    val stacks by viewModel.stacks.collectAsStateWithLifecycle()
    val isCreateDialogOpen by viewModel.isCreateDialogOpen.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val stackPendingDeletion by viewModel.stackPendingDeletion.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is HomeEvent.ShowMessage -> showMessage(event.message)
                    is HomeEvent.OpenStack -> onOpenStack(event.stackId)
                }
            }
        }
    }

    StacksHomeScreen(
        stacks = stacks,
        demoAvailable = viewModel.demoAvailable,
        onOpenStack = onOpenStack,
        onOpenNewStackDialog = viewModel::openCreateDialog,
        onCreateDemoStack = viewModel::loadSampleStack,
        onDeleteStack = viewModel::requestDeleteStack,
        onOpenSettings = onOpenSettings
    )

    stackPendingDeletion?.let { stack ->
        DeleteStackDialog(
            stack = stack,
            onConfirm = viewModel::confirmDeleteStack,
            onDismiss = viewModel::dismissDeleteStack
        )
    }

    if (isCreateDialogOpen) {
        CreateStackDialog(
            demoAvailable = viewModel.demoAvailable,
            onDismiss = viewModel::dismissCreateDialog,
            onPickFromGallery = { name, prefix, startValue ->
                viewModel.saveDraftAndClose(name, prefix, startValue)
                onPickPhotosForNewStack()
            },
            onCreateWithDemoImages = viewModel::loadSampleStack
        )
    }

    importProgress?.let { PhotoImportProgressDialog(progress = it) }
}

// Title line (24sp) starts 10dp below the collage; the 48dp menu target is centred on it and
// nudged 8dp into the card padding so its dots sit above the tag pill.
private val MenuOffsetX = 8.dp
private val MenuOffsetY = (-2).dp
private val MenuTitleClearance = 32.dp
private const val COLLAGE_HERO_FRACTION = 0.6f
private const val COLLAGE_SIDE_FRACTION = 0.4f
private const val COLLAGE_TILE_LIMIT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StacksHomeScreen(
    stacks: List<StackSummary>,
    demoAvailable: Boolean,
    onOpenStack: (String) -> Unit,
    onOpenNewStackDialog: () -> Unit,
    onCreateDemoStack: () -> Unit,
    onDeleteStack: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasStacks = stacks.isNotEmpty()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    if (hasStacks) {
                        Column {
                            Text(text = "Stacks", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                text = "${countOf(stacks.size, "stack")} · Offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sell,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("btn_open_settings")
                    ) {
                        Icon(imageVector = Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (hasStacks) {
                ExtendedFloatingActionButton(
                    onClick = onOpenNewStackDialog,
                    icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.create_new_stack)) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_new_stack")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (hasStacks) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 104.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(stacks, key = { it.id }) { stack ->
                        StackSummaryCard(
                            stack = stack,
                            onClick = { onOpenStack(stack.id) },
                            onDelete = { onDeleteStack(stack.id) }
                        )
                    }
                }
            } else {
                EmptyStacksState(
                    demoAvailable = demoAvailable,
                    onOpenNewStackDialog = onOpenNewStackDialog,
                    onCreateDemoStack = onCreateDemoStack
                )
            }
        }
    }
}

@Composable
private fun EmptyStacksState(
    demoAvailable: Boolean,
    onOpenNewStackDialog: () -> Unit,
    onCreateDemoStack: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp)
    ) {
        EmptyStacksIllustration(
            modifier = Modifier
                .width(240.dp)
                .height(170.dp)
        )
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.empty_stacks_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_stacks_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        StudioPillButton(
            text = "Create Your First Stack",
            onClick = onOpenNewStackDialog,
            icon = Icons.Outlined.PhotoLibrary,
            modifier = Modifier.testTag("btn_empty_choose_photos")
        )
        if (demoAvailable) {
            Spacer(modifier = Modifier.height(10.dp))
            DemoStackOutlinedButton(
                onClick = onCreateDemoStack,
                modifier = Modifier.testTag("btn_empty_create_demo")
            )
        }
    }
}

/** Quiet outlined pill that loads the debug-only sample stack; compose only when demo is on. */
@Composable
internal fun DemoStackOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    StudioPillButton(
        text = stringResource(R.string.create_demo_stack),
        onClick = onClick,
        outlined = true,
        icon = Icons.Outlined.AutoAwesome,
        minHeight = 48.dp,
        modifier = modifier
    )
}

@Composable
private fun StackSummaryCard(stack: StackSummary, onClick: () -> Unit, onDelete: () -> Unit) {
    val locale = Locale.getDefault()
    // Same output as the former "MMM d, HH:mm" pattern, without java.text.
    val formattedDate = remember(stack.createdAt, locale) {
        String.format(locale, "%1${'$'}tb %1${'$'}te, %1${'$'}tH:%1${'$'}tM", Date(stack.createdAt))
    }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stack_card_${stack.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            CoverCollage(paths = stack.coverImagePaths, imageCount = stack.imageCount)
            // The menu button floats over the title line so its 48dp touch target does not push
            // the date row down; the footer stays as tight as a two-line caption.
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = stack.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = MenuTitleClearance)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        CountPill(
                            text = countOf(stack.imageCount, "photo"),
                            container = MaterialTheme.colorScheme.secondaryContainer,
                            content = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        CountPill(
                            text = countOf(stack.tagCount, "tag"),
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                StackCardMenu(
                    stack = stack,
                    onDelete = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = MenuOffsetX, y = MenuOffsetY)
                )
            }
        }
    }
}

@Composable
private fun StackCardMenu(stack: StackSummary, onDelete: () -> Unit, modifier: Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag("stack_menu_${stack.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = "Actions for ${stack.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Delete Stack", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
                modifier = Modifier.testTag("delete_stack_${stack.id}")
            )
        }
    }
}

@Composable
private fun CountPill(text: String, container: Color, content: Color) {
    Text(
        text = text,
        style = MonoTypography.small,
        color = content,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

/** 1 photo full-bleed, 2 split evenly, 3+ as a 60% hero beside two stacked tiles. */
@Composable
private fun CoverCollage(paths: List<String>, imageCount: Int) {
    val gutter = 3.dp
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        when {
            paths.isEmpty() -> Unit

            paths.size == 1 -> CoverTile(paths[0], Modifier.fillMaxSize())

            paths.size == 2 -> Row(
                horizontalArrangement = Arrangement.spacedBy(gutter),
                modifier = Modifier.fillMaxSize()
            ) {
                CoverTile(paths[0], Modifier.weight(1f).fillMaxHeight())
                CoverTile(paths[1], Modifier.weight(1f).fillMaxHeight())
            }

            else -> Row(
                horizontalArrangement = Arrangement.spacedBy(gutter),
                modifier = Modifier.fillMaxSize()
            ) {
                CoverTile(paths[0], Modifier.weight(COLLAGE_HERO_FRACTION).fillMaxHeight())
                Column(
                    verticalArrangement = Arrangement.spacedBy(gutter),
                    modifier = Modifier.weight(COLLAGE_SIDE_FRACTION).fillMaxHeight()
                ) {
                    CoverTile(paths[1], Modifier.weight(1f).fillMaxWidth())
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CoverTile(paths[2], Modifier.fillMaxSize())
                        if (imageCount > COLLAGE_TILE_LIMIT) {
                            Text(
                                text = "+${imageCount - COLLAGE_TILE_LIMIT}",
                                style = MonoTypography.small,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(CircleShape)
                                    .background(FrostedOverlay)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverTile(path: String, modifier: Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        AsyncImage(
            model = File(path),
            // Decorative: the card already announces its name and counts.
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
