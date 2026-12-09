package me.azraftaohid.stacktagger.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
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
}
