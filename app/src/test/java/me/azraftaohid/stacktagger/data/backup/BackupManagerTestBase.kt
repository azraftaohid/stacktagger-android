package me.azraftaohid.stacktagger.data.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDatabase
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.StackWithDetails
import me.azraftaohid.stacktagger.data.db.TagItemEntity
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.BackupSummary
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.IncrementStrategy
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.testing.FakeSettingsRepository
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real in-memory Room, real photo files and a fake settings store for [ZipAppBackupManager]. */
abstract class BackupManagerTestBase {
    protected lateinit var context: Context
    protected lateinit var db: StackDatabase
    protected lateinit var settings: FakeSettingsRepository
    protected lateinit var manager: ZipAppBackupManager
    protected lateinit var workDir: File

    /** What the photo store reports as free storage. */
    protected var freeBytes = Long.MAX_VALUE

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StackDatabase::class.java).build()
        settings = FakeSettingsRepository()
        manager = ZipAppBackupManager(
            context = context,
            stackDao = db.stackDao(),
            fileStore = ImageFileStore(
                context = context,
                ioDispatcher = Dispatchers.Unconfined,
                decodeImage = { source, listener -> ImageDecoder.decodeBitmap(source, listener) },
                decodeStream = { input, options ->
                    BitmapFactory.decodeStream(input, null, options)
                },
                transformBitmap = { bitmap, matrix ->
                    Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                },
                // Robolectric has no storage volumes to query.
                allocatableBytes = { freeBytes }
            ),
            settingsRepository = settings,
            appVersion = APP_VERSION,
            ioDispatcher = Dispatchers.Unconfined
        )
        workDir = File(context.cacheDir, "backups").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        File(context.filesDir, "stacks").deleteRecursively()
        workDir.deleteRecursively()
    }

    // region fixtures

    /** Two photos with EXIF; a numbered tag, a custom-labeled tag and a second-photo tag. */
    protected fun seedAlpha() {
        val first = imageIdOf(STACK_A, 0)
        val second = imageIdOf(STACK_A, 1)
        seedStack(
            stack = ImageStackEntity(
                id = STACK_A,
                name = "Alpha",
                createdAt = CREATED_AT,
                incrementConfig = ALPHA_CONFIG,
                currentDefaultStyle = ALPHA_STYLE,
                currentCounterValue = 9,
                retroactiveStylePreference = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING,
                retroactiveSequencePreference = RetroactiveStylePreference.APPLY_TO_NEW_ONLY
            ),
            photoCount = 2,
            tags = listOf(
                alphaTag("t-a1", first, "A-003/x", 3, 1L),
                alphaTag("t-a2", first, "Lid", 5, 2L).copy(isCustomLabel = true),
                alphaTag("t-a3", second, "A-007/x", 7, 3L)
                    .copy(style = ALPHA_STYLE.copy(shapeStyle = TagShapeStyle.CIRCLE))
            )
        )
    }

    /** One photo, no tags, alphabetic sequence. */
    protected fun seedBeta() = seedStack(
        stack = plainStack(STACK_B, "Beta").copy(
            incrementConfig = IncrementConfig(
                prefix = "",
                strategy = IncrementStrategy.ALPHABETIC_UPPER
            ),
            createdAt = CREATED_AT + 1
        ),
        photoCount = 1
    )

    protected fun seedPlain(stackId: String, name: String) =
        seedStack(plainStack(stackId, name), photoCount = 1)

    protected fun plainStack(stackId: String, name: String) = ImageStackEntity(
        id = stackId,
        name = name,
        createdAt = CREATED_AT + 2,
        incrementConfig = IncrementConfig(),
        currentDefaultStyle = TagStyle(),
        currentCounterValue = 1,
        retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
    )

    /** Inserts [stack] with [photoCount] real JPEGs (carrying EXIF) and [tags]. */
    protected fun seedStack(
        stack: ImageStackEntity,
        photoCount: Int,
        tags: List<TagItemEntity> = emptyList()
    ) {
        val images = (0 until photoCount).map { order ->
            val imageId = imageIdOf(stack.id, order)
            val relativePath = "stacks/${stack.id}/img_$imageId.jpg"
            File(context.filesDir, relativePath).apply {
                parentFile?.mkdirs()
                writeBytes(jpegBytes(width = 30 + order, exif = SAMPLE_EXIF))
            }
            StackImageEntity(imageId, stack.id, relativePath, order, 30 + order, 20, "Photo $order")
        }
        runBlocking { db.stackDao().insertStackWithImagesAndTags(stack, images, tags) }
    }

    protected fun alphaTag(id: String, imageId: String, label: String, sequence: Int, order: Long) =
        TagItemEntity(
            id = id,
            imageId = imageId,
            stackId = STACK_A,
            label = label,
            sequenceNumber = sequence,
            normalizedX = 0.25f * order,
            normalizedY = 0.125f,
            style = ALPHA_STYLE,
            incrementConfigSnapshot = ALPHA_CONFIG,
            isCustomLabel = false,
            createdAt = CREATED_AT + order,
            placementOrder = order
        )

    protected fun imageIdOf(stackId: String, order: Int) = "$stackId-image-$order"

    protected fun jpegBytes(width: Int = 30, exif: Map<String, String> = emptyMap()): ByteArray {
        val file = File.createTempFile("photo", ".jpg", workDir)
        val bitmap = Bitmap.createBitmap(width, 20, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (exif.isNotEmpty()) {
            ExifInterface(file).apply {
                exif.forEach { (tag, value) -> setAttribute(tag, value) }
                saveAttributes()
            }
        }
        return file.readBytes().also { file.delete() }
    }

    // endregion

    // region helpers

    protected fun backupFile() = File(workDir, "backup-${System.nanoTime()}.zip")

    protected fun uriOf(file: File) = Uri.fromFile(file).toString()

    protected fun exportBackup(): File {
        val target = backupFile()
        val result = runBlocking { manager.exportBackup(uriOf(target)) }
        assertTrue(result.toString(), result is BackupExportResult.Success)
        return target
    }

    protected fun inspect(file: File) = runBlocking { manager.inspectBackup(uriOf(file)) }

    protected fun import(file: File, mode: BackupImportMode) =
        runBlocking { manager.importBackup(uriOf(file), mode) }

    /** Every stack, oldest first, with photos by display order and tags by placement order. */
    protected fun allStacks(): List<StackWithDetails> =
        runBlocking { db.stackDao().getAllStacksWithDetails() }.map { details ->
            details.copy(
                images = details.images.sortedBy { it.displayOrder },
                tags = details.tags.sortedBy { it.placementOrder }
            )
        }

    protected fun stackDir(stackId: String) = File(context.filesDir, "stacks/$stackId")

    protected fun stackDirs(): List<String> =
        File(context.filesDir, "stacks").listFiles()?.filter { it.isDirectory }
            ?.map { it.name }.orEmpty()

    /** Every stored photo file, as a path relative to `filesDir`. */
    protected fun storedFiles(): Set<String> = File(context.filesDir, "stacks").walk()
        .filter { it.isFile }
        .map { it.relativeTo(context.filesDir).invariantSeparatorsPath }
        .toSet()

    protected fun storedPathsOf(stacks: List<StackWithDetails>): Set<String> =
        stacks.flatMap { details -> details.images.map { it.relativePath } }.toSet()

    protected fun readStored(relativePath: String) =
        File(context.filesDir, relativePath).readBytes()

    /** Photo bytes keyed by stack name and display order, which a restore keeps. */
    protected fun photoBytesByOrder(stacks: List<StackWithDetails>): Map<String, ByteArray> =
        stacks.flatMap { details ->
            details.images.map { image ->
                "${details.stack.name}#${image.displayOrder}" to readStored(image.relativePath)
            }
        }.toMap()

    /** A stack with every ID blanked and each tag's photo given by its display order. */
    protected fun withoutIds(details: StackWithDetails): StackWithDetails {
        val orderOf = details.images.associate { it.id to it.displayOrder.toString() }
        return StackWithDetails(
            stack = details.stack.copy(id = ""),
            images = details.images.map { it.copy(id = "", stackId = "", relativePath = "") },
            tags = details.tags.map {
                it.copy(id = "", stackId = "", imageId = orderOf.getValue(it.imageId))
            }
        )
    }

    /** No stack, photo or tag ID of [restored] appears in [original]; paths follow the IDs. */
    protected fun assertFreshIds(
        original: List<StackWithDetails>,
        restored: List<StackWithDetails>
    ) {
        val oldIds = original.flatMap { details ->
            listOf(details.stack.id) + details.images.map { it.id } + details.tags.map { it.id }
        }.toSet()
        assertTrue(oldIds.isNotEmpty())
        restored.forEach { details ->
            assertFalse(details.stack.id in oldIds)
            details.images.forEach { image ->
                assertFalse(image.id in oldIds)
                assertEquals(details.stack.id, image.stackId)
                assertEquals("stacks/${details.stack.id}/img_${image.id}.jpg", image.relativePath)
            }
            val imageIds = details.images.map { it.id }.toSet()
            details.tags.forEach { tag ->
                assertFalse(tag.id in oldIds)
                assertEquals(details.stack.id, tag.stackId)
                assertTrue(tag.imageId in imageIds)
            }
        }
    }

    protected fun entriesOf(file: File): List<Pair<String, ByteArray>> =
        ZipInputStream(file.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to zip.readBytes() }.toList()
        }

    protected fun zipOf(entries: List<Pair<String, ByteArray>>): File {
        val file = backupFile()
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    // endregion
    protected companion object {
        const val APP_VERSION = "9.9.9-test"
        const val STACK_A = "stack-a"
        const val STACK_B = "stack-b"
        const val STACK_C = "stack-c"
        const val CREATED_AT = 1_700_000_000_000L
        const val EXIF_MAKE = "StackTagger Cam"
        const val EXIF_DATE = "2024:05:06 07:08:09"
        val SAMPLE_EXIF = mapOf(
            ExifInterface.TAG_MAKE to EXIF_MAKE,
            ExifInterface.TAG_DATETIME_ORIGINAL to EXIF_DATE
        )
        val BACKED_UP_SETTINGS = AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096)
        val ALPHA_CONFIG = IncrementConfig(
            prefix = "A-",
            suffix = "/x",
            startValue = 3,
            stepValue = 2,
            strategy = IncrementStrategy.NUMERIC_PADDED_3
        )
        val ALPHA_STYLE = TagStyle(
            sizeScale = 1.4f,
            backgroundColorArgb = 0xFF112233L,
            backgroundAlpha = 0.5f,
            textColorArgb = 0xFF445566L,
            borderColorArgb = 0xFF778899L,
            shapeStyle = TagShapeStyle.PIN_MARKER
        )
    }
}
