package me.azraftaohid.stacktagger.ui.workspace

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.ui.components.ConfigBottomSheet
import me.azraftaohid.stacktagger.ui.components.ExportBottomSheet
import me.azraftaohid.stacktagger.ui.components.PhotoImportProgressDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveSequenceConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.RetroactiveStyleConfirmationDialog
import me.azraftaohid.stacktagger.ui.components.StackSettingsDialog
import me.azraftaohid.stacktagger.ui.components.TagInspectorDialog

/** The `workspace/{stackId}` destination: binds [WorkspaceViewModel] to the screen and dialogs. */
@Composable
fun WorkspaceRoute(
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit,
    onPickPhotosToAppend: () -> Unit,
    showMessage: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    WorkspaceEventEffect(viewModel, showMessage)

    val stack = uiState.stack
    val activeImage = uiState.activeImage
    if (stack != null && activeImage != null) {
        StackWorkspaceScreen(
            stack = stack,
            activeImage = activeImage,
            activeImageTags = uiState.activeImageTags,
            tagCountsByImageId = uiState.tagCountsByImageId,
            demoAvailable = uiState.demoAvailable,
            onBack = onBack,
            onSelectImage = viewModel::selectImage,
            onAddGalleryImages = onPickPhotosToAppend,
            onAddDemoAngle = viewModel::addSamplePhoto,
            onPlaceTagAtNormalized = viewModel::placeTag,
            onUndoLastTag = viewModel::undoLastTag,
            onTagClicked = { tag -> viewModel.showDialog(WorkspaceDialog.TagInspector(tag.id)) },
            onTagMoved = viewModel::moveTag,
            onOpenConfigSheet = { tab -> viewModel.showDialog(WorkspaceDialog.Config(tab)) },
            onOpenStackSettings = { viewModel.showDialog(WorkspaceDialog.StackSettings) },
            onOpenExportSheet = { viewModel.showDialog(WorkspaceDialog.Export) },
            onAdjustCounterStep = viewModel::adjustCounterByStep,
            onSetCounterDirect = viewModel::setCounter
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

        is WorkspaceDialog.TagInspector -> uiState.inspectedTag?.let { tag ->
            TagInspectorDialog(
                tag = tag,
                hasSubsequentTagsInStack = uiState.inspectedTagHasLaterTags,
                onDismiss = viewModel::dismissDialog,
                onSaveEdits = { label, style -> viewModel.saveTagEdits(tag.id, label, style) },
                onDeleteTag = { renumber -> viewModel.deleteTag(tag.id, renumber) }
            )
        }

        WorkspaceDialog.StackSettings -> StackSettingsDialog(
            stack = stack,
            onDismiss = viewModel::dismissDialog,
            onSaveSettings = viewModel::saveStackSettings,
            onClearAllTags = viewModel::clearAllTags
        )

        WorkspaceDialog.Export -> uiState.activeImage?.let { activeImage ->
            ExportBottomSheet(
                stack = stack,
                activeImageTitle = activeImage.title,
                isBusy = uiState.isBusyExporting,
                onDismiss = viewModel::dismissDialog,
                onSaveCurrentImageToGallery = { viewModel.export(ExportAction.SAVE_CURRENT) },
                onSaveEntireStackToGallery = { viewModel.export(ExportAction.SAVE_ALL) },
                onShareCurrentImage = { viewModel.export(ExportAction.SHARE_CURRENT) },
                onShareEntireStack = { viewModel.export(ExportAction.SHARE_ALL) },
                onExportCsvSummary = { viewModel.export(ExportAction.CSV) }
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
