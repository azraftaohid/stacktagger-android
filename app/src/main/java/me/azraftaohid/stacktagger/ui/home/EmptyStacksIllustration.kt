package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

private const val FRAME_WIDTH_FRACTION = 0.30f
private const val FRAME_ASPECT = 1.18f
private const val SIDE_FRAME_DEGREES = 12f
private const val ORBIT_BOTTOM_FRACTION = 0.93f
private const val CATMULL_ROM_DIVISOR = 6f
private const val BADGE_COUNT = 3

/**
 * Three fanned photo frames on a dashed orbit. The orbit runs behind the frames through the three
 * sequence badges: `01` on the left frame's bottom-left corner, `02` and `03` on the top-right
 * corners of the centre and right frames.
 */
@Composable
internal fun EmptyStacksIllustration(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val badgeStyle = MonoTypography.small.copy(color = colors.onPrimary)
    val badgeLabels = remember(textMeasurer, badgeStyle) {
        List(BADGE_COUNT) { index -> textMeasurer.measure("0${index + 1}", badgeStyle) }
    }
    val tools = remember(density) {
        with(density) {
            IllustrationTools(
                orbit = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                ),
                frame = Stroke(width = 1.5.dp.toPx()),
                glyph = Stroke(width = 1.2.dp.toPx()),
                orbitPath = Path(),
                mountainPath = Path()
            )
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val frameSize = Size(w * FRAME_WIDTH_FRACTION, w * FRAME_WIDTH_FRACTION * FRAME_ASPECT)
        val halfW = frameSize.width / 2
        val halfH = frameSize.height / 2
        val leftCenter = Offset(w * 0.25f, h * 0.56f)
        val middleCenter = Offset(w * 0.5f, h * 0.44f)
        val rightCenter = Offset(w * 0.75f, h * 0.56f)

        val badge01 = rotatedCorner(leftCenter, -halfW, halfH, -SIDE_FRAME_DEGREES)
        val badge02 = rotatedCorner(middleCenter, halfW, -halfH, 0f)
        val badge03 = rotatedCorner(rightCenter, halfW, -halfH, SIDE_FRAME_DEGREES)
        val orbitBottom = Offset(w * 0.5f, h * ORBIT_BOTTOM_FRACTION)

        tools.orbitPath.reset()
        buildClosedOrbit(tools.orbitPath, badge01, badge02, badge03, orbitBottom)
        drawPath(tools.orbitPath, color = colors.outline, style = tools.orbit)

        val frameColors = FrameColors(
            fill = colors.surfaceContainerHigh,
            stroke = colors.outline,
            glyph = colors.onSurfaceVariant.copy(alpha = 0.55f)
        )
        drawPhotoFrame(leftCenter, -SIDE_FRAME_DEGREES, frameSize, frameColors, tools)
        drawPhotoFrame(middleCenter, 0f, frameSize, frameColors, tools)
        drawPhotoFrame(rightCenter, SIDE_FRAME_DEGREES, frameSize, frameColors, tools)

        drawBadge(badgeLabels[0], badge01, colors.primary)
        drawBadge(badgeLabels[1], badge02, colors.primary)
        drawBadge(badgeLabels[2], badge03, colors.primary)
    }
}

/** Density-keyed strokes and reusable paths, so a redraw allocates none of them. */
private class IllustrationTools(
    val orbit: Stroke,
    val frame: Stroke,
    val glyph: Stroke,
    val orbitPath: Path,
    val mountainPath: Path
)

private class FrameColors(val fill: Color, val stroke: Color, val glyph: Color)

/** The point at local offset ([dx], [dy]) from [center] after rotating by [degrees] clockwise. */
private fun rotatedCorner(center: Offset, dx: Float, dy: Float, degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    val cosA = cos(radians).toFloat()
    val sinA = sin(radians).toFloat()
    return Offset(center.x + dx * cosA - dy * sinA, center.y + dx * sinA + dy * cosA)
}

/**
 * Appends a smooth closed loop through [p0]..[p3] (in order) to [path], as a uniform
 * Catmull-Rom spline converted to cubic Béziers.
 */
private fun buildClosedOrbit(path: Path, p0: Offset, p1: Offset, p2: Offset, p3: Offset) {
    path.moveTo(p0.x, p0.y)
    orbitSegment(path, p3, p0, p1, p2)
    orbitSegment(path, p0, p1, p2, p3)
    orbitSegment(path, p1, p2, p3, p0)
    orbitSegment(path, p2, p3, p0, p1)
    path.close()
}

/** Cubic from [from] to [to]; [before] and [after] are the neighbours that shape its tangents. */
private fun orbitSegment(path: Path, before: Offset, from: Offset, to: Offset, after: Offset) {
    val c1 = from + (to - before) / CATMULL_ROM_DIVISOR
    val c2 = to - (after - from) / CATMULL_ROM_DIVISOR
    path.cubicTo(c1.x, c1.y, c2.x, c2.y, to.x, to.y)
}

private fun DrawScope.drawPhotoFrame(
    center: Offset,
    degrees: Float,
    frameSize: Size,
    colors: FrameColors,
    tools: IllustrationTools
) {
    val mountain = tools.mountainPath
    val topLeft = Offset(center.x - frameSize.width / 2, center.y - frameSize.height / 2)
    val radius = CornerRadius(10.dp.toPx())
    rotate(degrees = degrees, pivot = center) {
        drawRoundRect(
            color = colors.fill,
            topLeft = topLeft,
            size = frameSize,
            cornerRadius = radius
        )
        drawRoundRect(
            color = colors.stroke,
            topLeft = topLeft,
            size = frameSize,
            cornerRadius = radius,
            style = tools.frame
        )
        val inset = 7.dp.toPx()
        val pictureSize = Size(frameSize.width - inset * 2, frameSize.height * 0.55f)
        val pictureTopLeft = Offset(topLeft.x + inset, topLeft.y + inset)
        drawRoundRect(
            color = colors.glyph,
            topLeft = pictureTopLeft,
            size = pictureSize,
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = tools.glyph
        )
        val baseY = pictureTopLeft.y + pictureSize.height - 3.dp.toPx()
        mountain.reset()
        mountain.moveTo(pictureTopLeft.x + 3.dp.toPx(), baseY)
        mountain.lineTo(
            pictureTopLeft.x + pictureSize.width * 0.38f,
            pictureTopLeft.y + pictureSize.height * 0.45f
        )
        mountain.lineTo(
            pictureTopLeft.x + pictureSize.width * 0.58f,
            pictureTopLeft.y + pictureSize.height * 0.7f
        )
        mountain.lineTo(
            pictureTopLeft.x + pictureSize.width * 0.75f,
            pictureTopLeft.y + pictureSize.height * 0.55f
        )
        mountain.lineTo(pictureTopLeft.x + pictureSize.width - 3.dp.toPx(), baseY)
        drawPath(mountain, color = colors.glyph, style = tools.glyph)
        drawCircle(
            color = colors.glyph,
            radius = 3.dp.toPx(),
            center = Offset(
                pictureTopLeft.x + pictureSize.width * 0.72f,
                pictureTopLeft.y + pictureSize.height * 0.28f
            ),
            style = tools.glyph
        )
        val lineY = pictureTopLeft.y + pictureSize.height + 8.dp.toPx()
        val lineStroke = 2.dp.toPx()
        drawLine(
            color = colors.glyph,
            start = Offset(pictureTopLeft.x, lineY),
            end = Offset(pictureTopLeft.x + pictureSize.width * 0.8f, lineY),
            strokeWidth = lineStroke
        )
        drawLine(
            color = colors.glyph,
            start = Offset(pictureTopLeft.x, lineY + 6.dp.toPx()),
            end = Offset(pictureTopLeft.x + pictureSize.width * 0.5f, lineY + 6.dp.toPx()),
            strokeWidth = lineStroke
        )
    }
}

private fun DrawScope.drawBadge(layout: TextLayoutResult, center: Offset, color: Color) {
    val badgeHeight = 22.dp.toPx()
    val badgeWidth = maxOf(badgeHeight, layout.size.width + 14.dp.toPx())
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - badgeWidth / 2, center.y - badgeHeight / 2),
        size = Size(badgeWidth, badgeHeight),
        cornerRadius = CornerRadius(badgeHeight / 2)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
    )
}
