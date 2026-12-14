package me.azraftaohid.stacktagger.domain.model

/** How a restored backup combines with the stacks already on the device. */
enum class BackupImportMode {
    /** Adds the backup's stacks next to the existing ones. */
    MERGE,

    /** Deletes every existing stack, then restores the backup's stacks and settings. */
    REPLACE_ALL
}

/**
 * One progress step of a backup export or import; [current] counts up to [total].
 * [cancellable] is false once the transfer is committing and can only run to its end.
 */
data class BackupProgress(
    val label: String,
    val current: Int,
    val total: Int,
    val cancellable: Boolean = true
)

/** What a validated backup file contains, shown before the user confirms an import. */
data class BackupSummary(
    val formatVersion: Int,
    val appVersion: String,
    val exportedAtMillis: Long,
    val stackCount: Int,
    val photoCount: Int,
    val tagCount: Int,
    val settings: AppSettings
)

sealed class BackupInspectResult {
    data class Valid(val summary: BackupSummary) : BackupInspectResult()

    /** [message] is a fixed English sentence, safe to show to the user. */
    data class Invalid(val message: String) : BackupInspectResult()
}

sealed class BackupExportResult {
    data class Success(val stackCount: Int, val photoCount: Int, val tagCount: Int) :
        BackupExportResult()

    /** [message] is a fixed English sentence, safe to show to the user. */
    data class Failure(val message: String) : BackupExportResult()
}

sealed class BackupImportResult {
    data class Success(
        val mode: BackupImportMode,
        val stackCount: Int,
        val photoCount: Int,
        val tagCount: Int
    ) : BackupImportResult()

    /** [message] is a fixed English sentence, safe to show to the user. */
    data class Failure(val message: String) : BackupImportResult()
}
