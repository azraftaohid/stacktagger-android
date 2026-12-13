package me.azraftaohid.stacktagger.domain.logic

import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    /** Tags [numbers] on [imageId], placed in list order (lists are always in placement order). */
    private fun photo(imageId: String, numbers: List<Int>, config: IncrementConfig = step1) =
        numbers.mapIndexed { i, n -> tag("$imageId:$n#$i", n, config, imageId) }

    private fun ids(tags: List<TagItem>) = tags.map { it.id }.toSet()

    private fun numbersOn(
        imageId: String,
        ordered: List<TagItem>,
        result: TagRenumbering.Result,
        removed: Set<String>
    ): List<Int> {
        val byId = result.updatedTags.associateBy { it.id }
        return ordered.filter { it.id !in removed && it.imageId == imageId }
            .map { (byId[it.id] ?: it).sequenceNumber }
    }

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

    // Overlap scenarios: photo A has 1..6, photo B reuses some of those numbers.

    @Test
    fun `removing a photo whose numbers the next photo reuses renumbers only vacated slots`() {
        val a = photo("A", (1..6).toList())
        val b = photo("B", (4..9).toList())
        val ordered = a + b
        val result = TagRenumbering.renumberAfterRemoval(ordered, ids(a), 10, step1)
        assertEquals((1..6).toList(), numbersOn("B", ordered, result, ids(a)))
        assertEquals((1..6).map { it.toString() }, result.updatedTags.map { it.label })
        assertEquals(7, result.newCounterValue)
        assertTrue(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, ids(a)))
    }

    @Test
    fun `deleting one tag whose number another photo keeps changes nothing`() {
        val a = photo("A", (1..6).toList())
        val b = photo("B", (5..10).toList())
        val ordered = a + b
        val removed = setOf(a.last().id)
        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 11, step1)
        assertTrue(result.updatedTags.isEmpty())
        assertEquals((5..10).toList(), numbersOn("B", ordered, result, removed))
        assertEquals(11, result.newCounterValue)
        assertFalse(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, removed))
    }

    @Test
    fun `deleting every instance of a number shifts only tags above it`() {
        val a = photo("A", (1..6).toList())
        val b = photo("B", (5..10).toList())
        val ordered = a + b
        val removed = TagRenumbering.matchingTags(ordered, a.last()).map { it.id }.toSet()
        assertEquals(setOf(a.last().id, b[1].id), removed)

        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 11, step1)

        assertEquals((1..5).toList(), numbersOn("A", ordered, result, removed))
        assertEquals(listOf(5, 6, 7, 8, 9), numbersOn("B", ordered, result, removed))
        assertEquals(10, result.newCounterValue)
        assertTrue(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, removed))
    }

    @Test
    fun `a number placed last but lower than others shifts by sequence not placement`() {
        val ordered = listOf(
            tag("t4", 4),
            tag("t5", 5),
            tag("t6", 6),
            tag("t2", 2)
        )
        val removed = setOf("t2")
        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 3, step1)
        assertEquals(listOf(3, 4, 5), applied(ordered, result, removed))
        assertTrue(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, removed))
    }

    @Test
    fun `duplicates on the removed photo count as one vacated slot`() {
        val a = photo("A", listOf(1, 2, 2, 3))
        val b = photo("B", listOf(4, 5))
        val ordered = a + b
        val result = TagRenumbering.renumberAfterRemoval(ordered, ids(a), 6, step1)
        assertEquals(listOf(1, 2), numbersOn("B", ordered, result, ids(a)))
        assertEquals(3, result.newCounterValue)
    }

    @Test
    fun `format variations renumber and match independently`() {
        val bag = IncrementConfig(prefix = "bag-", strategy = IncrementStrategy.NUMERIC_PADDED_2)
        val box = bag.copy(prefix = "box-")
        val bags = photo("bag", listOf(1, 2, 3), bag)
        val boxes = photo("box", listOf(1, 2, 3), box)
        val ordered = bags + boxes
        assertEquals(listOf(bags[1]), TagRenumbering.matchingTags(ordered, bags[1]))

        val removed = setOf(bags[1].id)
        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 4, bag)

        assertEquals(listOf("bag-02"), result.updatedTags.map { it.label })
        assertEquals(bags[2].id, result.updatedTags.single().id)
        assertEquals(listOf(1, 2, 3), numbersOn("box", ordered, result, removed))
        assertEquals(3, result.newCounterValue)

        val boxResult = TagRenumbering.renumberAfterRemoval(ordered, removed, 4, box)
        assertEquals(4, boxResult.newCounterValue)
    }

    @Test
    fun `custom labels never match and never keep a number occupied`() {
        val bag = IncrementConfig(prefix = "bag-", strategy = IncrementStrategy.NUMERIC_PADDED_2)
        val ordered = listOf(
            tag("b5", 5, bag),
            tag("fragile", 5, bag, custom = true),
            tag("b6", 6, bag)
        )
        assertEquals(listOf(ordered[0]), TagRenumbering.matchingTags(ordered, ordered[0]))
        assertEquals(listOf(ordered[1]), TagRenumbering.matchingTags(ordered, ordered[1]))

        val deleteNumbered = TagRenumbering.renumberAfterRemoval(ordered, setOf("b5"), 7, bag)
        assertEquals(
            listOf(Triple("b6", 5, "bag-05")),
            deleteNumbered.updatedTags.map { Triple(it.id, it.sequenceNumber, it.label) }
        )
        assertTrue(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, setOf("b5")))
        assertEquals(6, deleteNumbered.newCounterValue)

        val deleteCustom = TagRenumbering.renumberAfterRemoval(ordered, setOf("fragile"), 7, bag)
        assertTrue(deleteCustom.updatedTags.isEmpty())
        assertEquals(7, deleteCustom.newCounterValue)
        assertFalse(TagRenumbering.hasRenumberableTagsAfterRemoval(ordered, setOf("fragile")))
    }

    @Test
    fun `a manually rewound counter is not moved by deleting a number above it`() {
        val ordered = (1..10).map { tag("t$it", it) }
        val removed = setOf("t8")
        val result = TagRenumbering.renumberAfterRemoval(ordered, removed, 4, step1)
        assertEquals((1..7).toList() + listOf(8, 9), applied(ordered, result, removed))
        assertEquals(4, result.newCounterValue)
    }

    @Test
    fun `renumber eligibility only when a vacated slot has a surviving tag above it`() {
        val a = photo("A", listOf(1, 2, 3))
        val dupB = photo("B", listOf(1, 2, 3))
        assertFalse(TagRenumbering.hasRenumberableTagsAfterRemoval(a + dupB, ids(a)))

        val tailB = photo("B", listOf(4, 5, 6))
        assertFalse(TagRenumbering.hasRenumberableTagsAfterRemoval(a + tailB, ids(tailB)))
        assertTrue(TagRenumbering.hasRenumberableTagsAfterRemoval(a + tailB, ids(a)))

        val topB = photo("B", listOf(3))
        val allThrees = TagRenumbering.matchingTags(a + topB, topB.single())
        assertEquals(2, allThrees.size)
        assertFalse(TagRenumbering.hasRenumberableTagsAfterRemoval(a + topB, ids(allThrees)))
    }
}
