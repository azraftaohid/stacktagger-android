package me.azraftaohid.stacktagger.ui.workspace

import me.azraftaohid.stacktagger.domain.logic.TagRenumbering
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

/** The one dialog or sheet the workspace shows at a time. */
sealed interface WorkspaceDialog {
    /** [initialTab]: 0 = sequence, 1 = style. */
    data class Config(val initialTab: Int) : WorkspaceDialog

    data class TagInspector(val tagId: String) : WorkspaceDialog

    data object StackSettings : WorkspaceDialog

    data object Export : WorkspaceDialog

    data class RetroactiveStyle(val newStyle: TagStyle) : WorkspaceDialog

    data class RetroactiveSequence(val pending: PendingSequenceChange) : WorkspaceDialog

    data class RemoveImage(val imageId: String) : WorkspaceDialog
}

/**
 * What the remove-photo dialog shows: the photo, how many tags go with it, and whether removing
 * it frees a number that higher-numbered tags on other photos sit above, so the user is asked
 * about renumbering.
 */
data class RemoveImagePrompt(val image: StackImage, val tagCount: Int, val offersRenumber: Boolean)

/**
 * What deleting the inspected tag involves: how many tags represent the same item (same number
 * and format; a custom label matches only itself) and on how many photos, and whether deleting
 * all of them would leave higher-numbered tags to renumber.
 */
data class TagDeletePrompt(
    val matchingTagCount: Int,
    val matchingPhotoCount: Int,
    val offersRenumberWhenAllDeleted: Boolean
) {
    val hasDuplicates: Boolean get() = matchingTagCount > 1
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
    /**
     * Tags per photo id in placement order, computed once per stack emission so the photo pager
     * draws a neighbouring photo's tags while it slides in.
     */
    val tagsByImageId: Map<String, List<TagItem>> = emptyMap(),
    /** Tags per photo id, computed once per stack emission for the filmstrip. */
    val tagCountsByImageId: Map<String, Int> = emptyMap(),
    val dialog: WorkspaceDialog? = null,
    /** The tag the inspector edits, resolved from the latest stack. */
    val inspectedTag: TagItem? = null,
    /** How deleting [inspectedTag] is offered; set whenever [inspectedTag] is. */
    val inspectedTagDeletePrompt: TagDeletePrompt? = null,
    /** Set while the remove-photo dialog is open for a photo that may be removed. */
    val removeImagePrompt: RemoveImagePrompt? = null,
    val importProgress: ImportProgressState? = null,
    val isBusyExporting: Boolean = false,
    val demoAvailable: Boolean = false,
    /** Whether exports keep the photo's EXIF; mirrors the app setting live. */
    val keepPhotoMetadata: Boolean = false
)

/** One stack emission with the values derived from it once. */
internal class StackSnapshot(val stack: ImageStack) {
    val tagsByImageId: Map<String, List<TagItem>> = stack.tags
        .groupBy { it.imageId }
        .mapValues { (_, tags) -> tags.sortedBy { it.placementOrder } }
    val tagCountsByImageId: Map<String, Int> = tagsByImageId.mapValues { (_, tags) -> tags.size }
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
    demoAvailable: Boolean,
    keepPhotoMetadata: Boolean = false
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
        activeImageTags = activeImage?.let { snapshot?.tagsByImageId?.get(it.id) }.orEmpty(),
        tagsByImageId = snapshot?.tagsByImageId.orEmpty(),
        tagCountsByImageId = snapshot?.tagCountsByImageId.orEmpty(),
        dialog = state.dialog,
        inspectedTag = inspectedTag,
        inspectedTagDeletePrompt = if (stack != null && inspectedTag != null) {
            tagDeletePromptOf(stack.tags, inspectedTag)
        } else {
            null
        },
        removeImagePrompt = (state.dialog as? WorkspaceDialog.RemoveImage)?.let { dialog ->
            stack?.let { removeImagePromptOf(it, dialog.imageId) }
        },
        importProgress = state.importProgress,
        isBusyExporting = state.isBusyExporting,
        demoAvailable = demoAvailable,
        keepPhotoMetadata = keepPhotoMetadata
    )
}

/** Null when [imageId] is not in [stack] or is its last photo, which cannot be removed. */
internal fun removeImagePromptOf(stack: ImageStack, imageId: String): RemoveImagePrompt? {
    val image = stack.images.find { it.id == imageId }
    if (image == null || stack.images.size <= 1) return null
    val removedIds = stack.tags.filter { it.imageId == imageId }.map { it.id }.toSet()
    return RemoveImagePrompt(
        image = image,
        tagCount = removedIds.size,
        offersRenumber = TagRenumbering.hasRenumberableTagsAfterRemoval(stack.tags, removedIds)
    )
}

internal fun tagDeletePromptOf(tags: List<TagItem>, tag: TagItem): TagDeletePrompt {
    val matching = TagRenumbering.matchingTags(tags, tag)
    return TagDeletePrompt(
        matchingTagCount = matching.size,
        matchingPhotoCount = matching.map { it.imageId }.distinct().size,
        offersRenumberWhenAllDeleted = TagRenumbering.hasRenumberableTagsAfterRemoval(
            tags,
            matching.map { it.id }.toSet()
        )
    )
}
