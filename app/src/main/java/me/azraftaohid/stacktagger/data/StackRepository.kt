package me.azraftaohid.stacktagger.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.azraftaohid.stacktagger.data.db.ImageStackEntity
import me.azraftaohid.stacktagger.data.db.StackDao
import me.azraftaohid.stacktagger.data.db.StackImageEntity
import me.azraftaohid.stacktagger.data.db.TagItemEntity
import me.azraftaohid.stacktagger.data.db.toDomain
import me.azraftaohid.stacktagger.data.db.toEntity
import me.azraftaohid.stacktagger.data.demo.DemoContent
import me.azraftaohid.stacktagger.domain.logic.SequenceFormatter
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.IncrementConfig
import me.azraftaohid.stacktagger.domain.model.RetroactiveStylePreference
import me.azraftaohid.stacktagger.domain.model.SequenceFormatVariation
import me.azraftaohid.stacktagger.domain.model.StackImage
import me.azraftaohid.stacktagger.domain.model.TagItem
import me.azraftaohid.stacktagger.domain.model.TagShapeStyle
import me.azraftaohid.stacktagger.domain.model.TagStyle

class StackRepository(private val stackDao: StackDao, private val appContext: Context) {
    val allStacks: Flow<List<ImageStack>> = stackDao.observeAllStacks().map { list ->
        list.map { details -> details.toDomain { LocalImageStorage.resolve(appContext, it) } }
    }

    /**
     * Imports gallery images with progress updates BEFORE inserting the stack and images
     * together in a single Room transaction so an empty 0-image stack never appears in the list.
     */
    suspend fun createStackFromGallery(
        name: String,
        uris: List<Uri>,
        incrementConfig: IncrementConfig,
        defaultStyle: TagStyle,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): String? = withContext(Dispatchers.IO) {
        val stackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val total = uris.size

        val importedImages = uris.mapIndexedNotNull { index, uri ->
            onProgress(index + 1, total)
            LocalImageStorage.importGalleryImage(
                context = appContext,
                stackId = stackId,
                sourceUri = uri,
                displayOrder = index
            )
        }

        if (importedImages.isEmpty()) {
            File(appContext.filesDir, "stacks/$stackId").deleteRecursively()
            return@withContext null
        }

        val stackEntity = ImageStackEntity(
            id = stackId,
            name = name.ifBlank { "Untitled Stack" },
            createdAt = now,
            incrementConfig = incrementConfig,
            currentDefaultStyle = defaultStyle,
            currentCounterValue = incrementConfig.startValue,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )

        stackDao.insertStackWithImagesAndTags(
            stack = stackEntity,
            images = importedImages
        )
        stackId
    }

    suspend fun loadDemoStack(customName: String? = null): String? = withContext(Dispatchers.IO) {
        if (!DemoContent.isAvailable) return@withContext null
        val stackId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val seed = DemoContent.generateDemoStack(appContext, stackId)
        val config = IncrementConfig(
            prefix = seed.prefix,
            suffix = "",
            startValue = seed.startValue,
            stepValue = seed.stepValue
        )
        val style = TagStyle(
            sizeScale = 1.0f,
            backgroundColorArgb = 0xFFFF6B2CL,
            backgroundAlpha = 0.94f,
            textColorArgb = 0xFFFFFFFFL,
            borderColorArgb = 0xFFFFFFFFL,
            shapeStyle = TagShapeStyle.PILL_BADGE
        )
        val images = seed.images.map { img ->
            StackImageEntity(
                id = img.id,
                stackId = img.stackId,
                relativePath = LocalImageStorage.relativePathOf(appContext, img.filePath),
                displayOrder = img.displayOrder,
                intrinsicWidth = img.intrinsicWidth,
                intrinsicHeight = img.intrinsicHeight,
                title = img.title
            )
        }
        val tags = mutableListOf<TagItemEntity>()
        var nextCounter = config.startValue
        seed.sampleTagSeeds.forEachIndexed { idx, tagSeed ->
            val targetImage = images.getOrNull(tagSeed.imageIndex) ?: return@forEachIndexed
            val seq = nextCounter
            tags.add(
                TagItemEntity(
                    id = UUID.randomUUID().toString(),
                    imageId = targetImage.id,
                    stackId = stackId,
                    label = SequenceFormatter.format(seq, config),
                    sequenceNumber = seq,
                    normalizedX = tagSeed.normalizedX,
                    normalizedY = tagSeed.normalizedY,
                    style = style,
                    incrementConfigSnapshot = config,
                    isCustomLabel = false,
                    createdAt = now + idx * SAMPLE_TAG_TIME_STEP_MS,
                    placementOrder = idx + 1L
                )
            )
            nextCounter += config.stepValue
        }

        val stackEntity = ImageStackEntity(
            id = stackId,
            name = customName?.takeIf { it.isNotBlank() } ?: seed.defaultName,
            createdAt = now,
            incrementConfig = config,
            currentDefaultStyle = style,
            currentCounterValue = nextCounter,
            retroactiveStylePreference = RetroactiveStylePreference.ASK_ALWAYS,
            retroactiveSequencePreference = RetroactiveStylePreference.ASK_ALWAYS
        )

        stackDao.insertStackWithImagesAndTags(
            stack = stackEntity,
            images = images,
            tags = tags
        )
        stackId
    }

    suspend fun appendGalleryImages(
        stackId: String,
        uris: List<Uri>,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val details = stackDao.getStackWithDetails(stackId) ?: return@withContext 0
        val currentMaxOrder = details.images.maxOfOrNull { it.displayOrder } ?: -1
        val total = uris.size
        val added = uris.mapIndexedNotNull { idx, uri ->
            onProgress(idx + 1, total)
            LocalImageStorage.importGalleryImage(
                context = appContext,
                stackId = stackId,
                sourceUri = uri,
                displayOrder = currentMaxOrder + 1 + idx
            )
        }
        if (added.isNotEmpty()) {
            stackDao.insertImages(added)
        }
        added.size
    }

    suspend fun appendSamplePhoto(stackId: String): StackImage? = withContext(Dispatchers.IO) {
        if (!DemoContent.isAvailable) return@withContext null
        val details = stackDao.getStackWithDetails(stackId) ?: return@withContext null
        val nextOrder = (details.images.maxOfOrNull { it.displayOrder } ?: -1) + 1
        val generated = DemoContent.generateSinglePhoto(appContext, stackId, nextOrder)
        val chosen = StackImageEntity(
            id = generated.id,
            stackId = generated.stackId,
            relativePath = LocalImageStorage.relativePathOf(appContext, generated.filePath),
            displayOrder = generated.displayOrder,
            intrinsicWidth = generated.intrinsicWidth,
            intrinsicHeight = generated.intrinsicHeight,
            title = generated.title
        )
        stackDao.insertImages(listOf(chosen))
        chosen.toDomain { LocalImageStorage.resolve(appContext, it) }
    }

    suspend fun placeTagAndIncrement(tag: TagItem, nextCounterValue: Int) {
        stackDao.placeTagAndIncrement(tag.toEntity(), nextCounterValue)
    }

    suspend fun undoLastTagInStack(stackId: String): TagItemEntity? =
        stackDao.undoLastTagInStack(stackId)

    suspend fun updateTag(tag: TagItem) {
        stackDao.updateTag(tag.toEntity())
    }

    suspend fun deleteTagWithOptionalRenumber(
        stackId: String,
        tagId: String,
        renumberSubsequent: Boolean
    ) {
        stackDao.deleteTagWithOptionalRenumber(stackId, tagId, renumberSubsequent)
    }

    suspend fun applySequenceChanges(
        stackId: String,
        newConfig: IncrementConfig,
        newCounterValue: Int,
        selectedVariationsToUpdate: Set<SequenceFormatVariation>,
        newPreference: RetroactiveStylePreference?
    ): Int = stackDao.applySequenceChanges(
        stackId = stackId,
        newConfig = newConfig,
        newCounterValue = newCounterValue,
        selectedVariationsToUpdate = selectedVariationsToUpdate,
        newPreference = newPreference
    )

    suspend fun updateCounterValue(stackId: String, newCounterValue: Int) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        stackDao.updateStack(details.stack.copy(currentCounterValue = newCounterValue))
    }

    suspend fun applyStyleChanges(
        stackId: String,
        newStyle: TagStyle,
        applyToAllExisting: Boolean,
        newPreference: RetroactiveStylePreference?
    ) {
        stackDao.applyStyleChanges(stackId, newStyle, applyToAllExisting, newPreference)
    }

    suspend fun updateStackSettings(
        stackId: String,
        newName: String,
        retroactiveStylePreference: RetroactiveStylePreference,
        retroactiveSequencePreference: RetroactiveStylePreference
    ) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        stackDao.updateStack(
            details.stack.copy(
                name = newName.ifBlank { details.stack.name },
                retroactiveStylePreference = retroactiveStylePreference,
                retroactiveSequencePreference = retroactiveSequencePreference
            )
        )
    }

    suspend fun clearAllTagsInStack(stackId: String, resetCounterToStart: Boolean) {
        val details = stackDao.getStackWithDetails(stackId) ?: return
        details.tags.forEach { stackDao.deleteTagById(it.id) }
        if (resetCounterToStart) {
            stackDao.updateStack(
                details.stack.copy(currentCounterValue = details.stack.incrementConfig.startValue)
            )
        }
    }

    suspend fun deleteStack(stackId: String) = withContext(Dispatchers.IO) {
        stackDao.deleteStackById(stackId)
        File(appContext.filesDir, "stacks/$stackId").deleteRecursively()
    }

    companion object {
        private const val SAMPLE_TAG_TIME_STEP_MS = 10L
    }
}
