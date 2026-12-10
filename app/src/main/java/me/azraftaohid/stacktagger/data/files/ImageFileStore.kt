package me.azraftaohid.stacktagger.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.domain.model.ImportResult

/** One photo copied into app storage; [relativePath] is what the database stores. */
data class ImportedImage(val id: String, val relativePath: String, val width: Int, val height: Int)

/** The photos of one import that succeeded, plus how many failed. */
data class ImportBatch(val images: List<ImportedImage>, val failed: Int) {
    val result: ImportResult get() = ImportResult(imported = images.size, failed = failed)
}

/**
 * The only owner of photo files under `filesDir/stacks/`. The database stores relative paths
 * (`stacks/<stackId>/<file>.jpg`); only this class resolves them.
 */
class ImageFileStore internal constructor(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    private val decodeStream: (InputStream, BitmapFactory.Options) -> Bitmap?,
    private val transformBitmap: (Bitmap, Matrix) -> Bitmap
) {
    constructor(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : this(
        context = context,
        ioDispatcher = ioDispatcher,
        decodeStream = { input, options -> BitmapFactory.decodeStream(input, null, options) },
        transformBitmap = { bitmap, matrix ->
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    )

    private val appContext = context.applicationContext
    private val filesDir: File get() = appContext.filesDir

    /** Resolves a stored relative path to an absolute local path. */
    fun resolve(relativePath: String): String = File(filesDir, relativePath).absolutePath

    /** Converts a file under `filesDir` into the relative path stored in the database. */
    fun relativePathOf(absolutePath: String): String =
        File(absolutePath).relativeTo(filesDir).invariantSeparatorsPath

    /**
     * Copies each picked photo (content URI strings) into `stacks/<stackId>/`, upright, with its
     * long edge capped at [maxDimension] and its EXIF kept (`Orientation = 1`). Photos that
     * cannot be read, decoded or rotated (including out of memory) count as failed. If the
     * import fails or is cancelled before the batch reaches the caller, including while the
     * caller resumes after the copy finished, every file it wrote is deleted.
     */
    suspend fun importImages(
        stackId: String,
        sourceUris: List<String>,
        maxDimension: Int,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): ImportBatch {
        // Outside withContext: cancellation can also strike when withContext returns.
        val imported = mutableListOf<ImportedImage>()
        var handedOver = false
        try {
            withContext(ioDispatcher) {
                val stackDir = File(filesDir, "$STACKS_DIR/$stackId").apply { mkdirs() }
                sourceUris.forEachIndexed { index, uri ->
                    ensureActive()
                    onProgress(index + 1, sourceUris.size)
                    importOne(stackId, stackDir, uri.toUri(), maxDimension)?.let(imported::add)
                }
                ensureActive()
            }
            handedOver = true
        } finally {
            if (!handedOver) {
                withContext(NonCancellable + ioDispatcher) {
                    deleteRelative(filesDir, imported.map { it.relativePath })
                }
            }
        }
        return ImportBatch(images = imported, failed = sourceUris.size - imported.size)
    }

    /** Deletes the given stored files; call only after the database change has committed. */
    suspend fun deleteFiles(relativePaths: List<String>) = withContext(ioDispatcher) {
        deleteRelative(filesDir, relativePaths)
    }

    /** Deletes `stacks/<stackId>/`; call only after the stack row is deleted. */
    suspend fun deleteStackDirectory(stackId: String) = withContext(ioDispatcher) {
        File(filesDir, "$STACKS_DIR/$stackId").deleteRecursively()
    }

    /**
     * Decodes a stored photo ([localPath], as resolved by the mapper) as a mutable bitmap with its
     * long edge at most [maxEdge]; null if it cannot be decoded. Blocking: call on an I/O thread.
     */
    fun decodeMutable(localPath: String, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(localPath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeAtMost(bounds.outWidth, bounds.outHeight, maxEdge)
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(localPath, options)
    }

    /**
     * Copies the stored photo's EXIF ([localPath]) onto an exported JPEG [target] of
     * [width] x [height]. Blocking: call on an I/O thread.
     */
    fun copyMetadata(localPath: String, target: File, width: Int, height: Int) {
        writeInternalCopyExif(ExifInterface(localPath), target, width, height)
    }

    private fun importOne(
        stackId: String,
        stackDir: File,
        source: Uri,
        maxDimension: Int
    ): ImportedImage? {
        val id = UUID.randomUUID().toString()
        val dest = File(stackDir, "img_$id.jpg")
        var stored: ImportedImage? = null
        try {
            val sourceExif = appContext.contentResolver.readExifOrNull(source)
            val upright = decodeUpright(source, sourceExif, maxDimension)
            val width = upright?.width ?: 0
            val height = upright?.height ?: 0
            if (upright != null && compressJpegAndRecycle(upright, dest)) {
                writeInternalCopyExif(sourceExif, dest, width, height)
                stored = ImportedImage(id, "$STACKS_DIR/$stackId/${dest.name}", width, height)
            }
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "Out of memory while importing a photo", e)
        } catch (e: IOException) {
            Log.w(TAG, "Could not read or write a photo", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "No permission to read a photo", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Could not decode a photo", e)
        } finally {
            if (stored == null) dest.delete()
        }
        return stored
    }

    /** Returns the upright bitmap capped at [maxDimension], or null when it is not an image. */
    private fun decodeUpright(source: Uri, exif: ExifInterface?, maxDimension: Int): Bitmap? {
        val decoded = decodeAtLeast(source, maxDimension) ?: return null
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = uprightMatrix(orientation, decoded.width, decoded.height, maxDimension)
        return if (matrix.isIdentity) {
            decoded
        } else {
            try {
                transformBitmap(decoded, matrix)
            } finally {
                decoded.recycle()
            }
        }
    }

    /** Decodes with the largest power-of-two sample size that keeps the long edge >= [target]. */
    private fun decodeAtLeast(source: Uri, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openSource(source).use { decodeStream(it, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeAtLeast(max(bounds.outWidth, bounds.outHeight), target)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return appContext.contentResolver.openSource(source).use { decodeStream(it, options) }
    }

    companion object {
        private const val TAG = "ImageFileStore"
        private const val STACKS_DIR = "stacks"
    }
}
