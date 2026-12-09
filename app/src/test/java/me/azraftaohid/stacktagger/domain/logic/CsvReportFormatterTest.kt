package me.azraftaohid.stacktagger.domain.logic

import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CsvReportFormatterTest {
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
    fun `plain text is unchanged`() {
        assertEquals("bag-01", CsvReportFormatter.textCell("bag-01"))
    }

    @Test
    fun `commas quotes and line breaks are quoted`() {
        assertEquals("\"a,b\"", CsvReportFormatter.textCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvReportFormatter.textCell("say \"hi\""))
        assertEquals("\"a\r\nb\"", CsvReportFormatter.textCell("a\r\nb"))
        assertEquals("\"a\rb\"", CsvReportFormatter.textCell("a\rb"))
        assertEquals("\"a\nb\"", CsvReportFormatter.textCell("a\nb"))
    }

    @Test
    fun `formula prefixes are neutralised`() {
        assertEquals("'=1+1", CsvReportFormatter.textCell("=1+1"))
        assertEquals("'+1", CsvReportFormatter.textCell("+1"))
        assertEquals("'-1", CsvReportFormatter.textCell("-1"))
        assertEquals("'@SUM(A1)", CsvReportFormatter.textCell("@SUM(A1)"))
        assertEquals("'\tx", CsvReportFormatter.textCell("\tx"))
        assertEquals("\"'\rx\"", CsvReportFormatter.textCell("\rx"))
        assertEquals("\"'=A1,B1\"", CsvReportFormatter.textCell("=A1,B1"))
    }

    @Test
    fun `report starts with BOM uses CRLF and root locale decimals`() {
        Locale.setDefault(Locale.GERMANY)
        val config = IncrementConfig(prefix = "bag-")
        val stack = ImageStack(
            id = "s",
            name = "Shelf, A",
            createdAt = 0L,
            images = listOf(StackImage("i1", "s", "/x.jpg", 0, 100, 100, "Front")),
            tags = listOf(
                TagItem("t1", "i1", "s", "=1+1", 1, 0.25f, 0.5f, TagStyle(), config, true, 1L)
            ),
            incrementConfig = config,
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 2
        )
        val csv = CsvReportFormatter.format(stack)
        assertEquals(0xFEFF, csv[0].code)
        val lines = csv.removePrefix(CsvReportFormatter.BOM).split("\r\n")
        assertEquals(CsvReportFormatter.HEADER.joinToString(","), lines[0])
        assertEquals("\"Shelf, A\",1,Front,'=1+1,1,0.2500,0.5000,PILL_BADGE,true", lines[1])
        assertEquals("", lines[2])
    }

    @Test
    fun `tags with equal sequence numbers are ordered by placement order not createdAt`() {
        val config = IncrementConfig(prefix = "bag-")
        fun tag(id: String, createdAt: Long, placementOrder: Long) = TagItem(
            id = id,
            imageId = "i1",
            stackId = "s",
            label = id,
            sequenceNumber = 1,
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = config,
            isCustomLabel = true,
            createdAt = createdAt,
            placementOrder = placementOrder
        )
        val stack = ImageStack(
            id = "s",
            name = "S",
            createdAt = 0L,
            images = listOf(StackImage("i1", "s", "/x.jpg", 0, 100, 100, "Front")),
            tags = listOf(
                tag("second", createdAt = 1L, placementOrder = 2L),
                tag("first", createdAt = 2L, placementOrder = 1L)
            ),
            incrementConfig = config,
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 2
        )
        val labels = CsvReportFormatter.format(stack)
            .removePrefix(CsvReportFormatter.BOM)
            .split("\r\n")
            .drop(1)
            .filter { it.isNotEmpty() }
            .map { it.split(",")[3] }
        assertEquals(listOf("first", "second"), labels)
    }
}
