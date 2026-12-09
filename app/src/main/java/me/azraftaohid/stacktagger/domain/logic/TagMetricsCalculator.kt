package me.azraftaohid.stacktagger.domain.logic

import kotlin.math.max
import kotlin.math.min
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

/**
 * Shared WYSIWYG metrics used by both the Compose canvas and the Android bitmap exporter.
 * Dimensions scale proportionally to min(imageWidthPx, imageHeightPx) * style.sizeScale.
 */
data class TagRenderMetrics(
    val fontSizePx: Float,
    val horizontalPaddingPx: Float,
    val verticalPaddingPx: Float,
    val borderWidthPx: Float,
    val cornerRadiusPx: Float,
    val pinPointerHeightPx: Float,
    val pinPointerHalfWidthPx: Float
)

object TagMetricsCalculator {
    private const val MIN_REFERENCE_DIMENSION_PX = 160f
    private const val MIN_SCALE = 0.6f
    private const val MAX_SCALE = 2.0f
    private const val FONT_TO_DIMENSION_RATIO = 0.034f
    private const val MIN_FONT_SIZE_PX = 11f
    private const val HORIZONTAL_PADDING_RATIO = 0.68f
    private const val VERTICAL_PADDING_RATIO = 0.38f
    private const val BORDER_WIDTH_RATIO = 0.13f
    private const val MIN_BORDER_WIDTH_PX = 1.5f
    private const val PILL_CORNER_RATIO = 1.5f
    private const val CIRCLE_CORNER_RATIO = 2.0f
    private const val RECTANGLE_CORNER_RATIO = 0.28f
    private const val PIN_CORNER_RATIO = 0.45f
    private const val OUTLINE_CORNER_RATIO = 0.25f
    private const val PIN_POINTER_HEIGHT_RATIO = 0.62f
    private const val PIN_POINTER_HALF_WIDTH_RATIO = 0.42f

    fun compute(imageWidthPx: Float, imageHeightPx: Float, style: TagStyle): TagRenderMetrics {
        val minDim = max(MIN_REFERENCE_DIMENSION_PX, min(imageWidthPx, imageHeightPx))
        val clampedScale = style.sizeScale.coerceIn(MIN_SCALE, MAX_SCALE)
        val fontSizePx = (minDim * FONT_TO_DIMENSION_RATIO * clampedScale)
            .coerceAtLeast(MIN_FONT_SIZE_PX)
        val cornerRadiusPx = when (style.shapeStyle) {
            TagShapeStyle.PILL_BADGE -> fontSizePx * PILL_CORNER_RATIO
            TagShapeStyle.CIRCLE -> fontSizePx * CIRCLE_CORNER_RATIO
            TagShapeStyle.RECTANGLE -> fontSizePx * RECTANGLE_CORNER_RATIO
            TagShapeStyle.PIN_MARKER -> fontSizePx * PIN_CORNER_RATIO
            TagShapeStyle.TEXT_ONLY_OUTLINE -> fontSizePx * OUTLINE_CORNER_RATIO
        }
        val pinPointerHeightPx = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
            fontSizePx * PIN_POINTER_HEIGHT_RATIO
        } else {
            0f
        }
        return TagRenderMetrics(
            fontSizePx = fontSizePx,
            horizontalPaddingPx = fontSizePx * HORIZONTAL_PADDING_RATIO,
            verticalPaddingPx = fontSizePx * VERTICAL_PADDING_RATIO,
            borderWidthPx = (fontSizePx * BORDER_WIDTH_RATIO).coerceAtLeast(MIN_BORDER_WIDTH_PX),
            cornerRadiusPx = cornerRadiusPx,
            pinPointerHeightPx = pinPointerHeightPx,
            pinPointerHalfWidthPx = fontSizePx * PIN_POINTER_HALF_WIDTH_RATIO
        )
    }
}
