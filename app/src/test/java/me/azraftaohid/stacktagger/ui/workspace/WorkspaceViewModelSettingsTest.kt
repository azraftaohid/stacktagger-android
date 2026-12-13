package me.azraftaohid.stacktagger.ui.workspace

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.testing.FakeSettingsRepository
import me.azraftaohid.stacktagger.testing.FakeStackExporter
import me.azraftaohid.stacktagger.testing.FakeStackRepository
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** How the workspace mirrors app settings that the export sheet shows. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModelSettingsTest {
    private val settings = FakeSettingsRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): WorkspaceViewModel {
        val vm = WorkspaceViewModel(
            savedStateHandle = SavedStateHandle(mapOf(WorkspaceViewModel.KEY_STACK_ID to "s1")),
            repository = FakeStackRepository(),
            exporter = FakeStackExporter(),
            settingsRepository = settings,
            demoAvailable = false
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `keepPhotoMetadata follows the app setting live`() = runTest {
        val vm = viewModel()
        assertFalse(vm.uiState.value.keepPhotoMetadata)

        settings.update { it.copy(keepPhotoMetadata = true) }
        assertTrue(vm.uiState.value.keepPhotoMetadata)

        settings.update { it.copy(keepPhotoMetadata = false) }
        assertFalse(vm.uiState.value.keepPhotoMetadata)
    }

    @Test
    fun `keepPhotoMetadata starts from the stored setting`() = runTest {
        settings.update { AppSettings(keepPhotoMetadata = true) }

        assertTrue(viewModel().uiState.value.keepPhotoMetadata)
    }
}
