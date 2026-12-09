package me.azraftaohid.stacktagger

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.data.ImageStackEntity
import me.azraftaohid.stacktagger.data.StackDatabase
import me.azraftaohid.stacktagger.data.StackImageEntity
import me.azraftaohid.stacktagger.data.TagItemEntity
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("StackTagger", appName)
    }

    @Test
    fun `cross image sequence counter and renumbering preserve custom labels`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.stackDao()

        val config = IncrementConfig(prefix = "bag-", startValue = 1, stepValue = 1)
        val style = TagStyle(shapeStyle = TagShapeStyle.PILL_BADGE)

        dao.insertStack(
            ImageStackEntity(
                id = "s1",
                name = "Test Stack",
                createdAt = 100L,
                incrementConfig = config,
                currentDefaultStyle = style,
                currentCounterValue = 1,
                retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
            )
        )
        dao.insertImages(
            listOf(
                StackImageEntity("img1", "s1", "/tmp/1.jpg", 0, 1000, 800, "Angle 1"),
                StackImageEntity("img2", "s1", "/tmp/2.jpg", 1, 1000, 800, "Angle 2")
            )
        )

        dao.placeTagAndIncrement(
            TagItemEntity("t1", "img1", "s1", "bag-01", 1, 0.2f, 0.3f, style, config, false, 101L),
            nextCounterValue = 2
        )
        dao.placeTagAndIncrement(
            TagItemEntity("t2", "img2", "s1", "bag-02", 2, 0.4f, 0.5f, style, config, false, 102L),
            nextCounterValue = 3
        )
        dao.placeTagAndIncrement(
            TagItemEntity(
                "t3",
                "img2",
                "s1",
                "FRAGILE-VIP",
                3,
                0.6f,
                0.7f,
                style,
                config,
                true,
                103L
            ),
            nextCounterValue = 4
        )

        dao.deleteTagWithOptionalRenumber("s1", "t1", renumberSubsequent = true)

        val updated = dao.getStackWithDetails("s1")!!.toDomainModel()
        assertEquals(3, updated.currentCounterValue)
        assertEquals(2, updated.tags.size)
        assertEquals("bag-01", updated.tags[0].label)
        assertEquals("FRAGILE-VIP", updated.tags[1].label)

        db.close()
    }

    @Test
    fun `selective sequence format variation update modifies only checked variations`() =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val dao = db.stackDao()

            val bagConfig = IncrementConfig(
                prefix = "bag-",
                suffix = "",
                strategy = IncrementStrategy.NUMERIC_PADDED_2
            )
            val boxConfig = IncrementConfig(
                prefix = "box-",
                suffix = "",
                strategy = IncrementStrategy.ALPHABETIC_UPPER
            )
            val style = TagStyle()

            dao.insertStack(
                ImageStackEntity(
                    id = "s2",
                    name = "Multi Variation Stack",
                    createdAt = 100L,
                    incrementConfig = boxConfig,
                    currentDefaultStyle = style,
                    currentCounterValue = 3,
                    retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
                )
            )
            dao.insertImages(
                listOf(StackImageEntity("img1", "s2", "/tmp/1.jpg", 0, 1000, 800, "Angle 1"))
            )

            dao.insertTag(
                TagItemEntity(
                    "t1",
                    "img1",
                    "s2",
                    "bag-01",
                    1,
                    0.1f,
                    0.1f,
                    style,
                    bagConfig,
                    false,
                    101L
                )
            )
            dao.insertTag(
                TagItemEntity(
                    "t2",
                    "img1",
                    "s2",
                    "box-B",
                    2,
                    0.2f,
                    0.2f,
                    style,
                    boxConfig,
                    false,
                    102L
                )
            )

            val newConfig = IncrementConfig(
                prefix = "item_",
                suffix = "#x",
                strategy = IncrementStrategy.NUMERIC_PADDED_3
            )
            val bagVariation = SequenceFormatVariation(
                "bag-",
                "",
                IncrementStrategy.NUMERIC_PADDED_2
            )

            // Only check bagVariation; leave boxVariation unchecked
            val updatedCount = dao.applySequenceChanges(
                stackId = "s2",
                newConfig = newConfig,
                newCounterValue = 3,
                selectedVariationsToUpdate = setOf(bagVariation),
                newPreference = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
            )

            assertEquals(1, updatedCount)
            val domain = dao.getStackWithDetails("s2")!!.toDomainModel()
            assertEquals("item_001#x", domain.tags[0].label)
            assertEquals("box-B", domain.tags[1].label)
            assertEquals(
                RetroactiveStylePreference.APPLY_TO_ALL_EXISTING,
                domain.retroactiveSequencePreference
            )

            db.close()
        }
}
