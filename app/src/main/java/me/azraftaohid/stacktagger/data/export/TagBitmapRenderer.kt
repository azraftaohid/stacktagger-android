package me.azraftaohid.stacktagger.data.export

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import kotlin.math.max
import kotlin.math.roundToInt
import me.azraftaohid.stacktagger.R
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.logic.TagMetricsCalculator
import me.azraftaohid.stacktagger.domain.logic.TagRenderMetrics
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle

/**
 * Draws tags onto a stored photo at their normalized positions, using the same
 * [TagMetricsCalculator] as the on-screen canvas. The result is a plain bitmap: it carries no
 * EXIF. Blocking: call on an I/O thread.
 */
class TagBitmapRenderer(context: Context, private val fileStore: ImageFileStore) {
    private val appContext = context.applicationContext

    private val boldTypeface: Typeface by lazy {
        val base = try {
            ResourcesCompat.getFont(appContext, R.font.jetbrains_mono)
        } catch (e: Resources.NotFoundException) {
            Log.w(TAG, "Label font missing; using monospace", e)
            null
        }
        Typeface.create(base ?: Typeface.MONOSPACE, Typeface.BOLD)
    }

    /** Returns the annotated bitmap, or null if the stored photo cannot be decoded. */
    fun render(image: StackImage, tags: List<TagItem>): Bitmap? {
        val decoded = fileStore.decodeMutable(image.localPath, MAX_EXPORT_DIMENSION)
        val bitmap = when {
            decoded == null -> null
            decoded.isMutable -> decoded
            else -> decoded.copy(Bitmap.Config.ARGB_8888, true).also { decoded.recycle() }
        }
        if (bitmap != null) {
            val canvas = Canvas(bitmap)
            tags.forEach { drawTag(canvas, it, bitmap.width.toFloat(), bitmap.height.toFloat()) }
        }
        return bitmap
    }

    private fun drawTag(canvas: Canvas, tag: TagItem, imageWidth: Float, imageHeight: Float) {
        val style = tag.style
        val metrics = TagMetricsCalculator.compute(imageWidth, imageHeight, style)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = boldTypeface
            textSize = metrics.fontSizePx
            color = argbToColorInt(style.textColorArgb, 1f)
            textAlign = Paint.Align.CENTER
        }
        val drawing = TagDrawing(
            tag = tag,
            metrics = metrics,
            textPaint = textPaint,
            label = tag.label.ifEmpty { "?" },
            anchorX = tag.normalizedX.coerceIn(0f, 1f) * imageWidth,
            anchorY = tag.normalizedY.coerceIn(0f, 1f) * imageHeight
        )
        val badge = badgeRect(drawing)
        drawShape(canvas, badge, drawing)
        canvas.drawText(drawing.label, badge.centerX(), baselineY(badge, textPaint), textPaint)
    }

    private fun badgeRect(d: TagDrawing): RectF {
        val fontMetrics = d.textPaint.fontMetrics
        val rawWidth = d.textPaint.measureText(d.label) + d.metrics.horizontalPaddingPx * 2f
        val rawHeight =
            (fontMetrics.descent - fontMetrics.ascent) + d.metrics.verticalPaddingPx * 2f
        val isCircle = d.shape == TagShapeStyle.CIRCLE
        val width = if (isCircle) max(rawWidth, rawHeight) else rawWidth
        val height = if (isCircle) max(rawWidth, rawHeight) else rawHeight
        // A pin marker anchors its pointer tip at the tag position; other shapes center on it.
        val top = if (d.shape == TagShapeStyle.PIN_MARKER) {
            d.anchorY - d.metrics.pinPointerHeightPx - height
        } else {
            d.anchorY - height / 2f
        }
        return RectF(d.anchorX - width / 2f, top, d.anchorX + width / 2f, top + height)
    }

    private fun drawShape(canvas: Canvas, badge: RectF, d: TagDrawing) {
        val style = d.tag.style
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = argbToColorInt(style.backgroundColorArgb, style.backgroundAlpha)
            setShadowLayer(
                d.metrics.fontSizePx * SHADOW_RADIUS_FACTOR,
                0f,
                d.metrics.fontSizePx * SHADOW_OFFSET_FACTOR,
                Color.argb(SHADOW_ALPHA, 0, 0, 0)
            )
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = d.metrics.borderWidthPx
            color = argbToColorInt(style.borderColorArgb, 1f)
        }
        when (d.shape) {
            TagShapeStyle.PILL_BADGE -> {
                val radius = badge.height() / 2f
                canvas.drawRoundRect(badge, radius, radius, fill)
                canvas.drawRoundRect(badge, radius, radius, border)
            }

            TagShapeStyle.CIRCLE -> {
                val radius = badge.width() / 2f
                canvas.drawCircle(badge.centerX(), badge.centerY(), radius, fill)
                canvas.drawCircle(badge.centerX(), badge.centerY(), radius, border)
            }

            TagShapeStyle.RECTANGLE -> {
                val radius = d.metrics.cornerRadiusPx
                canvas.drawRoundRect(badge, radius, radius, fill)
                canvas.drawRoundRect(badge, radius, radius, border)
            }

            TagShapeStyle.PIN_MARKER -> drawPin(canvas, badge, d, fill, border)

            TagShapeStyle.TEXT_ONLY_OUTLINE -> {
                // A halo stroke behind the label instead of a badge.
                val outline = Paint(d.textPaint).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = d.metrics.borderWidthPx * OUTLINE_STROKE_FACTOR
                    strokeJoin = Paint.Join.ROUND
                    color = argbToColorInt(style.borderColorArgb, OUTLINE_ALPHA)
                }
                canvas.drawText(
                    d.label,
                    badge.centerX(),
                    baselineY(badge, d.textPaint),
                    outline
                )
            }
        }
    }

    private fun drawPin(canvas: Canvas, badge: RectF, d: TagDrawing, fill: Paint, border: Paint) {
        val radius = d.metrics.cornerRadiusPx
        val halfWidth = d.metrics.pinPointerHalfWidthPx
        canvas.drawRoundRect(badge, radius, radius, fill)
        val pointer = Path().apply {
            moveTo(d.anchorX - halfWidth, badge.bottom - 1f)
            lineTo(d.anchorX, d.anchorY)
            lineTo(d.anchorX + halfWidth, badge.bottom - 1f)
            close()
        }
        canvas.drawPath(pointer, fill)
        canvas.drawRoundRect(badge, radius, radius, border)
        canvas.drawPath(pointer, border)
    }

    private class TagDrawing(
        val tag: TagItem,
        val metrics: TagRenderMetrics,
        val textPaint: Paint,
        val label: String,
        val anchorX: Float,
        val anchorY: Float
    ) {
        val shape: TagShapeStyle get() = tag.style.shapeStyle
    }

    companion object {
        private const val TAG = "TagBitmapRenderer"
        const val MAX_EXPORT_DIMENSION = 4096
        private const val SHADOW_RADIUS_FACTOR = 0.22f
        private const val SHADOW_OFFSET_FACTOR = 0.08f
        private const val SHADOW_ALPHA = 110
        private const val OUTLINE_STROKE_FACTOR = 2.4f
        private const val OUTLINE_ALPHA = 0.95f
        private const val BYTE_MASK = 0xFF
        private const val MAX_CHANNEL = 255
        private const val ALPHA_SHIFT = 24
        private const val RED_SHIFT = 16
        private const val GREEN_SHIFT = 8

        private fun baselineY(badge: RectF, textPaint: Paint): Float {
            val fontMetrics = textPaint.fontMetrics
            return badge.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
        }

        private fun argbToColorInt(argb: Long, alphaMultiplier: Float): Int {
            val baseAlpha = ((argb shr ALPHA_SHIFT) and BYTE_MASK.toLong()).toInt()
            val alpha = (baseAlpha * alphaMultiplier.coerceIn(0f, 1f))
                .roundToInt()
                .coerceIn(0, MAX_CHANNEL)
            return Color.argb(
                alpha,
                ((argb shr RED_SHIFT) and BYTE_MASK.toLong()).toInt(),
                ((argb shr GREEN_SHIFT) and BYTE_MASK.toLong()).toInt(),
                (argb and BYTE_MASK.toLong()).toInt()
            )
        }
    }
}
