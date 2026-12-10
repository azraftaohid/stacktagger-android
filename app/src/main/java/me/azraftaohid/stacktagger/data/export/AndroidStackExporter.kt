package me.azraftaohid.stacktagger.data.export

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.StackExporter
import me.azraftaohid.stacktagger.domain.logic.CsvReportFormatter
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.StackImage

/**
 * Exports annotated JPEGs to the gallery or a share sheet, and the stack's CSV report.
 * Exported JPEGs carry the stored photo's EXIF only when `keepPhotoMetadata` is on; the
 * setting is read on every export.
 */
class AndroidStackExporter(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val fileStore: ImageFileStore,
    private val renderer: TagBitmapRenderer,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : StackExporter {
    private val appContext = context.applicationContext
    private val exportDir: File get() = File(appContext.cacheDir, EXPORT_DIR)

    override suspend fun saveToGallery(stack: ImageStack, targetImageId: String?): ExportResult =
        withContext(ioDispatcher) {
            val images = imagesToExport(stack, targetImageId)
            val keepMetadata = settingsRepository.settings.first().keepPhotoMetadata
            val saved = images.count { image ->
                val fileName = "${safeName(stack.name)}_photo${image.displayOrder + 1}_" +
                    "${System.currentTimeMillis()}.jpg"
                saveOne(stack, image, fileName, keepMetadata)
            }
            when {
                images.isEmpty() -> ExportResult.Failure("No photos found to export.")
                saved > 0 -> ExportResult.SavedToGallery(saved)
                else -> ExportResult.Failure("Could not save photos to the gallery.")
            }
        }

    override suspend fun shareImages(stack: ImageStack, targetImageId: String?): ExportResult =
        withContext(ioDispatcher) {
            val images = imagesToExport(stack, targetImageId)
            val keepMetadata = settingsRepository.settings.first().keepPhotoMetadata
            val dir = exportDir.apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val uris = images.mapNotNull { image ->
                val file = File(dir, "${safeName(stack.name)}_photo_${image.displayOrder + 1}.jpg")
                val written = writeJpeg(stack, image, file, keepMetadata)
                if (written) contentUriOf(file) else null
            }
            when {
                images.isEmpty() -> ExportResult.Failure("No photos available to share.")

                uris.isEmpty() -> ExportResult.Failure("Could not render photos for sharing.")

                else -> ExportResult.ReadyToShare(
                    contentUris = uris,
                    mimeType = JPEG_MIME,
                    subject = if (uris.size == 1) {
                        "${stack.name} - Tagged Photo"
                    } else {
                        "${stack.name} - ${uris.size} Tagged Photos"
                    },
                    chooserTitle = "Share Tagged Photos"
                )
            }
        }

    override suspend fun exportCsv(stack: ImageStack): ExportResult = withContext(ioDispatcher) {
        try {
            val dir = exportDir.apply { mkdirs() }
            val file = File(dir, "${safeName(stack.name)}_tags_report.csv")
            file.writeText(CsvReportFormatter.format(stack), Charsets.UTF_8)
            val tagCount = stack.tags.size
            val tags = if (tagCount == 1) "1 tag" else "$tagCount tags"
            ExportResult.ReadyToShare(
                contentUris = listOf(contentUriOf(file)),
                mimeType = "text/csv",
                subject = "${stack.name} - Tag Inventory CSV ($tags)",
                chooserTitle = "Export Stack CSV Report"
            )
        } catch (e: IOException) {
            Log.w(TAG, "CSV export failed", e)
            ExportResult.Failure("CSV export failed.")
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "CSV file is outside the shareable folder", e)
            ExportResult.Failure("CSV export failed.")
        }
    }

    private fun imagesToExport(stack: ImageStack, targetImageId: String?): List<StackImage> =
        if (targetImageId != null) {
            stack.images.filter { it.id == targetImageId }
        } else {
            stack.images
        }

    private fun saveOne(
        stack: ImageStack,
        image: StackImage,
        fileName: String,
        keepMetadata: Boolean
    ): Boolean {
        val resolver = appContext.contentResolver
        return if (keepMetadata) {
            // Encode to a temp file first so the EXIF can be attached before it is streamed.
            val temp = File(exportDir.apply { mkdirs() }, "gallery_tmp_$fileName")
            try {
                writeJpeg(stack, image, temp, keepMetadata = true) &&
                    writeToMediaStore(resolver, fileName) { out ->
                        temp.inputStream().use { it.copyTo(out) }
                        true
                    }
            } finally {
                temp.delete()
            }
        } else {
            renderSafely(stack, image)?.let { bitmap ->
                try {
                    writeToMediaStore(resolver, fileName) { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    }
                } finally {
                    bitmap.recycle()
                }
            } ?: false
        }
    }

    /** Renders [image] into [file]; with [keepMetadata], copies the stored photo's EXIF onto it. */
    private fun writeJpeg(
        stack: ImageStack,
        image: StackImage,
        file: File,
        keepMetadata: Boolean
    ): Boolean {
        val bitmap = renderSafely(stack, image) ?: return false
        val width = bitmap.width
        val height = bitmap.height
        val written = try {
            FileOutputStream(file).use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
            }
        } catch (e: IOException) {
            Log.w(TAG, "Could not write an exported photo", e)
            false
        } finally {
            bitmap.recycle()
        }
        val complete = written && (!keepMetadata || copyMetadata(image, file, width, height))
        if (!complete) file.delete()
        return complete
    }

    private fun copyMetadata(image: StackImage, file: File, width: Int, height: Int): Boolean =
        try {
            fileStore.copyMetadata(image.localPath, file, width, height)
            true
        } catch (e: IOException) {
            Log.w(TAG, "Could not copy photo metadata onto an export", e)
            false
        }

    private fun renderSafely(stack: ImageStack, image: StackImage): Bitmap? = try {
        renderer.render(image, stack.tagsForImage(image.id))
    } catch (e: OutOfMemoryError) {
        Log.w(TAG, "Out of memory while rendering an export", e)
        null
    }

    private fun contentUriOf(file: File): String =
        FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            .toString()

    companion object {
        private const val TAG = "StackExporter"
        private const val EXPORT_DIR = "exports"
        private const val JPEG_MIME = "image/jpeg"
        private const val JPEG_QUALITY = 94

        private fun safeName(name: String): String = name.replace(Regex("[^a-zA-Z0-9_-]"), "_")

        /**
         * Inserts a pending gallery row and streams the JPEG into it with [write]. The save
         * counts only if `openOutputStream` is non-null and [write] (the `compress` call)
         * returns true; otherwise the pending row is deleted.
         */
        internal fun writeToMediaStore(
            resolver: ContentResolver,
            fileName: String,
            write: (OutputStream) -> Boolean
        ): Boolean {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, JPEG_MIME)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/StackTagger"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            var saved = false
            try {
                saved = resolver.openOutputStream(uri)?.use(write) == true
                if (saved) {
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            } catch (e: IOException) {
                Log.w(TAG, "Could not write to the gallery", e)
                saved = false
            } finally {
                if (!saved) resolver.delete(uri, null, null)
            }
            return saved
        }
    }
}
