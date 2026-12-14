package me.azraftaohid.stacktagger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import me.azraftaohid.stacktagger.domain.AppBackupManager
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.ui.countOf

/** Where a full-app backup export or import stands; at most one runs at a time. */
sealed interface BackupTransferState {
    data object Idle : BackupTransferState

    data class Exporting(val progress: BackupProgress) : BackupTransferState

    /** The picked file is being validated before the user chooses how to import it. */
    data object Inspecting : BackupTransferState

    /** A valid backup awaits the user's choice of [BackupImportMode]. */
    data class ConfirmImport(val sourceUri: String, val summary: BackupSummary) :
        BackupTransferState

    data class Importing(val progress: BackupProgress) : BackupTransferState
}

/** One-off events of the Settings destination. */
sealed interface SettingsEvent {
    data class ShowMessage(val message: String) : SettingsEvent
}

/**
 * The `settings` destination. Every change is written straight to [repository]; the photo
 * metadata choice is read at export time and the import size at the next import.
 * [versionName] is the installed build's version, shown in the screen's footer.
 *
 * Full-app backups run through [backupManager], one transfer at a time: a request made while
 * [backupState] is not [BackupTransferState.Idle] is ignored.
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val backupManager: AppBackupManager,
    val versionName: String
) : ViewModel() {
    /** The stored settings, or null until they have been read once. */
    val settings: StateFlow<AppSettings?> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val maxImportDimensionOptions: List<Int> = AppSettings.MAX_IMPORT_DIMENSION_OPTIONS

    private val backupStateFlow = MutableStateFlow<BackupTransferState>(BackupTransferState.Idle)
    val backupState: StateFlow<BackupTransferState> = backupStateFlow.asStateFlow()

    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = eventChannel.receiveAsFlow()

    /** The export, inspection or import in flight, so the user can cancel it. */
    private var transferJob: Job? = null

    fun setKeepPhotoMetadata(keep: Boolean) {
        viewModelScope.launch {
            repository.update { it.copy(keepPhotoMetadata = keep) }
        }
    }

    /** Ignores a value that is not one of [maxImportDimensionOptions]. */
    fun setMaxImportDimension(dimension: Int) {
        if (dimension !in maxImportDimensionOptions) return
        viewModelScope.launch {
            repository.update { it.copy(maxImportDimension = dimension) }
        }
    }

    /** A file name for the "create document" picker, stamped with the current time. */
    fun suggestedBackupFileName(): String = backupManager.suggestedBackupFileName()

    /** Writes a full backup to [destinationUri], a document the user just created. */
    fun exportBackupTo(destinationUri: String) {
        if (backupStateFlow.value != BackupTransferState.Idle) return
        backupStateFlow.value = BackupTransferState.Exporting(STARTING)
        startTransfer {
            val job = coroutineContext.job
            val result = backupManager.exportBackup(destinationUri) { progress ->
                showProgress(job, BackupTransferState.Exporting(progress))
            }
            exportMessage(result)
        }
    }

    /** Validates [sourceUri]; a valid backup moves to [BackupTransferState.ConfirmImport]. */
    fun inspectBackupFrom(sourceUri: String) {
        if (backupStateFlow.value != BackupTransferState.Idle) return
        backupStateFlow.value = BackupTransferState.Inspecting
        startTransfer {
            when (val result = backupManager.inspectBackup(sourceUri)) {
                is BackupInspectResult.Valid -> {
                    // A cancelled inspection must not open the confirmation dialog.
                    ensureActive()
                    transferJob = null
                    backupStateFlow.value =
                        BackupTransferState.ConfirmImport(sourceUri, result.summary)
                    null
                }

                is BackupInspectResult.Invalid -> result.message
            }
        }
    }

    /** Imports the backup awaiting confirmation; does nothing when none is. */
    fun confirmImport(mode: BackupImportMode) {
        val pending = backupStateFlow.value as? BackupTransferState.ConfirmImport ?: return
        backupStateFlow.value = BackupTransferState.Importing(STARTING)
        startTransfer {
            val job = coroutineContext.job
            val result = backupManager.importBackup(pending.sourceUri, mode) { progress ->
                showProgress(job, BackupTransferState.Importing(progress))
            }
            importMessage(result)
        }
    }

    fun dismissImportConfirmation() {
        backupStateFlow.update { current ->
            if (current is BackupTransferState.ConfirmImport) BackupTransferState.Idle else current
        }
    }

    /**
     * Asks the transfer in flight to stop; anything it wrote is rolled back by [backupManager].
     * The transfer ends itself: as cancelled, or with its real result if it had already
     * committed and could no longer stop.
     */
    fun cancelActiveTransfer() {
        transferJob?.cancel()
    }

    /**
     * Runs [block] as the transfer in flight, then ends it with the message [block] returns
     * (none when it moved on to another state itself), or as cancelled.
     *
     * Records the transfer's job before it runs: on `Main.immediate` a transfer that never
     * suspends would otherwise finish before [transferJob] is set, leaving a stale job.
     */
    private fun startTransfer(block: suspend CoroutineScope.() -> String?) {
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val message = try {
                block()
            } catch (e: CancellationException) {
                finishTransfer(CANCELLED_MESSAGE)
                throw e
            }
            if (message != null) finishTransfer(message)
        }
        transferJob = job
        job.start()
    }

    /**
     * Shows [next] only while [job] is the active transfer and the state is still of [next]'s
     * kind, so a late callback (progress arrives on an I/O thread) cannot reopen a dialog.
     */
    private fun showProgress(job: Job, next: BackupTransferState) {
        if (!job.isActive || transferJob !== job) return
        backupStateFlow.update { current -> if (current::class == next::class) next else current }
    }

    /** Returns to idle and shows [message]; never suspends, so a cancelled job can call it. */
    private fun finishTransfer(message: String) {
        transferJob = null
        backupStateFlow.value = BackupTransferState.Idle
        eventChannel.trySend(SettingsEvent.ShowMessage(message))
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val CANCELLED_MESSAGE = "Backup transfer cancelled."

        /** Shown until the manager reports its first step; no total yet, so indeterminate. */
        val STARTING = BackupProgress(label = "Starting…", current = 0, total = 0)

        fun exportMessage(result: BackupExportResult): String = when (result) {
            is BackupExportResult.Success ->
                "Backup exported: ${contents(
                    result.stackCount,
                    result.photoCount,
                    result.tagCount
                )}."

            is BackupExportResult.Failure -> result.message
        }

        fun importMessage(result: BackupImportResult): String = when (result) {
            is BackupImportResult.Success -> {
                val contents = contents(result.stackCount, result.photoCount, result.tagCount)
                when (result.mode) {
                    BackupImportMode.MERGE -> "Backup merged: added $contents."
                    BackupImportMode.REPLACE_ALL -> "Backup restored: $contents."
                }
            }

            is BackupImportResult.Failure -> result.message
        }

        fun contents(stacks: Int, photos: Int, tags: Int): String =
            "${countOf(stacks, "stack")}, ${countOf(photos, "photo")}, ${countOf(tags, "tag")}"
    }
}
