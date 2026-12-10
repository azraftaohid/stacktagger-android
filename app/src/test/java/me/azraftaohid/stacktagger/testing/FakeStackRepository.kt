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
    ): ImportResult = error("Not used by these tests")

    override suspend fun loadDemoStack(name: String?): String? {
        loadDemoStackCalls += name
        return demoStackId
    }

    override suspend fun appendSamplePhoto(stackId: String): StackImage? =
        error("Not used by these tests")

    override suspend fun deleteStack(stackId: String) {
        deletedStackIds += stackId
        summaries.value = summaries.value.filterNot { it.id == stackId }
    }

    override suspend fun removeImage(
        stackId: String,
        imageId: String,
        renumberSubsequent: Boolean
    ): Boolean = error("Not used by these tests")

    override suspend fun placeTag(
        stackId: String,
        imageId: String,
        normalizedX: Float,
        normalizedY: Float
    ): TagItem? = error("Not used by these tests")

    override suspend fun undoLastTag(stackId: String): TagItem? = error("Not used by these tests")

    override suspend fun adjustCounterByStep(stackId: String, deltaSteps: Int) =
        error("Not used by these tests")

    override suspend fun setCounter(stackId: String, value: Int) = error("Not used by these tests")

    override suspend fun clearAllTags(stackId: String, resetCounterToStart: Boolean) =
        error("Not used by these tests")

    override suspend fun deleteTag(stackId: String, tagId: String, renumberSubsequent: Boolean) =
        error("Not used by these tests")

    override suspend fun updateTag(tag: TagItem) = error("Not used by these tests")

    override suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) = error("Not used by these tests")

    override suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int = error("Not used by these tests")

    override suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) = error("Not used by these tests")
}
