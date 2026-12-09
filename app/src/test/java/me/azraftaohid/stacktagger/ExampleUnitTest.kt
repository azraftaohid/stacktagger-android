package me.azraftaohid.stacktagger

import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.logic.TagMetricsCalculator
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun sequenceFormatter_formatsAllStrategiesCorrectly() {
        val pad2 =
            IncrementConfig(
                prefix = "bag-",
                suffix = "",
                strategy = IncrementStrategy.NUMERIC_PADDED_2
            )
        assertEquals("bag-01", SequenceFormatter.format(1, pad2))
        assertEquals("bag-06", SequenceFormatter.format(6, pad2))
        assertEquals("bag-42", SequenceFormatter.format(42, pad2))

        val pad3 =
            IncrementConfig(
                prefix = "item_",
                suffix = "-x",
                strategy = IncrementStrategy.NUMERIC_PADDED_3
            )
        assertEquals("item_007-x", SequenceFormatter.format(7, pad3))

        val plain =
            IncrementConfig(prefix = "#", suffix = "", strategy = IncrementStrategy.NUMERIC_PLAIN)
        assertEquals("#12", SequenceFormatter.format(12, plain))

        val upper =
            IncrementConfig(
                prefix = "zone-",
                suffix = "",
                strategy = IncrementStrategy.ALPHABETIC_UPPER
            )
        assertEquals("zone-A", SequenceFormatter.format(1, upper))
        assertEquals("zone-Z", SequenceFormatter.format(26, upper))
        assertEquals("zone-AA", SequenceFormatter.format(27, upper))

        val lower =
            IncrementConfig(
                prefix = "",
                suffix = ")",
                strategy = IncrementStrategy.ALPHABETIC_LOWER
            )
        assertEquals("a)", SequenceFormatter.format(1, lower))
        assertEquals("c)", SequenceFormatter.format(3, lower))
    }

    @Test
    fun tagMetricsCalculator_scalesProportionallyToShortestImageDimension() {
        val baseStyle = TagStyle(sizeScale = 1.0f, shapeStyle = TagShapeStyle.PIN_MARKER)
        val metricsSmall = TagMetricsCalculator.compute(1000f, 800f, baseStyle)
        val metricsLarge = TagMetricsCalculator.compute(2000f, 1600f, baseStyle)

        assertEquals(metricsSmall.fontSizePx * 2f, metricsLarge.fontSizePx, 0.01f)
        assertTrue(metricsSmall.pinPointerHeightPx > 0f)
    }
}
