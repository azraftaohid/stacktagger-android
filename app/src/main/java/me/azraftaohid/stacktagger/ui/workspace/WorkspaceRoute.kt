package me.azraftaohid.stacktagger.ui.workspace

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.ui.theme.StackTaggerTheme

/** The `workspace/{stackId}` destination: binds [WorkspaceViewModel] to the screen and dialogs. */
@Composable
fun WorkspaceRoute(
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit,
    onPickPhotosToAppend: () -> Unit,
    showMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    WorkspaceEventEffect(viewModel, showMessage)

    // Every sheet and dialog of the workspace shares the dark studio scheme, so none of them
    // flashes a light surface over the dark canvas when the system is in light mode.
    StackTaggerTheme(darkTheme = true) {
        WorkspaceContent(uiState, viewModel, onBack, onPickPhotosToAppend, snackbarHostState)
    }
}

@Composable
private fun WorkspaceContent(
    uiState: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit,
    onPickPhotosToAppend: () -> Unit,
    snackbarHostState: SnackbarHostState?
) {
    val stack = uiState.stack
    val activeImage = uiState.activeImage
    if (stack != null && activeImage != null) {
        StackWorkspaceScreen(
            stack = stack,
            activeImage = activeImage,
            activeImageTags = uiState.activeImageTags,
            tagsByImageId = uiState.tagsByImageId,
            tagCountsByImageId = uiState.tagCountsByImageId,
            demoAvailable = uiState.demoAvailable,
            onBack = onBack,
            onSelectImage = viewModel::selectImage,
            onAddGalleryImages = onPickPhotosToAppend,
            onAddDemoAngle = viewModel::addSamplePhoto,
            onRemoveImage = { imageId ->
                viewModel.showDialog(WorkspaceDialog.RemoveImage(imageId))
            },
            onPlaceTagAtNormalized = viewModel::placeTag,
            onUndoLastTag = viewModel::undoLastTag,
            onTagClicked = { tag -> viewModel.showDialog(WorkspaceDialog.TagInspector(tag.id)) },
            onTagMoved = viewModel::moveTag,
            onOpenConfigSheet = { tab -> viewModel.showDialog(WorkspaceDialog.Config(tab)) },
            onOpenStackSettings = { viewModel.showDialog(WorkspaceDialog.StackSettings) },
            onOpenExportSheet = { viewModel.showDialog(WorkspaceDialog.Export) },
            onAdjustCounterStep = viewModel::adjustCounterByStep,
            onSetCounterDirect = viewModel::setCounter,
            snackbarHostState = snackbarHostState
        )
        WorkspaceDialogs(uiState, viewModel)
    }

    uiState.importProgress?.let { progress -> PhotoImportProgressDialog(progress = progress) }
}

@Composable
private fun WorkspaceEventEffect(viewModel: WorkspaceViewModel, showMessage: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.events.collect { event ->
                when (event) {
                    is WorkspaceEvent.ShowMessage -> showMessage(event.message)

                    is WorkspaceEvent.Share -> try {
                        context.startActivity(chooserIntentOf(event.result))
                    } catch (ignored: ActivityNotFoundException) {
                        showMessage("No app on this device can open this export.")
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceDialogs(uiState: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    val stack = uiState.stack ?: return
    when (val dialog = uiState.dialog) {
        is WorkspaceDialog.Config -> ConfigBottomSheet(
            stack = stack,
            initialTab = dialog.initialTab,
            onDismiss = viewModel::dismissDialog,
            onSaveIncrementConfig = viewModel::saveIncrementConfig,
            onApplyTagStyle = viewModel::applyTagStyle
        )

        is WorkspaceDialog.RetroactiveStyle -> RetroactiveStyleConfirmationDialog(
            onConfirmFutureOnly = { never ->
                viewModel.confirmRetroactiveStyle(applyToAll = false, neverShowAgain = never)
            },
            onConfirmApplyToAll = { never ->
                viewModel.confirmRetroactiveStyle(applyToAll = true, neverShowAgain = never)
            },
            onDismiss = viewModel::dismissDialog
        )

        is WorkspaceDialog.RetroactiveSequence -> RetroactiveSequenceConfirmationDialog(
            pending = dialog.pending,
            onConfirmFutureOnly = { never ->
                viewModel.confirmRetroactiveSequence(false, emptySet(), never)
            },
            onConfirmApplyToSelected = { selected, never ->
                viewModel.confirmRetroactiveSequence(true, selected, never)
            },
            onDismiss = viewModel::dismissDialog
        )

        is WorkspaceDialog.TagInspector -> {
            val tag = uiState.inspectedTag
            val deletePrompt = uiState.inspectedTagDeletePrompt
            if (tag != null && deletePrompt != null) {
                TagInspectorDialog(
                    tag = tag,
                    deletePrompt = deletePrompt,
                    onDismiss = viewModel::dismissDialog,
                    onSaveEdits = { label, style -> viewModel.saveTagEdits(tag.id, label, style) },
                    onDeleteTag = { deleteAll, renumber ->
                        viewModel.deleteTag(tag.id, renumber, deleteAll)
                    }
                )
            }
        }

        WorkspaceDialog.StackSettings -> StackSettingsDialog(
            stack = stack,
            onDismiss = viewModel::dismissDialog,
            onSaveSettings = viewModel::saveStackSettings,
            onClearAllTags = viewModel::clearAllTags
        )

        WorkspaceDialog.Export -> ExportBottomSheet(
            stack = stack,
            isBusy = uiState.isBusyExporting,
            keepPhotoMetadata = uiState.keepPhotoMetadata,
            onDismiss = viewModel::dismissDialog,
            onSaveCurrentImageToGallery = { viewModel.export(ExportAction.SAVE_CURRENT) },
            onSaveEntireStackToGallery = { viewModel.export(ExportAction.SAVE_ALL) },
            onShareCurrentImage = { viewModel.export(ExportAction.SHARE_CURRENT) },
            onShareEntireStack = { viewModel.export(ExportAction.SHARE_ALL) },
            onExportCsvSummary = { viewModel.export(ExportAction.CSV) }
        )

        is WorkspaceDialog.RemoveImage -> uiState.removeImagePrompt?.let { prompt ->
            RemoveImageDialog(
                prompt = prompt,
                onRemove = { renumber -> viewModel.removeImage(dialog.imageId, renumber) },
                onDismiss = viewModel::dismissDialog
            )
        }

        null -> Unit
    }
}

/** Wraps exported content URIs in a chooser that grants read permission to the target. */
private fun chooserIntentOf(result: ExportResult.ReadyToShare): Intent {
    val uris = ArrayList(result.contentUris.map(Uri::parse))
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    send.type = result.mimeType
    send.putExtra(Intent.EXTRA_SUBJECT, result.subject)
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, result.chooserTitle)
}
