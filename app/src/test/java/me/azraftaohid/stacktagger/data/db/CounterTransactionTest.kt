package me.azraftaohid.stacktagger.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CounterTransactionTest {
    private lateinit var db: StackDatabase
    private lateinit var dao: StackDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java).build()
        dao = db.stackDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun createStack(
        id: String = "s",
        config: IncrementConfig = IncrementConfig(prefix = "bag-"),
        counter: Int = config.startValue,
        images: List<String> = listOf("a", "b")
    ) {
        dao.insertStackWithImagesAndTags(
            ImageStackEntity(
                id = id,
                name = id,
                createdAt = 0L,
                incrementConfig = config,
                currentDefaultStyle = TagStyle(),
                currentCounterValue = counter,
                retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
            ),
            images.mapIndexed { index, imageId ->
                StackImageEntity(imageId, id, "stacks/$id/$imageId.jpg", index, 10, 10, imageId)
            }
        )
    }

    private suspend fun counter(stackId: String = "s") = dao.getStack(stackId)!!.currentCounterValue

    @Test
    fun `two sequential placements get consecutive numbers without any ui snapshot`() =
        runBlocking {
            createStack()
            val first = dao.placeTag("s", "a", 0.1f, 0.1f, now = 1L)!!
            val second = dao.placeTag("s", "b", 0.2f, 0.2f, now = 2L)!!
            assertEquals(1, first.sequenceNumber)
            assertEquals("bag-01", first.label)
            assertEquals(2, second.sequenceNumber)
            assertEquals("bag-02", second.label)
            assertEquals(3, counter())
        }

    @Test
    fun `concurrent placements never share a number`() = runBlocking {
        createStack()
        val tags = (1..10).map { i ->
            async(Dispatchers.Default) { dao.placeTag("s", "a", 0.5f, 0.5f, now = i.toLong()) }
        }.awaitAll().map { it!! }
        assertEquals((1..10).toList(), tags.map { it.sequenceNumber }.sorted())
        assertEquals((1L..10L).toList(), tags.map { it.placementOrder }.sorted())
        assertEquals(11, counter())
    }

    @Test
    fun `placement clamps coordinates and uses the stack default style`() = runBlocking {
        createStack()
        val tag = dao.placeTag("s", "a", -1f, 2f, now = 1L)!!
        assertEquals(0f, tag.normalizedX, 0f)
        assertEquals(1f, tag.normalizedY, 0f)
        assertNull(dao.placeTag("missing", "a", 0.5f, 0.5f, now = 1L))
    }

    @Test
    fun `undo removes the last placed tag by placement order and rewinds the counter`() =
        runBlocking {
            createStack()
            dao.placeTag("s", "a", 0.1f, 0.1f, now = 300L)
            val last = dao.placeTag("s", "b", 0.2f, 0.2f, now = 100L)!!
            val undone = dao.undoLastTag("s")!!
            assertEquals(last.id, undone.id)
            assertEquals("b", undone.imageId)
            assertEquals(2, counter())
            dao.undoLastTag("s")
            assertEquals(1, counter())
            assertNull(dao.undoLastTag("s"))
            assertEquals(1, counter())
        }

    @Test
    fun `subsequent tags for renumbering follow placement order not createdAt`() = runBlocking {
        createStack()
        val first = dao.placeTag("s", "a", 0.1f, 0.1f, now = 900L)!!
        dao.placeTag("s", "a", 0.2f, 0.2f, now = 100L)
        dao.deleteTag("s", first.id, renumberSubsequent = true)
        val remaining = dao.getTagsForStackOrdered("s").single()
        assertEquals(1, remaining.sequenceNumber)
        assertEquals("bag-01", remaining.label)
        assertEquals(2, counter())
    }

    @Test
    fun `clear deletes every tag of only that stack in one transaction`() = runBlocking {
        createStack("s")
        createStack("t", images = listOf("c"))
        repeat(3) { dao.placeTag("s", "a", 0.5f, 0.5f, now = it.toLong()) }
        dao.placeTag("t", "c", 0.5f, 0.5f, now = 1L)

        dao.clearAllTags("s", resetCounterToStart = false)
        assertTrue(dao.getTagsForStackOrdered("s").isEmpty())
        assertEquals(4, counter("s"))
        assertEquals(1, dao.getTagsForStackOrdered("t").size)

        dao.placeTag("s", "a", 0.5f, 0.5f, now = 9L)
        dao.clearAllTags("s", resetCounterToStart = true)
        assertTrue(dao.getTagsForStackOrdered("s").isEmpty())
        assertEquals(1, counter("s"))
    }

    @Test
    fun `mixed step renumber shifts by the deleted tag's step`() = runBlocking {
        val step1 = IncrementConfig(prefix = "", startValue = 1, stepValue = 1)
        createStack(config = step1)
        val tags = mutableListOf<TagItemEntity>()
        repeat(3) { tags += dao.placeTag("s", "a", 0.5f, 0.5f, now = it.toLong())!! }
        dao.applySequenceChanges("s", step1.copy(stepValue = 5), 4, emptySet(), null)
        repeat(2) { tags += dao.placeTag("s", "b", 0.5f, 0.5f, now = 10L + it)!! }
        assertEquals(listOf(1, 2, 3, 4, 9), tags.map { it.sequenceNumber })
        assertEquals(14, counter())

        dao.deleteTag("s", tags[2].id, renumberSubsequent = true)
        assertEquals(
            listOf(1, 2, 3, 8),
            dao.getTagsForStackOrdered("s").map { it.sequenceNumber }
        )
        assertEquals(13, counter())
    }

    @Test
    fun `delete without renumber keeps labels and counter`() = runBlocking {
        createStack()
        val first = dao.placeTag("s", "a", 0.5f, 0.5f, now = 1L)!!
        dao.placeTag("s", "a", 0.5f, 0.5f, now = 2L)
        dao.deleteTag("s", first.id, renumberSubsequent = false)
        assertEquals(listOf(2), dao.getTagsForStackOrdered("s").map { it.sequenceNumber })
        assertEquals(3, counter())
    }

    @Test
    fun `adjust by step moves by whole steps and repeated presses accumulate`() = runBlocking {
        createStack(config = IncrementConfig(stepValue = 3), counter = 1)
        repeat(5) { dao.adjustCounterByStep("s", 1) }
        assertEquals(16, counter())
        dao.adjustCounterByStep("s", -2)
        assertEquals(10, counter())
        dao.adjustCounterByStep("s", -100)
        assertEquals(0, counter())
    }

    @Test
    fun `alphabetic counters never go below one`() = runBlocking {
        val alpha =
            IncrementConfig(
                prefix = "",
                startValue = 1,
                strategy = IncrementStrategy.ALPHABETIC_UPPER
            )
        createStack(config = alpha)
        dao.adjustCounterByStep("s", -5)
        assertEquals(1, counter())
        dao.setCounter("s", 0)
        assertEquals(1, counter())
        dao.applySequenceChanges("s", alpha, 0, emptySet(), null)
        assertEquals(1, counter())
        assertEquals("A", dao.placeTag("s", "a", 0.5f, 0.5f, now = 1L)!!.label)
        dao.setCounter("s", 3)
        assertEquals(3, counter())
    }

    @Test
    fun `numeric set counter clamps negatives to zero`() = runBlocking {
        createStack()
        dao.setCounter("s", -7)
        assertEquals(0, counter())
        dao.setCounter("s", 42)
        assertEquals(42, counter())
    }

    @Test
    fun `placing on an unknown image returns null and writes nothing`() = runBlocking {
        createStack()
        val result = dao.placeTag("s", "missing", 0.5f, 0.5f, now = 1L)
        assertNull(result)
        assertTrue(dao.getTagsForStackOrdered("s").isEmpty())
        assertEquals(1, counter())
    }

    @Test
    fun `placing on another stack's image returns null and writes nothing`() = runBlocking {
        createStack("s", images = listOf("a"))
        createStack("t", images = listOf("c"))
        val result = dao.placeTag("s", "c", 0.5f, 0.5f, now = 1L)
        assertNull(result)
        assertTrue(dao.getTagsForStackOrdered("s").isEmpty())
        assertTrue(dao.getTagsForStackOrdered("t").isEmpty())
        assertEquals(1, counter("s"))
        assertEquals(1, counter("t"))
    }

    @Test
    fun `renumber across photos keeps custom labels but shifts their sequence`() = runBlocking {
        createStack(config = IncrementConfig(prefix = "bag-", startValue = 1, stepValue = 1))
        val first = dao.placeTag("s", "a", 0.2f, 0.3f, now = 1L)!!
        dao.placeTag("s", "b", 0.4f, 0.5f, now = 2L)
        val third = dao.placeTag("s", "b", 0.6f, 0.7f, now = 3L)!!
        dao.updateTagLabel(third.id, "FRAGILE-VIP")

        dao.deleteTag("s", first.id, renumberSubsequent = true)

        val tags = dao.getTagsForStackOrdered("s")
        assertEquals(listOf("bag-01", "FRAGILE-VIP"), tags.map { it.label })
        assertEquals(listOf(1, 2), tags.map { it.sequenceNumber })
        assertEquals(3, counter())
    }

    /** Photo a gets 1..6, then the counter is rewound to 5 and photo b gets 5..10; counter 11. */
    private suspend fun seedOverlap(): Pair<List<TagItemEntity>, List<TagItemEntity>> {
        createStack()
        val onA = (1..6).map { dao.placeTag("s", "a", 0.5f, 0.5f, now = it.toLong())!! }
        dao.setCounter("s", 5)
        val onB = (1..6).map { dao.placeTag("s", "b", 0.5f, 0.5f, now = 10L + it)!! }
        assertEquals((5..10).toList(), onB.map { it.sequenceNumber })
        assertEquals(11, counter())
        return onA to onB
    }

    private suspend fun numbersOn(imageId: String) =
        dao.getTagsForStackOrdered("s").filter { it.imageId == imageId }.map { it.sequenceNumber }

    @Test
    fun `deleting one tag whose number another photo keeps renumbers nothing`() = runBlocking {
        val (onA, _) = seedOverlap()

        val deleted = dao.deleteTag("s", onA.last().id, renumberSubsequent = true)

        assertEquals(1, deleted)
        assertEquals((1..5).toList(), numbersOn("a"))
        assertEquals((5..10).toList(), numbersOn("b"))
        assertEquals(11, counter())
    }

    @Test
    fun `deleting all matching tags vacates the number and shifts higher tags`() = runBlocking {
        val (onA, _) = seedOverlap()

        val deleted = dao.deleteTag(
            "s",
            onA.last().id,
            renumberSubsequent = true,
            deleteAllMatching = true
        )

        assertEquals(2, deleted)
        assertEquals((1..5).toList(), numbersOn("a"))
        assertEquals(listOf(5, 6, 7, 8, 9), numbersOn("b"))
        assertEquals(
            listOf("bag-05", "bag-06", "bag-07", "bag-08", "bag-09"),
            dao.getTagsForStackOrdered("s").filter { it.imageId == "b" }.map { it.label }
        )
        assertEquals(10, counter())
    }

    @Test
    fun `deleting all matching tags without renumber leaves the rest and the counter`() =
        runBlocking {
            val (onA, _) = seedOverlap()

            val deleted = dao.deleteTag(
                "s",
                onA.last().id,
                renumberSubsequent = false,
                deleteAllMatching = true
            )

            assertEquals(2, deleted)
            assertEquals((1..5).toList(), numbersOn("a"))
            assertEquals(listOf(5, 7, 8, 9, 10), numbersOn("b"))
            assertEquals(11, counter())
        }

    @Test
    fun `deleting all matching for a custom label deletes only that tag`() = runBlocking {
        val bag = IncrementConfig(prefix = "bag-")
        createStack(config = bag, counter = 7)
        dao.insertTag(storedTag("t5", 5, bag))
        dao.insertTag(storedTag("tc", 5, bag, imageId = "b", customLabel = "FRAGILE"))
        dao.insertTag(storedTag("t6", 6, bag, imageId = "b"))

        val deleted = dao.deleteTag(
            "s",
            "tc",
            renumberSubsequent = true,
            deleteAllMatching = true
        )

        assertEquals(1, deleted)
        assertEquals(
            listOf("bag-05" to 5, "bag-06" to 6),
            dao.getTagsForStackOrdered("s").map { it.label to it.sequenceNumber }
        )
        assertEquals(7, counter())
    }

    @Test
    fun `deleting all matching stays inside one format variation`() = runBlocking {
        val bag = IncrementConfig(prefix = "bag-")
        val box = IncrementConfig(prefix = "box-")
        createStack(config = bag, counter = 4)
        dao.insertTag(storedTag("bag2a", 2, bag))
        dao.insertTag(storedTag("box2a", 2, box))
        dao.insertTag(storedTag("bag2b", 2, bag, imageId = "b"))
        dao.insertTag(storedTag("bag3b", 3, bag, imageId = "b"))
        dao.insertTag(storedTag("box3b", 3, box, imageId = "b"))

        val deleted = dao.deleteTag(
            "s",
            "bag2a",
            renumberSubsequent = true,
            deleteAllMatching = true
        )

        assertEquals(2, deleted)
        assertEquals(
            listOf("box-02", "bag-02", "box-03"),
            dao.getTagsForStackOrdered("s").map { it.label }
        )
        assertEquals(3, counter())
    }

    @Test
    fun `deleting an unknown tag deletes nothing and returns zero`() = runBlocking {
        createStack()
        dao.placeTag("s", "a", 0.5f, 0.5f, now = 1L)
        assertEquals(0, dao.deleteTag("s", "missing", renumberSubsequent = true))
        assertEquals(0, dao.deleteTag("missing", "missing", renumberSubsequent = true))
        assertEquals(1, dao.getTagsForStackOrdered("s").size)
        assertEquals(2, counter())
    }

    @Test
    fun `undo follows placement order after the counter was rewound`() = runBlocking {
        val (onA, onB) = seedOverlap()

        val undone = dao.undoLastTag("s")!!
        assertEquals(onB.last().id, undone.id)
        assertEquals(10, counter())

        repeat(5) { dao.undoLastTag("s") }
        assertEquals(5, counter())
        assertEquals(onA.last().id, dao.undoLastTag("s")!!.id)
        assertEquals(6, counter())
    }

    @Test
    fun `sequence change relabels only the selected format variations`() = runBlocking {
        val bag = IncrementConfig(prefix = "bag-", strategy = IncrementStrategy.NUMERIC_PADDED_2)
        val box = IncrementConfig(prefix = "box-", strategy = IncrementStrategy.ALPHABETIC_UPPER)
        createStack(config = box, counter = 3, images = listOf("a"))
        dao.insertTag(storedTag("t1", 1, bag))
        dao.insertTag(storedTag("t2", 2, box))

        val newConfig = IncrementConfig(
            prefix = "item_",
            suffix = "#x",
            strategy = IncrementStrategy.NUMERIC_PADDED_3
        )
        val updated = dao.applySequenceChanges(
            stackId = "s",
            newConfig = newConfig,
            newCounterValue = 3,
            selectedVariationsToUpdate = setOf(
                SequenceFormatVariation("bag-", "", IncrementStrategy.NUMERIC_PADDED_2)
            ),
            newPreference = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
        )

        assertEquals(1, updated)
        assertEquals(
            listOf("item_001#x", "box-B"),
            dao.getTagsForStackOrdered("s").map { it.label }
        )
        assertEquals(
            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING,
            dao.getStack("s")!!.retroactiveSequencePreference
        )
    }

    private fun storedTag(
        id: String,
        sequence: Int,
        config: IncrementConfig,
        imageId: String = "a",
        customLabel: String? = null
    ) = TagItemEntity(
        id = id,
        imageId = imageId,
        stackId = "s",
        label = customLabel ?: SequenceFormatter.format(sequence, config),
        sequenceNumber = sequence,
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        style = TagStyle(),
        incrementConfigSnapshot = config,
        isCustomLabel = customLabel != null,
        createdAt = nextOrder,
        placementOrder = nextOrder++
    )

    /** Stored tags are placed in insertion order. */
    private var nextOrder = 1L
}
