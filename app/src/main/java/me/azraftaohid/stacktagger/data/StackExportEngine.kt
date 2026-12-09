package me.azraftaohid.stacktagger.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.model.ImageStack
import me.azraftaohid.stacktagger.model.StackImage
import me.azraftaohid.stacktagger.model.TagItem
import me.azraftaohid.stacktagger.model.TagMetricsCalculator
import me.azraftaohid.stacktagger.model.TagShapeStyle

sealed class ExportResult {
    data class SavedToGallery(val count: Int) : ExportResult()
    data class ReadyToShare(val intent: Intent, val description: String) : ExportResult()
    data class Error(val message: String) : ExportResult()
}

object StackExportEngine {
    private const val MAX_EXPORT_DIMENSION = 4096

    internal fun formatCsvCoordinate(value: Float): String =
        String.format(Locale.ROOT, "%.4f", value)

    suspend fun saveImagesToGallery(
        context: Context,
        stack: ImageStack,
        targetImageId: String? = null
    ): ExportResult = withContext(Dispatchers.IO) {
        try {
            val imagesToExport = if (targetImageId != null) {
                stack.images.filter { it.id == targetImageId }
            } else {
                stack.images
            }
            if (imagesToExport.isEmpty()) {
                return@withContext ExportResult.Error("No images found to export.")
            }

            val monoTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.jetbrains_mono)
            }.getOrNull() ?: Typeface.MONOSPACE

            var savedCount = 0
            for (image in imagesToExport) {
                val tags = stack.tagsForImage(image.id)
                val rendered = renderAnnotatedBitmap(image, tags, monoTypeface) ?: continue
                val cleanName = stack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val fileName =
                    "${cleanName}_img${image.displayOrder + 1}_${System.currentTimeMillis()}.jpg"

                val saved = writeBitmapToMediaStore(context, rendered, fileName)
                rendered.recycle()
                if (saved) savedCount++
            }

            if (savedCount > 0) {
                ExportResult.SavedToGallery(savedCount)
            } else {
                ExportResult.Error("Could not save images to device gallery.")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            ExportResult.Error(e.localizedMessage ?: "Export failed.")
        }
    }

    suspend fun shareAnnotatedImages(
        context: Context,
        stack: ImageStack,
        targetImageId: String? = null
    ): ExportResult = withContext(Dispatchers.IO) {
        try {
            val imagesToExport = if (targetImageId != null) {
                stack.images.filter { it.id == targetImageId }
            } else {
                stack.images
            }
            if (imagesToExport.isEmpty()) {
                return@withContext ExportResult.Error("No images available to share.")
            }

            val monoTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.jetbrains_mono)
            }.getOrNull() ?: Typeface.MONOSPACE

            val exportDir = File(context.cacheDir, "exports").apply {
                mkdirs()
                listFiles()?.forEach { it.delete() }
            }

            val sharedUris = ArrayList<Uri>()
            val cleanName = stack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")

            for (image in imagesToExport) {
                val tags = stack.tagsForImage(image.id)
                val rendered = renderAnnotatedBitmap(image, tags, monoTypeface) ?: continue
                val outFile = File(exportDir, "${cleanName}_angle_${image.displayOrder + 1}.jpg")
                FileOutputStream(outFile).use { out ->
                    rendered.compress(Bitmap.CompressFormat.JPEG, 94, out)
                }
                rendered.recycle()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                sharedUris.add(uri)
            }

            if (sharedUris.isEmpty()) {
                return@withContext ExportResult.Error("Failed to render images for sharing.")
            }

            val shareIntent = if (sharedUris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, sharedUris.first())
                    putExtra(Intent.EXTRA_SUBJECT, "${stack.name} - Tagged Image")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/jpeg"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, sharedUris)
                    putExtra(
                        Intent.EXTRA_SUBJECT,
                        "${stack.name} - ${sharedUris.size} Tagged Images"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            ExportResult.ReadyToShare(
                intent = Intent.createChooser(shareIntent, "Share Tagged Images"),
                description = "Prepared ${sharedUris.size} annotated image(s)"
            )
        } catch (e: Exception) {
            e.printStackTrace()
            ExportResult.Error(e.localizedMessage ?: "Failed to share images.")
        }
    }

    suspend fun exportStackCsv(context: Context, stack: ImageStack): ExportResult =
        withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val cleanName = stack.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val csvFile = File(exportDir, "${cleanName}_tags_report.csv")

                val imageOrderMap = stack.images.associateBy { it.id }
                val sb = StringBuilder()
                sb.appendLine(
                    "Stack Name,Image Order,Image Title,Tag Label,Sequence Number,Normalized X,Normalized Y,Shape Style,Custom Label"
                )

                val sortedTags = stack.tags.sortedWith(
                    compareBy<TagItem> { imageOrderMap[it.imageId]?.displayOrder ?: 0 }
                        .thenBy { it.sequenceNumber }
                        .thenBy { it.createdAt }
                )

                for (tag in sortedTags) {
                    val img = imageOrderMap[tag.imageId]
                    val orderNum = (img?.displayOrder ?: 0) + 1
                    val imgTitle = escapeCsv(img?.title ?: "Image $orderNum")
                    val stackTitle = escapeCsv(stack.name)
                    val label = escapeCsv(tag.label)
                    val normX = formatCsvCoordinate(tag.normalizedX)
                    val normY = formatCsvCoordinate(tag.normalizedY)
                    sb.appendLine(
                        "$stackTitle,$orderNum,$imgTitle,$label,${tag.sequenceNumber},$normX,$normY,${tag.style.shapeStyle.name},${tag.isCustomLabel}"
                    )
                }

                csvFile.writeText(sb.toString(), Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    csvFile
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(
                        Intent.EXTRA_SUBJECT,
                        "${stack.name} - Tag Inventory CSV (${stack.tags.size} tags)"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                ExportResult.ReadyToShare(
                    intent = Intent.createChooser(shareIntent, "Export Stack CSV Report"),
                    description = "Exported CSV with ${stack.tags.size} tag records"
                )
            } catch (e: Exception) {
                e.printStackTrace()
                ExportResult.Error(e.localizedMessage ?: "CSV export failed.")
            }
        }

    /**
     * OOM-safe 4096px-capped bitmap renderer that draws all TagItems at their exact normalized
     * coordinates using the shared WYSIWYG TagMetricsCalculator and Pin Marker bottom-tip anchoring.
     */
    fun renderAnnotatedBitmap(image: StackImage, tags: List<TagItem>, typeface: Typeface): Bitmap? {
        val file = File(image.imageUri)
        if (!file.exists()) return null

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val sampleSize = LocalImageStorage.calculateInSampleSize(
            boundsOpts.outWidth,
            boundsOpts.outHeight,
            MAX_EXPORT_DIMENSION
        )

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
        val mutableBitmap = if (decoded.isMutable) {
            decoded
        } else {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, true)
            decoded.recycle()
            copy
        }

        val canvas = Canvas(mutableBitmap)
        val widthF = mutableBitmap.width.toFloat()
        val heightF = mutableBitmap.height.toFloat()

        for (tag in tags) {
            drawTagOnCanvas(
                canvas = canvas,
                tag = tag,
                imageWidthPx = widthF,
                imageHeightPx = heightF,
                typeface = typeface
            )
        }

        return mutableBitmap
    }

    private fun drawTagOnCanvas(
        canvas: Canvas,
        tag: TagItem,
        imageWidthPx: Float,
        imageHeightPx: Float,
        typeface: Typeface
    ) {
        val style = tag.style
        val metrics = TagMetricsCalculator.compute(imageWidthPx, imageHeightPx, style)
        val anchorX = (tag.normalizedX.coerceIn(0f, 1f)) * imageWidthPx
        val anchorY = (tag.normalizedY.coerceIn(0f, 1f)) * imageHeightPx

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            this.textSize = metrics.fontSizePx
            this.color = argbLongToColorInt(style.textColorArgb, 1f)
            this.textAlign = Paint.Align.CENTER
        }

        val textBounds = Rect()
        val labelText = tag.label.ifEmpty { "?" }
        textPaint.getTextBounds(labelText, 0, labelText.length, textBounds)
        val textWidth = textPaint.measureText(labelText)
        val fontMetrics = textPaint.fontMetrics
        val textHeight = fontMetrics.descent - fontMetrics.ascent

        val rawWidth = textWidth + metrics.horizontalPaddingPx * 2f
        val rawHeight = textHeight + metrics.verticalPaddingPx * 2f

        val badgeWidth = if (style.shapeStyle == TagShapeStyle.CIRCLE) {
            max(rawWidth, rawHeight)
        } else {
            rawWidth
        }
        val badgeHeight = if (style.shapeStyle == TagShapeStyle.CIRCLE) {
            max(rawWidth, rawHeight)
        } else {
            rawHeight
        }

        // Refinement 6: PIN_MARKER anchors its bottom pointer tip at (anchorX, anchorY);
        // all other shapes center on (anchorX, anchorY).
        val badgeRect = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
            val totalHeight = badgeHeight + metrics.pinPointerHeightPx
            RectF(
                anchorX - badgeWidth / 2f,
                anchorY - totalHeight,
                anchorX + badgeWidth / 2f,
                anchorY - metrics.pinPointerHeightPx
            )
        } else {
            RectF(
                anchorX - badgeWidth / 2f,
                anchorY - badgeHeight / 2f,
                anchorX + badgeWidth / 2f,
                anchorY + badgeHeight / 2f
            )
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            this.color = argbLongToColorInt(style.backgroundColorArgb, style.backgroundAlpha)
            setShadowLayer(
                metrics.fontSizePx * 0.22f,
                0f,
                metrics.fontSizePx * 0.08f,
                android.graphics.Color.argb(110, 0, 0, 0)
            )
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            this.strokeWidth = metrics.borderWidthPx
            this.color = argbLongToColorInt(style.borderColorArgb, 1f)
        }

        when (style.shapeStyle) {
            TagShapeStyle.PILL_BADGE -> {
                val radius = badgeHeight / 2f
                canvas.drawRoundRect(badgeRect, radius, radius, bgPaint)
                canvas.drawRoundRect(badgeRect, radius, radius, borderPaint)
            }

            TagShapeStyle.CIRCLE -> {
                val cx = badgeRect.centerX()
                val cy = badgeRect.centerY()
                val r = badgeWidth / 2f
                canvas.drawCircle(cx, cy, r, bgPaint)
                canvas.drawCircle(cx, cy, r, borderPaint)
            }

            TagShapeStyle.RECTANGLE -> {
                val r = metrics.cornerRadiusPx
                canvas.drawRoundRect(badgeRect, r, r, bgPaint)
                canvas.drawRoundRect(badgeRect, r, r, borderPaint)
            }

            TagShapeStyle.PIN_MARKER -> {
                val r = metrics.cornerRadiusPx
                canvas.drawRoundRect(badgeRect, r, r, bgPaint)
                val pointerPath = Path().apply {
                    moveTo(anchorX - metrics.pinPointerHalfWidthPx, badgeRect.bottom - 1f)
                    lineTo(anchorX, anchorY)
                    lineTo(anchorX + metrics.pinPointerHalfWidthPx, badgeRect.bottom - 1f)
                    close()
                }
                canvas.drawPath(pointerPath, bgPaint)
                canvas.drawRoundRect(badgeRect, r, r, borderPaint)
                canvas.drawPath(pointerPath, borderPaint)
            }

            TagShapeStyle.TEXT_ONLY_OUTLINE -> {
                // Draw crisp halo stroke behind text
                val outlinePaint = Paint(textPaint).apply {
                    this.style = Paint.Style.STROKE
                    this.strokeWidth = metrics.borderWidthPx * 2.4f
                    this.strokeJoin = Paint.Join.ROUND
                    this.color = argbLongToColorInt(style.borderColorArgb, 0.95f)
                }
                val baselineY =
                    badgeRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
                canvas.drawText(labelText, badgeRect.centerX(), baselineY, outlinePaint)
            }
        }

        val baselineY = badgeRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(labelText, badgeRect.centerX(), baselineY, textPaint)
    }

    private fun writeBitmapToMediaStore(
        context: Context,
        bitmap: Bitmap,
        fileName: String
    ): Boolean {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/StackTagger"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: return false

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    private fun argbLongToColorInt(argb: Long, alphaMultiplier: Float): Int {
        val baseAlpha = ((argb shr 24) and 0xFF).toInt()
        val finalAlpha = (
            baseAlpha * alphaMultiplier.coerceIn(
                0f,
                1f
            )
            ).roundToInt().coerceIn(0, 255)
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return android.graphics.Color.argb(finalAlpha, r, g, b)
    }

    private fun escapeCsv(value: String): String =
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
}
