package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.domain.logic.TagRenderMetrics
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/** Draws a tag badge from a label measured once by [rememberMeasuredTag]. */
@Composable
fun TagBadgeVisual(
    measured: MeasuredTag,
    style: TagStyle,
    metrics: TagRenderMetrics,
    isBeingDragged: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textLayoutResult = measured.textLayout
    val badgeW = measured.badgeWidthPx
    val badgeH = measured.badgeHeightPx
    val totalH = measured.totalHeightPx

    val widthDp = with(density) { badgeW.toDp() }
    val heightDp = with(density) { totalH.toDp() }

    val bgColor = Color(style.backgroundColorArgb).copy(
        alpha = (style.backgroundAlpha.coerceIn(0.1f, 1f) * if (isBeingDragged) 0.98f else 1f)
    )
    val textColor = Color(style.textColorArgb)
    val borderColor = if (isBeingDragged) {
        Color.White
    } else {
        Color(style.borderColorArgb)
    }

    Box(modifier = modifier.size(width = widthDp, height = heightDp)) {
        Canvas(modifier = Modifier.size(width = widthDp, height = heightDp)) {
            val strokeW = metrics.borderWidthPx * if (isBeingDragged) 1.4f else 1f
            val bodySize = Size(badgeW, badgeH)
            if (isBeingDragged) {
                drawDragHalo(style.shapeStyle, bodySize, metrics.cornerRadiusPx, strokeW)
            }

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

/**
 * Soft white ring just outside a lifted badge, so it reads as picked up against any photo.
 * Pins and outline labels get a rounded ring around the badge body.
 */
private fun DrawScope.drawDragHalo(
    shape: TagShapeStyle,
    bodySize: Size,
    cornerRadiusPx: Float,
    borderWidthPx: Float
) {
    val haloWidth = borderWidthPx * 2.2f
    val gap = borderWidthPx * 1.6f + haloWidth / 2f
    val haloColor = Color.White.copy(alpha = 0.32f)
    if (shape == TagShapeStyle.CIRCLE) {
        drawCircle(
            color = haloColor,
            radius = bodySize.width / 2f + gap,
            center = Offset(bodySize.width / 2f, bodySize.height / 2f),
            style = Stroke(width = haloWidth)
        )
        return
    }
    val corner = if (shape == TagShapeStyle.PILL_BADGE) {
        bodySize.height / 2f + gap
    } else {
        cornerRadiusPx + gap
    }
    drawRoundRect(
        color = haloColor,
        topLeft = Offset(-gap, -gap),
        size = Size(bodySize.width + gap * 2f, bodySize.height + gap * 2f),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = haloWidth)
    )
}

/**
 * The dock's miniature of the next tag: [label] in [style]'s shape and colors, at most 30 dp
 * tall, ellipsized when long so it never stretches the dock.
 */
@Composable
fun NextTagMiniBadge(label: String, style: TagStyle, modifier: Modifier = Modifier) {
    val isOutline = style.shapeStyle == TagShapeStyle.TEXT_ONLY_OUTLINE
    val shape = when (style.shapeStyle) {
        TagShapeStyle.PILL_BADGE, TagShapeStyle.CIRCLE, TagShapeStyle.TEXT_ONLY_OUTLINE ->
            CircleShape

        TagShapeStyle.RECTANGLE, TagShapeStyle.PIN_MARKER -> RoundedCornerShape(5.dp)
    }
    val fill = if (isOutline) {
        Color.Transparent
    } else {
        Color(style.backgroundColorArgb).copy(alpha = style.backgroundAlpha.coerceIn(0.1f, 1f))
    }
    val borderColor = Color(style.borderColorArgb)
    // An outline label has no fill: its border color is what shows on the dark dock.
    val textColor = if (isOutline) borderColor else Color(style.textColorArgb)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(max = 30.dp)
            .widthIn(max = 132.dp)
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (isOutline) borderColor.copy(alpha = 0.6f) else borderColor, shape)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MonoTypography.medium,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
