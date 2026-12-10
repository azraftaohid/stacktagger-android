package me.azraftaohid.stacktagger.ui.home

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.testing.FakeStackRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StacksHomeViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeStackRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        demoAvailable: Boolean = true
    ) = StacksHomeViewModel(handle, repository, demoAvailable)

    @Test
    fun `draft restored from SavedStateHandle creates the stack after process death`() = runTest {
        // The state a recreated process gets back after the picker returns.
        val restored = SavedStateHandle(
            mapOf(
                StacksHomeViewModel.KEY_DRAFT_NAME to "Warehouse",
                StacksHomeViewModel.KEY_DRAFT_PREFIX to "box-",
                StacksHomeViewModel.KEY_DRAFT_START_VALUE to 40
            )
        )
        val vm = viewModel(restored)

        vm.createStackFromPhotos(listOf("content://a", "content://b"))

        val call = repository.createStackCalls.single()
        assertEquals("Warehouse", call.name)
        assertEquals("box-", call.incrementConfig.prefix)
        assertEquals(40, call.incrementConfig.startValue)
        assertEquals(1, call.incrementConfig.stepValue)
        assertEquals(listOf("content://a", "content://b"), call.sourceUris)
    }

    @Test
    fun `saveDraftAndClose stores the draft in SavedStateHandle and closes the dialog`() {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.openCreateDialog()
        assertTrue(vm.isCreateDialogOpen.value)

        vm.saveDraftAndClose(name = "Shelf", prefix = "s-", startValue = 7)

        assertFalse(vm.isCreateDialogOpen.value)
        assertEquals("Shelf", handle.get<String>(StacksHomeViewModel.KEY_DRAFT_NAME))
        assertEquals("s-", handle.get<String>(StacksHomeViewModel.KEY_DRAFT_PREFIX))
        assertEquals(7, handle.get<Int>(StacksHomeViewModel.KEY_DRAFT_START_VALUE))
        // A ViewModel rebuilt from the same handle sees the draft (and the dialog closed).
        val rebuilt = viewModel(handle)
        assertFalse(rebuilt.isCreateDialogOpen.value)
        rebuilt.createStackFromPhotos(listOf("content://x"))
        assertEquals("Shelf", repository.createStackCalls.single().name)
    }

    @Test
    fun `blank name falls back to the default stack name`() {
        val vm = viewModel()
        vm.saveDraftAndClose(name = "  ", prefix = "p-", startValue = 1)

        vm.createStackFromPhotos(listOf("content://x"))

        assertEquals(StacksHomeViewModel.DEFAULT_STACK_NAME, repository.createStackCalls[0].name)
    }

    @Test
    fun `all failed import shows an error and opens no stack`() = runTest {
        repository.createStackResult = CreatedStack(stackId = null, ImportResult(0, 3))
        val vm = viewModel()
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }
        vm.saveDraftAndClose(name = "Bins", prefix = "b-", startValue = 1)

        vm.createStackFromPhotos(listOf("content://1", "content://2", "content://3"))

        assertEquals(
            listOf(HomeEvent.ShowMessage(StacksHomeViewModel.IMPORT_FAILED_MESSAGE)),
            events
        )
        assertNull(vm.importProgress.value)
    }

    @Test
    fun `partial import reports both counts and opens the new stack`() = runTest {
        repository.createStackResult = CreatedStack(stackId = "s1", ImportResult(2, 1))
        val vm = viewModel()
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }
        vm.saveDraftAndClose(name = "Bins", prefix = "b-", startValue = 1)

        vm.createStackFromPhotos(listOf("content://1", "content://2", "content://3"))

        assertEquals(
            listOf(
                HomeEvent.ShowMessage("Created \"Bins\" (2 imported, 1 failed)"),
                HomeEvent.OpenStack("s1")
            ),
            events
        )
        assertNull(vm.importProgress.value)
    }

    @Test
    fun `full import reports the photo count`() = runTest {
        repository.createStackResult = CreatedStack(stackId = "s1", ImportResult(3, 0))
        val vm = viewModel()
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }
        vm.saveDraftAndClose(name = "Bins", prefix = "b-", startValue = 1)

        vm.createStackFromPhotos(listOf("content://1", "content://2", "content://3"))

        assertEquals(HomeEvent.ShowMessage("Created \"Bins\" (3 photos)"), events.first())
    }

    @Test
    fun `events emitted with no collector are delivered later`() = runTest {
        repository.createStackResult = CreatedStack(stackId = "s1", ImportResult(1, 0))
        val vm = viewModel()
        vm.saveDraftAndClose(name = "Bins", prefix = "b-", startValue = 1)
        vm.createStackFromPhotos(listOf("content://1"))

        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }

        assertEquals(HomeEvent.OpenStack("s1"), events.last())
    }

    @Test
    fun `sample stack is not loaded when demo content is unavailable`() = runTest {
        val vm = viewModel(demoAvailable = false)

        vm.loadSampleStack()

        assertFalse(vm.demoAvailable)
        assertTrue(repository.loadDemoStackCalls.isEmpty())
    }

    @Test
    fun `sample stack opens when demo content is available`() = runTest {
        val vm = viewModel(demoAvailable = true)
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }

        vm.loadSampleStack()

        assertEquals(listOf<String?>("Demo Stack #1"), repository.loadDemoStackCalls)
        assertEquals(HomeEvent.OpenStack("demo"), events.last())
    }

    @Test
    fun `stacks expose repository summaries`() = runTest {
        val summary = StackSummary("a", "A", 0L, 2, 5, emptyList())
        repository.summaries.value = listOf(summary)
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.stacks.collect {} }

        assertEquals(listOf(summary), vm.stacks.value)
    }
}
