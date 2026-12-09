package me.azraftaohid.stacktagger

import java.util.Locale
import me.azraftaohid.stacktagger.domain.logic.CsvReportFormatter
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

class LocaleFormattingTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun paddedLabelsUseAsciiDigitsUnderArabicIndicLocale() {
        Locale.setDefault(Locale.forLanguageTag("ar-u-nu-arab"))
        assertNotEquals("07", String.format(Locale.getDefault(), "%02d", 7))

        val padded2 = SequenceFormatter.format(
            7,
            IncrementConfig(
                prefix = "bag-",
                suffix = "",
                strategy = IncrementStrategy.NUMERIC_PADDED_2
            )
        )
        assertEquals("bag-07", padded2)

        val padded3 = SequenceFormatter.format(
            7,
            IncrementConfig(
                prefix = "bag-",
                suffix = "",
                strategy = IncrementStrategy.NUMERIC_PADDED_3
            )
        )
        assertEquals("bag-007", padded3)
    }

    @Test
    fun csvCoordinateUsesDecimalPointUnderGermanLocale() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("0,2500", String.format(Locale.GERMANY, "%.4f", 0.25f))
        assertEquals("0.2500", CsvReportFormatter.formatCoordinate(0.25f))
    }
}
