package me.azraftaohid.stacktagger

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.azraftaohid.stacktagger.ui.components.ConfigBottomSheet
import me.azraftaohid.stacktagger.ui.components.ExportBottomSheet
import me.azraftaohid.stacktagger.ui.components.PhotoImportProgressDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveSequenceConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveStyleConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.StackSettingsDialog
import me.azraftaohid.stacktagger.ui.components.TagInspectorDialog
import me.azraftaohid.stacktagger.ui.navigation.StackTaggerNavHost
import me.azraftaohid.stacktagger.ui.screens.StackWorkspaceScreen
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme
import me.azraftaohid.stacktagger.viewmodel.StackUiState
import me.azraftaohid.stacktagger.viewmodel.StackViewModel
import me.azraftaohid.stacktagger.viewmodel.UiEvent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as StackTaggerApp).container
        setContent {
            StackTaggerTheme {
                // Transitional (until MIGRATION 5.1): the activity-scoped legacy workspace state.
                val legacyViewModel: StackViewModel = viewModel()
                StackTaggerNavHost(
                    homeViewModelFactory = container.stacksHomeViewModelFactory,
                    onAppendPhotosPicked = legacyViewModel::appendGalleryImagesToActiveStack,
                    workspaceContent = { stackId, onBack, onPickPhotosToAppend, showMessage ->
                        LegacyWorkspaceDestination(
                            viewModel = legacyViewModel,
                            stackId = stackId,
                            onBack = onBack,
                            onPickPhotosToAppend = onPickPhotosToAppend,
                            showMessage = showMessage
                        )
                    }
                )
            }
        }
    }
}

/**
 * Transitional (MIGRATION 4.1–4.2, removed by 5.1): binds the `workspace/{stackId}` destination
 * to the legacy activity-scoped [StackViewModel]. The `ui` packages may not import the legacy
 * `viewmodel` package, so the binding lives here until the workspace has its own ViewModel.
 */
@Composable
private fun LegacyWorkspaceDestination(
    viewModel: StackViewModel,
    stackId: String,
    onBack: () -> Unit,
    onPickPhotosToAppend: () -> Unit,
    showMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LegacyEventEffect(viewModel, showMessage)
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

    val importProgress = uiState.importProgress
    if (importProgress != null) {
        PhotoImportProgressDialog(progress = importProgress)
    }
}

@Composable
private fun LegacyEventEffect(viewModel: StackViewModel, showMessage: (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowSnackbar -> showMessage(event.message)

                is UiEvent.LaunchShareIntent -> {
                    try {
                        context.startActivity(event.intent)
                    } catch (e: ActivityNotFoundException) {
                        Log.w(TAG, "No activity can handle the share intent", e)
                        showMessage("No app on this device can open this export.")
                    }
                }
            }
        }
    }
}

private const val TAG = "MainActivity"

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
