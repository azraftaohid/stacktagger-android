package me.azraftaohid.stacktagger.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.max
import me.azraftaohid.stacktagger.domain.logic.TagRenderMetrics
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.ui.theme.JetBrainsMonoFontFamily

/** A tag label measured once: its text layout and the badge size drawn around it. */
@Immutable
class MeasuredTag(
    val textLayout: TextLayoutResult,
    val badgeWidthPx: Float,
    val badgeHeightPx: Float,
    /** Badge height plus the pointer of a [TagShapeStyle.PIN_MARKER]. */
    val totalHeightPx: Float
)

/** Measures [label] once per label, style and metrics; [TagBadgeVisual] draws the result. */
@Composable
fun rememberMeasuredTag(label: String, style: TagStyle, metrics: TagRenderMetrics): MeasuredTag {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val fontSizeSp = with(density) { metrics.fontSizePx.toSp() }

    return remember(label, style.shapeStyle, metrics, fontSizeSp) {
        val textLayout = textMeasurer.measure(
            text = label.ifEmpty { "?" },
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSizeSp
            )
        )
        val rawW = textLayout.size.width + metrics.horizontalPaddingPx * 2f
        val rawH = textLayout.size.height + metrics.verticalPaddingPx * 2f
        val isCircle = style.shapeStyle == TagShapeStyle.CIRCLE
        val badgeW = if (isCircle) max(rawW, rawH) else rawW
        val badgeH = if (isCircle) max(rawW, rawH) else rawH
        MeasuredTag(
            textLayout = textLayout,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            totalHeightPx = if (style.shapeStyle == TagShapeStyle.PIN_MARKER) {
                badgeH + metrics.pinPointerHeightPx
            } else {
                badgeH
            }
        )
    }
}
