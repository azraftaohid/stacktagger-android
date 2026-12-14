package me.azraftaohid.stacktagger.ui.home

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.testing.FakeAppBackupManager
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
    private val backup = FakeAppBackupManager()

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
    ) = StacksHomeViewModel(handle, repository, backup, demoAvailable)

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
                HomeEvent.ShowMessage("Created “Bins” (2 imported, 1 failed)"),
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

        assertEquals(HomeEvent.ShowMessage("Created “Bins” (3 photos)"), events.first())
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

        assertEquals(listOf<String?>("Sample Stack #1"), repository.loadDemoStackCalls)
        assertEquals(HomeEvent.OpenStack("demo"), events.last())
    }

    @Test
    fun `creating Home starts the orphaned-file sweep`() {
        viewModel()

        assertEquals(1, repository.pruneCalls)
    }

    @Test
    fun `stacks expose repository summaries`() = runTest {
        val summary = StackSummary("a", "A", 0L, 2, 5, emptyList())
        repository.summaries.value = listOf(summary)
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.stacks.collect {} }

        assertEquals(listOf(summary), vm.stacks.value)
    }

    @Test
    fun `delete request names the stack with its counts and deletes nothing yet`() = runTest {
        val summary = StackSummary("a", "Inventory", 0L, 2, 17, emptyList())
        repository.summaries.value = listOf(summary)
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.stackPendingDeletion.collect {} }

        vm.requestDeleteStack("a")

        assertEquals(summary, vm.stackPendingDeletion.value)
        assertEquals(
            "“Inventory”, its 2 photos and 17 tags will be deleted. This cannot be undone.",
            deleteStackMessage(summary)
        )
        assertTrue(repository.deletedStackIds.isEmpty())
    }

    @Test
    fun `cancelled delete keeps the stack`() = runTest {
        repository.summaries.value = listOf(StackSummary("a", "A", 0L, 1, 0, emptyList()))
        val vm = viewModel()
        backgroundScope.launch(dispatcher) { vm.stackPendingDeletion.collect {} }
        vm.requestDeleteStack("a")

        vm.dismissDeleteStack()
        vm.confirmDeleteStack()

        assertNull(vm.stackPendingDeletion.value)
        assertTrue(repository.deletedStackIds.isEmpty())
    }

    @Test
    fun `confirmed delete removes the stack and reports it`() = runTest {
        repository.summaries.value = listOf(StackSummary("a", "A", 0L, 1, 1, emptyList()))
        val vm = viewModel()
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.toList(events) }
        backgroundScope.launch(dispatcher) { vm.stackPendingDeletion.collect {} }
        vm.requestDeleteStack("a")

        vm.confirmDeleteStack()

        assertEquals(listOf("a"), repository.deletedStackIds)
        assertEquals(listOf(HomeEvent.ShowMessage("Deleted “A”")), events)
        assertNull(vm.stackPendingDeletion.value)
    }

    @Test
    fun `pending delete survives recreation from SavedStateHandle`() = runTest {
        val summary = StackSummary("a", "A", 0L, 1, 1, emptyList())
        repository.summaries.value = listOf(summary)
        val handle = SavedStateHandle()
        viewModel(handle).requestDeleteStack("a")

        val rebuilt = viewModel(handle)
        backgroundScope.launch(dispatcher) { rebuilt.stackPendingDeletion.collect {} }

        assertEquals(summary, rebuilt.stackPendingDeletion.value)
    }

    @Test
    fun `singular counts read naturally`() {
        assertEquals(
            "“B”, its 1 photo and 1 tag will be deleted. This cannot be undone.",
            deleteStackMessage(StackSummary("b", "B", 0L, 1, 1, emptyList()))
        )
    }

    // region restore from backup

    @Test
    fun `a valid backup awaits confirmation without restoring`() = runTest {
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.inspectBackupFrom(SOURCE)

        assertEquals(
            HomeRestoreState.AwaitingConfirmation(SOURCE, FakeAppBackupManager.SUMMARY),
            vm.restoreState.value
        )
        assertEquals(listOf(SOURCE), backup.inspectCalls)
        assertTrue(backup.importCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `inspecting shows its own state until the manager answers`() = runTest {
        backup.gate = CompletableDeferred()
        val vm = viewModel()

        vm.inspectBackupFrom(SOURCE)
        assertEquals(HomeRestoreState.Inspecting, vm.restoreState.value)

        backup.gate!!.complete(Unit)
        assertTrue(vm.restoreState.value is HomeRestoreState.AwaitingConfirmation)
    }

    @Test
    fun `an invalid backup returns to idle with its message`() = runTest {
        backup.inspectResult =
            BackupInspectResult.Invalid("This file is not a valid StackTagger backup.")
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.inspectBackupFrom(SOURCE)

        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("This file is not a valid StackTagger backup.")), events)
    }

    @Test
    fun `confirming restores in merge mode with progress and reports what was restored`() =
        runTest {
            val vm = viewModel()
            val events = collectEvents(vm)
            vm.inspectBackupFrom(SOURCE)
            backup.progressSteps = listOf(BackupProgress("Restoring photos…", 3, 5))
            backup.gate = CompletableDeferred()

            vm.confirmRestoreBackup()

            assertEquals(
                HomeRestoreState.Restoring(BackupProgress("Restoring photos…", 3, 5)),
                vm.restoreState.value
            )
            backup.gate!!.complete(Unit)
            assertEquals(listOf(SOURCE to BackupImportMode.MERGE), backup.importCalls)
            assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
            assertEquals(listOf(message("Backup restored: 2 stacks, 5 photos, 9 tags.")), events)
        }

    @Test
    fun `restore failure shows the manager's message`() = runTest {
        backup.importResult = { BackupImportResult.Failure("The backup could not be restored.") }
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.confirmRestoreBackup()

        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("The backup could not be restored.")), events)
    }

    @Test
    fun `dismissing the confirmation restores nothing`() = runTest {
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.dismissRestoreConfirmation()
        vm.confirmRestoreBackup()

        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertTrue(backup.importCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `cancelling a restore stops it and ignores its late progress`() = runTest {
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.gate = CompletableDeferred()
        vm.confirmRestoreBackup()

        vm.cancelBackupTransfer()
        backup.lastProgressSink!!.invoke(BackupProgress("Restoring photos…", 4, 5))

        assertEquals(1, backup.cancellations)
        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
    }

    @Test
    fun `cancelling a restore that is already committing reports its real result`() = runTest {
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.progressSteps =
            listOf(BackupProgress("Saving restored data…", 5, 5, cancellable = false))
        backup.finishDespiteCancel = true
        backup.gate = CompletableDeferred()
        vm.confirmRestoreBackup()

        vm.cancelBackupTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(0, backup.cancellations)
        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("Backup restored: 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `cancelling an inspection in flight returns to idle without asking to confirm`() = runTest {
        backup.gate = CompletableDeferred()
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.cancelBackupTransfer()

        assertEquals(1, backup.cancellations)
        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
        assertTrue(backup.importCalls.isEmpty())
    }

    @Test
    fun `an inspection cancelled as it finishes does not ask to confirm`() = runTest {
        backup.gate = CompletableDeferred()
        backup.finishDespiteCancel = true
        val vm = viewModel()
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.cancelBackupTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
    }

    @Test
    fun `requests while a restore is pending or running are ignored`() = runTest {
        val vm = viewModel()
        vm.inspectBackupFrom(SOURCE)

        vm.inspectBackupFrom("content://other")
        assertEquals(listOf(SOURCE), backup.inspectCalls)

        backup.gate = CompletableDeferred()
        vm.confirmRestoreBackup()
        vm.inspectBackupFrom("content://other")
        vm.confirmRestoreBackup()

        assertEquals(listOf(SOURCE), backup.inspectCalls)
        assertEquals(1, backup.importCalls.size)
        assertTrue(vm.restoreState.value is HomeRestoreState.Restoring)
    }

    @Test
    fun `cancel with nothing running does nothing`() = runTest {
        val vm = viewModel()
        val events = collectEvents(vm)

        vm.cancelBackupTransfer()

        assertTrue(events.isEmpty())
        assertEquals(HomeRestoreState.Idle, vm.restoreState.value)
    }

    // endregion

    private fun TestScope.collectEvents(vm: StacksHomeViewModel): List<HomeEvent> {
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(dispatcher) { vm.events.collect { events += it } }
        return events
    }

    private fun message(text: String) = HomeEvent.ShowMessage(text)

    private companion object {
        const val SOURCE = "content://documents/old-backup.zip"
    }
}
