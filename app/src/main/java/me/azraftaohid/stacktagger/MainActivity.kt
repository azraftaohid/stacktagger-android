package me.azraftaohid.stacktagger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.azraftaohid.stacktagger.ui.components.ConfigBottomSheet
import me.azraftaohid.stacktagger.ui.components.CreateNewStackDialog
import me.azraftaohid.stacktagger.ui.components.ExportBottomSheet
import me.azraftaohid.stacktagger.ui.components.PhotoImportProgressDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveSequenceConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveStyleConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.StackSettingsDialog
import me.azraftaohid.stacktagger.ui.components.TagInspectorDialog
import me.azraftaohid.stacktagger.ui.navigation.StackTaggerNavHost
import me.azraftaohid.stacktagger.ui.screens.StackWorkspaceScreen
import me.azraftaohid.stacktagger.ui.screens.StacksHomeScreen
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme
import me.azraftaohid.stacktagger.viewmodel.StackUiState
import me.azraftaohid.stacktagger.viewmodel.StackViewModel
import me.azraftaohid.stacktagger.viewmodel.UiEvent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StackTaggerTheme {
                LegacyStackTaggerGraph()
            }
        }
    }
}

/**
 * Transitional (MIGRATION 4.1, removed by 4.2 and 5.1): binds the legacy [StackViewModel] to the
 * navigation graph. The `ui` packages may not import the legacy `viewmodel` package, so the
 * binding lives here until each destination has its own ViewModel.
 */
@Composable
private fun LegacyStackTaggerGraph(viewModel: StackViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingNewStackName by remember { mutableStateOf("Inventory") }
    var pendingNewStackPrefix by remember { mutableStateOf("bag-") }
    var pendingNewStackStart by remember { mutableIntStateOf(1) }

    LegacyEventEffect(viewModel, snackbarHostState)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { rootPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = rootPadding.calculateBottomPadding())
        ) {
            StackTaggerNavHost(
                legacyOpenedStackId = uiState.activeStackId,
                onCreateStackPhotosPicked = { uris ->
                    viewModel.createNewStackFromGallery(
                        name = pendingNewStackName,
                        prefix = pendingNewStackPrefix,
                        startValue = pendingNewStackStart,
                        uris = uris
                    )
                },
                onAppendPhotosPicked = { uris -> viewModel.appendGalleryImagesToActiveStack(uris) },
                homeContent = { onOpenStack, onPickPhotosForNewStack ->
                    StacksHomeScreen(
                        stacks = uiState.stacks,
                        demoAvailable = viewModel.demoAvailable,
                        onOpenStack = onOpenStack,
                        onOpenNewStackDialog = { viewModel.setNewStackDialogOpen(true) },
                        onCreateDemoStack = {
                            viewModel.createSampleDemoStack(openImmediately = true)
                        },
                        onDeleteStack = { viewModel.deleteStack(it) }
                    )
                    if (uiState.isNewStackDialogOpen) {
                        CreateNewStackDialog(
                            demoAvailable = viewModel.demoAvailable,
                            onDismiss = { viewModel.setNewStackDialogOpen(false) },
                            onPickFromGallery = { name, prefix, startVal ->
                                pendingNewStackName = name
                                pendingNewStackPrefix = prefix
                                pendingNewStackStart = startVal
                                viewModel.setNewStackDialogOpen(false)
                                onPickPhotosForNewStack()
                            },
                            onCreateWithDemoImages = {
                                viewModel.createSampleDemoStack(openImmediately = true)
                            }
                        )
                    }
                },
                workspaceContent = { stackId, onBack, onPickPhotosToAppend ->
                    LaunchedEffect(stackId) {
                        // Re-select only when needed, so rotation keeps the selected photo.
                        if (viewModel.uiState.value.activeStackId != stackId) {
                            viewModel.openStack(stackId)
                        }
                    }
                    LegacyWorkspace(
                        uiState = uiState,
                        viewModel = viewModel,
                        onBack = {
                            onBack()
                            viewModel.closeActiveStack()
                        },
                        onAddGalleryImages = onPickPhotosToAppend
                    )
                }
            )

            val importProgress = uiState.importProgress
            if (importProgress != null) {
                PhotoImportProgressDialog(progress = importProgress)
            }
        }
    }
}

@Composable
private fun LegacyEventEffect(viewModel: StackViewModel, snackbarHostState: SnackbarHostState) {
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }

                is UiEvent.LaunchShareIntent -> {
                    runCatching {
                        context.startActivity(event.intent)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacyWorkspace(
    uiState: StackUiState,
    viewModel: StackViewModel,
    onBack: () -> Unit,
    onAddGalleryImages: () -> Unit
) {
    val activeStack = uiState.activeStack ?: return
    val activeImage = uiState.activeImage ?: return

    StackWorkspaceScreen(
        stack = activeStack,
        activeImage = activeImage,
        activeImageTags = uiState.activeImageTags,
        demoAvailable = viewModel.demoAvailable,
        onBack = onBack,
        onSelectImage = { viewModel.selectImage(it) },
        onAddGalleryImages = onAddGalleryImages,
        onAddDemoAngle = { viewModel.appendDemoAngleToActiveStack() },
        onPlaceTagAtNormalized = { nx, ny ->
            viewModel.placeTagAtNormalizedPoint(nx, ny)
        },
        onUndoLastTag = { viewModel.undoLastTag() },
        onTagClicked = { viewModel.openTagInspector(it) },
        onTagMoved = { tagId, nx, ny ->
            viewModel.updateTagPosition(tagId, nx, ny)
        },
        onOpenConfigSheet = { tab -> viewModel.openConfigSheet(tab) },
        onOpenStackSettings = { viewModel.setStackSettingsDialogOpen(true) },
        onOpenExportSheet = { viewModel.setExportSheetOpen(true) },
        onAdjustCounterStep = { delta -> viewModel.adjustCounterByStep(delta) },
        onSetCounterDirect = { newVal -> viewModel.setCounterValueDirectly(newVal) }
    )

    LegacyConfigDialogs(uiState, viewModel)
    LegacyTagAndExportDialogs(uiState, viewModel)
}

@Composable
private fun LegacyConfigDialogs(uiState: StackUiState, viewModel: StackViewModel) {
    val activeStack = uiState.activeStack ?: return

    // Increment & Tag Style Configuration Bottom Sheet
    if (uiState.isConfigSheetOpen) {
        ConfigBottomSheet(
            stack = activeStack,
            initialTab = uiState.configSheetInitialTab,
            onDismiss = { viewModel.closeConfigSheet() },
            onSaveIncrementConfig = { newConfig, newCounter ->
                viewModel.requestSaveIncrementConfig(newConfig, newCounter)
            },
            onApplyTagStyle = { newStyle ->
                viewModel.requestApplyTagStyle(newStyle)
            }
        )
    }

    // Mid-Session Retroactive Style Confirmation Dialog
    if (uiState.pendingRetroactiveStyle != null) {
        RetroactiveStyleConfirmationDialog(
            onConfirmFutureOnly = { neverShowAgain ->
                viewModel.confirmRetroactiveStyleChoice(
                    applyToAllExisting = false,
                    neverShowAgainOnThisStack = neverShowAgain
                )
            },
            onConfirmApplyToAll = { neverShowAgain ->
                viewModel.confirmRetroactiveStyleChoice(
                    applyToAllExisting = true,
                    neverShowAgainOnThisStack = neverShowAgain
                )
            },
            onDismiss = { viewModel.dismissRetroactiveStyleDialog() }
        )
    }

    // Mid-Session Retroactive Sequence Format Confirmation Dialog (with Variation Checkboxes)
    val pendingSequence = uiState.pendingSequenceChange
    if (pendingSequence != null) {
        RetroactiveSequenceConfirmationDialog(
            pending = pendingSequence,
            onConfirmFutureOnly = { neverShowAgain ->
                viewModel.confirmRetroactiveSequenceChoice(
                    applyToExisting = false,
                    selectedVariations = emptySet(),
                    neverShowAgainOnThisStack = neverShowAgain
                )
            },
            onConfirmApplyToSelected = { selectedVariations, neverShowAgain ->
                viewModel.confirmRetroactiveSequenceChoice(
                    applyToExisting = true,
                    selectedVariations = selectedVariations,
                    neverShowAgainOnThisStack = neverShowAgain
                )
            },
            onDismiss = { viewModel.dismissRetroactiveSequenceDialog() }
        )
    }
}

@Composable
private fun LegacyTagAndExportDialogs(uiState: StackUiState, viewModel: StackViewModel) {
    val activeStack = uiState.activeStack ?: return

    // Tag Inspector Dialog
    val inspectingTag = uiState.inspectingTag
    if (inspectingTag != null) {
        val orderedTags = activeStack.tags.sortedBy { it.createdAt }
        val tagIdx = orderedTags.indexOfFirst { it.id == inspectingTag.id }
        val hasSubsequent = tagIdx != -1 && tagIdx < orderedTags.lastIndex

        TagInspectorDialog(
            tag = inspectingTag,
            hasSubsequentTagsInStack = hasSubsequent,
            onDismiss = { viewModel.closeTagInspector() },
            onSaveEdits = { newLabel, newStyle ->
                viewModel.saveInspectedTagEdits(inspectingTag, newLabel, newStyle)
            },
            onDeleteTag = { renumberSubsequent ->
                viewModel.deleteInspectedTag(inspectingTag.id, renumberSubsequent)
            }
        )
    }

    // Stack Settings Dialog
    if (uiState.isStackSettingsDialogOpen) {
        StackSettingsDialog(
            stack = activeStack,
            onDismiss = { viewModel.setStackSettingsDialogOpen(false) },
            onSaveSettings = { newName, stylePref, seqPref ->
                viewModel.saveStackSettings(newName, stylePref, seqPref)
            },
            onClearAllTags = { resetCounter ->
                viewModel.clearAllTagsInActiveStack(resetCounter)
            }
        )
    }

    // Export & Share Bottom Sheet
    val activeImage = uiState.activeImage
    if (uiState.isExportSheetOpen && activeImage != null) {
        ExportBottomSheet(
            stack = activeStack,
            activeImageTitle = activeImage.title,
            isBusy = uiState.isBusyExporting,
            onDismiss = { viewModel.setExportSheetOpen(false) },
            onSaveCurrentImageToGallery = {
                viewModel.exportSaveToGallery(onlyActiveImage = true)
            },
            onSaveEntireStackToGallery = {
                viewModel.exportSaveToGallery(onlyActiveImage = false)
            },
            onShareCurrentImage = {
                viewModel.exportShareImages(onlyActiveImage = true)
            },
            onShareEntireStack = {
                viewModel.exportShareImages(onlyActiveImage = false)
            },
            onExportCsvSummary = {
                viewModel.exportCsvSummary()
            }
        )
    }
}
