package me.azraftaohid.stacktagger.ui.workspace

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.StackExporter
import me.azraftaohid.stacktagger.domain.StackRepository
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.countOf

/**
 * The workspace of one stack. The stack comes from the `workspace/{stackId}` route argument and
 * the selected photo is kept in [savedStateHandle], so both survive process death. The stack is
 * observed through [StackRepository.observeStack] only, and every counter change goes through a
 * transactional repository operation that reads the counter from the database.
 */
class WorkspaceViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: StackRepository,
    private val exporter: StackExporter,
    settingsRepository: SettingsRepository,
    val demoAvailable: Boolean
) : ViewModel() {
    val stackId: String = checkNotNull(savedStateHandle[KEY_STACK_ID]) {
        "WorkspaceViewModel needs the $KEY_STACK_ID route argument"
    }

    private val eventChannel = Channel<WorkspaceEvent>(Channel.BUFFERED)
    val events: Flow<WorkspaceEvent> = eventChannel.receiveAsFlow()

    private val transient = MutableStateFlow(TransientState())

    val uiState: StateFlow<WorkspaceUiState> = combine(
        repository.observeStack(stackId).map { stack -> stack?.let(::StackSnapshot) },
        savedStateHandle.getStateFlow<String?>(KEY_SELECTED_IMAGE_ID, null),
        transient,
        settingsRepository.settings.map { it.keepPhotoMetadata }.distinctUntilChanged()
    ) { snapshot, selectedImageId, state, keepPhotoMetadata ->
        buildUiState(snapshot, selectedImageId, state, demoAvailable, keepPhotoMetadata)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = WorkspaceUiState(demoAvailable = demoAvailable)
    )

    fun selectImage(imageId: String) {
        savedStateHandle[KEY_SELECTED_IMAGE_ID] = imageId
    }

    fun showDialog(dialog: WorkspaceDialog) {
        transient.update { it.copy(dialog = dialog) }
    }

    fun dismissDialog() {
        transient.update { it.copy(dialog = null) }
    }

    /** Appends [sourceUris] (content URI strings) to this stack; reports the real counts. */
    fun appendPhotos(sourceUris: List<String>) {
        if (sourceUris.isEmpty()) return
        viewModelScope.launch {
            transient.update {
                it.copy(importProgress = appendProgress(current = 1, total = sourceUris.size))
            }
            val result = repository.appendImages(
                stackId = stackId,
                sourceUris = sourceUris,
                onProgress = { current, total ->
                    transient.update { it.copy(importProgress = appendProgress(current, total)) }
                }
            )
            transient.update { it.copy(importProgress = null) }
            val message = when {
                result.imported == 0 -> IMPORT_FAILED_MESSAGE

                result.failed > 0 ->
                    "Added photos (${result.imported} imported, ${result.failed} failed)"

                else -> "Added ${countOf(result.imported, "photo")}"
            }
            send(message)
        }
    }

    fun addSamplePhoto() {
        if (!demoAvailable) return
        viewModelScope.launch {
            val added = repository.appendSamplePhoto(stackId) ?: return@launch
            selectImage(added.id)
            send("Added “${added.title}”")
        }
    }

    fun placeTag(normalizedX: Float, normalizedY: Float) {
        val image = uiState.value.activeImage ?: return
        viewModelScope.launch {
            repository.placeTag(stackId, image.id, normalizedX, normalizedY)
        }
    }

    /** Undoes the newest tag in the stack and shows the photo it was on. */
    fun undoLastTag() {
        val state = uiState.value
        viewModelScope.launch {
            val undone = repository.undoLastTag(stackId)
            if (undone == null) {
                send("No tags to undo")
                return@launch
            }
            val switched = undone.imageId != state.activeImage?.id
            if (switched) selectImage(undone.imageId)
            val imageTitle = state.stack?.images?.find { it.id == undone.imageId }?.title
            val where = if (switched) " on ${imageTitle ?: "another photo"}" else ""
            send("Undid “${undone.label}”$where")
        }
    }

    fun moveTag(tagId: String, normalizedX: Float, normalizedY: Float) {
        viewModelScope.launch { repository.moveTag(tagId, normalizedX, normalizedY) }
    }

    fun saveTagEdits(tagId: String, newLabel: String, newStyle: TagStyle) {
        val tag = uiState.value.stack?.tags?.find { it.id == tagId } ?: return
        val trimmed = newLabel.trim().ifEmpty { tag.label }
        viewModelScope.launch {
            repository.editTag(tagId, newLabel, newStyle)
            dismissDialog()
            send("Updated “$trimmed”")
        }
    }

    /**
     * Deletes one tag, or with [deleteAllMatching] every tag representing the same item; the
     * repository decides which tags match, inside its transaction.
     */
    fun deleteTag(tagId: String, renumberSubsequent: Boolean, deleteAllMatching: Boolean = false) {
        val label = uiState.value.stack?.tags?.find { it.id == tagId }?.label ?: "Tag"
        viewModelScope.launch {
            val deletedCount =
                repository.deleteTag(stackId, tagId, renumberSubsequent, deleteAllMatching)
            dismissDialog()
            val mode = if (renumberSubsequent) " & re-numbered" else ""
            if (deleteAllMatching && deletedCount > 1) {
                send("Deleted all $deletedCount “$label” tags$mode")
            } else {
                send("Deleted “$label”$mode")
            }
        }
    }

    fun adjustCounterByStep(deltaSteps: Int) {
        viewModelScope.launch { repository.adjustCounterByStep(stackId, deltaSteps) }
    }

    /** Sets the counter to the value the user typed. */
    fun setCounter(value: Int) {
        viewModelScope.launch { repository.setCounter(stackId, value) }
    }

    /**
     * Saves a new sequence format. When existing non-custom tags use a different format, the
     * stack's retroactive preference decides whether they are updated or the user is asked.
     */
    fun saveIncrementConfig(newConfig: IncrementConfig, newCounterValue: Int) {
        val stack = uiState.value.stack ?: return
        val config = newConfig.copy(
            startValue = newConfig.startValue.coerceAtLeast(0),
            stepValue = newConfig.stepValue.coerceAtLeast(1)
        )
        val counter = newCounterValue.coerceAtLeast(0)
        val target = SequenceFormatVariation(config.prefix, config.suffix, config.strategy)
        val variations = stack.distinctSequenceVariations()

        val preference = if (variations.all { (variation, _) -> variation == target }) {
            null
        } else {
            stack.retroactiveSequencePreference
        }
        when (preference) {
            RetroactiveStylePreference.ASK_ALWAYS -> showDialog(
                WorkspaceDialog.RetroactiveSequence(
                    PendingSequenceChange(config, counter, variations)
                )
            )

            null -> applySequence(config, counter, emptySet(), null) {
                "Next tag: ${SequenceFormatter.format(counter, config)}"
            }

            RetroactiveStylePreference.APPLY_TO_NEW_ONLY ->
                applySequence(config, counter, emptySet(), null) {
                    "Sequence applied to future tags only"
                }

            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING -> {
                val all = variations.map { it.first }.toSet()
                applySequence(config, counter, all, null) { count ->
                    "Updated ${countOf(count, "existing tag")} & future sequence"
                }
            }
        }
    }

    /** Resolves the pending sequence-format question shown by the retroactive dialog. */
    fun confirmRetroactiveSequence(
        applyToExisting: Boolean,
        selectedVariations: Set<SequenceFormatVariation>,
        neverShowAgain: Boolean
    ) {
        val dialog = transient.value.dialog as? WorkspaceDialog.RetroactiveSequence ?: return
        val pending = dialog.pending
        applySequence(
            config = pending.newConfig,
            counter = pending.newCounterValue,
            variations = if (applyToExisting) selectedVariations else emptySet(),
            newPreference = rememberedPreference(neverShowAgain, applyToExisting)
        ) { count ->
            if (applyToExisting && count > 0) {
                "Updated ${countOf(count, "existing tag")} & future sequence"
            } else {
                "Sequence updated for future tags only"
            }
        }
    }

    /**
     * Saves a new default tag style. When the stack has tags, its retroactive preference
     * decides whether they are restyled or the user is asked.
     */
    fun applyTagStyle(newStyle: TagStyle) {
        val stack = uiState.value.stack ?: return
        val tagCount = stack.tags.size
        if (tagCount == 0) {
            applyStyle(newStyle, applyToAll = false, newPreference = null, "Style saved")
            return
        }
        when (stack.retroactiveStylePreference) {
            RetroactiveStylePreference.ASK_ALWAYS ->
                showDialog(WorkspaceDialog.RetroactiveStyle(newStyle))

            RetroactiveStylePreference.APPLY_TO_NEW_ONLY -> applyStyle(
                newStyle,
                applyToAll = false,
                newPreference = null,
                message = "Style applied to future tags only"
            )

            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING -> applyStyle(
                newStyle,
                applyToAll = true,
                newPreference = null,
                message = "Style applied to ${allTags(tagCount)}"
            )
        }
    }

    /** Resolves the pending style question shown by the retroactive dialog. */
    fun confirmRetroactiveStyle(applyToAll: Boolean, neverShowAgain: Boolean) {
        val dialog = transient.value.dialog as? WorkspaceDialog.RetroactiveStyle ?: return
        val tagCount = uiState.value.stack?.tags?.size ?: 0
        applyStyle(
            newStyle = dialog.newStyle,
            applyToAll = applyToAll,
            newPreference = rememberedPreference(neverShowAgain, applyToAll),
            message = if (applyToAll) {
                "Updated ${allTags(tagCount)} & future style"
            } else {
                "Style updated for future tags only"
            }
        )
    }

    fun saveStackSettings(
        newName: String,
        stylePreference: RetroactiveStylePreference,
        sequencePreference: RetroactiveStylePreference
    ) {
        viewModelScope.launch {
            repository.updateStackSettings(stackId, newName, stylePreference, sequencePreference)
            dismissDialog()
            send("Settings saved")
        }
    }

    fun clearAllTags(resetCounterToStart: Boolean) {
        viewModelScope.launch {
            repository.clearAllTags(stackId, resetCounterToStart)
            dismissDialog()
            send("Cleared all tags")
        }
    }

    /**
     * Removes a photo with its tags; [renumberSubsequent] is the user's answer when tags on other
     * photos were placed after them. The last photo of a stack cannot be removed.
     */
    fun removeImage(imageId: String, renumberSubsequent: Boolean) {
        val state = uiState.value
        val stack = state.stack ?: return
        val prompt = removeImagePromptOf(stack, imageId) ?: return
        val images = stack.images
        viewModelScope.launch {
            val removed = repository.removeImage(stackId, imageId, renumberSubsequent)
            dismissDialog()
            if (!removed) {
                send("Could not remove the photo.")
                return@launch
            }
            if (state.activeImage?.id == imageId) {
                val index = images.indexOfFirst { it.id == imageId }
                val neighbour = images.getOrNull(index + 1) ?: images.getOrNull(index - 1)
                neighbour?.let { selectImage(it.id) }
            }
            val mode = if (renumberSubsequent) " & re-numbered" else ""
            send("Removed “${prompt.image.title}”$mode")
        }
    }

    fun export(action: ExportAction) {
        val state = uiState.value
        val stack = state.stack ?: return
        val currentImageId = state.activeImage?.id
        viewModelScope.launch {
            transient.update { it.copy(isBusyExporting = true) }
            val result = when (action) {
                ExportAction.SAVE_CURRENT -> exporter.saveToGallery(stack, currentImageId)
                ExportAction.SAVE_ALL -> exporter.saveToGallery(stack, null)
                ExportAction.SHARE_CURRENT -> exporter.shareImages(stack, currentImageId)
                ExportAction.SHARE_ALL -> exporter.shareImages(stack, null)
                ExportAction.CSV -> exporter.exportCsv(stack)
            }
            transient.update { it.copy(isBusyExporting = false, dialog = null) }
            when (result) {
                is ExportResult.SavedToGallery ->
                    send("Saved ${countOf(result.count, "photo")} to Gallery")

                is ExportResult.ReadyToShare -> eventChannel.send(WorkspaceEvent.Share(result))

                is ExportResult.Failure -> send(result.message)
            }
        }
    }

    private fun applySequence(
        config: IncrementConfig,
        counter: Int,
        variations: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?,
        message: (updatedCount: Int) -> String
    ) {
        viewModelScope.launch {
            val count = repository.applySequenceChanges(
                stackId = stackId,
                newConfig = config,
                newCounterValue = counter,
                selectedVariationsToUpdate = variations,
                newPreference = newPreference
            )
            dismissDialog()
            send(message(count))
        }
    }

    private fun applyStyle(
        newStyle: TagStyle,
        applyToAll: Boolean,
        newPreference: RetroactiveStylePreference?,
        message: String
    ) {
        viewModelScope.launch {
            repository.applyStyleChanges(stackId, newStyle, applyToAll, newPreference)
            dismissDialog()
            send(message)
        }
    }

    private suspend fun send(message: String) {
        eventChannel.send(WorkspaceEvent.ShowMessage(message))
    }

    companion object {
        /** The route argument name; also the [SavedStateHandle] key navigation fills in. */
        const val KEY_STACK_ID = "stackId"
        const val IMPORT_FAILED_MESSAGE = "Could not import the selected photos."

        internal const val KEY_SELECTED_IMAGE_ID = "workspace.selectedImageId"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** The preference to store when the user ticks "never show again", else null (unchanged). */
private fun rememberedPreference(neverShowAgain: Boolean, applyToExisting: Boolean) = when {
    !neverShowAgain -> null
    applyToExisting -> RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
    else -> RetroactiveStylePreference.APPLY_TO_NEW_ONLY
}

/** "all 3 tags", but "the 1 tag": never "all 1 tags". */
private fun allTags(count: Int) = if (count == 1) "the 1 tag" else "all $count tags"

private fun appendProgress(current: Int, total: Int) =
    ImportProgressState(current, total, "Importing photo $current of $total…")
