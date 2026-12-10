package me.azraftaohid.stacktagger.ui.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.domain.StackRepository
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.countOf
import me.azraftaohid.stacktagger.ui.workspace.ImportProgressState

/** One-off events of the Home destination. */
sealed interface HomeEvent {
    data class ShowMessage(val message: String) : HomeEvent

    data class OpenStack(val stackId: String) : HomeEvent
}

/**
 * Stacks Home. The new-stack draft (`name`, `prefix`, `startValue`) lives in [savedStateHandle],
 * so a stack created after a Photo Picker round trip with process death keeps what was typed.
 */
class StacksHomeViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: StackRepository,
    val demoAvailable: Boolean
) : ViewModel() {
    private val eventChannel = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = eventChannel.receiveAsFlow()

    val stacks: StateFlow<List<StackSummary>> = repository.observeStackSummaries().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val isCreateDialogOpen: StateFlow<Boolean> =
        savedStateHandle.getStateFlow(KEY_CREATE_DIALOG_OPEN, false)

    /** The stack the delete confirmation dialog names, with its photo and tag counts. */
    val stackPendingDeletion: StateFlow<StackSummary?> = combine(
        repository.observeStackSummaries(),
        savedStateHandle.getStateFlow<String?>(KEY_PENDING_DELETE_ID, null)
    ) { summaries, pendingId ->
        pendingId?.let { id -> summaries.find { it.id == id } }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    private val importProgressState = MutableStateFlow<ImportProgressState?>(null)
    val importProgress: StateFlow<ImportProgressState?> = importProgressState.asStateFlow()

    init {
        // Home is the start destination; the repository runs this once per process.
        viewModelScope.launch { repository.pruneOrphanedFiles() }
    }

    fun openCreateDialog() {
        savedStateHandle[KEY_CREATE_DIALOG_OPEN] = true
    }

    fun dismissCreateDialog() {
        savedStateHandle[KEY_CREATE_DIALOG_OPEN] = false
    }

    /** Saves the draft before the Photo Picker opens; the picked photos create the stack. */
    fun saveDraftAndClose(name: String, prefix: String, startValue: Int) {
        savedStateHandle[KEY_DRAFT_NAME] = name
        savedStateHandle[KEY_DRAFT_PREFIX] = prefix
        savedStateHandle[KEY_DRAFT_START_VALUE] = startValue
        savedStateHandle[KEY_CREATE_DIALOG_OPEN] = false
    }

    /** Creates a stack from [sourceUris] (content URI strings) with the saved draft. */
    fun createStackFromPhotos(sourceUris: List<String>) {
        if (sourceUris.isEmpty()) return
        val name = savedStateHandle.get<String>(KEY_DRAFT_NAME).orEmpty()
            .ifBlank { DEFAULT_STACK_NAME }
        val prefix = savedStateHandle.get<String>(KEY_DRAFT_PREFIX) ?: DEFAULT_PREFIX
        val startValue = savedStateHandle.get<Int>(KEY_DRAFT_START_VALUE) ?: DEFAULT_START_VALUE

        viewModelScope.launch {
            importProgressState.value = ImportProgressState(
                current = 1,
                total = sourceUris.size,
                label = "Importing photos for “$name”…"
            )
            val created = repository.createStack(
                name = name,
                incrementConfig = IncrementConfig(
                    prefix = prefix,
                    startValue = startValue.coerceAtLeast(0),
                    stepValue = 1
                ),
                defaultStyle = TagStyle(),
                sourceUris = sourceUris,
                onProgress = { current, total ->
                    importProgressState.value = ImportProgressState(
                        current = current,
                        total = total,
                        label = "Importing photo $current of $total…"
                    )
                }
            )
            importProgressState.value = null
            val stackId = created.stackId
            if (stackId == null) {
                eventChannel.send(HomeEvent.ShowMessage(IMPORT_FAILED_MESSAGE))
            } else {
                eventChannel.send(HomeEvent.ShowMessage(createdMessage(name, created.importResult)))
                eventChannel.send(HomeEvent.OpenStack(stackId))
            }
        }
    }

    fun loadSampleStack() {
        if (!demoAvailable) return
        savedStateHandle[KEY_CREATE_DIALOG_OPEN] = false
        viewModelScope.launch {
            val count = repository.observeStackSummaries().first().size + 1
            val stackId = repository.loadDemoStack(name = "Sample Stack #$count") ?: return@launch
            eventChannel.send(HomeEvent.ShowMessage("Sample stack loaded"))
            eventChannel.send(HomeEvent.OpenStack(stackId))
        }
    }

    /** Asks for confirmation before [stackId] is deleted; see [stackPendingDeletion]. */
    fun requestDeleteStack(stackId: String) {
        savedStateHandle[KEY_PENDING_DELETE_ID] = stackId
    }

    fun dismissDeleteStack() {
        savedStateHandle[KEY_PENDING_DELETE_ID] = null
    }

    fun confirmDeleteStack() {
        val stackId = savedStateHandle.get<String>(KEY_PENDING_DELETE_ID) ?: return
        savedStateHandle[KEY_PENDING_DELETE_ID] = null
        viewModelScope.launch {
            val name = repository.observeStackSummaries().first()
                .find { it.id == stackId }?.name ?: "Stack"
            repository.deleteStack(stackId)
            eventChannel.send(HomeEvent.ShowMessage("Deleted “$name”"))
        }
    }

    private fun createdMessage(name: String, result: ImportResult): String {
        val counts = if (result.failed > 0) {
            "${result.imported} imported, ${result.failed} failed"
        } else {
            countOf(result.imported, "photo")
        }
        return "Created “$name” ($counts)"
    }

    companion object {
        const val DEFAULT_STACK_NAME = "New Stack"
        const val DEFAULT_PREFIX = "bag-"
        const val DEFAULT_START_VALUE = 1
        const val IMPORT_FAILED_MESSAGE = "Could not import the selected photos."

        private const val STOP_TIMEOUT_MILLIS = 5_000L
        internal const val KEY_CREATE_DIALOG_OPEN = "home.createDialogOpen"
        internal const val KEY_DRAFT_NAME = "home.draft.name"
        internal const val KEY_DRAFT_PREFIX = "home.draft.prefix"
        internal const val KEY_DRAFT_START_VALUE = "home.draft.startValue"
        internal const val KEY_PENDING_DELETE_ID = "home.pendingDeleteStackId"
    }
}
