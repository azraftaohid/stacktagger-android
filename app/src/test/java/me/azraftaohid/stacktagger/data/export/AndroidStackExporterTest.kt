package me.azraftaohid.stacktagger.data.export

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import me.azraftaohid.stacktagger.data.files.ImageFileStore
import me.azraftaohid.stacktagger.domain.SettingsRepository
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidStackExporterTest {
    private lateinit var context: Context
    private lateinit var fileStore: ImageFileStore
    private lateinit var settings: FakeSettingsRepository
    private lateinit var exporter: AndroidStackExporter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fileStore = ImageFileStore(context, Dispatchers.Unconfined)
        settings = FakeSettingsRepository()
        Robolectric.setupContentProvider(FakeMediaProvider::class.java, MediaStore.AUTHORITY)
        exporter = AndroidStackExporter(
            context = context,
            settingsRepository = settings,
            fileStore = fileStore,
            renderer = TagBitmapRenderer(context, fileStore),
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    /** Imports one photo whose source EXIF has a camera make, as a real import would. */
    private fun importedStack(): ImageStack = runBlocking {
        val source = File(context.cacheDir, "source.jpg")
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        FileOutputStream(source).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(source).apply {
            setAttribute(ExifInterface.TAG_MAKE, "ExportMake")
            saveAttributes()
        }
        val stored = fileStore.importImages(
            stackId = "s",
            sourceUris = listOf(Uri.fromFile(source).toString()),
            maxDimension = AppSettings.DEFAULT_MAX_IMPORT_DIMENSION
        ).images.single()
        val image = StackImage(
            id = stored.id,
            stackId = "s",
            localPath = fileStore.resolve(stored.relativePath),
            displayOrder = 0,
            intrinsicWidth = stored.width,
            intrinsicHeight = stored.height,
            title = "Photo 1"
        )
        val config = IncrementConfig(prefix = "bag-")
        ImageStack(
            id = "s",
            name = "Bag, Audit",
            createdAt = 0L,
            images = listOf(image),
            tags = listOf(
                TagItem(
                    id = "t1",
                    imageId = image.id,
                    stackId = "s",
                    label = "=1+1",
                    sequenceNumber = 1,
                    normalizedX = 0.5f,
                    normalizedY = 0.5f,
                    style = TagStyle(),
                    incrementConfigSnapshot = config,
                    placementOrder = 1L
                )
            ),
            incrementConfig = config,
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 2
        )
    }

    private fun sharedFile(result: ExportResult): File {
        val share = result as ExportResult.ReadyToShare
        val name = Uri.parse(share.contentUris.single()).lastPathSegment!!
        return File(File(context.cacheDir, "exports"), name)
    }

    /**
     * Everything that goes through FileProvider is one test: FileProvider caches its roots in a
     * static, while Robolectric gives every test a new data directory.
     */
    @Test
    fun `share and CSV exports go through FileProvider with EXIF only when enabled`() =
        runBlocking {
            val stack = importedStack()

            val first = exporter.shareImages(stack, targetImageId = null)
            val share = first as ExportResult.ReadyToShare
            assertEquals("image/jpeg", share.mimeType)
            assertEquals("Share Tagged Photos", share.chooserTitle)
            assertTrue(share.contentUris.single().startsWith("content://"))
            assertNull(ExifInterface(sharedFile(first)).getAttribute(ExifInterface.TAG_MAKE))

            // Turning the setting on applies to the already-imported photo on its next export.
            settings.update { it.copy(keepPhotoMetadata = true) }
            val exif = ExifInterface(sharedFile(exporter.shareImages(stack, null)))
            assertEquals("ExportMake", exif.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals(
                ExifInterface.ORIENTATION_NORMAL,
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            )

            settings.update { it.copy(keepPhotoMetadata = false) }
            val again = sharedFile(exporter.shareImages(stack, null))
            assertNull(ExifInterface(again).getAttribute(ExifInterface.TAG_MAKE))

            val csv = exporter.exportCsv(stack)
            assertEquals("text/csv", (csv as ExportResult.ReadyToShare).mimeType)
            val bytes = sharedFile(csv).readBytes()
            assertArrayEquals(BOM, bytes.copyOfRange(0, BOM.size))
            assertTrue(String(bytes, Charsets.UTF_8).contains("'=1+1"))
        }

    @Test
    fun `gallery save with metadata on streams the EXIF copy and deletes the temp file`() =
        runBlocking {
            val stack = importedStack()
            val resolver = context.contentResolver
            val gallery = ByteArrayOutputStream()
            shadowOf(resolver).registerOutputStreamSupplier(INSERTED) { gallery }
            settings.update { it.copy(keepPhotoMetadata = true) }

            val result = exporter.saveToGallery(stack, targetImageId = null)

            assertEquals(ExportResult.SavedToGallery(1), result)
            val exif = ExifInterface(ByteArrayInputStream(gallery.toByteArray()))
            assertEquals("ExportMake", exif.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals(
                ExifInterface.ORIENTATION_NORMAL,
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            )
            val update = shadowOf(resolver).updateStatements.single()
            assertEquals(0, update.contentValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
            assertTrue(shadowOf(resolver).deletedUris.isEmpty())
            val leftovers = File(context.cacheDir, "exports").listFiles().orEmpty()
            assertTrue(leftovers.none { it.name.startsWith("gallery_tmp_") })
        }

    @Test
    fun `missing image yields a fixed failure message`() = runBlocking {
        val result = exporter.saveToGallery(importedStack(), targetImageId = "nope")

        assertEquals(ExportResult.Failure("No photos found to export."), result)
    }

    @Test
    fun `MediaStore save succeeds only when stream and compress succeed`() {
        val resolver = context.contentResolver
        shadowOf(resolver).registerOutputStreamSupplier(INSERTED) { ByteArrayOutputStream() }

        val saved = AndroidStackExporter.writeToMediaStore(resolver, "ok.jpg") { out ->
            out.write(1)
            true
        }

        assertTrue(saved)
        assertTrue(shadowOf(resolver).deletedUris.isEmpty())
        val update = shadowOf(resolver).updateStatements.single()
        assertEquals(INSERTED, update.uri)
        assertEquals(0, update.contentValues.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
    }

    @Test
    fun `MediaStore save fails and deletes the pending row when compress fails`() {
        val resolver = context.contentResolver
        shadowOf(resolver).registerOutputStreamSupplier(INSERTED) { ByteArrayOutputStream() }

        val saved = AndroidStackExporter.writeToMediaStore(resolver, "bad.jpg") { false }

        assertFalse(saved)
        assertEquals(listOf(INSERTED), shadowOf(resolver).deletedUris)
        assertTrue(shadowOf(resolver).updateStatements.isEmpty())
    }

    @Test
    fun `MediaStore save fails and deletes the pending row when there is no stream`() {
        val resolver = context.contentResolver
        // No supplier: the fake provider's openFile returns null, so openOutputStream does too.

        val saved = AndroidStackExporter.writeToMediaStore(resolver, "null.jpg") { true }

        assertFalse(saved)
        assertEquals(listOf(INSERTED), shadowOf(resolver).deletedUris)
    }

    @Test
    fun `MediaStore save fails and deletes the pending row when writing throws`() {
        val resolver = context.contentResolver
        shadowOf(resolver).registerOutputStreamSupplier(INSERTED) { ThrowingStream() }

        val saved = AndroidStackExporter.writeToMediaStore(resolver, "io.jpg") { out ->
            out.write(1)
            true
        }

        assertFalse(saved)
        assertEquals(listOf(INSERTED), shadowOf(resolver).deletedUris)
    }

    /**
     * Stands in for the system media provider: every insert returns [INSERTED], and opening a
     * file without a registered stream yields no descriptor.
     */
    class FakeMediaProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun insert(uri: Uri, values: ContentValues?): Uri = INSERTED

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?
        ): Int = 1

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 1

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = null
    }

    private class ThrowingStream : OutputStream() {
        override fun write(b: Int): Unit = throw IOException("disk full")
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val state = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = state

        override suspend fun update(transform: (AppSettings) -> AppSettings) {
            state.update(transform)
        }
    }

    private companion object {
        val INSERTED: Uri = Uri.parse("content://media/external/images/media/41")
        val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    }
}
