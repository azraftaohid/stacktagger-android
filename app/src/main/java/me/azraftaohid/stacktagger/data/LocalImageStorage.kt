package me.azraftaohid.stacktagger.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.model.StackImage

object LocalImageStorage {
    private const val MAX_IMPORT_DIMENSION = 4096

    /**
     * Copies a picked content Uri into internal filesDir/stacks/<stackId>/ with EXIF orientation
     * normalized so portrait and landscape camera photos match 1:1 between Compose and Canvas export.
     */
    suspend fun importGalleryImage(
        context: Context,
        stackId: String,
        sourceUri: Uri,
        displayOrder: Int
    ): StackImage? = withContext(Dispatchers.IO) {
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

            StackImage(
                id = imageId,
                stackId = stackId,
                imageUri = destFile.absolutePath,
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

    /**
     * Generates 3 high-detail multi-angle studio scene images ("North Rack", "Center Pallet",
     * "South Dispatch") so users can immediately test multi-image tagging in the emulator.
     */
    suspend fun generateDemoStackImages(context: Context, stackId: String): List<StackImage> =
        withContext(Dispatchers.IO) {
            val stackDir = File(context.filesDir, "stacks/$stackId").apply { mkdirs() }
            val scenes = listOf(
                DemoSceneSpec(
                    order = 0,
                    title = "Angle 1 • North Luggage Rack",
                    bgTop = Color.parseColor("#1A222D"),
                    bgBottom = Color.parseColor("#0F141C"),
                    accentColor = Color.parseColor("#FF6B2C"),
                    itemCount = 6
                ),
                DemoSceneSpec(
                    order = 1,
                    title = "Angle 2 • Center Cargo Aisle",
                    bgTop = Color.parseColor("#17262B"),
                    bgBottom = Color.parseColor("#0D161A"),
                    accentColor = Color.parseColor("#00C2D1"),
                    itemCount = 6
                ),
                DemoSceneSpec(
                    order = 2,
                    title = "Angle 3 • South Dispatch Bay",
                    bgTop = Color.parseColor("#231D2E"),
                    bgBottom = Color.parseColor("#120E1A"),
                    accentColor = Color.parseColor("#10B981"),
                    itemCount = 5
                )
            )

            scenes.map { spec ->
                val width = 1440
                val height = 1080
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawDemoWarehouseScene(canvas, width.toFloat(), height.toFloat(), spec)

                val imageId = UUID.randomUUID().toString()
                val file = File(stackDir, "demo_${spec.order}_$imageId.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                bitmap.recycle()

                StackImage(
                    id = imageId,
                    stackId = stackId,
                    imageUri = file.absolutePath,
                    displayOrder = spec.order,
                    intrinsicWidth = width,
                    intrinsicHeight = height,
                    title = spec.title
                )
            }
        }

    private data class DemoSceneSpec(
        val order: Int,
        val title: String,
        val bgTop: Int,
        val bgBottom: Int,
        val accentColor: Int,
        val itemCount: Int
    )

    private fun drawDemoWarehouseScene(canvas: Canvas, w: Float, h: Float, spec: DemoSceneSpec) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Background studio wall & floor gradient
        paint.shader =
            LinearGradient(0f, 0f, 0f, h, spec.bgTop, spec.bgBottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Subtle architectural grid lines
        paint.color = Color.argb(28, 255, 255, 255)
        paint.strokeWidth = 2f
        val step = 90f
        var x = 0f
        while (x <= w) {
            canvas.drawLine(x, 0f, x, h, paint)
            x += step
        }
        var y = 0f
        while (y <= h) {
            canvas.drawLine(0f, y, w, y, paint)
            y += step
        }

        // Two industrial shelving tiers
        val shelfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2C3542")
            style = Paint.Style.FILL
        }
        val shelfTrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spec.accentColor
            style = Paint.Style.FILL
        }

        val shelf1Y = h * 0.48f
        val shelf2Y = h * 0.84f
        canvas.drawRoundRect(
            RectF(w * 0.06f, shelf1Y, w * 0.94f, shelf1Y + 26f),
            8f,
            8f,
            shelfPaint
        )
        canvas.drawRect(w * 0.06f, shelf1Y, w * 0.94f, shelf1Y + 6f, shelfTrimPaint)

        canvas.drawRoundRect(
            RectF(w * 0.06f, shelf2Y, w * 0.94f, shelf2Y + 30f),
            8f,
            8f,
            shelfPaint
        )
        canvas.drawRect(w * 0.06f, shelf2Y, w * 0.94f, shelf2Y + 6f, shelfTrimPaint)

        // Upright rack posts
        paint.color = Color.parseColor("#394454")
        canvas.drawRect(w * 0.07f, h * 0.14f, w * 0.09f, h * 0.92f, paint)
        canvas.drawRect(w * 0.91f, h * 0.14f, w * 0.93f, h * 0.92f, paint)

        // Top camera angle header plate
        paint.color = Color.argb(170, 17, 20, 24)
        canvas.drawRoundRect(RectF(w * 0.06f, h * 0.04f, w * 0.56f, h * 0.12f), 18f, 18f, paint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(spec.title.uppercase(), w * 0.09f, h * 0.092f, textPaint)

        // Draw distinct bags, suitcases, and cargo totes across the two shelves
        val bagPalette = listOf(
            Color.parseColor("#D97706"),
            Color.parseColor("#2563EB"),
            Color.parseColor("#059669"),
            Color.parseColor("#DC2626"),
            Color.parseColor("#7C3AED"),
            Color.parseColor("#0891B2"),
            Color.parseColor("#EA580C")
        )

        // Top shelf items (3 bags/cases)
        val topSlotCenters = listOf(w * 0.25f, w * 0.52f, w * 0.77f)
        topSlotCenters.forEachIndexed { idx, cx ->
            val bagColor = bagPalette[(idx + spec.order * 2) % bagPalette.size]
            val bagW = if (idx % 2 == 0) 230f else 195f
            val bagH = if (idx % 2 == 0) 190f else 235f
            drawBagIllustration(
                canvas = canvas,
                left = cx - bagW / 2f,
                bottom = shelf1Y,
                width = bagW,
                height = bagH,
                baseColor = bagColor,
                styleIndex = (idx + spec.order) % 3
            )
        }

        // Bottom shelf items (3 bags/totes)
        val bottomSlotCenters = listOf(w * 0.23f, w * 0.50f, w * 0.78f)
        bottomSlotCenters.forEachIndexed { idx, cx ->
            val bagColor = bagPalette[(idx + spec.order * 3 + 1) % bagPalette.size]
            val bagW = if (idx == 1) 260f else 215f
            val bagH = if (idx == 1) 210f else 240f
            drawBagIllustration(
                canvas = canvas,
                left = cx - bagW / 2f,
                bottom = shelf2Y,
                width = bagW,
                height = bagH,
                baseColor = bagColor,
                styleIndex = (idx + spec.order + 1) % 3
            )
        }
    }

    private fun drawBagIllustration(
        canvas: Canvas,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        baseColor: Int,
        styleIndex: Int
    ) {
        val top = bottom - height
        val right = left + width
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Top carry handle
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        paint.color = Color.parseColor("#CBD5E1")
        val handleRect = RectF(
            left + width * 0.32f,
            top - 34f,
            right - width * 0.32f,
            top + 24f
        )
        canvas.drawRoundRect(handleRect, 18f, 18f, paint)

        // Main bag body shadow
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(90, 0, 0, 0)
        canvas.drawRoundRect(RectF(left + 10f, top + 10f, right + 10f, bottom), 26f, 26f, paint)

        // Main bag body
        paint.color = baseColor
        canvas.drawRoundRect(RectF(left, top, right, bottom), 26f, 26f, paint)

        // Straps & pocket details
        paint.color = Color.argb(185, 20, 24, 32)
        val strapW = width * 0.09f
        canvas.drawRect(left + width * 0.22f, top, left + width * 0.22f + strapW, bottom, paint)
        canvas.drawRect(right - width * 0.22f - strapW, top, right - width * 0.22f, bottom, paint)

        // Front pocket or ID patch
        paint.color = Color.argb(65, 255, 255, 255)
        if (styleIndex == 0) {
            canvas.drawRoundRect(
                RectF(
                    left + width * 0.16f,
                    top + height * 0.45f,
                    right - width * 0.16f,
                    bottom - height * 0.14f
                ),
                14f,
                14f,
                paint
            )
        } else {
            canvas.drawRoundRect(
                RectF(
                    left + width * 0.34f,
                    top + height * 0.28f,
                    right - width * 0.34f,
                    top + height * 0.46f
                ),
                8f,
                8f,
                paint
            )
        }

        // Subtle highlight border
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(RectF(left, top, right, bottom), 26f, 26f, paint)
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
