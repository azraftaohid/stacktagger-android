package me.azraftaohid.stacktagger.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StackSchemaTest {
    private lateinit var db: StackDatabase
    private lateinit var dao: StackDao
    private val config = IncrementConfig(prefix = "bag-")
    private val style = TagStyle()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.stackDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun stack(id: String, createdAt: Long) = ImageStackEntity(
        id = id,
        name = "Stack $id",
        createdAt = createdAt,
        incrementConfig = config,
        currentDefaultStyle = style,
        currentCounterValue = 1,
        retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
    )

    private fun image(id: String, stackId: String, order: Int) = StackImageEntity(
        id = id,
        stackId = stackId,
        relativePath = "stacks/$stackId/$id.jpg",
        displayOrder = order,
        intrinsicWidth = 100,
        intrinsicHeight = 100,
        title = "Photo $order"
    )

    private fun tag(id: String, imageId: String, stackId: String, seq: Int, createdAt: Long) =
        TagItemEntity(
            id = id,
            imageId = imageId,
            stackId = stackId,
            label = "bag-$seq",
            sequenceNumber = seq,
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = style,
            incrementConfigSnapshot = config,
            isCustomLabel = false,
            createdAt = createdAt,
            placementOrder = 0L
        )

    @Test
    fun `mapper resolves relative paths and database stores them unchanged`() = runBlocking {
        dao.insertStackWithImagesAndTags(stack("s", 1L), listOf(image("a", "s", 0)))
        val details = dao.getStackWithDetails("s")!!
        assertEquals("stacks/s/a.jpg", details.images.single().relativePath)
        val domain = details.toDomain { "/data/files/$it" }
        assertEquals("/data/files/stacks/s/a.jpg", domain.images.single().localPath)
    }

    @Test
    fun `placement order is assigned per stack and orders tags regardless of createdAt`() =
        runBlocking {
            dao.insertStackWithImagesAndTags(stack("s", 1L), listOf(image("a", "s", 0)))
            dao.insertStackWithImagesAndTags(stack("t", 2L), listOf(image("b", "t", 0)))
            dao.placeTagAndIncrement(tag("t1", "a", "s", 1, createdAt = 500L), 2)
            dao.placeTagAndIncrement(tag("t2", "a", "s", 2, createdAt = 100L), 3)
            dao.placeTagAndIncrement(tag("u1", "b", "t", 1, createdAt = 50L), 2)

            val s = dao.getStackWithDetails("s")!!
            assertEquals(
                mapOf("t1" to 1L, "t2" to 2L),
                s.tags.associate { it.id to it.placementOrder }
            )
            assertEquals(listOf("t1", "t2"), s.toDomain { it }.tags.map { it.id })
            assertEquals(1L, dao.getStackWithDetails("t")!!.tags.single().placementOrder)
        }

    @Test
    fun `summary rows aggregate counts and up to four covers in display order`() = runBlocking {
        val images = (5 downTo 0).map { image("i$it", "s", it) }
        dao.insertStackWithImagesAndTags(stack("s", 1L), images)
        dao.insertStackWithImagesAndTags(stack("e", 2L), emptyList())
        dao.placeTagAndIncrement(tag("t1", "i0", "s", 1, 1L), 2)
        dao.placeTagAndIncrement(tag("t2", "i3", "s", 2, 2L), 3)

        val rows = dao.observeStackSummaries().first()
        assertEquals(listOf("e", "s"), rows.map { it.id })
        val empty = rows[0].toDomain { it }
        assertEquals(0, empty.imageCount)
        assertTrue(empty.coverImagePaths.isEmpty())
        val full = rows[1].toDomain { "/f/$it" }
        assertEquals(6, full.imageCount)
        assertEquals(2, full.tagCount)
        assertEquals((0..3).map { "/f/stacks/s/i$it.jpg" }, full.coverImagePaths)
    }

    @Test(expected = SQLiteConstraintException::class)
    fun `inserting an existing stack id aborts instead of replacing`() = runBlocking {
        dao.insertStack(stack("s", 1L))
        dao.insertStack(stack("s", 2L))
    }
}
