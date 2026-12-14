package me.azraftaohid.stacktagger.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.storage.StorageManager
import android.util.Log
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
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
    private val decodeImage: (ImageDecoder.Source, ImageDecoder.OnHeaderDecodedListener) -> Bitmap?,
    private val decodeStream: (InputStream, BitmapFactory.Options) -> Bitmap?,
    private val transformBitmap: (Bitmap, Matrix) -> Bitmap,
    private val allocatableBytes: (File) -> Long = { dir ->
        allocatableBytesOf(context.applicationContext, dir)
    }
) {
    constructor(context: Context, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : this(
        context = context,
        ioDispatcher = ioDispatcher,
        decodeImage = ::decodeOrNull,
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

    /**
     * Stores generated [bitmaps] (debug sample photos) in `stacks/<stackId>/` as JPEGs, in
     * order, and recycles them. A bitmap that cannot be encoded counts as failed. Like
     * [importImages], the files are deleted if the call fails or is cancelled before the batch
     * reaches the caller.
     */
    suspend fun storeGeneratedImages(stackId: String, bitmaps: List<Bitmap>): ImportBatch {
        val stored = mutableListOf<ImportedImage>()
        var handedOver = false
        try {
            withContext(ioDispatcher) {
                val stackDir = File(filesDir, "$STACKS_DIR/$stackId").apply { mkdirs() }
                bitmaps.forEach { bitmap ->
                    ensureActive()
                    storeOne(stackId, stackDir, bitmap)?.let(stored::add)
                }
                ensureActive()
            }
            handedOver = true
        } finally {
            if (!handedOver) {
                withContext(NonCancellable + ioDispatcher) {
                    deleteRelative(filesDir, stored.map { it.relativePath })
                }
            }
        }
        return ImportBatch(images = stored, failed = bitmaps.size - stored.size)
    }

    /**
     * Deletes photo files that no database row refers to, left behind when the process died
     * between copying a photo and committing its row. A file is deleted when its relative path
     * is not in [knownPaths] and it was last modified before [olderThanMillis]; a stack folder
     * not in [knownStackIds] is then removed if it is empty and was itself older than that.
     * Files written after [olderThanMillis] (an import still in flight) are never touched.
     * Returns how many files were deleted.
     */
    suspend fun deleteOrphanedFiles(
        knownStackIds: Set<String>,
        knownPaths: Set<String>,
        olderThanMillis: Long
    ): Int = withContext(ioDispatcher) {
        val stackDirs = File(filesDir, STACKS_DIR).listFiles()?.filter { it.isDirectory }
        var deleted = 0
        stackDirs.orEmpty().forEach { dir ->
            // Read before deleting files: each delete moves the folder's own timestamp.
            val dirIsOld = dir.lastModified() < olderThanMillis
            dir.listFiles().orEmpty().forEach { file ->
                val relativePath = "$STACKS_DIR/${dir.name}/${file.name}"
                val orphaned = file.isFile && relativePath !in knownPaths
                if (orphaned && file.lastModified() < olderThanMillis && file.delete()) deleted++
            }
            if (dir.name !in knownStackIds && dirIsOld && dir.list().isNullOrEmpty()) dir.delete()
        }
        deleted
    }

    /** Deletes the given stored files; call only after the database change has committed. */
    suspend fun deleteFiles(relativePaths: List<String>) = withContext(ioDispatcher) {
        deleteRelative(filesDir, relativePaths)
    }

    /** Deletes `stacks/<stackId>/`; call only after the stack row is deleted. */
    suspend fun deleteStackDirectory(stackId: String) = withContext(ioDispatcher) {
        File(filesDir, "$STACKS_DIR/$stackId").deleteRecursively()
    }

    /** Deletes `stacks/<id>/` for each of [stackIds]; call only after their rows are deleted. */
    suspend fun deleteStackDirectories(stackIds: Collection<String>) = withContext(ioDispatcher) {
        stackIds.filter { SAFE_ID_PATTERN.matches(it) }.forEach { stackId ->
            File(filesDir, "$STACKS_DIR/$stackId").deleteRecursively()
        }
    }

    /**
     * The stored photo at [relativePath], or null when it does not exist, is not a regular file,
     * or resolves outside `filesDir/stacks/`. Blocking: call on an I/O thread.
     */
    fun resolveExistingFile(relativePath: String): File? = try {
        val root = File(filesDir, STACKS_DIR).canonicalFile
        val file = File(filesDir, relativePath).canonicalFile
        file.takeIf { it.path.startsWith(root.path + File.separator) && it.isFile }
    } catch (e: IOException) {
        Log.w(TAG, "Could not resolve a stored photo", e)
        null
    }

    /**
     * Bytes photo storage can still take, counting cached data the system may clear, or
     * [Long.MAX_VALUE] when the volume cannot be queried. Blocking: call on an I/O thread.
     */
    fun usableStorageBytes(): Long = try {
        allocatableBytes(filesDir)
    } catch (e: IOException) {
        Log.w(TAG, "Could not query free storage", e)
        Long.MAX_VALUE
    }

    /**
     * Copies [input] byte for byte (EXIF untouched, no re-encode) to
     * `stacks/<stackId>/img_<imageId>.jpg`, reading at most [maxBytes]. Returns the relative path
     * and the bytes written, or null, keeping no file, when the target already exists, [input]
     * holds more than [maxBytes], or the bytes are not a decodable JPEG. A partial file is also
     * deleted when [input] throws. Leaves [input] open. Blocking: call on an I/O thread.
     */
    fun writeRawPhotoStream(
        stackId: String,
        imageId: String,
        input: InputStream,
        maxBytes: Long
    ): Pair<String, Long>? {
        require(SAFE_ID_PATTERN.matches(stackId) && SAFE_ID_PATTERN.matches(imageId))
        val stackDir = File(filesDir, "$STACKS_DIR/$stackId").apply { mkdirs() }
        val dest = File(stackDir, "img_$imageId.jpg")
        // Never overwrite (or, on failure, delete) a file this call did not create.
        if (!dest.createNewFile()) return null
        var stored: Pair<String, Long>? = null
        try {
            val written = FileOutputStream(dest).use { copyAtMost(input, it, maxBytes) }
            if (written >= 0 && isDecodableJpeg(dest)) {
                stored = "$STACKS_DIR/$stackId/${dest.name}" to written
            }
        } finally {
            if (stored == null) dest.delete()
        }
        return stored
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

    private fun storeOne(stackId: String, stackDir: File, bitmap: Bitmap): ImportedImage? {
        val id = UUID.randomUUID().toString()
        val dest = File(stackDir, "img_$id.jpg")
        val width = bitmap.width
        val height = bitmap.height
        var stored: ImportedImage? = null
        try {
            if (compressJpegAndRecycle(bitmap, dest)) {
                stored = ImportedImage(id, "$STACKS_DIR/$stackId/${dest.name}", width, height)
            }
        } catch (e: IOException) {
            Log.w(TAG, "Could not write a generated photo", e)
        } finally {
            if (stored == null) dest.delete()
        }
        return stored
    }

    /**
     * Returns the upright bitmap capped at [maxDimension], or null when it is not an image.
     * [ImageDecoder] decodes straight to the capped size and applies the EXIF orientation
     * itself, so only one bitmap of at most the cap is ever allocated.
     */
    private fun decodeUpright(source: Uri, exif: ExifInterface?, maxDimension: Int): Bitmap? {
        val imageSource = ImageDecoder.createSource(appContext.contentResolver, source)
        val decoded = decodeImage(imageSource) { decoder, info, _ ->
            val target = cappedSize(info.size.width, info.size.height, maxDimension)
            decoder.setTargetSize(target.first, target.second)
            // Software pixels: the copy is JPEG-encoded straight away.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return decoded ?: decodeUprightFallback(source, exif, maxDimension)
    }

    /**
     * Fallback for sources [ImageDecoder] rejects: a power-of-two sampled decode, then
     * [uprightMatrix] for the EXIF orientation and the remaining downscale.
     */
    private fun decodeUprightFallback(
        source: Uri,
        exif: ExifInterface?,
        maxDimension: Int
    ): Bitmap? {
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
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val JPEG_MIME_TYPE = "image/jpeg"

        /** Stack and photo IDs used in file names: UUIDs, never path separators or dots. */
        private val SAFE_ID_PATTERN = Regex("^[A-Za-z0-9_-]+$")

        /** Bytes the volume holding [dir] can still allocate, counting clearable cache. */
        private fun allocatableBytesOf(context: Context, dir: File): Long {
            val storage = context.getSystemService(StorageManager::class.java)
            return storage.getAllocatableBytes(storage.getUuidForPath(dir))
        }

        /** Copies up to [maxBytes] bytes; returns how many, or -1 when [input] holds more. */
        private fun copyAtMost(input: InputStream, output: OutputStream, maxBytes: Long): Long {
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            var total = 0L
            var read = input.read(buffer)
            while (read >= 0) {
                total += read
                if (total > maxBytes) return -1
                output.write(buffer, 0, read)
                read = input.read(buffer)
            }
            return total
        }

        /** True when [file]'s header decodes as a JPEG with positive dimensions. */
        private fun isDecodableJpeg(file: File): Boolean {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            return bounds.outWidth > 0 && bounds.outHeight > 0 &&
                bounds.outMimeType == JPEG_MIME_TYPE
        }

        /** [ImageDecoder.decodeBitmap], or null when the decoder rejects the source. */
        private fun decodeOrNull(
            source: ImageDecoder.Source,
            listener: ImageDecoder.OnHeaderDecodedListener
        ): Bitmap? = try {
            ImageDecoder.decodeBitmap(source, listener)
        } catch (e: ImageDecoder.DecodeException) {
            Log.w(TAG, "ImageDecoder rejected a photo; trying BitmapFactory", e)
            null
        }
    }
}
