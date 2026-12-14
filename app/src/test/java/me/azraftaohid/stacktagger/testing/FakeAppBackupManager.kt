package me.azraftaohid.stacktagger.testing

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.domain.AppBackupManager
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary

/**
 * In-memory [AppBackupManager] for ViewModel tests. Each call is recorded, reports
 * [progressSteps], then waits on [gate] when one is set (so a test can observe or cancel a
 * transfer in flight) before returning the configured result. With [finishDespiteCancel] the wait
 * cannot be cancelled, like a real transfer that has started committing.
 */
class FakeAppBackupManager : AppBackupManager {
    var fileName = "stacktagger-backup-test.zip"
    var exportResult: BackupExportResult = BackupExportResult.Success(2, 5, 9)
    var inspectResult: BackupInspectResult = BackupInspectResult.Valid(SUMMARY)
    var importResult: (BackupImportMode) -> BackupImportResult = { mode ->
        BackupImportResult.Success(mode, stackCount = 2, photoCount = 5, tagCount = 9)
    }
    var progressSteps: List<BackupProgress> = emptyList()

    /** When set, every call suspends here after reporting progress until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    /** When true, the wait on [gate] ignores cancellation and the call returns its result. */
    var finishDespiteCancel = false

    val exportCalls = mutableListOf<String>()
    val inspectCalls = mutableListOf<String>()
    val importCalls = mutableListOf<Pair<String, BackupImportMode>>()

    /** The progress callback of the latest export or import, to report late progress. */
    var lastProgressSink: ((BackupProgress) -> Unit)? = null
        private set

    /** How many calls were cancelled while waiting on [gate]. */
    var cancellations = 0
        private set

    override fun suggestedBackupFileName(nowMillis: Long): String = fileName

    override suspend fun exportBackup(
        destinationUri: String,
        onProgress: (BackupProgress) -> Unit
    ): BackupExportResult {
        exportCalls += destinationUri
        run(onProgress)
        return exportResult
    }

    override suspend fun inspectBackup(sourceUri: String): BackupInspectResult {
        inspectCalls += sourceUri
        run(onProgress = null)
        return inspectResult
    }

    override suspend fun importBackup(
        sourceUri: String,
        mode: BackupImportMode,
        onProgress: (BackupProgress) -> Unit
    ): BackupImportResult {
        importCalls += sourceUri to mode
        run(onProgress)
        return importResult(mode)
    }

    private suspend fun run(onProgress: ((BackupProgress) -> Unit)?) {
        if (onProgress != null) {
            lastProgressSink = onProgress
            progressSteps.forEach(onProgress)
        }
        try {
            if (finishDespiteCancel) {
                withContext(NonCancellable) { gate?.await() }
            } else {
                gate?.await()
            }
        } catch (e: CancellationException) {
            cancellations++
            throw e
        }
    }

    companion object {
        val SUMMARY = BackupSummary(
            formatVersion = 1,
            appVersion = "1.2.3",
            exportedAtMillis = 1_765_000_000_000L,
            stackCount = 2,
            photoCount = 5,
            tagCount = 9,
            settings = AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096)
        )
    }
}
