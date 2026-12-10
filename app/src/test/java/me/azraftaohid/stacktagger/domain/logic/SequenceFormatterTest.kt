package me.azraftaohid.stacktagger.domain.logic

import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SequenceFormatterTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    private fun config(strategy: IncrementStrategy) =
        IncrementConfig(prefix = "p-", suffix = "-s", strategy = strategy)

    @Test
    fun `formats every strategy`() {
        assertEquals(
            "p-05-s",
            SequenceFormatter.format(5, config(IncrementStrategy.NUMERIC_PADDED_2))
        )
        assertEquals(
            "p-005-s",
            SequenceFormatter.format(5, config(IncrementStrategy.NUMERIC_PADDED_3))
        )
        assertEquals("p-5-s", SequenceFormatter.format(5, config(IncrementStrategy.NUMERIC_PLAIN)))
        assertEquals(
            "p-E-s",
            SequenceFormatter.format(5, config(IncrementStrategy.ALPHABETIC_UPPER))
        )
        assertEquals(
            "p-e-s",
            SequenceFormatter.format(5, config(IncrementStrategy.ALPHABETIC_LOWER))
        )
        assertEquals(
            "p-AB-s",
            SequenceFormatter.format(28, config(IncrementStrategy.ALPHABETIC_UPPER))
        )
    }

    @Test
    fun `alphabetic labels roll over from Z to AA`() {
        val upper = IncrementConfig(prefix = "zone-", strategy = IncrementStrategy.ALPHABETIC_UPPER)
        assertEquals("zone-Z", SequenceFormatter.format(26, upper))
        assertEquals("zone-AA", SequenceFormatter.format(27, upper))
        val lower =
            IncrementConfig(
                prefix = "",
                suffix = ")",
                strategy = IncrementStrategy.ALPHABETIC_LOWER
            )
        assertEquals("z)", SequenceFormatter.format(26, lower))
        assertEquals("aa)", SequenceFormatter.format(27, lower))
    }

    @Test
    fun `alphabetic counter floor is one and numeric floor is zero`() {
        assertEquals(1, SequenceFormatter.counterFloor(IncrementStrategy.ALPHABETIC_UPPER))
        assertEquals(1, SequenceFormatter.counterFloor(IncrementStrategy.ALPHABETIC_LOWER))
        assertEquals(0, SequenceFormatter.counterFloor(IncrementStrategy.NUMERIC_PLAIN))
        assertEquals(0, SequenceFormatter.counterFloor(IncrementStrategy.NUMERIC_PADDED_2))
        assertEquals(0, SequenceFormatter.counterFloor(IncrementStrategy.NUMERIC_PADDED_3))

        assertEquals(1, SequenceFormatter.clampCounter(0, IncrementStrategy.ALPHABETIC_UPPER))
        assertEquals(1, SequenceFormatter.clampCounter(-3, IncrementStrategy.ALPHABETIC_LOWER))
        assertEquals(0, SequenceFormatter.clampCounter(-3, IncrementStrategy.NUMERIC_PLAIN))
        assertEquals(7, SequenceFormatter.clampCounter(7, IncrementStrategy.ALPHABETIC_UPPER))
    }

    @Test
    fun `negative and zero values clamp to the strategy floor when formatting`() {
        assertEquals(
            "p-00-s",
            SequenceFormatter.format(-4, config(IncrementStrategy.NUMERIC_PADDED_2))
        )
        assertEquals(
            "p-A-s",
            SequenceFormatter.format(0, config(IncrementStrategy.ALPHABETIC_UPPER))
        )
    }

    @Test
    fun `uses ascii digits under an Arabic locale`() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        assertEquals(
            "p-012-s",
            SequenceFormatter.format(12, config(IncrementStrategy.NUMERIC_PADDED_3))
        )
    }

    @Test
    fun `preview sequence uses step`() {
        val cfg =
            IncrementConfig(prefix = "", stepValue = 5, strategy = IncrementStrategy.NUMERIC_PLAIN)
        assertEquals(listOf("1", "6", "11"), SequenceFormatter.previewSequence(cfg, startAt = 1))
    }
}
