package me.azraftaohid.stacktagger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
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
import me.azraftaohid.stacktagger.ui.screens.StackWorkspaceScreen
import me.azraftaohid.stacktagger.ui.screens.StacksHomeScreen
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme
import me.azraftaohid.stacktagger.viewmodel.StackViewModel
import me.azraftaohid.stacktagger.viewmodel.UiEvent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StackTaggerTheme {
                StackTaggerRoot()
            }
        }
    }
}

@Composable
fun StackTaggerRoot(viewModel: StackViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var pendingNewStackName by remember { mutableStateOf("Inventory") }
    var pendingNewStackPrefix by remember { mutableStateOf("bag-") }
    var pendingNewStackStart by remember { mutableIntStateOf(1) }

    val newStackGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.createNewStackFromGallery(
                name = pendingNewStackName,
                prefix = pendingNewStackPrefix,
                startValue = pendingNewStackStart,
                uris = uris
            )
        }
    }

    val appendGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.appendGalleryImagesToActiveStack(uris)
        }
    }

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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { rootPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = rootPadding.calculateBottomPadding())
        ) {
            val activeStack = uiState.activeStack
            val activeImage = uiState.activeImage

            Crossfade(
                targetState = activeStack != null && activeImage != null,
                label = "screen_transition"
            ) { inWorkspace ->
                if (inWorkspace && activeStack != null && activeImage != null) {
                    StackWorkspaceScreen(
                        stack = activeStack,
                        activeImage = activeImage,
                        activeImageTags = uiState.activeImageTags,
                        demoAvailable = viewModel.demoAvailable,
                        onBack = { viewModel.closeActiveStack() },
                        onSelectImage = { viewModel.selectImage(it) },
                        onAddGalleryImages = {
                            appendGalleryLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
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
                } else {
                    StacksHomeScreen(
                        stacks = uiState.stacks,
                        demoAvailable = viewModel.demoAvailable,
                        onOpenStack = { viewModel.openStack(it) },
                        onOpenNewStackDialog = { viewModel.setNewStackDialogOpen(true) },
                        onCreateDemoStack = {
                            viewModel.createSampleDemoStack(openImmediately = true)
                        },
                        onDeleteStack = { viewModel.deleteStack(it) }
                    )
                }
            }

            // Photo Import Progress Feedback Modal
            val importProgress = uiState.importProgress
            if (importProgress != null) {
                PhotoImportProgressDialog(progress = importProgress)
            }

            // Create New Stack Dialog
            if (uiState.isNewStackDialogOpen) {
                CreateNewStackDialog(
                    demoAvailable = viewModel.demoAvailable,
                    onDismiss = { viewModel.setNewStackDialogOpen(false) },
                    onPickFromGallery = { name, prefix, startVal ->
                        pendingNewStackName = name
                        pendingNewStackPrefix = prefix
                        pendingNewStackStart = startVal
                        viewModel.setNewStackDialogOpen(false)
                        newStackGalleryLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    onCreateWithDemoImages = {
                        viewModel.createSampleDemoStack(openImmediately = true)
                    }
                )
            }

            // Increment & Tag Style Configuration Bottom Sheet
            if (uiState.isConfigSheetOpen && activeStack != null) {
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
            if (uiState.pendingRetroactiveStyle != null && activeStack != null) {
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
            if (pendingSequence != null && activeStack != null) {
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

            // Tag Inspector Dialog
            val inspectingTag = uiState.inspectingTag
            if (inspectingTag != null && activeStack != null) {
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
            if (uiState.isStackSettingsDialogOpen && activeStack != null) {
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
            if (uiState.isExportSheetOpen && activeStack != null && activeImage != null) {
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
    }
}
