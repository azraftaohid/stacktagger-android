package me.azraftaohid.stacktagger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.max
import me.azraftaohid.stacktagger.domain.logic.TagRenderMetrics
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.theme.JetBrainsMonoFontFamily

data class MeasuredTagDimensions(
    val badgeWidthPx: Float,
    val badgeHeightPx: Float,
    val totalHeightPx: Float
)

@Composable
fun rememberMeasuredTagDimensions(
    label: String,
    style: TagStyle,
    metrics: TagRenderMetrics
): MeasuredTagDimensions {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val fontSizeSp = with(density) { metrics.fontSizePx.toSp() }

    return remember(label, style, metrics, fontSizeSp) {
        val safeText = label.ifEmpty { "?" }
        val textLayout = textMeasurer.measure(
            text = safeText,
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSizeSp
            )
        )
        val rawW = textLayout.size.width + metrics.horizontalPaddingPx * 2f
        val rawH = textLayout.size.height + metrics.verticalPaddingPx * 2f
        val badgeW = if (style.shapeStyle == TagShapeStyle.CIRCLE) max(rawW, rawH) else rawW
        val badgeH = if (style.shapeStyle == TagShapeStyle.CIRCLE) max(rawW, rawH) else rawH
        val totalH = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
            badgeH + metrics.pinPointerHeightPx
        } else {
            badgeH
        }
        MeasuredTagDimensions(
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            totalHeightPx = totalH
        )
    }
}

@Composable
fun TagBadgeVisual(
    label: String,
    style: TagStyle,
    metrics: TagRenderMetrics,
    isBeingDragged: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val fontSizeSp = with(density) { metrics.fontSizePx.toSp() }
    val safeText = label.ifEmpty { "?" }

    val textLayoutResult = remember(safeText, fontSizeSp) {
        textMeasurer.measure(
            text = safeText,
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSizeSp
            )
        )
    }

    val rawW = textLayoutResult.size.width + metrics.horizontalPaddingPx * 2f
    val rawH = textLayoutResult.size.height + metrics.verticalPaddingPx * 2f
    val badgeW = if (style.shapeStyle == TagShapeStyle.CIRCLE) max(rawW, rawH) else rawW
    val badgeH = if (style.shapeStyle == TagShapeStyle.CIRCLE) max(rawW, rawH) else rawH
    val totalH = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
        badgeH + metrics.pinPointerHeightPx
    } else {
        badgeH
    }

    val widthDp = with(density) { badgeW.toDp() }
    val heightDp = with(density) { totalH.toDp() }

    val bgColor = Color(style.backgroundColorArgb).copy(
        alpha = (style.backgroundAlpha.coerceIn(0.1f, 1f) * if (isBeingDragged) 0.98f else 1f)
    )
    val textColor = Color(style.textColorArgb)
    val borderColor = if (isBeingDragged) {
        Color(0xFF00C2D1)
    } else {
        Color(style.borderColorArgb)
    }

    Box(modifier = modifier.size(width = widthDp, height = heightDp)) {
        Canvas(modifier = Modifier.size(width = widthDp, height = heightDp)) {
            val strokeW = metrics.borderWidthPx * if (isBeingDragged) 1.4f else 1f
            val bodySize = Size(badgeW, badgeH)

            when (style.shapeStyle) {
                TagShapeStyle.PILL_BADGE -> {
                    val corner = CornerRadius(badgeH / 2f, badgeH / 2f)
                    drawRoundRect(
                        color = bgColor,
                        topLeft = Offset.Zero,
                        size = bodySize,
                        cornerRadius = corner,
                        style = Fill
                    )
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset.Zero,
                        size = bodySize,
                        cornerRadius = corner,
                        style = Stroke(width = strokeW)
                    )
                }

                TagShapeStyle.CIRCLE -> {
                    val radius = badgeW / 2f
                    val center = Offset(badgeW / 2f, badgeH / 2f)
                    drawCircle(
                        color = bgColor,
                        radius = radius,
                        center = center,
                        style = Fill
                    )
                    drawCircle(
                        color = borderColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokeW)
                    )
                }

                TagShapeStyle.RECTANGLE -> {
                    val corner = CornerRadius(metrics.cornerRadiusPx, metrics.cornerRadiusPx)
                    drawRoundRect(
                        color = bgColor,
                        topLeft = Offset.Zero,
                        size = bodySize,
                        cornerRadius = corner,
                        style = Fill
                    )
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset.Zero,
                        size = bodySize,
                        cornerRadius = corner,
                        style = Stroke(width = strokeW)
                    )
                }

                TagShapeStyle.PIN_MARKER -> {
                    val corner = CornerRadius(metrics.cornerRadiusPx, metrics.cornerRadiusPx)
                    val pinPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(offset = Offset.Zero, size = bodySize),
                                cornerRadius = corner
                            )
                        )
                        moveTo(badgeW / 2f - metrics.pinPointerHalfWidthPx, badgeH - 1f)
                        lineTo(badgeW / 2f, totalH)
                        lineTo(badgeW / 2f + metrics.pinPointerHalfWidthPx, badgeH - 1f)
                        close()
                    }
                    drawPath(path = pinPath, color = bgColor, style = Fill)
                    drawPath(
                        path = pinPath,
                        color = borderColor,
                        style = Stroke(width = strokeW, join = StrokeJoin.Round)
                    )
                }

                TagShapeStyle.TEXT_ONLY_OUTLINE -> {
                    val textTopLeft = Offset(
                        x = (badgeW - textLayoutResult.size.width) / 2f,
                        y = (badgeH - textLayoutResult.size.height) / 2f
                    )
                    drawText(
                        textLayoutResult = textLayoutResult,
                        color = borderColor,
                        topLeft = textTopLeft,
                        drawStyle = Stroke(
                            width = strokeW * 2.4f,
                            join = StrokeJoin.Round,
                            cap = StrokeCap.Round
                        )
                    )
                }
            }

            val textTopLeft = Offset(
                x = (badgeW - textLayoutResult.size.width) / 2f,
                y = (badgeH - textLayoutResult.size.height) / 2f
            )
            drawText(
                textLayoutResult = textLayoutResult,
                color = textColor,
                topLeft = textTopLeft
            )
        }
    }
}
