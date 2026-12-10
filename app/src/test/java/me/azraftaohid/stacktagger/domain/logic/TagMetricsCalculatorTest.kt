package me.azraftaohid.stacktagger.domain.logic

import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagMetricsCalculatorTest {
    @Test
    fun `scale is clamped and small images use the reference floor`() {
        val tiny = TagMetricsCalculator.compute(10f, 10f, TagStyle(sizeScale = 1f))
        val ref = TagMetricsCalculator.compute(160f, 160f, TagStyle(sizeScale = 1f))
        assertEquals(ref.fontSizePx, tiny.fontSizePx, 0.001f)

        val huge = TagMetricsCalculator.compute(1000f, 1000f, TagStyle(sizeScale = 9f))
        val max = TagMetricsCalculator.compute(1000f, 1000f, TagStyle(sizeScale = 2f))
        assertEquals(max.fontSizePx, huge.fontSizePx, 0.001f)
    }

    @Test
    fun `size scales with the shortest image side`() {
        val style = TagStyle(sizeScale = 1f, shapeStyle = TagShapeStyle.PIN_MARKER)
        val small = TagMetricsCalculator.compute(1000f, 800f, style)
        val large = TagMetricsCalculator.compute(2000f, 1600f, style)
        val wider = TagMetricsCalculator.compute(3000f, 800f, style)
        assertEquals(small.fontSizePx * 2f, large.fontSizePx, 0.01f)
        assertEquals(small.fontSizePx, wider.fontSizePx, 0.01f)
        assertTrue(small.pinPointerHeightPx > 0f)
    }

    @Test
    fun `only pin markers have a pointer`() {
        val pill = TagMetricsCalculator.compute(
            1000f,
            1000f,
            TagStyle(shapeStyle = TagShapeStyle.PILL_BADGE)
        )
        assertEquals(0f, pill.pinPointerHeightPx, 0f)
        assertEquals(34f, pill.fontSizePx, 0.001f)
    }
}
