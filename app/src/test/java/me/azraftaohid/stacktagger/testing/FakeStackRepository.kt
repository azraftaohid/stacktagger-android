package me.azraftaohid.stacktagger.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.azraftaohid.stacktagger.domain.StackRepository
import me.azraftaohid.stacktagger.domain.model.CreatedStack
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.ImportResult
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.StackSummary
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagStyle

/** In-memory [StackRepository] for ViewModel tests; records the calls the tests assert on. */
class FakeStackRepository : StackRepository {
    data class CreateStackCall(
        val name: String,
        val incrementConfig: IncrementConfig,
        val sourceUris: List<String>
    )

    val summaries = MutableStateFlow<List<StackSummary>>(emptyList())
    val stacks = MutableStateFlow<Map<String, ImageStack>>(emptyMap())

    var createStackResult = CreatedStack(stackId = "created", importResult = ImportResult(1, 0))
    val createStackCalls = mutableListOf<CreateStackCall>()
    var demoStackId: String? = "demo"
    val loadDemoStackCalls = mutableListOf<String?>()
    val deletedStackIds = mutableListOf<String>()

    data class RemoveImageCall(val stackId: String, val imageId: String, val renumber: Boolean)

    data class DeleteTagCall(
        val tagId: String,
        val renumber: Boolean,
        val deleteAllMatching: Boolean
    )

    data class StyleCall(
        val style: TagStyle,
        val applyToAllExisting: Boolean,
        val newPreference: RetroactiveStylePreference?
    )

    data class SequenceCall(
        val config: IncrementConfig,
        val counter: Int,
        val variations: Set<SequenceFormatVariation>,
        val newPreference: RetroactiveStylePreference?
    )

    var appendResult = ImportResult(imported = 1, failed = 0)
    val appendCalls = mutableListOf<Pair<String, List<String>>>()
    var samplePhoto: StackImage? = null
    val sampleCalls = mutableListOf<String>()
    var undoResult: TagItem? = null
    val placeTagCalls = mutableListOf<Pair<String, String>>()
    val counterCalls = mutableListOf<String>()
    val deleteTagCalls = mutableListOf<DeleteTagCall>()
    var deleteTagResult = 1
    val movedTags = mutableListOf<Triple<String, Float, Float>>()
    val editedTags = mutableListOf<Triple<String, String, TagStyle>>()
    var pruneCalls = 0
    val removeImageCalls = mutableListOf<RemoveImageCall>()
    val styleCalls = mutableListOf<StyleCall>()
    val sequenceCalls = mutableListOf<SequenceCall>()

    override fun observeStackSummaries(): Flow<List<StackSummary>> = summaries

    override fun observeStack(stackId: String): Flow<ImageStack?> = stacks.map { it[stackId] }

    override suspend fun createStack(
        name: String,
        incrementConfig: IncrementConfig,
        defaultStyle: TagStyle,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit
    ): CreatedStack {
        createStackCalls += CreateStackCall(name, incrementConfig, sourceUris)
        return createStackResult
    }

    override suspend fun appendImages(
        stackId: String,
        sourceUris: List<String>,
        onProgress: (current: Int, total: Int) -> Unit
    ): ImportResult {
        appendCalls += stackId to sourceUris
        return appendResult
    }

    override suspend fun loadDemoStack(name: String?): String? {
        loadDemoStackCalls += name
        return demoStackId
    }

    override suspend fun appendSamplePhoto(stackId: String): StackImage? {
        sampleCalls += stackId
        return samplePhoto
    }

    override suspend fun deleteStack(stackId: String) {
        deletedStackIds += stackId
        summaries.value = summaries.value.filterNot { it.id == stackId }
    }

    override suspend fun removeImage(
        stackId: String,
        imageId: String,
        renumberSubsequent: Boolean
    ): Boolean {
        removeImageCalls += RemoveImageCall(stackId, imageId, renumberSubsequent)
        return true
    }

    override suspend fun placeTag(
        stackId: String,
        imageId: String,
        normalizedX: Float,
        normalizedY: Float
    ): TagItem? {
        placeTagCalls += stackId to imageId
        return null
    }

    override suspend fun undoLastTag(stackId: String): TagItem? = undoResult

    override suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int) {
        counterCalls += "adjust:$deltaSteps"
    }

    override suspend fun setCounter(stackId: String, value: Int) {
        counterCalls += "set:$value"
    }

    override suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean) = Unit

    override suspend fun deleteTag(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean,
        deleteAllMatching: Boolean
    ): Int {
        deleteTagCalls += DeleteTagCall(tagId, renumberSubsequent, deleteAllMatching)
        return deleteTagResult
    }

    override suspend fun moveTag(tagId: String, normalizedX: Float, normalizedY: Float) {
        movedTags += Triple(tagId, normalizedX, normalizedY)
    }

    override suspend fun editTag(tagId: String, label: String, style: TagStyle) {
        editedTags += Triple(tagId, label, style)
    }

    override suspend fun pruneOrphanedFiles() {
        pruneCalls++
    }

    override suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        styleCalls += StyleCall(newStyle, applyToAllExisting, newPreference)
    }

    override suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int {
        sequenceCalls += SequenceCall(
            newConfig,
            newCounterValue,
            selectedVariationsToUpdate,
            newPreference
        )
        return selectedVariationsToUpdate.size
    }

    override suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) = Unit
}
