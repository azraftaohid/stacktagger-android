package me.azraftaohid.stacktagger.ui.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.model.AppSettings
import me.azraftaohid.stacktagger.domain.model.BackupExportResult
import me.azraftaohid.stacktagger.domain.model.BackupImportMode
import me.azraftaohid.stacktagger.domain.model.BackupImportResult
import me.azraftaohid.stacktagger.domain.model.BackupInspectResult
import me.azraftaohid.stacktagger.domain.model.BackupProgress
import me.azraftaohid.stacktagger.testing.FakeAppBackupManager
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
        val vm = SettingsViewModel(FakeSettingsRepository(), FakeAppBackupManager(), VERSION_NAME)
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
        val vm = SettingsViewModel(repository, FakeAppBackupManager(), VERSION_NAME)
        backgroundScope.launch(dispatcher) { vm.settings.collect {} }

        assertEquals(AppSettings(true, 4096), vm.settings.value)
    }

    @Test
    fun `toggling metadata writes it and keeps the import size`() = runTest {
        val repository = FakeSettingsRepository(AppSettings(maxImportDimension = 2048))
        val vm = SettingsViewModel(repository, FakeAppBackupManager(), VERSION_NAME)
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
        val vm = SettingsViewModel(repository, FakeAppBackupManager(), VERSION_NAME)

        vm.setMaxImportDimension(2048)

        assertEquals(
            AppSettings(keepPhotoMetadata = true, maxImportDimension = 2048),
            repository.settings.value
        )
    }

    @Test
    fun `an import size outside the options is ignored`() = runTest {
        val repository = FakeSettingsRepository()
        val vm = SettingsViewModel(repository, FakeAppBackupManager(), VERSION_NAME)

        vm.setMaxImportDimension(1000)

        assertEquals(0, repository.updateCount)
        assertEquals(AppSettings(), repository.settings.value)
    }

    // region backup

    @Test
    fun `suggested backup file name comes from the manager`() {
        val backup = FakeAppBackupManager().apply { fileName = "chosen.zip" }

        assertEquals("chosen.zip", viewModel(backup).suggestedBackupFileName())
    }

    @Test
    fun `export shows progress while running then reports its contents`() = runTest {
        val backup = FakeAppBackupManager().apply {
            progressSteps = listOf(BackupProgress("Exporting photos…", 1, 5))
            gate = CompletableDeferred()
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)

        vm.exportBackupTo(DEST)

        assertEquals(
            BackupTransferState.Exporting(BackupProgress("Exporting photos…", 1, 5)),
            vm.backupState.value
        )
        backup.gate!!.complete(Unit)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(DEST), backup.exportCalls)
        assertEquals(listOf(message("Backup exported: 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `export failure shows the manager's message`() = runTest {
        val backup = FakeAppBackupManager().apply {
            exportResult = BackupExportResult.Failure("The backup could not be saved.")
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)

        vm.exportBackupTo(DEST)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("The backup could not be saved.")), events)
    }

    @Test
    fun `a valid backup awaits confirmation without importing`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)
        val events = collectEvents(vm)

        vm.inspectBackupFrom(SOURCE)

        assertEquals(
            BackupTransferState.ConfirmImport(SOURCE, FakeAppBackupManager.SUMMARY),
            vm.backupState.value
        )
        assertEquals(listOf(SOURCE), backup.inspectCalls)
        assertTrue(backup.importCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `inspecting shows its own state until the manager answers`() = runTest {
        val backup = FakeAppBackupManager().apply { gate = CompletableDeferred() }
        val vm = viewModel(backup)

        vm.inspectBackupFrom(SOURCE)
        assertEquals(BackupTransferState.Inspecting, vm.backupState.value)

        backup.gate!!.complete(Unit)
        assertTrue(vm.backupState.value is BackupTransferState.ConfirmImport)
    }

    @Test
    fun `an invalid backup returns to idle with its message`() = runTest {
        val backup = FakeAppBackupManager().apply {
            inspectResult =
                BackupInspectResult.Invalid("This file is not a valid StackTagger backup.")
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)

        vm.inspectBackupFrom(SOURCE)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("This file is not a valid StackTagger backup.")), events)
    }

    @Test
    fun `confirming a merge imports in merge mode and reports what was added`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.confirmImport(BackupImportMode.MERGE)

        assertEquals(listOf(SOURCE to BackupImportMode.MERGE), backup.importCalls)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup merged: added 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `confirming replace all imports in that mode and reports what was restored`() = runTest {
        val backup = FakeAppBackupManager().apply {
            progressSteps = listOf(BackupProgress("Restoring photos…", 3, 5))
            gate = CompletableDeferred()
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.gate!!.complete(Unit)
        backup.gate = CompletableDeferred()

        vm.confirmImport(BackupImportMode.REPLACE_ALL)

        assertEquals(
            BackupTransferState.Importing(BackupProgress("Restoring photos…", 3, 5)),
            vm.backupState.value
        )
        backup.gate!!.complete(Unit)
        assertEquals(listOf(SOURCE to BackupImportMode.REPLACE_ALL), backup.importCalls)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup restored: 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `import failure shows the manager's message`() = runTest {
        val backup = FakeAppBackupManager().apply {
            importResult = { BackupImportResult.Failure("The backup could not be restored.") }
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.confirmImport(BackupImportMode.MERGE)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("The backup could not be restored.")), events)
    }

    @Test
    fun `dismissing the confirmation imports nothing`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.dismissImportConfirmation()
        vm.confirmImport(BackupImportMode.MERGE)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertTrue(backup.importCalls.isEmpty())
        assertTrue(events.isEmpty())
    }

    @Test
    fun `confirming without a pending backup does nothing`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)

        vm.confirmImport(BackupImportMode.REPLACE_ALL)

        assertTrue(backup.importCalls.isEmpty())
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
    }

    @Test
    fun `cancelling an export stops it and ignores its late progress`() = runTest {
        val backup = FakeAppBackupManager().apply { gate = CompletableDeferred() }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.exportBackupTo(DEST)

        vm.cancelActiveTransfer()
        backup.lastProgressSink!!.invoke(BackupProgress("Exporting photos…", 2, 5))

        assertEquals(1, backup.cancellations)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
    }

    @Test
    fun `cancelling an import stops it without a result message`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.gate = CompletableDeferred()
        vm.confirmImport(BackupImportMode.REPLACE_ALL)

        vm.cancelActiveTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(1, backup.cancellations)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
    }

    @Test
    fun `cancelling an import that is already committing reports its real result`() = runTest {
        val backup = FakeAppBackupManager().apply {
            progressSteps =
                listOf(BackupProgress("Saving restored data…", 5, 5, cancellable = false))
            finishDespiteCancel = true
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.gate = CompletableDeferred()
        vm.confirmImport(BackupImportMode.REPLACE_ALL)

        vm.cancelActiveTransfer()
        val whileCommitting = vm.backupState.value
        backup.gate!!.complete(Unit)

        assertEquals(
            BackupTransferState.Importing(
                BackupProgress("Saving restored data…", 5, 5, cancellable = false)
            ),
            whileCommitting
        )
        assertEquals(0, backup.cancellations)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup restored: 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `cancelling a merge that is already committing reports what was added`() = runTest {
        val backup = FakeAppBackupManager().apply { finishDespiteCancel = true }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)
        backup.gate = CompletableDeferred()
        vm.confirmImport(BackupImportMode.MERGE)

        vm.cancelActiveTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup merged: added 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `cancelling an export that already finished reports it as exported`() = runTest {
        val backup = FakeAppBackupManager().apply {
            gate = CompletableDeferred()
            finishDespiteCancel = true
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.exportBackupTo(DEST)

        vm.cancelActiveTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup exported: 2 stacks, 5 photos, 9 tags.")), events)
    }

    @Test
    fun `cancelling an inspection returns to idle`() = runTest {
        val backup = FakeAppBackupManager().apply { gate = CompletableDeferred() }
        val vm = viewModel(backup)
        vm.inspectBackupFrom(SOURCE)

        vm.cancelActiveTransfer()

        assertEquals(1, backup.cancellations)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
    }

    @Test
    fun `an inspection cancelled as it finishes does not ask to confirm`() = runTest {
        val backup = FakeAppBackupManager().apply {
            gate = CompletableDeferred()
            finishDespiteCancel = true
        }
        val vm = viewModel(backup)
        val events = collectEvents(vm)
        vm.inspectBackupFrom(SOURCE)

        vm.cancelActiveTransfer()
        backup.gate!!.complete(Unit)

        assertEquals(BackupTransferState.Idle, vm.backupState.value)
        assertEquals(listOf(message("Backup transfer cancelled.")), events)
    }

    @Test
    fun `cancel with nothing running does nothing`() = runTest {
        val vm = viewModel(FakeAppBackupManager())
        val events = collectEvents(vm)
        vm.exportBackupTo(DEST)

        vm.cancelActiveTransfer()

        assertEquals(1, events.size)
        assertEquals(BackupTransferState.Idle, vm.backupState.value)
    }

    @Test
    fun `requests while a transfer runs are ignored`() = runTest {
        val backup = FakeAppBackupManager().apply { gate = CompletableDeferred() }
        val vm = viewModel(backup)
        vm.exportBackupTo(DEST)

        vm.exportBackupTo("content://other")
        vm.inspectBackupFrom(SOURCE)
        vm.confirmImport(BackupImportMode.MERGE)

        assertEquals(listOf(DEST), backup.exportCalls)
        assertTrue(backup.inspectCalls.isEmpty())
        assertTrue(backup.importCalls.isEmpty())
        assertTrue(vm.backupState.value is BackupTransferState.Exporting)
    }

    @Test
    fun `a pending confirmation blocks a new export or inspection`() = runTest {
        val backup = FakeAppBackupManager()
        val vm = viewModel(backup)
        vm.inspectBackupFrom(SOURCE)

        vm.exportBackupTo(DEST)
        vm.inspectBackupFrom("content://other")

        assertTrue(backup.exportCalls.isEmpty())
        assertEquals(listOf(SOURCE), backup.inspectCalls)
    }

    // endregion

    private fun viewModel(backup: FakeAppBackupManager) =
        SettingsViewModel(FakeSettingsRepository(), backup, VERSION_NAME)

    private fun TestScope.collectEvents(vm: SettingsViewModel): List<SettingsEvent> {
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch(dispatcher) { vm.events.collect { events += it } }
        return events
    }

    private fun message(text: String) = SettingsEvent.ShowMessage(text)

    private companion object {
        const val VERSION_NAME = "9.9.9-test"
        const val DEST = "content://documents/backup.zip"
        const val SOURCE = "content://documents/old-backup.zip"
    }
}
