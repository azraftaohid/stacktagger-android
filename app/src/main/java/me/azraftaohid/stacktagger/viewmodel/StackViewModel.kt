package me.azraftaohid.stacktagger.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.data.ExportResult
import me.azraftaohid.stacktagger.data.StackExportEngine
import me.azraftaohid.stacktagger.data.StackRepository
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle

data class PendingSequenceChange(
    val newConfig: IncrementConfig,
    val newCounterValue: Int,
    val variations: List<Pair<SequenceFormatVariation, Int>>
)

data class ImportProgressState(val current: Int, val total: Int, val label: String)

data class StackUiState(
    val stacks: List<ImageStack> = emptyList(),
    val activeStackId: String? = null,
    val selectedImageId: String? = null,
    val isConfigSheetOpen: Boolean = false,
    val configSheetInitialTab: Int = 0, // 0 = Sequence, 1 = Style
    val pendingRetroactiveStyle: TagStyle? = null,
    val pendingSequenceChange: PendingSequenceChange? = null,
    val importProgress: ImportProgressState? = null,
    val inspectingTag: TagItem? = null,
    val isExportSheetOpen: Boolean = false,
    val isStackSettingsDialogOpen: Boolean = false,
    val isNewStackDialogOpen: Boolean = false,
    val isBusyExporting: Boolean = false
) {
    val activeStack: ImageStack?
        get() = stacks.find { it.id == activeStackId }

    val activeImage: StackImage?
        get() {
            val stack = activeStack ?: return null
            return stack.images.find { it.id == selectedImageId } ?: stack.images.firstOrNull()
        }

    val activeImageTags: List<TagItem>
        get() {
            val stack = activeStack ?: return emptyList()
            val img = activeImage ?: return emptyList()
            return stack.tagsForImage(img.id)
        }
}

sealed class UiEvent {
    data class ShowSnackbar(val message: String) : UiEvent()
    data class LaunchShareIntent(val intent: Intent) : UiEvent()
}

class StackViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: StackRepository

    private val internalState = MutableStateFlow(InternalViewState())
    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    val demoAvailable: Boolean = DemoContent.isAvailable

    val uiState: StateFlow<StackUiState>

    init {
        val db = StackDatabase.getInstance(application)
        repository = StackRepository(db.stackDao(), application)

        uiState = combine(
            repository.allStacks,
            internalState
        ) { stacks, internal ->
            val validStackId = internal.activeStackId?.takeIf { id -> stacks.any { it.id == id } }
            val currentStack = stacks.find { it.id == validStackId }
            val validImageId = internal.selectedImageId?.takeIf { imgId ->
                currentStack?.images?.any { it.id == imgId } == true
            } ?: currentStack?.images?.firstOrNull()?.id

            val updatedInspectingTag = internal.inspectingTagId?.let { tagId ->
                currentStack?.tags?.find { it.id == tagId }
            }

            StackUiState(
                stacks = stacks,
                activeStackId = validStackId,
                selectedImageId = validImageId,
                isConfigSheetOpen = internal.isConfigSheetOpen,
                configSheetInitialTab = internal.configSheetInitialTab,
                pendingRetroactiveStyle = internal.pendingRetroactiveStyle,
                pendingSequenceChange = internal.pendingSequenceChange,
                importProgress = internal.importProgress,
                inspectingTag = updatedInspectingTag,
                isExportSheetOpen = internal.isExportSheetOpen,
                isStackSettingsDialogOpen = internal.isStackSettingsDialogOpen,
                isNewStackDialogOpen = internal.isNewStackDialogOpen,
                isBusyExporting = internal.isBusyExporting
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = StackUiState()
        )
    }

    fun openStack(stackId: String) {
        val stack = uiState.value.stacks.find { it.id == stackId }
        internalState.update {
            it.copy(
                activeStackId = stackId,
                selectedImageId = stack?.images?.firstOrNull()?.id,
                isConfigSheetOpen = false,
                pendingRetroactiveStyle = null,
                pendingSequenceChange = null,
                inspectingTagId = null
            )
        }
    }

    fun closeActiveStack() {
        internalState.update {
            it.copy(
                activeStackId = null,
                selectedImageId = null,
                isConfigSheetOpen = false,
                pendingRetroactiveStyle = null,
                pendingSequenceChange = null,
                inspectingTagId = null,
                isExportSheetOpen = false,
                isStackSettingsDialogOpen = false
            )
        }
    }

    fun selectImage(imageId: String) {
        internalState.update { it.copy(selectedImageId = imageId) }
    }

    fun setNewStackDialogOpen(open: Boolean) {
        internalState.update { it.copy(isNewStackDialogOpen = open) }
    }

    fun createNewStackFromGallery(name: String, prefix: String, startValue: Int, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val cleanName = name.ifBlank { "New Stack" }
        viewModelScope.launch {
            internalState.update {
                it.copy(
                    isNewStackDialogOpen = false,
                    importProgress = ImportProgressState(
                        current = 1,
                        total = uris.size,
                        label = "Importing photos for \"$cleanName\"..."
                    )
                )
            }
            val config = IncrementConfig(
                prefix = prefix,
                startValue = max(0, startValue),
                stepValue = 1
            )
            val stackId = repository.createStackFromGallery(
                name = cleanName,
                uris = uris,
                incrementConfig = config,
                defaultStyle = TagStyle(),
                onProgress = { current, total ->
                    internalState.update { state ->
                        state.copy(
                            importProgress = ImportProgressState(
                                current = current,
                                total = total,
                                label = "Importing photo $current of $total..."
                            )
                        )
                    }
                }
            )
            if (stackId == null) {
                internalState.update { it.copy(importProgress = null) }
                _events.emit(UiEvent.ShowSnackbar("Could not import the selected photos."))
                return@launch
            }
            internalState.update {
                it.copy(
                    importProgress = null,
                    activeStackId = stackId,
                    selectedImageId = null
                )
            }
            _events.emit(UiEvent.ShowSnackbar("Created \"$cleanName\" (${uris.size} photos)"))
        }
    }

    fun createSampleDemoStack(openImmediately: Boolean = true) {
        if (!demoAvailable) return
        viewModelScope.launch {
            val count = uiState.value.stacks.size + 1
            val stackId = repository.loadDemoStack(customName = "Demo Stack #$count")
                ?: return@launch
            if (openImmediately) {
                internalState.update {
                    it.copy(
                        isNewStackDialogOpen = false,
                        activeStackId = stackId,
                        selectedImageId = null
                    )
                }
            }
            _events.emit(UiEvent.ShowSnackbar("Sample stack loaded"))
        }
    }

    fun deleteStack(stackId: String) {
        viewModelScope.launch {
            val name = uiState.value.stacks.find { it.id == stackId }?.name ?: "Stack"
            repository.deleteStack(stackId)
            if (internalState.value.activeStackId == stackId) {
                closeActiveStack()
            }
            _events.emit(UiEvent.ShowSnackbar("Deleted \"$name\""))
        }
    }

    fun appendGalleryImagesToActiveStack(uris: List<Uri>) {
        val stack = uiState.value.activeStack ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch {
            internalState.update {
                it.copy(
                    importProgress = ImportProgressState(
                        current = 1,
                        total = uris.size,
                        label = "Adding photo 1 of ${uris.size}..."
                    )
                )
            }
            val count = repository.appendGalleryImages(
                stackId = stack.id,
                uris = uris,
                onProgress = { current, total ->
                    internalState.update { state ->
                        state.copy(
                            importProgress = ImportProgressState(
                                current = current,
                                total = total,
                                label = "Adding photo $current of $total..."
                            )
                        )
                    }
                }
            )
            internalState.update { it.copy(importProgress = null) }
            if (count > 0) {
                _events.emit(UiEvent.ShowSnackbar("Added $count photo(s)"))
            }
        }
    }

    fun appendDemoAngleToActiveStack() {
        if (!demoAvailable) return
        val stack = uiState.value.activeStack ?: return
        viewModelScope.launch {
            val added = repository.appendSamplePhoto(stack.id)
            if (added != null) {
                internalState.update { it.copy(selectedImageId = added.id) }
                _events.emit(UiEvent.ShowSnackbar("Added ${added.title}"))
            }
        }
    }

    fun placeTagAtNormalizedPoint(normalizedX: Float, normalizedY: Float) {
        val state = uiState.value
        val stack = state.activeStack ?: return
        val image = state.activeImage ?: return

        val clampedX = normalizedX.coerceIn(0f, 1f)
        val clampedY = normalizedY.coerceIn(0f, 1f)
        val seqValue = stack.currentCounterValue
        val formattedLabel = SequenceFormatter.format(seqValue, stack.incrementConfig)
        val nextCounter = seqValue + max(1, stack.incrementConfig.stepValue)

        val newTag = TagItem(
            id = UUID.randomUUID().toString(),
            imageId = image.id,
            stackId = stack.id,
            label = formattedLabel,
            sequenceNumber = seqValue,
            normalizedX = clampedX,
            normalizedY = clampedY,
            style = stack.currentDefaultStyle,
            incrementConfigSnapshot = stack.incrementConfig,
            isCustomLabel = false,
            createdAt = System.currentTimeMillis()
        )

        viewModelScope.launch {
            repository.placeTagAndIncrement(newTag, nextCounter)
        }
    }

    fun undoLastTag() {
        val state = uiState.value
        val stack = state.activeStack ?: return
        if (stack.tags.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowSnackbar("No tags to undo"))
            }
            return
        }

        viewModelScope.launch {
            val undone = repository.undoLastTagInStack(stack.id) ?: return@launch
            val targetImg = stack.images.find { it.id == undone.imageId }
            val switchedImage = undone.imageId != state.selectedImageId
            if (switchedImage) {
                internalState.update { it.copy(selectedImageId = undone.imageId) }
            }
            val imgLabel = targetImg?.title ?: "Image"
            val suffixMsg = if (switchedImage) " on $imgLabel" else ""
            _events.emit(
                UiEvent.ShowSnackbar("Undid \"${undone.label}\"$suffixMsg")
            )
        }
    }

    fun updateTagPosition(tagId: String, normalizedX: Float, normalizedY: Float) {
        val stack = uiState.value.activeStack ?: return
        val existing = stack.tags.find { it.id == tagId } ?: return
        val updated = existing.copy(
            normalizedX = normalizedX.coerceIn(0f, 1f),
            normalizedY = normalizedY.coerceIn(0f, 1f)
        )
        viewModelScope.launch {
            repository.updateTag(updated)
        }
    }

    fun openTagInspector(tag: TagItem) {
        internalState.update { it.copy(inspectingTagId = tag.id) }
    }

    fun closeTagInspector() {
        internalState.update { it.copy(inspectingTagId = null) }
    }

    fun saveInspectedTagEdits(tag: TagItem, newLabel: String, newStyle: TagStyle) {
        val trimmed = newLabel.trim().ifEmpty { tag.label }
        val isCustom = tag.isCustomLabel || (trimmed != tag.label)
        val updated = tag.copy(
            label = trimmed,
            style = newStyle,
            isCustomLabel = isCustom
        )
        viewModelScope.launch {
            repository.updateTag(updated)
            internalState.update { it.copy(inspectingTagId = null) }
            _events.emit(UiEvent.ShowSnackbar("Updated \"$trimmed\""))
        }
    }

    fun deleteInspectedTag(tagId: String, renumberSubsequent: Boolean) {
        val stack = uiState.value.activeStack ?: return
        val deletedLabel = stack.tags.find { it.id == tagId }?.label ?: "Tag"
        viewModelScope.launch {
            repository.deleteTagWithOptionalRenumber(
                stackId = stack.id,
                tagId = tagId,
                renumberSubsequent = renumberSubsequent
            )
            internalState.update { it.copy(inspectingTagId = null) }
            val modeText = if (renumberSubsequent) " & re-numbered" else ""
            _events.emit(UiEvent.ShowSnackbar("Deleted \"$deletedLabel\"$modeText"))
        }
    }

    fun openConfigSheet(initialTab: Int = 0) {
        internalState.update {
            it.copy(
                isConfigSheetOpen = true,
                configSheetInitialTab = initialTab
            )
        }
    }

    fun closeConfigSheet() {
        internalState.update { it.copy(isConfigSheetOpen = false) }
    }

    /**
     * Retroactive Sequence Format Change Logic:
     * Checks if existing non-custom tags have a format variation different from newConfig.
     */
    fun requestSaveIncrementConfig(newConfig: IncrementConfig, newCounterValue: Int) {
        val stack = uiState.value.activeStack ?: return
        val sanitizedConfig = newConfig.copy(
            startValue = max(0, newConfig.startValue),
            stepValue = max(1, newConfig.stepValue)
        )
        val sanitizedCounter = max(0, newCounterValue)
        val targetVariation = SequenceFormatVariation(
            prefix = sanitizedConfig.prefix,
            suffix = sanitizedConfig.suffix,
            strategy = sanitizedConfig.strategy
        )

        val variations = stack.distinctSequenceVariations()
        val hasDifferentExistingFormat = variations.any { (variation, _) ->
            variation != targetVariation
        }

        // If no non-custom tags exist or all existing tags already match prefix/suffix/strategy,
        // save immediately without prompting.
        if (variations.isEmpty() || !hasDifferentExistingFormat) {
            viewModelScope.launch {
                repository.applySequenceChanges(
                    stackId = stack.id,
                    newConfig = sanitizedConfig,
                    newCounterValue = sanitizedCounter,
                    selectedVariationsToUpdate = emptySet(),
                    newPreference = null
                )
                internalState.update { it.copy(isConfigSheetOpen = false) }
                val previewNext = SequenceFormatter.format(sanitizedCounter, sanitizedConfig)
                _events.emit(UiEvent.ShowSnackbar("Next tag: $previewNext"))
            }
            return
        }

        when (stack.retroactiveSequencePreference) {
            RetroactiveStylePreference.ASK_ALWAYS -> {
                internalState.update {
                    it.copy(
                        isConfigSheetOpen = false,
                        pendingSequenceChange = PendingSequenceChange(
                            newConfig = sanitizedConfig,
                            newCounterValue = sanitizedCounter,
                            variations = variations
                        )
                    )
                }
            }

            RetroactiveStylePreference.APPLY_TO_NEW_ONLY -> {
                viewModelScope.launch {
                    repository.applySequenceChanges(
                        stackId = stack.id,
                        newConfig = sanitizedConfig,
                        newCounterValue = sanitizedCounter,
                        selectedVariationsToUpdate = emptySet(),
                        newPreference = null
                    )
                    internalState.update { it.copy(isConfigSheetOpen = false) }
                    _events.emit(UiEvent.ShowSnackbar("Sequence applied to future tags only"))
                }
            }

            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING -> {
                viewModelScope.launch {
                    val allVariations = variations.map { it.first }.toSet()
                    val count = repository.applySequenceChanges(
                        stackId = stack.id,
                        newConfig = sanitizedConfig,
                        newCounterValue = sanitizedCounter,
                        selectedVariationsToUpdate = allVariations,
                        newPreference = null
                    )
                    internalState.update { it.copy(isConfigSheetOpen = false) }
                    _events.emit(
                        UiEvent.ShowSnackbar("Updated $count existing tags & future sequence")
                    )
                }
            }
        }
    }

    fun confirmRetroactiveSequenceChoice(
        applyToExisting: Boolean,
        selectedVariations: Set<SequenceFormatVariation>,
        neverShowAgainOnThisStack: Boolean
    ) {
        val stack = uiState.value.activeStack ?: return
        val pending = internalState.value.pendingSequenceChange ?: return

        val updatedPreference = if (neverShowAgainOnThisStack) {
            if (applyToExisting) {
                RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
            } else {
                RetroactiveStylePreference.APPLY_TO_NEW_ONLY
            }
        } else {
            null
        }

        val variationsToUpdate = if (applyToExisting) selectedVariations else emptySet()

        viewModelScope.launch {
            val updatedCount = repository.applySequenceChanges(
                stackId = stack.id,
                newConfig = pending.newConfig,
                newCounterValue = pending.newCounterValue,
                selectedVariationsToUpdate = variationsToUpdate,
                newPreference = updatedPreference
            )
            internalState.update { it.copy(pendingSequenceChange = null) }
            val msg = if (applyToExisting && updatedCount > 0) {
                "Updated $updatedCount existing tags & future sequence"
            } else {
                "Sequence updated for future tags only"
            }
            _events.emit(UiEvent.ShowSnackbar(msg))
        }
    }

    fun dismissRetroactiveSequenceDialog() {
        internalState.update { it.copy(pendingSequenceChange = null) }
    }

    fun adjustCounterByStep(deltaSteps: Int) {
        val stack = uiState.value.activeStack ?: return
        val step = max(1, stack.incrementConfig.stepValue)
        val updated = max(0, stack.currentCounterValue + deltaSteps * step)
        viewModelScope.launch {
            repository.updateCounterValue(stack.id, updated)
        }
    }

    fun setCounterValueDirectly(newValue: Int) {
        val stack = uiState.value.activeStack ?: return
        viewModelScope.launch {
            repository.updateCounterValue(stack.id, max(0, newValue))
        }
    }

    fun requestApplyTagStyle(newStyle: TagStyle) {
        val stack = uiState.value.activeStack ?: return

        if (stack.tags.isEmpty()) {
            viewModelScope.launch {
                repository.applyStyleChanges(
                    stackId = stack.id,
                    newStyle = newStyle,
                    applyToAllExisting = false,
                    newPreference = null
                )
                internalState.update { it.copy(isConfigSheetOpen = false) }
                _events.emit(UiEvent.ShowSnackbar("Style saved"))
            }
            return
        }

        when (stack.retroactiveStylePreference) {
            RetroactiveStylePreference.ASK_ALWAYS -> {
                internalState.update {
                    it.copy(
                        isConfigSheetOpen = false,
                        pendingRetroactiveStyle = newStyle
                    )
                }
            }

            RetroactiveStylePreference.APPLY_TO_NEW_ONLY -> {
                viewModelScope.launch {
                    repository.applyStyleChanges(
                        stackId = stack.id,
                        newStyle = newStyle,
                        applyToAllExisting = false,
                        newPreference = null
                    )
                    internalState.update { it.copy(isConfigSheetOpen = false) }
                    _events.emit(UiEvent.ShowSnackbar("Style applied to future tags only"))
                }
            }

            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING -> {
                viewModelScope.launch {
                    repository.applyStyleChanges(
                        stackId = stack.id,
                        newStyle = newStyle,
                        applyToAllExisting = true,
                        newPreference = null
                    )
                    internalState.update { it.copy(isConfigSheetOpen = false) }
                    _events.emit(
                        UiEvent.ShowSnackbar("Style applied to all ${stack.tags.size} tags")
                    )
                }
            }
        }
    }

    fun confirmRetroactiveStyleChoice(
        applyToAllExisting: Boolean,
        neverShowAgainOnThisStack: Boolean
    ) {
        val stack = uiState.value.activeStack ?: return
        val styleToApply = internalState.value.pendingRetroactiveStyle ?: return

        val updatedPreference = if (neverShowAgainOnThisStack) {
            if (applyToAllExisting) {
                RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
            } else {
                RetroactiveStylePreference.APPLY_TO_NEW_ONLY
            }
        } else {
            null
        }

        viewModelScope.launch {
            repository.applyStyleChanges(
                stackId = stack.id,
                newStyle = styleToApply,
                applyToAllExisting = applyToAllExisting,
                newPreference = updatedPreference
            )
            internalState.update { it.copy(pendingRetroactiveStyle = null) }
            val msg = if (applyToAllExisting) {
                "Updated all ${stack.tags.size} tags & future style"
            } else {
                "Style updated for future tags only"
            }
            _events.emit(UiEvent.ShowSnackbar(msg))
        }
    }

    fun dismissRetroactiveStyleDialog() {
        internalState.update { it.copy(pendingRetroactiveStyle = null) }
    }

    fun setStackSettingsDialogOpen(open: Boolean) {
        internalState.update { it.copy(isStackSettingsDialogOpen = open) }
    }

    fun saveStackSettings(
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) {
        val stack = uiState.value.activeStack ?: return
        viewModelScope.launch {
            repository.updateStackSettings(
                stackId = stack.id,
                newName = newName,
                retroactiveStylePreference = retroactiveStylePreference,
                retroactiveSequencePreference = retroactiveSequencePreference
            )
            internalState.update { it.copy(isStackSettingsDialogOpen = false) }
            _events.emit(UiEvent.ShowSnackbar("Settings saved"))
        }
    }

    fun clearAllTagsInActiveStack(resetCounterToStart: Boolean) {
        val stack = uiState.value.activeStack ?: return
        viewModelScope.launch {
            repository.clearAllTagsInStack(stack.id, resetCounterToStart)
            internalState.update { it.copy(isStackSettingsDialogOpen = false) }
            _events.emit(UiEvent.ShowSnackbar("Cleared all tags"))
        }
    }

    fun setExportSheetOpen(open: Boolean) {
        internalState.update { it.copy(isExportSheetOpen = open) }
    }

    fun exportSaveToGallery(onlyActiveImage: Boolean) {
        val state = uiState.value
        val stack = state.activeStack ?: return
        val targetImageId = if (onlyActiveImage) state.activeImage?.id else null

        viewModelScope.launch {
            internalState.update { it.copy(isBusyExporting = true) }
            val result = StackExportEngine.saveImagesToGallery(
                context = getApplication(),
                stack = stack,
                targetImageId = targetImageId
            )
            internalState.update { it.copy(isBusyExporting = false, isExportSheetOpen = false) }
            when (result) {
                is ExportResult.SavedToGallery -> {
                    _events.emit(
                        UiEvent.ShowSnackbar("Saved ${result.count} photo(s) to Gallery")
                    )
                }

                is ExportResult.Error -> _events.emit(UiEvent.ShowSnackbar(result.message))

                else -> {}
            }
        }
    }

    fun exportShareImages(onlyActiveImage: Boolean) {
        val state = uiState.value
        val stack = state.activeStack ?: return
        val targetImageId = if (onlyActiveImage) state.activeImage?.id else null

        viewModelScope.launch {
            internalState.update { it.copy(isBusyExporting = true) }
            val result = StackExportEngine.shareAnnotatedImages(
                context = getApplication(),
                stack = stack,
                targetImageId = targetImageId
            )
            internalState.update { it.copy(isBusyExporting = false, isExportSheetOpen = false) }
            when (result) {
                is ExportResult.ReadyToShare -> {
                    _events.emit(UiEvent.LaunchShareIntent(result.intent))
                }

                is ExportResult.Error -> _events.emit(UiEvent.ShowSnackbar(result.message))

                else -> {}
            }
        }
    }

    fun exportCsvSummary() {
        val stack = uiState.value.activeStack ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isBusyExporting = true) }
            val result = StackExportEngine.exportStackCsv(
                context = getApplication(),
                stack = stack
            )
            internalState.update { it.copy(isBusyExporting = false, isExportSheetOpen = false) }
            when (result) {
                is ExportResult.ReadyToShare -> {
                    _events.emit(UiEvent.LaunchShareIntent(result.intent))
                }

                is ExportResult.Error -> _events.emit(UiEvent.ShowSnackbar(result.message))

                else -> {}
            }
        }
    }

    private data class InternalViewState(
        val activeStackId: String? = null,
        val selectedImageId: String? = null,
        val isConfigSheetOpen: Boolean = false,
        val configSheetInitialTab: Int = 0,
        val pendingRetroactiveStyle: TagStyle? = null,
        val pendingSequenceChange: PendingSequenceChange? = null,
        val importProgress: ImportProgressState? = null,
        val inspectingTagId: String? = null,
        val isExportSheetOpen: Boolean = false,
        val isStackSettingsDialogOpen: Boolean = false,
        val isNewStackDialogOpen: Boolean = false,
        val isBusyExporting: Boolean = false
    )
}
