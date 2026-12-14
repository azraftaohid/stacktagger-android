package me.azraftaohid.stacktagger.data.backup

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.StackWithDetails
import me.azraftaohid.stacktagger.data.db.TagItemEntity
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.testing.FakeSettingsRepository
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Full backup round trips (Replace All and Merge) against a real Room database and real photo
 * files, archive validation, and rollback of failed or cancelled restores.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ZipAppBackupManagerTest : BackupManagerTestBase() {
    // region round trips

    @Test
    fun `replace all restores every field under fresh ids and deletes existing stacks`() {
        seedAlpha()
        seedBeta()
        runBlocking { settings.update { BACKED_UP_SETTINGS } }
        val before = allStacks()
        val photoBytesBefore = photoBytesByOrder(before)
        val backup = exportBackup()
        seedPlain(STACK_C, "Doomed")
        runBlocking { settings.update { AppSettings() } }

        val result = import(backup, BackupImportMode.REPLACE_ALL)

        assertEquals(BackupImportResult.Success(BackupImportMode.REPLACE_ALL, 2, 3, 3), result)
        val after = allStacks()
        assertEquals(before.map(::withoutIds), after.map(::withoutIds))
        assertFreshIds(before, after)
        assertEquals(BACKED_UP_SETTINGS, settings.settings.value)
        listOf(STACK_A, STACK_B, STACK_C).forEach { assertFalse(stackDir(it).exists()) }
        assertEquals(storedPathsOf(after), storedFiles())
        val photoBytesAfter = photoBytesByOrder(after)
        assertEquals(photoBytesBefore.keys, photoBytesAfter.keys)
        photoBytesAfter.forEach { (key, bytes) ->
            assertArrayEquals(photoBytesBefore.getValue(key), bytes)
        }
        val restoredFirst = after.first { it.stack.name == "Alpha" }.images.first()
        val exif = ExifInterface(File(context.filesDir, restoredFirst.relativePath))
        assertEquals(EXIF_MAKE, exif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals(EXIF_DATE, exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
    }

    @Test
    fun `merge adds independent copies next to untouched existing stacks`() {
        seedAlpha()
        runBlocking { settings.update { BACKED_UP_SETTINGS } }
        val original = allStacks().single()
        val backup = exportBackup()
        seedPlain(STACK_C, "Existing")
        runBlocking { settings.update { AppSettings() } }
        val existingFilesBefore = storedFiles().associateWith { readStored(it) }
        val existingRows = allStacks()

        val first = import(backup, BackupImportMode.MERGE)
        val second = import(backup, BackupImportMode.MERGE)

        val expected = BackupImportResult.Success(BackupImportMode.MERGE, 1, 2, 3)
        assertEquals(expected, first)
        assertEquals(expected, second)
        val after = allStacks()
        assertEquals(4, after.size)
        existingRows.forEach { row -> assertTrue(row in after) }
        existingFilesBefore.forEach { (path, bytes) -> assertArrayEquals(bytes, readStored(path)) }
        val copies = after.filter { it.stack.name == "Alpha" && it.stack.id != STACK_A }
        assertEquals(2, copies.size)
        copies.forEach { copy -> assertEquals(withoutIds(original), withoutIds(copy)) }
        assertFreshIds(listOf(original), listOf(copies[0]))
        assertFreshIds(listOf(original, copies[0]), listOf(copies[1]))
        assertEquals(storedPathsOf(after), storedFiles())
        assertEquals(BACKED_UP_SETTINGS, settings.settings.value)
    }

    @Test
    fun `a backup with no stacks restores only the settings`() {
        runBlocking { settings.update { BACKED_UP_SETTINGS } }
        val target = backupFile()

        val exported = runBlocking { manager.exportBackup(uriOf(target)) }
        runBlocking { settings.update { AppSettings() } }
        val inspected = inspect(target)
        val imported = import(target, BackupImportMode.REPLACE_ALL)

        assertEquals(BackupExportResult.Success(0, 0, 0), exported)
        assertEquals(0, (inspected as BackupInspectResult.Valid).summary.stackCount)
        assertEquals(BackupImportResult.Success(BackupImportMode.REPLACE_ALL, 0, 0, 0), imported)
        assertEquals(BACKED_UP_SETTINGS, settings.settings.value)
        assertTrue(allStacks().isEmpty())
    }

    @Test
    fun `export writes the manifest first and deflated, then each photo stored`() {
        seedAlpha()
        val progress = mutableListOf<BackupProgress>()
        val target = backupFile()

        val result = runBlocking { manager.exportBackup(uriOf(target)) { progress += it } }

        assertEquals(BackupExportResult.Success(1, 2, 3), result)
        ZipFile(target).use { zip ->
            val entries = zip.entries().toList()
            assertEquals(BackupManifestCodec.MANIFEST_ENTRY_NAME, entries.first().name)
            assertEquals(ZipEntry.DEFLATED, entries.first().method)
            assertEquals(
                listOf(0, 1).map { "photos/$STACK_A/img_${imageIdOf(STACK_A, it)}.jpg" },
                entries.drop(1).map { it.name }
            )
            assertTrue(entries.drop(1).all { it.method == ZipEntry.STORED })
        }
        assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), progress.map { it.current to it.total })
    }

    @Test
    fun `export fails cleanly when a stored photo is missing`() {
        seedAlpha()
        deleteSecondAlphaPhoto()
        // The document picker has already created the (empty) destination document.
        val target = backupFile().apply { createNewFile() }

        val result = runBlocking { manager.exportBackup(uriOf(target)) }

        assertEquals(BackupExportResult.Failure(MESSAGE_MISSING_PHOTO), result)
        assertFalse(target.exists())
    }

    // endregion

    // region partial exports

    @Test
    fun `cancelling mid export deletes the partial archive`() {
        seedAlpha()
        val target = backupFile().apply { createNewFile() }

        val export = exportCancelledAfterFirstPhoto(manager, uriOf(target))

        assertTrue(export.isCancelled)
        assertThrows(CancellationException::class.java) { runBlocking { export.await() } }
        assertFalse(target.exists())
    }

    @Test
    fun `a failed export to a document deletes that document`() {
        seedAlpha()
        deleteSecondAlphaPhoto()
        val deleted = mutableListOf<Uri>()
        val documents = managerDeletingWith { _, uri ->
            deleted += uri
            true
        }

        val result = runBlocking { documents.exportBackup(DOCUMENT_URI) }

        assertEquals(BackupExportResult.Failure(MESSAGE_MISSING_PHOTO), result)
        assertEquals(listOf(Uri.parse(DOCUMENT_URI)), deleted)
    }

    @Test
    fun `a provider that cannot delete documents keeps the export failure`() {
        seedAlpha()
        deleteSecondAlphaPhoto()
        val documents = managerDeletingWith { _, _ -> throw UnsupportedOperationException() }

        val result = runBlocking { documents.exportBackup(DOCUMENT_URI) }

        assertEquals(BackupExportResult.Failure(MESSAGE_MISSING_PHOTO), result)
    }

    @Test
    fun `a cancelled export to a document still cancels when deletion is refused`() {
        seedAlpha()
        val uri = Uri.parse(DOCUMENT_URI)
        shadowOf(context.contentResolver).registerOutputStream(uri, ByteArrayOutputStream())
        val deleted = mutableListOf<Uri>()
        val documents = managerDeletingWith { _, target ->
            deleted += target
            throw SecurityException("Not allowed")
        }

        val export = exportCancelledAfterFirstPhoto(documents, DOCUMENT_URI)

        assertTrue(export.isCancelled)
        assertThrows(CancellationException::class.java) { runBlocking { export.await() } }
        assertEquals(listOf(uri), deleted)
    }

    @Test
    fun `a completed export to a document is kept`() {
        seedAlpha()
        val written = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(Uri.parse(DOCUMENT_URI), written)
        val deleted = mutableListOf<Uri>()
        val documents = managerDeletingWith { _, uri ->
            deleted += uri
            true
        }

        val result = runBlocking { documents.exportBackup(DOCUMENT_URI) }

        assertEquals(BackupExportResult.Success(1, 2, 3), result)
        assertTrue(written.size() > 0)
        assertTrue(deleted.isEmpty())
    }

    // endregion

    // region inspect

    @Test
    fun `inspect summarizes a valid backup`() {
        seedAlpha()
        seedBeta()
        runBlocking { settings.update { BACKED_UP_SETTINGS } }
        val backup = exportBackup()

        val summary = (inspect(backup) as BackupInspectResult.Valid).summary

        assertEquals(
            BackupSummary(
                formatVersion = BackupManifestCodec.CURRENT_FORMAT_VERSION,
                appVersion = APP_VERSION,
                exportedAtMillis = summary.exportedAtMillis,
                stackCount = 2,
                photoCount = 3,
                tagCount = 3,
                settings = BACKED_UP_SETTINGS
            ),
            summary
        )
        assertTrue(summary.exportedAtMillis > 0)
    }

    @Test
    fun `inspect rejects a file that is not a zip`() {
        val file = File(workDir, "notes.zip").apply { writeText("not a backup at all") }

        assertEquals(
            BackupInspectResult.Invalid(BackupManifestCodec.MESSAGE_INVALID),
            inspect(file)
        )
    }

    @Test
    fun `inspect rejects a truncated archive`() {
        seedAlpha()
        val bytes = exportBackup().readBytes()
        val truncated = File(workDir, "truncated.zip").apply {
            writeBytes(bytes.copyOf(bytes.size / 2))
        }

        assertTrue(inspect(truncated) is BackupInspectResult.Invalid)
    }

    @Test
    fun `inspect rejects an archive without a manifest`() {
        seedAlpha()
        val entries = entriesOf(exportBackup())
            .filterNot { it.first == BackupManifestCodec.MANIFEST_ENTRY_NAME }

        assertEquals(
            BackupInspectResult.Invalid(BackupManifestCodec.MESSAGE_INVALID),
            inspect(zipOf(entries))
        )
    }

    @Test
    fun `inspect rejects an archive missing a referenced photo`() {
        seedAlpha()
        val entries = entriesOf(exportBackup()).dropLast(1)

        assertEquals(
            BackupInspectResult.Invalid(BackupArchiveMessages.INCOMPLETE),
            inspect(zipOf(entries))
        )
    }

    @Test
    fun `inspect and import reject a zip slip entry`() {
        seedAlpha()
        val archive = zipOf(entriesOf(exportBackup()) + ("../escape.jpg" to jpegBytes()))
        val before = allStacks()
        val filesBefore = storedFiles()

        val inspected = inspect(archive)
        val imported = import(archive, BackupImportMode.REPLACE_ALL)

        assertEquals(BackupInspectResult.Invalid(BackupManifestCodec.MESSAGE_INVALID), inspected)
        assertEquals(BackupImportResult.Failure(BackupManifestCodec.MESSAGE_INVALID), imported)
        assertEquals(before, allStacks())
        assertEquals(filesBefore, storedFiles())
        assertFalse(File(context.filesDir, "escape.jpg").exists())
    }

    @Test
    fun `inspect rejects a backup from a newer format version`() {
        val manifest = BackupManifest(
            formatVersion = BackupManifestCodec.CURRENT_FORMAT_VERSION + 1,
            appVersion = "99.0",
            exportedAtMillis = 1L,
            settings = AppSettings(),
            stacks = emptyList()
        )
        val json = ByteArrayOutputStream().also { BackupManifestCodec.write(manifest, it) }
        val archive = zipOf(listOf(BackupManifestCodec.MANIFEST_ENTRY_NAME to json.toByteArray()))

        assertEquals(
            BackupInspectResult.Invalid(BackupManifestCodec.MESSAGE_NEWER_VERSION),
            inspect(archive)
        )
    }

    @Test
    fun `inspect and import refuse a backup larger than the free storage`() {
        seedAlpha()
        val backup = exportBackup()
        val before = allStacks()
        val filesBefore = storedFiles()
        freeBytes = 100L

        val inspected = inspect(backup)
        val imported = import(backup, BackupImportMode.MERGE)

        val message = BackupArchiveMessages.NOT_ENOUGH_SPACE
        assertEquals(BackupInspectResult.Invalid(message), inspected)
        assertEquals(BackupImportResult.Failure(message), imported)
        assertEquals(before, allStacks())
        assertEquals(filesBefore, storedFiles())
    }

    @Test
    fun `entry names that could escape the extraction root are unsafe`() {
        listOf("../escape.jpg", "/abs.jpg", "photos/../x.jpg", "photos\\x.jpg", "a\u0000b", "")
            .forEach { assertFalse(it, isSafeEntryName(it)) }
        listOf("manifest.json", "photos/s-1/img_1.jpg", "photos/")
            .forEach { assertTrue(it, isSafeEntryName(it)) }
    }

    // endregion

    // region rollback

    @Test
    fun `a photo entry that is not a jpeg fails the import and leaves nothing behind`() {
        seedAlpha()
        // Entry 0 is the manifest; entry 1 extracts fine before entry 2 fails.
        val entries = entriesOf(exportBackup()).mapIndexed { index, entry ->
            if (index == 2) entry.first to "definitely not a jpeg".toByteArray() else entry
        }
        val archive = zipOf(entries)
        val before = allStacks()
        val filesBefore = storedFiles()

        val result = import(archive, BackupImportMode.REPLACE_ALL)

        assertEquals(BackupImportResult.Failure(BackupArchiveMessages.DAMAGED_PHOTO), result)
        assertEquals(before, allStacks())
        assertEquals(filesBefore, storedFiles())
        assertEquals(listOf(STACK_A), stackDirs())
        assertEquals(AppSettings(), settings.settings.value)
    }

    @Test
    fun `cancelling mid import rolls back every extracted photo`() {
        seedAlpha()
        val backup = exportBackup()
        val before = allStacks()
        val filesBefore = storedFiles()
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

        val restore = scope.async {
            manager.importBackup(uriOf(backup), BackupImportMode.REPLACE_ALL) { progress ->
                // The first photo is extracted; cancel before the second.
                if (progress.current == 1 && progress.total == 2) scope.cancel()
            }
        }
        runBlocking { restore.join() }

        assertTrue(restore.isCancelled)
        assertThrows(CancellationException::class.java) { runBlocking { restore.await() } }
        assertEquals(before, allStacks())
        assertEquals(filesBefore, storedFiles())
        assertEquals(listOf(STACK_A), stackDirs())
    }

    @Test
    fun `cancelling as the last photo is restored still rolls back`() {
        seedAlpha()
        val backup = exportBackup()
        val before = allStacks()
        val filesBefore = storedFiles()
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

        val restore = scope.async {
            manager.importBackup(uriOf(backup), BackupImportMode.REPLACE_ALL) { progress ->
                if (progress.current == 2 && progress.cancellable) scope.cancel()
            }
        }
        runBlocking { restore.join() }

        assertTrue(restore.isCancelled)
        assertEquals(before, allStacks())
        assertEquals(filesBefore, storedFiles())
        assertEquals(AppSettings(), settings.settings.value)
    }

    @Test
    fun `cancelling while the restore commits returns its result and keeps it`() {
        seedAlpha()
        runBlocking { settings.update { BACKED_UP_SETTINGS } }
        val backup = exportBackup()
        runBlocking { settings.update { AppSettings() } }
        val progress = mutableListOf<BackupProgress>()
        var result: BackupImportResult? = null
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)

        val restore = scope.launch {
            result = manager.importBackup(uriOf(backup), BackupImportMode.REPLACE_ALL) { step ->
                progress += step
                if (!step.cancellable) scope.cancel()
            }
        }
        runBlocking { restore.join() }

        assertEquals(BackupImportResult.Success(BackupImportMode.REPLACE_ALL, 1, 2, 3), result)
        assertEquals(
            BackupProgress("Saving restored data…", 2, 2, cancellable = false),
            progress.last()
        )
        assertTrue(progress.dropLast(1).all { it.cancellable })
        val after = allStacks()
        assertEquals(1, after.size)
        assertEquals(storedPathsOf(after), storedFiles())
        assertFalse(stackDir(STACK_A).exists())
        assertEquals(BACKED_UP_SETTINGS, settings.settings.value)
    }

    // endregion

    @Test
    fun `suggested file name uses ascii digits under an arabic locale`() {
        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-u-nu-arab"))
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val now = Instant.parse("2026-12-14T09:30:00Z").toEpochMilli()

            assertEquals(
                "stacktagger-backup-20261214-0930.zip",
                manager.suggestedBackupFileName(now)
            )
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }

    private fun deleteSecondAlphaPhoto() {
        File(context.filesDir, "stacks/$STACK_A/img_${imageIdOf(STACK_A, 1)}.jpg").delete()
    }

    /** [manager], deleting documents with [delete] instead of a document provider. */
    private fun managerDeletingWith(delete: (ContentResolver, Uri) -> Boolean) =
        manager.apply { deleteDocument = delete }

    /** Exports Alpha's two photos to [uri], cancelling once the first is written. */
    private fun exportCancelledAfterFirstPhoto(
        target: ZipAppBackupManager,
        uri: String
    ): Deferred<BackupExportResult> {
        val scope = CoroutineScope(Job() + Dispatchers.Unconfined)
        val export = scope.async {
            target.exportBackup(uri) { progress ->
                if (progress.current == 1 && progress.total == 2) scope.cancel()
            }
        }
        runBlocking { export.join() }
        return export
    }

    private companion object {
        const val DOCUMENT_URI = "content://com.example.documents/document/backup.zip"
        const val MESSAGE_MISSING_PHOTO =
            "A photo in your library is missing, so the backup could not be created."
    }
}
