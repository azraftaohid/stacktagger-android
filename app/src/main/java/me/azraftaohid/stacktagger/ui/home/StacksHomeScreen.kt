package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.ui.components.StudioPillButton
import me.azraftaohid.stacktagger.ui.components.StudioSnackbarHost
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.workspace.PhotoImportProgressDialog

private const val SEPARATOR_ALPHA = 0.45f
private const val TABULAR_NUMBERS = "tnum"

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
    onImportBackup: () -> Unit,
    showMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState? = null
) {
    val stacks by viewModel.stacks.collectAsStateWithLifecycle()
    val isCreateDialogOpen by viewModel.isCreateDialogOpen.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val stackPendingDeletion by viewModel.stackPendingDeletion.collectAsStateWithLifecycle()
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()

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
        onOpenSettings = onOpenSettings,
        onImportBackup = onImportBackup,
        snackbarHostState = snackbarHostState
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

    HomeRestoreDialogs(
        state = restoreState,
        onConfirmRestore = viewModel::confirmRestoreBackup,
        onDismissRestore = viewModel::dismissRestoreConfirmation,
        onCancelTransfer = viewModel::cancelBackupTransfer
    )
}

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
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null
) {
    val hasStacks = stacks.isNotEmpty()
    val totalPhotos = remember(stacks) { stacks.sumOf { it.imageCount } }
    val totalTags = remember(stacks) { stacks.sumOf { it.tagCount } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        // Material places the snackbar above the FAB and the navigation bar.
        snackbarHost = { StudioSnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                TopAppBar(
                    title = {
                        if (hasStacks) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Stacks",
                                    style = MaterialTheme.typography.headlineMedium
                                )
                                LibraryOverviewLine(
                                    stackCount = stacks.size,
                                    totalPhotos = totalPhotos,
                                    totalTags = totalTags
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Sell,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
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
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("btn_open_settings")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                if (hasStacks) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.testTag("home_topbar_divider")
                )
            }
        },
        floatingActionButton = {
            if (hasStacks) {
                ExtendedFloatingActionButton(
                    onClick = onOpenNewStackDialog,
                    icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                    text = {
                        Text(
                            text = stringResource(R.string.create_new_stack),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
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
                        top = 16.dp,
                        bottom = 104.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    onImportBackup = onImportBackup,
                    onCreateDemoStack = onCreateDemoStack
                )
            }
        }
    }
}

@Composable
private fun LibraryOverviewLine(stackCount: Int, totalPhotos: Int, totalTags: Int) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val separatorColor = muted.copy(alpha = SEPARATOR_ALPHA)
    val labelStyle = MaterialTheme.typography.labelMedium.copy(
        fontFeatureSettings = TABULAR_NUMBERS
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = countOf(stackCount, "stack"), style = labelStyle, color = muted, maxLines = 1)
        Text(text = "·", style = labelStyle, color = separatorColor)
        Text(text = countOf(totalPhotos, "photo"), style = labelStyle, color = muted, maxLines = 1)
        Text(text = "·", style = labelStyle, color = separatorColor)
        Text(
            text = countOf(totalTags, "tag"),
            style = labelStyle.copy(
                fontWeight = if (totalTags > 0) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (totalTags > 0) MaterialTheme.colorScheme.primary else muted,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyStacksState(
    demoAvailable: Boolean,
    onOpenNewStackDialog: () -> Unit,
    onImportBackup: () -> Unit,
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
        Spacer(modifier = Modifier.height(10.dp))
        StudioPillButton(
            text = "Restore from Backup",
            onClick = onImportBackup,
            outlined = true,
            icon = Icons.Outlined.Unarchive,
            minHeight = 48.dp,
            modifier = Modifier.testTag("btn_empty_import_backup")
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
