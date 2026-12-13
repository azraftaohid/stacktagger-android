package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
 * The dock's miniature of the next tag: [label] in [style]'s shape and colors. About 28 dp tall
 * at the default font scale, it grows with larger fonts instead of clipping, and ellipsizes long
 * labels so it never stretches the dock. When the caller makes it pressable, it passes the
 * [interactionSource] of its click handler so the ripple follows the miniature's own shape.
 */
@Composable
fun NextTagMiniBadge(
    label: String,
    style: TagStyle,
    modifier: Modifier = Modifier,
    interactionSource: InteractionSource? = null
) {
    val shapeStyle = style.shapeStyle
    val isOutline = shapeStyle == TagShapeStyle.TEXT_ONLY_OUTLINE
    val shape = when (shapeStyle) {
        TagShapeStyle.PILL_BADGE, TagShapeStyle.CIRCLE, TagShapeStyle.TEXT_ONLY_OUTLINE ->
            CircleShape

        TagShapeStyle.RECTANGLE, TagShapeStyle.PIN_MARKER -> RoundedCornerShape(5.dp)
    }
    val borderColor = Color(style.borderColorArgb)
    // An outline label has no fill of its own: a faint backing and softened border keep its
    // text legible on the dark dock whatever its colors are.
    val fill = if (isOutline) {
        OutlineMiniBacking
    } else {
        Color(style.backgroundColorArgb).copy(alpha = style.backgroundAlpha.coerceIn(0.1f, 1f))
    }
    val outlineColor = if (isOutline) borderColor.copy(alpha = 0.75f) else borderColor
    val isCompactCircle =
        shapeStyle == TagShapeStyle.CIRCLE && label.length <= COMPACT_CIRCLE_MAX_CHARS
    val horizontalPadding = if (isCompactCircle) 4.dp else 10.dp
    val pointerModifier = if (shapeStyle == TagShapeStyle.PIN_MARKER) {
        Modifier.pinPointer(borderColor)
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .widthIn(min = if (isCompactCircle) MiniBadgeMinHeight else 0.dp, max = 132.dp)
            .heightIn(min = MiniBadgeMinHeight)
            .then(pointerModifier)
            .clip(shape)
            .then(
                if (interactionSource != null) {
                    Modifier.indication(interactionSource, ripple())
                } else {
                    Modifier
                }
            )
            .background(fill)
            .border(1.dp, outlineColor, shape)
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MonoTypography.medium,
            fontWeight = FontWeight.Bold,
            color = Color(style.textColorArgb),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Small centered triangle under a pin miniature, its marker point. */
private fun Modifier.pinPointer(color: Color): Modifier = drawWithCache {
    val halfWidth = 4.dp.toPx()
    val top = size.height - 1.dp.toPx()
    val pointer = Path().apply {
        moveTo(size.width / 2f - halfWidth, top)
        lineTo(size.width / 2f, top + 4.dp.toPx())
        lineTo(size.width / 2f + halfWidth, top)
        close()
    }
    onDrawBehind { drawPath(path = pointer, color = color, style = Fill) }
}

/** Minimum height of [NextTagMiniBadge]; also the width of a compact circle miniature. */
private val MiniBadgeMinHeight = 26.dp

/** Labels this short render as a round [TagShapeStyle.CIRCLE] miniature. */
private const val COMPACT_CIRCLE_MAX_CHARS = 3

/** Translucent backing of a [TagShapeStyle.TEXT_ONLY_OUTLINE] miniature. */
private val OutlineMiniBacking = Color.White.copy(alpha = 0.08f)
