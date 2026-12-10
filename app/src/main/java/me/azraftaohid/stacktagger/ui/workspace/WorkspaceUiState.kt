package me.azraftaohid.stacktagger.ui.workspace

import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle

/** A sequence-format change waiting for the user's retroactive choice. */
data class PendingSequenceChange(
    val newConfig: IncrementConfig,
    val newCounterValue: Int,
    val variations: List<Pair<SequenceFormatVariation, Int>>
)

/** Progress of a photo import into the open stack. */
data class ImportProgressState(val current: Int, val total: Int, val label: String)

/** The one dialog or sheet the workspace shows at a time. */
sealed interface WorkspaceDialog {
    /** [initialTab]: 0 = sequence, 1 = style. */
    data class Config(val initialTab: Int) : WorkspaceDialog

    data class TagInspector(val tagId: String) : WorkspaceDialog

    data object StackSettings : WorkspaceDialog

    data object Export : WorkspaceDialog

    data class RetroactiveStyle(val newStyle: TagStyle) : WorkspaceDialog

    data class RetroactiveSequence(val pending: PendingSequenceChange) : WorkspaceDialog
}

enum class ExportAction { SAVE_CURRENT, SAVE_ALL, SHARE_CURRENT, SHARE_ALL, CSV }

/** One-off events of the workspace destination. */
sealed interface WorkspaceEvent {
    data class ShowMessage(val message: String) : WorkspaceEvent

    /** The UI wraps the files in a chooser intent that grants read permission. */
    data class Share(val result: ExportResult.ReadyToShare) : WorkspaceEvent
}

data class WorkspaceUiState(
    /** Null until the stack loads, or after it was deleted. */
    val stack: ImageStack? = null,
    val activeImage: StackImage? = null,
    val activeImageTags: List<TagItem> = emptyList(),
    /** Tags per photo id, computed once per stack emission for the filmstrip. */
    val tagCountsByImageId: Map<String, Int> = emptyMap(),
    val dialog: WorkspaceDialog? = null,
    /** The tag the inspector edits, resolved from the latest stack. */
    val inspectedTag: TagItem? = null,
    /** True when tags were placed after [inspectedTag], so deleting it offers renumbering. */
    val inspectedTagHasLaterTags: Boolean = false,
    val importProgress: ImportProgressState? = null,
    val isBusyExporting: Boolean = false,
    val demoAvailable: Boolean = false
)

/** One stack emission with the values derived from it once. */
internal class StackSnapshot(val stack: ImageStack) {
    val tagCountsByImageId: Map<String, Int> = stack.tags.groupingBy { it.imageId }.eachCount()
}

/** Workspace state that is not stored in the database or the [SavedStateHandle]. */
internal data class TransientState(
    val dialog: WorkspaceDialog? = null,
    val importProgress: ImportProgressState? = null,
    val isBusyExporting: Boolean = false
)

internal fun buildUiState(
    snapshot: StackSnapshot?,
    selectedImageId: String?,
    state: TransientState,
    demoAvailable: Boolean
): WorkspaceUiState {
    val stack = snapshot?.stack
    val activeImage = stack?.images?.find { it.id == selectedImageId }
        ?: stack?.images?.firstOrNull()
    val inspectedTag = (state.dialog as? WorkspaceDialog.TagInspector)?.let { dialog ->
        stack?.tags?.find { it.id == dialog.tagId }
    }
    return WorkspaceUiState(
        stack = stack,
        activeImage = activeImage,
        activeImageTags = if (stack != null && activeImage != null) {
            stack.tagsForImage(activeImage.id)
        } else {
            emptyList()
        },
        tagCountsByImageId = snapshot?.tagCountsByImageId.orEmpty(),
        dialog = state.dialog,
        inspectedTag = inspectedTag,
        inspectedTagHasLaterTags = inspectedTag != null &&
            stack?.tags.orEmpty().any { it.placementOrder > inspectedTag.placementOrder },
        importProgress = state.importProgress,
        isBusyExporting = state.isBusyExporting,
        demoAvailable = demoAvailable
    )
}
