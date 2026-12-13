package me.azraftaohid.stacktagger.domain

import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress

/**
 * Full-app backup and restore: every stack, photo, tag and the app settings in one file.
 * URIs are passed as strings so the domain stays free of `android.*`.
 */
interface AppBackupManager {
    /** A file name for the system "create document" picker, stamped with [nowMillis]. */
    fun suggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String

    suspend fun exportBackup(
        destinationUri: String,
        onProgress: (BackupProgress) -> Unit = {}
    ): BackupExportResult

    /** Reads and validates [sourceUri] without changing any app data. */
    suspend fun inspectBackup(sourceUri: String): BackupInspectResult

    suspend fun importBackup(
        sourceUri: String,
        mode: BackupImportMode,
        onProgress: (BackupProgress) -> Unit = {}
    ): BackupImportResult
}
