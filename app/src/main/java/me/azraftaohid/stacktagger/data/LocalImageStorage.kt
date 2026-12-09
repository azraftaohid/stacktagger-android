package me.azraftaohid.stacktagger.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.db.StackImageEntity

object LocalImageStorage {
    private const val MAX_IMPORT_DIMENSION = 4096

    /** Resolves a stored `stacks/<stackId>/<file>.jpg` path against `filesDir`. */
    fun resolve(context: Context, relativePath: String): String =
        File(context.filesDir, relativePath).absolutePath

    /** Converts a file under `filesDir` into the relative path stored in the database. */
    fun relativePathOf(context: Context, absolutePath: String): String =
        File(absolutePath).relativeTo(context.filesDir).invariantSeparatorsPath

    /**
     * Copies a picked content Uri into internal filesDir/stacks/<stackId>/ with EXIF orientation
     * normalized so portrait and landscape camera photos match 1:1 between Compose and Canvas export.
     */
    suspend fun importGalleryImage(
        context: Context,
        stackId: String,
        sourceUri: Uri,
        displayOrder: Int
    ): StackImageEntity? = withContext(Dispatchers.IO) {
        try {
            val stackDir = File(context.filesDir, "stacks/$stackId").apply { mkdirs() }
            val imageId = UUID.randomUUID().toString()
            val destFile = File(stackDir, "img_${displayOrder}_$imageId.jpg")

            // 1. Read EXIF orientation
            val orientation = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            // 2. Read bounds for OOM-safe sample size
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOptions)
            }
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return@withContext null

            val sampleSize = calculateInSampleSize(
                boundsOptions.outWidth,
                boundsOptions.outHeight,
                MAX_IMPORT_DIMENSION
            )

            // 3. Decode bitmap and apply EXIF rotation/flip matrix if needed
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOptions)
            } ?: return@withContext null

            val normalizedBitmap = applyExifMatrix(rawBitmap, orientation)
            FileOutputStream(destFile).use { out ->
                normalizedBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }

            val width = normalizedBitmap.width
            val height = normalizedBitmap.height
            if (normalizedBitmap !== rawBitmap) {
                rawBitmap.recycle()
            }
            normalizedBitmap.recycle()

            StackImageEntity(
                id = imageId,
                stackId = stackId,
                relativePath = "stacks/$stackId/${destFile.name}",
                displayOrder = displayOrder,
                intrinsicWidth = width,
                intrinsicHeight = height,
                title = "Photo ${displayOrder + 1}"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val longest = max(rawWidth, rawHeight)
        if (longest > maxDimension) {
            while ((longest / inSampleSize) > maxDimension) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun applyExifMatrix(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)

            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)

            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }

            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (e: OutOfMemoryError) {
            bitmap
        }
    }
}
