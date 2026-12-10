package me.azraftaohid.stacktagger.data.files

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "ImageFileStore"
private const val JPEG_QUALITY = 92
private const val ROTATE_90 = 90f
private const val ROTATE_180 = 180f
private const val ROTATE_270 = 270f

internal fun ContentResolver.openSource(source: Uri): InputStream =
    openInputStream(source) ?: throw IOException("No input stream for the picked photo")

internal fun ContentResolver.readExifOrNull(source: Uri): ExifInterface? = try {
    openSource(source).use { ExifInterface(it) }
} catch (e: IOException) {
    Log.w(TAG, "Could not read photo metadata", e)
    null
}

/** Deletes each of [relativePaths] under [root]; blocking, so call it on an I/O thread. */
internal fun deleteRelative(root: File, relativePaths: List<String>) {
    relativePaths.forEach { File(root, it).delete() }
}

/** Largest power-of-two sample size that keeps the long edge at or above [target]. */
internal fun sampleSizeAtLeast(longestEdge: Int, target: Int): Int {
    var sampleSize = 1
    while (longestEdge / (sampleSize * 2) >= target) {
        sampleSize *= 2
    }
    return sampleSize
}

/** [width] x [height] scaled down, keeping the aspect ratio, so the long edge fits [maxEdge]. */
internal fun cappedSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
    val longest = max(width, height)
    if (longest <= maxEdge) return width to height
    val scale = maxEdge.toDouble() / longest
    return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
}

/** Smallest power-of-two sample size that keeps the long edge at or below [maxEdge]. */
internal fun sampleSizeAtMost(width: Int, height: Int, maxEdge: Int): Int {
    var sampleSize = 1
    val longest = max(width, height)
    while (longest / sampleSize > maxEdge) {
        sampleSize *= 2
    }
    return sampleSize
}

/** EXIF [orientation] correction plus a downscale so the long edge fits [maxDimension]. */
internal fun uprightMatrix(orientation: Int, width: Int, height: Int, maxDimension: Int): Matrix =
    Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(ROTATE_90)

            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(ROTATE_180)

            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(ROTATE_270)

            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> preScale(-1f, 1f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> preScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(ROTATE_270)
                preScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(ROTATE_90)
                preScale(-1f, 1f)
            }
        }
        val longest = max(width, height)
        if (longest > maxDimension) {
            val scale = maxDimension.toFloat() / longest
            postScale(scale, scale)
        }
    }

/** Writes [bitmap] to [dest] as a JPEG and recycles it; false if encoding failed. */
internal fun compressJpegAndRecycle(bitmap: Bitmap, dest: File): Boolean = try {
    FileOutputStream(dest).use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
} finally {
    bitmap.recycle()
}

/**
 * Copies [source]'s descriptive EXIF onto the re-encoded internal copy [dest], with
 * `Orientation = 1` and the copy's pixel dimensions.
 */
internal fun writeInternalCopyExif(source: ExifInterface?, dest: File, width: Int, height: Int) {
    val target = ExifInterface(dest)
    if (source != null) {
        COPIED_EXIF_TAGS.forEach { tag ->
            source.getAttribute(tag)?.let { target.setAttribute(tag, it) }
        }
    }
    target.setAttribute(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL.toString()
    )
    target.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
    target.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
    target.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
    target.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
    target.saveAttributes()
}

/**
 * Every descriptive tag `ExifInterface` can read. Tags that describe the source file's
 * layout (dimensions, orientation, compression, strips, thumbnails, RAW previews) are
 * left out because the internal copy is re-encoded; XMP and maker notes do not survive
 * the re-encode either.
 */
private val COPIED_EXIF_TAGS = listOf(
    ExifInterface.TAG_X_RESOLUTION,
    ExifInterface.TAG_Y_RESOLUTION,
    ExifInterface.TAG_RESOLUTION_UNIT,
    ExifInterface.TAG_TRANSFER_FUNCTION,
    ExifInterface.TAG_WHITE_POINT,
    ExifInterface.TAG_PRIMARY_CHROMATICITIES,
    ExifInterface.TAG_Y_CB_CR_COEFFICIENTS,
    ExifInterface.TAG_REFERENCE_BLACK_WHITE,
    ExifInterface.TAG_DATETIME,
    ExifInterface.TAG_IMAGE_DESCRIPTION,
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_SOFTWARE,
    ExifInterface.TAG_ARTIST,
    ExifInterface.TAG_COPYRIGHT,
    ExifInterface.TAG_EXIF_VERSION,
    ExifInterface.TAG_FLASHPIX_VERSION,
    ExifInterface.TAG_COLOR_SPACE,
    ExifInterface.TAG_GAMMA,
    ExifInterface.TAG_COMPRESSED_BITS_PER_PIXEL,
    ExifInterface.TAG_USER_COMMENT,
    ExifInterface.TAG_RELATED_SOUND_FILE,
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_DATETIME_DIGITIZED,
    ExifInterface.TAG_OFFSET_TIME,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
    ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
    ExifInterface.TAG_SUBSEC_TIME,
    ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_EXPOSURE_PROGRAM,
    ExifInterface.TAG_SPECTRAL_SENSITIVITY,
    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_OECF,
    ExifInterface.TAG_SENSITIVITY_TYPE,
    ExifInterface.TAG_STANDARD_OUTPUT_SENSITIVITY,
    ExifInterface.TAG_RECOMMENDED_EXPOSURE_INDEX,
    ExifInterface.TAG_ISO_SPEED,
    ExifInterface.TAG_ISO_SPEED_LATITUDE_YYY,
    ExifInterface.TAG_ISO_SPEED_LATITUDE_ZZZ,
    ExifInterface.TAG_SHUTTER_SPEED_VALUE,
    ExifInterface.TAG_APERTURE_VALUE,
    ExifInterface.TAG_BRIGHTNESS_VALUE,
    ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
    ExifInterface.TAG_MAX_APERTURE_VALUE,
    ExifInterface.TAG_SUBJECT_DISTANCE,
    ExifInterface.TAG_METERING_MODE,
    ExifInterface.TAG_LIGHT_SOURCE,
    ExifInterface.TAG_FLASH,
    ExifInterface.TAG_SUBJECT_AREA,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FLASH_ENERGY,
    ExifInterface.TAG_SPATIAL_FREQUENCY_RESPONSE,
    ExifInterface.TAG_FOCAL_PLANE_X_RESOLUTION,
    ExifInterface.TAG_FOCAL_PLANE_Y_RESOLUTION,
    ExifInterface.TAG_FOCAL_PLANE_RESOLUTION_UNIT,
    ExifInterface.TAG_SUBJECT_LOCATION,
    ExifInterface.TAG_EXPOSURE_INDEX,
    ExifInterface.TAG_SENSING_METHOD,
    ExifInterface.TAG_FILE_SOURCE,
    ExifInterface.TAG_SCENE_TYPE,
    ExifInterface.TAG_CFA_PATTERN,
    ExifInterface.TAG_CUSTOM_RENDERED,
    ExifInterface.TAG_EXPOSURE_MODE,
    ExifInterface.TAG_WHITE_BALANCE,
    ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
    ExifInterface.TAG_SCENE_CAPTURE_TYPE,
    ExifInterface.TAG_GAIN_CONTROL,
    ExifInterface.TAG_CONTRAST,
    ExifInterface.TAG_SATURATION,
    ExifInterface.TAG_SHARPNESS,
    ExifInterface.TAG_DEVICE_SETTING_DESCRIPTION,
    ExifInterface.TAG_SUBJECT_DISTANCE_RANGE,
    ExifInterface.TAG_IMAGE_UNIQUE_ID,
    ExifInterface.TAG_CAMERA_OWNER_NAME,
    ExifInterface.TAG_BODY_SERIAL_NUMBER,
    ExifInterface.TAG_LENS_SPECIFICATION,
    ExifInterface.TAG_LENS_MAKE,
    ExifInterface.TAG_LENS_MODEL,
    ExifInterface.TAG_LENS_SERIAL_NUMBER,
    ExifInterface.TAG_GPS_VERSION_ID,
    ExifInterface.TAG_GPS_LATITUDE_REF,
    ExifInterface.TAG_GPS_LATITUDE,
    ExifInterface.TAG_GPS_LONGITUDE_REF,
    ExifInterface.TAG_GPS_LONGITUDE,
    ExifInterface.TAG_GPS_ALTITUDE_REF,
    ExifInterface.TAG_GPS_ALTITUDE,
    ExifInterface.TAG_GPS_TIMESTAMP,
    ExifInterface.TAG_GPS_SATELLITES,
    ExifInterface.TAG_GPS_STATUS,
    ExifInterface.TAG_GPS_MEASURE_MODE,
    ExifInterface.TAG_GPS_DOP,
    ExifInterface.TAG_GPS_SPEED_REF,
    ExifInterface.TAG_GPS_SPEED,
    ExifInterface.TAG_GPS_TRACK_REF,
    ExifInterface.TAG_GPS_TRACK,
    ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
    ExifInterface.TAG_GPS_IMG_DIRECTION,
    ExifInterface.TAG_GPS_MAP_DATUM,
    ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
    ExifInterface.TAG_GPS_DEST_LATITUDE,
    ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
    ExifInterface.TAG_GPS_DEST_LONGITUDE,
    ExifInterface.TAG_GPS_DEST_BEARING_REF,
    ExifInterface.TAG_GPS_DEST_BEARING,
    ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
    ExifInterface.TAG_GPS_DEST_DISTANCE,
    ExifInterface.TAG_GPS_PROCESSING_METHOD,
    ExifInterface.TAG_GPS_AREA_INFORMATION,
    ExifInterface.TAG_GPS_DATESTAMP,
    ExifInterface.TAG_GPS_DIFFERENTIAL,
    ExifInterface.TAG_GPS_H_POSITIONING_ERROR
)
