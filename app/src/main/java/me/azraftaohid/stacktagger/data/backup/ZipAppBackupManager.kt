package me.azraftaohid.stacktagger.data.backup

import android.content.ContentResolver
import android.content.Context
import android.database.SQLException
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.core.net.toUri
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.db.StackDao
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.AppBackupManager
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress

/**
 * [AppBackupManager] writing one ZIP archive: `manifest.json` (deflated) first, then each photo
 * stored byte for byte (EXIF untouched) as `photos/<stackId>/<file>.jpg`.
 *
 * A restore reads the archive twice: pass 1 validates every entry and the manifest, pass 2
 * extracts the photos under freshly generated IDs. Rows are inserted in one transaction only once
 * every photo is extracted and verified; until then any failure or cancellation deletes every
 * extracted file and leaves the database untouched. Replaced stacks' folders are deleted only
 * after the transaction commits. Once the commit starts it runs to its end, and a cancellation
 * that arrives during it yields the committed result instead.
 *
 * An export that fails or is cancelled deletes its partly written destination document through
 * [deleteDocument] (or directly, for a `file://` URI) on a best-effort basis.
 */
class ZipAppBackupManager(
    context: Context,
    private val stackDao: StackDao,
    private val fileStore: ImageFileStore,
    private val settingsRepository: SettingsRepository,
    private val appVersion: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AppBackupManager {
    /** Deletes a `content://` document; replaceable so tests need no document provider. */
    internal var deleteDocument: (ContentResolver, Uri) -> Boolean =
        DocumentsContract::deleteDocument

    private val contentResolver = context.applicationContext.contentResolver

    override fun suggestedBackupFileName(nowMillis: Long): String {
        val stamp = SimpleDateFormat(FILE_NAME_DATE_PATTERN, Locale.ROOT).format(Date(nowMillis))
        return "stacktagger-backup-$stamp.zip"
    }

    override suspend fun exportBackup(
        destinationUri: String,
        onProgress: (BackupProgress) -> Unit
    ): BackupExportResult {
        // Outside withContext: cancellation can also strike when withContext returns. Set only
        // once the archive is closed, so a finished export is neither deleted nor reported as
        // cancelled.
        var completedResult: BackupExportResult.Success? = null
        return try {
            withContext(ioDispatcher) {
                writeBackup(destinationUri, onProgress).also { completedResult = it }
            }
        } catch (e: CancellationException) {
            completedResult ?: throw e
        } catch (e: BackupExportException) {
            Log.w(TAG, "Backup export stopped", e)
            BackupExportResult.Failure(e.userMessage)
        } catch (e: IOException) {
            exportFailure(e)
        } catch (e: SecurityException) {
            exportFailure(e)
        } catch (e: IllegalArgumentException) {
            exportFailure(e)
        } finally {
            // Runs after writeBackup closed the archive stream, so nothing writes to it anymore.
            if (completedResult == null) {
                withContext(NonCancellable + ioDispatcher) { deletePartialExport(destinationUri) }
            }
        }
    }

    override suspend fun inspectBackup(sourceUri: String): BackupInspectResult = try {
        withContext(ioDispatcher) {
            BackupInspectResult.Valid(scanArchive(sourceUri).manifest.toSummary())
        }
    } catch (e: InvalidBackupException) {
        inspectFailure(e, e.userMessage)
    } catch (e: IOException) {
        inspectFailure(e, readFailureMessage(e))
    } catch (e: SecurityException) {
        inspectFailure(e, MESSAGE_READ_FAILED)
    } catch (e: IllegalArgumentException) {
        inspectFailure(e, MESSAGE_READ_FAILED)
    } catch (e: OutOfMemoryError) {
        inspectFailure(e, MESSAGE_OUT_OF_MEMORY)
    }

    override suspend fun importBackup(
        sourceUri: String,
        mode: BackupImportMode,
        onProgress: (BackupProgress) -> Unit
    ): BackupImportResult {
        // Outside withContext: cancellation can also strike when withContext returns.
        val createdStackIds = mutableSetOf<String>()
        var committed = false
        // The outcome of a committed restore, returned even if a cancellation arrives after it.
        var committedResult: BackupImportResult? = null
        return try {
            withContext(ioDispatcher) {
                onProgress(BackupProgress(LABEL_CHECKING, 0, 1))
                val manifest = scanArchive(sourceUri).manifest
                val plan = manifest.toRestorePlan()
                val paths = extractPhotos(sourceUri, plan, createdStackIds, onProgress)
                // A cancellation that arrived with the last photo still rolls everything back.
                currentCoroutineContext().ensureActive()
                val total = plan.photos.size
                onProgress(BackupProgress(LABEL_SAVING, total, total, cancellable = false))
                // Once the rows commit, the restore must finish: their files are now in use.
                withContext(NonCancellable) {
                    val oldStackIds = stackDao.importStacks(
                        stacks = plan.stacks,
                        images = plan.imageEntities(paths),
                        tags = plan.tags,
                        replaceExisting = mode == BackupImportMode.REPLACE_ALL
                    )
                    committed = true
                    val result = try {
                        settingsRepository.update { manifest.settings }
                        BackupImportResult.Success(mode, plan.stacks.size, total, plan.tags.size)
                    } catch (e: IOException) {
                        importFailure(e, MESSAGE_SETTINGS_NOT_SAVED)
                    } finally {
                        fileStore.deleteStackDirectories(oldStackIds)
                    }
                    committedResult = result
                    result
                }
            }
        } catch (e: CancellationException) {
            committedResult ?: throw e
        } catch (e: InvalidBackupException) {
            importFailure(e, e.userMessage)
        } catch (e: IOException) {
            importFailure(e, if (committed) MESSAGE_SETTINGS_NOT_SAVED else readFailureMessage(e))
        } catch (e: SecurityException) {
            importFailure(e, MESSAGE_READ_FAILED)
        } catch (e: IllegalArgumentException) {
            importFailure(e, MESSAGE_IMPORT_FAILED)
        } catch (e: SQLException) {
            importFailure(e, MESSAGE_IMPORT_FAILED)
        } catch (e: OutOfMemoryError) {
            importFailure(e, MESSAGE_OUT_OF_MEMORY)
        } finally {
            if (!committed) {
                withContext(NonCancellable + ioDispatcher) {
                    fileStore.deleteStackDirectories(createdStackIds)
                }
            }
        }
    }

    private suspend fun writeBackup(
        destinationUri: String,
        onProgress: (BackupProgress) -> Unit
    ): BackupExportResult.Success {
        val settings = settingsRepository.settings.first()
        val stacks = stackDao.getAllStacksWithDetails()
        val photos = stacks.flatMap { details -> details.images.sortedBy { it.displayOrder } }
            .map { image ->
                val file = fileStore.resolveExistingFile(image.relativePath)
                    ?: throw BackupExportException(MESSAGE_MISSING_PHOTO)
                image.archivePath() to file
            }
        val manifest = BackupManifest(
            formatVersion = BackupManifestCodec.CURRENT_FORMAT_VERSION,
            appVersion = appVersion,
            exportedAtMillis = System.currentTimeMillis(),
            settings = settings,
            stacks = stacks.map { it.toBackupRecord() }
        )
        onProgress(BackupProgress(LABEL_PREPARING, 0, photos.size))
        val output = contentResolver.openOutputStream(destinationUri.toUri())
            ?: throw BackupExportException(MESSAGE_EXPORT_FAILED)
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(
                ZipEntry(BackupManifestCodec.MANIFEST_ENTRY_NAME).apply {
                    method = ZipEntry.DEFLATED
                }
            )
            BackupManifestCodec.write(manifest, zip)
            zip.closeEntry()
            photos.forEachIndexed { index, (archivePath, file) ->
                writeStoredEntry(zip, archivePath, file)
                onProgress(BackupProgress(LABEL_EXPORTING, index + 1, photos.size))
            }
        }
        return BackupExportResult.Success(
            stackCount = manifest.stacks.size,
            photoCount = photos.size,
            tagCount = manifest.stacks.sumOf { it.tags.size }
        )
    }

    /** Writes [file] uncompressed: JPEGs do not shrink, and STORED needs its CRC up front. */
    private suspend fun writeStoredEntry(zip: ZipOutputStream, name: String, file: File) {
        val crc = CRC32()
        val size = file.inputStream().use { input ->
            copyChunks(input) { buffer, count -> crc.update(buffer, 0, count) }
        }
        zip.putNextEntry(
            ZipEntry(name).apply {
                method = ZipEntry.STORED
                this.size = size
                compressedSize = size
                this.crc = crc.value
            }
        )
        file.inputStream().use { input ->
            copyChunks(input) { buffer, count -> zip.write(buffer, 0, count) }
        }
        zip.closeEntry()
    }

    private suspend inline fun copyChunks(
        input: InputStream,
        consume: (ByteArray, Int) -> Unit
    ): Long {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        var count = input.read(buffer)
        while (count >= 0) {
            currentCoroutineContext().ensureActive()
            consume(buffer, count)
            total += count
            count = input.read(buffer)
        }
        return total
    }

    /** Pass 1, shared by inspect and import: the validated manifest, if it fits in storage. */
    private suspend fun scanArchive(sourceUri: String): ScannedArchive {
        val job = currentCoroutineContext()[Job]
        val scanned = openSource(sourceUri).use { scanBackupArchive(it, job) }
        if (scanned.photoBytes > fileStore.usableStorageBytes()) {
            throw InvalidBackupException(BackupArchiveMessages.NOT_ENOUGH_SPACE)
        }
        return scanned
    }

    /**
     * Pass 2: extracts every photo of [plan] under its new IDs, recording each stack folder it
     * creates in [createdStackIds] before writing to it. Returns new image ID to stored path.
     */
    private suspend fun extractPhotos(
        sourceUri: String,
        plan: RestorePlan,
        createdStackIds: MutableSet<String>,
        onProgress: (BackupProgress) -> Unit
    ): Map<String, String> {
        val photosByPath = plan.photos.associateBy { it.archivePath }
        val storedPaths = HashMap<String, String>()
        val job = currentCoroutineContext()[Job]
        openSource(sourceUri).use { input ->
            val reader = BackupArchiveReader(input, job)
            var name = reader.nextEntryName()
            while (name != null) {
                val photo = photosByPath[name]
                if (photo == null) {
                    reader.skipEntry()
                } else {
                    createdStackIds += photo.stackId
                    val remaining = MAX_TOTAL_EXTRACT_BYTES - reader.totalBytes
                    val stored = fileStore.writeRawPhotoStream(
                        stackId = photo.stackId,
                        imageId = photo.imageId,
                        input = reader.entryStream(MAX_PHOTO_BYTES),
                        maxBytes = minOf(MAX_PHOTO_BYTES, remaining)
                    ) ?: throw InvalidBackupException(BackupArchiveMessages.DAMAGED_PHOTO)
                    storedPaths[photo.imageId] = stored.first
                    onProgress(BackupProgress(LABEL_RESTORING, storedPaths.size, plan.photos.size))
                }
                name = reader.nextEntryName()
            }
        }
        if (storedPaths.size != plan.photos.size) {
            throw InvalidBackupException(BackupArchiveMessages.INCOMPLETE)
        }
        return storedPaths
    }

    private fun openSource(sourceUri: String): InputStream =
        contentResolver.openInputStream(sourceUri.toUri())
            ?: throw IOException("No input stream for the backup file")

    /**
     * Best-effort removal of a failed or cancelled export's destination. Some document providers
     * cannot delete documents; that is logged and ignored, so the original outcome stands.
     */
    private fun deletePartialExport(destinationUri: String) {
        val uri = destinationUri.toUri()
        try {
            val deleted = when (uri.scheme) {
                ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).delete() } ?: false
                ContentResolver.SCHEME_CONTENT -> deleteDocument(contentResolver, uri)
                else -> false
            }
            if (!deleted) Log.w(TAG, "Partial backup file was not deleted")
        } catch (e: SecurityException) {
            partialExportNotDeleted(e)
        } catch (e: IllegalArgumentException) {
            partialExportNotDeleted(e)
        } catch (e: UnsupportedOperationException) {
            partialExportNotDeleted(e)
        } catch (e: IOException) {
            // Includes the FileNotFoundException of a document that is already gone.
            partialExportNotDeleted(e)
        }
    }

    private fun partialExportNotDeleted(e: Exception) {
        Log.w(TAG, "Partial backup file could not be deleted", e)
    }

    private fun exportFailure(e: Exception): BackupExportResult.Failure {
        Log.w(TAG, "Backup export failed", e)
        return BackupExportResult.Failure(MESSAGE_EXPORT_FAILED)
    }

    private fun inspectFailure(e: Throwable, message: String): BackupInspectResult.Invalid {
        Log.w(TAG, "Backup file rejected", e)
        return BackupInspectResult.Invalid(message)
    }

    private fun importFailure(e: Throwable, message: String): BackupImportResult.Failure {
        Log.w(TAG, "Backup import failed", e)
        return BackupImportResult.Failure(message)
    }

    /** A malformed or truncated ZIP is an invalid backup; any other read error is just that. */
    private fun readFailureMessage(e: IOException): String =
        if (e is ZipException || e is EOFException) {
            BackupManifestCodec.MESSAGE_INVALID
        } else {
            MESSAGE_READ_FAILED
        }

    /** An export that cannot go on; [userMessage] is a fixed English sentence. */
    private class BackupExportException(val userMessage: String) : Exception(userMessage)

    private companion object {
        const val TAG = "ZipAppBackupManager"
        const val FILE_NAME_DATE_PATTERN = "yyyyMMdd-HHmm"
        const val COPY_BUFFER_BYTES = 64 * 1024

        const val LABEL_PREPARING = "Preparing backup…"
        const val LABEL_EXPORTING = "Exporting photos…"
        const val LABEL_CHECKING = "Checking backup…"
        const val LABEL_RESTORING = "Restoring photos…"
        const val LABEL_SAVING = "Saving restored data…"

        const val MESSAGE_EXPORT_FAILED = "The backup could not be saved."
        const val MESSAGE_MISSING_PHOTO =
            "A photo in your library is missing, so the backup could not be created."
        const val MESSAGE_READ_FAILED = "The backup file could not be read."
        const val MESSAGE_IMPORT_FAILED = "The backup could not be restored."
        const val MESSAGE_OUT_OF_MEMORY = "There is not enough memory to restore this backup."
        const val MESSAGE_SETTINGS_NOT_SAVED =
            "Your stacks were restored, but the app settings could not be saved."
    }
}
