package me.azraftaohid.stacktagger.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** §3.D2: removing a photo, with and without renumbering, and the file delete after commit. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomStackRepositoryTest {
    private lateinit var context: Context
    private lateinit var db: StackDatabase
    private lateinit var repository: RoomStackRepository
    private val config = IncrementConfig(prefix = "bag-", startValue = 1, stepValue = 1)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java).build()
        repository = RoomStackRepository(
            stackDao = db.stackDao(),
            fileStore = ImageFileStore(context, Dispatchers.Unconfined),
            settingsRepository = FakeSettingsRepository(),
            context = context
        )
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "stacks").deleteRecursively()
    }

    private fun photoFile(imageId: String) = File(context.filesDir, "stacks/$STACK/$imageId.jpg")

    /** Step 1: tags 1,2 on image A placed before 3,4 on image B; counter 5. */
    private fun seedStack() = runBlocking {
        listOf(IMAGE_A, IMAGE_B).forEach { id ->
            photoFile(id).apply { parentFile?.mkdirs() }.writeText("jpeg")
        }
        db.stackDao().insertStackWithImagesAndTags(
            ImageStackEntity(
                id = STACK,
                name = "Stack",
                createdAt = 0L,
                incrementConfig = config,
                currentDefaultStyle = TagStyle(),
                currentCounterValue = config.startValue,
                retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
            ),
            listOf(IMAGE_A, IMAGE_B).mapIndexed { index, id ->
                StackImageEntity(id, STACK, "stacks/$STACK/$id.jpg", index, 10, 10, id)
            }
        )
        repeat(2) { repository.placeTag(STACK, IMAGE_A, 0.1f, 0.1f) }
        repeat(2) { repository.placeTag(STACK, IMAGE_B, 0.1f, 0.1f) }
        assertEquals(5, stack().currentCounterValue)
    }

    private fun stack(): ImageStack = runBlocking { repository.observeStack(STACK).first()!! }

    private fun numbersOn(imageId: String): List<Int> =
        stack().tagsForImage(imageId).map { it.sequenceNumber }

    @Test
    fun `removing the newest photo keeps the other photo's tags and the counter`() {
        seedStack()

        val removed = runBlocking { repository.removeImage(STACK, IMAGE_B, false) }

        assertTrue(removed)
        assertEquals(listOf(IMAGE_A), stack().images.map { it.id })
        assertEquals(listOf(1, 2), numbersOn(IMAGE_A))
        assertEquals(2, stack().tags.size)
        assertEquals(5, stack().currentCounterValue)
        assertFalse(photoFile(IMAGE_B).exists())
        assertTrue(photoFile(IMAGE_A).exists())
    }

    @Test
    fun `removing the older photo with renumber shifts later tags and the counter`() {
        seedStack()

        val removed = runBlocking { repository.removeImage(STACK, IMAGE_A, true) }

        assertTrue(removed)
        assertEquals(listOf(1, 2), numbersOn(IMAGE_B))
        assertEquals(
            listOf(SequenceFormatter.format(1, config), SequenceFormatter.format(2, config)),
            stack().tagsForImage(IMAGE_B).map { it.label }
        )
        assertEquals(3, stack().currentCounterValue)
        assertFalse(photoFile(IMAGE_A).exists())
    }

    @Test
    fun `removing the older photo keeping labels leaves gaps and the counter`() {
        seedStack()

        val removed = runBlocking { repository.removeImage(STACK, IMAGE_A, false) }

        assertTrue(removed)
        assertEquals(listOf(3, 4), numbersOn(IMAGE_B))
        assertEquals(5, stack().currentCounterValue)
        assertFalse(photoFile(IMAGE_A).exists())
    }

    @Test
    fun `the last photo of a stack cannot be removed and its file stays`() {
        seedStack()
        runBlocking { repository.removeImage(STACK, IMAGE_A, false) }

        val removed = runBlocking { repository.removeImage(STACK, IMAGE_B, true) }

        assertFalse(removed)
        assertEquals(listOf(IMAGE_B), stack().images.map { it.id })
        assertEquals(listOf(3, 4), numbersOn(IMAGE_B))
        assertEquals(5, stack().currentCounterValue)
        assertTrue(photoFile(IMAGE_B).exists())
    }

    @Test
    fun `an unknown photo is not removed`() {
        seedStack()

        val removed = runBlocking { repository.removeImage(STACK, "missing", true) }

        assertFalse(removed)
        assertEquals(2, stack().images.size)
        assertEquals(5, stack().currentCounterValue)
    }

    @Test
    fun `observed paths are resolved under filesDir and summaries count rows`() {
        seedStack()

        val image = stack().images.first()
        val summary = runBlocking { repository.observeStackSummaries().first().single() }

        assertEquals(photoFile(IMAGE_A).absolutePath, image.localPath)
        assertEquals(2, summary.imageCount)
        assertEquals(4, summary.tagCount)
        assertEquals(
            listOf(photoFile(IMAGE_A).absolutePath, photoFile(IMAGE_B).absolutePath),
            summary.coverImagePaths
        )
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = state

        override suspend fun update(transform: (AppSettings) -> AppSettings) {
            state.update(transform)
        }
    }

    private companion object {
        const val STACK = "s"
        const val IMAGE_A = "a"
        const val IMAGE_B = "b"
    }
}
