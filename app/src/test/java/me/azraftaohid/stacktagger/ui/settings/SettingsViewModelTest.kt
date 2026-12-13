package me.azraftaohid.stacktagger.ui.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.testing.FakeSettingsRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `defaults are metadata off and 3072 px`() = runTest {
        val vm = SettingsViewModel(FakeSettingsRepository(), VERSION_NAME)
        backgroundScope.launch(dispatcher) { vm.settings.collect {} }

        val settings = vm.settings.value!!
        assertFalse(settings.keepPhotoMetadata)
        assertEquals(3072, settings.maxImportDimension)
        assertEquals(listOf(2048, 3072, 4096), vm.maxImportDimensionOptions)
        assertEquals(VERSION_NAME, vm.versionName)
    }

    @Test
    fun `exposes the stored settings`() = runTest {
        val repository = FakeSettingsRepository(
            AppSettings(keepPhotoMetadata = true, maxImportDimension = 4096)
        )
        val vm = SettingsViewModel(repository, VERSION_NAME)
        backgroundScope.launch(dispatcher) { vm.settings.collect {} }

        assertEquals(AppSettings(true, 4096), vm.settings.value)
    }

    @Test
    fun `toggling metadata writes it and keeps the import size`() = runTest {
        val repository = FakeSettingsRepository(AppSettings(maxImportDimension = 2048))
        val vm = SettingsViewModel(repository, VERSION_NAME)
        backgroundScope.launch(dispatcher) { vm.settings.collect {} }

        vm.setKeepPhotoMetadata(true)
        assertEquals(
            AppSettings(keepPhotoMetadata = true, maxImportDimension = 2048),
            repository.settings.value
        )
        assertTrue(vm.settings.value!!.keepPhotoMetadata)

        vm.setKeepPhotoMetadata(false)
        assertFalse(repository.settings.value.keepPhotoMetadata)
    }

    @Test
    fun `choosing an import size writes it and keeps the metadata choice`() = runTest {
        val repository = FakeSettingsRepository(AppSettings(keepPhotoMetadata = true))
        val vm = SettingsViewModel(repository, VERSION_NAME)

        vm.setMaxImportDimension(2048)

        assertEquals(
            AppSettings(keepPhotoMetadata = true, maxImportDimension = 2048),
            repository.settings.value
        )
    }

    @Test
    fun `an import size outside the options is ignored`() = runTest {
        val repository = FakeSettingsRepository()
        val vm = SettingsViewModel(repository, VERSION_NAME)

        vm.setMaxImportDimension(1000)

        assertEquals(0, repository.updateCount)
        assertEquals(AppSettings(), repository.settings.value)
    }

    private companion object {
        const val VERSION_NAME = "9.9.9-test"
    }
}
