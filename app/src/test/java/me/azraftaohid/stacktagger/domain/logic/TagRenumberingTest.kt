package me.azraftaohid.stacktagger.domain.logic

import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagRenumberingTest {
    private val step1 =
        IncrementConfig(
            prefix = "",
            startValue = 1,
            stepValue = 1,
            strategy = IncrementStrategy.NUMERIC_PLAIN
        )
    private val step5 = step1.copy(stepValue = 5)

    private fun tag(
        id: String,
        seq: Int,
        config: IncrementConfig = step1,
        imageId: String = "img",
        custom: Boolean = false
    ) = TagItem(
        id = id,
        imageId = imageId,
        stackId = "s",
        label = if (custom) "CUSTOM-$id" else SequenceFormatter.format(seq, config),
        sequenceNumber = seq,
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        style = TagStyle(),
        incrementConfigSnapshot = config,
        isCustomLabel = custom,
        createdAt = 0L
    )

    private fun applied(
        ordered: List<TagItem>,
        result: TagRenumbering.Result,
        removed: Set<String>
    ): List<Int> {
        val byId = result.updatedTags.associateBy { it.id }
        return ordered.filter { it.id !in removed }.map { (byId[it.id] ?: it).sequenceNumber }
    }

    @Test
    fun `mixed step delete shifts by the deleted tag's step`() {
        val ordered = listOf(
            tag("a", 1),
            tag("b", 2),
            tag("c", 3),
            tag("d", 4, step5),
            tag("e", 9, step5)
        )
        val result = TagRenumbering.renumberAfterRemoval(ordered, setOf("c"), 14, step5)
        assertEquals(listOf(1, 2, 3, 8), applied(ordered, result, setOf("c")))
        assertEquals(13, result.newCounterValue)
        assertEquals(listOf("3", "8"), result.updatedTags.map { it.label })
    }

    @Test
    fun `custom labels keep their text but their sequence number shifts`() {
        val ordered = listOf(tag("a", 1), tag("b", 2, custom = true), tag("c", 3))
        val result = TagRenumbering.renumberAfterRemoval(ordered, setOf("a"), 4, step1)
        val b = result.updatedTags.single { it.id == "b" }
        assertEquals(1, b.sequenceNumber)
        assertEquals("CUSTOM-b", b.label)
        assertEquals("2", result.updatedTags.single { it.id == "c" }.label)
        assertEquals(3, result.newCounterValue)
    }

    @Test
    fun `counter never goes below start value`() {
        val config = step1.copy(startValue = 10)
        val ordered = listOf(tag("a", 10, config))
        val result = TagRenumbering.renumberAfterRemoval(ordered, setOf("a"), 10, config)
        assertEquals(10, result.newCounterValue)
        assertTrue(result.updatedTags.isEmpty())
    }

    @Test
    fun `alphabetic floor applies even when start value is zero`() {
        val alpha =
            IncrementConfig(
                prefix = "",
                startValue = 0,
                stepValue = 1,
                strategy = IncrementStrategy.ALPHABETIC_UPPER
            )
        val ordered = listOf(tag("a", 1, alpha))
        val result = TagRenumbering.renumberAfterRemoval(ordered, setOf("a"), 1, alpha)
        assertEquals(1, result.newCounterValue)
    }

    @Test
    fun `deleting the newest tag only rewinds the counter`() {
        val ordered = listOf(tag("a", 1), tag("b", 2))
        val result = TagRenumbering.renumberAfterRemoval(ordered, setOf("b"), 3, step1)
        assertTrue(result.updatedTags.isEmpty())
        assertEquals(2, result.newCounterValue)
    }

    @Test
    fun `removing an earlier image's tags renumbers the later image`() {
        val ordered = listOf(
            tag("a1", 1, imageId = "A"),
            tag("a2", 2, imageId = "A"),
            tag("b1", 3, imageId = "B"),
            tag("b2", 4, imageId = "B")
        )
        val removed = setOf("a1", "a2")
        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 5, step1)
        assertEquals(listOf(1, 2), applied(ordered, result, removed))
        assertEquals(3, result.newCounterValue)
    }

    @Test
    fun `multi removal equals deleting one by one newest first`() {
        val ordered = listOf(
            tag("a", 1),
            tag("x", 2, imageId = "X"),
            tag("b", 3),
            tag("y", 4, step5, imageId = "X"),
            tag("c", 9, step5)
        )
        val removed = setOf("x", "y")
        val together = TagRenumbering.renumberAfterRemoval(ordered, removed, 14, step5)

        var tags = ordered
        var counter = 14
        for (id in listOf("y", "x")) {
            val r = TagRenumbering.renumberAfterRemoval(tags, setOf(id), counter, step5)
            val byId = r.updatedTags.associateBy { it.id }
            tags = tags.filter { it.id != id }.map { byId[it.id] ?: it }
            counter = r.newCounterValue
        }
        assertEquals(tags.map { it.sequenceNumber }, applied(ordered, together, removed))
        assertEquals(counter, together.newCounterValue)
        assertEquals(listOf(1, 2, 3), tags.map { it.sequenceNumber })
        assertEquals(8, counter)
    }
}
