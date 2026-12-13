package me.azraftaohid.stacktagger.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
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
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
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
import org.robolectric.annotation.GraphicsMode

/**
 * §3.D2: removing a photo, with and without renumbering, and the file delete after commit; import
 * cleanup when the insert fails; targeted updates that leave the counter alone; and the sweep
 * of photo files orphaned by process death.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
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
            settingsRepository = FakeSettingsRepository()
        )
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "stacks").deleteRecursively()
        File(context.cacheDir, "sources").deleteRecursively()
    }

    private fun photoFile(imageId: String) = File(context.filesDir, "stacks/$STACK/$imageId.jpg")

    /** Step 1: tags 1,2 on image A placed before 3,4 on image B; counter 5. */
    private fun seedStack() {
        seedPhotos()
        runBlocking {
            repeat(2) { repository.placeTag(STACK, IMAGE_A, 0.1f, 0.1f) }
            repeat(2) { repository.placeTag(STACK, IMAGE_B, 0.1f, 0.1f) }
        }
        assertEquals(5, stack().currentCounterValue)
    }

    /** Images A and B with their files, no tags, counter at the start value. */
    private fun seedPhotos() = runBlocking {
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
    fun `removing a photo whose numbers another photo reuses renumbers only vacated slots`() {
        seedPhotos()
        runBlocking {
            repeat(6) { repository.placeTag(STACK, IMAGE_A, 0.1f, 0.1f) }
            repository.setCounter(STACK, 4)
            repeat(6) { repository.placeTag(STACK, IMAGE_B, 0.1f, 0.1f) }
        }
        assertEquals((1..6).toList(), numbersOn(IMAGE_A))
        assertEquals((4..9).toList(), numbersOn(IMAGE_B))
        assertEquals(10, stack().currentCounterValue)

        val removed = runBlocking { repository.removeImage(STACK, IMAGE_A, true) }

        assertTrue(removed)
        assertEquals((1..6).toList(), numbersOn(IMAGE_B))
        assertEquals(
            (1..6).map { SequenceFormatter.format(it, config) },
            stack().tagsForImage(IMAGE_B).map { it.label }
        )
        assertEquals(7, stack().currentCounterValue)
        assertFalse(photoFile(IMAGE_A).exists())
        assertTrue(photoFile(IMAGE_B).exists())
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

    private fun sourceJpeg(name: String): String {
        val file = File(context.cacheDir, "sources/$name").apply { parentFile?.mkdirs() }
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file).toString()
    }

    private fun stackFiles(): List<File> =
        File(context.filesDir, "stacks/$STACK").listFiles()?.toList().orEmpty()

    @Test
    fun `append whose insert fails because the stack is gone reports it and leaves no files`() {
        seedStack()
        val before = stackFiles().toSet()
        val uris = listOf(sourceJpeg("x.jpg"), sourceJpeg("y.jpg"))

        val failure = runCatching {
            runBlocking {
                repository.appendImages(STACK, uris) { current, total ->
                    // The stack is deleted elsewhere after the copies, before the insert.
                    if (current == total) {
                        db.openHelper.writableDatabase.execSQL(
                            "DELETE FROM image_stacks WHERE id = ?",
                            arrayOf(STACK)
                        )
                    }
                }
            }
        }.exceptionOrNull()

        assertTrue(failure is SQLiteConstraintException)
        assertEquals(before, stackFiles().toSet())
    }

    @Test
    fun `settings saves never overwrite the counter that placeTag advanced`() {
        seedStack()
        // A snapshot read before the last placement, as a modal settings dialog would hold.
        val stale = stack()
        runBlocking { repository.placeTag(STACK, IMAGE_A, 0.5f, 0.5f) }
        assertEquals(stale.currentCounterValue + 1, stack().currentCounterValue)

        runBlocking {
            repository.updateStackSettings(
                stackId = STACK,
                newName = "Renamed",
                retroactiveStylePreference = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING,
                retroactiveSequencePreference = RetroactiveStylePreference.APPLY_TO_NEW_ONLY
            )
        }

        val saved = stack()
        assertEquals(6, saved.currentCounterValue)
        assertEquals("Renamed", saved.name)
        assertEquals(
            RetroactiveStylePreference.APPLY_TO_ALL_EXISTING,
            saved.retroactiveStylePreference
        )
        assertEquals(
            RetroactiveStylePreference.APPLY_TO_NEW_ONLY,
            saved.retroactiveSequencePreference
        )
        assertEquals(stale.incrementConfig, saved.incrementConfig)
        assertEquals(stale.currentDefaultStyle, saved.currentDefaultStyle)

        runBlocking {
            repository.updateStackSettings(
                STACK,
                "  ",
                RetroactiveStylePreference.ASK_ALWAYS,
                RetroactiveStylePreference.ASK_ALWAYS
            )
        }
        assertEquals("Renamed", stack().name)
        assertEquals(6, stack().currentCounterValue)
    }

    @Test
    fun `moving and editing a tag write only those fields`() {
        seedStack()
        val original = stack().tags.first()
        val style = TagStyle(shapeStyle = TagShapeStyle.CIRCLE)

        runBlocking { repository.moveTag(original.id, 1.5f, 0.25f) }
        runBlocking { repository.editTag(original.id, "   ", style) }
        val restyled = stack().tags.first { it.id == original.id }
        runBlocking { repository.editTag(original.id, " FRAGILE ", style) }
        val edited = stack().tags.first { it.id == original.id }

        assertEquals(1f, restyled.normalizedX)
        assertEquals(0.25f, restyled.normalizedY)
        assertEquals(original.label, restyled.label)
        assertFalse(restyled.isCustomLabel)
        assertEquals(style, restyled.style)
        assertEquals("FRAGILE", edited.label)
        assertTrue(edited.isCustomLabel)
        assertEquals(original.sequenceNumber, edited.sequenceNumber)
        assertEquals(original.placementOrder, edited.placementOrder)
        assertEquals(original.incrementConfigSnapshot, edited.incrementConfigSnapshot)
        assertEquals(5, stack().currentCounterValue)
    }

    private fun writeFile(relativePath: String, modifiedAt: Long): File =
        File(context.filesDir, relativePath).apply {
            parentFile?.mkdirs()
            writeText("jpeg")
            setLastModified(modifiedAt)
        }

    @Test
    fun `pruning deletes old orphaned files and folders but keeps rows' files and new files`() {
        seedStack()
        val old = System.currentTimeMillis() - ONE_HOUR_MS
        val orphanInStack = writeFile("stacks/$STACK/img_orphan.jpg", old)
        val orphanStackFile = writeFile("stacks/ghost/img_1.jpg", old)
        val orphanStackDir = orphanStackFile.parentFile!!.apply { setLastModified(old) }
        val inFlight = writeFile("stacks/new-stack/img_2.jpg", System.currentTimeMillis())
        val inFlightInStack = writeFile("stacks/$STACK/img_new.jpg", System.currentTimeMillis())
        listOf(IMAGE_A, IMAGE_B).forEach { photoFile(it).setLastModified(old) }

        runBlocking { repository.pruneOrphanedFiles() }

        assertFalse(orphanInStack.exists())
        assertFalse(orphanStackFile.exists())
        assertFalse(orphanStackDir.exists())
        assertTrue(inFlight.exists())
        assertTrue(inFlightInStack.exists())
        assertTrue(photoFile(IMAGE_A).exists())
        assertTrue(photoFile(IMAGE_B).exists())
    }

    @Test
    fun `pruning runs once per process`() {
        seedStack()
        runBlocking { repository.pruneOrphanedFiles() }
        val orphan = writeFile(
            "stacks/ghost/img_1.jpg",
            System.currentTimeMillis() - ONE_HOUR_MS
        )

        runBlocking { repository.pruneOrphanedFiles() }

        assertTrue(orphan.exists())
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
        const val ONE_HOUR_MS = 3_600_000L
    }
}
