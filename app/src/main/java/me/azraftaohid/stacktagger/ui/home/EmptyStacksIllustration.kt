package me.azraftaohid.stacktagger.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import me.azraftaohid.stacktagger.ui.theme.MonoTypography

/** Three fanned photo frames joined by a dashed arc, each carrying a sequence badge. */
@Composable
internal fun EmptyStacksIllustration(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val badgeStyle = MonoTypography.small.copy(color = colors.onPrimary)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val frameSize = Size(w * 0.30f, w * 0.30f * 1.18f)
        val frames = listOf(
            FrameSpec(Offset(w * 0.25f, h * 0.56f), -12f),
            FrameSpec(Offset(w * 0.5f, h * 0.44f), 0f),
            FrameSpec(Offset(w * 0.75f, h * 0.56f), 12f)
        )

        drawArc(
            color = colors.outline,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.18f, h * 0.18f),
            size = Size(w * 0.64f, h * 0.76f),
            style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            )
        )
        frames.forEach { frame ->
            drawPhotoFrame(
                frame,
                frameSize,
                colors.surfaceContainerHigh,
                colors.outline,
                colors.onSurfaceVariant
            )
        }

        val badgeAnchors = listOf(
            Offset(w * 0.16f, h * 0.86f),
            Offset(w * 0.62f, h * 0.10f),
            Offset(w * 0.88f, h * 0.30f)
        )
        badgeAnchors.forEachIndexed { index, anchor ->
            drawBadge(textMeasurer, "0${index + 1}", anchor, colors.primary, badgeStyle)
        }
    }
}

private class FrameSpec(val center: Offset, val degrees: Float)

private fun DrawScope.drawPhotoFrame(
    frame: FrameSpec,
    frameSize: Size,
    fill: Color,
    stroke: Color,
    glyph: Color
) {
    val topLeft =
        Offset(frame.center.x - frameSize.width / 2, frame.center.y - frameSize.height / 2)
    val radius = CornerRadius(10.dp.toPx())
    rotate(degrees = frame.degrees, pivot = frame.center) {
        drawRoundRect(color = fill, topLeft = topLeft, size = frameSize, cornerRadius = radius)
        drawRoundRect(
            color = stroke,
            topLeft = topLeft,
            size = frameSize,
            cornerRadius = radius,
            style = Stroke(width = 1.5.dp.toPx())
        )
        val inset = 7.dp.toPx()
        val pictureSize = Size(frameSize.width - inset * 2, frameSize.height * 0.55f)
        val pictureTopLeft = Offset(topLeft.x + inset, topLeft.y + inset)
        val muted = glyph.copy(alpha = 0.55f)
        drawRoundRect(
            color = muted,
            topLeft = pictureTopLeft,
            size = pictureSize,
            cornerRadius = CornerRadius(5.dp.toPx()),
            style = Stroke(width = 1.2.dp.toPx())
        )
        val mountain = Path().apply {
            val baseY = pictureTopLeft.y + pictureSize.height - 3.dp.toPx()
            moveTo(pictureTopLeft.x + 3.dp.toPx(), baseY)
            lineTo(
                pictureTopLeft.x + pictureSize.width * 0.38f,
                pictureTopLeft.y + pictureSize.height * 0.45f
            )
            lineTo(
                pictureTopLeft.x + pictureSize.width * 0.58f,
                pictureTopLeft.y + pictureSize.height * 0.7f
            )
            lineTo(
                pictureTopLeft.x + pictureSize.width * 0.75f,
                pictureTopLeft.y + pictureSize.height * 0.55f
            )
            lineTo(pictureTopLeft.x + pictureSize.width - 3.dp.toPx(), baseY)
        }
        drawPath(mountain, color = muted, style = Stroke(width = 1.2.dp.toPx()))
        drawCircle(
            color = muted,
            radius = 3.dp.toPx(),
            center = Offset(
                pictureTopLeft.x + pictureSize.width * 0.72f,
                pictureTopLeft.y + pictureSize.height * 0.28f
            ),
            style = Stroke(width = 1.2.dp.toPx())
        )
        val lineY = pictureTopLeft.y + pictureSize.height + 8.dp.toPx()
        val lineStroke = 2.dp.toPx()
        drawLine(
            color = muted,
            start = Offset(pictureTopLeft.x, lineY),
            end = Offset(pictureTopLeft.x + pictureSize.width * 0.8f, lineY),
            strokeWidth = lineStroke
        )
        drawLine(
            color = muted,
            start = Offset(pictureTopLeft.x, lineY + 6.dp.toPx()),
            end = Offset(pictureTopLeft.x + pictureSize.width * 0.5f, lineY + 6.dp.toPx()),
            strokeWidth = lineStroke
        )
    }
}

private fun DrawScope.drawBadge(
    textMeasurer: TextMeasurer,
    label: String,
    center: Offset,
    color: Color,
    style: TextStyle
) {
    val layout = textMeasurer.measure(label, style)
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
