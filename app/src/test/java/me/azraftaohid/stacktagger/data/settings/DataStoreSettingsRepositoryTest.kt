package me.azraftaohid.stacktagger.data.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import me.azraftaohid.stacktagger.domain.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataStoreSettingsRepositoryTest {
    private lateinit var file: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        file = File(context.filesDir, "datastore/test_settings.preferences_pb")
        file.delete()
    }

    private fun repository(scope: CoroutineScope) = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create(scope = scope) { file }
    )

    @Test
    fun `empty store reads the defaults`() = runTest {
        val settings = repository(backgroundScope).settings.first()

        assertEquals(AppSettings(), settings)
        assertEquals(false, settings.keepPhotoMetadata)
        assertEquals(3072, settings.maxImportDimension)
    }

    @Test
    fun `updates round trip`() = runTest {
        val repository = repository(backgroundScope)

        repository.update { it.copy(keepPhotoMetadata = true, maxImportDimension = 4096) }
        assertEquals(AppSettings(true, 4096), repository.settings.first())

        repository.update { it.copy(maxImportDimension = 2048) }
        assertEquals(AppSettings(true, 2048), repository.settings.first())
    }

    @Test
    fun `values survive a new store on the same file`() = runTest {
        val firstScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        repository(firstScope).update { it.copy(keepPhotoMetadata = true) }
        firstScope.cancel()

        val reread = repository(backgroundScope).settings.first()

        assertEquals(AppSettings(keepPhotoMetadata = true), reread)
    }

    @Test
    fun `unsupported dimension falls back to the default`() = runTest {
        val repository = repository(backgroundScope)

        repository.update { it.copy(maxImportDimension = 1234) }

        assertEquals(3072, repository.settings.first().maxImportDimension)
    }
}
