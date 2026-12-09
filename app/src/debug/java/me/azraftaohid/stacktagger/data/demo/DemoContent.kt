package me.azraftaohid.stacktagger.data.demo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DemoGeneratedImage(
    val id: String,
    val stackId: String,
    val filePath: String,
    val displayOrder: Int,
    val intrinsicWidth: Int,
    val intrinsicHeight: Int,
    val title: String
)

data class DemoTagSeed(val imageIndex: Int, val normalizedX: Float, val normalizedY: Float)

data class DemoStackSeed(
    val defaultName: String,
    val prefix: String,
    val startValue: Int,
    val stepValue: Int,
    val images: List<DemoGeneratedImage>,
    val sampleTagSeeds: List<DemoTagSeed>
)

object DemoContent {
    val isAvailable: Boolean = true

    private const val DEMO_IMAGE_WIDTH = 1440
    private const val DEMO_IMAGE_HEIGHT = 1080
    private const val DEMO_JPEG_QUALITY = 92

    private val defaultScenes: List<DemoSceneSpec> by lazy {
        listOf(
            DemoSceneSpec(
                order = 0,
                title = "Angle 1 • North Luggage Rack",
                bgTop = Color.parseColor("#1A222D"),
                bgBottom = Color.parseColor("#0F141C"),
                accentColor = Color.parseColor("#FF6B2C")
            ),
            DemoSceneSpec(
                order = 1,
                title = "Angle 2 • Center Cargo Aisle",
                bgTop = Color.parseColor("#17262B"),
                bgBottom = Color.parseColor("#0D161A"),
                accentColor = Color.parseColor("#00C2D1")
            ),
            DemoSceneSpec(
                order = 2,
                title = "Angle 3 • South Dispatch Bay",
                bgTop = Color.parseColor("#231D2E"),
                bgBottom = Color.parseColor("#120E1A"),
                accentColor = Color.parseColor("#10B981")
            )
        )
    }

    suspend fun generateDemoStack(context: Context, stackId: String): DemoStackSeed =
        withContext(Dispatchers.IO) {
            val images = defaultScenes.map { spec ->
                renderSceneToFile(
                    context = context,
                    stackId = stackId,
                    spec = spec,
                    displayOrder = spec.order,
                    title = spec.title
                )
            }
            val tagSeeds = listOf(
                DemoTagSeed(imageIndex = 0, normalizedX = 0.25f, normalizedY = 0.36f),
                DemoTagSeed(imageIndex = 0, normalizedX = 0.52f, normalizedY = 0.34f),
                DemoTagSeed(imageIndex = 0, normalizedX = 0.77f, normalizedY = 0.36f),
                DemoTagSeed(imageIndex = 1, normalizedX = 0.25f, normalizedY = 0.35f),
                DemoTagSeed(imageIndex = 1, normalizedX = 0.50f, normalizedY = 0.72f)
            )
            DemoStackSeed(
                defaultName = "Terminal B • Luggage Audit",
                prefix = "bag-",
                startValue = 1,
                stepValue = 1,
                images = images,
                sampleTagSeeds = tagSeeds
            )
        }

    suspend fun generateSinglePhoto(
        context: Context,
        stackId: String,
        displayOrder: Int
    ): DemoGeneratedImage = withContext(Dispatchers.IO) {
        val baseSpec = defaultScenes[displayOrder % defaultScenes.size]
        renderSceneToFile(
            context = context,
            stackId = stackId,
            spec = baseSpec,
            displayOrder = displayOrder,
            title = "Angle ${displayOrder + 1} • Extra Bay"
        )
    }

    private fun renderSceneToFile(
        context: Context,
        stackId: String,
        spec: DemoSceneSpec,
        displayOrder: Int,
        title: String
    ): DemoGeneratedImage {
        val stackDir = File(context.filesDir, "stacks/$stackId").apply { mkdirs() }
        val bitmap = Bitmap.createBitmap(
            DEMO_IMAGE_WIDTH,
            DEMO_IMAGE_HEIGHT,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        drawWarehouseScene(canvas, DEMO_IMAGE_WIDTH.toFloat(), DEMO_IMAGE_HEIGHT.toFloat(), spec)

        val imageId = UUID.randomUUID().toString()
        val file = File(stackDir, "demo_${displayOrder}_$imageId.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, DEMO_JPEG_QUALITY, out)
        }
        bitmap.recycle()

        return DemoGeneratedImage(
            id = imageId,
            stackId = stackId,
            filePath = file.absolutePath,
            displayOrder = displayOrder,
            intrinsicWidth = DEMO_IMAGE_WIDTH,
            intrinsicHeight = DEMO_IMAGE_HEIGHT,
            title = title
        )
    }

    private data class DemoSceneSpec(
        val order: Int,
        val title: String,
        val bgTop: Int,
        val bgBottom: Int,
        val accentColor: Int
    )

    private data class BagLayout(
        val left: Float,
        val bottom: Float,
        val width: Float,
        val height: Float,
        val baseColor: Int,
        val styleIndex: Int
    )

    private fun drawWarehouseScene(canvas: Canvas, w: Float, h: Float, spec: DemoSceneSpec) {
        drawSceneBackgroundAndRacks(canvas, w, h, spec)
        drawSceneBags(canvas, w, h, spec.order)
    }

    private fun drawSceneBackgroundAndRacks(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: DemoSceneSpec
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader =
            LinearGradient(0f, 0f, 0f, h, spec.bgTop, spec.bgBottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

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

        paint.color = Color.parseColor("#394454")
        canvas.drawRect(w * 0.07f, h * 0.14f, w * 0.09f, h * 0.92f, paint)
        canvas.drawRect(w * 0.91f, h * 0.14f, w * 0.93f, h * 0.92f, paint)

        paint.color = Color.argb(170, 17, 20, 24)
        canvas.drawRoundRect(RectF(w * 0.06f, h * 0.04f, w * 0.56f, h * 0.12f), 18f, 18f, paint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(spec.title.uppercase(Locale.ROOT), w * 0.09f, h * 0.092f, textPaint)
    }

    private fun drawSceneBags(canvas: Canvas, w: Float, h: Float, order: Int) {
        val bagPalette = listOf(
            Color.parseColor("#D97706"),
            Color.parseColor("#2563EB"),
            Color.parseColor("#059669"),
            Color.parseColor("#DC2626"),
            Color.parseColor("#7C3AED"),
            Color.parseColor("#0891B2"),
            Color.parseColor("#EA580C")
        )
        val shelf1Y = h * 0.48f
        val shelf2Y = h * 0.84f

        val topSlotCenters = listOf(w * 0.25f, w * 0.52f, w * 0.77f)
        topSlotCenters.forEachIndexed { idx, cx ->
            val bagW = if (idx % 2 == 0) 230f else 195f
            val bagH = if (idx % 2 == 0) 190f else 235f
            drawBagIllustration(
                canvas = canvas,
                bag = BagLayout(
                    left = cx - bagW / 2f,
                    bottom = shelf1Y,
                    width = bagW,
                    height = bagH,
                    baseColor = bagPalette[(idx + order * 2) % bagPalette.size],
                    styleIndex = (idx + order) % 3
                )
            )
        }

        val bottomSlotCenters = listOf(w * 0.23f, w * 0.50f, w * 0.78f)
        bottomSlotCenters.forEachIndexed { idx, cx ->
            val bagW = if (idx == 1) 260f else 215f
            val bagH = if (idx == 1) 210f else 240f
            drawBagIllustration(
                canvas = canvas,
                bag = BagLayout(
                    left = cx - bagW / 2f,
                    bottom = shelf2Y,
                    width = bagW,
                    height = bagH,
                    baseColor = bagPalette[(idx + order * 3 + 1) % bagPalette.size],
                    styleIndex = (idx + order + 1) % 3
                )
            )
        }
    }

    private fun drawBagIllustration(canvas: Canvas, bag: BagLayout) {
        val top = bag.bottom - bag.height
        val right = bag.left + bag.width
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 14f
        paint.color = Color.parseColor("#CBD5E1")
        val handleRect = RectF(
            bag.left + bag.width * 0.32f,
            top - 34f,
            right - bag.width * 0.32f,
            top + 24f
        )
        canvas.drawRoundRect(handleRect, 18f, 18f, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(90, 0, 0, 0)
        canvas.drawRoundRect(
            RectF(bag.left + 10f, top + 10f, right + 10f, bag.bottom),
            26f,
            26f,
            paint
        )

        paint.color = bag.baseColor
        canvas.drawRoundRect(RectF(bag.left, top, right, bag.bottom), 26f, 26f, paint)

        paint.color = Color.argb(185, 20, 24, 32)
        val strapW = bag.width * 0.09f
        canvas.drawRect(
            bag.left + bag.width * 0.22f,
            top,
            bag.left + bag.width * 0.22f + strapW,
            bag.bottom,
            paint
        )
        canvas.drawRect(
            right - bag.width * 0.22f - strapW,
            top,
            right - bag.width * 0.22f,
            bag.bottom,
            paint
        )

        paint.color = Color.argb(65, 255, 255, 255)
        if (bag.styleIndex == 0) {
            canvas.drawRoundRect(
                RectF(
                    bag.left + bag.width * 0.16f,
                    top + bag.height * 0.45f,
                    right - bag.width * 0.16f,
                    bag.bottom - bag.height * 0.14f
                ),
                14f,
                14f,
                paint
            )
        } else {
            canvas.drawRoundRect(
                RectF(
                    bag.left + bag.width * 0.34f,
                    top + bag.height * 0.28f,
                    right - bag.width * 0.34f,
                    top + bag.height * 0.46f
                ),
                8f,
                8f,
                paint
            )
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(RectF(bag.left, top, right, bag.bottom), 26f, 26f, paint)
    }
}
