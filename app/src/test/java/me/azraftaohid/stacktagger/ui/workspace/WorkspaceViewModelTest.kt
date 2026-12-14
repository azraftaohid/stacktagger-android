package me.azraftaohid.stacktagger.ui.workspace

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ExportResult
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle
import me.azraftaohid.stacktagger.testing.FakeSettingsRepository
import me.azraftaohid.stacktagger.testing.FakeStackExporter
import me.azraftaohid.stacktagger.testing.FakeStackRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeStackRepository()
    private val exporter = FakeStackExporter()
    private val settings = FakeSettingsRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository.stacks.value = mapOf(STACK_ID to stack())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun handle(selectedImageId: String? = null) = SavedStateHandle(
        buildMap {
            put(WorkspaceViewModel.KEY_STACK_ID, STACK_ID)
            if (selectedImageId != null) {
                put(WorkspaceViewModel.KEY_SELECTED_IMAGE_ID, selectedImageId)
            }
        }
    )

    /** Builds the ViewModel and keeps its state subscribed, as the screen does. */
    private fun TestScope.viewModel(
        handle: SavedStateHandle = handle(),
        demoAvailable: Boolean = true
    ): WorkspaceViewModel {
        val vm = WorkspaceViewModel(handle, repository, exporter, settings, demoAvailable)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        return vm
    }

    private fun TestScope.messagesOf(vm: WorkspaceViewModel): List<WorkspaceEvent> {
        val events = mutableListOf<WorkspaceEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    @Test
    fun `stack id and selected photo are restored from SavedStateHandle`() = runTest {
        val vm = viewModel(handle(selectedImageId = IMAGE_B))

        val state = vm.uiState.value
        assertEquals(STACK_ID, vm.stackId)
        assertEquals(IMAGE_B, state.activeImage?.id)
        assertEquals(listOf("t3"), state.activeImageTags.map { it.id })
        assertEquals(state.tagsByImageId[IMAGE_B], state.activeImageTags)
        assertEquals(listOf("t1", "t2"), state.tagsByImageId[IMAGE_A]?.map { it.id })
        assertEquals(mapOf(IMAGE_A to 2, IMAGE_B to 1), state.tagCountsByImageId)
    }

    @Test
    fun `selecting a photo is saved in SavedStateHandle`() = runTest {
        val handle = handle()
        val vm = viewModel(handle)
        assertEquals(IMAGE_A, vm.uiState.value.activeImage?.id)

        vm.selectImage(IMAGE_B)

        assertEquals(IMAGE_B, handle.get<String>(WorkspaceViewModel.KEY_SELECTED_IMAGE_ID))
        assertEquals(IMAGE_B, vm.uiState.value.activeImage?.id)
    }

    @Test
    fun `placing a tag passes only the stack and photo, never a counter value`() = runTest {
        val vm = viewModel(handle(selectedImageId = IMAGE_B))

        vm.placeTag(0.5f, 0.5f)

        assertEquals(listOf(STACK_ID to IMAGE_B), repository.placeTagCalls)
    }

    @Test
    fun `undo across photos selects the photo of the undone tag`() = runTest {
        val vm = viewModel(handle(selectedImageId = IMAGE_B))
        val events = messagesOf(vm)
        repository.undoResult = tag("t2", IMAGE_A, order = 2)

        vm.undoLastTag()

        assertEquals(IMAGE_A, vm.uiState.value.activeImage?.id)
        assertEquals(
            WorkspaceEvent.ShowMessage("Undid “bag-t2” on Photo A"),
            events.single()
        )
    }

    @Test
    fun `undo with no tags reports it`() = runTest {
        val vm = viewModel()
        val events = messagesOf(vm)

        vm.undoLastTag()

        assertEquals(WorkspaceEvent.ShowMessage("No tags to undo"), events.single())
    }

    @Test
    fun `demoAvailable false hides Sample Photo and ignores the action`() = runTest {
        repository.samplePhoto = image("sample", order = 2)
        val vm = viewModel(demoAvailable = false)

        vm.addSamplePhoto()

        assertFalse(vm.uiState.value.demoAvailable)
        assertTrue(repository.sampleCalls.isEmpty())
    }

    @Test
    fun `demoAvailable true adds a sample photo and selects it`() = runTest {
        repository.samplePhoto = image("sample", order = 2)
        val handle = handle()
        val vm = viewModel(handle, demoAvailable = true)

        vm.addSamplePhoto()

        assertTrue(vm.uiState.value.demoAvailable)
        assertEquals(listOf(STACK_ID), repository.sampleCalls)
        assertEquals("sample", handle.get<String>(WorkspaceViewModel.KEY_SELECTED_IMAGE_ID))
    }

    @Test
    fun `append reports all-failed, partial and full imports honestly`() = runTest {
        val vm = viewModel()
        val events = messagesOf(vm)

        repository.appendResult = ImportResult(imported = 0, failed = 2)
        vm.appendPhotos(listOf("content://a", "content://b"))
        repository.appendResult = ImportResult(imported = 1, failed = 1)
        vm.appendPhotos(listOf("content://c", "content://d"))
        repository.appendResult = ImportResult(imported = 1, failed = 0)
        vm.appendPhotos(listOf("content://e"))
        repository.appendResult = ImportResult(imported = 2, failed = 0)
        vm.appendPhotos(listOf("content://f", "content://g"))

        assertEquals(
            listOf(
                WorkspaceEvent.ShowMessage(WorkspaceViewModel.IMPORT_FAILED_MESSAGE),
                WorkspaceEvent.ShowMessage("Added photos (1 imported, 1 failed)"),
                WorkspaceEvent.ShowMessage("Added 1 photo"),
                WorkspaceEvent.ShowMessage("Added 2 photos")
            ),
            events
        )
        assertEquals(STACK_ID, repository.appendCalls.first().first)
        assertNull(vm.uiState.value.importProgress)
    }

    @Test
    fun `retroactive style preference matrix`() = runTest {
        val newStyle = TagStyle(shapeStyle = TagShapeStyle.CIRCLE)

        setPreferences(style = RetroactiveStylePreference.ASK_ALWAYS)
        val vm = viewModel()
        vm.applyTagStyle(newStyle)
        assertEquals(WorkspaceDialog.RetroactiveStyle(newStyle), vm.uiState.value.dialog)
        assertTrue(repository.styleCalls.isEmpty())

        setPreferences(style = RetroactiveStylePreference.APPLY_TO_NEW_ONLY)
        vm.applyTagStyle(newStyle)
        setPreferences(style = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING)
        vm.applyTagStyle(newStyle)

        assertEquals(
            listOf(
                FakeStackRepository.StyleCall(newStyle, applyToAllExisting = false, null),
                FakeStackRepository.StyleCall(newStyle, applyToAllExisting = true, null)
            ),
            repository.styleCalls
        )
        assertNull(vm.uiState.value.dialog)
    }

    @Test
    fun `style on a stack without tags is saved without asking`() = runTest {
        repository.stacks.value = mapOf(STACK_ID to stack().copy(tags = emptyList()))
        val vm = viewModel()

        vm.applyTagStyle(TagStyle())

        assertNull(vm.uiState.value.dialog)
        assertEquals(
            listOf(FakeStackRepository.StyleCall(TagStyle(), applyToAllExisting = false, null)),
            repository.styleCalls
        )
    }

    @Test
    fun `retroactive style answer passes the choice and the remembered preference`() = runTest {
        val vm = viewModel()
        val newStyle = TagStyle(sizeScale = 1.4f)

        vm.applyTagStyle(newStyle)
        vm.confirmRetroactiveStyle(applyToAll = true, neverShowAgain = true)
        vm.applyTagStyle(newStyle)
        vm.confirmRetroactiveStyle(applyToAll = false, neverShowAgain = false)

        assertEquals(
            listOf(
                FakeStackRepository.StyleCall(
                    newStyle,
                    applyToAllExisting = true,
                    RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
                ),
                FakeStackRepository.StyleCall(newStyle, applyToAllExisting = false, null)
            ),
            repository.styleCalls
        )
    }

    @Test
    fun `retroactive sequence preference matrix`() = runTest {
        val newConfig = IncrementConfig(prefix = "box-")
        val existing = SequenceFormatVariation("bag-", "", IncrementConfig().strategy)

        setPreferences(sequence = RetroactiveStylePreference.ASK_ALWAYS)
        val vm = viewModel()
        vm.saveIncrementConfig(newConfig, newCounterValue = 9)
        val asked = vm.uiState.value.dialog as WorkspaceDialog.RetroactiveSequence
        assertEquals(PendingSequenceChange(newConfig, 9, listOf(existing to 3)), asked.pending)
        assertTrue(repository.sequenceCalls.isEmpty())

        setPreferences(sequence = RetroactiveStylePreference.APPLY_TO_NEW_ONLY)
        vm.saveIncrementConfig(newConfig, newCounterValue = 9)
        setPreferences(sequence = RetroactiveStylePreference.APPLY_TO_ALL_EXISTING)
        vm.saveIncrementConfig(newConfig, newCounterValue = 9)

        assertEquals(
            listOf(
                FakeStackRepository.SequenceCall(newConfig, 9, emptySet(), null),
                FakeStackRepository.SequenceCall(newConfig, 9, setOf(existing), null)
            ),
            repository.sequenceCalls
        )
    }

    @Test
    fun `sequence change matching existing tags is saved without asking`() = runTest {
        val vm = viewModel()
        val sameFormat = IncrementConfig(startValue = 5)

        vm.saveIncrementConfig(sameFormat, newCounterValue = 7)

        assertNull(vm.uiState.value.dialog)
        assertEquals(
            listOf(FakeStackRepository.SequenceCall(sameFormat, 7, emptySet(), null)),
            repository.sequenceCalls
        )
    }

    @Test
    fun `retroactive sequence answer passes the selection and the preference`() = runTest {
        val vm = viewModel()
        val newConfig = IncrementConfig(prefix = "box-")
        val existing = SequenceFormatVariation("bag-", "", IncrementConfig().strategy)

        vm.saveIncrementConfig(newConfig, newCounterValue = 4)
        vm.confirmRetroactiveSequence(true, setOf(existing), neverShowAgain = true)
        vm.saveIncrementConfig(newConfig, newCounterValue = 4)
        vm.confirmRetroactiveSequence(false, setOf(existing), neverShowAgain = true)

        assertEquals(
            listOf(
                FakeStackRepository.SequenceCall(
                    newConfig,
                    4,
                    setOf(existing),
                    RetroactiveStylePreference.APPLY_TO_ALL_EXISTING
                ),
                FakeStackRepository.SequenceCall(
                    newConfig,
                    4,
                    emptySet(),
                    RetroactiveStylePreference.APPLY_TO_NEW_ONLY
                )
            ),
            repository.sequenceCalls
        )
    }

    @Test
    fun `tag inspector offers renumbering only when higher-numbered tags exist`() = runTest {
        val vm = viewModel()

        vm.showDialog(WorkspaceDialog.TagInspector("t1"))
        assertEquals(TagDeletePrompt(1, 1, true), vm.uiState.value.inspectedTagDeletePrompt)
        assertFalse(vm.uiState.value.inspectedTagDeletePrompt!!.hasDuplicates)

        vm.showDialog(WorkspaceDialog.TagInspector("t3"))
        assertEquals("t3", vm.uiState.value.inspectedTag?.id)
        assertEquals(TagDeletePrompt(1, 1, false), vm.uiState.value.inspectedTagDeletePrompt)

        vm.dismissDialog()
        assertNull(vm.uiState.value.inspectedTagDeletePrompt)
    }

    @Test
    fun `a number reused on another photo is a duplicate that offers renumbering`() = runTest {
        setTags(photoTags(IMAGE_A, 1..6) + photoTags(IMAGE_B, 5..10, firstOrder = 7))
        val vm = viewModel()

        vm.showDialog(WorkspaceDialog.TagInspector("$IMAGE_A-6"))

        val prompt = checkNotNull(vm.uiState.value.inspectedTagDeletePrompt)
        assertEquals(TagDeletePrompt(2, 2, true), prompt)
        assertTrue(prompt.hasDuplicates)
    }

    @Test
    fun `deleteTag passes the choices through and reports what was deleted`() = runTest {
        val vm = viewModel()
        val events = messagesOf(vm)

        vm.showDialog(WorkspaceDialog.TagInspector("t1"))
        vm.deleteTag("t1", renumberSubsequent = true)
        repository.deleteTagResult = 2
        vm.deleteTag("t2", renumberSubsequent = false, deleteAllMatching = true)
        vm.deleteTag("t3", renumberSubsequent = true, deleteAllMatching = true)
        repository.deleteTagResult = 1
        vm.deleteTag("t3", renumberSubsequent = false, deleteAllMatching = true)

        assertEquals(
            listOf(
                FakeStackRepository.DeleteTagCall("t1", renumber = true, deleteAllMatching = false),
                FakeStackRepository.DeleteTagCall("t2", renumber = false, deleteAllMatching = true),
                FakeStackRepository.DeleteTagCall("t3", renumber = true, deleteAllMatching = true),
                FakeStackRepository.DeleteTagCall("t3", renumber = false, deleteAllMatching = true)
            ),
            repository.deleteTagCalls
        )
        assertNull(vm.uiState.value.dialog)
        assertEquals(
            listOf(
                "Deleted “bag-t1” & re-numbered",
                "Deleted all 2 “bag-t2” tags",
                "Deleted all 2 “bag-t3” tags & re-numbered",
                "Deleted “bag-t3”"
            ),
            events.map { (it as WorkspaceEvent.ShowMessage).message }
        )
    }

    @Test
    fun `counter actions go through the transactional repository operations`() = runTest {
        val vm = viewModel()

        vm.adjustCounterByStep(-1)
        vm.setCounter(12)

        assertEquals(listOf("adjust:-1", "set:12"), repository.counterCalls)
    }

    @Test
    fun `tag moves and edits send only the changed fields, never a snapshot of the tag`() =
        runTest {
            val vm = viewModel()
            val style = TagStyle(shapeStyle = TagShapeStyle.CIRCLE)

            vm.moveTag("t1", 0.3f, 0.4f)
            vm.saveTagEdits("t1", "  FRAGILE  ", style)

            assertEquals(listOf(Triple("t1", 0.3f, 0.4f)), repository.movedTags)
            assertEquals(listOf(Triple("t1", "  FRAGILE  ", style)), repository.editedTags)
        }

    @Test
    fun `share export emits a share event for the current photo`() = runTest {
        val ready = ExportResult.ReadyToShare(listOf("content://x"), "image/jpeg", "s", "t")
        exporter.result = ready
        val vm = viewModel(handle(selectedImageId = IMAGE_B))
        val events = messagesOf(vm)
        vm.showDialog(WorkspaceDialog.Export)

        vm.export(ExportAction.SHARE_CURRENT)

        assertEquals(listOf("share:$IMAGE_B"), exporter.calls)
        assertEquals(WorkspaceEvent.Share(ready), events.single())
        assertNull(vm.uiState.value.dialog)
        assertFalse(vm.uiState.value.isBusyExporting)
    }

    @Test
    fun `remove-photo dialog offers renumbering only when higher tags remain elsewhere`() =
        runTest {
            // Section 3.D2 layout: tags 1,2 on photo A placed before 3,4 on photo B.
            repository.stacks.value = mapOf(
                STACK_ID to stack().copy(tags = stack().tags + tag("t4", IMAGE_B, order = 4))
            )
            val vm = viewModel()

            vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_A))
            val removeA = checkNotNull(vm.uiState.value.removeImagePrompt)
            assertEquals(IMAGE_A, removeA.image.id)
            assertEquals(2, removeA.tagCount)
            assertTrue(removeA.offersRenumber)

            vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_B))
            val removeB = checkNotNull(vm.uiState.value.removeImagePrompt)
            assertEquals(2, removeB.tagCount)
            assertFalse(removeB.offersRenumber)
        }

    @Test
    fun `remove-photo offers renumbering only for numbers it frees below other tags`() = runTest {
        setTags(photoTags(IMAGE_A, 1..6) + photoTags(IMAGE_B, 4..9, firstOrder = 7))
        val vm = viewModel()

        vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_A))
        assertTrue(checkNotNull(vm.uiState.value.removeImagePrompt).offersRenumber)

        vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_B))
        assertFalse(checkNotNull(vm.uiState.value.removeImagePrompt).offersRenumber)
    }

    @Test
    fun `remove-photo passes the user's renumber choice through`() = runTest {
        val vm = viewModel()
        val events = messagesOf(vm)

        vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_A))
        vm.removeImage(IMAGE_A, renumberSubsequent = true)
        vm.removeImage(IMAGE_A, renumberSubsequent = false)

        assertEquals(
            listOf(
                FakeStackRepository.RemoveImageCall(STACK_ID, IMAGE_A, renumber = true),
                FakeStackRepository.RemoveImageCall(STACK_ID, IMAGE_A, renumber = false)
            ),
            repository.removeImageCalls
        )
        assertNull(vm.uiState.value.dialog)
        assertEquals(
            WorkspaceEvent.ShowMessage("Removed “Photo A” & re-numbered"),
            events.first()
        )
    }

    @Test
    fun `removing the selected photo selects its neighbour`() = runTest {
        val handle = handle(selectedImageId = IMAGE_A)
        val vm = viewModel(handle)

        vm.removeImage(IMAGE_A, renumberSubsequent = false)

        assertEquals(IMAGE_B, handle.get<String>(WorkspaceViewModel.KEY_SELECTED_IMAGE_ID))
    }

    @Test
    fun `the last photo of a stack cannot be removed`() = runTest {
        repository.stacks.value = mapOf(
            STACK_ID to stack().copy(
                images = listOf(image(IMAGE_A, order = 0)),
                tags = listOf(tag("t1", IMAGE_A, order = 1))
            )
        )
        val vm = viewModel()

        vm.showDialog(WorkspaceDialog.RemoveImage(IMAGE_A))
        vm.removeImage(IMAGE_A, renumberSubsequent = false)

        assertNull(vm.uiState.value.removeImagePrompt)
        assertTrue(repository.removeImageCalls.isEmpty())
    }

    private fun setTags(tags: List<TagItem>) {
        repository.stacks.value = mapOf(STACK_ID to stack().copy(tags = tags))
    }

    private fun setPreferences(
        style: RetroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
        sequence: RetroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS
    ) {
        repository.stacks.value = mapOf(
            STACK_ID to stack().copy(
                retroactiveStylePreference = style,
                retroactiveSequencePreference = sequence
            )
        )
    }

    private companion object {
        const val STACK_ID = "s1"
        const val IMAGE_A = "imgA"
        const val IMAGE_B = "imgB"

        fun image(id: String, order: Int, title: String = "Photo $order") = StackImage(
            id = id,
            stackId = STACK_ID,
            localPath = "/files/stacks/$STACK_ID/$id.jpg",
            displayOrder = order,
            intrinsicWidth = 100,
            intrinsicHeight = 100,
            title = title
        )

        fun tag(id: String, imageId: String, order: Long) = TagItem(
            id = id,
            imageId = imageId,
            stackId = STACK_ID,
            label = "bag-$id",
            sequenceNumber = order.toInt(),
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = IncrementConfig(),
            placementOrder = order
        )

        /** A numbered tag whose label is formatted from [seq] like a placed tag's. */
        fun numbered(
            id: String,
            imageId: String,
            seq: Int,
            order: Long,
            config: IncrementConfig = IncrementConfig()
        ) = TagItem(
            id = id,
            imageId = imageId,
            stackId = STACK_ID,
            label = SequenceFormatter.format(seq, config),
            sequenceNumber = seq,
            normalizedX = 0.5f,
            normalizedY = 0.5f,
            style = TagStyle(),
            incrementConfigSnapshot = config,
            placementOrder = order
        )

        /** Tags [numbers] on [imageId] with ids `<imageId>-<n>`, placed in order. */
        fun photoTags(imageId: String, numbers: IntRange, firstOrder: Long = 1L) =
            numbers.mapIndexed { i, n -> numbered("$imageId-$n", imageId, n, firstOrder + i) }

        fun stack() = ImageStack(
            id = STACK_ID,
            name = "Shelf",
            createdAt = 0L,
            images = listOf(
                image(IMAGE_A, order = 0, title = "Photo A"),
                image(IMAGE_B, order = 1, title = "Photo B")
            ),
            tags = listOf(
                tag("t1", IMAGE_A, order = 1),
                tag("t2", IMAGE_A, order = 2),
                tag("t3", IMAGE_B, order = 3)
            ),
            incrementConfig = IncrementConfig(),
            currentDefaultStyle = TagStyle(),
            currentCounterValue = 4
        )
    }
}
