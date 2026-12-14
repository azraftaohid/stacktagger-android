package me.azraftaohid.stacktagger.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.domain.model.ImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageFileStoreTest {
    private lateinit var context: Context
    private lateinit var sourceDir: File
    private lateinit var store: ImageFileStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        sourceDir = File(context.cacheDir, "sources").apply { mkdirs() }
        store = ImageFileStore(context, Dispatchers.Unconfined)
    }

    private fun stackDir(stackId: String = STACK) = File(context.filesDir, "stacks/$stackId")

    private fun sourceJpeg(
        name: String,
        width: Int = 40,
        height: Int = 20,
        exif: Map<String, String> = emptyMap()
    ): String {
        val file = File(sourceDir, name)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (exif.isNotEmpty()) {
            val target = ExifInterface(file)
            exif.forEach { (tag, value) -> target.setAttribute(tag, value) }
            target.saveAttributes()
        }
        return Uri.fromFile(file).toString()
    }

    private fun corruptFile(name: String): String {
        val file = File(sourceDir, name).apply { writeText("this is not an image") }
        return Uri.fromFile(file).toString()
    }

    private fun storedFiles(): List<File> = stackDir().listFiles()?.toList().orEmpty()

    @Test
    fun `import stores a relative path that resolves under filesDir`() = runBlocking {
        val batch = store.importImages(STACK, listOf(sourceJpeg("a.jpg")), MAX)

        val image = batch.images.single()
        assertEquals(ImportResult(imported = 1, failed = 0), batch.result)
        assertTrue(image.relativePath.matches(Regex("stacks/$STACK/img_[0-9a-f-]+\\.jpg")))
        val resolved = File(store.resolve(image.relativePath))
        assertEquals(File(context.filesDir, image.relativePath).absolutePath, resolved.path)
        assertTrue(resolved.exists())
        assertEquals(image.relativePath, store.relativePathOf(resolved.absolutePath))
        assertEquals(40, image.width)
        assertEquals(20, image.height)
    }

    @Test
    fun `internal copy keeps source EXIF with orientation reset and new dimensions`() =
        runBlocking {
            val uri = sourceJpeg(
                "portrait.jpg",
                exif = mapOf(
                    ExifInterface.TAG_ORIENTATION to ExifInterface.ORIENTATION_ROTATE_90.toString(),
                    ExifInterface.TAG_MAKE to "TestMake",
                    ExifInterface.TAG_MODEL to "TestModel",
                    ExifInterface.TAG_DATETIME_ORIGINAL to "2026:12:09 10:11:12",
                    ExifInterface.TAG_GPS_LATITUDE to "23/1,48/1,0/1",
                    ExifInterface.TAG_GPS_LATITUDE_REF to "N"
                )
            )

            val image = store.importImages(STACK, listOf(uri), MAX).images.single()

            // Rotated upright: a 40x20 source with Orientation 6 is stored as 20x40.
            assertEquals(20, image.width)
            assertEquals(40, image.height)
            val path = store.resolve(image.relativePath)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            assertEquals(20, bounds.outWidth)
            assertEquals(40, bounds.outHeight)
            val exif = ExifInterface(path)
            assertEquals(
                ExifInterface.ORIENTATION_NORMAL,
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            )
            assertEquals("TestMake", exif.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals("TestModel", exif.getAttribute(ExifInterface.TAG_MODEL))
            assertEquals(
                "2026:12:09 10:11:12",
                exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            )
            assertEquals("N", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
            assertEquals("23/1,48/1,0/1", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertEquals("20", exif.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION))
            assertEquals("40", exif.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION))
        }

    @Test
    fun `long edge is capped at maxDimension`() = runBlocking {
        val uri = sourceJpeg("big.jpg", width = 200, height = 100)

        val image = store.importImages(STACK, listOf(uri), maxDimension = 64).images.single()

        assertEquals(64, image.width)
        assertEquals(32, image.height)
    }

    @Test
    fun `corrupt file counts as failed and leaves no file behind`() = runBlocking {
        val uris = listOf(sourceJpeg("a.jpg"), corruptFile("bad.jpg"), sourceJpeg("b.jpg"))

        val batch = store.importImages(STACK, uris, MAX)

        assertEquals(ImportResult(imported = 2, failed = 1), batch.result)
        assertEquals(
            batch.images.map { File(store.resolve(it.relativePath)) }.toSet(),
            storedFiles().toSet()
        )
    }

    @Test
    fun `a 6000 px source is decoded straight to the cap with no full-size bitmap`() = runBlocking {
        val decodedSizes = mutableListOf<Pair<Int, Int>>()
        val boundedStore = ImageFileStore(
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
            decodeImage = { source, listener ->
                ImageDecoder.decodeBitmap(source, listener).also {
                    decodedSizes += it.width to it.height
                }
            },
            decodeStream = { _, _ -> throw AssertionError("BitmapFactory fallback used") },
            transformBitmap = { _, _ -> throw AssertionError("A second bitmap was made") }
        )
        val uri = sourceJpeg("huge.jpg", width = 6000, height = 4000)

        val image = boundedStore.importImages(STACK, listOf(uri), MAX).images.single()

        // The only bitmap ever allocated is the capped one (3072 x 2048, about 25 MB),
        // not the 6000 x 4000 source (96 MB).
        assertEquals(listOf(3072 to 2048), decodedSizes)
        assertEquals(3072, image.width)
        assertEquals(2048, image.height)
    }

    @Test
    fun `out of memory while decoding counts as failed`() = runBlocking {
        val oomStore = ImageFileStore(
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
            decodeImage = { _, _ -> throw OutOfMemoryError("test") },
            decodeStream = { input, options -> BitmapFactory.decodeStream(input, null, options) },
            transformBitmap = ::defaultTransform
        )

        val batch = oomStore.importImages(STACK, listOf(sourceJpeg("a.jpg")), MAX)

        assertEquals(ImportResult(imported = 0, failed = 1), batch.result)
        assertTrue(storedFiles().isEmpty())
    }

    /** A store whose ImageDecoder rejects every source, so the BitmapFactory fallback runs. */
    private fun fallbackStore(transform: (Bitmap, Matrix) -> Bitmap = ::defaultTransform) =
        ImageFileStore(
            context = context,
            ioDispatcher = Dispatchers.Unconfined,
            decodeImage = { _, _ -> null },
            decodeStream = { input, options -> BitmapFactory.decodeStream(input, null, options) },
            transformBitmap = transform
        )

    @Test
    fun `the fallback decode rotates upright and caps the long edge`() = runBlocking {
        val uri = sourceJpeg(
            "portrait.jpg",
            width = 200,
            height = 100,
            exif = mapOf(
                ExifInterface.TAG_ORIENTATION to ExifInterface.ORIENTATION_ROTATE_90.toString()
            )
        )

        val image = fallbackStore().importImages(STACK, listOf(uri), 64).images.single()

        assertEquals(32, image.width)
        assertEquals(64, image.height)
    }

    @Test
    fun `out of memory while rotating counts as failed instead of storing unrotated`() =
        runBlocking {
            val oomStore = fallbackStore { _, _ -> throw OutOfMemoryError("test") }
            val uri = sourceJpeg(
                "portrait.jpg",
                exif = mapOf(
                    ExifInterface.TAG_ORIENTATION to ExifInterface.ORIENTATION_ROTATE_90.toString()
                )
            )

            val batch = oomStore.importImages(STACK, listOf(uri, sourceJpeg("plain.jpg")), MAX)

            assertEquals(ImportResult(imported = 1, failed = 1), batch.result)
            assertEquals(1, storedFiles().size)
        }

    @Test
    fun `generated bitmaps are stored as JPEGs under the stack folder`() = runBlocking {
        val bitmaps = listOf(
            Bitmap.createBitmap(30, 20, Bitmap.Config.ARGB_8888),
            Bitmap.createBitmap(16, 24, Bitmap.Config.ARGB_8888)
        )

        val batch = store.storeGeneratedImages(STACK, bitmaps)

        assertEquals(ImportResult(imported = 2, failed = 0), batch.result)
        assertEquals(listOf(30 to 20, 16 to 24), batch.images.map { it.width to it.height })
        batch.images.forEach { image ->
            assertTrue(image.relativePath.matches(Regex("stacks/$STACK/img_[0-9a-f-]+\\.jpg")))
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(store.resolve(image.relativePath), bounds)
            assertEquals(image.width to image.height, bounds.outWidth to bounds.outHeight)
        }
        assertTrue(bitmaps.all { it.isRecycled })
    }

    @Test
    fun `cancelled import deletes the files it already wrote`() = runBlocking {
        val uris = listOf(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"), sourceJpeg("c.jpg"))
        val job = async(Dispatchers.Unconfined) {
            store.importImages(STACK, uris, MAX) { current, _ ->
                if (current == 3) this.cancel()
            }
        }

        job.join()

        assertTrue(job.isCancelled)
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun `cancelling the caller while the finished import resumes deletes its files`() {
        val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val caller = HandDrainedDispatcher()
        val ioStore = ImageFileStore(context, io)
        val uris = listOf(sourceJpeg("a.jpg"), sourceJpeg("b.jpg"))
        try {
            val job = CoroutineScope(caller).async {
                ioStore.importImages(STACK, uris, MAX)
            }
            // Start the caller: it switches to `io` and suspends.
            caller.runNext()
            // The import block has finished on `io` and queued the caller's resume task.
            val resume = caller.awaitTask()
            assertTrue(storedFiles().isNotEmpty())

            job.cancel()
            resume.run()
            caller.runUntil { job.isCompleted }

            assertTrue(job.isCancelled)
            assertTrue(storedFiles().isEmpty())
        } finally {
            io.close()
        }
    }

    @Test
    fun `deleteStackDirectory removes every file of the stack`() = runBlocking {
        store.importImages(STACK, listOf(sourceJpeg("a.jpg")), MAX)
        assertFalse(storedFiles().isEmpty())

        store.deleteStackDirectory(STACK)

        assertFalse(stackDir().exists())
    }

    @Test
    fun `writeRawPhotoStream copies a jpeg byte for byte`() {
        val bytes = File(sourceUriPath(sourceJpeg("a.jpg", exif = mapOf(MAKE)))).readBytes()

        val stored = store.writeRawPhotoStream(STACK, "img-1", bytes.inputStream(), MAX_BYTES)

        assertEquals("stacks/$STACK/img_img-1.jpg" to bytes.size.toLong(), stored)
        val file = File(context.filesDir, stored!!.first)
        assertTrue(file.readBytes().contentEquals(bytes))
        assertEquals(MAKE.second, ExifInterface(file).getAttribute(MAKE.first))
    }

    @Test
    fun `writeRawPhotoStream keeps no file for oversized or undecodable input`() {
        val jpeg = File(sourceUriPath(sourceJpeg("a.jpg"))).readBytes()

        val oversized = store.writeRawPhotoStream(STACK, "big", jpeg.inputStream(), 10L)
        val corrupt = store.writeRawPhotoStream(
            STACK,
            "bad",
            "not an image".toByteArray().inputStream(),
            MAX_BYTES
        )

        assertEquals(null, oversized)
        assertEquals(null, corrupt)
        assertTrue(storedFiles().isEmpty())
    }

    @Test
    fun `writeRawPhotoStream never overwrites or deletes an existing file`() {
        val existing = File(stackDir(), "img_img-1.jpg").apply {
            parentFile?.mkdirs()
            writeText("keep me")
        }
        val jpeg = File(sourceUriPath(sourceJpeg("a.jpg"))).readBytes()

        val stored = store.writeRawPhotoStream(STACK, "img-1", jpeg.inputStream(), MAX_BYTES)

        assertEquals(null, stored)
        assertEquals("keep me", existing.readText())
    }

    @Test
    fun `resolveExistingFile returns only regular files under the stacks folder`() {
        val photo = File(stackDir(), "a.jpg").apply {
            parentFile?.mkdirs()
            writeText("jpeg")
        }
        File(context.filesDir, "outside.jpg").writeText("secret")

        assertEquals(photo.canonicalFile, store.resolveExistingFile("stacks/$STACK/a.jpg"))
        assertEquals(null, store.resolveExistingFile("stacks/$STACK/missing.jpg"))
        assertEquals(null, store.resolveExistingFile("stacks/$STACK"))
        assertEquals(null, store.resolveExistingFile("stacks/../outside.jpg"))
        assertEquals(null, store.resolveExistingFile("outside.jpg"))
    }

    @Test
    fun `deleteStackDirectories removes only the named stacks`() = runBlocking {
        listOf("s-1", "s-2", "s-3").forEach { id ->
            File(stackDir(id), "a.jpg").apply { parentFile?.mkdirs() }.writeText("jpeg")
        }

        store.deleteStackDirectories(listOf("s-1", "s-3", "../.."))

        assertFalse(stackDir("s-1").exists())
        assertTrue(stackDir("s-2").exists())
        assertFalse(stackDir("s-3").exists())
        assertTrue(context.filesDir.exists())
    }

    @Test
    fun `usableStorageBytes reports the volume's allocatable bytes`() {
        assertEquals(1234L, storeReportingFree { 1234L }.usableStorageBytes())
    }

    @Test
    fun `usableStorageBytes does not block a restore when the volume cannot be queried`() {
        val store = storeReportingFree { throw IOException("no volume") }

        assertEquals(Long.MAX_VALUE, store.usableStorageBytes())
    }

    private fun storeReportingFree(allocatableBytes: (File) -> Long) = ImageFileStore(
        context = context,
        ioDispatcher = Dispatchers.Unconfined,
        decodeImage = { _, _ -> null },
        decodeStream = { input, options -> BitmapFactory.decodeStream(input, null, options) },
        transformBitmap = ::defaultTransform,
        allocatableBytes = allocatableBytes
    )

    private fun sourceUriPath(uri: String): String = Uri.parse(uri).path!!

    private fun defaultTransform(bitmap: Bitmap, matrix: Matrix): Bitmap =
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)

    private companion object {
        const val STACK = "stack-1"
        const val MAX = 3072
        const val MAX_BYTES = 1024L * 1024
        val MAKE = ExifInterface.TAG_MAKE to "Backup Cam"
    }
}

/** A dispatcher whose tasks run only when the test runs them, on the test thread. */
private class HandDrainedDispatcher : CoroutineDispatcher() {
    private val queue = LinkedBlockingQueue<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        queue.add(block)
    }

    fun awaitTask(): Runnable =
        checkNotNull(queue.poll(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS)) { "No task queued" }

    fun runNext() = awaitTask().run()

    fun runUntil(done: () -> Boolean) {
        while (!done()) runNext()
    }

    private companion object {
        const val TASK_TIMEOUT_SECONDS = 10L
    }
}
